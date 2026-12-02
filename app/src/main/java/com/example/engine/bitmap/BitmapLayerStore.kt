package com.example.engine.bitmap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.example.domain.math.AnimationMath
import com.example.domain.model.AnimationProject
import com.example.domain.model.Layer
import com.example.domain.model.RevealMaskType
import com.example.domain.model.StudioBlendMode
import com.example.domain.model.Track
import com.example.domain.model.TrackType
import com.example.domain.model.TrimPathState
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * Manages offscreen ARGB_8888 pixel buffers for every (frameId, layerId) pair,
 * enforces a resolution-aware Undo cap (~700MB memory safety guard), and composites
 * multi-track, multi-layer frames with Blend Modes, Clipping Masks, Hierarchical Parenting,
 * Live Vector Shapes + Trim Path, Live Kinetic Typography, Animated Reveal Masks,
 * 2D Scene Camera + Camera Shake, Auto Velocity Motion Blur, and Red/Green Onion Skinning.
 */
class BitmapLayerStore {

    private val buffers = ConcurrentHashMap<String, Bitmap>()
    private val paintNormal = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun key(frameId: String, layerId: String): String = "$frameId::$layerId"

    fun getOrCreate(frameId: String, layerId: String, width: Int, height: Int): Bitmap {
        val k = key(frameId, layerId)
        val existing = buffers[k]
        if (existing != null && !existing.isRecycled && existing.width == width && existing.height == height) {
            return existing
        }
        val created = Bitmap.createBitmap(width.coerceAtLeast(16), height.coerceAtLeast(16), Bitmap.Config.ARGB_8888)
        buffers[k] = created
        return created
    }

    fun getExisting(frameId: String, layerId: String): Bitmap? =
        buffers[key(frameId, layerId)]?.takeIf { !it.isRecycled }

    fun putBitmap(frameId: String, layerId: String, bitmap: Bitmap) {
        val k = key(frameId, layerId)
        buffers[k] = bitmap
    }

    fun copyBitmap(frameId: String, layerId: String, width: Int, height: Int): Bitmap {
        val src = getOrCreate(frameId, layerId, width, height)
        return src.copy(Bitmap.Config.ARGB_8888, true)
    }

    fun clearLayer(frameId: String, layerId: String, width: Int, height: Int) {
        val bmp = getOrCreate(frameId, layerId, width, height)
        bmp.eraseColor(Color.TRANSPARENT)
    }

    fun removeLayer(frameId: String, layerId: String) {
        buffers.remove(key(frameId, layerId))
    }

    fun duplicateLayer(
        srcFrameId: String,
        srcLayerId: String,
        dstFrameId: String,
        dstLayerId: String,
        width: Int,
        height: Int
    ) {
        val copy = copyBitmap(srcFrameId, srcLayerId, width, height)
        putBitmap(dstFrameId, dstLayerId, copy)
    }

    fun mergeDown(
        frameId: String,
        upperLayer: Layer,
        lowerLayer: Layer,
        width: Int,
        height: Int
    ) {
        val lowerBmp = getOrCreate(frameId, lowerLayer.id, width, height)
        val upperBmp = getExisting(frameId, upperLayer.id) ?: return
        val canvas = Canvas(lowerBmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (upperLayer.opacity * 255f).toInt().coerceIn(0, 255)
            xfermode = mapPorterDuff(upperLayer.blendMode)
        }
        canvas.drawBitmap(upperBmp, 0f, 0f, p)
        removeLayer(frameId, upperLayer.id)
    }

    fun flipAllLayers(project: AnimationProject, horizontal: Boolean) {
        val w = project.resolution.widthPx
        val h = project.resolution.heightPx
        val matrix = Matrix().apply {
            if (horizontal) postScale(-1f, 1f, w * 0.5f, h * 0.5f)
            else postScale(1f, -1f, w * 0.5f, h * 0.5f)
        }
        for (track in project.tracks) {
            for (frame in track.frames) {
                for (layer in frame.layers) {
                    val bmp = getExisting(frame.id, layer.id) ?: continue
                    val flipped = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Canvas(flipped).drawBitmap(bmp, matrix, paintNormal)
                    putBitmap(frame.id, layer.id, flipped)
                }
            }
        }
    }

