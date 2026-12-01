package com.example.engine

import com.example.domain.math.AnimationMath
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeTrack
import com.example.domain.model.KeyframeValue
import com.example.domain.model.QuickMotionPreset
import com.example.domain.model.Track
import com.example.domain.model.TrackType
import com.example.domain.model.Transform2D
import com.example.engine.animation.MotionEngine
import com.example.engine.bitmap.BitmapLayerStore
import com.example.engine.export.ExportEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class AuditVerificationTest {

    @Test
    fun gifLzwEncoder_roundTripsExactBytesAcrossDictionaryResets() {
        // 18,000 noisy+patterned pixels force code-size transitions 9->10->11->12 and multiple 4096 clear-code resets
        val input = ByteArray(18_000) { i ->
            when {
                i < 4_000 -> ((i * 37 + (i / 13) * 7) % 216).toByte()
                i < 9_000 -> ((i / 17) % 216).toByte()
                else -> ((i * i + i * 11) % 216).toByte()
            }
        }
        val encoded = ByteArrayOutputStream()
        ExportEngine.writeLzwData(encoded, input, 8)

        val decoded = decodeGifLzwSubBlocks(encoded.toByteArray(), 8)
        assertArrayEquals("GIF89a LZW stream must decode bit-for-bit identically", input, decoded)
    }

    @Test
    fun stagePointToTrackLocal_invertsTranslateRotateScaleAroundPivot() {
        val w = 1280f
        val h = 720f
        val transform = Transform2D(
            translateX = -260f,
            translateY = 70f,
            scaleX = 0.92f,
            scaleY = 1.15f,
            rotationDegrees = -28f,
            anchorX = 0.35f,
            anchorY = 0.62f
        )

        val localX = 812f
        val localY = 295f
        val pivotX = w * transform.anchorX
        val pivotY = h * transform.anchorY
        val sx = (localX - pivotX) * transform.scaleX
        val sy = (localY - pivotY) * transform.scaleY
        val rad = Math.toRadians(transform.rotationDegrees.toDouble())
        val stageX = (sx * cos(rad) - sy * sin(rad)).toFloat() + pivotX + transform.translateX
        val stageY = (sx * sin(rad) + sy * cos(rad)).toFloat() + pivotY + transform.translateY

        val (invX, invY) = BitmapLayerStore.stagePointToTrackLocal(stageX, stageY, w, h, transform)
        assertEquals(localX, invX, 0.05f)
        assertEquals(localY, invY, 0.05f)
    }

    @Test
    fun motionPathAndQuickMotionPresets_animateTrackAcrossFrames() {
        for (preset in QuickMotionPreset.entries) {
            val (tKeys, oKeys) = MotionEngine.buildQuickMotionKeyframes(
                preset = preset,
                startFrame = 4,
                fps = 12,
                maxFrame = 47,
                baseTransform = Transform2D.Identity
            )
            assertTrue("Preset ${preset.name} must emit at least 2 keyframes", tKeys.size >= 2 || oKeys.size >= 2)
            val track = Track(
                id = "t_test",
                name = "Test",
                type = TrackType.DRAWING,
                accentColorArgb = 0xFF0A84FFL,
                keyframeTracks = listOfNotNull(
                    tKeys.takeIf { it.isNotEmpty() }?.let { KeyframeTrack("kt_t", KeyframeProperty.TRANSFORM, it) },
                    oKeys.takeIf { it.isNotEmpty() }?.let { KeyframeTrack("kt_o", KeyframeProperty.OPACITY, it) }
                )
            )
            val startEval = AnimationMath.evaluateTrackAtFrame(track, 4f)
            val midEval = AnimationMath.evaluateTrackAtFrame(track, 10f)
            val endEval = AnimationMath.evaluateTrackAtFrame(track, 22f)
            val changed = startEval != midEval || midEval != endEval
            assertTrue("Preset ${preset.name} must visibly animate track", changed)
        }
    }

    @Test
    fun performSimplification_reducesDenseSamplesWhileKeepingCurve() {
        val raw = (0..30).map { f ->
            val t = f / 30f
            MotionEngine.PerformSample(
                frameIndex = f,
                transform = Transform2D(
                    translateX = t * 400f,
                    translateY = sin(t * PI).toFloat() * 160f
                )
            )
        }
        val simplified = MotionEngine.simplifyPerformSamples(raw, epsilonPx = 10f)
        assertTrue("Expected fewer simplified keys than raw (${simplified.size} vs ${raw.size})", simplified.size < raw.size)
        assertEquals(0, simplified.first().frameIndex)
        assertEquals(30, simplified.last().frameIndex)
        assertTrue(simplified.all { it.isRecordedByPerform })
    }

    private fun decodeGifLzwSubBlocks(subBlocks: ByteArray, minCodeSize: Int): ByteArray {
        val stream = ByteArrayOutputStream()
        var p = 0
        while (p < subBlocks.size) {
            val len = subBlocks[p++].toInt() and 0xFF
            if (len == 0) break
            stream.write(subBlocks, p, len)
            p += len
        }
        val data = stream.toByteArray()
        val clearCode = 1 shl minCodeSize
        val endCode = clearCode + 1

        var bitPos = 0
        fun readCode(bits: Int): Int {
            var res = 0
            for (b in 0 until bits) {
                val byteIdx = bitPos ushr 3
                val bitIdx = bitPos and 7
                if (byteIdx < data.size) {
                    val bit = (data[byteIdx].toInt() ushr bitIdx) and 1
                    res = res or (bit shl b)
                }
                bitPos++
            }
            return res
        }

        val out = ByteArrayOutputStream()
        val table = ArrayList<ByteArray>(4096)
        fun resetTable() {
            table.clear()
            for (i in 0 until clearCode) table.add(byteArrayOf(i.toByte()))
            table.add(ByteArray(0)) // clearCode
            table.add(ByteArray(0)) // endCode
        }

        resetTable()
        var codeSize = minCodeSize + 1
        var prev: ByteArray? = null

        while (true) {
            val code = readCode(codeSize)
            if (code == clearCode) {
                resetTable()
                codeSize = minCodeSize + 1
                prev = null
                continue
            }
            if (code == endCode) break

            val entry: ByteArray = when {
                code < table.size -> table[code]
                code == table.size && prev != null -> prev + prev[0]
                else -> error("Invalid LZW code $code (table=${table.size}, codeSize=$codeSize)")
            }
            out.write(entry)
            if (prev != null && table.size < 4096) {
                table.add(prev + entry[0])
                if (table.size == (1 shl codeSize) && codeSize < 12) {
                    codeSize++
                }
            }
            prev = entry
        }
        return out.toByteArray()
    }
}
