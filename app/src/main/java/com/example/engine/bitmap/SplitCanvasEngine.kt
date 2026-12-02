package com.example.engine.bitmap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.domain.model.BackgroundMode
import com.example.domain.model.BackgroundStyle
import com.example.domain.model.SplitCanvasConfig
import com.example.domain.model.SplitCanvasPreset
import com.example.domain.model.SplitDividerLine
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Pure-Kotlin geometric Smart Canvas Split & Background Studio engine:
 * - Uses Sutherland-Hodgman half-plane polygon clipping to partition the canvas into
 *   exact convex polygons for ANY combination of vertical, horizontal, diagonal, or custom lines.
 * - Deterministic zone signature keys allow Stylus ColorDrop to fill ONLY the tapped zone
 *   with razor-sharp anti-aliased edges, and colored zones stay attached when divider handles move!
 */
object SplitCanvasEngine {

    data class Pt(val x: Float, val y: Float)

    data class SplitZonePolygon(
        val zoneKey: String,
        val vertices: List<Pt>
    )

    /**
     * Generates clean 1-tap Split Canvas divider presets in normalized [0..1] stage coordinates.
     */
    fun buildPresetDividers(preset: SplitCanvasPreset): List<SplitDividerLine> = when (preset) {
        SplitCanvasPreset.TWO_VERTICAL -> listOf(
            SplitDividerLine("split_v1", 0.5f, 0f, 0.5f, 1f)
        )
        SplitCanvasPreset.TWO_HORIZONTAL -> listOf(
            SplitDividerLine("split_h1", 0f, 0.5f, 1f, 0.5f)
        )
        SplitCanvasPreset.DIAGONAL -> listOf(
            SplitDividerLine("split_d1", 0.08f, 0.92f, 0.92f, 0.08f)
        )
        SplitCanvasPreset.THREE_COLUMNS -> listOf(
            SplitDividerLine("split_c1", 1f / 3f, 0f, 1f / 3f, 1f),
            SplitDividerLine("split_c2", 2f / 3f, 0f, 2f / 3f, 1f)
        )
        SplitCanvasPreset.THREE_ROWS -> listOf(
            SplitDividerLine("split_r1", 0f, 1f / 3f, 1f, 1f / 3f),
            SplitDividerLine("split_r2", 0f, 2f / 3f, 1f, 2f / 3f)
        )
        SplitCanvasPreset.FOUR_QUADRANTS -> listOf(
            SplitDividerLine("split_qv", 0.5f, 0f, 0.5f, 1f),
            SplitDividerLine("split_qh", 0f, 0.5f, 1f, 0.5f)
        )
    }

    /**
     * Default vibrant harmonious starter zone colors for instant visual polish on 1-tap split presets.
     */
    fun defaultZonePalette(): List<Long> = listOf(
        0xFF1A2238L,
        0xFF0A84FFL,
        0xFFFF375FL,
        0xFFFF9F0AL,
        0xFF30D158L,
        0xFFBF5AF2L,
        0xFF64D2FFL,
        0xFFFFD60AL
    )

    /**
     * Computes exact signed side of point (px, py) relative to directed line (ax,ay)->(bx,by).
     */
    fun signedLineSide(ax: Float, ay: Float, bx: Float, by: Float, px: Float, py: Float): Float {
        return (bx - ax) * (py - ay) - (by - ay) * (px - ax)
    }

    /**
     * Returns the deterministic zone key (e.g. "+-" for 2 lines) containing stage point (canvasX, canvasY).
     */
    fun findZoneKeyAt(
        lines: List<SplitDividerLine>,
        canvasX: Float,
        canvasY: Float,
        canvasWidth: Float,
        canvasHeight: Float
    ): String {
        if (lines.isEmpty()) return "root"
        val sb = StringBuilder(lines.size)
        for (line in lines) {
            val ax = line.x1 * canvasWidth
            val ay = line.y1 * canvasHeight
            val bx = line.x2 * canvasWidth
            val by = line.y2 * canvasHeight
            val side = signedLineSide(ax, ay, bx, by, canvasX, canvasY)
            sb.append(if (side >= 0f) '+' else '-')
        }
        return sb.toString()
    }

