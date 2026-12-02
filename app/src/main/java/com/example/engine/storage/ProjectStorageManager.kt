package com.example.engine.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.domain.model.AnimationProject
import com.example.domain.model.AudioClip
import com.example.domain.model.BackgroundMode
import com.example.domain.model.BackgroundStyle
import com.example.domain.model.BeatMarker
import com.example.domain.model.CanvasResolution
import com.example.domain.model.SplitCanvasConfig
import com.example.domain.model.SplitDividerLine
import com.example.domain.model.DrawingGuideConfig
import com.example.domain.model.DrawingGuideType
import com.example.domain.model.FilterState
import com.example.domain.model.Frame
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeTrack
import com.example.domain.model.KeyframeValue
import com.example.domain.model.Layer
import com.example.domain.model.LiveTextData
import com.example.domain.model.LiveTextWeight
import com.example.domain.model.LoopMode
import com.example.domain.model.OnionSkinSettings
import com.example.domain.model.ProjectSummary
import com.example.domain.model.RevealMaskState
import com.example.domain.model.RevealMaskType
import com.example.domain.model.StudioBlendMode
import com.example.domain.model.SymmetryMode
import com.example.domain.model.TextAnimPreset
import com.example.domain.model.Track
import com.example.domain.model.TrackType
import com.example.domain.model.Transform2D
import com.example.domain.model.TrimPathState
import com.example.domain.model.VectorShapeData
import com.example.domain.model.VectorShapeType
import com.example.domain.model.WarpMesh2D
import com.example.engine.bitmap.BitmapLayerStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Local offline storage manager (Android counterpart to IndexedDB) persisting complete
 * AnimationProjects, all layer PNG bitmaps, audio clips, and Gallery preview thumbnails
 * into app-private internal storage.
 */
class ProjectStorageManager(private val context: Context) {

    private val projectsRoot: File
        get() = File(context.filesDir, "dreams_projects").apply { if (!exists()) mkdirs() }

    fun audioDirectoryFor(projectId: String): File =
        File(File(projectsRoot, projectId), "audio").apply { if (!exists()) mkdirs() }