    fun resizeAllLayers(project: AnimationProject, newWidth: Int, newHeight: Int) {
        for (track in project.tracks) {
            for (frame in track.frames) {
                for (layer in frame.layers) {
                    val bmp = getExisting(frame.id, layer.id) ?: continue
                    val resized = Bitmap.createBitmap(newWidth, newHeight, Bitmap.Config.ARGB_8888)
                    val dx = (newWidth - bmp.width) * 0.5f
                    val dy = (newHeight - bmp.height) * 0.5f
                    Canvas(resized).drawBitmap(bmp, dx, dy, paintNormal)
                    putBitmap(frame.id, layer.id, resized)
                }
            }
        }
    }

    /**
     * Dynamic undo cap scaled by canvas resolution & 700MB RAM budget.
     */
    fun recommendedUndoCap(width: Int, height: Int): Int {
        val bytesPerLayer = width.toLong() * height.toLong() * 4L
        val megabytesPerSnapshot = max(1L, bytesPerLayer / (1024L * 1024L))
        return when {
            width >= 1920 || height >= 1920 -> min(7, (220L / megabytesPerSnapshot).toInt().coerceIn(5, 8))
            width >= 1200 -> min(20, (320L / megabytesPerSnapshot).toInt().coerceIn(10, 20))
            else -> 24
        }
    }

    fun createHalfResProxy(src: Bitmap): Bitmap {
        val pw = (src.width / 2).coerceAtLeast(64)
        val ph = (src.height / 2).coerceAtLeast(64)
        return Bitmap.createScaledBitmap(src, pw, ph, true)
    }

    fun clearAll() {
        buffers.clear()
    }

    fun snapshotAllKeys(): Map<String, Bitmap> = buffers.toMap()

    /**
     * Composites the entire animation stage at [frameTime] into [reusableOutput] (or creates a new Bitmap).
     * Shared 1:1 by both live Compose preview AND MP4 / GIF / PNG Sequence export.
     */
    fun compositeStage(
        project: AnimationProject,
        frameTime: Float,
        selectedTrackId: String?,
        includeOnionSkin: Boolean,
        includeBackground: Boolean = true,
        previewOverrideFrameId: String? = null,
        previewOverrideLayerId: String? = null,
        previewOverrideBitmap: Bitmap? = null,
        reusableOutput: Bitmap? = null
    ): Bitmap {
        val w = project.resolution.widthPx
        val h = project.resolution.heightPx
        val output = if (reusableOutput != null && !reusableOutput.isRecycled &&
            reusableOutput.width == w && reusableOutput.height == h
        ) {
            reusableOutput.eraseColor(Color.TRANSPARENT)
            reusableOutput
        } else {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }

        val canvas = Canvas(output)
        if (includeBackground) {
            SplitCanvasEngine.renderBackgroundStyle(
                canvas = canvas,
                style = project.backgroundStyle,
                fallbackColorArgb = project.backgroundColorArgb,
                width = w,
                height = h
            )
        }

        // Apply optional 2D Scene Camera Track (Pan, Zoom, Rotation + Camera Shake)
        val camState = AnimationMath.evaluateCameraAtFrame(project, frameTime)
        val camSave = canvas.save()
        if (camState.isActive) {
            val camPx = w * camState.transform.anchorX
            val camPy = h * camState.transform.anchorY
            canvas.translate(
                camState.transform.translateX + camState.shakeDx,
                camState.transform.translateY + camState.shakeDy
            )
            canvas.rotate(camState.transform.rotationDegrees + camState.shakeRotationDegrees, camPx, camPy)
            canvas.scale(camState.transform.scaleX, camState.transform.scaleY, camPx, camPy)
        }

        val discreteFrame = frameTime.toInt().coerceIn(0, (project.durationFrames - 1).coerceAtLeast(0))
        val visualTracks = project.tracks
            .filter { it.isVisualMotionTrack && it.isVisible }
            .reversed()

        // 1. Onion Skin ghosts (Previous = Red, Next = Green) for Drawing tracks
        if (includeOnionSkin && project.onionSkin.enabled) {
            val drawingOnly = visualTracks.filter { it.type == TrackType.DRAWING }
            val onionTargets = if (project.onionSkin.showOnAllTracks) {
                drawingOnly
            } else {
                drawingOnly.filter { it.id == selectedTrackId }.ifEmpty { drawingOnly.takeLast(1) }
            }
            for (track in onionTargets) {
                drawOnionSkinTrack(canvas, track, discreteFrame, project)
            }
        }

        // 2. Live visible tracks bottom-to-top (Drawing + Vector Shape + Live Kinetic Text)
        for (track in visualTracks) {
            val blurActive = track.motionBlurEnabled || project.globalMotionBlurEnabled
            val blurStrength = if (track.motionBlurEnabled) track.motionBlurStrength else project.globalMotionBlurStrength
            val velocity = if (blurActive) {
                AnimationMath.computeTrackVelocity(track, project.tracks, frameTime, w.toFloat(), h.toFloat())
            } else null

            if (blurActive && velocity != null && velocity.speedMagnitude > 4.5f && blurStrength > 0.04f) {
                // Multi-sample directional velocity motion blur along [frameTime - shutter .. frameTime]
                val sampleCount = 5
                val shutterFrames = (blurStrength.coerceIn(0.05f, 1.5f) * 0.72f)
                val weights = floatArrayOf(0.14f, 0.19f, 0.24f, 0.28f, 0.55f)
                for (s in 0 until sampleCount) {
                    val frac = s.toFloat() / (sampleCount - 1).toFloat() // 0 = oldest trail, 1 = current frame
                    val sampleTime = (frameTime - (1f - frac) * shutterFrames).coerceAtLeast(0f)
                    drawVisualTrackPass(
                        canvas = canvas,
                        project = project,
                        track = track,
                        frameTime = sampleTime,
                        alphaMultiplier = weights[s],
                        previewOverrideFrameId = if (s == sampleCount - 1) previewOverrideFrameId else null,
                        previewOverrideLayerId = if (s == sampleCount - 1) previewOverrideLayerId else null,
                        previewOverrideBitmap = if (s == sampleCount - 1) previewOverrideBitmap else null
                    )
                }
            } else {
                drawVisualTrackPass(
                    canvas = canvas,
                    project = project,
                    track = track,
                    frameTime = frameTime,
                    alphaMultiplier = 1f,
                    previewOverrideFrameId = previewOverrideFrameId,
                    previewOverrideLayerId = previewOverrideLayerId,
                    previewOverrideBitmap = previewOverrideBitmap
                )
            }
        }

        canvas.restoreToCount(camSave)
        return output
    }

