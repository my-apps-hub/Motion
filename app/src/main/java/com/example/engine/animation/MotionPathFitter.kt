package com.example.engine.animation

import com.example.domain.model.EasyMotionPreset
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeValue
import com.example.domain.model.MotionFeel
import com.example.domain.model.RevealMaskState
import com.example.domain.model.RevealMaskType
import com.example.domain.model.Transform2D
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin Beginner-Friendly Visual Motion Engine:
 * - Draw Motion Path with Stylus: Ramer-Douglas-Peucker simplification + Catmull-Rom curve smoothing
 *   + arc-length resampling + Bezier control handle fitting + optional Auto-Orient Along Path.
 * - Visual A -> B Move: generates/updates real start & end Transform2D keyframes with selected Feel.
 * - 3-Tab Visual Motion Card (In / Move / Out): generates real editable Transform/Opacity/Mask keyframes.
 */
object MotionPathFitter {

    /**
     * Fits a raw hand-drawn stylus path in stage coordinates into clean, evenly-spaced
     * editable [Keyframe]s over [startFrame .. startFrame + durationFrames].
     */
    fun fitMotionPathKeyframes(
        rawStagePoints: List<Pair<Float, Float>>,
        baseTransform: Transform2D,
        canvasWidth: Float,
        canvasHeight: Float,
        startFrame: Int,
        durationFrames: Int,
        autoOrientAlongPath: Boolean,
        feel: MotionFeel = MotionFeel.SMOOTH
    ): List<Keyframe> {
        if (rawStagePoints.size < 2) return emptyList()

        // 1. Ramer-Douglas-Peucker simplification to eliminate hand tremor
        val simplified = rdpSimplify(rawStagePoints, epsilon = (min(canvasWidth, canvasHeight) * 0.014f).coerceIn(8f, 22f))
        if (simplified.size < 2) return emptyList()

        // 2. Dense Catmull-Rom spline smoothing for silky curves
        val dense = catmullRomSample(simplified, samplesPerSegment = 10)
        if (dense.size < 2) return emptyList()

        // 3. Arc-length parameterization
        val cumDist = FloatArray(dense.size)
        for (i in 1 until dense.size) {
            cumDist[i] = cumDist[i - 1] + hypot(dense[i].first - dense[i - 1].first, dense[i].second - dense[i - 1].second)
        }
        val totalLen = cumDist.last()
        if (totalLen < 6f) return emptyList()

        // Choose clean editable keyframe count (between 3 and 8 keyframes depending on complexity & duration)
        val safeDur = durationFrames.coerceAtLeast(4)
        val keyCount = (simplified.size.coerceIn(3, 7)).coerceAtMost(safeDur + 1)

        fun pointAtArcFraction(frac: Float): Pair<Float, Float> {
            val targetD = frac.coerceIn(0f, 1f) * totalLen
            var hi = 1
            while (hi < cumDist.lastIndex && cumDist[hi] < targetD) hi++
            val lo = (hi - 1).coerceAtLeast(0)
            val segLen = (cumDist[hi] - cumDist[lo]).coerceAtLeast(1e-4f)
            val localT = ((targetD - cumDist[lo]) / segLen).coerceIn(0f, 1f)
            val x = dense[lo].first + (dense[hi].first - dense[lo].first) * localT
            val y = dense[lo].second + (dense[hi].second - dense[lo].second) * localT
            return x to y
        }

        val anchorOriginX = canvasWidth * baseTransform.anchorX
        val anchorOriginY = canvasHeight * baseTransform.anchorY

        val sampledPts = List(keyCount) { i ->
            val frac = i.toFloat() / (keyCount - 1).toFloat()
            pointAtArcFraction(frac)
        }
        val midPts = List(keyCount - 1) { i ->
            val fracMid = (i + 0.5f) / (keyCount - 1).toFloat()
            pointAtArcFraction(fracMid)
        }

        // Compute continuous unwrapped tangent rotations if Auto-Orient Along Path is ON
        val rotations = FloatArray(keyCount) { baseTransform.rotationDegrees }
        if (autoOrientAlongPath) {
            var prevAngle = 0f
            for (i in 0 until keyCount) {
                val frac = i.toFloat() / (keyCount - 1).toFloat()
                val pPrev = pointAtArcFraction((frac - 0.025f).coerceAtLeast(0f))
                val pNext = pointAtArcFraction((frac + 0.025f).coerceAtMost(1f))
                val rawDeg = (atan2((pNext.second - pPrev.second).toDouble(), (pNext.first - pPrev.first).toDouble()) * 180.0 / PI).toFloat()
                if (i == 0) {
                    rotations[i] = rawDeg
                    prevAngle = rawDeg
                } else {
                    var delta = (rawDeg - prevAngle) % 360f
                    if (delta > 180f) delta -= 360f
                    if (delta < -180f) delta += 360f
                    prevAngle += delta
                    rotations[i] = prevAngle
                }
            }
        }

        val result = ArrayList<Keyframe>(keyCount)
        val usedFrames = HashSet<Int>()
        for (i in 0 until keyCount) {
            val frac = i.toFloat() / (keyCount - 1).toFloat()
            var frameIdx = startFrame + (frac * safeDur).roundToInt()
            while (frameIdx in usedFrames) frameIdx++
            usedFrames.add(frameIdx)

            val tx = sampledPts[i].first - anchorOriginX
            val ty = sampledPts[i].second - anchorOriginY

            // Fit quadratic Bezier pathControlDx/Dy so curve passes through true Catmull-Rom midpoint!
            // For Q(0.5) = 0.25*P0 + 0.5*C + 0.25*P1 = M => C = 2*M - 0.5*(P0 + P1),
            // so offset from chord midpoint (P0+P1)/2 is: ctrlOffset = 2 * (M - chordMid)
            var ctrlDx = 0f
            var ctrlDy = 0f
            if (i < keyCount - 1) {
                val chordMidX = (sampledPts[i].first + sampledPts[i + 1].first) * 0.5f
                val chordMidY = (sampledPts[i].second + sampledPts[i + 1].second) * 0.5f
                ctrlDx = ((midPts[i].first - chordMidX) * 2f).coerceIn(-canvasWidth * 0.4f, canvasWidth * 0.4f)
                ctrlDy = ((midPts[i].second - chordMidY) * 2f).coerceIn(-canvasHeight * 0.4f, canvasHeight * 0.4f)
            }

            val segEasing = when {
                keyCount == 2 -> feel.easing
                i == 0 -> KeyframeEasing(feel.easing.x1, feel.easing.y1, 0.72f, 0.78f, feel.label)
                i == keyCount - 2 -> KeyframeEasing(0.28f, 0.22f, feel.easing.x2, feel.easing.y2, feel.label)
                else -> KeyframeEasing.Linear
            }

            result.add(
                Keyframe(
                    id = "kf_path_${UUID.randomUUID().toString().take(6)}",
                    frameIndex = frameIdx,
                    value = KeyframeValue.Transform(
                        baseTransform.copy(
                            translateX = tx,
                            translateY = ty,
                            rotationDegrees = rotations[i],
                            pathControlDx = ctrlDx,
                            pathControlDy = ctrlDy
                        )
                    ),
                    easingToNext = segEasing
                )
            )
        }
        return result
    }

