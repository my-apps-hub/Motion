package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class VectorShapeType(val label: String) {
    RECTANGLE("Rect"),
    ELLIPSE("Circle"),
    LINE("Line"),
    ARROW("Arrow"),
    STAR("Star")
}

@Immutable
data class TrimPathState(
    val trimStart: Float = 0f,   // 0f..1f
    val trimEnd: Float = 1f,     // 0f..1f
    val trimOffset: Float = 0f   // 0f..1f (cyclic wrap)
) {
    companion object {
        val Full = TrimPathState(0f, 1f, 0f)
    }
}

@Immutable
data class VectorShapeData(
    val type: VectorShapeType = VectorShapeType.RECTANGLE,
    val widthPx: Float = 320f,
    val heightPx: Float = 220f,
    val cornerRadiusPx: Float = 28f,
    val fillColorArgb: Long = 0xFF0A84FFL,
    val strokeColorArgb: Long = 0xFFFFFFFFL,
    val strokeWidthPx: Float = 10f,
    val starPoints: Int = 5,
    val trimPath: TrimPathState = TrimPathState.Full
)

enum class LiveTextWeight(val label: String) {
    LIGHT("Light"),
    REGULAR("Regular"),
    MEDIUM("Medium"),
    BOLD("Bold"),
    BLACK("Black")
}

enum class TextAnimPreset(val label: String) {
    NONE("Static"),
    TYPEWRITER("Typewriter"),
    WORD_POP("Word Pop"),
    LINE_SLIDE_UP("Slide-Up"),
    TRACKING_EXPAND("Tracking"),
    BLUR_FADE_IN("Blur Fade")
}

@Immutable
data class LiveTextData(
    val text: String = "Dreams Studio",
    val fontSizePx: Float = 72f,
    val fontWeight: LiveTextWeight = LiveTextWeight.BOLD,
    val colorArgb: Long = 0xFFFFFFFFL,
    val letterSpacingEm: Float = 0.02f,
    val lineHeightMultiplier: Float = 1.2f,
    val alignment: Int = 1, // 0=Left, 1=Center, 2=Right
    val bgPillEnabled: Boolean = true,
    val bgPillColorArgb: Long = 0xCC1C1C1EL,
    val bgPillPaddingPx: Float = 28f,
    val bgPillRadiusPx: Float = 22f,
    val animPreset: TextAnimPreset = TextAnimPreset.LINE_SLIDE_UP,
    val animStartFrame: Int = 0,
    val animDurationFrames: Int = 18
)

enum class RevealMaskType(val label: String) {
    NONE("None"),
    RECTANGLE("Box Mask"),
    CIRCLE("Spotlight"),
    LINEAR_WIPE("Wipe")
}

@Immutable
data class RevealMaskState(
    val type: RevealMaskType = RevealMaskType.NONE,
    val centerX: Float = 0.5f,     // Normalized 0..1 of canvas width
    val centerY: Float = 0.5f,     // Normalized 0..1 of canvas height
    val width: Float = 0.65f,      // Normalized 0.02..1.5
    val height: Float = 0.65f,     // Normalized 0.02..1.5
    val featherPx: Float = 8f,     // Soft edge feather 0..80 px
    val angleDegrees: Float = 0f,  // Rotation angle for Linear Wipe / Box
    val invert: Boolean = false
) {
    companion object {
        val None = RevealMaskState(type = RevealMaskType.NONE)
    }
}

@Immutable
data class BeatMarker(
    val id: String,
    val frameIndex: Int,
    val strength: Float = 1f,
    val isManual: Boolean = false
)

@Immutable
data class SnapGuideLine(
    val isVertical: Boolean,
    val positionPx: Float,
    val isCanvasGuide: Boolean
)

enum class AlignAction(val label: String) {
    CENTER_H("Center H"),
    CENTER_V("Center V"),
    LEFT("Left"),
    RIGHT("Right"),
    TOP("Top"),
    BOTTOM("Bottom"),
    FIT_STAGE("Fit Stage")
}

@Immutable
data class EvaluatedCameraState(
    val transform: Transform2D = Transform2D.Identity,
    val shakeDx: Float = 0f,
    val shakeDy: Float = 0f,
    val shakeRotationDegrees: Float = 0f,
    val isActive: Boolean = false
)
