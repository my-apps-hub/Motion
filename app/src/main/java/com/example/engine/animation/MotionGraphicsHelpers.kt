package com.example.engine.animation

import com.example.domain.math.AnimationMath
import com.example.domain.model.AlignAction
import com.example.domain.model.BeatMarker
import com.example.domain.model.SnapGuideLine
import com.example.domain.model.Track
import com.example.domain.model.TrackType
import com.example.domain.model.Transform2D
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin Motion Graphics Studio helpers:
 * - Smart Magnetic Snapping (canvas center, canvas thirds, edges, and other visible layers)
 * - 1-Tap Stage Alignment (Center H/V, Left, Right, Top, Bottom, Fit to Stage)
 * - 1-Tap Auto-Stagger for cascading layer entrances (+3/+5/+8 frames)
 * - Beat Marker timeline snapping for dragged keyframes and clip handles
 */
object MotionGraphicsHelpers {

    data class Bounds2D(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val width: Float get() = (right - left).coerceAtLeast(1f)
        val height: Float get() = (bottom - top).coerceAtLeast(1f)
        val centerX: Float get() = (left + right) * 0.5f
        val centerY: Float get() = (top + bottom) * 0.5f
    }

    data class SnapResult(
        val transform: Transform2D,
        val guides: List<SnapGuideLine>
    )

    /**
     * Estimates the track's intrinsic content bounds in local canvas coordinates (before Transform2D).
     */
    fun estimateTrackLocalBounds(track: Track, canvasW: Float, canvasH: Float): Bounds2D {
        val cx = canvasW * 0.5f
        val cy = canvasH * 0.5f
        return when (track.type) {
            TrackType.VECTOR_SHAPE -> {
                val shape = track.vectorShape
                val sw = (shape?.widthPx ?: 320f).coerceAtLeast(24f)
                val sh = (shape?.heightPx ?: 220f).coerceAtLeast(24f)
                Bounds2D(cx - sw * 0.5f, cy - sh * 0.5f, cx + sw * 0.5f, cy + sh * 0.5f)
            }
            TrackType.TEXT -> {
                val text = track.liveText
                val lines = (text?.text ?: "Text").split("\n").ifEmpty { listOf("Text") }
                val fontSize = text?.fontSizePx ?: 72f
                val maxChars = lines.maxOf { it.length }.coerceAtLeast(2)
                val pad = if (text?.bgPillEnabled == true) (text.bgPillPaddingPx * 2f) else 0f
                val estW = (maxChars * fontSize * (0.56f + (text?.letterSpacingEm ?: 0f)) + pad)
                    .coerceIn(fontSize * 1.4f, canvasW * 0.94f)
                val estH = (lines.size * fontSize * (text?.lineHeightMultiplier ?: 1.2f) + pad)
                    .coerceIn(fontSize * 1.1f, canvasH * 0.9f)
                Bounds2D(cx - estW * 0.5f, cy - estH * 0.5f, cx + estW * 0.5f, cy + estH * 0.5f)
            }
            else -> {
                // Drawing / Group: use centered stage content box (60% of stage for crisp center/edge snapping)
                val bw = canvasW * 0.36f
                val bh = canvasH * 0.36f
                Bounds2D(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f)
            }
        }
    }

    /**
     * Computes axis-aligned world bounding box of a track given its transform.
     */
    fun worldBoundsFor(
        track: Track,
        transform: Transform2D,
        canvasW: Float,
        canvasH: Float
    ): Bounds2D {
        val local = estimateTrackLocalBounds(track, canvasW, canvasH)
        val affine = AnimationMath.Affine2D.fromTransform(transform, canvasW, canvasH)
        val corners = listOf(
            affine.mapPoint(local.left, local.top),
            affine.mapPoint(local.right, local.top),
            affine.mapPoint(local.right, local.bottom),
            affine.mapPoint(local.left, local.bottom)
        )
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for ((x, y) in corners) {
            minX = min(minX, x)
            maxX = max(maxX, x)
            minY = min(minY, y)
            maxY = max(maxY, y)
        }
        return Bounds2D(minX, minY, maxX, maxY)
    }

