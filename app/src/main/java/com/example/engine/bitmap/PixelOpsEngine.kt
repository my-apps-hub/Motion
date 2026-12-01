package com.example.engine.bitmap

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.example.domain.model.AdjustmentSession
import com.example.domain.model.AdjustmentType
import com.example.domain.model.LiquifyTool
import com.example.domain.model.SelectionSession
import com.example.domain.model.TransformMode
import com.example.domain.model.TransformSession
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure pixel operations engine:
 * - ColorDrop Scanline Flood Fill with live threshold
 * - Selection Masks (Rectangle, Freehand Lasso, Magic Wand BFS, Invert, Feather, Copy/Clear)
 * - Transform (Freeform, Uniform, Distort poly-to-poly, 5x5 Mesh Warp)
 * - Adjustments (HSB, Color Balance, Curves LUT, Gaussian Blur, Motion Blur, Chromatic Aberration)
 * - Liquify Displacement Fields (Push, Twirl, Pinch, Expand)
 */
object PixelOpsEngine {

    /**
     * Scanline Flood Fill for Procreate ColorDrop with tolerance [threshold] in 0f..1f.
     */
    fun floodFill(
        bitmap: Bitmap,
        startX: Int,
        startY: Int,
        fillColor: Int,
        threshold: Float,
        alphaLock: Boolean = false,
        selectionMask: Bitmap? = null
    ) {
        val w = bitmap.width
        val h = bitmap.height
        if (startX !in 0 until w || startY !in 0 until h) return

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val maskPixels = if (selectionMask != null) {
            IntArray(w * h).also { selectionMask.getPixels(it, 0, w, 0, 0, w, h) }
        } else null

        val targetColor = pixels[startY * w + startX]
        if (targetColor == fillColor) return
        if (alphaLock && Color.alpha(targetColor) == 0) return

        val maxDist = (threshold.coerceIn(0.01f, 0.98f) * 442f) // max RGBA Euclidean scale
        val visited = BooleanArray(w * h)
        val queueX = IntArray(w * h)
        val queueY = IntArray(w * h)
        var head = 0
        var tail = 0

        fun matches(idx: Int): Boolean {
            if (visited[idx]) return false
            if (maskPixels != null && Color.alpha(maskPixels[idx]) < 16) return false
            val c = pixels[idx]
            if (alphaLock && Color.alpha(c) == 0) return false
            val dr = Color.red(c) - Color.red(targetColor)
            val dg = Color.green(c) - Color.green(targetColor)
            val db = Color.blue(c) - Color.blue(targetColor)
            val da = Color.alpha(c) - Color.alpha(targetColor)
            val dist = hypot(hypot(dr.toFloat(), dg.toFloat()), hypot(db.toFloat(), da.toFloat()))
            return dist <= maxDist
        }

        queueX[tail] = startX
        queueY[tail] = startY
        tail++
        visited[startY * w + startX] = true

        while (head < tail) {
            val x = queueX[head]
            val y = queueY[head]
            head++
            val rowOffset = y * w
            pixels[rowOffset + x] = fillColor

            if (x > 0 && matches(rowOffset + x - 1)) {
                visited[rowOffset + x - 1] = true
                queueX[tail] = x - 1; queueY[tail] = y; tail++
            }
            if (x + 1 < w && matches(rowOffset + x + 1)) {
                visited[rowOffset + x + 1] = true
                queueX[tail] = x + 1; queueY[tail] = y; tail++
            }
            if (y > 0 && matches(rowOffset - w + x)) {
                visited[rowOffset - w + x] = true
                queueX[tail] = x; queueY[tail] = y - 1; tail++
            }
            if (y + 1 < h && matches(rowOffset + w + x)) {
                visited[rowOffset + w + x] = true
                queueX[tail] = x; queueY[tail] = y + 1; tail++
            }
        }

        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    // ──────────────────────────────────────────────
    // SELECTION MASKS
    // ──────────────────────────────────────────────

    fun buildRectangleMask(width: Int, height: Int, left: Float, top: Float, right: Float, bottom: Float): Bitmap {
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val l = min(left, right).coerceIn(0f, width.toFloat())
        val r = max(left, right).coerceIn(0f, width.toFloat())
        val t = min(top, bottom).coerceIn(0f, height.toFloat())
        val b = max(top, bottom).coerceIn(0f, height.toFloat())
        Canvas(mask).drawRect(l, t, r, b, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        return mask
    }

    fun buildLassoMask(width: Int, height: Int, points: List<Pair<Float, Float>>): Bitmap {
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (points.size < 3) return mask
        val path = Path().apply {
            moveTo(points.first().first, points.first().second)
            for (i in 1 until points.size) lineTo(points[i].first, points[i].second)
            close()
        }
        Canvas(mask).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        })
        return mask
    }

