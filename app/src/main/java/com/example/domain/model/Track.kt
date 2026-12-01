package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class StudioBlendMode(val displayName: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    ADD("Add"),
    COLOR_BURN("Color Burn"),
    DARKEN("Darken"),
    LIGHTEN("Lighten"),
    SOFT_LIGHT("Soft Light"),
    DIFFERENCE("Difference")
}

enum class TrackType {
    DRAWING,
    GROUP,
    AUDIO,
    VECTOR_SHAPE,
    TEXT,
    CAMERA
}

@Immutable
data class Track(
    val id: String,
    val name: String,
    val type: TrackType,
    val accentColorArgb: Long,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val isMuted: Boolean = false,
    val isExpanded: Boolean = true,
    val opacity: Float = 1f,
    val blendMode: StudioBlendMode = StudioBlendMode.NORMAL,
    val loopMode: LoopMode = LoopMode.OFF,
    val frames: List<Frame> = emptyList(),
    val keyframeTracks: List<KeyframeTrack> = emptyList(),
    val audioClips: List<AudioClip> = emptyList(),
    val parentTrackId: String? = null,
    val startFrame: Int = 0,
    val vectorShape: VectorShapeData? = null,
    val liveText: LiveTextData? = null,
    val revealMask: RevealMaskState = RevealMaskState.None,
    val motionBlurEnabled: Boolean = false,
    val motionBlurStrength: Float = 0.6f,
    val cameraShakeIntensity: Float = 0f,
    val cameraShakeFrequency: Float = 6f
) {
    fun frameAt(frameIndex: Int): Frame? =
        frames.firstOrNull { frame ->
            frameIndex >= frame.startFrame && frameIndex < frame.endFrameExclusive
        }

    fun keyframeTrackFor(property: KeyframeProperty): KeyframeTrack? =
        keyframeTracks.firstOrNull { it.property == property }

    val isVisualMotionTrack: Boolean
        get() = type == TrackType.DRAWING || type == TrackType.VECTOR_SHAPE || type == TrackType.TEXT
}

@Immutable
data class AudioClip(
    val id: String,
    val name: String,
    val sourceUri: String,
    val startFrame: Int,
    val durationFrames: Int,
    val volume: Float = 1f,
    val waveformPeaks: List<Float> = emptyList()
) {
    val endFrameExclusive: Int
        get() = startFrame + durationFrames
}
