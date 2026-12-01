package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * A single compositing layer inside a Frame cel.
 * Holds vector/stylus BrushStrokes as well as optional raster cache references,
 * blend modes, alpha lock, and clipping mask flags.
 */
@Immutable
data class Layer(
    val id: String,
    val name: String,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val opacity: Float = 1f,
    val blendMode: StudioBlendMode = StudioBlendMode.NORMAL,
    val alphaLock: Boolean = false,
    val isClippingMask: Boolean = false,
    val strokes: List<BrushStroke> = emptyList(),
    val bitmapCacheKey: String? = null
) {
    init {
        require(opacity in 0f..1f) { "Layer opacity must be within 0f..1f." }
    }
}
