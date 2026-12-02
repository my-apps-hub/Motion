package com.example.domain.model

import androidx.compose.runtime.Immutable

enum class PrimaryTool(val label: String) {
    BRUSH("Brush"),
    SMUDGE("Smudge"),
    ERASER("Eraser")
}

enum class SecondaryMode {
    NONE,
    SELECTION,
    TRANSFORM,
    ADJUSTMENT,
    LIQUIFY
}

enum class ActivePopover {
    NONE,
    ACTIONS,
    ADJUSTMENTS,
    BRUSHES,
    LAYERS,
    COLOR,
    MODIFY_QUICK,
    EXPORT,
    GALLERY,
    TIMELAPSE,
    QUICK_MOTION,
    EASING_EDITOR,
    DRAWING_GUIDE,
    ADD_TEXT,
    ONION_SETTINGS,
    SHAPE_STUDIO,
    TEXT_STUDIO,
    MASK_EDITOR,
    CAMERA_FX,
    BACKGROUND_STUDIO,
    EASY_MOTION,
    QUICK_GUIDE
}

enum class ActionsTab(val label: String) {
    ADD("Add"),
    CANVAS("Canvas"),
    SHARE("Share"),
    VIDEO("Video"),
    PREFS("Prefs")
}

enum class ColorTab(val label: String) {
    DISC("Disc"),
    CLASSIC("Classic"),
    HARMONY("Harmony"),
    VALUE("Value"),
    PALETTES("Palettes")
}

enum class HarmonyMode(val label: String) {
    COMPLEMENTARY("Complementary"),
    SPLIT_COMP("Split Comp"),
    ANALOGOUS("Analogous"),
    TRIADIC("Triadic"),
    TETRADIC("Tetradic")
}

enum class SelectionShape(val label: String) {
    RECTANGLE("Rectangle"),
    FREEHAND("Freehand"),
    AUTOMATIC("Automatic")
}

enum class TransformMode(val label: String) {
    FREEFORM("Freeform"),
    UNIFORM("Uniform"),
    DISTORT("Distort"),
    WARP("Warp 5×5")
}

enum class AdjustmentType(val label: String) {
    HSB("HSB"),
    COLOR_BALANCE("Color Balance"),
    CURVES("Curves"),
    GAUSSIAN_BLUR("Gaussian Blur"),
    MOTION_BLUR("Motion Blur"),
    CHROMATIC_ABERRATION("Chromatic"),
    LIQUIFY("Liquify")
}

enum class LiquifyTool(val label: String) {
    PUSH("Push"),
    TWIRL("Twirl"),
    PINCH("Pinch"),
    EXPAND("Expand")
}

enum class DrawingGuideType(val label: String) {
    NONE("Off"),
    GRID_2D("2D Grid"),
    ISOMETRIC("Isometric"),
    PERSPECTIVE_1PT("1-Pt Perspective"),
    PERSPECTIVE_2PT("2-Pt Perspective"),
    SYMMETRY("Symmetry")
}

enum class SymmetryMode(val label: String) {
    VERTICAL("Vertical"),
    HORIZONTAL("Horizontal"),
    QUADRANT("Quadrant"),
    RADIAL("Radial 8×")
}

enum class TimelineSheetMode {
    COLLAPSED,
    EXPANDED,
    FLIPBOOK
}

enum class TimelineWorkMode(val label: String) {
    DRAW_FBF("Draw FBF"),
    MOTION("Motion")
}

enum class LoopMode(val label: String) {
    OFF("Off"),
    LOOP("Loop"),
    PING_PONG("Ping-Pong")
}

enum class QuickMotionPreset(val label: String) {
    POP_IN("Pop In"),
    FADE_IN("Fade In"),
    FADE_OUT("Fade Out"),
    SLIDE_UP("Slide Up"),
    FLOAT_IDLE("Float Idle"),
    WIGGLE("Wiggle"),
    SPIN("Spin 360°"),
    PULSE("Pulse")
}