    private fun drawVisualTrackPass(
        canvas: Canvas,
        project: AnimationProject,
        track: Track,
        frameTime: Float,
        alphaMultiplier: Float,
        previewOverrideFrameId: String?,
        previewOverrideLayerId: String?,
        previewOverrideBitmap: Bitmap?
    ) {
        val w = project.resolution.widthPx
        val h = project.resolution.heightPx
        val effectiveFrameTime = AnimationMath.applyLoopMode(
            frameTime = frameTime,
            inFrame = project.inFrame,
            outFrame = project.outFrame,
            loopMode = track.loopMode
        )

        // Respect track startFrame for staggered Vector Shapes and Kinetic Text tracks
        if (track.type != TrackType.DRAWING && effectiveFrameTime < track.startFrame.toFloat()) {
            return
        }

        val evaluated = AnimationMath.evaluateTrackAtFrame(track, effectiveFrameTime)
        val combinedAlpha = (evaluated.opacity * alphaMultiplier).coerceIn(0f, 1f)
        if (combinedAlpha <= 0.004f) return

        // Validate drawing cel exists before opening saveLayer
        val cel = if (track.type == TrackType.DRAWING) {
            track.frameAt(effectiveFrameTime.toInt().coerceIn(0, (project.durationFrames - 1).coerceAtLeast(0)))
                ?: return
        } else null

        val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (combinedAlpha * 255f).toInt().coerceIn(0, 255)
            xfermode = mapPorterDuff(track.blendMode)
        }
        val saveCount = canvas.saveLayer(RectF(0f, 0f, w.toFloat(), h.toFloat()), layerPaint)

        // Hierarchical World Transform (Parent chain x Local transform)
        val worldAffine = AnimationMath.evaluateWorldAffine(
            track = track,
            allTracks = project.tracks,
            frameTime = frameTime,
            canvasWidth = w.toFloat(),
            canvasHeight = h.toFloat(),
            inFrame = project.inFrame,
            outFrame = project.outFrame
        )
        val androidMatrix = Matrix().apply { setValues(worldAffine.toAndroidMatrixValues()) }

        canvas.save()
        canvas.concat(androidMatrix)

