package com.example.ui.studio.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.BackgroundMode
import com.example.domain.model.SplitCanvasPreset
import com.example.engine.bitmap.SplitCanvasEngine
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateAudioGreen
import com.example.ui.theme.ProcreateBlue
import com.example.ui.theme.ProcreateKeyframeGold
import com.example.ui.theme.ProcreateMotionPurple
import com.example.ui.theme.ProcreatePerformRed
import kotlin.math.roundToInt

private data class GradientPresetSpec(
    val name: String,
    val colors: List<Long>,
    val radial: Boolean = false
)

private val CURATED_SOLID_COLORS = listOf(
    0xFFFFFFFFL, 0xFFF2F2F7L, 0xFF151924L, 0xFF0E0E10L,
    0xFF0A84FFL, 0xFF5E5CE6L, 0xFFFF375FL, 0xFFFF9F0AL,
    0xFF30D158L, 0xFF64D2FFL, 0xFFFFD60AL, 0xFFBF5AF2L
)

private val CURATED_GRADIENTS = listOf(
    GradientPresetSpec("Midnight Neon", listOf(0xFF0F172AL, 0xFF1E1B4BL, 0xFF0A84FFL)),
    GradientPresetSpec("Sunset Pop", listOf(0xFFFF375FL, 0xFFFF9F0AL, 0xFFFFD60AL)),
    GradientPresetSpec("Aurora Mint", listOf(0xFF0B1F2AL, 0xFF0E7490L, 0xFF30D158L)),
    GradientPresetSpec("Cotton Candy", listOf(0xFFFF6B9DL, 0xFFC084FCL, 0xFF60A5FAL)),
    GradientPresetSpec("Cyber Violet", listOf(0xFF1A103CL, 0xFF7C3AEDL, 0xFFEC4899L)),
    GradientPresetSpec("Warm Studio", listOf(0xFFFFF7EDL, 0xFFFED7AAL, 0xFFFDBA74L)),
    GradientPresetSpec("Spotlight", listOf(0xFF0A84FFL, 0xFF1E293BL, 0xFF0B0D14L), radial = true),
    GradientPresetSpec("Solar Glow", listOf(0xFFFFD60AL, 0xFFFF375FL, 0xFF2B1055L), radial = true)
)

private val DIVIDER_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL, 0xFF0E0E10L, 0xFF0A84FFL, 0xFFFFD60AL, 0xFFFF375FL, 0xFF30D158L
)

/**
 * 1-Tap Background Studio & Smart Canvas Split Popover:
 * Solid | Gradient (2/3-Color Linear & Radial + Stage Handles) | Split Zones (1-Tap + Custom Lines)
 */
