package com.example.engine

import com.example.domain.model.EasyMotionPreset
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeValue
import com.example.domain.model.MotionFeel
import com.example.domain.model.RevealMaskType
import com.example.domain.model.SplitCanvasPreset
import com.example.domain.model.SplitDividerLine
import com.example.domain.model.Transform2D
import com.example.engine.animation.MotionPathFitter
import com.example.engine.bitmap.SplitCanvasEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BeginnerUsabilityStudioTest {

    @Test
    fun splitCanvasPresetsProduceExactDisjointZoneCounts() {
        val w = 1280f
        val h = 720f

        val twoV = SplitCanvasEngine.computeSplitZones(
            SplitCanvasEngine.buildPresetDividers(SplitCanvasPreset.TWO_VERTICAL), w, h
        )
        assertEquals(2, twoV.size)

        val twoH = SplitCanvasEngine.computeSplitZones(
            SplitCanvasEngine.buildPresetDividers(SplitCanvasPreset.TWO_HORIZONTAL), w, h
        )
        assertEquals(2, twoH.size)

        val diag = SplitCanvasEngine.computeSplitZones(
            SplitCanvasEngine.buildPresetDividers(SplitCanvasPreset.DIAGONAL), w, h
        )
        assertEquals(2, diag.size)

        val threeCols = SplitCanvasEngine.computeSplitZones(
            SplitCanvasEngine.buildPresetDividers(SplitCanvasPreset.THREE_COLUMNS), w, h
        )
        assertEquals(3, threeCols.size)

        val threeRows = SplitCanvasEngine.computeSplitZones(
            SplitCanvasEngine.buildPresetDividers(SplitCanvasPreset.THREE_ROWS), w, h
        )
        assertEquals(3, threeRows.size)

        val quads = SplitCanvasEngine.computeSplitZones(
            SplitCanvasEngine.buildPresetDividers(SplitCanvasPreset.FOUR_QUADRANTS), w, h
        )
        assertEquals(4, quads.size)
        assertEquals(4, quads.map { it.zoneKey }.toSet().size)
    }

    @Test
    fun splitCanvasFindZoneKeyTargetsOnlyTappedZoneAndCustomLinesWork() {
        val w = 1000f
        val h = 1000f
        val quadLines = SplitCanvasEngine.buildPresetDividers(SplitCanvasPreset.FOUR_QUADRANTS)

        val tl = SplitCanvasEngine.findZoneKeyAt(quadLines, 200f, 200f, w, h)
        val tr = SplitCanvasEngine.findZoneKeyAt(quadLines, 800f, 200f, w, h)
        val bl = SplitCanvasEngine.findZoneKeyAt(quadLines, 200f, 800f, w, h)
        val br = SplitCanvasEngine.findZoneKeyAt(quadLines, 800f, 800f, w, h)

        assertEquals(4, setOf(tl, tr, bl, br).size)
        // Same quadrant returns identical key
        assertEquals(tl, SplitCanvasEngine.findZoneKeyAt(quadLines, 350f, 120f, w, h))

        // Adding a custom diagonal line through center splits 4 quadrants into 6 regions
        val custom = quadLines + SplitDividerLine("custom_diag", 0.1f, 0.9f, 0.9f, 0.1f)
        val zones = SplitCanvasEngine.computeSplitZones(custom, w, h)
        assertEquals(6, zones.size)
    }

    @Test
    fun motionPathFitterSimplifiesAndAutoOrientsAlongCurvedPath() {
        // Generate a smooth sweeping arc of 60 raw stylus points across 1280x720 stage
        val rawPts = (0..60).map { i ->
            val t = i / 60f
            val x = 160f + t * 960f
            val y = 520f - kotlin.math.sin(t * Math.PI).toFloat() * 340f
            x to y
        }

        val keys = MotionPathFitter.fitMotionPathKeyframes(
            rawStagePoints = rawPts,
            baseTransform = Transform2D.Identity,
            canvasWidth = 1280f,
            canvasHeight = 720f,
            startFrame = 4,
            durationFrames = 24,
            autoOrientAlongPath = true,
            feel = MotionFeel.SMOOTH
        )

        assertTrue("Expected at least 3 fitted keyframes", keys.size >= 3)
        assertEquals(4, keys.first().frameIndex)
        assertTrue(keys.last().frameIndex >= 24)
        // Monotonic frame indices
        for (i in 1 until keys.size) {
            assertTrue(keys[i].frameIndex > keys[i - 1].frameIndex)
        }
        // Auto-orient produces changing tangent rotations (upward at start, downward at end)
        val firstRot = (keys.first().value as KeyframeValue.Transform).value.rotationDegrees
        val lastRot = (keys.last().value as KeyframeValue.Transform).value.rotationDegrees
        assertTrue("Start tangent should point upward (negative angle in screen Y)", firstRot < -10f)
        assertTrue("End tangent should point downward (positive angle in screen Y)", lastRot > 10f)
    }

    @Test
    fun visualABKeyframesGenerateExactStartEndTransformsAndFeel() {
        val tA = Transform2D(translateX = -140f, translateY = 80f, scaleX = 0.8f, scaleY = 0.8f, rotationDegrees = -15f)
        val tB = Transform2D(translateX = 220f, translateY = -60f, scaleX = 1.4f, scaleY = 1.4f, rotationDegrees = 25f)

        val keys = MotionPathFitter.buildABKeyframes(
            startFrame = 6,
            endFrame = 30,
            transformA = tA,
            transformB = tB,
            feel = MotionFeel.BOUNCE
        )

        assertEquals(2, keys.size)
        assertEquals(6, keys[0].frameIndex)
        assertEquals(30, keys[1].frameIndex)
        assertEquals(tA, (keys[0].value as KeyframeValue.Transform).value)
        assertEquals(tB, (keys[1].value as KeyframeValue.Transform).value)
        assertEquals(MotionFeel.BOUNCE.easing, keys[0].easingToNext)
    }

    @Test
    fun allEasyMotionPresetsGenerateValidKeyframes() {
        for (preset in EasyMotionPreset.entries) {
            val bundle = MotionPathFitter.buildEasyMotionPreset(
                preset = preset,
                baseTransform = Transform2D.Identity,
                playheadFrame = 0,
                durationFrames = 18,
                projectDurationFrames = 48,
                feel = MotionFeel.SMOOTH
            )
            assertTrue("Preset ${preset.name} must produce keyframes", bundle.propertyKeyframes.isNotEmpty())
            bundle.propertyKeyframes.values.forEach { kfs ->
                assertTrue("Preset ${preset.name} channel must have >= 2 keys", kfs.size >= 2)
                for (i in 1 until kfs.size) {
                    assertTrue(
                        "Preset ${preset.name} keys must be strictly ordered",
                        kfs[i].frameIndex >= kfs[i - 1].frameIndex
                    )
                }
            }
            if (preset == EasyMotionPreset.IN_WIPE) {
                assertNotNull(bundle.updatedMask)
                assertEquals(RevealMaskType.LINEAR_WIPE, bundle.updatedMask?.type)
                assertTrue(bundle.propertyKeyframes.containsKey(KeyframeProperty.MASK))
            }
        }
        // Sanity check: Fade In opacity starts at 0 and ends at 1
        val fadeIn = MotionPathFitter.buildEasyMotionPreset(
            EasyMotionPreset.IN_FADE, Transform2D.Identity, 0, 12, 48, MotionFeel.SMOOTH
        )
        val opKeys = fadeIn.propertyKeyframes[KeyframeProperty.OPACITY]!!
        assertEquals(0f, (opKeys.first().value as KeyframeValue.Opacity).alpha, 0.001f)
        assertEquals(1f, (opKeys.last().value as KeyframeValue.Opacity).alpha, 0.001f)
        assertNotEquals(opKeys.first().frameIndex, opKeys.last().frameIndex)
    }
}
