package com.example.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class CanvasResolution(
    val widthPx: Int,
    val heightPx: Int,
    val label: String
) {
    val aspectRatio: Float
        get() = if (heightPx > 0) widthPx.toFloat() / heightPx.toFloat() else 16f / 9f

    companion object {
        val Widescreen1080p = CanvasResolution(1280, 720, "HD Widescreen")
        val UltraHD4K = CanvasResolution(1920, 1080, "Full HD / 4K Proxy")
        val SquareSocial = CanvasResolution(1024, 1024, "Square 1:1")
        val VerticalReel = CanvasResolution(720, 1280, "Vertical 9:16")
    }
}

@Immutable
data class OnionSkinSettings(
    val enabled: Boolean = true,
    val previousFrameCount: Int = 2,
    val nextFrameCount: Int = 1,
    val maxOpacity: Float = 0.42f,
    val previousTintArgb: Long = 0xFFFF453AL, // Red for previous frames
    val nextTintArgb: Long = 0xFF30D158L,     // Green for next frames
    val showOnAllTracks: Boolean = false
)

@Immutable
data class AnimationProject(
    val id: String,
    val title: String,
    val resolution: CanvasResolution = CanvasResolution.Widescreen1080p,
    val fps: Int = 12,
    val durationFrames: Int = 48,
    val inFrame: Int = 0,
    val outFrame: Int = 47,
    val loopMode: LoopMode = LoopMode.LOOP,
    val backgroundColorArgb: Long = 0xFFFFFFFFL,
    val backgroundStyle: BackgroundStyle = BackgroundStyle(solidColorArgb = backgroundColorArgb),
    val onionSkin: OnionSkinSettings = OnionSkinSettings(),
    val drawingGuide: DrawingGuideConfig = DrawingGuideConfig(),
    val tracks: List<Track> = emptyList(),
    val beatMarkers: List<BeatMarker> = emptyList(),
    val globalMotionBlurEnabled: Boolean = false,
    val globalMotionBlurStrength: Float = 0.55f,
    val timeLapseEnabled: Boolean = true,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val modifiedAtEpochMs: Long = System.currentTimeMillis()
) {
    init {
        require(fps in 1..120) { "FPS must be between 1 and 120." }
        require(durationFrames >= 1) { "Project must have at least 1 frame." }
    }

    val durationSeconds: Float
        get() = durationFrames.toFloat() / fps.toFloat()

    val frameDurationMs: Double
        get() = 1000.0 / fps.toDouble()
}
