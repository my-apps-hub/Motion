package com.example.ui.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.runtime.Immutable
import com.example.domain.model.ActionsTab
import com.example.domain.model.ActivePopover
import com.example.domain.model.AdjustmentSession
import com.example.domain.model.AnimationProject
import com.example.domain.model.AudioClip
import com.example.domain.model.BrushSetId
import com.example.domain.model.CanvasPreset
import com.example.domain.model.CanvasResolution
import com.example.domain.model.ColorDropState
import com.example.domain.model.ColorPalette
import com.example.domain.model.ColorTab
import com.example.domain.model.DefaultColorPalettes
import com.example.domain.model.DrawingGuideConfig
import com.example.domain.model.EyedropperState
import com.example.domain.model.ExportState
import com.example.domain.model.Frame
import com.example.domain.model.HarmonyMode
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeTrack
import com.example.domain.model.KeyframeValue
import com.example.domain.model.Layer
import com.example.domain.model.LoopMode
import com.example.domain.model.OnionSkinSettings
import com.example.domain.model.PlaybackState
import com.example.domain.model.PrimaryTool
import com.example.domain.model.ProcreateBrushCatalog
import com.example.domain.model.ProjectSummary
import com.example.domain.model.ReferenceWindowState
import com.example.domain.model.SecondaryMode
import com.example.domain.model.SelectionSession
import com.example.domain.model.StageCamera
import com.example.domain.model.StudioBrush
import com.example.domain.model.StudioPrefs
import com.example.domain.model.TextOverlayDraft
import com.example.domain.model.TimelineSheetMode
import com.example.domain.model.TimelineWorkMode
import com.example.domain.model.Track
import com.example.domain.model.TrackType
import com.example.domain.model.EasyMotionTab
import com.example.domain.model.MotionFeel
import com.example.domain.model.MotionPathDrawSession
import com.example.domain.model.Transform2D
import com.example.domain.model.TransformSession
import com.example.domain.model.VisualABSession
import com.example.engine.audio.StudioAudioEngine
import com.example.engine.bitmap.BitmapLayerStore
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class DreamsUiState(
    val project: AnimationProject,
    val renderRevision: Long = 0L,
    val stageBitmap: Bitmap? = null,
    val selectedTrackId: String? = null,
    val selectedLayerId: String? = null,
    val playback: PlaybackState = PlaybackState(),
    val stageCamera: StageCamera = StageCamera.Default,

    // Procreate Tool & Brush State
    val primaryTool: PrimaryTool = PrimaryTool.BRUSH,
    val secondaryMode: SecondaryMode = SecondaryMode.NONE,
    val activePopover: ActivePopover = ActivePopover.NONE,
    val actionsTab: ActionsTab = ActionsTab.ADD,
    val colorTab: ColorTab = ColorTab.DISC,
    val harmonyMode: HarmonyMode = HarmonyMode.COMPLEMENTARY,
    val selectedBrushSet: BrushSetId = BrushSetId.INKING,
    val brushes: List<StudioBrush> = ProcreateBrushCatalog.AllBrushes,
    val activeBrushId: String = ProcreateBrushCatalog.defaultBrush().id,
    val brushSizeFraction: Float = 0.14f,
    val brushOpacity: Float = 1f,
    val sizeMemoryNotches: List<Float> = listOf(0.08f, 0.22f, 0.45f),
    val opacityMemoryNotches: List<Float> = listOf(0.35f, 0.70f, 1.0f),
    val activeColorArgb: Long = 0xFF0A84FFL,
    val previousColorArgb: Long = 0xFFFF3B30L,
    val colorPalettes: List<ColorPalette> = DefaultColorPalettes.BuiltIn,
    val activePaletteId: String = DefaultColorPalettes.BuiltIn.first().id,

    // Interactive Tool Sessions (guarded by Strict State Guard)
    val selectionSession: SelectionSession? = null,
    val selectionOverlayBitmap: Bitmap? = null,
    val transformSession: TransformSession? = null,
    val adjustmentSession: AdjustmentSession? = null,
    val eyedropper: EyedropperState = EyedropperState(),
    val colorDrop: ColorDropState = ColorDropState(),
    val textDraft: TextOverlayDraft = TextOverlayDraft(),
    val referenceWindow: ReferenceWindowState = ReferenceWindowState(),

    // Next-Gen Animation & Motion Timeline State
    val timelineSheetMode: TimelineSheetMode = TimelineSheetMode.COLLAPSED,
    val timelineWorkMode: TimelineWorkMode = TimelineWorkMode.DRAW_FBF,
    val autoKeyEnabled: Boolean = true,
    val isPerformRecording: Boolean = false,
    val selectedKeyframeId: String? = null,
    val copiedKeyframeValue: KeyframeValue? = null,
    val timelineZoomDpPerFrame: Float = 30f,

    // Motion Graphics Studio State (Snapping, Align Bar, On-Canvas Mask Handles)
    val magneticSnapEnabled: Boolean = true,
    val activeSnapGuides: List<com.example.domain.model.SnapGuideLine> = emptyList(),
    val editingMaskHandles: Boolean = false,
    val showAlignBar: Boolean = false,

    // Beginner-Friendly Visual Studio State (Split Canvas, Gradient Handles, Draw Motion Path, A -> B, Easy Motion Card)
    val editingSplitLines: Boolean = false,
    val editingGradientHandles: Boolean = false,
    val drawPathSession: MotionPathDrawSession? = null,
    val visualABSession: VisualABSession? = null,
    val easyMotionTab: EasyMotionTab = EasyMotionTab.IN,
    val easyMotionDurationFrames: Int = 18,
    val easyMotionFeel: MotionFeel = MotionFeel.SMOOTH,

    // Prefs, History, Toast, Time-Lapse, Gallery & Export
    val prefs: StudioPrefs = StudioPrefs(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val toastMessage: String? = null,
    val timeLapseFrameCount: Int = 0,
    val timeLapseReplayIndex: Int = 0,
    val isTimeLapsePlaying: Boolean = false,
    val galleryProjects: List<ProjectSummary> = emptyList(),
    val exportState: ExportState = ExportState(),
    val hasClipboardBitmap: Boolean = false
) {
    val activeBrush: StudioBrush
        get() = brushes.firstOrNull { it.id == activeBrushId } ?: ProcreateBrushCatalog.defaultBrush()

    val selectedTrack: Track?
        get() = project.tracks.firstOrNull { it.id == selectedTrackId }
            ?: project.tracks.firstOrNull { it.type == TrackType.DRAWING }

    val activeFrame: Frame?
        get() = selectedTrack?.frameAt(playback.discreteFrameIndex)
            ?: selectedTrack?.frames?.firstOrNull()

    val activeLayer: Layer?
        get() {
            val frame = activeFrame ?: return null
            return frame.layers.firstOrNull { it.id == selectedLayerId }
                ?: frame.layers.lastOrNull()
        }
}

object StarterStudioFactory {

    /**
     * Creates a vibrant, ready-to-paint & ready-to-animate starter project ("Neon Koi — Demo")
     * and paints real pixel artwork onto its offscreen layer bitmaps so Draw, Smudge, ColorDrop,
     * Onion Skin, Motion Paths, Easing, Liquify, and Export all work immediately out of the box.
     */
    fun createStarterProject(bitmapStore: BitmapLayerStore): AnimationProject {
        val res = CanvasResolution.Widescreen1080p
        val w = res.widthPx
        val h = res.heightPx
        val projId = "proj_starter_dreams"

        // 4 FBF cels (each held 12 frames = 48 frames @ 12fps = 4s) for the main Hero character
        val heroFrames = (0 until 4).map { idx ->
            val frameId = "f_hero_$idx"
            val inkLayerId = "l_hero_ink_$idx"
            val glowLayerId = "l_hero_glow_$idx"

            val glowBmp = bitmapStore.getOrCreate(frameId, glowLayerId, w, h)
            val inkBmp = bitmapStore.getOrCreate(frameId, inkLayerId, w, h)
            paintStarterHeroCel(glowBmp, inkBmp, idx)

            Frame(
                id = frameId,
                label = "F${idx + 1}",
                startFrame = idx * 12,
                durationFrames = 12,
                layers = listOf(
                    Layer(id = glowLayerId, name = "Ambient Glow", opacity = 0.85f),
                    Layer(id = inkLayerId, name = "Hero Ink", opacity = 1f)
                )
            )
        }

        // Smooth curved Bezier Motion Path keyframes on the Hero track
        val heroTransformTrack = KeyframeTrack(
            id = "kt_hero_transform",
            property = KeyframeProperty.TRANSFORM,
            keyframes = listOf(
                Keyframe(
                    id = "kf_h_0",
                    frameIndex = 0,
                    value = KeyframeValue.Transform(
                        Transform2D(translateX = -260f, translateY = 70f, scaleX = 0.92f, scaleY = 0.92f, rotationDegrees = -12f, pathControlDx = 0f, pathControlDy = -180f)
                    ),
                    easingToNext = KeyframeEasing.EaseInOut
                ),
                Keyframe(
                    id = "kf_h_24",
                    frameIndex = 24,
                    value = KeyframeValue.Transform(
                        Transform2D(translateX = 250f, translateY = -40f, scaleX = 1.08f, scaleY = 1.02f, rotationDegrees = 14f, pathControlDx = 0f, pathControlDy = 170f)
                    ),
                    easingToNext = KeyframeEasing.Overshoot
                ),
                Keyframe(
                    id = "kf_h_47",
                    frameIndex = 47,
                    value = KeyframeValue.Transform(
                        Transform2D(translateX = -260f, translateY = 70f, scaleX = 0.92f, scaleY = 0.92f, rotationDegrees = -12f)
                    ),
                    easingToNext = KeyframeEasing.Linear
                )
            )
        )

        val bgFrameId = "f_bg_0"
        val bgLayerId = "l_bg_sky"
        val bgBmp = bitmapStore.getOrCreate(bgFrameId, bgLayerId, w, h)
        paintStarterBackground(bgBmp)

        val heroTrack = Track(
            id = "track_hero",
            name = "Hero Orb",
            type = TrackType.DRAWING,
            accentColorArgb = 0xFF0A84FFL,
            frames = heroFrames,
            keyframeTracks = listOf(heroTransformTrack)
        )

        val bgTrack = Track(
            id = "track_bg",
            name = "Studio Backdrop",
            type = TrackType.DRAWING,
            accentColorArgb = 0xFFBF5AF2L,
            frames = listOf(
                Frame(
                    id = bgFrameId,
                    label = "BG Hold",
                    startFrame = 0,
                    durationFrames = 48,
                    layers = listOf(Layer(id = bgLayerId, name = "Backdrop Paint"))
                )
            )
        )

        val audioTrack = Track(
            id = "track_audio",
            name = "Studio Beat",
            type = TrackType.AUDIO,
            accentColorArgb = 0xFF32D74BL,
            audioClips = listOf(
                AudioClip(
                    id = "clip_demo_beat",
                    name = "LoFi_Motion_120bpm.wav",
                    sourceUri = "bundled://demo_beat",
                    startFrame = 0,
                    durationFrames = 48,
                    waveformPeaks = StudioAudioEngine.generateFallbackWaveform(96)
                )
            )
        )

        return AnimationProject(
            id = projId,
            title = "Neon Drift — Studio",
            resolution = res,
            fps = 12,
            durationFrames = 48,
            inFrame = 0,
            outFrame = 47,
            loopMode = LoopMode.LOOP,
            backgroundColorArgb = 0xFF151924L,
            onionSkin = OnionSkinSettings(enabled = true, previousFrameCount = 2, nextFrameCount = 1, maxOpacity = 0.36f),
            drawingGuide = DrawingGuideConfig(enabled = false),
            tracks = listOf(heroTrack, bgTrack, audioTrack)
        )
    }

    fun createBlankProject(preset: CanvasPreset, title: String, bitmapStore: BitmapLayerStore): AnimationProject {
        val projId = "proj_${UUID.randomUUID().toString().take(8)}"
        val frameId = "f_${UUID.randomUUID().toString().take(7)}"
        val layerId = "l_${UUID.randomUUID().toString().take(7)}"
        bitmapStore.getOrCreate(frameId, layerId, preset.widthPx, preset.heightPx)

        val mainTrack = Track(
            id = "track_${UUID.randomUUID().toString().take(6)}",
            name = "Animation 1",
            type = TrackType.DRAWING,
            accentColorArgb = 0xFF0A84FFL,
            frames = listOf(
                Frame(
                    id = frameId,
                    label = "F1",
                    startFrame = 0,
                    durationFrames = 12,
                    layers = listOf(Layer(id = layerId, name = "Layer 1"))
                )
            )
        )

        return AnimationProject(
            id = projId,
            title = title,
            resolution = CanvasResolution(preset.widthPx, preset.heightPx, preset.label),
            fps = preset.fps,
            durationFrames = 48,
            inFrame = 0,
            outFrame = 47,
            loopMode = LoopMode.LOOP,
            backgroundColorArgb = 0xFFFFFFFFL,
            onionSkin = OnionSkinSettings(enabled = true),
            tracks = listOf(mainTrack)
        )
    }

    private fun paintStarterHeroCel(glowBmp: Bitmap, inkBmp: Bitmap, celIndex: Int) {
        val w = inkBmp.width.toFloat()
        val h = inkBmp.height.toFloat()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val phase = celIndex * (PI.toFloat() * 0.5f)
        val squashX = 1f + cos(phase) * 0.12f
        val squashY = 1f - cos(phase) * 0.10f

        // Soft glowing aura on glow layer
        Canvas(glowBmp).apply {
            val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, 175f,
                    intArrayOf(Color.argb(170, 10, 132, 255), Color.argb(70, 255, 69, 58), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            drawCircle(cx, cy, 175f, auraPaint)
        }

        // Crisp stylized painted mascot orb + expressive motion ribbons on ink layer
        Canvas(inkBmp).apply {
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx - 90f, cy - 90f, cx + 90f, cy + 90f,
                    intArrayOf(Color.parseColor("#FF5E7E"), Color.parseColor("#FF9F0A"), Color.parseColor("#0A84FF")),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            save()
            scale(squashX, squashY, cx, cy)
            drawCircle(cx, cy, 88f, bodyPaint)

            // Specular highlight
            val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(215, 255, 255, 255) }
            drawOval(cx - 50f, cy - 58f, cx - 10f, cy - 30f, specPaint)

            // Crisp ink outline
            val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 7f
                color = Color.parseColor("#F5F5F7")
            }
            drawCircle(cx, cy, 88f, outlinePaint)

            // Expressive animated eyes
            val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#11131C") }
            val eyeOffsetY = sin(phase) * 5f
            drawCircle(cx - 24f, cy - 4f + eyeOffsetY, 9f, eyePaint)
            drawCircle(cx + 24f, cy - 4f + eyeOffsetY, 9f, eyePaint)
            drawCircle(cx - 21f, cy - 7f + eyeOffsetY, 3f, specPaint)
            drawCircle(cx + 27f, cy - 7f + eyeOffsetY, 3f, specPaint)
            restore()

            // Dynamic swooshing orbital ribbon
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 10f
                strokeCap = Paint.Cap.ROUND
                color = Color.parseColor("#64D2FF")
            }
            drawArc(cx - 145f, cy - 82f, cx + 145f, cy + 82f, 20f + celIndex * 30f, 115f, false, arcPaint)
        }
    }

    private fun paintStarterBackground(bmp: Bitmap) {
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        val canvas = Canvas(bmp)
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(Color.parseColor("#101420"), Color.parseColor("#1B2136"), Color.parseColor("#251D3A")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, skyPaint)

        // Subtle atmospheric horizon hills
        val hillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 64, 52, 118)
        }
        val path = android.graphics.Path().apply {
            moveTo(0f, h)
            lineTo(0f, h * 0.74f)
            quadTo(w * 0.25f, h * 0.58f, w * 0.52f, h * 0.72f)
            quadTo(w * 0.78f, h * 0.84f, w, h * 0.64f)
            lineTo(w, h)
            close()
        }
        canvas.drawPath(path, hillPaint)

        // Crisp glowing stars
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(165, 255, 255, 255) }
        val starCoords = listOf(0.14f to 0.18f, 0.28f to 0.30f, 0.72f to 0.16f, 0.86f to 0.28f, 0.55f to 0.22f)
        for ((sx, sy) in starCoords) {
            canvas.drawCircle(w * sx, h * sy, 3.5f, starPaint)
        }
    }
}