enum class EasingPreset(val label: String, val easing: KeyframeEasing) {
    LINEAR("Linear", KeyframeEasing.Linear),
    EASE_IN_OUT("Ease In-Out", KeyframeEasing.EaseInOut),
    SNAP_OUT("Snap Out", KeyframeEasing(0.08f, 0.88f, 0.22f, 1f, "Snap Out")),
    OVERSHOOT("Overshoot", KeyframeEasing.Overshoot),
    BOUNCE("Bounce", KeyframeEasing(0.28f, 1.55f, 0.52f, 0.92f, "Bounce")),
    ELASTIC("Elastic", KeyframeEasing(0.18f, 1.72f, 0.42f, 0.84f, "Elastic"))
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    MP4_VIDEO("Video (MP4)", "mp4", "video/mp4"),
    ANIMATED_GIF("Animated GIF", "gif", "image/gif"),
    PNG_SEQUENCE_ZIP("PNG Sequence (ZIP)", "zip", "application/zip"),
    LAYERS_PNG_ZIP("Layers as PNG (ZIP)", "zip", "application/zip"),
    TIMELAPSE_MP4("Time-Lapse (MP4)", "mp4", "video/mp4")
}

@Immutable
data class DrawingGuideConfig(
    val enabled: Boolean = false,
    val type: DrawingGuideType = DrawingGuideType.GRID_2D,
    val symmetryMode: SymmetryMode = SymmetryMode.VERTICAL,
    val assistedDrawing: Boolean = true,
    val gridSizePx: Float = 80f,
    val opacity: Float = 0.45f
)

@Immutable
data class StudioPrefs(
    val lightInterface: Boolean = false,
    val rightHandInterface: Boolean = false,
    val brushCursor: Boolean = true,
    val penOnly: Boolean = false,
    val colorDropThreshold: Float = 0.22f
)

@Immutable
data class ColorPalette(
    val id: String,
    val name: String,
    val swatches: List<Long>,
    val isBuiltIn: Boolean = false
)

@Immutable
data class ReferenceWindowState(
    val isVisible: Boolean = false,
    val showCanvasOverview: Boolean = true,
    val imageUri: String? = null,
    val offsetX: Float = 24f,
    val offsetY: Float = 96f,
    val widthDp: Float = 176f,
    val heightDp: Float = 148f
)

@Immutable
data class TextOverlayDraft(
    val text: String = "Dreams Studio",
    val fontSizeSp: Float = 64f,
    val alignment: Int = 1, // 0=Left, 1=Center, 2=Right
    val isBold: Boolean = true,
    val normX: Float = 0.5f,
    val normY: Float = 0.45f
)

@Immutable
data class SelectionSession(
    val targetFrameId: String,
    val targetLayerId: String,
    val shape: SelectionShape = SelectionShape.RECTANGLE,
    val tolerance: Float = 0.22f,
    val featherPx: Float = 0f,
    val hasMask: Boolean = false,
    val isInverted: Boolean = false,
    val rectLeft: Float = 0f,
    val rectTop: Float = 0f,
    val rectRight: Float = 0f,
    val rectBottom: Float = 0f,
    val lassoPoints: List<Pair<Float, Float>> = emptyList()
)

@Immutable
data class TransformSession(
    val targetFrameId: String,
    val targetLayerId: String,
    val mode: TransformMode = TransformMode.UNIFORM,
    val translateX: Float = 0f,
    val translateY: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDegrees: Float = 0f,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val distortOffsets: List<Pair<Float, Float>> = List(4) { 0f to 0f },
    val warpMeshOffsets: List<Pair<Float, Float>> = List(25) { 0f to 0f },
    val isModified: Boolean = false
)

@Immutable
data class AdjustmentSession(
    val targetFrameId: String,
    val targetLayerId: String,
    val type: AdjustmentType,
    val hueShift: Float = 0f,           // -180..180
    val saturation: Float = 1f,         // 0..2
    val brightness: Float = 1f,         // 0..2
    val redBalance: Float = 0f,         // -1..1
    val greenBalance: Float = 0f,
    val blueBalance: Float = 0f,
    val shadows: Float = 0f,            // -0.5..0.5
    val midtones: Float = 0f,
    val highlights: Float = 0f,
    val blurRadius: Float = 0f,         // 0..32
    val motionAngleDeg: Float = 0f,
    val chromaticShiftPx: Float = 0f,   // 0..24
    val liquifyTool: LiquifyTool = LiquifyTool.PUSH,
    val liquifySize: Float = 110f,
    val liquifyStrength: Float = 0.55f,
    val isModified: Boolean = false
)