        when (track.type) {
            TrackType.DRAWING -> {
                if (cel != null) {
                    drawCelLayers(
                        canvas = canvas,
                        frameId = cel.id,
                        layers = cel.layers,
                        width = w,
                        height = h,
                        previewOverrideFrameId = previewOverrideFrameId,
                        previewOverrideLayerId = previewOverrideLayerId,
                        previewOverrideBitmap = previewOverrideBitmap,
                        tintColor = null
                    )
                }
            }
            TrackType.VECTOR_SHAPE -> {
                track.vectorShape?.let { shape ->
                    val trim = evaluated.trimPath ?: shape.trimPath
                    MotionGraphicsRenderer.drawVectorShape(
                        canvas = canvas,
                        shape = shape,
                        trimPath = trim,
                        canvasWidth = w,
                        canvasHeight = h
                    )
                }
            }
            TrackType.TEXT -> {
                track.liveText?.let { textData ->
                    MotionGraphicsRenderer.drawLiveText(
                        canvas = canvas,
                        data = textData,
                        frameTime = effectiveFrameTime,
                        canvasWidth = w,
                        canvasHeight = h
                    )
                }
            }
            else -> Unit
        }
        canvas.restore()

        // Apply optional geometric Animated Reveal Mask in stage space
        val activeMask = evaluated.revealMask
        if (activeMask != null && activeMask.type != RevealMaskType.NONE) {
            MotionGraphicsRenderer.applyRevealMask(canvas, activeMask, w, h)
        }

