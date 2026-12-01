package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * Active interaction mode in the Studio workspace.
 */
enum class StudioMode(val label: String) {
    TIMELINE_COMPOSE("Stage"),
    DRAW_AND_PAINT("Draw"),
    FLIPBOOK("Flipbook"),
    PERFORM_RECORD("Perform")
}

/**
 * Active tool when in drawing or compositing modes.
 */
enum class ActiveTool(val label: String) {
    BRUSH("Brush"),
    SMUDGE("Smudge"),
    ERASER("Eraser"),
    TRANSFORM("Transform"),
    LASSO("Select")
}

/**
 * Camera state for the infinite Stage viewport (pan, zoom, rotation around center).
 */
@Immutable
data class StageCamera(
    val panX: Float = 0f,
    val panY: Float = 0f,
    val zoom: Float = 1f,
    val rotationDegrees: Float = 0f
) {
    companion object {
        const val MIN_ZOOM = 0.25f
        const val MAX_ZOOM = 12f
        val Default = StageCamera()
    }
}

/**
 * Playback engine state driving both the Stage compositor and Timeline playhead.
 */
@Immutable
data class PlaybackState(
    val currentFrame: Float = 0f,
    val isPlaying: Boolean = false,
    val isLooping: Boolean = true,
    val playbackRate: Float = 1f
) {
    val discreteFrameIndex: Int
        get() = currentFrame.toInt().coerceAtLeast(0)
}

/**
 * Unified UI state for the DreamMotion Studio screen.
 */
@Immutable
data class StudioUiState(
    val project: AnimationProject,
    val playback: PlaybackState = PlaybackState(),
    val stageCamera: StageCamera = StageCamera.Default,
    val studioMode: StudioMode = StudioMode.TIMELINE_COMPOSE,
    val activeTool: ActiveTool = ActiveTool.BRUSH,
    val activeBrush: BrushPreset = BrushPreset.StudioInk,
    val activeColorArgb: Long = 0xFFFF5757L,
    val selectedTrackId: String? = null,
    val selectedLayerId: String? = null,
    val isPerformArmed: Boolean = false,
    val isTimelineExpanded: Boolean = true,
    val timelineZoomPxPerFrame: Float = 26f,
    val stageHeightFraction: Float = 0.54f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusBanner: String? = null
) {
    val selectedTrack: Track?
        get() = project.tracks.firstOrNull { it.id == selectedTrackId } ?: project.tracks.firstOrNull()
}