    /**
     * Computes all non-empty convex split zone polygons by recursively clipping the stage rectangle
     * against both half-planes of every divider line (Sutherland-Hodgman algorithm).
     */
    fun computeSplitZones(
        lines: List<SplitDividerLine>,
        canvasWidth: Float,
        canvasHeight: Float
    ): List<SplitZonePolygon> {
        val initial = listOf(
            SplitZonePolygon(
                zoneKey = if (lines.isEmpty()) "root" else "",
                vertices = listOf(
                    Pt(0f, 0f),
                    Pt(canvasWidth, 0f),
                    Pt(canvasWidth, canvasHeight),
                    Pt(0f, canvasHeight)
                )
            )
        )
        if (lines.isEmpty()) return initial

        var zones = initial
        for (line in lines) {
            val ax = line.x1 * canvasWidth
            val ay = line.y1 * canvasHeight
            val bx = line.x2 * canvasWidth
            val by = line.y2 * canvasHeight
            if (hypot(bx - ax, by - ay) < 1e-3f) continue

            val nextZones = ArrayList<SplitZonePolygon>(zones.size * 2)
            for (z in zones) {
                val posPoly = clipPolygonHalfPlane(z.vertices, ax, ay, bx, by, keepPositive = true)
                if (posPoly.size >= 3 && polygonArea(posPoly) > 4f) {
                    nextZones.add(SplitZonePolygon(z.zoneKey + "+", posPoly))
                }
                val negPoly = clipPolygonHalfPlane(z.vertices, ax, ay, bx, by, keepPositive = false)
                if (negPoly.size >= 3 && polygonArea(negPoly) > 4f) {
                    nextZones.add(SplitZonePolygon(z.zoneKey + "-", negPoly))
                }
            }
            zones = nextZones
        }
        return zones
    }

    /**
     * Extends a divider line defined by (x1,y1)-(x2,y2) in stage coordinates to the full canvas boundary
     * so drawn divider strokes span cleanly from edge to edge with zero gaps.
     */
    fun clipInfiniteLineToCanvas(
        line: SplitDividerLine,
        canvasWidth: Float,
        canvasHeight: Float
    ): Pair<Pt, Pt>? {
        val ax = line.x1 * canvasWidth
        val ay = line.y1 * canvasHeight
        val bx = line.x2 * canvasWidth
        val by = line.y2 * canvasHeight
        val dx = bx - ax
        val dy = by - ay
        if (hypot(dx, dy) < 1e-3f) return null

        val hits = ArrayList<Pt>(4)
        fun addIfUnique(x: Float, y: Float) {
            if (x < -0.5f || x > canvasWidth + 0.5f || y < -0.5f || y > canvasHeight + 0.5f) return
            val cx = x.coerceIn(0f, canvasWidth)
            val cy = y.coerceIn(0f, canvasHeight)
            if (hits.none { hypot(it.x - cx, it.y - cy) < 1f }) {
                hits.add(Pt(cx, cy))
            }
        }

        if (abs(dx) > 1e-5f) {
            val tLeft = (0f - ax) / dx
            addIfUnique(0f, ay + tLeft * dy)
            val tRight = (canvasWidth - ax) / dx
            addIfUnique(canvasWidth, ay + tRight * dy)
        }
        if (abs(dy) > 1e-5f) {
            val tTop = (0f - ay) / dy
            addIfUnique(ax + tTop * dx, 0f)
            val tBottom = (canvasHeight - ay) / dy
            addIfUnique(ax + tBottom * dx, canvasHeight)
        }
        return if (hits.size >= 2) hits[0] to hits[1] else null
    }

    private fun clipPolygonHalfPlane(
        poly: List<Pt>,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        keepPositive: Boolean
    ): List<Pt> {
        if (poly.isEmpty()) return emptyList()
        val out = ArrayList<Pt>(poly.size + 2)
        val n = poly.size
        for (i in 0 until n) {
            val curr = poly[i]
            val prev = poly[(i + n - 1) % n]
            val dCurr = signedLineSide(ax, ay, bx, by, curr.x, curr.y).let { if (keepPositive) it else -it }
            val dPrev = signedLineSide(ax, ay, bx, by, prev.x, prev.y).let { if (keepPositive) it else -it }
            val currIn = dCurr >= -1e-4f
            val prevIn = dPrev >= -1e-4f

            if (currIn != prevIn) {
                val denom = dPrev - dCurr
                if (abs(denom) > 1e-6f) {
                    val t = (dPrev / denom).coerceIn(0f, 1f)
                    out.add(Pt(prev.x + (curr.x - prev.x) * t, prev.y + (curr.y - prev.y) * t))
                }
            }
            if (currIn) {
                out.add(curr)
            }
        }
        return out
    }

