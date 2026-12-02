package com.example.ui.studio.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.EasyMotionPreset
import com.example.domain.model.EasyMotionTab
import com.example.domain.model.MotionFeel
import com.example.domain.model.MotionPathDrawSession
import com.example.domain.model.VisualABSession
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateAudioGreen
import com.example.ui.theme.ProcreateBlue
import com.example.ui.theme.ProcreateKeyframeGold
import com.example.ui.theme.ProcreateMotionPurple
import com.example.ui.theme.ProcreatePerformRed
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Simple 3-Tab Visual Motion Card (In / Move / Out) with live animated mini-preview icons,
 * 1-tap Draw Motion Path & From A -> To B hero actions, Duration slider, and Feel chips.
 */
@Composable
fun EasyMotionCardPopover(
    uiState: DreamsUiState,
    onSelectTab: (EasyMotionTab) -> Unit,
    onSetDurationFrames: (Int) -> Unit,
    onSetFeel: (MotionFeel) -> Unit,
    onApplyPreset: (EasyMotionPreset) -> Unit,
    onStartDrawPath: () -> Unit,
    onStartVisualAB: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val transition = rememberInfiniteTransition(label = "easy_motion_previews")
    val animPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "preset_phase"
    )
    val fps = uiState.project.fps.coerceAtLeast(1)
    val durSec = uiState.easyMotionDurationFrames.toFloat() / fps.toFloat()
    val presetsForTab = EasyMotionPreset.entries.filter { it.tab == uiState.easyMotionTab }

    ProcreatePopoverHost(
        alignment = Alignment.BottomCenter,
        caretBiasFraction = 0.5f,
        maxWidth = 396.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 510.dp)
                .testTag("easy_motion_card_popover")
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ProcreateMotionPurple, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Visual Motion Studio", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Target: ${uiState.selectedTrack?.name ?: "Active Layer"} · Real editable keyframes",
                            color = palette.textSecondary,
                            fontSize = 10.sp
                        )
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

            // 3 Clear Tabs: In | Move | Out
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.elevated)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EasyMotionTab.entries.forEach { tab ->
                    val sel = uiState.easyMotionTab == tab
                    val tabAccent = when (tab) {
                        EasyMotionTab.IN -> ProcreateAudioGreen
                        EasyMotionTab.MOVE -> ProcreateBlue
                        EasyMotionTab.OUT -> ProcreatePerformRed
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) tabAccent else Color.Transparent)
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 7.dp)
                            .testTag("easy_motion_tab_${tab.name}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (tab) {
                                EasyMotionTab.IN -> "In (Enter)"
                                EasyMotionTab.MOVE -> "Move & Path"
                                EasyMotionTab.OUT -> "Out (Exit)"
                            },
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
                // Hero Interactive Tools inside Move tab (Draw Motion Path + From A -> To B)
                if (uiState.easyMotionTab == EasyMotionTab.MOVE) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ProcreateBlue.copy(alpha = 0.16f))
                                .border(1.dp, ProcreateBlue.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .clickable(onClick = onStartDrawPath)
                                .padding(10.dp)
                                .testTag("easy_motion_draw_path_hero"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Gesture, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                                Text("Draw Path", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("Sketch a curve with stylus + Auto-Orient", color = palette.textSecondary, fontSize = 10.sp, lineHeight = 13.sp)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ProcreateMotionPurple.copy(alpha = 0.16f))
                                .border(1.dp, ProcreateMotionPurple.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .clickable(onClick = onStartVisualAB)
                                .padding(10.dp)
                                .testTag("easy_motion_ab_hero"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Route, contentDescription = null, tint = ProcreateMotionPurple, modifier = Modifier.size(18.dp))
                                Text("From A → B", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("Drag Green Start & Red End ghosts", color = palette.textSecondary, fontSize = 10.sp, lineHeight = 13.sp)
                        }
                    }
                }

                // Visual Animated Preset Cards Grid (2 columns)
                for (pair in presetsForTab.chunked(2)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { preset ->
                            EasyMotionPresetCard(
                                preset = preset,
                                phase = animPhase,
                                modifier = Modifier.weight(1f),
                                onClick = { onApplyPreset(preset) }
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

                // Duration Slider + Feel Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Duration", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Slider(
                        value = uiState.easyMotionDurationFrames.toFloat(),
                        onValueChange = { onSetDurationFrames(it.roundToInt()) },
                        valueRange = 6f..48f,
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue),
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                    Text(
                        text = "${uiState.easyMotionDurationFrames}f (${String.format("%.1fs", durSec)})",
                        color = palette.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Feel", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    MotionFeel.entries.forEach { feel ->
                        StudioPillOption(
                            label = feel.label,
                            active = uiState.easyMotionFeel == feel,
                            accent = ProcreateMotionPurple,
                            onClick = { onSetFeel(feel) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EasyMotionPresetCard(
    preset: EasyMotionPreset,
    phase: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val accent = when (preset.tab) {
        EasyMotionTab.IN -> ProcreateAudioGreen
        EasyMotionTab.MOVE -> ProcreateBlue
        EasyMotionTab.OUT -> ProcreatePerformRed
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(palette.elevated)
            .border(1.dp, palette.hairline, RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag("easy_preset_${preset.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Live animated mini preview icon!
        Canvas(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surface)
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val boxSize = w * 0.44f
            // Normalized ease curve for preview loop
            val t = (phase * 1.25f).coerceIn(0f, 1f)
            val ease = t * t * (3f - 2f * t)
            val wave = sin(phase * 2f * PI.toFloat())

            var tx = 0f
            var ty = 0f
            var sc = 1f
            var rot = 0f
            var alpha = 1f
            var wipeFrac = 1f

            when (preset) {
                EasyMotionPreset.IN_FADE -> alpha = ease
                EasyMotionPreset.IN_POP -> {
                    sc = if (t < 0.7f) (t / 0.7f) * 1.18f else 1.18f - ((t - 0.7f) / 0.3f) * 0.18f
                    alpha = (t * 2f).coerceIn(0f, 1f)
                }
                EasyMotionPreset.IN_SLIDE_UP -> { ty = (1f - ease) * h * 0.45f; alpha = ease }
                EasyMotionPreset.IN_SLIDE_LEFT -> { tx = (1f - ease) * w * 0.45f; alpha = ease }
                EasyMotionPreset.IN_ZOOM -> { sc = 0.25f + ease * 0.75f; alpha = ease }
                EasyMotionPreset.IN_DROP -> { ty = -(1f - ease) * h * 0.42f + abs(sin(t * PI.toFloat() * 2f)) * (1f - t) * 4f }
                EasyMotionPreset.IN_WIPE -> wipeFrac = ease.coerceAtLeast(0.08f)

                EasyMotionPreset.MOVE_FLOAT -> ty = wave * h * 0.16f
                EasyMotionPreset.MOVE_BOUNCE -> ty = -abs(wave) * h * 0.26f
                EasyMotionPreset.MOVE_PULSE -> sc = 1f + wave * 0.22f
                EasyMotionPreset.MOVE_WIGGLE -> rot = wave * 18f
                EasyMotionPreset.MOVE_SPIN -> rot = phase * 360f
                EasyMotionPreset.MOVE_SWING -> { tx = wave * w * 0.16f; rot = wave * 14f }

                EasyMotionPreset.OUT_FADE -> alpha = 1f - ease
                EasyMotionPreset.OUT_POP -> { sc = (1f - ease).coerceAtLeast(0.05f); alpha = 1f - ease }
                EasyMotionPreset.OUT_SLIDE_DOWN -> { ty = ease * h * 0.45f; alpha = 1f - ease }
                EasyMotionPreset.OUT_SLIDE_RIGHT -> { tx = ease * w * 0.45f; alpha = 1f - ease }
                EasyMotionPreset.OUT_ZOOM -> { sc = 1f + ease * 0.5f; alpha = 1f - ease }
                EasyMotionPreset.OUT_SPIN -> { rot = ease * 270f; sc = (1f - ease * 0.7f); alpha = 1f - ease }
            }

            withTransform({
                translate(tx, ty)
                rotate(rot, Offset(cx, cy))
                scale(sc.coerceAtLeast(0.05f), sc.coerceAtLeast(0.05f), Offset(cx, cy))
            }) {
                drawRoundRect(
                    color = accent.copy(alpha = alpha.coerceIn(0.08f, 1f)),
                    topLeft = Offset(cx - boxSize * 0.5f, cy - boxSize * 0.5f),
                    size = Size(boxSize * wipeFrac, boxSize),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = (alpha * 0.65f).coerceIn(0.1f, 0.8f)),
                    topLeft = Offset(cx - boxSize * 0.5f, cy - boxSize * 0.5f),
                    size = Size(boxSize * wipeFrac, boxSize),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(preset.label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(preset.subtitle, color = palette.textSecondary, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Floating HUD bar while "Draw Motion Path with Stylus" is active on stage.
 */
@Composable
fun DrawMotionPathHudBar(
    session: MotionPathDrawSession,
    fps: Int,
    onUpdateOptions: (durationFrames: Int?, autoOrient: Boolean?, feel: MotionFeel?) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    val sec = session.durationFrames.toFloat() / fps.coerceAtLeast(1).toFloat()

    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.barBg)
            .border(1.5.dp, Color(0xFF00E5FF).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("draw_motion_path_hud"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Rounded.Gesture, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                Text(
                    text = "Draw Motion Path — Sketch path on canvas with stylus",
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            StudioPillOption("Cancel", false, accent = ProcreatePerformRed, testTag = "draw_path_cancel_btn", onClick = onCancel)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Duration ${session.durationFrames}f (${String.format("%.1fs", sec)})", color = palette.textSecondary, fontSize = 11.sp)
            Slider(
                value = session.durationFrames.toFloat(),
                onValueChange = { onUpdateOptions(it.roundToInt(), null, null) },
                valueRange = 6f..48f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFF00E5FF)),
                modifier = Modifier.weight(1f).height(24.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Auto-Orient", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Switch(
                    checked = session.autoOrientAlongPath,
                    onCheckedChange = { onUpdateOptions(null, it, null) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF00E5FF)),
                    modifier = Modifier.testTag("draw_path_auto_orient_switch")
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MotionFeel.entries.forEach { feel ->
                StudioPillOption(
                    label = feel.label,
                    active = session.feel == feel,
                    accent = ProcreateBlue,
                    onClick = { onUpdateOptions(null, null, feel) }
                )
            }
        }
    }
}

/**
 * Floating HUD bar while "From A -> To B" Visual Ghost Mode is active on stage.
 */
@Composable
fun VisualABHudBar(
    session: VisualABSession,
    fps: Int,
    onSelectGhost: (isB: Boolean) -> Unit,
    onSetScaleRot: (isB: Boolean, scale: Float, rotDeg: Float) -> Unit,
    onSetDuration: (Int) -> Unit,
    onSetFeel: (MotionFeel) -> Unit,
    onCancel: () -> Unit,
    onApplyAndPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    val activeT = if (session.activeGhostIsB) session.transformB else session.transformA
    val durFrames = (session.endFrame - session.startFrame).coerceAtLeast(2)
    val durSec = durFrames.toFloat() / fps.coerceAtLeast(1).toFloat()

    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.barBg)
            .border(1.5.dp, ProcreateMotionPurple.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("visual_ab_hud"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Row 1: Ghost A / Ghost B selector + Cancel / Apply & Play
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudioPillOption(
                label = "Start (A)",
                active = !session.activeGhostIsB,
                accent = ProcreateAudioGreen,
                testTag = "visual_ab_select_a",
                onClick = { onSelectGhost(false) }
            )
            StudioPillOption(
                label = "End (B)",
                active = session.activeGhostIsB,
                accent = ProcreatePerformRed,
                testTag = "visual_ab_select_b",
                onClick = { onSelectGhost(true) }
            )
            Spacer(Modifier.weight(1f))
            StudioPillOption("Cancel", false, accent = ProcreatePerformRed, onClick = onCancel)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(ProcreateBlue)
                    .clickable(onClick = onApplyAndPlay)
                    .padding(horizontal = 11.dp, vertical = 7.dp)
                    .testTag("visual_ab_apply_play"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                Text("Apply & Play", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Row 2: Fine Scale & Rotate sliders for active ghost (in addition to direct stage drag & pinch/twist!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Scale ${(activeT.scaleX * 100f).roundToInt()}%", color = palette.textSecondary, fontSize = 10.sp)
            Slider(
                value = activeT.scaleX.coerceIn(0.2f, 3f),
                onValueChange = { onSetScaleRot(session.activeGhostIsB, it, activeT.rotationDegrees) },
                valueRange = 0.2f..3f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = if (session.activeGhostIsB) ProcreatePerformRed else ProcreateAudioGreen
                ),
                modifier = Modifier.weight(1f).height(22.dp)
            )
            Text("Rot ${activeT.rotationDegrees.roundToInt()}°", color = palette.textSecondary, fontSize = 10.sp)
            Slider(
                value = activeT.rotationDegrees.coerceIn(-360f, 360f),
                onValueChange = { onSetScaleRot(session.activeGhostIsB, activeT.scaleX, it) },
                valueRange = -360f..360f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = if (session.activeGhostIsB) ProcreatePerformRed else ProcreateAudioGreen
                ),
                modifier = Modifier.weight(1f).height(22.dp)
            )
        }

        // Row 3: Duration + Feel Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("${durFrames}f (${String.format("%.1fs", durSec)})", color = ProcreateKeyframeGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            listOf(12, 24, 36).forEach { frames ->
                StudioPillOption("${frames}f", durFrames == frames, accent = ProcreateKeyframeGold, onClick = { onSetDuration(frames) })
            }
            Spacer(Modifier.size(4.dp))
            MotionFeel.entries.forEach { feel ->
                StudioPillOption(
                    label = feel.label,
                    active = session.feel == feel,
                    accent = ProcreateMotionPurple,
                    onClick = { onSetFeel(feel) }
                )
            }
        }
    }
}
