package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class KeyframeProperty(val displayName: String) {
    TRANSFORM("Transform"),
    OPACITY("Opacity"),
    FILTER("Blur & FX"),
    WARP("Warp"),
    TRIM_PATH("Trim Path"),
    MASK("Reveal Mask")
}

@Immutable
data class KeyframeEasing(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val name: String = "Custom"
) {
    companion object {
        val Linear = KeyframeEasing(0f, 0f, 1f, 1f, "Linear")
        val EaseInOut = KeyframeEasing(0.42f, 0f, 0.58f, 1f, "Ease In-Out")
        val EaseOut = KeyframeEasing(0f, 0f, 0.2f, 1f, "Ease Out")
        val EaseIn = KeyframeEasing(0.4f, 0f, 1f, 1f, "Ease In")
        val Overshoot = KeyframeEasing(0.34f, 1.42f, 0.64f, 1f, "Overshoot")
        val StepHold = KeyframeEasing(0f, 0f, 0f, 0f, "Hold")
    }
}

@Immutable
data class Transform2D(
    val translateX: Float = 0f,
    val translateY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDegrees: Float = 0f,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f,
    val pathControlDx: Float = 0f,
    val pathControlDy: Float = 0f
) {
    companion object {
        val Identity = Transform2D()
    }
}

@Immutable
data class FilterState(
    val gaussianBlurRadius: Float = 0f,
    val hueShiftDegrees: Float = 0f,
    val saturation: Float = 1f,
    val brightness: Float = 1f
) {
    companion object {
        val Neutral = FilterState()
    }
}

@Immutable
data class WarpMesh2D(
    val topLeftDx: Float = 0f,
    val topLeftDy: Float = 0f,
    val topRightDx: Float = 0f,
    val topRightDy: Float = 0f,
    val bottomRightDx: Float = 0f,
    val bottomRightDy: Float = 0f,
    val bottomLeftDx: Float = 0f,
    val bottomLeftDy: Float = 0f
) {
    companion object {
        val Identity = WarpMesh2D()
    }
}

@Immutable
sealed interface KeyframeValue {
    @Immutable
    data class Transform(val value: Transform2D) : KeyframeValue

    @Immutable
    data class Opacity(val alpha: Float) : KeyframeValue

    @Immutable
    data class Filter(val value: FilterState) : KeyframeValue

    @Immutable
    data class Warp(val value: WarpMesh2D) : KeyframeValue

    @Immutable
    data class TrimPath(val value: TrimPathState) : KeyframeValue

    @Immutable
    data class Mask(val value: RevealMaskState) : KeyframeValue
}

@Immutable
data class Keyframe(
    val id: String,
    val frameIndex: Int,
    val value: KeyframeValue,
    val easingToNext: KeyframeEasing = KeyframeEasing.EaseInOut,
    val isRecordedByPerform: Boolean = false
)

@Immutable
data class KeyframeTrack(
    val id: String,
    val property: KeyframeProperty,
    val keyframes: List<Keyframe> = emptyList(),
    val isEnabled: Boolean = true
) {
    val sortedKeyframes: List<Keyframe>
        get() = keyframes.sortedBy { it.frameIndex }
}

@Immutable
data class EvaluatedTrackState(
    val transform: Transform2D = Transform2D.Identity,
    val opacity: Float = 1f,
    val filter: FilterState = FilterState.Neutral,
    val warp: WarpMesh2D = WarpMesh2D.Identity,
    val trimPath: TrimPathState? = null,
    val revealMask: RevealMaskState? = null
)