@Composable
fun BackgroundStudioPopover(
    uiState: DreamsUiState,
    onSetBackgroundMode: (BackgroundMode) -> Unit,
    onSetSolidColor: (Long) -> Unit,
    onSetGradient: (BackgroundMode, List<Long>) -> Unit,
    onSetGradientStop: (Int, Long) -> Unit,
    onToggleThirdStop: () -> Unit,
    onEditGradientHandles: () -> Unit,
    onApplySplitPreset: (SplitCanvasPreset) -> Unit,
    onAddCustomSplitLine: () -> Unit,
    onEditSplitLines: () -> Unit,
    onUpdateSplitDividerStyle: (show: Boolean?, widthPx: Float?, colorArgb: Long?) -> Unit,
    onApplySplitToBackground: () -> Unit,
    onBakeSplitToLayer: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val bg = uiState.project.backgroundStyle
    var activeTab by remember(bg.mode) {
        mutableIntStateOf(
            when (bg.mode) {
                BackgroundMode.SOLID -> 0
                BackgroundMode.LINEAR_GRADIENT, BackgroundMode.RADIAL_GRADIENT -> 1
                BackgroundMode.SPLIT_ZONES -> 2
            }
        )
    }

    ProcreatePopoverHost(
        alignment = Alignment.TopEnd,
        caretBiasFraction = 0.72f,
        maxWidth = 356.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .testTag("background_studio_popover")
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Background & Split Studio",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Instant solid, gradients, or multi-zone ColorDrop",
                        color = palette.textSecondary,
                        fontSize = 10.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(palette.elevated)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                }
            }

            // 3 Visual Mode Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.elevated)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Solid", "Gradient", "Split Zones").forEachIndexed { idx, label ->
                    val sel = activeTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) ProcreateBlue else Color.Transparent)
                            .clickable {
                                activeTab = idx
                                when (idx) {
                                    0 -> onSetBackgroundMode(BackgroundMode.SOLID)
                                    1 -> onSetBackgroundMode(
                                        if (bg.mode == BackgroundMode.RADIAL_GRADIENT) BackgroundMode.RADIAL_GRADIENT
                                        else BackgroundMode.LINEAR_GRADIENT
                                    )
                                    2 -> onSetBackgroundMode(BackgroundMode.SPLIT_ZONES)
                                }
                            }
                            .padding(vertical = 7.dp)
                            .testTag("bg_tab_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (sel) Color.White else palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    // ── TAB 0: SOLID COLOR ──
                    0 -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ProcreateBlue.copy(alpha = 0.16f))
                                .border(1.dp, ProcreateBlue.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable { onSetSolidColor(uiState.activeColorArgb) }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("bg_use_active_color"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(uiState.activeColorArgb))
                                        .border(1.5.dp, Color.White, CircleShape)
                                )
                                Text("Use Current Swatch Color", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text("Apply", color = ProcreateBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Text("Studio Swatches", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        for (row in CURATED_SOLID_COLORS.chunked(6)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { argb ->
                                    val selected = bg.mode == BackgroundMode.SOLID && bg.solidColorArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(Color(argb))
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) ProcreateBlue else palette.hairline,
                                                shape = RoundedCornerShape(9.dp)
                                            )
                                            .clickable { onSetSolidColor(argb) }
                                    )
                                }
                            }
                        }
                    }

                    // ── TAB 1: 2/3-COLOR LINEAR & RADIAL GRADIENTS ──
                    1 -> {
                        val isRadial = bg.mode == BackgroundMode.RADIAL_GRADIENT
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioPillOption("Linear", !isRadial, Modifier.weight(1f)) {
                                onSetGradient(BackgroundMode.LINEAR_GRADIENT, bg.gradientColors)
                            }
                            StudioPillOption("Radial", isRadial, Modifier.weight(1f)) {
                                onSetGradient(BackgroundMode.RADIAL_GRADIENT, bg.gradientColors)
                            }
                            StudioPillOption(
                                label = "Drag Angle",
                                active = uiState.editingGradientHandles,
                                modifier = Modifier.weight(1.1f),
                                accent = Color(0xFF00E5FF),
                                testTag = "bg_edit_gradient_handles",
                                onClick = onEditGradientHandles
                            )
                        }

                        // Color Stops (2 or 3 colors)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            bg.gradientColors.forEachIndexed { idx, argb ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(palette.elevated)
                                        .border(1.dp, palette.hairline, RoundedCornerShape(9.dp))
                                        .clickable { onSetGradientStop(idx, uiState.activeColorArgb) }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(1.dp, Color.White, CircleShape)
                                    )
                                    Text("Stop ${idx + 1}", color = palette.textPrimary, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.elevated)
                                    .clickable(onClick = onToggleThirdStop)
                                    .padding(horizontal = 9.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = if (bg.gradientColors.size >= 3) "- 3rd" else "+ 3rd",
                                    color = ProcreateBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(
                            text = "Tap any Stop above to set it to your active brush color.",
                            color = palette.textMuted,
                            fontSize = 10.sp
                        )

                        // Curated 1-Tap Gradient Cards
                        Text("1-Tap Gradient Presets", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        for (pair in CURATED_GRADIENTS.chunked(2)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { spec ->
                                    val brush = if (spec.radial) {
                                        Brush.radialGradient(spec.colors.map { Color(it) })
                                    } else {
                                        Brush.linearGradient(spec.colors.map { Color(it) })
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(brush)
                                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                            .clickable {
                                                onSetGradient(
                                                    if (spec.radial) BackgroundMode.RADIAL_GRADIENT else BackgroundMode.LINEAR_GRADIENT,
                                                    spec.colors
                                                )
                                            }
                                            .padding(8.dp),
                                        contentAlignment = Alignment.BottomStart
                                    ) {
                                        Text(
                                            text = spec.name,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── TAB 2: SMART CANVAS SPLIT & MULTI-ZONE COLORING ──
                    else -> {
                        // Stylus ColorDrop quick tip pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ProcreateBlue.copy(alpha = 0.14f))
                                .border(1.dp, ProcreateBlue.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Colorize, contentDescription = null, tint = ProcreateBlue, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Drag the top-right Color Swatch onto any zone to fill ONLY that zone with crisp edges!",
                                color = palette.textPrimary,
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        }

                        // 6 Visual 1-Tap Split Presets (2x3 grid with miniature line preview)
                        Text("1-Tap Split Layouts", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        for (row in SplitCanvasPreset.entries.chunked(3)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { preset ->
                                    SplitPresetVisualCard(
                                        preset = preset,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onApplySplitPreset(preset) }
                                    )
                                }
                            }
                        }

                        // Custom Split Controls (+ Line & Drag Handles)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioPillOption(
                                label = "+ Add Line",
                                active = false,
                                accent = ProcreateAudioGreen,
                                modifier = Modifier.weight(1f),
                                testTag = "split_add_custom_line",
                                onClick = onAddCustomSplitLine
                            )
                            StudioPillOption(
                                label = "Drag Lines on Stage",
                                active = uiState.editingSplitLines,
                                accent = Color(0xFF00E5FF),
                                modifier = Modifier.weight(1.3f),
                                testTag = "split_edit_handles_btn",
                                onClick = onEditSplitLines
                            )
                        }

                        // Divider Stroke Styling (Visible toggle, Thickness, Color)
                        val sc = bg.splitConfig
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Show Divider Lines", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Switch(
                                checked = sc.showDividers,
                                onCheckedChange = { onUpdateSplitDividerStyle(it, null, null) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ProcreateBlue)
                            )
                        }
                        if (sc.showDividers) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Line Width", color = palette.textSecondary, fontSize = 11.sp)
                                Slider(
                                    value = sc.dividerWidthPx,
                                    onValueChange = { onUpdateSplitDividerStyle(null, it, null) },
                                    valueRange = 2f..24f,
                                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue),
                                    modifier = Modifier.weight(1f).height(24.dp)
                                )
                                Text("${sc.dividerWidthPx.roundToInt()}px", color = palette.textPrimary, fontSize = 11.sp)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DIVIDER_COLOR_SWATCHES.forEach { argb ->
                                    val sel = sc.dividerColorArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(if (sel) 2.5.dp else 1.dp, if (sel) ProcreateBlue else palette.hairline, CircleShape)
                                            .clickable { onUpdateSplitDividerStyle(null, null, argb) }
                                    )
                                }
                            }
                        }

                        // Apply to Background / Bake to New Layer
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioPillOption(
                                label = "Apply to Background",
                                active = true,
                                accent = ProcreateBlue,
                                modifier = Modifier.weight(1f),
                                testTag = "split_apply_bg_btn",
                                onClick = onApplySplitToBackground
                            )
                            StudioPillOption(
                                label = "Apply to New Layer",
                                active = false,
                                accent = ProcreateMotionPurple,
                                modifier = Modifier.weight(1f),
                                testTag = "split_bake_layer_btn",
                                onClick = onBakeSplitToLayer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitPresetVisualCard(
    preset: SplitCanvasPreset,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val lines = remember(preset) { SplitCanvasEngine.buildPresetDividers(preset) }
    val zoneColors = remember { SplitCanvasEngine.defaultZonePalette() }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.elevated)
            .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(6.dp)
            .testTag("split_preset_${preset.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF1A2238L))
        ) {
            val zones = SplitCanvasEngine.computeSplitZones(lines, size.width, size.height)
            zones.forEachIndexed { idx, z ->
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(z.vertices[0].x, z.vertices[0].y)
                    for (i in 1 until z.vertices.size) lineTo(z.vertices[i].x, z.vertices[i].y)
                    close()
                }
                drawPath(path, Color(zoneColors[idx % zoneColors.size]).copy(alpha = 0.82f))
            }
            lines.forEach { l ->
                val seg = SplitCanvasEngine.clipInfiniteLineToCanvas(l, size.width, size.height)
                if (seg != null) {
                    drawLine(Color.White, Offset(seg.first.x, seg.first.y), Offset(seg.second.x, seg.second.y), strokeWidth = 1.8.dp.toPx())
                }
            }
        }
        Text(
            text = preset.label,
            color = palette.textPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact Floating Bottom HUD while dragging Split Canvas Divider Handles on stage.
 */
@Composable
fun SplitCanvasHudBar(
    uiState: DreamsUiState,
    onApplyPreset: (SplitCanvasPreset) -> Unit,
    onAddLine: () -> Unit,
    onToggleShowLines: () -> Unit,
    onBakeToLayer: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    val showLines = uiState.project.backgroundStyle.splitConfig.showDividers

    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.barBg)
            .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("split_canvas_hud_bar"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.GridView, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(16.dp))
                Text(
                    text = "Split Canvas · Drag handles · Drop Color Swatch into any zone",
                    color = palette.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SplitCanvasPreset.entries.forEach { preset ->
                StudioPillOption(preset.label, false, onClick = { onApplyPreset(preset) })
            }
            StudioPillOption("+ Line", false, accent = ProcreateAudioGreen, onClick = onAddLine)
            StudioPillOption(if (showLines) "Lines ON" else "Lines OFF", showLines, onClick = onToggleShowLines)
            StudioPillOption("To Layer", false, accent = ProcreateMotionPurple, onClick = onBakeToLayer)
            StudioPillOption("Done", true, accent = ProcreateBlue, testTag = "split_hud_done_btn", onClick = onDone)
        }
    }
}

