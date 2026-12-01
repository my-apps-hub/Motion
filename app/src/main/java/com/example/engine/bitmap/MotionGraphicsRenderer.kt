package com.example.engine.bitmap

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import com.example.domain.math.AnimationMath
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.LiveTextData
import com.example.domain.model.LiveTextWeight
import com.example.domain.model.RevealMaskState
import com.example.domain.model.RevealMaskType
import com.example.domain.model.TextAnimPreset
import com.example.domain.model.TrimPathState
import com.example.domain.model.VectorShapeData
import com.example.domain.model.VectorShapeType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Native Android Canvas renderer for Motion Graphics Studio layers:
 * - Live Vector Shapes (Rect, Circle/Ellipse, Line, Arrow, Star) + keyframeable Trim Path via PathMeasure
 * - Live Editable Kinetic Typography with 5 real animated presets (Typewriter, Word Pop, Line Slide-Up, Tracking Expand, Blur Fade-In)
 * - Geometric Animated Reveal Masks (Box Mask, Circle Spotlight, Linear Wipe) with feathering and Invert
 */
object MotionGraphicsRenderer {

    /**
     * Renders a live [VectorShapeData] centered on the stage with Fill and PathMeasure-trimmed Stroke.
     */
    fun drawVectorShape(
        canvas: Canvas,
        shape: VectorShapeData,
        trimPath: TrimPathState,
        canvasWidth: Int,
        canvasHeight: Int
    ) {
        val cx = canvasWidth * 0.5f
        val cy = canvasHeight * 0.5f
        val path = buildVectorShapePath(shape, cx, cy)

        // 1. Fill pass (open paths like LINE don't fill; ARROW fills arrowhead only if needed)
        val fillAlpha = Color.alpha(shape.fillColorArgb.toInt())
        if (fillAlpha > 0 && shape.type != VectorShapeType.LINE && shape.type != VectorShapeType.ARROW) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = shape.fillColorArgb.toInt()
            }
            canvas.drawPath(path, fillPaint)
        }

        // 2. Trimmed Stroke pass using android.graphics.PathMeasure
        val strokeAlpha = Color.alpha(shape.strokeColorArgb.toInt())
        if (strokeAlpha > 0 && shape.strokeWidthPx > 0.2f) {
            val trimmed = extractTrimmedPath(path, trimPath)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = shape.strokeWidthPx
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = shape.strokeColorArgb.toInt()
            }
            canvas.drawPath(trimmed, strokePaint)
        }
    }

    fun buildVectorShapePath(shape: VectorShapeData, cx: Float, cy: Float): Path {
        val halfW = (shape.widthPx * 0.5f).coerceAtLeast(8f)
        val halfH = (shape.heightPx * 0.5f).coerceAtLeast(8f)
        val path = Path()
        when (shape.type) {
            VectorShapeType.RECTANGLE -> {
                val rect = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                val r = shape.cornerRadiusPx.coerceIn(0f, min(halfW, halfH))
                path.addRoundRect(rect, r, r, Path.Direction.CW)
            }
            VectorShapeType.ELLIPSE -> {
                val rect = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                path.addOval(rect, Path.Direction.CW)
            }
            VectorShapeType.LINE -> {
                path.moveTo(cx - halfW, cy)
                path.lineTo(cx + halfW, cy)
            }
            VectorShapeType.ARROW -> {
                val headLen = min(halfW * 0.55f, halfH * 0.9f).coerceAtLeast(24f)
                val headHalfH = min(halfH * 0.65f, headLen * 0.72f).coerceAtLeast(18f)
                // Shaft
                path.moveTo(cx - halfW, cy)
                path.lineTo(cx + halfW, cy)
                // Chevron head
                path.moveTo(cx + halfW - headLen, cy - headHalfH)
                path.lineTo(cx + halfW, cy)
                path.lineTo(cx + halfW - headLen, cy + headHalfH)
            }
            VectorShapeType.STAR -> {
                val points = shape.starPoints.coerceIn(3, 12)
                val outerRx = halfW
                val outerRy = halfH
                val innerRx = outerRx * 0.44f
                val innerRy = outerRy * 0.44f
                for (i in 0 until points * 2) {
                    val angle = -PI / 2.0 + i * (PI / points)
                    val rx = if (i % 2 == 0) outerRx else innerRx
                    val ry = if (i % 2 == 0) outerRy else innerRy
                    val px = cx + (cos(angle) * rx).toFloat()
                    val py = cy + (sin(angle) * ry).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
        }
        return path
    }

    /**
     * Extracts sub-segments of [source] matching [trimPath] (`trimStart`, `trimEnd`, cyclic `trimOffset`).
     */
    fun extractTrimmedPath(source: Path, trimPath: TrimPathState): Path {
        val rawStart = min(trimPath.trimStart, trimPath.trimEnd).coerceIn(0f, 1f)
        val rawEnd = max(trimPath.trimStart, trimPath.trimEnd).coerceIn(0f, 1f)
        val span = (rawEnd - rawStart).coerceIn(0f, 1f)
        if (span <= 0.0005f) return Path()
        if (span >= 0.999f) return Path(source)

        val out = Path()
        val pm = PathMeasure(source, false)

        // First measure total combined length across all contours (important for multi-contour Arrow)
        var totalLen = 0f
        val contourLengths = ArrayList<Float>(4)
        do {
            val len = pm.length
            contourLengths.add(len)
            totalLen += len
        } while (pm.nextContour())

        if (totalLen <= 0.1f) return Path(source)

        val offsetFrac = ((trimPath.trimOffset % 1f) + 1f) % 1f
        val startFrac = (rawStart + offsetFrac) % 1f
        val endFrac = startFrac + span

        // Normalize into 1 or 2 linear intervals inside [0..totalLen]
        val intervals = if (endFrac <= 1f) {
            listOf((startFrac * totalLen) to (endFrac * totalLen))
        } else {
            listOf(
                (startFrac * totalLen) to totalLen,
                0f to ((endFrac - 1f) * totalLen)
            )
        }

        val pm2 = PathMeasure(source, false)
        var contourStart = 0f
        var idx = 0
        do {
            val cLen = contourLengths.getOrElse(idx) { pm2.length }
            val contourEnd = contourStart + cLen
            for ((ivStart, ivEnd) in intervals) {
                val segStart = max(ivStart, contourStart) - contourStart
                val segEnd = min(ivEnd, contourEnd) - contourStart
                if (segEnd > segStart + 0.05f) {
                    pm2.getSegment(segStart, segEnd, out, true)
                }
            }
            contourStart = contourEnd
            idx++
        } while (pm2.nextContour())

        return out
    }

    /**
     * Renders live editable Kinetic Typography directly onto [canvas] with real per-frame
     * animation presets (Typewriter, Word-by-Word Pop, Line Slide-Up Reveal, Tracking Expand, Blur Fade-In).
     */
    fun drawLiveText(
        canvas: Canvas,
        data: LiveTextData,
        frameTime: Float,
        canvasWidth: Int,
        canvasHeight: Int
    ) {
        val rawText = data.text.ifBlank { " " }
        val lines = rawText.split("\n")
        val duration = data.animDurationFrames.coerceAtLeast(1).toFloat()
        val rawProgress = ((frameTime - data.animStartFrame.toFloat()) / duration).coerceIn(0f, 1f)
        val easedOut = AnimationMath.evaluateCubicBezier(KeyframeEasing.EaseOut, rawProgress)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = data.fontSizePx.coerceIn(14f, 260f)
            color = data.colorArgb.toInt()
            typeface = mapTypeface(data.fontWeight)
            letterSpacing = when (data.animPreset) {
                TextAnimPreset.TRACKING_EXPAND -> data.letterSpacingEm + (1f - easedOut) * 0.42f
                else -> data.letterSpacingEm
            }
            textAlign = when (data.alignment) {
                0 -> Paint.Align.LEFT
                2 -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
        }

        val fm = paint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent) * data.lineHeightMultiplier.coerceIn(0.85f, 2.4f)
        val totalHeight = lineHeight * lines.size
        val maxLineW = lines.maxOf { paint.measureText(it) }.coerceAtLeast(paint.textSize)

        val cx = canvasWidth * 0.5f
        val cy = canvasHeight * 0.5f
        val topY = cy - totalHeight * 0.5f

        // Optional Background Pill Box (animates cleanly with opacity/scale)
        if (data.bgPillEnabled) {
            val pad = data.bgPillPaddingPx.coerceIn(6f, 96f)
            val pillRect = RectF(
                cx - maxLineW * 0.5f - pad,
                topY - pad * 0.55f,
                cx + maxLineW * 0.5f + pad,
                topY + totalHeight + pad * 0.55f
            )
            val pillAlpha = when (data.animPreset) {
                TextAnimPreset.NONE -> 1f
                TextAnimPreset.TYPEWRITER -> rawProgress.coerceIn(0.25f, 1f)
                else -> easedOut.coerceIn(0f, 1f)
            }
            val bgColor = data.bgPillColorArgb.toInt()
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = bgColor
                alpha = ((Color.alpha(bgColor) * pillAlpha).roundToInt()).coerceIn(0, 255)
            }
            val r = data.bgPillRadiusPx.coerceAtLeast(0f)
            canvas.drawRoundRect(pillRect, r, r, bgPaint)
        }

        val anchorX = when (data.alignment) {
            0 -> cx - maxLineW * 0.5f
            2 -> cx + maxLineW * 0.5f
            else -> cx
        }

        val baseAlpha = Color.alpha(data.colorArgb.toInt())

        when (data.animPreset) {
            TextAnimPreset.NONE -> {
                lines.forEachIndexed { idx, line ->
                    val baseline = topY + idx * lineHeight - fm.ascent
                    canvas.drawText(line, anchorX, baseline, paint)
                }
            }

            TextAnimPreset.TYPEWRITER -> {
                val totalChars = lines.sumOf { it.length }.coerceAtLeast(1)
                var remaining = (totalChars * rawProgress).roundToInt().coerceIn(0, totalChars)
                lines.forEachIndexed { idx, line ->
                    val takeCount = remaining.coerceIn(0, line.length)
                    remaining = (remaining - line.length).coerceAtLeast(0)
                    val shown = line.take(takeCount)
                    val baseline = topY + idx * lineHeight - fm.ascent
                    if (shown.isNotEmpty()) {
                        canvas.drawText(shown, anchorX, baseline, paint)
                    }
                    // Subtle cursor bar while actively typing
                    if (rawProgress < 0.99f && takeCount == shown.length && remaining == 0 && (frameTime.toInt() % 6) < 4) {
                        val shownW = paint.measureText(shown)
                        val cursorX = when (data.alignment) {
                            0 -> anchorX + shownW + 4f
                            2 -> anchorX + 4f
                            else -> anchorX + shownW * 0.5f + 4f
                        }
                        val cursorPaint = Paint(paint).apply { alpha = (baseAlpha * 0.9f).toInt() }
                        canvas.drawRect(cursorX, baseline + fm.ascent * 0.85f, cursorX + 4f, baseline + fm.descent * 0.5f, cursorPaint)
                    }
                }
            }

            TextAnimPreset.WORD_POP -> {
                val allWordsCount = lines.sumOf { it.split(" ").filter { w -> w.isNotEmpty() }.size }.coerceAtLeast(1)
                var globalWordIdx = 0
                val leftAlignPaint = Paint(paint).apply { textAlign = Paint.Align.LEFT }
                val spaceW = leftAlignPaint.measureText(" ")

                lines.forEachIndexed { lineIdx, line ->
                    val words = line.split(" ").filter { it.isNotEmpty() }
                    val lineFullW = leftAlignPaint.measureText(line)
                    var curX = when (data.alignment) {
                        0 -> cx - maxLineW * 0.5f
                        2 -> cx + maxLineW * 0.5f - lineFullW
                        else -> cx - lineFullW * 0.5f
                    }
                    val baseline = topY + lineIdx * lineHeight - fm.ascent
                    for (word in words) {
                        val wordW = leftAlignPaint.measureText(word)
                        val wordStart = (globalWordIdx.toFloat() / allWordsCount) * 0.65f
                        val wordLocalP = ((rawProgress - wordStart) / 0.35f).coerceIn(0f, 1f)
                        val popScale = AnimationMath.evaluateCubicBezier(KeyframeEasing.Overshoot, wordLocalP)
                        val wordAlpha = (wordLocalP * 1.4f).coerceIn(0f, 1f)

                        if (wordAlpha > 0.01f) {
                            canvas.save()
                            val wx = curX + wordW * 0.5f
                            val wy = baseline + (fm.ascent + fm.descent) * 0.5f
                            val sc = (0.25f + 0.75f * popScale).coerceAtLeast(0.05f)
                            canvas.scale(sc, sc, wx, wy)
                            leftAlignPaint.alpha = (baseAlpha * wordAlpha).roundToInt().coerceIn(0, 255)
                            canvas.drawText(word, curX, baseline, leftAlignPaint)
                            canvas.restore()
                        }
                        curX += wordW + spaceW
                        globalWordIdx++
                    }
                }
            }

            TextAnimPreset.LINE_SLIDE_UP -> {
                val lineCount = lines.size.coerceAtLeast(1)
                lines.forEachIndexed { idx, line ->
                    val lineDelay = if (lineCount > 1) (idx.toFloat() / lineCount) * 0.35f else 0f
                    val lp = ((rawProgress - lineDelay) / (1f - lineDelay).coerceAtLeast(0.2f)).coerceIn(0f, 1f)
                    val ep = AnimationMath.evaluateCubicBezier(KeyframeEasing.EaseOut, lp)
                    val lineTop = topY + idx * lineHeight
                    val lineBottom = lineTop + lineHeight
                    val baseline = lineTop - fm.ascent + (1f - ep) * lineHeight * 1.05f

                    canvas.save()
                    // Auto-masked clean clip edge so each line slides out from an invisible edge!
                    canvas.clipRect(0f, lineTop - 4f, canvasWidth.toFloat(), lineBottom + 4f)
                    paint.alpha = (baseAlpha * ep.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
                    canvas.drawText(line, anchorX, baseline, paint)
                    canvas.restore()
                }
            }

            TextAnimPreset.TRACKING_EXPAND -> {
                paint.alpha = (baseAlpha * easedOut.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
                lines.forEachIndexed { idx, line ->
                    val baseline = topY + idx * lineHeight - fm.ascent
                    canvas.drawText(line, anchorX, baseline, paint)
                }
            }

            TextAnimPreset.BLUR_FADE_IN -> {
                val blurRadius = ((1f - easedOut) * 24f).coerceAtLeast(0f)
                paint.alpha = (baseAlpha * easedOut.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
                if (blurRadius > 0.6f) {
                    paint.maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
                }
                val gentleScale = 1f + (1f - easedOut) * 0.10f
                canvas.save()
                canvas.scale(gentleScale, gentleScale, cx, cy)
                lines.forEachIndexed { idx, line ->
                    val baseline = topY + idx * lineHeight - fm.ascent
                    canvas.drawText(line, anchorX, baseline, paint)
                }
                canvas.restore()
            }
        }
    }

    /**
     * Applies a geometric [RevealMaskState] with soft feathering and Invert support
     * onto an already-open layer inside [canvas]. Must be called inside a `saveLayer`.
     */
    fun applyRevealMask(
        canvas: Canvas,
        mask: RevealMaskState,
        canvasWidth: Int,
        canvasHeight: Int
    ) {
        if (mask.type == RevealMaskType.NONE) return
        val w = canvasWidth.toFloat()
        val h = canvasHeight.toFloat()
        val maskSave = canvas.saveLayer(
            RectF(0f, 0f, w, h),
            Paint().apply {
                xfermode = PorterDuffXfermode(
                    if (mask.invert) PorterDuff.Mode.DST_OUT else PorterDuff.Mode.DST_IN
                )
            }
        )

        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
            if (mask.featherPx > 0.8f) {
                maskFilter = BlurMaskFilter(mask.featherPx.coerceIn(1f, 90f), BlurMaskFilter.Blur.NORMAL)
            }
        }

        val cx = mask.centerX * w
        val cy = mask.centerY * h
        val mw = (mask.width * w).coerceAtLeast(6f)
        val mh = (mask.height * h).coerceAtLeast(6f)

        canvas.save()
        if (mask.angleDegrees != 0f) {
            canvas.rotate(mask.angleDegrees, cx, cy)
        }
        when (mask.type) {
            RevealMaskType.NONE -> Unit
            RevealMaskType.RECTANGLE -> {
                canvas.drawRect(cx - mw * 0.5f, cy - mh * 0.5f, cx + mw * 0.5f, cy + mh * 0.5f, maskPaint)
            }
            RevealMaskType.CIRCLE -> {
                canvas.drawOval(RectF(cx - mw * 0.5f, cy - mh * 0.5f, cx + mw * 0.5f, cy + mh * 0.5f), maskPaint)
            }
            RevealMaskType.LINEAR_WIPE -> {
                // Clean linear wipe revealing everything to the left of the wipe edge (centerX + width*0.5 - 0.5)
                val diag = kotlin.math.hypot(w, h) * 1.5f
                val edgeX = cx + (mask.width - 0.5f) * w
                canvas.drawRect(cx - diag, cy - diag, edgeX, cy + diag, maskPaint)
            }
        }
        canvas.restore()
        canvas.restoreToCount(maskSave)
    }

    private fun mapTypeface(weight: LiveTextWeight): Typeface = when (weight) {
        LiveTextWeight.LIGHT -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        LiveTextWeight.REGULAR -> Typeface.create("sans-serif", Typeface.NORMAL)
        LiveTextWeight.MEDIUM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        LiveTextWeight.BOLD -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        LiveTextWeight.BLACK -> Typeface.create("sans-serif-black", Typeface.BOLD)
    }
}
