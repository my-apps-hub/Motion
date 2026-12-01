package com.example.domain.math

import com.example.domain.model.AnimationProject
import com.example.domain.model.EvaluatedCameraState
import com.example.domain.model.EvaluatedTrackState
import com.example.domain.model.FilterState
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeTrack
import com.example.domain.model.KeyframeValue
import com.example.domain.model.LoopMode
import com.example.domain.model.RevealMaskState
import com.example.domain.model.Track
import com.example.domain.model.TrackType
import com.example.domain.model.Transform2D
import com.example.domain.model.TrimPathState
import com.example.domain.model.WarpMesh2D
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

object AnimationMath {

    /**
     * Pure-Kotlin 2D affine matrix:
     * x' = a * x + c * y + tx
     * y' = b * x + d * y + ty
     */
    data class Affine2D(
        val a: Float = 1f,
        val b: Float = 0f,
        val c: Float = 0f,
        val d: Float = 1f,
        val tx: Float = 0f,
        val ty: Float = 0f
    ) {
        fun mapPoint(x: Float, y: Float): Pair<Float, Float> =
            (a * x + c * y + tx) to (b * x + d * y + ty)

        fun concat(child: Affine2D): Affine2D = Affine2D(
            a = a * child.a + c * child.b,
            b = b * child.a + d * child.b,
            c = a * child.c + c * child.d,
            d = b * child.c + d * child.d,
            tx = a * child.tx + c * child.ty + tx,
            ty = b * child.tx + d * child.ty + ty
        )

        fun invert(): Affine2D? {
            val det = a * d - b * c
            if (abs(det) < 1e-6f) return null
            val invDet = 1f / det
            return Affine2D(
                a = d * invDet,
                b = -b * invDet,
                c = -c * invDet,
                d = a * invDet,
                tx = (c * ty - d * tx) * invDet,
                ty = (b * tx - a * ty) * invDet
            )
        }

        fun toAndroidMatrixValues(): FloatArray = floatArrayOf(
            a, c, tx,
            b, d, ty,
            0f, 0f, 1f
        )

        companion object {
            val Identity = Affine2D()

            fun fromTransform(t: Transform2D, width: Float, height: Float): Affine2D {
                val px = width * t.anchorX
                val py = height * t.anchorY
                val rad = (t.rotationDegrees * PI / 180.0)
                val cosR = cos(rad).toFloat()
                val sinR = sin(rad).toFloat()
                // Matrix = T(tx + px, ty + py) * R(rot) * S(sx, sy) * T(-px, -py)
                val mA = cosR * t.scaleX
                val mB = sinR * t.scaleX
                val mC = -sinR * t.scaleY
                val mD = cosR * t.scaleY
                val mTx = t.translateX + px - (mA * px + mC * py)
                val mTy = t.translateY + py - (mB * px + mD * py)
                return Affine2D(mA, mB, mC, mD, mTx, mTy)
            }
        }
    }

    data class TrackVelocity(
        val vxPx: Float = 0f,
        val vyPx: Float = 0f,
        val dRotDeg: Float = 0f,
        val dScale: Float = 0f
    ) {
        val speedMagnitude: Float
            get() = hypot(vxPx, vyPx) + abs(dRotDeg) * 3.5f + abs(dScale) * 260f
    }

    fun lerp(start: Float, end: Float, t: Float): Float =
        start + (end - start) * t

    fun lerpAngleDegrees(startDeg: Float, endDeg: Float, t: Float): Float {
        var delta = (endDeg - startDeg) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return startDeg + delta * t
    }

    /**
     * Maps raw [frameTime] into [inFrame..outFrame] honoring Off, Loop, or Ping-Pong cycle modes.
     */
    fun applyLoopMode(frameTime: Float, inFrame: Int, outFrame: Int, loopMode: LoopMode): Float {
        val start = inFrame.coerceAtLeast(0).toFloat()
        val end = outFrame.coerceAtLeast(inFrame + 1).toFloat()
        val span = (end - start).coerceAtLeast(1f)
        if (loopMode == LoopMode.OFF) return frameTime.coerceAtLeast(0f)

        val rel = frameTime - start
        if (rel < 0f) return start

        return when (loopMode) {
            LoopMode.OFF -> frameTime
            LoopMode.LOOP -> start + (rel % (span + 1f))
            LoopMode.PING_PONG -> {
                val period = span * 2f
                val mod = rel % period
                if (mod <= span) start + mod else end - (mod - span)
            }
        }
    }

