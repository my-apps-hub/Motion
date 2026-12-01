package com.example.engine.animation

import android.graphics.Bitmap
import com.example.domain.model.EasingPreset
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeTrack
import com.example.domain.model.KeyframeValue
import com.example.domain.model.QuickMotionPreset
import com.example.domain.model.Transform2D
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Generates 1-tap CapCut-style editable keyframes, simplifies Perform Mode recordings
 * via Ramer-Douglas-Peucker path reduction, and maintains the Time-Lapse snapshot ring buffer.
 */
object MotionEngine {

    data class PerformSample(
        val frameIndex: Int,
        val transform: Transform2D
    )

    /**
     * Generates editable KeyframeTrack channels starting at [startFrame] for a 1-tap [QuickMotionPreset].
     */
    fun buildQuickMotionKeyframes(
        preset: QuickMotionPreset,
        startFrame: Int,
        fps: Int,
        maxFrame: Int,
        baseTransform: Transform2D
    ): Pair<List<Keyframe>, List<Keyframe>> {
        val dur = (fps).coerceIn(8, (maxFrame - startFrame).coerceAtLeast(8))
        val mid = (startFrame + dur / 2).coerceAtMost(maxFrame)
        val end = (startFrame + dur).coerceAtMost(maxFrame)
        fun id() = "qm_${UUID.randomUUID().toString().take(7)}"

        val transformKeys = mutableListOf<Keyframe>()
        val opacityKeys = mutableListOf<Keyframe>()

        when (preset) {
            QuickMotionPreset.POP_IN -> {
                transformKeys += Keyframe(id(), startFrame, KeyframeValue.Transform(baseTransform.copy(scaleX = 0.08f, scaleY = 0.08f)), EasingPreset.OVERSHOOT.easing)
                transformKeys += Keyframe(id(), end, KeyframeValue.Transform(baseTransform.copy(scaleX = 1f, scaleY = 1f)), KeyframeEasing.EaseInOut)
                opacityKeys += Keyframe(id(), startFrame, KeyframeValue.Opacity(0f), EasingPreset.SNAP_OUT.easing)
                opacityKeys += Keyframe(id(), (startFrame + dur / 3).coerceAtMost(maxFrame), KeyframeValue.Opacity(1f), KeyframeEasing.Linear)
            }
            QuickMotionPreset.FADE_IN -> {
                opacityKeys += Keyframe(id(), startFrame, KeyframeValue.Opacity(0f), KeyframeEasing.EaseInOut)
                opacityKeys += Keyframe(id(), end, KeyframeValue.Opacity(1f), KeyframeEasing.Linear)
            }
            QuickMotionPreset.FADE_OUT -> {
                opacityKeys += Keyframe(id(), startFrame, KeyframeValue.Opacity(1f), KeyframeEasing.EaseInOut)
                opacityKeys += Keyframe(id(), end, KeyframeValue.Opacity(0f), KeyframeEasing.Linear)
            }
            QuickMotionPreset.SLIDE_UP -> {
                transformKeys += Keyframe(id(), startFrame, KeyframeValue.Transform(baseTransform.copy(translateY = baseTransform.translateY + 260f)), EasingPreset.SNAP_OUT.easing)
                transformKeys += Keyframe(id(), end, KeyframeValue.Transform(baseTransform), KeyframeEasing.EaseInOut)
                opacityKeys += Keyframe(id(), startFrame, KeyframeValue.Opacity(0f), EasingPreset.SNAP_OUT.easing)
                opacityKeys += Keyframe(id(), mid, KeyframeValue.Opacity(1f), KeyframeEasing.Linear)
            }
            QuickMotionPreset.FLOAT_IDLE -> {
                val q1 = (startFrame + dur / 2).coerceAtMost(maxFrame)
                val q2 = (startFrame + dur).coerceAtMost(maxFrame)
                transformKeys += Keyframe(id(), startFrame, KeyframeValue.Transform(baseTransform.copy(translateY = baseTransform.translateY - 26f)), KeyframeEasing.EaseInOut)
                transformKeys += Keyframe(id(), q1, KeyframeValue.Transform(baseTransform.copy(translateY = baseTransform.translateY + 26f, rotationDegrees = baseTransform.rotationDegrees + 3.5f)), KeyframeEasing.EaseInOut)
                transformKeys += Keyframe(id(), q2, KeyframeValue.Transform(baseTransform.copy(translateY = baseTransform.translateY - 26f)), KeyframeEasing.EaseInOut)
            }
            QuickMotionPreset.WIGGLE -> {
                val steps = 6
                val stepLen = (dur / steps).coerceAtLeast(2)
                for (i in 0..steps) {
                    val f = (startFrame + i * stepLen).coerceAtMost(maxFrame)
                    val sign = if (i % 2 == 0) 1f else -1f
                    val decay = if (i == steps) 0f else 1f
                    transformKeys += Keyframe(
                        id(), f,
                        KeyframeValue.Transform(
                            baseTransform.copy(
                                translateX = baseTransform.translateX + sign * 22f * decay,
                                rotationDegrees = baseTransform.rotationDegrees + sign * 8f * decay
                            )
                        ),
                        KeyframeEasing.EaseInOut
                    )
                }
            }
            QuickMotionPreset.SPIN -> {
                transformKeys += Keyframe(id(), startFrame, KeyframeValue.Transform(baseTransform), KeyframeEasing.EaseInOut)
                transformKeys += Keyframe(id(), mid, KeyframeValue.Transform(baseTransform.copy(rotationDegrees = baseTransform.rotationDegrees + 180f)), KeyframeEasing.EaseInOut)
                transformKeys += Keyframe(id(), end, KeyframeValue.Transform(baseTransform.copy(rotationDegrees = baseTransform.rotationDegrees + 359f)), KeyframeEasing.Linear)
            }
            QuickMotionPreset.PULSE -> {
                transformKeys += Keyframe(id(), startFrame, KeyframeValue.Transform(baseTransform), KeyframeEasing.EaseInOut)
                transformKeys += Keyframe(id(), mid, KeyframeValue.Transform(baseTransform.copy(scaleX = baseTransform.scaleX * 1.18f, scaleY = baseTransform.scaleY * 1.18f)), EasingPreset.ELASTIC.easing)
                transformKeys += Keyframe(id(), end, KeyframeValue.Transform(baseTransform), KeyframeEasing.EaseInOut)
            }
        }
        return transformKeys to opacityKeys
    }

