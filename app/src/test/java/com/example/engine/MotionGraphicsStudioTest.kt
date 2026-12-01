package com.example.engine

import com.example.domain.math.AnimationMath
import com.example.domain.model.AlignAction
import com.example.domain.model.AnimationProject
import com.example.domain.model.BeatMarker
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeTrack
import com.example.domain.model.KeyframeValue
import com.example.domain.model.LiveTextData
import com.example.domain.model.RevealMaskState
import com.example.domain.model.RevealMaskType
import com.example.domain.model.TextAnimPreset
import com.example.domain.model.Track
import com.example.domain.model.TrackType
import com.example.domain.model.Transform2D
import com.example.domain.model.TrimPathState
import com.example.domain.model.VectorShapeData
import com.example.domain.model.VectorShapeType
import com.example.engine.animation.MotionGraphicsHelpers
import com.example.engine.audio.StudioAudioEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class MotionGraphicsStudioTest {

    @Test
    fun magneticSnap_snapsToCanvasCenterCyanAndOtherLayerMagenta() {
        val canvasW = 1280f
        val canvasH = 720f
        val boxTrack = Track(
            id = "shape_1",
            name = "Box 1",
            type = TrackType.VECTOR_SHAPE,
            accentColorArgb = 0xFF0A84FFL,
            vectorShape = VectorShapeData(type = VectorShapeType.RECTANGLE, widthPx = 200f, heightPx = 120f)
        )
        val otherTrack = Track(
            id = "shape_2",
            name = "Box 2",
            type = TrackType.VECTOR_SHAPE,
            accentColorArgb = 0xFFBF5AF2L,
            vectorShape = VectorShapeData(type = VectorShapeType.RECTANGLE, widthPx = 200f, heightPx = 120f),
            keyframeTracks = listOf(
                KeyframeTrack(
                    id = "kt_other",
                    property = KeyframeProperty.TRANSFORM,
                    keyframes = listOf(
                        Keyframe("k0", 0, KeyframeValue.Transform(Transform2D(translateX = 250f, translateY = -120f)))
                    )
                )
            )
        )

        // Near canvas center (6px off) -> snaps cleanly to 0f with cyan canvas guides
        val centerSnap = MotionGraphicsHelpers.computeMagneticSnap(
            targetTrack = boxTrack,
            proposedTransform = Transform2D(translateX = 6f, translateY = -5f),
            allTracks = listOf(boxTrack, otherTrack),
            canvasW = canvasW,
            canvasH = canvasH,
            frameTime = 0f,
            thresholdPx = 16f
        )
        assertEquals(0f, centerSnap.transform.translateX, 0.01f)
        assertEquals(0f, centerSnap.transform.translateY, 0.01f)
        assertTrue(centerSnap.guides.any { it.isVertical && it.isCanvasGuide })
        assertTrue(centerSnap.guides.any { !it.isVertical && it.isCanvasGuide })

        // Near otherTrack's center X (250f + 7f) -> snaps to 250f with magenta layer guide
        val layerSnap = MotionGraphicsHelpers.computeMagneticSnap(
            targetTrack = boxTrack,
            proposedTransform = Transform2D(translateX = 257f, translateY = 140f),
            allTracks = listOf(boxTrack, otherTrack),
            canvasW = canvasW,
            canvasH = canvasH,
            frameTime = 0f,
            thresholdPx = 16f
        )
        assertEquals(250f, layerSnap.transform.translateX, 0.01f)
        assertTrue(layerSnap.guides.any { it.isVertical && !it.isCanvasGuide })
    }

    @Test
    fun oneTapAlignActions_alignBoundsPreciselyToStage() {
        val canvasW = 1280f
        val canvasH = 720f
        val shapeTrack = Track(
            id = "s1",
            name = "Rect",
            type = TrackType.VECTOR_SHAPE,
            accentColorArgb = 0xFF0A84FFL,
            vectorShape = VectorShapeData(widthPx = 300f, heightPx = 180f)
        )
        val displaced = Transform2D(translateX = 140f, translateY = -85f)

        val centerH = MotionGraphicsHelpers.computeAlignedTransform(AlignAction.CENTER_H, shapeTrack, displaced, canvasW, canvasH)
        assertEquals(0f, centerH.translateX, 0.01f)

        val leftAligned = MotionGraphicsHelpers.computeAlignedTransform(AlignAction.LEFT, shapeTrack, displaced, canvasW, canvasH)
        val leftBounds = MotionGraphicsHelpers.worldBoundsFor(shapeTrack, leftAligned, canvasW, canvasH)
        assertEquals(0f, leftBounds.left, 0.1f)

        val rightAligned = MotionGraphicsHelpers.computeAlignedTransform(AlignAction.RIGHT, shapeTrack, displaced, canvasW, canvasH)
        val rightBounds = MotionGraphicsHelpers.worldBoundsFor(shapeTrack, rightAligned, canvasW, canvasH)
        assertEquals(canvasW, rightBounds.right, 0.1f)

        val fitStage = MotionGraphicsHelpers.computeAlignedTransform(AlignAction.FIT_STAGE, shapeTrack, displaced, canvasW, canvasH)
        assertTrue(fitStage.scaleX > 1.5f)
        assertEquals(fitStage.scaleX, fitStage.scaleY, 0.001f)
    }

    @Test
    fun trimPathAndRevealMaskKeyframes_interpolateSmoothly() {
        val track = Track(
            id = "v1",
            name = "Ring",
            type = TrackType.VECTOR_SHAPE,
            accentColorArgb = 0xFF0A84FFL,
            vectorShape = VectorShapeData(type = VectorShapeType.ELLIPSE, trimPath = TrimPathState(0f, 0f, 0f)),
            revealMask = RevealMaskState(type = RevealMaskType.RECTANGLE, width = 0.1f, height = 0.8f),
            keyframeTracks = listOf(
                KeyframeTrack(
                    id = "kt_trim",
                    property = KeyframeProperty.TRIM_PATH,
                    keyframes = listOf(
                        Keyframe("t0", 0, KeyframeValue.TrimPath(TrimPathState(0f, 0f, 0f)), KeyframeEasing.Linear),
                        Keyframe("t1", 10, KeyframeValue.TrimPath(TrimPathState(0f, 1f, 0.5f)), KeyframeEasing.Linear)
                    )
                ),
                KeyframeTrack(
                    id = "kt_mask",
                    property = KeyframeProperty.MASK,
                    keyframes = listOf(
                        Keyframe("m0", 0, KeyframeValue.Mask(RevealMaskState(RevealMaskType.RECTANGLE, width = 0.1f, featherPx = 0f)), KeyframeEasing.Linear),
                        Keyframe("m1", 10, KeyframeValue.Mask(RevealMaskState(RevealMaskType.RECTANGLE, width = 0.9f, featherPx = 20f)), KeyframeEasing.Linear)
                    )
                )
            )
        )

        val mid = AnimationMath.evaluateTrackAtFrame(track, 5f)
        val trim = requireNotNull(mid.trimPath)
        assertEquals(0.5f, trim.trimEnd, 0.02f)
        assertEquals(0.25f, trim.trimOffset, 0.02f)

        val mask = requireNotNull(mid.revealMask)
        assertEquals(0.5f, mask.width, 0.02f)
        assertEquals(10f, mask.featherPx, 0.2f)
    }

    @Test
    fun layerParenting_inheritsParentWorldTransformAndBlocksCycles() {
        val parent = Track(
            id = "parent",
            name = "Parent",
            type = TrackType.VECTOR_SHAPE,
            accentColorArgb = 0xFF0A84FFL,
            keyframeTracks = listOf(
                KeyframeTrack(
                    id = "kt_parent",
                    property = KeyframeProperty.TRANSFORM,
                    keyframes = listOf(
                        Keyframe("pk0", 0, KeyframeValue.Transform(Transform2D(translateX = 120f, translateY = -40f, scaleX = 2f, scaleY = 2f)))
                    )
                )
            )
        )
        val child = Track(
            id = "child",
            name = "Child",
            type = TrackType.TEXT,
            accentColorArgb = 0xFFFF9F0AL,
            parentTrackId = "parent",
            liveText = LiveTextData(text = "Hello"),
            keyframeTracks = listOf(
                KeyframeTrack(
                    id = "kt_child",
                    property = KeyframeProperty.TRANSFORM,
                    keyframes = listOf(
                        Keyframe("ck0", 0, KeyframeValue.Transform(Transform2D(translateX = 50f, translateY = 10f)))
                    )
                )
            )
        )
        val tracks = listOf(parent, child)

        assertTrue(AnimationMath.wouldCreateParentCycle("parent", "child", tracks))
        assertTrue(AnimationMath.wouldCreateParentCycle("child", "child", tracks))
        assertFalse(AnimationMath.wouldCreateParentCycle("child", null, tracks))

        val childWorld = AnimationMath.composeWorldTransform(child, tracks, 0f, 1280f, 720f)
        // Parent scales by 2 around center and translates by +120, so child's +50 becomes +100 + 120 = +220
        assertEquals(220f, childWorld.translateX, 0.5f)
        assertEquals(-20f, childWorld.translateY, 0.5f)
        assertEquals(2f, childWorld.scaleX, 0.01f)
    }

    @Test
    fun autoStagger_offsetsVisibleVisualTracksSequentially() {
        val t1 = Track(id = "t1", name = "Title", type = TrackType.TEXT, accentColorArgb = 0xFFFF9F0AL, liveText = LiveTextData(animPreset = TextAnimPreset.WORD_POP, animStartFrame = 0))
        val t2 = Track(id = "t2", name = "Accent", type = TrackType.VECTOR_SHAPE, accentColorArgb = 0xFF0A84FFL, vectorShape = VectorShapeData())
        val t3 = Track(id = "t3", name = "Camera", type = TrackType.CAMERA, accentColorArgb = 0xFF30D158L)

        val (staggered, newDuration) = MotionGraphicsHelpers.staggerTracks(listOf(t1, t2, t3), stepFrames = 5, currentDurationFrames = 24)
        assertEquals(0, staggered[0].startFrame)
        assertEquals(5, staggered[1].startFrame)
        // Camera track is NOT staggered as a visual motion layer
        assertEquals(0, staggered[2].startFrame)
        assertTrue(newDuration >= 24)
    }

    @Test
    fun sceneCameraShakeAndVelocityMotionBlur_produceDeterministicValues() {
        val camTrack = Track(
            id = "cam",
            name = "2D Camera",
            type = TrackType.CAMERA,
            accentColorArgb = 0xFF30D158L,
            cameraShakeIntensity = 0.6f,
            cameraShakeFrequency = 10f,
            keyframeTracks = listOf(
                KeyframeTrack(
                    id = "kt_cam",
                    property = KeyframeProperty.TRANSFORM,
                    keyframes = listOf(
                        Keyframe("c0", 0, KeyframeValue.Transform(Transform2D(scaleX = 1.25f, scaleY = 1.25f)))
                    )
                )
            )
        )
        val project = AnimationProject(
            id = "p_cam",
            title = "Camera Test",
            fps = 12,
            durationFrames = 24,
            tracks = listOf(camTrack)
        )
        val evalA = AnimationMath.evaluateCameraAtFrame(project, 4f)
        val evalB = AnimationMath.evaluateCameraAtFrame(project, 4f)
        val evalLater = AnimationMath.evaluateCameraAtFrame(project, 7f)

        assertTrue(evalA.isActive)
        assertEquals(1.25f, evalA.transform.scaleX, 0.01f)
        assertEquals(evalA.shakeDx, evalB.shakeDx, 0.0001f)
        assertNotEquals(evalA.shakeDx, evalLater.shakeDx)

        val fastTrack = Track(
            id = "fast",
            name = "Fast Shape",
            type = TrackType.VECTOR_SHAPE,
            accentColorArgb = 0xFF0A84FFL,
            keyframeTracks = listOf(
                KeyframeTrack(
                    id = "kt_fast",
                    property = KeyframeProperty.TRANSFORM,
                    keyframes = listOf(
                        Keyframe("f0", 0, KeyframeValue.Transform(Transform2D(translateX = 0f)), KeyframeEasing.Linear),
                        Keyframe("f1", 10, KeyframeValue.Transform(Transform2D(translateX = 400f)), KeyframeEasing.Linear)
                    )
                )
            )
        )
        val vel = AnimationMath.computeTrackVelocity(fastTrack, listOf(fastTrack), 5f, 1280f, 720f)
        assertEquals(40f, vel.vxPx, 1.5f)
        assertTrue(vel.speedMagnitude > 35f)
    }

    @Test
    fun audioBeatDetectorAndBeatSnapping_detects120BpmTransients() {
        val sampleRate = 16000
        val durationSec = 2
        val pcm = ShortArray(sampleRate * durationSec)
        // Inject sharp kick pulses at 0.5s, 1.0s, 1.5s (120 BPM)
        val beatTimesSec = listOf(0.5f, 1.0f, 1.5f)
        for (bt in beatTimesSec) {
            val startIdx = (bt * sampleRate).toInt()
            for (k in 0 until 900) {
                if (startIdx + k < pcm.size) {
                    val env = exp(-k / 240.0)
                    val s = sin(2.0 * PI * 90.0 * k / sampleRate) * env * 28000.0
                    pcm[startIdx + k] = s.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
        }

        val markers = StudioAudioEngine.detectBeatsFromPcmSamples(
            samples = pcm,
            sampleRate = sampleRate,
            fps = 12,
            totalFrames = 24,
            startFrame = 0
        )
        assertTrue("Expected at least 3 beats, got ${markers.size}", markers.size >= 3)
        // 0.5s @ 12fps = frame 6; 1.0s = frame 12; 1.5s = frame 18
        assertTrue(markers.any { abs(it.frameIndex - 6) <= 1 })
        assertTrue(markers.any { abs(it.frameIndex - 12) <= 1 })
        assertTrue(markers.any { abs(it.frameIndex - 18) <= 1 })

        // Test magnetic snapping of dragged keyframe to beat marker
        val snapped = MotionGraphicsHelpers.snapFrameToBeatMarkers(
            rawFrame = 11,
            beatMarkers = listOf(BeatMarker("b1", frameIndex = 12, isManual = false)),
            thresholdFrames = 1
        )
        assertEquals(12, snapped)
    }
}