    suspend fun saveProject(
        project: AnimationProject,
        bitmapStore: BitmapLayerStore,
        thumbnail: Bitmap?
    ) = withContext(Dispatchers.IO) {
        val dir = File(projectsRoot, project.id).apply { if (!exists()) mkdirs() }
        val layersDir = File(dir, "layers").apply { if (!exists()) mkdirs() }

        // Save metadata JSON
        val json = serializeProject(project)
        File(dir, "project.json").writeText(json.toString(2))

        // Save layer bitmaps as lossless PNGs
        for (track in project.tracks) {
            for (frame in track.frames) {
                for (layer in frame.layers) {
                    val bmp = bitmapStore.getExisting(frame.id, layer.id) ?: continue
                    val pngFile = File(layersDir, "${frame.id}__${layer.id}.png")
                    pngFile.outputStream().use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
            }
        }

        // Save Gallery thumbnail
        if (thumbnail != null && !thumbnail.isRecycled) {
            val scaled = Bitmap.createScaledBitmap(thumbnail, 360, (360f / project.resolution.aspectRatio).toInt().coerceIn(180, 480), true)
            File(dir, "thumb.png").outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            if (scaled !== thumbnail) scaled.recycle()
        }
    }

    suspend fun loadProject(projectId: String, bitmapStore: BitmapLayerStore): AnimationProject? = withContext(Dispatchers.IO) {
        val dir = File(projectsRoot, projectId)
        val metaFile = File(dir, "project.json")
        if (!metaFile.exists()) return@withContext null

        val project = deserializeProject(JSONObject(metaFile.readText()))
        bitmapStore.clearAll()
        val layersDir = File(dir, "layers")
        for (track in project.tracks) {
            for (frame in track.frames) {
                for (layer in frame.layers) {
                    val pngFile = File(layersDir, "${frame.id}__${layer.id}.png")
                    if (pngFile.exists()) {
                        val decoded = BitmapFactory.decodeFile(pngFile.absolutePath)
                        if (decoded != null) {
                            bitmapStore.putBitmap(frame.id, layer.id, decoded.copy(Bitmap.Config.ARGB_8888, true))
                            decoded.recycle()
                        }
                    }
                }
            }
        }
        project
    }

    suspend fun listProjectSummaries(): List<ProjectSummary> = withContext(Dispatchers.IO) {
        val dirs = projectsRoot.listFiles { f -> f.isDirectory } ?: return@withContext emptyList()
        dirs.mapNotNull { dir ->
            val metaFile = File(dir, "project.json")
            if (!metaFile.exists()) return@mapNotNull null
            runCatching {
                val obj = JSONObject(metaFile.readText())
                val thumbFile = File(dir, "thumb.png")
                ProjectSummary(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    widthPx = obj.getInt("widthPx"),
                    heightPx = obj.getInt("heightPx"),
                    fps = obj.getInt("fps"),
                    frameCount = obj.getInt("durationFrames"),
                    modifiedAtEpochMs = obj.optLong("modifiedAtEpochMs", dir.lastModified()),
                    thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null
                )
            }.getOrNull()
        }.sortedByDescending { it.modifiedAtEpochMs }
    }

    suspend fun duplicateProject(projectId: String): String? = withContext(Dispatchers.IO) {
        val srcDir = File(projectsRoot, projectId)
        val metaFile = File(srcDir, "project.json")
        if (!metaFile.exists()) return@withContext null
        val newId = "proj_${UUID.randomUUID().toString().take(8)}"
        val dstDir = File(projectsRoot, newId)
        srcDir.copyRecursively(dstDir, overwrite = true)
        val obj = JSONObject(File(dstDir, "project.json").readText())
        obj.put("id", newId)
        obj.put("title", "${obj.getString("title")} Copy")
        obj.put("modifiedAtEpochMs", System.currentTimeMillis())
        File(dstDir, "project.json").writeText(obj.toString(2))
        newId
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        File(projectsRoot, projectId).deleteRecursively()
    }

    private fun serializeProject(p: AnimationProject): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("title", p.title)
        put("widthPx", p.resolution.widthPx)
        put("heightPx", p.resolution.heightPx)
        put("resLabel", p.resolution.label)
        put("fps", p.fps)
        put("durationFrames", p.durationFrames)
        put("inFrame", p.inFrame)
        put("outFrame", p.outFrame)
        put("loopMode", p.loopMode.name)
        put("backgroundColorArgb", p.backgroundColorArgb)
        put("backgroundStyle", serializeBackgroundStyle(p.backgroundStyle))
        put("globalMotionBlurEnabled", p.globalMotionBlurEnabled)
        put("globalMotionBlurStrength", p.globalMotionBlurStrength.toDouble())
        put("timeLapseEnabled", p.timeLapseEnabled)
        put("createdAtEpochMs", p.createdAtEpochMs)
        put("modifiedAtEpochMs", p.modifiedAtEpochMs)

        put("beatMarkers", JSONArray().apply {
            p.beatMarkers.forEach { bm ->
                put(JSONObject().apply {
                    put("id", bm.id)
                    put("frameIndex", bm.frameIndex)
                    put("strength", bm.strength.toDouble())
                    put("isManual", bm.isManual)
                })
            }
        })

        put("onionSkin", JSONObject().apply {
            put("enabled", p.onionSkin.enabled)
            put("prevCount", p.onionSkin.previousFrameCount)
            put("nextCount", p.onionSkin.nextFrameCount)
            put("maxOpacity", p.onionSkin.maxOpacity.toDouble())
            put("prevTint", p.onionSkin.previousTintArgb)
            put("nextTint", p.onionSkin.nextTintArgb)
        })

        put("drawingGuide", JSONObject().apply {
            put("enabled", p.drawingGuide.enabled)
            put("type", p.drawingGuide.type.name)
            put("symmetryMode", p.drawingGuide.symmetryMode.name)
            put("assisted", p.drawingGuide.assistedDrawing)
            put("gridSizePx", p.drawingGuide.gridSizePx.toDouble())
        })

        put("tracks", JSONArray().apply {
            p.tracks.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("type", t.type.name)
                    put("accentColorArgb", t.accentColorArgb)
                    put("isVisible", t.isVisible)
                    put("isLocked", t.isLocked)
                    put("isMuted", t.isMuted)
                    put("opacity", t.opacity.toDouble())
                    put("blendMode", t.blendMode.name)
                    put("loopMode", t.loopMode.name)
                    if (t.parentTrackId != null) put("parentTrackId", t.parentTrackId)
                    put("startFrame", t.startFrame)
                    put("motionBlurEnabled", t.motionBlurEnabled)
                    put("motionBlurStrength", t.motionBlurStrength.toDouble())
                    put("cameraShakeIntensity", t.cameraShakeIntensity.toDouble())
                    put("cameraShakeFrequency", t.cameraShakeFrequency.toDouble())

                    t.vectorShape?.let { vs ->
                        put("vectorShape", JSONObject().apply {
                            put("type", vs.type.name)
                            put("widthPx", vs.widthPx.toDouble())
                            put("heightPx", vs.heightPx.toDouble())
                            put("cornerRadiusPx", vs.cornerRadiusPx.toDouble())
                            put("fillColorArgb", vs.fillColorArgb)
                            put("strokeColorArgb", vs.strokeColorArgb)
                            put("strokeWidthPx", vs.strokeWidthPx.toDouble())
                            put("starPoints", vs.starPoints)
                            put("trimStart", vs.trimPath.trimStart.toDouble())
                            put("trimEnd", vs.trimPath.trimEnd.toDouble())
                            put("trimOffset", vs.trimPath.trimOffset.toDouble())
                        })
                    }

                    t.liveText?.let { lt ->
                        put("liveText", JSONObject().apply {
                            put("text", lt.text)
                            put("fontSizePx", lt.fontSizePx.toDouble())
                            put("fontWeight", lt.fontWeight.name)
                            put("colorArgb", lt.colorArgb)
                            put("letterSpacingEm", lt.letterSpacingEm.toDouble())
                            put("lineHeightMult", lt.lineHeightMultiplier.toDouble())
                            put("alignment", lt.alignment)
                            put("bgPillEnabled", lt.bgPillEnabled)
                            put("bgPillColorArgb", lt.bgPillColorArgb)
                            put("bgPillPaddingPx", lt.bgPillPaddingPx.toDouble())
                            put("bgPillRadiusPx", lt.bgPillRadiusPx.toDouble())
                            put("animPreset", lt.animPreset.name)
                            put("animStartFrame", lt.animStartFrame)
                            put("animDurationFrames", lt.animDurationFrames)
                        })
                    }

                    if (t.revealMask.type != RevealMaskType.NONE) {
                        put("revealMask", serializeMask(t.revealMask))
                    }

                    put("frames", JSONArray().apply {
                        t.frames.forEach { f ->
                            put(JSONObject().apply {
                                put("id", f.id)
                                put("label", f.label)
                                put("startFrame", f.startFrame)
                                put("durationFrames", f.durationFrames)
                                put("isKeyDrawing", f.isKeyDrawing)
                                put("layers", JSONArray().apply {
                                    f.layers.forEach { l ->
                                        put(JSONObject().apply {
                                            put("id", l.id)
                                            put("name", l.name)
                                            put("isVisible", l.isVisible)
                                            put("isLocked", l.isLocked)
                                            put("opacity", l.opacity.toDouble())
                                            put("blendMode", l.blendMode.name)
                                            put("alphaLock", l.alphaLock)
                                            put("isClippingMask", l.isClippingMask)
                                        })
                                    }
                                })
                            })
                        }
                    })

                    put("keyframeTracks", JSONArray().apply {
                        t.keyframeTracks.forEach { kt ->
                            put(JSONObject().apply {
                                put("id", kt.id)
                                put("property", kt.property.name)
                                put("isEnabled", kt.isEnabled)
                                put("keyframes", JSONArray().apply {
                                    kt.keyframes.forEach { kf ->
                                        put(JSONObject().apply {
                                            put("id", kf.id)
                                            put("frameIndex", kf.frameIndex)
                                            put("isRecordedByPerform", kf.isRecordedByPerform)
                                            put("easing", JSONObject().apply {
                                                put("x1", kf.easingToNext.x1.toDouble())
                                                put("y1", kf.easingToNext.y1.toDouble())
                                                put("x2", kf.easingToNext.x2.toDouble())
                                                put("y2", kf.easingToNext.y2.toDouble())
                                                put("name", kf.easingToNext.name)
                                            })
                                            when (val v = kf.value) {
                                                is KeyframeValue.Transform -> put("transform", JSONObject().apply {
                                                    put("tx", v.value.translateX.toDouble())
                                                    put("ty", v.value.translateY.toDouble())
                                                    put("sx", v.value.scaleX.toDouble())
                                                    put("sy", v.value.scaleY.toDouble())
                                                    put("rot", v.value.rotationDegrees.toDouble())
                                                    put("ax", v.value.anchorX.toDouble())
                                                    put("ay", v.value.anchorY.toDouble())
                                                    put("cdx", v.value.pathControlDx.toDouble())
                                                    put("cdy", v.value.pathControlDy.toDouble())
                                                })
                                                is KeyframeValue.Opacity -> put("opacity", v.alpha.toDouble())
                                                is KeyframeValue.Filter -> put("blur", v.value.gaussianBlurRadius.toDouble())
                                                is KeyframeValue.Warp -> put("warp", true)
                                                is KeyframeValue.TrimPath -> put("trimPath", JSONObject().apply {
                                                    put("s", v.value.trimStart.toDouble())
                                                    put("e", v.value.trimEnd.toDouble())
                                                    put("o", v.value.trimOffset.toDouble())
                                                })
                                                is KeyframeValue.Mask -> put("mask", serializeMask(v.value))
                                            }
                                        })
                                    }
                                })
                            })
                        }
                    })

                    put("audioClips", JSONArray().apply {
                        t.audioClips.forEach { clip ->
                            put(JSONObject().apply {
                                put("id", clip.id)
                                put("name", clip.name)
                                put("sourceUri", clip.sourceUri)
                                put("startFrame", clip.startFrame)
                                put("durationFrames", clip.durationFrames)
                                put("volume", clip.volume.toDouble())
                                put("peaks", JSONArray(clip.waveformPeaks.map { it.toDouble() }))
                            })
                        }
                    })
                })
            }
        })
    }

    private fun serializeMask(m: RevealMaskState): JSONObject = JSONObject().apply {
        put("type", m.type.name)
        put("cx", m.centerX.toDouble())
        put("cy", m.centerY.toDouble())
        put("w", m.width.toDouble())
        put("h", m.height.toDouble())
        put("feather", m.featherPx.toDouble())
        put("angle", m.angleDegrees.toDouble())
        put("invert", m.invert)
    }

    private fun deserializeMask(mo: JSONObject?): RevealMaskState {
        if (mo == null) return RevealMaskState.None
        return RevealMaskState(
            type = runCatching { RevealMaskType.valueOf(mo.getString("type")) }.getOrDefault(RevealMaskType.NONE),
            centerX = mo.optDouble("cx", 0.5).toFloat(),
            centerY = mo.optDouble("cy", 0.5).toFloat(),
            width = mo.optDouble("w", 0.65).toFloat(),
            height = mo.optDouble("h", 0.65).toFloat(),
            featherPx = mo.optDouble("feather", 8.0).toFloat(),
            angleDegrees = mo.optDouble("angle", 0.0).toFloat(),
            invert = mo.optBoolean("invert", false)
        )
    }

    private fun serializeBackgroundStyle(bg: BackgroundStyle): JSONObject = JSONObject().apply {
        put("mode", bg.mode.name)
        put("solidColorArgb", bg.solidColorArgb)
        put("gradientColors", JSONArray().apply { bg.gradientColors.forEach { put(it) } })
        put("gradientStartX", bg.gradientStartX.toDouble())
        put("gradientStartY", bg.gradientStartY.toDouble())
        put("gradientEndX", bg.gradientEndX.toDouble())
        put("gradientEndY", bg.gradientEndY.toDouble())
        put("splitConfig", JSONObject().apply {
            val sc = bg.splitConfig
            put("enabled", sc.enabled)
            put("showDividers", sc.showDividers)
            put("dividerWidthPx", sc.dividerWidthPx.toDouble())
            put("dividerColorArgb", sc.dividerColorArgb)
            put("lines", JSONArray().apply {
                sc.lines.forEach { l ->
                    put(JSONObject().apply {
                        put("id", l.id)
                        put("x1", l.x1.toDouble())
                        put("y1", l.y1.toDouble())
                        put("x2", l.x2.toDouble())
                        put("y2", l.y2.toDouble())
                    })
                }
            })
            put("zoneColors", JSONObject().apply {
                sc.zoneColors.forEach { (k, v) -> put(k, v) }
            })
        })
    }

    private fun deserializeBackgroundStyle(bo: JSONObject?, fallbackSolid: Long): BackgroundStyle {
        if (bo == null) return BackgroundStyle(solidColorArgb = fallbackSolid)
        val gArr = bo.optJSONArray("gradientColors")
        val gColors = if (gArr != null && gArr.length() >= 2) {
            (0 until gArr.length()).map { gArr.optLong(it, fallbackSolid) }
        } else {
            listOf(0xFF101420L, 0xFF251D3AL, 0xFF0A84FFL)
        }
        val scObj = bo.optJSONObject("splitConfig")
        val splitConfig = if (scObj != null) {
            val lArr = scObj.optJSONArray("lines") ?: JSONArray()
            val lines = (0 until lArr.length()).map { i ->
                val lo = lArr.getJSONObject(i)
                SplitDividerLine(
                    id = lo.optString("id", "split_$i"),
                    x1 = lo.optDouble("x1", 0.5).toFloat(),
                    y1 = lo.optDouble("y1", 0.0).toFloat(),
                    x2 = lo.optDouble("x2", 0.5).toFloat(),
                    y2 = lo.optDouble("y2", 1.0).toFloat()
                )
            }
            val zObj = scObj.optJSONObject("zoneColors")
            val zoneMap = mutableMapOf<String, Long>()
            if (zObj != null) {
                val keys = zObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    zoneMap[key] = zObj.optLong(key, fallbackSolid)
                }
            }
            SplitCanvasConfig(
                enabled = scObj.optBoolean("enabled", false),
                lines = lines,
                zoneColors = zoneMap,
                showDividers = scObj.optBoolean("showDividers", true),
                dividerWidthPx = scObj.optDouble("dividerWidthPx", 6.0).toFloat(),
                dividerColorArgb = scObj.optLong("dividerColorArgb", 0xFFFFFFFFL)
            )
        } else SplitCanvasConfig()

        return BackgroundStyle(
            mode = runCatching { BackgroundMode.valueOf(bo.optString("mode", "SOLID")) }.getOrDefault(BackgroundMode.SOLID),
            solidColorArgb = bo.optLong("solidColorArgb", fallbackSolid),
            gradientColors = gColors,
            gradientStartX = bo.optDouble("gradientStartX", 0.15).toFloat(),
            gradientStartY = bo.optDouble("gradientStartY", 0.15).toFloat(),
            gradientEndX = bo.optDouble("gradientEndX", 0.85).toFloat(),
            gradientEndY = bo.optDouble("gradientEndY", 0.85).toFloat(),
            splitConfig = splitConfig
        )
    }

    private fun deserializeProject(o: JSONObject): AnimationProject {
        val onionObj = o.optJSONObject("onionSkin")
        val onion = if (onionObj != null) {
            OnionSkinSettings(
                enabled = onionObj.optBoolean("enabled", true),
                previousFrameCount = onionObj.optInt("prevCount", 2),
                nextFrameCount = onionObj.optInt("nextCount", 1),
                maxOpacity = onionObj.optDouble("maxOpacity", 0.42).toFloat(),
                previousTintArgb = onionObj.optLong("prevTint", 0xFFFF453AL),
                nextTintArgb = onionObj.optLong("nextTint", 0xFF30D158L)
            )
        } else OnionSkinSettings()

        val guideObj = o.optJSONObject("drawingGuide")
        val guide = if (guideObj != null) {
            DrawingGuideConfig(
                enabled = guideObj.optBoolean("enabled", false),
                type = runCatching { DrawingGuideType.valueOf(guideObj.getString("type")) }.getOrDefault(DrawingGuideType.GRID_2D),
                symmetryMode = runCatching { SymmetryMode.valueOf(guideObj.getString("symmetryMode")) }.getOrDefault(SymmetryMode.VERTICAL),
                assistedDrawing = guideObj.optBoolean("assisted", true),
                gridSizePx = guideObj.optDouble("gridSizePx", 80.0).toFloat()
            )
        } else DrawingGuideConfig()

        val bmArr = o.optJSONArray("beatMarkers") ?: JSONArray()
        val beatMarkers = (0 until bmArr.length()).map { bi ->
            val bo = bmArr.getJSONObject(bi)
            BeatMarker(
                id = bo.getString("id"),
                frameIndex = bo.getInt("frameIndex"),
                strength = bo.optDouble("strength", 1.0).toFloat(),
                isManual = bo.optBoolean("isManual", false)
            )
        }

        val tracksArr = o.optJSONArray("tracks") ?: JSONArray()
        val tracks = (0 until tracksArr.length()).map { ti ->
            val to = tracksArr.getJSONObject(ti)
            val framesArr = to.optJSONArray("frames") ?: JSONArray()
            val frames = (0 until framesArr.length()).map { fi ->
                val fo = framesArr.getJSONObject(fi)
                val layersArr = fo.optJSONArray("layers") ?: JSONArray()
                val layers = (0 until layersArr.length()).map { li ->
                    val lo = layersArr.getJSONObject(li)
                    Layer(
                        id = lo.getString("id"),
                        name = lo.getString("name"),
                        isVisible = lo.optBoolean("isVisible", true),
                        isLocked = lo.optBoolean("isLocked", false),
                        opacity = lo.optDouble("opacity", 1.0).toFloat(),
                        blendMode = runCatching { StudioBlendMode.valueOf(lo.getString("blendMode")) }.getOrDefault(StudioBlendMode.NORMAL),
                        alphaLock = lo.optBoolean("alphaLock", false),
                        isClippingMask = lo.optBoolean("isClippingMask", false)
                    )
                }
                Frame(
                    id = fo.getString("id"),
                    label = fo.getString("label"),
                    startFrame = fo.getInt("startFrame"),
                    durationFrames = fo.getInt("durationFrames"),
                    layers = layers,
                    isKeyDrawing = fo.optBoolean("isKeyDrawing", true)
                )
            }

            val ktArr = to.optJSONArray("keyframeTracks") ?: JSONArray()
            val ktList = (0 until ktArr.length()).map { kti ->
                val kto = ktArr.getJSONObject(kti)
                val prop = runCatching { KeyframeProperty.valueOf(kto.getString("property")) }.getOrDefault(KeyframeProperty.TRANSFORM)
                val kfsArr = kto.optJSONArray("keyframes") ?: JSONArray()
                val kfs = (0 until kfsArr.length()).map { ki ->
                    val ko = kfsArr.getJSONObject(ki)
                    val eo = ko.optJSONObject("easing")
                    val easing = if (eo != null) {
                        KeyframeEasing(
                            eo.optDouble("x1", 0.42).toFloat(),
                            eo.optDouble("y1", 0.0).toFloat(),
                            eo.optDouble("x2", 0.58).toFloat(),
                            eo.optDouble("y2", 1.0).toFloat(),
                            eo.optString("name", "Ease In-Out")
                        )
                    } else KeyframeEasing.EaseInOut

                    val value: KeyframeValue = when {
                        ko.has("transform") -> {
                            val tro = ko.getJSONObject("transform")
                            KeyframeValue.Transform(
                                Transform2D(
                                    translateX = tro.optDouble("tx", 0.0).toFloat(),
                                    translateY = tro.optDouble("ty", 0.0).toFloat(),
                                    scaleX = tro.optDouble("sx", 1.0).toFloat(),
                                    scaleY = tro.optDouble("sy", 1.0).toFloat(),
                                    rotationDegrees = tro.optDouble("rot", 0.0).toFloat(),
                                    anchorX = tro.optDouble("ax", 0.5).toFloat(),
                                    anchorY = tro.optDouble("ay", 0.5).toFloat(),
                                    pathControlDx = tro.optDouble("cdx", 0.0).toFloat(),
                                    pathControlDy = tro.optDouble("cdy", 0.0).toFloat()
                                )
                            )
                        }
                        ko.has("opacity") -> KeyframeValue.Opacity(ko.optDouble("opacity", 1.0).toFloat())
                        ko.has("blur") -> KeyframeValue.Filter(FilterState(gaussianBlurRadius = ko.optDouble("blur", 0.0).toFloat()))
                        ko.has("trimPath") -> {
                            val tp = ko.getJSONObject("trimPath")
                            KeyframeValue.TrimPath(
                                TrimPathState(
                                    trimStart = tp.optDouble("s", 0.0).toFloat(),
                                    trimEnd = tp.optDouble("e", 1.0).toFloat(),
                                    trimOffset = tp.optDouble("o", 0.0).toFloat()
                                )
                            )
                        }
                        ko.has("mask") -> KeyframeValue.Mask(deserializeMask(ko.optJSONObject("mask")))
                        else -> KeyframeValue.Warp(WarpMesh2D.Identity)
                    }
                    Keyframe(
                        id = ko.getString("id"),
                        frameIndex = ko.getInt("frameIndex"),
                        value = value,
                        easingToNext = easing,
                        isRecordedByPerform = ko.optBoolean("isRecordedByPerform", false)
                    )
                }
                KeyframeTrack(
                    id = kto.getString("id"),
                    property = prop,
                    keyframes = kfs,
                    isEnabled = kto.optBoolean("isEnabled", true)
                )
            }

            val acArr = to.optJSONArray("audioClips") ?: JSONArray()
            val clips = (0 until acArr.length()).map { ci ->
                val co = acArr.getJSONObject(ci)
                val peaksArr = co.optJSONArray("peaks") ?: JSONArray()
                val peaks = (0 until peaksArr.length()).map { peaksArr.optDouble(it, 0.25).toFloat() }
                AudioClip(
                    id = co.getString("id"),
                    name = co.getString("name"),
                    sourceUri = co.getString("sourceUri"),
                    startFrame = co.getInt("startFrame"),
                    durationFrames = co.getInt("durationFrames"),
                    volume = co.optDouble("volume", 1.0).toFloat(),
                    waveformPeaks = peaks
                )
            }

            val vectorShape = to.optJSONObject("vectorShape")?.let { vo ->
                VectorShapeData(
                    type = runCatching { VectorShapeType.valueOf(vo.getString("type")) }.getOrDefault(VectorShapeType.RECTANGLE),
                    widthPx = vo.optDouble("widthPx", 320.0).toFloat(),
                    heightPx = vo.optDouble("heightPx", 220.0).toFloat(),
                    cornerRadiusPx = vo.optDouble("cornerRadiusPx", 28.0).toFloat(),
                    fillColorArgb = vo.optLong("fillColorArgb", 0xFF0A84FFL),
                    strokeColorArgb = vo.optLong("strokeColorArgb", 0xFFFFFFFFL),
                    strokeWidthPx = vo.optDouble("strokeWidthPx", 10.0).toFloat(),
                    starPoints = vo.optInt("starPoints", 5),
                    trimPath = TrimPathState(
                        trimStart = vo.optDouble("trimStart", 0.0).toFloat(),
                        trimEnd = vo.optDouble("trimEnd", 1.0).toFloat(),
                        trimOffset = vo.optDouble("trimOffset", 0.0).toFloat()
                    )
                )
            }

            val liveText = to.optJSONObject("liveText")?.let { lo ->
                LiveTextData(
                    text = lo.optString("text", "Dreams Studio"),
                    fontSizePx = lo.optDouble("fontSizePx", 72.0).toFloat(),
                    fontWeight = runCatching { LiveTextWeight.valueOf(lo.getString("fontWeight")) }.getOrDefault(LiveTextWeight.BOLD),
                    colorArgb = lo.optLong("colorArgb", 0xFFFFFFFFL),
                    letterSpacingEm = lo.optDouble("letterSpacingEm", 0.02).toFloat(),
                    lineHeightMultiplier = lo.optDouble("lineHeightMult", 1.2).toFloat(),
                    alignment = lo.optInt("alignment", 1),
                    bgPillEnabled = lo.optBoolean("bgPillEnabled", true),
                    bgPillColorArgb = lo.optLong("bgPillColorArgb", 0xCC1C1C1EL),
                    bgPillPaddingPx = lo.optDouble("bgPillPaddingPx", 28.0).toFloat(),
                    bgPillRadiusPx = lo.optDouble("bgPillRadiusPx", 22.0).toFloat(),
                    animPreset = runCatching { TextAnimPreset.valueOf(lo.getString("animPreset")) }.getOrDefault(TextAnimPreset.NONE),
                    animStartFrame = lo.optInt("animStartFrame", 0),
                    animDurationFrames = lo.optInt("animDurationFrames", 18)
                )
            }

            Track(
                id = to.getString("id"),
                name = to.getString("name"),
                type = runCatching { TrackType.valueOf(to.getString("type")) }.getOrDefault(TrackType.DRAWING),
                accentColorArgb = to.optLong("accentColorArgb", 0xFF0A84FFL),
                isVisible = to.optBoolean("isVisible", true),
                isLocked = to.optBoolean("isLocked", false),
                isMuted = to.optBoolean("isMuted", false),
                opacity = to.optDouble("opacity", 1.0).toFloat(),
                blendMode = runCatching { StudioBlendMode.valueOf(to.getString("blendMode")) }.getOrDefault(StudioBlendMode.NORMAL),
                loopMode = runCatching { LoopMode.valueOf(to.getString("loopMode")) }.getOrDefault(LoopMode.OFF),
                frames = frames,
                keyframeTracks = ktList,
                audioClips = clips,
                parentTrackId = to.optString("parentTrackId").takeIf { it.isNotEmpty() },
                startFrame = to.optInt("startFrame", 0),
                vectorShape = vectorShape,
                liveText = liveText,
                revealMask = deserializeMask(to.optJSONObject("revealMask")),
                motionBlurEnabled = to.optBoolean("motionBlurEnabled", false),
                motionBlurStrength = to.optDouble("motionBlurStrength", 0.6).toFloat(),
                cameraShakeIntensity = to.optDouble("cameraShakeIntensity", 0.0).toFloat(),
                cameraShakeFrequency = to.optDouble("cameraShakeFrequency", 6.0).toFloat()
            )
        }

        return AnimationProject(
            id = o.getString("id"),
            title = o.getString("title"),
            resolution = CanvasResolution(o.getInt("widthPx"), o.getInt("heightPx"), o.optString("resLabel", "Custom")),
            fps = o.optInt("fps", 12),
            durationFrames = o.optInt("durationFrames", 48),
            inFrame = o.optInt("inFrame", 0),
            outFrame = o.optInt("outFrame", 47),
            loopMode = runCatching { LoopMode.valueOf(o.getString("loopMode")) }.getOrDefault(LoopMode.LOOP),
            backgroundColorArgb = o.optLong("backgroundColorArgb", 0xFFFFFFFFL),
            backgroundStyle = deserializeBackgroundStyle(
                o.optJSONObject("backgroundStyle"),
                o.optLong("backgroundColorArgb", 0xFFFFFFFFL)
            ),
            onionSkin = onion,
            drawingGuide = guide,
            tracks = tracks,
            beatMarkers = beatMarkers,
            globalMotionBlurEnabled = o.optBoolean("globalMotionBlurEnabled", false),
            globalMotionBlurStrength = o.optDouble("globalMotionBlurStrength", 0.55).toFloat(),
            timeLapseEnabled = o.optBoolean("timeLapseEnabled", true),
            createdAtEpochMs = o.optLong("createdAtEpochMs", System.currentTimeMillis()),
            modifiedAtEpochMs = o.optLong("modifiedAtEpochMs", System.currentTimeMillis())
        )
    }
}