    fun buildMagicWandMask(source: Bitmap, seedX: Int, seedY: Int, tolerance: Float): Bitmap {
        val w = source.width
        val h = source.height
        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (seedX !in 0 until w || seedY !in 0 until h) return mask

        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        val outPixels = IntArray(w * h)
        val target = srcPixels[seedY * w + seedX]
        val maxDist = tolerance.coerceIn(0.02f, 0.95f) * 442f

        val visited = BooleanArray(w * h)
        val qx = IntArray(w * h)
        val qy = IntArray(w * h)
        var head = 0
        var tail = 0
        qx[tail] = seedX; qy[tail] = seedY; tail++
        visited[seedY * w + seedX] = true

        fun match(idx: Int): Boolean {
            if (visited[idx]) return false
            val c = srcPixels[idx]
            val dist = hypot(
                hypot((Color.red(c) - Color.red(target)).toFloat(), (Color.green(c) - Color.green(target)).toFloat()),
                hypot((Color.blue(c) - Color.blue(target)).toFloat(), (Color.alpha(c) - Color.alpha(target)).toFloat())
            )
            return dist <= maxDist
        }

        while (head < tail) {
            val x = qx[head]; val y = qy[head]; head++
            val row = y * w
            outPixels[row + x] = Color.WHITE
            if (x > 0 && match(row + x - 1)) { visited[row + x - 1] = true; qx[tail] = x - 1; qy[tail] = y; tail++ }
            if (x + 1 < w && match(row + x + 1)) { visited[row + x + 1] = true; qx[tail] = x + 1; qy[tail] = y; tail++ }
            if (y > 0 && match(row - w + x)) { visited[row - w + x] = true; qx[tail] = x; qy[tail] = y - 1; tail++ }
            if (y + 1 < h && match(row + w + x)) { visited[row + w + x] = true; qx[tail] = x; qy[tail] = y + 1; tail++ }
        }
        mask.setPixels(outPixels, 0, w, 0, 0, w, h)
        return mask
    }

    fun invertMask(mask: Bitmap): Bitmap {
        val w = mask.width
        val h = mask.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h)
        mask.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val invA = 255 - Color.alpha(px[i])
            px[i] = Color.argb(invA, 255, 255, 255)
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    fun featherMask(mask: Bitmap, radiusPx: Float): Bitmap {
        if (radiusPx <= 0.5f) return mask.copy(Bitmap.Config.ARGB_8888, true)
        return applyBoxBlur(mask, radiusPx.roundToInt().coerceIn(1, 24))
    }

    fun clearMaskedPixels(target: Bitmap, mask: Bitmap) {
        val canvas = Canvas(target)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
        canvas.drawBitmap(mask, 0f, 0f, paint)
    }

    fun copyMaskedPixels(source: Bitmap, mask: Bitmap?): Bitmap {
        val copy = source.copy(Bitmap.Config.ARGB_8888, true)
        if (mask != null) {
            val canvas = Canvas(copy)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            canvas.drawBitmap(mask, 0f, 0f, paint)
        }
        return copy
    }