    /**
     * Simplifies dense real-time Perform samples using Ramer-Douglas-Peucker distance reduction
     * so recorded gestures become clean, editable keyframes without jitter.
     */
    fun simplifyPerformSamples(samples: List<PerformSample>, epsilonPx: Float = 8f): List<Keyframe> {
        val dedup = samples.groupBy { it.frameIndex }
            .values.map { it.last() }
            .sortedBy { it.frameIndex }
        if (dedup.size <= 2) {
            return dedup.map { sampleToKeyframe(it) }
        }
        val reduced = rdpReduce(dedup, epsilonPx)
        return reduced.map { sampleToKeyframe(it) }
    }

    private fun rdpReduce(pts: List<PerformSample>, epsilon: Float): List<PerformSample> {
        if (pts.size <= 2) return pts
        val first = pts.first()
        val last = pts.last()
        var maxDist = 0f
        var index = 0
        for (i in 1 until pts.size - 1) {
            val d = pointToSegmentDistance(
                pts[i].transform.translateX, pts[i].transform.translateY,
                first.transform.translateX, first.transform.translateY,
                last.transform.translateX, last.transform.translateY
            ) + abs(pts[i].transform.rotationDegrees - first.transform.rotationDegrees) * 0.4f
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdpReduce(pts.subList(0, index + 1), epsilon)
            val right = rdpReduce(pts.subList(index, pts.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(first, last)
        }
    }

    private fun pointToSegmentDistance(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-4f) return hypot(px - x1, py - y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
        return hypot(px - (x1 + t * dx), py - (y1 + t * dy))
    }

    private fun sampleToKeyframe(s: PerformSample): Keyframe = Keyframe(
        id = "perf_${UUID.randomUUID().toString().take(7)}",
        frameIndex = s.frameIndex,
        value = KeyframeValue.Transform(s.transform),
        easingToNext = KeyframeEasing.EaseInOut,
        isRecordedByPerform = true
    )

    fun upsertKeyframes(
        existingTracks: List<KeyframeTrack>,
        property: KeyframeProperty,
        incoming: List<Keyframe>
    ): List<KeyframeTrack> {
        if (incoming.isEmpty()) return existingTracks
        val incomingFrames = incoming.map { it.frameIndex }.toSet()
        val existing = existingTracks.firstOrNull { it.property == property }
        return if (existing != null) {
            existingTracks.map { ch ->
                if (ch.id != existing.id) ch
                else ch.copy(
                    keyframes = (ch.keyframes.filterNot { it.frameIndex in incomingFrames } + incoming)
                        .sortedBy { it.frameIndex }
                )
            }
        } else {
            existingTracks + KeyframeTrack(
                id = "kft_${UUID.randomUUID().toString().take(8)}",
                property = property,
                keyframes = incoming.sortedBy { it.frameIndex }
            )
        }
    }
}

/**
 * Background Time-Lapse Recorder capturing downscaled composite frames after every completed stroke/edit.
 * Keeps up to 360 frames (~30s at 12fps) within a strict memory ceiling.
 */
class TimeLapseRecorder(private val maxFrames: Int = 180) {
    private val frames = ArrayDeque<Bitmap>()

    val frameCount: Int get() = frames.size

    fun captureSnapshot(stageComposite: Bitmap) {
        val targetW = 480
        val ratio = targetW.toFloat() / stageComposite.width.coerceAtLeast(1)
        val targetH = (stageComposite.height * ratio).toInt().coerceAtLeast(160)
        val snap = Bitmap.createScaledBitmap(stageComposite, targetW, targetH, true)
        if (frames.size >= maxFrames) {
            frames.removeFirstOrNull()?.recycle()
        }
        frames.addLast(snap)
    }

    fun getSnapshot(index: Int): Bitmap? =
        frames.elementAtOrNull(index.coerceIn(0, (frames.size - 1).coerceAtLeast(0)))

    fun allSnapshots(): List<Bitmap> = frames.toList()

    fun clear() {
        frames.forEach { if (!it.isRecycled) it.recycle() }
        frames.clear()
    }
}
