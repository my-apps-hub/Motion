package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * Background Studio rendering mode for the dedicated canvas background layer.
 */
enum class BackgroundMode(val label: String) {
    SOLID("Solid"),
    LINEAR_GRADIENT("Linear"),
    RADIAL_GRADIENT("Radial"),
    SPLIT_ZONES("Split Zones")
}

/**
 * One movable divider line in normalized [0..1] stage coordinates.
 * Defines an infinite line passing through (x1, y1) and (x2, y2) with draggable handles.
 */
@Immutable
data class SplitDividerLine(
    val id: String,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float
)

/**
 * 1-tap Smart Canvas Split presets for instant multi-zone coloring.
 */
enum class SplitCanvasPreset(val label: String) {
    TWO_VERTICAL("2 Vertical"),
    TWO_HORIZONTAL("2 Horizontal"),
    DIAGONAL("Diagonal"),
    THREE_COLUMNS("3 Columns"),
    THREE_ROWS("3 Rows"),
    FOUR_QUADRANTS("4 Quadrants")
}

/**
 * Non-destructive Smart Canvas Split & Multi-Zone coloring configuration.
 * Dropping a color with Stylus ColorDrop into any split zone assigns [zoneColors][zoneKey]
 * and renders razor-sharp anti-aliased convex polygons in both preview and export.
 */
@Immutable
data class SplitCanvasConfig(
    val enabled: Boolean = false,
    val lines: List<SplitDividerLine> = emptyList(),
    val zoneColors: Map<String, Long> = emptyMap(),
    val showDividers: Boolean = true,
    val dividerWidthPx: Float = 6f,
    val dividerColorArgb: Long = 0xFFFFFFFFL
)

/**
 * 1-Tap Background Studio style (Solid, 2/3-Color Linear & Radial Gradients, or Split Zones).
 */
@Immutable
data class BackgroundStyle(
    val mode: BackgroundMode = BackgroundMode.SOLID,
    val solidColorArgb: Long = 0xFF151924L,
    val gradientColors: List<Long> = listOf(0xFF101420L, 0xFF251D3AL, 0xFF0A84FFL),
    val gradientStartX: Float = 0.15f,
    val gradientStartY: Float = 0.15f,
    val gradientEndX: Float = 0.85f,
    val gradientEndY: Float = 0.85f,
    val splitConfig: SplitCanvasConfig = SplitCanvasConfig()
)

/**
 * 3-Tab Visual Motion Card organization (In / Move / Out) for zero-intimidation motion design.
 */
enum class EasyMotionTab(val label: String) {
    IN("In"),
    MOVE("Move"),
    OUT("Out")
}

/**
 * Visual 1-tap Motion presets organized cleanly into In (Entrance), Move (Loop/Path), and Out (Exit).
 */
enum class EasyMotionPreset(val tab: EasyMotionTab, val label: String, val subtitle: String) {
    // In (Entrance)
    IN_FADE(EasyMotionTab.IN, "Fade In", "Smooth opacity reveal"),
    IN_POP(EasyMotionTab.IN, "Pop In", "Bouncy scale entrance"),
    IN_SLIDE_UP(EasyMotionTab.IN, "Slide Up", "Glide in from below"),
    IN_SLIDE_LEFT(EasyMotionTab.IN, "Slide Left", "Sweep in from right"),
    IN_ZOOM(EasyMotionTab.IN, "Zoom In", "Cinematic punch-in"),
    IN_DROP(EasyMotionTab.IN, "Drop Bounce", "Gravity drop settle"),
    IN_WIPE(EasyMotionTab.IN, "Wipe Reveal", "Clean masked reveal"),

    // Move (Continuous / Emphasis)
    MOVE_FLOAT(EasyMotionTab.MOVE, "Float", "Gentle weightless hover"),
    MOVE_BOUNCE(EasyMotionTab.MOVE, "Bounce", "Playful vertical hop"),
    MOVE_PULSE(EasyMotionTab.MOVE, "Pulse", "Rhythmic beat scale"),
    MOVE_WIGGLE(EasyMotionTab.MOVE, "Wiggle", "Expressive tilt shake"),
    MOVE_SPIN(EasyMotionTab.MOVE, "Spin 360°", "Full smooth rotation"),
    MOVE_SWING(EasyMotionTab.MOVE, "Pendulum", "Soft side-to-side sway"),

    // Out (Exit)
    OUT_FADE(EasyMotionTab.OUT, "Fade Out", "Gentle vanish"),
    OUT_POP(EasyMotionTab.OUT, "Pop Out", "Shrink & snap away"),
    OUT_SLIDE_DOWN(EasyMotionTab.OUT, "Slide Down", "Drop below stage"),
    OUT_SLIDE_RIGHT(EasyMotionTab.OUT, "Slide Right", "Exit off right edge"),
    OUT_ZOOM(EasyMotionTab.OUT, "Zoom Out", "Expand & fade away"),
    OUT_SPIN(EasyMotionTab.OUT, "Spin Away", "Twirl out smoothly")
}

/**
 * Feel presets for beginner-friendly A -> B Move & Easy Motion timing.
 */
enum class MotionFeel(val label: String, val easing: KeyframeEasing) {
    SMOOTH("Smooth", KeyframeEasing.EaseInOut),
    SNAPPY("Snappy", KeyframeEasing(0.08f, 0.90f, 0.22f, 1f, "Snappy")),
    BOUNCE("Bounce", KeyframeEasing(0.28f, 1.55f, 0.52f, 0.92f, "Bounce")),
    ELASTIC("Elastic", KeyframeEasing(0.18f, 1.72f, 0.42f, 0.84f, "Elastic")),
    LINEAR("Linear", KeyframeEasing.Linear)
}

/**
 * Active interactive "Draw Motion Path with Stylus" session on the stage.
 */
@Immutable
data class MotionPathDrawSession(
    val trackId: String,
    val startFrame: Int,
    val durationFrames: Int = 24,
    val autoOrientAlongPath: Boolean = true,
    val feel: MotionFeel = MotionFeel.SMOOTH,
    val rawPoints: List<Pair<Float, Float>> = emptyList(),
    val isSketching: Boolean = false
)

/**
 * Active interactive "From A -> To B" visual ghost session on the stage.
 * Displays Green Start Ghost (A) and Red End Ghost (B) with direct drag/scale/rotate.
 */
@Immutable
data class VisualABSession(
    val trackId: String,
    val startFrame: Int,
    val endFrame: Int,
    val transformA: Transform2D,
    val transformB: Transform2D,
    val activeGhostIsB: Boolean = true,
    val feel: MotionFeel = MotionFeel.SMOOTH
)