    /**
     * Pure-Kotlin Ramer-Douglas-Peucker polyline simplification.
     */
    fun rdpSimplify(points: List<Pair<Float, Float>>, epsilon: Float): List<Pair<Float, Float>> {
        if (points.size <= 2) return points
        var maxDist = 0f
        var index = 0
        val start = points.first()
        val end = points.last()

        for (i in 1 until points.lastIndex) {
            val d = pointToSegmentDistance(points[i], start, end)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdpSimplify(points.subList(0, index + 1), epsilon)
            val right = rdpSimplify(points.subList(index, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun pointToSegmentDistance(p: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val dx = b.first - a.first
        val dy = b.second - a.second
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-5f) return hypot(p.first - a.first, p.second - a.second)
        val t = (((p.first - a.first) * dx + (p.second - a.second) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.first + t * dx
        val projY = a.second + t * dy
        return hypot(p.first - projX, p.second - projY)
    }

    private fun catmullRomSample(pts: List<Pair<Float, Float>>, samplesPerSegment: Int): List<Pair<Float, Float>> {
        if (pts.size < 2) return pts
        val out = ArrayList<Pair<Float, Float>>((pts.size - 1) * samplesPerSegment + 1)
        for (i in 0 until pts.size - 1) {
            val p0 = pts[(i - 1).coerceAtLeast(0)]
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p3 = pts[(i + 2).coerceAtMost(pts.lastIndex)]
            for (s in 0 until samplesPerSegment) {
                val t = s.toFloat() / samplesPerSegment.toFloat()
                val t2 = t * t
                val t3 = t2 * t
                val x = 0.5f * (
                    (2f * p1.first) +
                        (-p0.first + p2.first) * t +
                        (2f * p0.first - 5f * p1.first + 4f * p2.first - p3.first) * t2 +
                        (-p0.first + 3f * p1.first - 3f * p2.first + p3.first) * t3
                    )
                val y = 0.5f * (
                    (2f * p1.second) +
                        (-p0.second + p2.second) * t +
                        (2f * p0.second - 5f * p1.second + 4f * p2.second - p3.second) * t2 +
                        (-p0.second + 3f * p1.second - 3f * p2.second + p3.second) * t3
                    )
                out.add(x to y)
            }
        }
        out.add(pts.last())
        return out
    }

    /**
     * Generates clean A -> B Transform2D keyframes for Visual Start/End Ghost Mode.
     */
    fun buildABKeyframes(
        startFrame: Int,
        endFrame: Int,
        transformA: Transform2D,
        transformB: Transform2D,
        feel: MotionFeel
    ): List<Keyframe> {
        val safeEnd = max(startFrame + 2, endFrame)
        return listOf(
            Keyframe(
                id = "kf_ab_a_${UUID.randomUUID().toString().take(5)}",
                frameIndex = startFrame,
                value = KeyframeValue.Transform(transformA),
                easingToNext = feel.easing
            ),
            Keyframe(
                id = "kf_ab_b_${UUID.randomUUID().toString().take(5)}",
                frameIndex = safeEnd,
                value = KeyframeValue.Transform(transformB),
                easingToNext = KeyframeEasing.Linear
            )
        )
    }

    data class EasyMotionBundle(
        val propertyKeyframes: Map<KeyframeProperty, List<Keyframe>>,
        val updatedMask: RevealMaskState? = null
    )

    /**
     * Builds real, editable keyframes for every 1-tap preset in the 3-Tab Visual Motion Card (In / Move / Out).
     */
    fun buildEasyMotionPreset(
        preset: EasyMotionPreset,
        baseTransform: Transform2D,
        playheadFrame: Int,
        durationFrames: Int,
        projectDurationFrames: Int,
        feel: MotionFeel = MotionFeel.SMOOTH
    ): EasyMotionBundle {
        val maxFrame = (projectDurationFrames - 1).coerceAtLeast(2)
        val span = durationFrames.coerceIn(4, maxFrame)
        val f0 = playheadFrame.coerceIn(0, (maxFrame - 2).coerceAtLeast(0))
        val fEnd = (f0 + span).coerceAtMost(maxFrame)
        val fMid = (f0 + (fEnd - f0) / 2).coerceIn(f0 + 1, fEnd)

        // Exit animations place cleanly ending at project end or playhead + span
        val outEnd = if (playheadFrame <= 2) maxFrame else fEnd
        val outStart = (outEnd - span).coerceAtLeast(0)

        fun tKf(frame: Int, t: Transform2D, easing: KeyframeEasing = feel.easing) =
            Keyframe("kf_em_t_${UUID.randomUUID().toString().take(5)}", frame, KeyframeValue.Transform(t), easing)

        fun oKf(frame: Int, op: Float, easing: KeyframeEasing = feel.easing) =
            Keyframe("kf_em_o_${UUID.randomUUID().toString().take(5)}", frame, KeyframeValue.Opacity(op), easing)

        fun mKf(frame: Int, m: RevealMaskState, easing: KeyframeEasing = feel.easing) =
            Keyframe("kf_em_m_${UUID.randomUUID().toString().take(5)}", frame, KeyframeValue.Mask(m), easing)

        return when (preset) {
            EasyMotionPreset.IN_FADE -> EasyMotionBundle(
                mapOf(KeyframeProperty.OPACITY to listOf(oKf(f0, 0f), oKf(fEnd, 1f)))
            )

            EasyMotionPreset.IN_POP -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(f0, baseTransform.copy(scaleX = 0.08f, scaleY = 0.08f), KeyframeEasing.Overshoot),
                        tKf(fEnd, baseTransform)
                    ),
                    KeyframeProperty.OPACITY to listOf(oKf(f0, 0f), oKf((f0 + 3).coerceAtMost(fEnd), 1f))
                )
            )

            EasyMotionPreset.IN_SLIDE_UP -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(f0, baseTransform.copy(translateY = baseTransform.translateY + 280f), KeyframeEasing.EaseOut),
                        tKf(fEnd, baseTransform)
                    ),
                    KeyframeProperty.OPACITY to listOf(oKf(f0, 0f), oKf(fEnd, 1f))
                )
            )

            EasyMotionPreset.IN_SLIDE_LEFT -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(f0, baseTransform.copy(translateX = baseTransform.translateX + 340f), KeyframeEasing.EaseOut),
                        tKf(fEnd, baseTransform)
                    ),
                    KeyframeProperty.OPACITY to listOf(oKf(f0, 0f), oKf(fEnd, 1f))
                )
            )

            EasyMotionPreset.IN_ZOOM -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(f0, baseTransform.copy(scaleX = 1.85f, scaleY = 1.85f), KeyframeEasing.EaseOut),
                        tKf(fEnd, baseTransform)
                    ),
                    KeyframeProperty.OPACITY to listOf(oKf(f0, 0f), oKf(fEnd, 1f))
                )
            )

            EasyMotionPreset.IN_DROP -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(f0, baseTransform.copy(translateY = baseTransform.translateY - 320f), MotionFeel.BOUNCE.easing),
                        tKf(fEnd, baseTransform)
                    )
                )
            )

            EasyMotionPreset.IN_WIPE -> {
                val startM = RevealMaskState(RevealMaskType.LINEAR_WIPE, centerX = 0.5f, centerY = 0.5f, width = 0.02f, height = 1f, featherPx = 10f)
                val endM = startM.copy(width = 1.05f)
                EasyMotionBundle(
                    propertyKeyframes = mapOf(KeyframeProperty.MASK to listOf(mKf(f0, startM, KeyframeEasing.EaseOut), mKf(fEnd, endM))),
                    updatedMask = endM
                )
            }

            EasyMotionPreset.MOVE_FLOAT -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(f0, baseTransform, KeyframeEasing.EaseInOut),
                        tKf(fMid, baseTransform.copy(translateY = baseTransform.translateY - 46f), KeyframeEasing.EaseInOut),
                        tKf(fEnd, baseTransform)
                    )
                )
            )

            EasyMotionPreset.MOVE_BOUNCE -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(f0, baseTransform, KeyframeEasing.EaseOut),
                        tKf(fMid, baseTransform.copy(translateY = baseTransform.translateY - 125f, scaleX = baseTransform.scaleX * 0.94f, scaleY = baseTransform.scaleY * 1.08f), KeyframeEasing.EaseIn),
                        tKf(fEnd, baseTransform)
                    )
                )
            )

            EasyMotionPreset.MOVE_PULSE -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(f0, baseTransform, KeyframeEasing.EaseInOut),
                        tKf(fMid, baseTransform.copy(scaleX = baseTransform.scaleX * 1.18f, scaleY = baseTransform.scaleY * 1.18f), KeyframeEasing.EaseInOut),
                        tKf(fEnd, baseTransform)
                    )
                )
            )

            EasyMotionPreset.MOVE_WIGGLE -> {
                val q1 = (f0 + (fEnd - f0) / 4).coerceAtMost(maxFrame)
                val q3 = (f0 + (fEnd - f0) * 3 / 4).coerceAtMost(maxFrame)
                EasyMotionBundle(
                    mapOf(
                        KeyframeProperty.TRANSFORM to listOf(
                            tKf(f0, baseTransform, KeyframeEasing.EaseInOut),
                            tKf(q1, baseTransform.copy(rotationDegrees = baseTransform.rotationDegrees - 12f), KeyframeEasing.EaseInOut),
                            tKf(q3, baseTransform.copy(rotationDegrees = baseTransform.rotationDegrees + 12f), KeyframeEasing.EaseInOut),
                            tKf(fEnd, baseTransform)
                        )
                    )
                )
            }

            EasyMotionPreset.MOVE_SPIN -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(f0, baseTransform, feel.easing),
                        tKf(fEnd, baseTransform.copy(rotationDegrees = baseTransform.rotationDegrees + 360f))
                    )
                )
            )

            EasyMotionPreset.MOVE_SWING -> {
                val q1 = (f0 + (fEnd - f0) / 3).coerceAtMost(maxFrame)
                val q2 = (f0 + (fEnd - f0) * 2 / 3).coerceAtMost(maxFrame)
                EasyMotionBundle(
                    mapOf(
                        KeyframeProperty.TRANSFORM to listOf(
                            tKf(f0, baseTransform, KeyframeEasing.EaseInOut),
                            tKf(q1, baseTransform.copy(translateX = baseTransform.translateX - 48f, rotationDegrees = baseTransform.rotationDegrees - 8f), KeyframeEasing.EaseInOut),
                            tKf(q2, baseTransform.copy(translateX = baseTransform.translateX + 48f, rotationDegrees = baseTransform.rotationDegrees + 8f), KeyframeEasing.EaseInOut),
                            tKf(fEnd, baseTransform)
                        )
                    )
                )
            }

            EasyMotionPreset.OUT_FADE -> EasyMotionBundle(
                mapOf(KeyframeProperty.OPACITY to listOf(oKf(outStart, 1f), oKf(outEnd, 0f)))
            )

            EasyMotionPreset.OUT_POP -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(outStart, baseTransform, KeyframeEasing.EaseIn),
                        tKf(outEnd, baseTransform.copy(scaleX = 0.05f, scaleY = 0.05f))
                    ),
                    KeyframeProperty.OPACITY to listOf(oKf(outStart, 1f), oKf(outEnd, 0f))
                )
            )

            EasyMotionPreset.OUT_SLIDE_DOWN -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(outStart, baseTransform, KeyframeEasing.EaseIn),
                        tKf(outEnd, baseTransform.copy(translateY = baseTransform.translateY + 320f))
                    ),
                    KeyframeProperty.OPACITY to listOf(oKf(outStart, 1f), oKf(outEnd, 0f))
                )
            )

            EasyMotionPreset.OUT_SLIDE_RIGHT -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(outStart, baseTransform, KeyframeEasing.EaseIn),
                        tKf(outEnd, baseTransform.copy(translateX = baseTransform.translateX + 360f))
                    ),
                    KeyframeProperty.OPACITY to listOf(oKf(outStart, 1f), oKf(outEnd, 0f))
                )
            )

            EasyMotionPreset.OUT_ZOOM -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(outStart, baseTransform, KeyframeEasing.EaseIn),
                        tKf(outEnd, baseTransform.copy(scaleX = baseTransform.scaleX * 1.9f, scaleY = baseTransform.scaleY * 1.9f))
                    ),
                    KeyframeProperty.OPACITY to listOf(oKf(outStart, 1f), oKf(outEnd, 0f))
                )
            )

            EasyMotionPreset.OUT_SPIN -> EasyMotionBundle(
                mapOf(
                    KeyframeProperty.TRANSFORM to listOf(
                        tKf(outStart, baseTransform, KeyframeEasing.EaseIn),
                        tKf(outEnd, baseTransform.copy(scaleX = 0.06f, scaleY = 0.06f, rotationDegrees = baseTransform.rotationDegrees + 240f))
                    ),
                    KeyframeProperty.OPACITY to listOf(oKf(outStart, 1f), oKf(outEnd, 0f))
                )
            )
        }
    }
}