    /**
     * Evaluates Cubic Bezier (plus analytic Bounce & Elastic presets) at normalized time [x] in [0, 1].
     */
    fun evaluateCubicBezier(easing: KeyframeEasing, x: Float): Float {
        val clampedX = x.coerceIn(0f, 1f)
        if (easing == KeyframeEasing.StepHold) return if (clampedX >= 1f) 1f else 0f
        if (easing == KeyframeEasing.Linear) return clampedX
        if (clampedX <= 0f) return 0f
        if (clampedX >= 1f) return 1f

        if (easing.name.equals("Bounce", ignoreCase = true)) {
            return evaluateBounceOut(clampedX)
        }
        if (easing.name.equals("Elastic", ignoreCase = true)) {
            return evaluateElasticOut(clampedX)
        }

        val cx = 3f * easing.x1
        val bx = 3f * (easing.x2 - easing.x1) - cx
        val ax = 1f - cx - bx

        val cy = 3f * easing.y1
        val by = 3f * (easing.y2 - easing.y1) - cy
        val ay = 1f - cy - by

        fun sampleX(u: Float): Float = ((ax * u + bx) * u + cx) * u
        fun sampleY(u: Float): Float = ((ay * u + by) * u + cy) * u
        fun sampleDerivX(u: Float): Float = (3f * ax * u + 2f * bx) * u + cx

        var u = clampedX
        for (i in 0 until 6) {
            val err = sampleX(u) - clampedX
            if (abs(err) < 1e-5f) return sampleY(u)
            val deriv = sampleDerivX(u)
            if (abs(deriv) < 1e-6f) break
            u = (u - err / deriv).coerceIn(0f, 1f)
        }

        var lo = 0f
        var hi = 1f
        u = clampedX
        for (i in 0 until 12) {
            val err = sampleX(u) - clampedX
            if (abs(err) < 1e-5f) break
            if (err < 0f) lo = u else hi = u
            u = 0.5f * (lo + hi)
        }
        return sampleY(u)
    }

    private fun evaluateBounceOut(t: Float): Float {
        val n1 = 7.5625f
        val d1 = 2.75f
        return when {
            t < 1f / d1 -> n1 * t * t
            t < 2f / d1 -> { val x = t - 1.5f / d1; n1 * x * x + 0.75f }
            t < 2.5f / d1 -> { val x = t - 2.25f / d1; n1 * x * x + 0.9375f }
            else -> { val x = t - 2.625f / d1; n1 * x * x + 0.984375f }
        }
    }

    private fun evaluateElasticOut(t: Float): Float {
        val c4 = (2f * PI.toFloat()) / 3f
        return (2.0.pow((-10.0 * t)).toFloat() * sin((t * 10f - 0.75f) * c4)) + 1f
    }

    fun evaluateTrackAtFrame(track: Track, frameTime: Float): EvaluatedTrackState {
        var transform = Transform2D.Identity
        var opacity = track.opacity
        var filter = FilterState.Neutral
        var warp = WarpMesh2D.Identity
        var trimPath: TrimPathState? = track.vectorShape?.trimPath
        var revealMask: RevealMaskState? = track.revealMask

        for (kfTrack in track.keyframeTracks) {
            if (!kfTrack.isEnabled || kfTrack.keyframes.isEmpty()) continue
            val evaluated = evaluateKeyframeTrack(kfTrack, frameTime) ?: continue
            when (evaluated) {
                is KeyframeValue.Transform -> transform = evaluated.value
                is KeyframeValue.Opacity -> opacity = (evaluated.alpha * track.opacity).coerceIn(0f, 1f)
                is KeyframeValue.Filter -> filter = evaluated.value
                is KeyframeValue.Warp -> warp = evaluated.value
                is KeyframeValue.TrimPath -> trimPath = evaluated.value
                is KeyframeValue.Mask -> revealMask = evaluated.value
            }
        }
        return EvaluatedTrackState(transform, opacity, filter, warp, trimPath, revealMask)
    }