@Immutable
data class ExportState(
    val isExporting: Boolean = false,
    val progress: Float = 0f,
    val selectedFormat: ExportFormat = ExportFormat.MP4_VIDEO,
    val lastFilePath: String? = null,
    val lastFileSizeLabel: String? = null,
    val lastMimeType: String? = null,
    val statusMessage: String? = null
)

@Immutable
data class ProjectSummary(
    val id: String,
    val title: String,
    val widthPx: Int,
    val heightPx: Int,
    val fps: Int,
    val frameCount: Int,
    val modifiedAtEpochMs: Long,
    val thumbnailPath: String? = null
)

@Immutable
data class EyedropperState(
    val isVisible: Boolean = false,
    val screenX: Float = 0f,
    val screenY: Float = 0f,
    val sampledColorArgb: Long = 0xFF0A84FFL,
    val previousColorArgb: Long = 0xFF0A84FFL
)

@Immutable
data class ColorDropState(
    val isDragging: Boolean = false,
    val screenX: Float = 0f,
    val screenY: Float = 0f,
    val canvasX: Float = -1f,
    val canvasY: Float = -1f,
    val isAdjustingThreshold: Boolean = false,
    val hoveredSplitZoneKey: String? = null,
    val threshold: Float = 0.22f
)

@Immutable
data class CanvasPreset(
    val id: String,
    val label: String,
    val widthPx: Int,
    val heightPx: Int,
    val fps: Int = 12
) {
    companion object {
        val Presets = listOf(
            CanvasPreset("1080p", "1080p HD (16:9)", 1280, 720, 12),
            CanvasPreset("4k", "4K Cinema", 1920, 1080, 24),
            CanvasPreset("square", "Square (1:1)", 1024, 1024, 12),
            CanvasPreset("tablet", "Tablet (4:3)", 1280, 960, 12),
            CanvasPreset("vertical", "Reel (9:16)", 720, 1280, 24)
        )
    }
}

object DefaultColorPalettes {
    val BuiltIn: List<ColorPalette> = listOf(
        ColorPalette(
            id = "pal_pro_studio",
            name = "Pro Studio",
            isBuiltIn = true,
            swatches = listOf(
                0xFFFFFFFFL, 0xFFE5E5EAL, 0xFF8E8E93L, 0xFF2C2C2EL, 0xFF0E0E10L,
                0xFFFF3B30L, 0xFFFF9500L, 0xFFFFCC00L, 0xFF34C759L, 0xFF00C7BEL,
                0xFF0A84FFL, 0xFF5856D6L, 0xFFAF52DEL, 0xFFFF2D55L, 0xFFA2845EL
            )
        ),
        ColorPalette(
            id = "pal_anime_cel",
            name = "Anime Cel",
            isBuiltIn = true,
            swatches = listOf(
                0xFFFFE0C8L, 0xFFF7C5A8L, 0xFFE09E7EL, 0xFF2B2D42L, 0xFF8D99AEL,
                0xFFEF233CL, 0xFFD90429L, 0xFFFFB703L, 0xFFFB8500L, 0xFF219EBCL,
                0xFF023047L, 0xFF8ECAE6L, 0xFF9B5DE5L, 0xFFF15BB5L, 0xFF00F5D4L
            )
        ),
        ColorPalette(
            id = "pal_cyber_neon",
            name = "Cyber Neon",
            isBuiltIn = true,
            swatches = listOf(
                0xFF0D0221L, 0xFF190E4FL, 0xFF2DE2E6L, 0xFFF6019DL, 0xFFFF6C11L,
                0xFFFFD319L, 0xFF791E94L, 0xFF540D6EL, 0xFF00FF9FL, 0xFF00B8FFL,
                0xFFD600FFL, 0xFFFF2A6DL, 0xFF05D9E8L, 0xFFD1F7FFL, 0xFFFFFFFFL
            )
        )
    )
}
