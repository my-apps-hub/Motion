package com.example.domain.math

import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeTrack
import com.example.domain.model.KeyframeValue
import com.example.domain.model.Transform2D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationMathTest {

    @Test
    fun evaluateCubicBezier_endpointsAndSymmetry() {
        assertEquals(0f, AnimationMath.evaluateCubicBezier(KeyframeEasing.EaseInOut, 0f), 1e-4f)
        assertEquals(1f, AnimationMath.evaluateCubicBezier(KeyframeEasing.EaseInOut, 1f), 1e-4f)
        assertEquals(0.5f, AnimationMath.evaluateCubicBezier(KeyframeEasing.EaseInOut, 0.5f), 1e-3f)
        assertEquals(0.35f, AnimationMath.evaluateCubicBezier(KeyframeEasing.Linear, 0.35f), 1e-4f)
        assertEquals(0f, AnimationMath.evaluateCubicBezier(KeyframeEasing.StepHold, 0.99f), 1e-4f)
        assertEquals(1f, AnimationMath.evaluateCubicBezier(KeyframeEasing.StepHold, 1.0f), 1e-4f)
    }

    @Test
    fun lerpAngleDegrees_takesShortestArc() {
        val mid = AnimationMath.lerpAngleDegrees(350f, 10f, 0.5f)
        assertEquals(360f, mid, 1e-3f)

        val reverseMid = AnimationMath.lerpAngleDegrees(10f, 350f, 0.5f)
        assertEquals(0f, reverseMid, 1e-3f)
    }

    @Test
    fun evaluateKeyframeTrack_interpolatesTransform() {
        val track = KeyframeTrack(
            id = "kf_t",
            property = KeyframeProperty.TRANSFORM,
            keyframes = listOf(
                Keyframe(
                    id = "k0",
                    frameIndex = 0,
                    value = KeyframeValue.Transform(Transform2D(translateX = 0f, scaleX = 1f)),
                    easingToNext = KeyframeEasing.Linear
                ),
                Keyframe(
                    id = "k1",
                    frameIndex = 20,
                    value = KeyframeValue.Transform(Transform2D(translateX = 200f, scaleX = 2f)),
                    easingToNext = KeyframeEasing.Linear
                )
            )
        )

        val mid = AnimationMath.evaluateKeyframeTrack(track, 10f)
        assertTrue(mid is KeyframeValue.Transform)
        val t = (mid as KeyframeValue.Transform).value
        assertEquals(100f, t.translateX, 1e-3f)
        assertEquals(1.5f, t.scaleX, 1e-3f)
    }

    @Test
    fun formatTimecode_formatsMinutesSecondsFrames() {
        assertEquals("00:00:00", AnimationMath.formatTimecode(0f, 24))
        assertEquals("00:01:00", AnimationMath.formatTimecode(24f, 24))
        assertEquals("00:01:12", AnimationMath.formatTimecode(36.7f, 24))
        assertEquals("01:02:05", AnimationMath.formatTimecode((62 * 24 + 5).toFloat(), 24))
    }
}
