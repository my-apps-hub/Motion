package com.example.engine.bitmap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.domain.model.BrushDabShape
import com.example.domain.model.DrawingGuideConfig
import com.example.domain.model.DrawingGuideType
import com.example.domain.model.StudioBrush
import com.example.domain.model.SymmetryMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * High-performance Procreate-style Brush, Smudge, Symmetry, QuickShape & Preview Thumbnail Engine.
 */
object BrushRenderEngine {

    data class LiveStrokeSample(
        val x: Float,
        val y: Float,
        val pressure: Float = 1f,
        val velocity: Float = 0f
    )

    /**
     * Exponential Moving Average StreamLine stabilizer.
     */
    fun stabilizePoint(
        prevX: Float,
        prevY: Float,
        rawX: Float,
        rawY: Float,
        streamline: Float
    ): Pair<Float, Float> {
        val alpha = (1f - streamline.coerceIn(0f, 0.92f) * 0.85f).coerceIn(0.08f, 1f)
        val sx = prevX + (rawX - prevX) * alpha
        val sy = prevY + (rawY - prevY) * alpha
        return sx to sy
    }

    /**
     * Stamps a single brush segment from [p0] to [p1] onto [targetBitmap], respecting:
     * - Brush dab shape, spacing, jitter, grain, taper, hardness
     * - Eraser mode (PorterDuff.Mode.CLEAR)
     * - Alpha Lock (PorterDuff.Mode.SRC_ATOP)
     * - Optional Selection alpha mask
     * - Assisted Symmetry mirroring (Vertical, Horizontal, Quadrant, Radial 8x)
     */
    fun drawSegment(
        targetBitmap: Bitmap,
        p0: LiveStrokeSample,
        p1: LiveStrokeSample,
        brush: StudioBrush,
        sizeFraction: Float,
        opacity: Float,
        colorArgb: Int,
        isEraser: Boolean,
        alphaLock: Boolean,
        guideConfig: DrawingGuideConfig,
        selectionMask: Bitmap?
    ) {
        val pairs = buildSymmetrySegments(
            p0 = p0,
            p1 = p1,
            width = targetBitmap.width.toFloat(),
            height = targetBitmap.height.toFloat(),
            guideConfig = guideConfig
        )

        val baseSize = brush.sizePx(sizeFraction)
        val stepPx = max(1.2f, baseSize * brush.spacing.coerceIn(0.03f, 0.65f))
        val canvas = Canvas(targetBitmap)

        val saveLayerCount = if (selectionMask != null && !isEraser) {
            canvas.saveLayer(0f, 0f, targetBitmap.width.toFloat(), targetBitmap.height.toFloat(), null)
        } else {
            -1
        }

        val dabPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colorArgb
            if (isEraser) {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            } else if (alphaLock) {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            }
        }

        for ((start, end) in pairs) {
            val dx = end.x - start.x
            val dy = end.y - start.y
            val dist = hypot(dx, dy)
            val steps = max(1, (dist / stepPx).toInt())
            val strokeAngle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

            for (i in 0..steps) {
                val t = if (steps == 0) 1f else i.toFloat() / steps.toFloat()
                val rawX = start.x + dx * t
                val rawY = start.y + dy * t
                val pressure = (start.pressure + (end.pressure - start.pressure) * t).coerceIn(0.15f, 1.4f)
                val velFactor = (1f - (end.velocity / 4500f) * brush.taper * 0.45f).coerceIn(0.35f, 1f)
                val radius = max(0.8f, (baseSize * 0.5f) * pressure * velFactor)

                val seed = ((rawX * 17f + rawY * 31f).toInt())
                val rng = Random(seed)
                val jitterPx = brush.jitter * baseSize * 0.65f
                val x = rawX + if (jitterPx > 0.5f) (rng.nextFloat() - 0.5f) * 2f * jitterPx else 0f
                val y = rawY + if (jitterPx > 0.5f) (rng.nextFloat() - 0.5f) * 2f * jitterPx else 0f

                // Selection hit-test fast path for erasers & direct draws
                if (selectionMask != null) {
                    val mx = x.toInt().coerceIn(0, selectionMask.width - 1)
                    val my = y.toInt().coerceIn(0, selectionMask.height - 1)
                    if (Color.alpha(selectionMask.getPixel(mx, my)) < 12) continue
                }

                val grainAlphaMod = if (brush.grain > 0.05f) {
                    1f - brush.grain * 0.45f * rng.nextFloat()
                } else 1f

                val dabAlpha = (opacity * brush.defaultOpacity * grainAlphaMod * 255f)
                    .toInt()
                    .coerceIn(4, 255)
                dabPaint.alpha = dabAlpha

                renderDab(
                    canvas = canvas,
                    paint = dabPaint,
                    shape = brush.dabShape,
                    x = x,
                    y = y,
                    radius = radius,
                    hardness = brush.hardness,
                    angleDeg = brush.angleDegrees + strokeAngle * 0.15f,
                    colorArgb = colorArgb,
                    isEraser = isEraser,
                    rng = rng
                )
            }
        }