        canvas.restoreToCount(saveCount)
    }

    private fun drawOnionSkinTrack(
        canvas: Canvas,
        track: Track,
        currentFrameIndex: Int,
        project: AnimationProject
    ) {
        val w = project.resolution.widthPx
        val h = project.resolution.heightPx
        val cfg = project.onionSkin

        // Collect distinct cel starts before & after current cel for intuitive FBF onion skinning
        val sortedCels = track.frames.sortedBy { it.startFrame }
        val activeIdx = sortedCels.indexOfFirst {
            currentFrameIndex in it.startFrame until it.endFrameExclusive
        }
        if (activeIdx < 0) return

        for (step in 1..cfg.previousFrameCount) {
            val prevCel = sortedCels.getOrNull(activeIdx - step) ?: break
            val alpha = (cfg.maxOpacity * (1f - (step - 1f) / (cfg.previousFrameCount + 0.5f))).coerceIn(0.08f, 0.75f)
            val eval = AnimationMath.evaluateTrackAtFrame(track, prevCel.startFrame.toFloat())
            val sc = canvas.saveLayer(RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint().apply {
                this.alpha = (alpha * 255f).toInt()
            })
            val px = w * eval.transform.anchorX
            val py = h * eval.transform.anchorY
            canvas.translate(eval.transform.translateX, eval.transform.translateY)
            canvas.rotate(eval.transform.rotationDegrees, px, py)
            canvas.scale(eval.transform.scaleX, eval.transform.scaleY, px, py)
            drawCelLayers(canvas, prevCel.id, prevCel.layers, w, h, null, null, null, cfg.previousTintArgb.toInt())
            canvas.restoreToCount(sc)
        }

        for (step in 1..cfg.nextFrameCount) {
            val nextCel = sortedCels.getOrNull(activeIdx + step) ?: break
            val alpha = (cfg.maxOpacity * (1f - (step - 1f) / (cfg.nextFrameCount + 0.5f))).coerceIn(0.08f, 0.75f)
            val eval = AnimationMath.evaluateTrackAtFrame(track, nextCel.startFrame.toFloat())
            val sc = canvas.saveLayer(RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint().apply {
                this.alpha = (alpha * 255f).toInt()
            })
            val px = w * eval.transform.anchorX
            val py = h * eval.transform.anchorY
            canvas.translate(eval.transform.translateX, eval.transform.translateY)
            canvas.rotate(eval.transform.rotationDegrees, px, py)
            canvas.scale(eval.transform.scaleX, eval.transform.scaleY, px, py)
            drawCelLayers(canvas, nextCel.id, nextCel.layers, w, h, null, null, null, cfg.nextTintArgb.toInt())
            canvas.restoreToCount(sc)
        }
    }

    private fun drawCelLayers(
        canvas: Canvas,
        frameId: String,
        layers: List<Layer>,
        width: Int,
        height: Int,
        previewOverrideFrameId: String?,
        previewOverrideLayerId: String?,
        previewOverrideBitmap: Bitmap?,
        tintColor: Int?
    ) {
        var lastBaseLayerBitmap: Bitmap? = null
        for (layer in layers) {
            if (!layer.isVisible) continue
            val rawBmp = if (previewOverrideBitmap != null &&
                frameId == previewOverrideFrameId &&
                layer.id == previewOverrideLayerId
            ) {
                previewOverrideBitmap
            } else {
                getExisting(frameId, layer.id)
            }
            if (rawBmp == null || rawBmp.isRecycled) continue

            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                if (tintColor != null) {
                    colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
                } else {
                    xfermode = mapPorterDuff(layer.blendMode)
                }
            }

            if (layer.isClippingMask && lastBaseLayerBitmap != null && tintColor == null) {
                // Clip this layer strictly to the alpha silhouette of the base layer below
                val clipSave = canvas.saveLayer(RectF(0f, 0f, width.toFloat(), height.toFloat()), null)
                canvas.drawBitmap(lastBaseLayerBitmap, 0f, 0f, paintNormal)
                val maskedPaint = Paint(drawPaint).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                }
                canvas.drawBitmap(rawBmp, 0f, 0f, maskedPaint)
                canvas.restoreToCount(clipSave)
            } else {
                canvas.drawBitmap(rawBmp, 0f, 0f, drawPaint)
                if (!layer.isClippingMask) {
                    lastBaseLayerBitmap = rawBmp
                }
            }
        }
    }

    fun generateLayerThumbnail(frameId: String, layerId: String, thumbSize: Int = 88): Bitmap? {
        val src = getExisting(frameId, layerId) ?: return null
        val ratio = min(thumbSize.toFloat() / src.width, thumbSize.toFloat() / src.height)
        val tw = (src.width * ratio).toInt().coerceAtLeast(16)
        val th = (src.height * ratio).toInt().coerceAtLeast(16)
        return Bitmap.createScaledBitmap(src, tw, th, true)
    }

    companion object {
        fun mapPorterDuff(mode: StudioBlendMode): PorterDuffXfermode? = when (mode) {
            StudioBlendMode.NORMAL -> null
            StudioBlendMode.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
            StudioBlendMode.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            StudioBlendMode.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            StudioBlendMode.ADD -> PorterDuffXfermode(PorterDuff.Mode.ADD)
            StudioBlendMode.DARKEN, StudioBlendMode.COLOR_BURN -> PorterDuffXfermode(PorterDuff.Mode.DARKEN)
            StudioBlendMode.LIGHTEN, StudioBlendMode.SOFT_LIGHT -> PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
            StudioBlendMode.DIFFERENCE -> PorterDuffXfermode(PorterDuff.Mode.XOR)
        }

        /**
         * Inverts the composite transform (translate -> rotate around pivot -> scale around pivot)
         * so stylus touches in stage coordinates land pixel-exact on an animated track's cel bitmap.
         */
        fun stagePointToTrackLocal(
            stageX: Float,
            stageY: Float,
            width: Float,
            height: Float,
            transform: com.example.domain.model.Transform2D
        ): Pair<Float, Float> {
            val pivotX = width * transform.anchorX
            val pivotY = height * transform.anchorY
            val dx = stageX - transform.translateX - pivotX
            val dy = stageY - transform.translateY - pivotY
            val rad = Math.toRadians((-transform.rotationDegrees).toDouble())
            val c = kotlin.math.cos(rad).toFloat()
            val s = kotlin.math.sin(rad).toFloat()
            val rx = dx * c - dy * s
            val ry = dx * s + dy * c
            val sx = transform.scaleX.takeIf { kotlin.math.abs(it) > 0.01f } ?: 1f
            val sy = transform.scaleY.takeIf { kotlin.math.abs(it) > 0.01f } ?: 1f
            return (rx / sx + pivotX) to (ry / sy + pivotY)
        }

        fun stageDeltaToTrackLocalDelta(
            dx: Float,
            dy: Float,
            transform: com.example.domain.model.Transform2D
        ): Pair<Float, Float> {
            val rad = Math.toRadians((-transform.rotationDegrees).toDouble())
            val c = kotlin.math.cos(rad).toFloat()
            val s = kotlin.math.sin(rad).toFloat()
            val rx = dx * c - dy * s
            val ry = dx * s + dy * c
            val sx = transform.scaleX.takeIf { kotlin.math.abs(it) > 0.01f } ?: 1f
            val sy = transform.scaleY.takeIf { kotlin.math.abs(it) > 0.01f } ?: 1f
            return (rx / sx) to (ry / sy)
        }
    }
}