    /**
     * Checks whether linking [childId] -> [candidateParentId] would form a circular parent loop.
     */
    fun wouldCreateParentCycle(
        childId: String,
        candidateParentId: String?,
        allTracks: List<Track>
    ): Boolean {
        if (candidateParentId == null) return false
        if (candidateParentId == childId) return true
        val byId = allTracks.associateBy { it.id }
        val visited = HashSet<String>()
        var cursor: String? = candidateParentId
        while (cursor != null) {
            if (cursor == childId) return true
            if (!visited.add(cursor)) return true
            cursor = byId[cursor]?.parentTrackId
        }
        return false
    }

    /**
     * Evaluates the full hierarchical world Affine2D transform for [track] by composing
     * all ancestor parent transforms (with strict cycle protection).
     */
    fun evaluateWorldAffine(
        track: Track,
        allTracks: List<Track>,
        frameTime: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        inFrame: Int = 0,
        outFrame: Int = Int.MAX_VALUE / 2
    ): Affine2D {
        val byId = allTracks.associateBy { it.id }
        val chain = ArrayList<Track>(4)
        val visited = HashSet<String>()
        var curr: Track? = track
        while (curr != null && visited.add(curr.id) && chain.size < 16) {
            chain.add(curr)
            curr = curr.parentTrackId?.let { byId[it] }
        }
        var world = Affine2D.Identity
        for (i in chain.lastIndex downTo 0) {
            val node = chain[i]
            val effTime = if (node.loopMode != LoopMode.OFF && outFrame < Int.MAX_VALUE / 4) {
                applyLoopMode(frameTime, inFrame, outFrame, node.loopMode)
            } else frameTime
            val localT = evaluateTrackAtFrame(node, effTime).transform
            val localAffine = Affine2D.fromTransform(localT, canvasWidth, canvasHeight)
            world = world.concat(localAffine)
        }
        return world
    }

    /**
     * Composes hierarchical world Transform2D approximation (translation, scale, rotation)
     * useful for UI overlays, pivot display, and snapping.
     */
    fun composeWorldTransform(
        track: Track,
        allTracks: List<Track>,
        frameTime: Float,
        canvasWidth: Float,
        canvasHeight: Float
    ): Transform2D {
        val local = evaluateTrackAtFrame(track, frameTime).transform
        if (track.parentTrackId == null) return local
        val world = evaluateWorldAffine(track, allTracks, frameTime, canvasWidth, canvasHeight)
        val px = canvasWidth * local.anchorX
        val py = canvasHeight * local.anchorY
        val (wx, wy) = world.mapPoint(px, py)
        val sx = hypot(world.a, world.b).coerceAtLeast(0.01f)
        val sy = hypot(world.c, world.d).coerceAtLeast(0.01f)
        val rotDeg = (atan2(world.b.toDouble(), world.a.toDouble()) * 180.0 / PI).toFloat()
        return Transform2D(
            translateX = wx - px,
            translateY = wy - py,
            scaleX = sx,
            scaleY = sy,
            rotationDegrees = rotDeg,
            anchorX = local.anchorX,
            anchorY = local.anchorY
        )
    }

    /**
     * Evaluates the optional 2D Scene Camera track (Pan, Zoom, Rotation + deterministic Camera Shake).
     */
    fun evaluateCameraAtFrame(project: AnimationProject, frameTime: Float): EvaluatedCameraState {
        val camTrack = project.tracks.firstOrNull { it.type == TrackType.CAMERA && it.isVisible }
            ?: return EvaluatedCameraState(isActive = false)
        val effTime = applyLoopMode(frameTime, project.inFrame, project.outFrame, camTrack.loopMode)
        val base = evaluateTrackAtFrame(camTrack, effTime).transform
        val intensity = camTrack.cameraShakeIntensity.coerceIn(0f, 1f)
        if (intensity <= 0.001f) {
            return EvaluatedCameraState(transform = base, isActive = true)
        }
        val tSec = frameTime / project.fps.coerceAtLeast(1).toFloat()
        val freq = camTrack.cameraShakeFrequency.coerceIn(1f, 30f)
        val maxShiftPx = intensity * 42f
        val maxRotDeg = intensity * 4.5f
        val shakeDx = (sin(tSec * freq * 2.0 * PI * 1.0) * 0.62 +
            sin(tSec * freq * 2.0 * PI * 2.37 + 1.1) * 0.38).toFloat() * maxShiftPx
        val shakeDy = (cos(tSec * freq * 2.0 * PI * 1.19 + 0.5) * 0.65 +
            sin(tSec * freq * 2.0 * PI * 2.83 + 2.4) * 0.35).toFloat() * maxShiftPx
        val shakeRot = (sin(tSec * freq * 2.0 * PI * 0.87 + 1.9)).toFloat() * maxRotDeg
        return EvaluatedCameraState(
            transform = base,
            shakeDx = shakeDx,
            shakeDy = shakeDy,
            shakeRotationDegrees = shakeRot,
            isActive = true
        )
    }