/**
 * Compact Floating Bottom HUD while dragging Linear/Radial Gradient handles on stage.
 */
@Composable
fun GradientHandlesHudBar(
    isRadial: Boolean,
    onToggleRadial: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    Row(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.barBg)
            .border(1.dp, ProcreateBlue.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .testTag("gradient_handles_hud_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Rounded.OpenWith, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(16.dp))
        Text("Drag Start / End handles on stage", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        StudioPillOption(if (isRadial) "Radial" else "Linear", true, accent = ProcreateMotionPurple, onClick = onToggleRadial)
        StudioPillOption("Done", true, accent = ProcreateBlue, testTag = "gradient_hud_done_btn", onClick = onDone)
    }
}

/**
 * Interactive 4-Card Beginner Quick Guide with 1-tap "Try It Now" buttons.
 */
@Composable
fun BeginnerQuickGuidePopover(
    onTryColorDrop: () -> Unit,
    onTrySplitCanvas: () -> Unit,
    onTryDrawPath: () -> Unit,
    onTryVisualAB: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    ProcreatePopoverHost(
        alignment = Alignment.Center,
        caretBiasFraction = 0.5f,
        maxWidth = 376.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(14.dp)
                .verticalScroll(rememberScrollState())
                .testTag("beginner_quick_guide_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ProcreateBlue, modifier = Modifier.size(20.dp))
                    Column {
                        Text("Dreams Studio Quick Guide", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("4 effortless tricks — tap Try Now on any card", color = palette.textSecondary, fontSize = 11.sp)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(palette.elevated)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                }
            }

            QuickGuideCard(
                icon = Icons.Rounded.Colorize,
                accent = ProcreateBlue,
                title = "1. Stylus ColorDrop",
                description = "Drag the top-right Color Swatch directly onto any shape, background, or split zone to fill instantly. Hold 0.3s before lifting to slide ColorDrop Threshold.",
                actionLabel = "Open Colors",
                onAction = onTryColorDrop
            )
            QuickGuideCard(
                icon = Icons.Rounded.GridView,
                accent = Color(0xFF00E5FF),
                title = "2. Split Canvas Multi-Zone Fill",
                description = "Divide your canvas into Halves, Diagonals, 3 Columns, Quadrants, or custom angled lines. Drop colors into each zone for instant crisp split art!",
                actionLabel = "Try Split Zones",
                onAction = onTrySplitCanvas
            )
            QuickGuideCard(
                icon = Icons.Rounded.Gesture,
                accent = ProcreateAudioGreen,
                title = "3. Draw Motion Path with Stylus",
                description = "No manual keyframes needed! Sketch any curve across the stage and your artwork glides & auto-rotates smoothly along the path.",
                actionLabel = "Try Draw Path",
                onAction = onTryDrawPath
            )
            QuickGuideCard(
                icon = Icons.Rounded.Route,
                accent = ProcreateMotionPurple,
                title = "4. From A → To B Visual Move",
                description = "Place the Green Start Ghost (A) and Red End Ghost (B), pick a Feel (Smooth, Bounce, Elastic), and hit Apply & Play.",
                actionLabel = "Try A → B",
                onAction = onTryVisualAB
            )
        }
    }
}

@Composable
private fun QuickGuideCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.elevated)
            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                }
                Text(title, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = actionLabel,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
        Text(description, color = palette.textSecondary, fontSize = 11.sp, lineHeight = 15.sp)
    }
}

@Composable
internal fun StudioPillOption(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = ProcreateBlue,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) accent else palette.elevated)
            .border(1.dp, if (active) accent else palette.hairline, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color.White else palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