    /**
     * Generates a visual Procreate-blue tint + crisp bright boundary overlay from any alpha selection mask
     * (essential for Automatic Magic Wand, Inverted, and Feathered selections).
     */
    fun buildSelectionOverlayBitmap(mask: Bitmap): Bitmap {
        val w = mask.width
        val h = mask.height
        val px = IntArray(w * h)
        val outPx = IntArray(w * h)
        mask.getPixels(px, 0, w, 0, 0, w, h)

        val tintFill = Color.argb(54, 10, 132, 255)
        val edgeBright = Color.argb(235, 255, 255, 255)
        val edgeDark = Color.argb(220, 10, 132, 255)

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val a = Color.alpha(px[row + x])
                if (a < 16) continue
                val isEdge = x == 0 || y == 0 || x == w - 1 || y == h - 1 ||
                    Color.alpha(px[row + x - 1]) < 16 ||
                    Color.alpha(px[row + x + 1]) < 16 ||
                    Color.alpha(px[row - w + x]) < 16 ||
                    Color.alpha(px[row + w + x]) < 16
                outPx[row + x] = if (isEdge) {
                    if (((x + y) / 6) % 2 == 0) edgeBright else edgeDark
                } else {
                    tintFill
                }
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPx, 0, w, 0, 0, w, h)
        }
    }

    // ──────────────────────────────────────────────
    // TRANSFORM & 5x5 MESH WARP
    // ──────────────────────────────────────────────

    fun renderTransformedBitmap(
        source: Bitmap,
        session: TransformSession,
        useHalfResProxy: Boolean = false
    ): Bitmap {
        val workSrc = if (useHalfResProxy && source.width > 640) {
            Bitmap.createScaledBitmap(source, source.width / 2, source.height / 2, true)
        } else source

        val w = workSrc.width
        val h = workSrc.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val scaleRatio = w.toFloat() / source.width.toFloat()

        when (session.mode) {
            TransformMode.WARP -> {
                val cols = 4
                val rows = 4
                val verts = FloatArray((cols + 1) * (rows + 1) * 2)
                var idx = 0
                for (r in 0..rows) {
                    for (c in 0..cols) {
                        val baseX = (c.toFloat() / cols) * w
                        val baseY = (r.toFloat() / rows) * h
                        val offset = session.warpMeshOffsets.getOrNull(r * 5 + c) ?: (0f to 0f)
                        verts[idx++] = baseX + (offset.first + session.translateX) * scaleRatio
                        verts[idx++] = baseY + (offset.second + session.translateY) * scaleRatio
                    }
                }
                canvas.drawBitmapMesh(workSrc, cols, rows, verts, 0, null, 0, paint)
            }

            TransformMode.DISTORT -> {
                val srcPts = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
                val d = session.distortOffsets
                val tx = session.translateX * scaleRatio
                val ty = session.translateY * scaleRatio
                val dstPts = floatArrayOf(
                    d[0].first * scaleRatio + tx, d[0].second * scaleRatio + ty,
                    w + d[1].first * scaleRatio + tx, d[1].second * scaleRatio + ty,
                    w + d[2].first * scaleRatio + tx, h + d[2].second * scaleRatio + ty,
                    d[3].first * scaleRatio + tx, h + d[3].second * scaleRatio + ty
                )
                val m = Matrix()
                m.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
                canvas.drawBitmap(workSrc, m, paint)
            }

            TransformMode.FREEFORM, TransformMode.UNIFORM -> {
                val cx = w * 0.5f
                val cy = h * 0.5f
                val sx = session.scaleX * (if (session.flipH) -1f else 1f)
                val sy = session.scaleY * (if (session.flipV) -1f else 1f)
                val m = Matrix().apply {
                    postScale(sx, sy, cx, cy)
                    postRotate(session.rotationDegrees, cx, cy)
                    postTranslate(session.translateX * scaleRatio, session.translateY * scaleRatio)
                }
                canvas.drawBitmap(workSrc, m, paint)
            }
        }

        return if (workSrc !== source) {
            val upscaled = Bitmap.createScaledBitmap(out, source.width, source.height, true)
            workSrc.recycle()
            out.recycle()
            upscaled
        } else {
            out
        }
    }

    // ──────────────────────────────────────────────
    // ADJUSTMENTS & PIXEL FILTERS
    // ──────────────────────────────────────────────

    fun applyAdjustment(
        source: Bitmap,
        session: AdjustmentSession,
        selectionMask: Bitmap? = null
    ): Bitmap {
        val processed = when (session.type) {
            AdjustmentType.HSB -> applyHsb(source, session.hueShift, session.saturation, session.brightness)
            AdjustmentType.COLOR_BALANCE -> applyColorBalance(source, session.redBalance, session.greenBalance, session.blueBalance)
            AdjustmentType.CURVES -> applyCurves(source, session.shadows, session.midtones, session.highlights)
            AdjustmentType.GAUSSIAN_BLUR -> applyBoxBlur(source, session.blurRadius.roundToInt().coerceIn(0, 28))
            AdjustmentType.MOTION_BLUR -> applyMotionBlur(source, session.blurRadius.roundToInt().coerceIn(0, 28), session.motionAngleDeg)
            AdjustmentType.CHROMATIC_ABERRATION -> applyChromaticAberration(source, session.chromaticShiftPx.roundToInt().coerceIn(0, 24))
            AdjustmentType.LIQUIFY -> source.copy(Bitmap.Config.ARGB_8888, true)
        }

        if (selectionMask == null) return processed

        // Clip adjustment strictly inside selection mask
        val merged = source.copy(Bitmap.Config.ARGB_8888, true)
        val maskedResult = copyMaskedPixels(processed, selectionMask)
        clearMaskedPixels(merged, selectionMask)
        Canvas(merged).drawBitmap(maskedResult, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        processed.recycle()
        maskedResult.recycle()
        return merged
    }

    private fun applyHsb(source: Bitmap, hueDeg: Float, sat: Float, bright: Float): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val cm = ColorMatrix()
        val satMatrix = ColorMatrix().apply { setSaturation(sat.coerceIn(0f, 2f)) }
        cm.postConcat(satMatrix)
        // Hue rotation approximation
        if (abs(hueDeg) > 0.5f) {
            val rad = Math.toRadians(hueDeg.toDouble())
            val cosV = cos(rad).toFloat()
            val sinV = sin(rad).toFloat()
            val lumR = 0.213f; val lumG = 0.715f; val lumB = 0.072f
            val hueMat = ColorMatrix(floatArrayOf(
                lumR + cosV * (1 - lumR) + sinV * (-lumR), lumG + cosV * (-lumG) + sinV * (-lumG), lumB + cosV * (-lumB) + sinV * (1 - lumB), 0f, 0f,
                lumR + cosV * (-lumR) + sinV * 0.143f, lumG + cosV * (1 - lumG) + sinV * 0.140f, lumB + cosV * (-lumB) + sinV * (-0.283f), 0f, 0f,
                lumR + cosV * (-lumR) + sinV * (-(1 - lumR)), lumG + cosV * (-lumG) + sinV * lumG, lumB + cosV * (1 - lumB) + sinV * lumB, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.postConcat(hueMat)
        }
        val b = bright.coerceIn(0.1f, 2.2f)
        cm.postConcat(ColorMatrix(floatArrayOf(
            b, 0f, 0f, 0f, 0f,
            0f, b, 0f, 0f, 0f,
            0f, 0f, b, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )))
        Canvas(out).drawBitmap(source, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    private fun applyColorBalance(source: Bitmap, rBal: Float, gBal: Float, bBal: Float): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val cm = ColorMatrix(floatArrayOf(
            1f + rBal * 0.45f, 0f, 0f, 0f, rBal * 42f,
            0f, 1f + gBal * 0.45f, 0f, 0f, gBal * 42f,
            0f, 0f, 1f + bBal * 0.45f, 0f, bBal * 42f,
            0f, 0f, 0f, 1f, 0f
        ))
        Canvas(out).drawBitmap(source, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    private fun applyCurves(source: Bitmap, shadows: Float, midtones: Float, highlights: Float): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)

        val lut = IntArray(256) { i ->
            val x = i / 255f
            val sWeight = (1f - x).pow(2f)
            val mWeight = 2f * x * (1f - x)
            val hWeight = x.pow(2f)
            val y = (x + shadows * sWeight + midtones * mWeight + highlights * hWeight).coerceIn(0f, 1f)
            (y * 255f).roundToInt()
        }

        for (i in px.indices) {
            val c = px[i]
            val a = Color.alpha(c)
            if (a == 0) continue
            px[i] = Color.argb(a, lut[Color.red(c)], lut[Color.green(c)], lut[Color.blue(c)])
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Fast 2-pass separable box blur approximating Gaussian Blur.
     */
    fun applyBoxBlur(source: Bitmap, radius: Int): Bitmap {
        if (radius <= 0) return source.copy(Bitmap.Config.ARGB_8888, true)
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        val tmp = IntArray(w * h)
        val dst = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)

        val r = radius.coerceIn(1, 24)
        val window = r * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (k in -r..r) {
                val c = src[row + k.coerceIn(0, w - 1)]
                sa += Color.alpha(c); sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c)
            }
            for (x in 0 until w) {
                tmp[row + x] = Color.argb(sa / window, sr / window, sg / window, sb / window)
                val outC = src[row + (x - r).coerceIn(0, w - 1)]
                val inC = src[row + (x + r + 1).coerceIn(0, w - 1)]
                sa += Color.alpha(inC) - Color.alpha(outC)
                sr += Color.red(inC) - Color.red(outC)
                sg += Color.green(inC) - Color.green(outC)
                sb += Color.blue(inC) - Color.blue(outC)
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (k in -r..r) {
                val c = tmp[k.coerceIn(0, h - 1) * w + x]
                sa += Color.alpha(c); sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c)
            }
            for (y in 0 until h) {
                dst[y * w + x] = Color.argb(sa / window, sr / window, sg / window, sb / window)
                val outC = tmp[(y - r).coerceIn(0, h - 1) * w + x]
                val inC = tmp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                sa += Color.alpha(inC) - Color.alpha(outC)
                sr += Color.red(inC) - Color.red(outC)
                sg += Color.green(inC) - Color.green(outC)
                sb += Color.blue(inC) - Color.blue(outC)
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(dst, 0, w, 0, 0, w, h)
        }
    }

    private fun applyMotionBlur(source: Bitmap, distancePx: Int, angleDeg: Float): Bitmap {
        if (distancePx <= 0) return source.copy(Bitmap.Config.ARGB_8888, true)
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rad = Math.toRadians(angleDeg.toDouble())
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val taps = 9
        val alphaPerTap = (255f / taps).roundToInt().coerceAtLeast(18)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = alphaPerTap }
        for (i in 0 until taps) {
            val offset = (i.toFloat() / (taps - 1) - 0.5f) * 2f * distancePx
            canvas.drawBitmap(source, dx * offset, dy * offset, paint)
        }
        return out
    }

    private fun applyChromaticAberration(source: Bitmap, shiftPx: Int): Bitmap {
        if (shiftPx <= 0) return source.copy(Bitmap.Config.ARGB_8888, true)
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val rC = src[row + (x - shiftPx).coerceIn(0, w - 1)]
                val gC = src[row + x]
                val bC = src[row + (x + shiftPx).coerceIn(0, w - 1)]
                val a = max(Color.alpha(gC), max(Color.alpha(rC), Color.alpha(bC)))
                dst[row + x] = Color.argb(a, Color.red(rC), Color.green(gC), Color.blue(bC))
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(dst, 0, w, 0, 0, w, h)
        }
    }

    // ──────────────────────────────────────────────
    // LIQUIFY DISPLACEMENT ENGINE (PUSH / TWIRL / PINCH / EXPAND)
    // ──────────────────────────────────────────────

    fun applyLiquifyStamp(
        bitmap: Bitmap,
        cx: Float,
        cy: Float,
        dx: Float,
        dy: Float,
        radius: Float,
        strength: Float,
        tool: LiquifyTool,
        selectionMask: Bitmap? = null
    ) {
        val w = bitmap.width
        val h = bitmap.height
        val r = radius.coerceIn(14f, min(w, h) * 0.45f)
        val x0 = (cx - r).toInt().coerceIn(0, w - 1)
        val y0 = (cy - r).toInt().coerceIn(0, h - 1)
        val x1 = (cx + r).toInt().coerceIn(0, w - 1)
        val y1 = (cy + r).toInt().coerceIn(0, h - 1)
        val bw = x1 - x0 + 1
        val bh = y1 - y0 + 1
        if (bw <= 2 || bh <= 2) return

        val src = IntArray(bw * bh)
        val dst = IntArray(bw * bh)
        bitmap.getPixels(src, 0, bw, x0, y0, bw, bh)

        val maskPatch = if (selectionMask != null && !selectionMask.isRecycled &&
            selectionMask.width == w && selectionMask.height == h
        ) {
            IntArray(bw * bh).also { selectionMask.getPixels(it, 0, bw, x0, y0, bw, bh) }
        } else null

        val str = strength.coerceIn(0.05f, 1f)

        for (py in 0 until bh) {
            val gy = (y0 + py).toFloat()
            val relY = gy - cy
            val row = py * bw
            for (px in 0 until bw) {
                val idx = row + px
                val gx = (x0 + px).toFloat()
                val relX = gx - cx
                val dist = hypot(relX, relY)
                if (dist >= r || (maskPatch != null && Color.alpha(maskPatch[idx]) < 16)) {
                    dst[idx] = src[idx]
                    continue
                }
                val falloff = (1f - (dist / r)).pow(2f)
                val sx: Float
                val sy: Float
                when (tool) {
                    LiquifyTool.PUSH -> {
                        sx = gx - dx * falloff * str * 1.4f
                        sy = gy - dy * falloff * str * 1.4f
                    }
                    LiquifyTool.TWIRL -> {
                        val angle = falloff * str * 0.55f
                        val c = cos(angle)
                        val s = sin(angle)
                        sx = cx + relX * c - relY * s
                        sy = cy + relX * s + relY * c
                    }
                    LiquifyTool.PINCH -> {
                        val scale = 1f + falloff * str * 0.45f
                        sx = cx + relX * scale
                        sy = cy + relY * scale
                    }
                    LiquifyTool.EXPAND -> {
                        val scale = (1f - falloff * str * 0.40f).coerceAtLeast(0.25f)
                        sx = cx + relX * scale
                        sy = cy + relY * scale
                    }
                }
                // Bilinear sub-pixel sampling for buttery-smooth deformation
                val lx = (sx - x0).coerceIn(0f, (bw - 1).toFloat())
                val ly = (sy - y0).coerceIn(0f, (bh - 1).toFloat())
                val ix0 = lx.toInt().coerceIn(0, bw - 1)
                val iy0 = ly.toInt().coerceIn(0, bh - 1)
                val ix1 = (ix0 + 1).coerceAtMost(bw - 1)
                val iy1 = (iy0 + 1).coerceAtMost(bh - 1)
                val fx = lx - ix0
                val fy = ly - iy0

                val c00 = src[iy0 * bw + ix0]
                val c10 = src[iy0 * bw + ix1]
                val c01 = src[iy1 * bw + ix0]
                val c11 = src[iy1 * bw + ix1]

                val w00 = (1f - fx) * (1f - fy)
                val w10 = fx * (1f - fy)
                val w01 = (1f - fx) * fy
                val w11 = fx * fy

                val a = (Color.alpha(c00) * w00 + Color.alpha(c10) * w10 + Color.alpha(c01) * w01 + Color.alpha(c11) * w11).roundToInt().coerceIn(0, 255)
                val rr = (Color.red(c00) * w00 + Color.red(c10) * w10 + Color.red(c01) * w01 + Color.red(c11) * w11).roundToInt().coerceIn(0, 255)
                val gg = (Color.green(c00) * w00 + Color.green(c10) * w10 + Color.green(c01) * w01 + Color.green(c11) * w11).roundToInt().coerceIn(0, 255)
                val bb = (Color.blue(c00) * w00 + Color.blue(c10) * w10 + Color.blue(c01) * w01 + Color.blue(c11) * w11).roundToInt().coerceIn(0, 255)
                dst[idx] = Color.argb(a, rr, gg, bb)
            }
        }
        bitmap.setPixels(dst, 0, bw, x0, y0, bw, bh)
    }
}