    /**
     * Computes instantaneous per-frame world velocity of [track] for Auto Velocity Motion Blur.
     */
    fun computeTrackVelocity(
        track: Track,
        allTracks: List<Track>,
        frameTime: Float,
        canvasWidth: Float,
        canvasHeight: Float
    ): TrackVelocity {
        val dt = 0.5f
        val prevTime = (frameTime - dt).coerceAtLeast(0f)
        if (abs(frameTime - prevTime) < 1e-4f) return TrackVelocity()
        val cur = composeWorldTransform(track, allTracks, frameTime, canvasWidth, canvasHeight)
        val prev = composeWorldTransform(track, allTracks, prevTime, canvasWidth, canvasHeight)
        val invDt = 1f / (frameTime - prevTime)
        var dRot = (cur.rotationDegrees - prev.rotationDegrees) % 360f
        if (dRot > 180f) dRot -= 360f
        if (dRot < -180f) dRot += 360f
        return TrackVelocity(
            vxPx = (cur.translateX - prev.translateX) * invDt,
            vyPx = (cur.translateY - prev.translateY) * invDt,
            dRotDeg = dRot * invDt,
            dScale = ((cur.scaleX - prev.scaleX) + (cur.scaleY - prev.scaleY)) * 0.5f * invDt
        )
    }

    fun evaluateKeyframeTrack(track: KeyframeTrack, frameTime: Float): KeyframeValue? {
        val keys = track.sortedKeyframes
        if (keys.isEmpty()) return null
        if (keys.size == 1 || frameTime <= keys.first().frameIndex.toFloat()) return keys.first().value
        if (frameTime >= keys.last().frameIndex.toFloat()) return keys.last().value

        var prev: Keyframe = keys.first()
        var next: Keyframe = keys.last()
        for (i in 0 until keys.size - 1) {
            val k0 = keys[i]
            val k1 = keys[i + 1]
            if (frameTime >= k0.frameIndex.toFloat() && frameTime <= k1.frameIndex.toFloat()) {
                prev = k0
                next = k1
                break
            }
        }

        val span = (next.frameIndex - prev.frameIndex).toFloat()
        if (span <= 0f) return next.value

        val rawT = ((frameTime - prev.frameIndex.toFloat()) / span).coerceIn(0f, 1f)
        val easedT = evaluateCubicBezier(prev.easingToNext, rawT)
        return interpolateValues(prev.value, next.value, easedT)
    }