    /**
     * Magnetically snaps [proposedTransform] of [targetTrack] to:
     * - Canvas center, canvas thirds (1/3, 2/3), and canvas edges (Cyan guides)
     * - Other visible tracks' left/center/right & top/center/bottom (Magenta guides)
     */
    fun computeMagneticSnap(
        targetTrack: Track,
        proposedTransform: Transform2D,
        allTracks: List<Track>,
        canvasW: Float,
        canvasH: Float,
        frameTime: Float,
        thresholdPx: Float = 16f
    ): SnapResult {
        val targetBounds = worldBoundsFor(targetTrack, proposedTransform, canvasW, canvasH)
        val targetXPoints = floatArrayOf(targetBounds.centerX, targetBounds.left, targetBounds.right)
        val targetYPoints = floatArrayOf(targetBounds.centerY, targetBounds.top, targetBounds.bottom)

        // Candidate snap anchors: Pair(coordinatePx, isCanvasGuide)
        val xTargets = mutableListOf(
            0f to true,
            canvasW / 3f to true,
            canvasW * 0.5f to true,
            canvasW * 2f / 3f to true,
            canvasW to true
        )
        val yTargets = mutableListOf(
            0f to true,
            canvasH / 3f to true,
            canvasH * 0.5f to true,
            canvasH * 2f / 3f to true,
            canvasH to true
        )

        for (other in allTracks) {
            if (other.id == targetTrack.id || !other.isVisible || !other.isVisualMotionTrack) continue
            val otherWorldT = AnimationMath.composeWorldTransform(other, allTracks, frameTime, canvasW, canvasH)
            val ob = worldBoundsFor(other, otherWorldT, canvasW, canvasH)
            xTargets += ob.left to false
            xTargets += ob.centerX to false
            xTargets += ob.right to false
            yTargets += ob.top to false
            yTargets += ob.centerY to false
            yTargets += ob.bottom to false
        }

        var bestDx = 0f
        var bestDistX = thresholdPx + 1f
        var bestXGuide: SnapGuideLine? = null
        for (srcX in targetXPoints) {
            for ((dstX, isCanvas) in xTargets) {
                val dist = abs(dstX - srcX)
                if (dist <= thresholdPx && dist < bestDistX) {
                    bestDistX = dist
                    bestDx = dstX - srcX
                    bestXGuide = SnapGuideLine(isVertical = true, positionPx = dstX, isCanvasGuide = isCanvas)
                }
            }
        }

        var bestDy = 0f
        var bestDistY = thresholdPx + 1f
        var bestYGuide: SnapGuideLine? = null
        for (srcY in targetYPoints) {
            for ((dstY, isCanvas) in yTargets) {
                val dist = abs(dstY - srcY)
                if (dist <= thresholdPx && dist < bestDistY) {
                    bestDistY = dist
                    bestDy = dstY - srcY
                    bestYGuide = SnapGuideLine(isVertical = false, positionPx = dstY, isCanvasGuide = isCanvas)
                }
            }
        }

        val guides = buildList {
            if (bestXGuide != null) add(bestXGuide)
            if (bestYGuide != null) add(bestYGuide)
        }
        val snapped = proposedTransform.copy(
            translateX = proposedTransform.translateX + bestDx,
            translateY = proposedTransform.translateY + bestDy
        )
        return SnapResult(snapped, guides)
    }