    private fun polygonArea(poly: List<Pt>): Float {
        var sum = 0f
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) * 0.5f
    }

    // ──────────────────────────────────────────────
    // ANDROID CANVAS RENDERING (LIVE PREVIEW + EXPORT)
    // ──────────────────────────────────────────────

    /**
     * Renders [BackgroundStyle] onto [canvas] (Solid, Linear/Radial Gradient, or Anti-Aliased Split Zones).
     * Shared 1:1 between live Compose preview and MP4 / GIF / PNG export.
     */
    fun renderBackgroundStyle(
        canvas: Canvas,
        style: BackgroundStyle,
        fallbackColorArgb: Long,
        width: Int,
        height: Int
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        when (style.mode) {
            BackgroundMode.SOLID -> {
                canvas.drawColor(style.solidColorArgb.toInt())
            }

            BackgroundMode.LINEAR_GRADIENT -> {
                val cols = style.gradientColors.map { it.toInt() }.ifEmpty {
                    listOf(fallbackColorArgb.toInt(), 0xFF0A84FF.toInt())
                }.let { if (it.size == 1) listOf(it[0], it[0]) else it }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        style.gradientStartX * w,
                        style.gradientStartY * h,
                        style.gradientEndX * w,
                        style.gradientEndY * h,
                        cols.toIntArray(),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, paint)
            }

            BackgroundMode.RADIAL_GRADIENT -> {
                val cols = style.gradientColors.map { it.toInt() }.ifEmpty {
                    listOf(fallbackColorArgb.toInt(), 0xFF0A84FF.toInt())
                }.let { if (it.size == 1) listOf(it[0], it[0]) else it }
                val cx = style.gradientStartX * w
                val cy = style.gradientStartY * h
                val radius = hypot(
                    (style.gradientEndX - style.gradientStartX) * w,
                    (style.gradientEndY - style.gradientStartY) * h
                ).coerceAtLeast(max(w, h) * 0.12f)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx,
                        cy,
                        radius,
                        cols.toIntArray(),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, paint)
            }

            BackgroundMode.SPLIT_ZONES -> {
                canvas.drawColor(style.solidColorArgb.toInt())
                renderSplitZones(
                    canvas = canvas,
                    config = style.splitConfig,
                    fallbackBgArgb = style.solidColorArgb,
                    width = width,
                    height = height
                )
            }
        }
    }

    /**
     * Draws all Split Canvas zones cleanly with anti-aliased convex polygons and optional divider strokes.
     */
    fun renderSplitZones(
        canvas: Canvas,
        config: SplitCanvasConfig,
        fallbackBgArgb: Long,
        width: Int,
        height: Int
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val zones = computeSplitZones(config.lines, w, h)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        for (zone in zones) {
            val zoneArgb = config.zoneColors[zone.zoneKey] ?: continue
            if ((zoneArgb ushr 24) == 0L) continue
            fillPaint.color = zoneArgb.toInt()
            val path = Path().apply {
                moveTo(zone.vertices[0].x, zone.vertices[0].y)
                for (i in 1 until zone.vertices.size) {
                    lineTo(zone.vertices[i].x, zone.vertices[i].y)
                }
                close()
            }
            canvas.drawPath(path, fillPaint)
        }

        if (config.showDividers && config.dividerWidthPx > 0.5f && config.lines.isNotEmpty()) {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = config.dividerWidthPx
                strokeCap = Paint.Cap.SQUARE
                color = config.dividerColorArgb.toInt()
            }
            for (line in config.lines) {
                val seg = clipInfiniteLineToCanvas(line, w, h) ?: continue
                canvas.drawLine(seg.first.x, seg.first.y, seg.second.x, seg.second.y, linePaint)
            }
        }
    }

    /**
     * Bakes the current Split Canvas zones (and optional divider lines) onto a crisp ARGB_8888 Bitmap
     * for "Apply to New Layer".
     */
    fun bakeSplitZonesToBitmap(
        config: SplitCanvasConfig,
        fallbackBgArgb: Long,
        width: Int,
        height: Int
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(16), height.coerceAtLeast(16), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        renderSplitZones(canvas, config, fallbackBgArgb, width, height)
        return bmp
    }
}