    private fun interpolateValues(start: KeyframeValue, end: KeyframeValue, t: Float): KeyframeValue = when {
        start is KeyframeValue.Transform && end is KeyframeValue.Transform -> {
            val a = start.value
            val b = end.value
            // Quadratic Bezier curved motion path using midpoint + (pathControlDx, pathControlDy)
            val midX = (a.translateX + b.translateX) * 0.5f + a.pathControlDx
            val midY = (a.translateY + b.translateY) * 0.5f + a.pathControlDy
            val inv = 1f - t
            val tx = inv * inv * a.translateX + 2f * inv * t * midX + t * t * b.translateX
            val ty = inv * inv * a.translateY + 2f * inv * t * midY + t * t * b.translateY

            KeyframeValue.Transform(
                Transform2D(
                    translateX = tx,
                    translateY = ty,
                    scaleX = lerp(a.scaleX, b.scaleX, t),
                    scaleY = lerp(a.scaleY, b.scaleY, t),
                    rotationDegrees = lerpAngleDegrees(a.rotationDegrees, b.rotationDegrees, t),
                    anchorX = lerp(a.anchorX, b.anchorX, t),
                    anchorY = lerp(a.anchorY, b.anchorY, t)
                )
            )
        }

        start is KeyframeValue.Opacity && end is KeyframeValue.Opacity ->
            KeyframeValue.Opacity(lerp(start.alpha, end.alpha, t).coerceIn(0f, 1f))

        start is KeyframeValue.Filter && end is KeyframeValue.Filter -> {
            val a = start.value; val b = end.value
            KeyframeValue.Filter(
                FilterState(
                    gaussianBlurRadius = lerp(a.gaussianBlurRadius, b.gaussianBlurRadius, t).coerceAtLeast(0f),
                    hueShiftDegrees = lerp(a.hueShiftDegrees, b.hueShiftDegrees, t),
                    saturation = lerp(a.saturation, b.saturation, t).coerceAtLeast(0f),
                    brightness = lerp(a.brightness, b.brightness, t).coerceAtLeast(0f)
                )
            )
        }

        start is KeyframeValue.Warp && end is KeyframeValue.Warp -> {
            val a = start.value; val b = end.value
            KeyframeValue.Warp(
                WarpMesh2D(
                    topLeftDx = lerp(a.topLeftDx, b.topLeftDx, t),
                    topLeftDy = lerp(a.topLeftDy, b.topLeftDy, t),
                    topRightDx = lerp(a.topRightDx, b.topRightDx, t),
                    topRightDy = lerp(a.topRightDy, b.topRightDy, t),
                    bottomRightDx = lerp(a.bottomRightDx, b.bottomRightDx, t),
                    bottomRightDy = lerp(a.bottomRightDy, b.bottomRightDy, t),
                    bottomLeftDx = lerp(a.bottomLeftDx, b.bottomLeftDx, t),
                    bottomLeftDy = lerp(a.bottomLeftDy, b.bottomLeftDy, t)
                )
            )
        }

        start is KeyframeValue.TrimPath && end is KeyframeValue.TrimPath -> {
            val a = start.value; val b = end.value
            KeyframeValue.TrimPath(
                TrimPathState(
                    trimStart = lerp(a.trimStart, b.trimStart, t).coerceIn(0f, 1f),
                    trimEnd = lerp(a.trimEnd, b.trimEnd, t).coerceIn(0f, 1f),
                    trimOffset = lerp(a.trimOffset, b.trimOffset, t)
                )
            )
        }

        start is KeyframeValue.Mask && end is KeyframeValue.Mask -> {
            val a = start.value; val b = end.value
            KeyframeValue.Mask(
                RevealMaskState(
                    type = if (t < 0.5f) a.type else b.type,
                    centerX = lerp(a.centerX, b.centerX, t),
                    centerY = lerp(a.centerY, b.centerY, t),
                    width = lerp(a.width, b.width, t).coerceIn(0.02f, 2f),
                    height = lerp(a.height, b.height, t).coerceIn(0.02f, 2f),
                    featherPx = lerp(a.featherPx, b.featherPx, t).coerceAtLeast(0f),
                    angleDegrees = lerpAngleDegrees(a.angleDegrees, b.angleDegrees, t),
                    invert = if (t < 0.5f) a.invert else b.invert
                )
            )
        }

        else -> start
    }

    fun formatTimecode(frame: Float, fps: Int): String {
        val safeFps = fps.coerceAtLeast(1)
        val totalFrames = floor(frame.coerceAtLeast(0f)).toInt()
        val f = totalFrames % safeFps
        val totalSeconds = totalFrames / safeFps
        val s = totalSeconds % 60
        val m = totalSeconds / 60
        return "%02d:%02d:%02d".format(m, s, f)
    }

    fun hasKeyframeAt(track: Track, property: KeyframeProperty, frameIndex: Int): Boolean {
        val channel = track.keyframeTrackFor(property) ?: return false
        return channel.keyframes.any { it.frameIndex == frameIndex }
    }
}