    /**
     * Computes a 1-tap aligned Transform2D for [action] relative to the stage canvas.
     */
    fun computeAlignedTransform(
        action: AlignAction,
        track: Track,
        currentTransform: Transform2D,
        canvasW: Float,
        canvasH: Float
    ): Transform2D {
        val bounds = worldBoundsFor(track, currentTransform, canvasW, canvasH)
        return when (action) {
            AlignAction.CENTER_H -> currentTransform.copy(
                translateX = currentTransform.translateX + (canvasW * 0.5f - bounds.centerX)
            )
            AlignAction.CENTER_V -> currentTransform.copy(
                translateY = currentTransform.translateY + (canvasH * 0.5f - bounds.centerY)
            )
            AlignAction.LEFT -> currentTransform.copy(
                translateX = currentTransform.translateX + (0f - bounds.left)
            )
            AlignAction.RIGHT -> currentTransform.copy(
                translateX = currentTransform.translateX + (canvasW - bounds.right)
            )
            AlignAction.TOP -> currentTransform.copy(
                translateY = currentTransform.translateY + (0f - bounds.top)
            )
            AlignAction.BOTTOM -> currentTransform.copy(
                translateY = currentTransform.translateY + (canvasH - bounds.bottom)
            )
            AlignAction.FIT_STAGE -> {
                val local = estimateTrackLocalBounds(track, canvasW, canvasH)
                val targetW = canvasW * 0.86f
                val targetH = canvasH * 0.86f
                val uniformScale = min(targetW / local.width, targetH / local.height).coerceIn(0.15f, 4.5f)
                currentTransform.copy(
                    translateX = 0f,
                    translateY = 0f,
                    scaleX = uniformScale,
                    scaleY = uniformScale,
                    rotationDegrees = 0f,
                    anchorX = 0.5f,
                    anchorY = 0.5f
                )
            }
        }
    }

    /**
     * Offsets visible visual motion tracks by [stepFrames] (e.g. +3, +5, +8 frames)
     * in stacking order so layers cascade smoothly into frame.
     */
    fun staggerTracks(
        tracks: List<Track>,
        stepFrames: Int,
        currentDurationFrames: Int
    ): Pair<List<Track>, Int> {
        val safeStep = stepFrames.coerceIn(1, 24)
        var orderIndex = 0
        var maxRequiredFrame = currentDurationFrames

        val updated = tracks.map { track ->
            if (!track.isVisible || !track.isVisualMotionTrack) {
                track
            } else {
                val targetOffset = orderIndex * safeStep
                orderIndex++
                val delta = targetOffset - track.startFrame

                val shiftedFrames = track.frames.map { f ->
                    val nf = (f.startFrame + delta).coerceAtLeast(0)
                    maxRequiredFrame = max(maxRequiredFrame, nf + f.durationFrames)
                    f.copy(startFrame = nf)
                }
                val shiftedKfTracks = track.keyframeTracks.map { kt ->
                    kt.copy(
                        keyframes = kt.keyframes.map { kf ->
                            val nf = (kf.frameIndex + delta).coerceAtLeast(0)
                            maxRequiredFrame = max(maxRequiredFrame, nf + 6)
                            kf.copy(frameIndex = nf)
                        }.sortedBy { it.frameIndex }
                    )
                }
                val shiftedLiveText = track.liveText?.let { lt ->
                    val ns = (lt.animStartFrame + delta).coerceAtLeast(0)
                    maxRequiredFrame = max(maxRequiredFrame, ns + lt.animDurationFrames + 4)
                    lt.copy(animStartFrame = ns)
                }

                maxRequiredFrame = max(maxRequiredFrame, targetOffset + 12)
                track.copy(
                    startFrame = targetOffset,
                    frames = shiftedFrames,
                    keyframeTracks = shiftedKfTracks,
                    liveText = shiftedLiveText
                )
            }
        }
        return updated to maxRequiredFrame
    }

    /**
     * Magnetically snaps a frame index to the nearest BeatMarker within [thresholdFrames].
     */
    fun snapFrameToBeatMarkers(
        rawFrame: Int,
        beatMarkers: List<BeatMarker>,
        thresholdFrames: Int = 1
    ): Int {
        if (beatMarkers.isEmpty()) return rawFrame
        val nearest = beatMarkers.minByOrNull { abs(it.frameIndex - rawFrame) } ?: return rawFrame
        return if (abs(nearest.frameIndex - rawFrame) <= thresholdFrames) nearest.frameIndex else rawFrame
    }
}
