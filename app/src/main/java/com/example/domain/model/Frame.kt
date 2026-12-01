package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * Represents a single drawing cel/exposure on a timeline track.
 * Supports variable hold durations (e.g., animating on 1s, 2s, or held backgrounds)
 * and a full multi-layer stack per cel.
 */
@Immutable
data class Frame(
    val id: String,
    val label: String,
    val startFrame: Int,
    val durationFrames: Int = 1,
    val layers: List<Layer> = emptyList(),
    val isKeyDrawing: Boolean = true,
    val colorTagArgb: Long? = null
) {
    init {
        require(startFrame >= 0) { "startFrame must be non-negative." }
        require(durationFrames >= 1) { "durationFrames must be at least 1." }
    }

    val endFrameExclusive: Int
        get() = startFrame + durationFrames

    /**
     * Returns all strokes across visible layers ordered bottom-to-top.
     */
    fun visibleStrokes(): List<BrushStroke> =
        layers.filter { it.isVisible }.flatMap { it.strokes }
}
