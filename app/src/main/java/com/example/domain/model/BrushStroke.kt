package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * Brush engine category determining dab texture, pressure response, and tip falloff.
 */
enum class BrushCategory(val displayName: String) {
    INKING("Inking"),
    SKETCHING("Sketching"),
    AIRBRUSH("Airbrush"),
    CALLIGRAPHY("Calligraphy"),
    ERASER("Eraser")
}

/**
 * Brush dynamics and StreamLine stabilization configuration.
 */
@Immutable
data class BrushPreset(
    val id: String,
    val name: String,
    val category: BrushCategory,
    val baseSizePx: Float = 18f,
    val minSizeFactor: Float = 0.2f,
    val opacity: Float = 1f,
    val streamlineStrength: Float = 0.45f,
    val hardness: Float = 0.92f,
    val spacing: Float = 0.12f,
    val tiltShadingSensitivity: Float = 0.5f,
    val pressureOpacitySensitivity: Float = 0.25f
) {
    companion object {
        val StudioInk = BrushPreset(
            id = "brush_studio_ink",
            name = "Studio Ink",
            category = BrushCategory.INKING,
            baseSizePx = 14f,
            minSizeFactor = 0.18f,
            opacity = 1f,
            streamlineStrength = 0.55f,
            hardness = 0.98f
        )

        val TechnicalPencil = BrushPreset(
            id = "brush_6b_sketch",
            name = "6B Sketch",
            category = BrushCategory.SKETCHING,
            baseSizePx = 11f,
            minSizeFactor = 0.35f,
            opacity = 0.85f,
            streamlineStrength = 0.25f,
            hardness = 0.65f,
            tiltShadingSensitivity = 0.85f
        )

        val SoftAirbrush = BrushPreset(
            id = "brush_soft_air",
            name = "Soft Airbrush",
            category = BrushCategory.AIRBRUSH,
            baseSizePx = 42f,
            minSizeFactor = 0.4f,
            opacity = 0.48f,
            streamlineStrength = 0.35f,
            hardness = 0.12f,
            pressureOpacitySensitivity = 0.7f
        )

        val MonolineCalligraphy = BrushPreset(
            id = "brush_monoline",
            name = "Monoline",
            category = BrushCategory.CALLIGRAPHY,
            baseSizePx = 12f,
            minSizeFactor = 0.92f,
            opacity = 1f,
            streamlineStrength = 0.72f,
            hardness = 1f
        )

        val DefaultPresets = listOf(StudioInk, TechnicalPencil, SoftAirbrush, MonolineCalligraphy)
    }
}

/**
 * Single captured sample along a stylus/touch stroke, retaining full Android MotionEvent telemetry.
 * Coordinates [x] and [y] are stored in normalized stage coordinates (0f..widthPx, 0f..heightPx).
 */
@Immutable
data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
    val tiltRadians: Float = 0f,
    val orientationRadians: Float = 0f,
    val velocityPxPerSec: Float = 0f,
    val timestampNanos: Long = 0L
)

/**
 * Complete vector/stylus stroke stored inside a Layer.
 */
@Immutable
data class BrushStroke(
    val id: String,
    val brushPresetId: String,
    val colorArgb: Long,
    val baseSizePx: Float,
    val opacity: Float = 1f,
    val hardness: Float = 0.95f,
    val isEraser: Boolean = false,
    val points: List<StrokePoint>
)