        if (saveLayerCount >= 0 && selectionMask != null) {
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            canvas.drawBitmap(selectionMask, 0f, 0f, maskPaint)
            canvas.restoreToCount(saveLayerCount)
        }
    }

    /**
     * Real Pixel Smudge Engine: Picks up existing canvas pigment from [p0] and drags/blends it
     * along the segment to [p1] with soft radial falloff controlled by [brush.smudgeStrength].
     * Respects Assisted Symmetry mirroring, Alpha Lock, brush grain, and active Selection Mask.
     */
    fun smudgeSegment(
        targetBitmap: Bitmap,
        p0: LiveStrokeSample,
        p1: LiveStrokeSample,
        brush: StudioBrush,
        sizeFraction: Float,
        opacity: Float,
        alphaLock: Boolean = false,
        guideConfig: DrawingGuideConfig = DrawingGuideConfig(enabled = false),
        selectionMask: Bitmap? = null
    ) {
        val pairs = buildSymmetrySegments(
            p0 = p0,
            p1 = p1,
            width = targetBitmap.width.toFloat(),
            height = targetBitmap.height.toFloat(),
            guideConfig = guideConfig
        )
        val radius = max(4f, brush.sizePx(sizeFraction) * 0.5f).toInt()
        val diameter = radius * 2
        val strength = (brush.smudgeStrength * opacity).coerceIn(0.15f, 0.94f)
        val canvas = Canvas(targetBitmap)

        val stampBmp = Bitmap.createBitmap(diameter, diameter, Bitmap.Config.ARGB_8888)
        val stampCanvas = Canvas(stampBmp)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            val midAlpha = (210 * (1f - brush.grain * 0.35f)).toInt().coerceIn(90, 230)
            shader = RadialGradient(
                radius.toFloat(),
                radius.toFloat(),
                radius.toFloat(),
                intArrayOf(Color.WHITE, Color.argb(midAlpha, 255, 255, 255), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (strength * 255f).toInt().coerceIn(28, 240)
            if (alphaLock) {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            }
        }

        val bmpW = targetBitmap.width
        val bmpH = targetBitmap.height

        for ((start, end) in pairs) {
            val dx = end.x - start.x
            val dy = end.y - start.y
            val dist = hypot(dx, dy)
            if (dist < 0.6f) continue

            val step = max(1.8f, radius * 0.28f)
            val steps = max(1, (dist / step).toInt())

            var srcX = start.x
            var srcY = start.y
            for (i in 1..steps) {
                val t = i.toFloat() / steps.toFloat()
                val dstX = start.x + dx * t
                val dstY = start.y + dy * t

                if (selectionMask != null) {
                    val mx = dstX.toInt().coerceIn(0, selectionMask.width - 1)
                    val my = dstY.toInt().coerceIn(0, selectionMask.height - 1)
                    if (Color.alpha(selectionMask.getPixel(mx, my)) < 12) {
                        srcX = dstX
                        srcY = dstY
                        continue
                    }
                }

                val srcLeft = (srcX - radius).toInt()
                val srcTop = (srcY - radius).toInt()
                val clampedL = srcLeft.coerceIn(0, (bmpW - 1).coerceAtLeast(0))
                val clampedT = srcTop.coerceIn(0, (bmpH - 1).coerceAtLeast(0))
                val clampedR = (srcLeft + diameter).coerceIn(clampedL + 1, bmpW)
                val clampedB = (srcTop + diameter).coerceIn(clampedT + 1, bmpH)
                if (clampedR <= clampedL || clampedB <= clampedT) {
                    srcX = dstX
                    srcY = dstY
                    continue
                }

                val dstOffsetX = clampedL - srcLeft
                val dstOffsetY = clampedT - srcTop
                stampBmp.eraseColor(Color.TRANSPARENT)
                stampCanvas.drawBitmap(
                    targetBitmap,
                    android.graphics.Rect(clampedL, clampedT, clampedR, clampedB),
                    android.graphics.Rect(dstOffsetX, dstOffsetY, dstOffsetX + (clampedR - clampedL), dstOffsetY + (clampedB - clampedT)),
                    null
                )
                stampCanvas.drawRect(0f, 0f, diameter.toFloat(), diameter.toFloat(), maskPaint)
                canvas.drawBitmap(stampBmp, dstX - radius, dstY - radius, blendPaint)

                srcX = dstX
                srcY = dstY
            }
        }
        stampBmp.recycle()
    }

    private fun renderDab(
        canvas: Canvas,
        paint: Paint,
        shape: BrushDabShape,
        x: Float,
        y: Float,
        radius: Float,
        hardness: Float,
        angleDeg: Float,
        colorArgb: Int,
        isEraser: Boolean,
        rng: Random
    ) {
        when (shape) {
            BrushDabShape.ROUND_HARD -> {
                paint.shader = null
                canvas.drawCircle(x, y, radius, paint)
            }

            BrushDabShape.ROUND_SOFT -> {
                if (!isEraser) {
                    val alpha = paint.alpha
                    val centerColor = Color.argb(alpha, Color.red(colorArgb), Color.green(colorArgb), Color.blue(colorArgb))
                    val edgeColor = Color.argb(0, Color.red(colorArgb), Color.green(colorArgb), Color.blue(colorArgb))
                    paint.shader = RadialGradient(
                        x, y, max(1f, radius),
                        intArrayOf(centerColor, centerColor, edgeColor),
                        floatArrayOf(0f, hardness.coerceIn(0.05f, 0.85f), 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(x, y, radius, paint)
                paint.shader = null
            }

            BrushDabShape.PENCIL_GRAIN -> {
                paint.shader = null
                val specks = max(3, (radius * 0.9f).toInt().coerceAtMost(14))
                for (s in 0 until specks) {
                    val a = rng.nextFloat() * (2f * PI.toFloat())
                    val r = radius * rng.nextFloat()
                    canvas.drawCircle(x + cos(a) * r, y + sin(a) * r, max(0.7f, radius * 0.32f), paint)
                }
            }

            BrushDabShape.CALLIGRAPHY_FLAT -> {
                paint.shader = null
                canvas.save()
                canvas.rotate(angleDeg, x, y)
                canvas.drawOval(RectF(x - radius, y - radius * 0.34f, x + radius, y + radius * 0.34f), paint)
                canvas.restore()
            }

            BrushDabShape.BRISTLE_FLAT -> {
                paint.shader = null
                canvas.save()
                canvas.rotate(angleDeg, x, y)
                val bristles = 5
                for (b in 0 until bristles) {
                    val frac = (b.toFloat() / (bristles - 1) - 0.5f) * 2f
                    val by = y + frac * radius * 0.7f
                    canvas.drawOval(RectF(x - radius * 0.95f, by - radius * 0.22f, x + radius * 0.95f, by + radius * 0.22f), paint)
                }
                canvas.restore()
            }

            BrushDabShape.CHARCOAL_ROUGH -> {
                paint.shader = null
                val grains = max(5, (radius * 1.1f).toInt().coerceAtMost(18))
                for (g in 0 until grains) {
                    val a = rng.nextFloat() * (2f * PI.toFloat())
                    val r = radius * (0.2f + 0.8f * rng.nextFloat())
                    val dotR = max(0.9f, radius * (0.18f + 0.22f * rng.nextFloat()))
                    canvas.drawCircle(x + cos(a) * r, y + sin(a) * r, dotR, paint)
                }
            }

            BrushDabShape.SPLATTER_TEXTURE -> {
                paint.shader = null
                val drops = max(4, (radius * 0.65f).toInt().coerceAtMost(14))
                for (d in 0 until drops) {
                    val a = rng.nextFloat() * (2f * PI.toFloat())
                    val r = radius * (0.15f + 1.15f * rng.nextFloat())
                    val dotR = max(0.8f, radius * (0.08f + 0.18f * rng.nextFloat()))
                    canvas.drawCircle(x + cos(a) * r, y + sin(a) * r, dotR, paint)
                }
            }
        }
    }

    private fun buildSymmetrySegments(
        p0: LiveStrokeSample,
        p1: LiveStrokeSample,
        width: Float,
        height: Float,
        guideConfig: DrawingGuideConfig
    ): List<Pair<LiveStrokeSample, LiveStrokeSample>> {
        val base = p0 to p1
        if (!guideConfig.enabled || !guideConfig.assistedDrawing || guideConfig.type != DrawingGuideType.SYMMETRY) {
            return listOf(base)
        }
        val cx = width * 0.5f
        val cy = height * 0.5f
        return when (guideConfig.symmetryMode) {
            SymmetryMode.VERTICAL -> listOf(
                base,
                p0.copy(x = width - p0.x) to p1.copy(x = width - p1.x)
            )
            SymmetryMode.HORIZONTAL -> listOf(
                base,
                p0.copy(y = height - p0.y) to p1.copy(y = height - p1.y)
            )
            SymmetryMode.QUADRANT -> listOf(
                base,
                p0.copy(x = width - p0.x) to p1.copy(x = width - p1.x),
                p0.copy(y = height - p0.y) to p1.copy(y = height - p1.y),
                p0.copy(x = width - p0.x, y = height - p0.y) to p1.copy(x = width - p1.x, y = height - p1.y)
            )
            SymmetryMode.RADIAL -> {
                val slices = 8
                (0 until slices).map { i ->
                    val theta = (i.toFloat() / slices) * (2f * PI.toFloat())
                    rotateSample(p0, cx, cy, theta) to rotateSample(p1, cx, cy, theta)
                }
            }
        }
    }

    private fun rotateSample(s: LiveStrokeSample, cx: Float, cy: Float, rad: Float): LiveStrokeSample {
        val dx = s.x - cx
        val dy = s.y - cy
        val c = cos(rad)
        val sn = sin(rad)
        return s.copy(x = cx + dx * c - dy * sn, y = cy + dx * sn + dy * c)
    }

    /**
     * QuickShape Recognizer (400ms stationary hold):
     * Classifies raw stroke points into Line, Circle, Ellipse, Rectangle, or Triangle and renders
     * crisp geometric strokes onto [targetBitmap]. Returns the human-readable shape label.
     */
    fun trySnapQuickShape(
        targetBitmap: Bitmap,
        rawPoints: List<LiveStrokeSample>,
        brush: StudioBrush,
        sizeFraction: Float,
        opacity: Float,
        colorArgb: Int,
        alphaLock: Boolean,
        guideConfig: DrawingGuideConfig,
        selectionMask: Bitmap?
    ): String? {
        if (rawPoints.size < 6) return null
        val first = rawPoints.first()
        val last = rawPoints.last()
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var totalLen = 0f

        for (i in rawPoints.indices) {
            val pt = rawPoints[i]
            minX = min(minX, pt.x)
            maxX = max(maxX, pt.x)
            minY = min(minY, pt.y)
            maxY = max(maxY, pt.y)
            if (i > 0) {
                totalLen += hypot(pt.x - rawPoints[i - 1].x, pt.y - rawPoints[i - 1].y)
            }
        }
        if (totalLen < 24f) return null

        val chord = hypot(last.x - first.x, last.y - first.y)
        val bboxW = (maxX - minX).coerceAtLeast(1f)
        val bboxH = (maxY - minY).coerceAtLeast(1f)
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val closed = chord < max(bboxW, bboxH) * 0.38f

        val snappedPoints: List<LiveStrokeSample>
        val label: String

        if (!closed && chord / totalLen > 0.80f) {
            label = "QuickShape Line"
            snappedPoints = listOf(first, last)
        } else if (closed) {
            // Measure radial variance to distinguish Circle/Ellipse vs Rectangle/Triangle
            val rx = bboxW * 0.5f
            val ry = bboxH * 0.5f
            var radialErrSum = 0f
            for (pt in rawPoints) {
                val nx = (pt.x - cx) / rx
                val ny = (pt.y - cy) / ry
                radialErrSum += abs(hypot(nx, ny) - 1f)
            }
            val meanRadialErr = radialErrSum / rawPoints.size

            // Count sharp corners for Triangle vs Rectangle
            val corners = countCorners(rawPoints)
            when {
                meanRadialErr < 0.18f -> {
                    val aspect = min(rx, ry) / max(rx, ry)
                    val isCircle = aspect > 0.82f
                    val useRx = if (isCircle) (rx + ry) * 0.5f else rx
                    val useRy = if (isCircle) useRx else ry
                    label = if (isCircle) "QuickShape Circle" else "QuickShape Ellipse"
                    snappedPoints = (0..48).map { idx ->
                        val a = (idx / 48f) * (2f * PI.toFloat())
                        LiveStrokeSample(cx + cos(a) * useRx, cy + sin(a) * useRy, 0.85f)
                    }
                }
                corners <= 3 -> {
                    label = "QuickShape Triangle"
                    snappedPoints = listOf(
                        LiveStrokeSample(cx, minY, 0.85f),
                        LiveStrokeSample(maxX, maxY, 0.85f),
                        LiveStrokeSample(minX, maxY, 0.85f),
                        LiveStrokeSample(cx, minY, 0.85f)
                    )
                }
                else -> {
                    label = "QuickShape Rectangle"
                    snappedPoints = listOf(
                        LiveStrokeSample(minX, minY, 0.85f),
                        LiveStrokeSample(maxX, minY, 0.85f),
                        LiveStrokeSample(maxX, maxY, 0.85f),
                        LiveStrokeSample(minX, maxY, 0.85f),
                        LiveStrokeSample(minX, minY, 0.85f)
                    )
                }
            }
        } else {
            // Open curved arc -> snap clean line
            label = "QuickShape Line"
            snappedPoints = listOf(first, last)
        }

        for (i in 0 until snappedPoints.size - 1) {
            drawSegment(
                targetBitmap = targetBitmap,
                p0 = snappedPoints[i],
                p1 = snappedPoints[i + 1],
                brush = brush,
                sizeFraction = sizeFraction,
                opacity = opacity,
                colorArgb = colorArgb,
                isEraser = false,
                alphaLock = alphaLock,
                guideConfig = guideConfig,
                selectionMask = selectionMask
            )
        }
        return label
    }

    private fun countCorners(pts: List<LiveStrokeSample>): Int {
        if (pts.size < 10) return 4
        val step = max(2, pts.size / 16)
        var sharpTurns = 0
        var lastTurnIdx = -step
        for (i in step until pts.size - step step step) {
            val v1x = pts[i].x - pts[i - step].x
            val v1y = pts[i].y - pts[i - step].y
            val v2x = pts[i + step].x - pts[i].x
            val v2y = pts[i + step].y - pts[i].y
            val m1 = hypot(v1x, v1y)
            val m2 = hypot(v2x, v2y)
            if (m1 > 4f && m2 > 4f) {
                val dot = (v1x * v2x + v1y * v2y) / (m1 * m2)
                if (dot < 0.45f && i - lastTurnIdx > step) {
                    sharpTurns++
                    lastTurnIdx = i
                }
            }
        }
        return sharpTurns.coerceIn(3, 4)
    }

    /**
     * Generates a real curved S-stroke preview thumbnail Bitmap for the 2-column Brush Library.
     */
    fun generateBrushPreviewBitmap(
        brush: StudioBrush,
        width: Int = 280,
        height: Int = 58,
        inkColor: Int = Color.WHITE
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pts = (0..36).map { i ->
            val t = i / 36f
            val x = 18f + t * (width - 36f)
            val y = height * 0.5f + sin(t * PI.toFloat() * 2f) * (height * 0.27f)
            val pressure = (sin(t * PI.toFloat()) * 0.85f + 0.18f).coerceIn(0.18f, 1.0f)
            LiveStrokeSample(x, y, pressure)
        }
        val previewSize = (brush.defaultSizeFraction * 0.72f).coerceIn(0.08f, 0.30f)
        for (i in 0 until pts.size - 1) {
            drawSegment(
                targetBitmap = bmp,
                p0 = pts[i],
                p1 = pts[i + 1],
                brush = brush,
                sizeFraction = previewSize,
                opacity = 1f,
                colorArgb = inkColor,
                isEraser = false,
                alphaLock = false,
                guideConfig = DrawingGuideConfig(enabled = false),
                selectionMask = null
            )
        }
        return bmp
    }
}
