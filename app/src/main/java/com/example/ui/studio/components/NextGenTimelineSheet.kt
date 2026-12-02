package com.example.ui.studio.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.math.AnimationMath
import com.example.domain.model.AlignAction
import com.example.domain.model.EasingPreset
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.QuickMotionPreset
import com.example.domain.model.RevealMaskType
import com.example.domain.model.TimelineSheetMode
import com.example.domain.model.TimelineWorkMode
import com.example.domain.model.TrackType
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateAudioGreen
import com.example.ui.theme.ProcreateBlue
import com.example.ui.theme.ProcreateKeyframeGold
import com.example.ui.theme.ProcreateMotionPurple
import com.example.ui.theme.ProcreateOnionNextGreen
import com.example.ui.theme.ProcreateOnionPrevRed
import com.example.ui.theme.ProcreatePerformRed
import com.example.ui.theme.TimecodeTextStyle
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Next-Gen Collapsible Bottom Animation & Motion Sheet:
 * - COLLAPSED: Unobstructed canvas with minimal bottom-center floating "Timeline" pill (tap/drag up to open).
 * - FLIPBOOK: Compact floating FBF toolbar (<, Play, >, +, Dup, Onion).
 * - EXPANDED: Clean Dual-Mode Switch ("Draw FBF" vs "Motion") with draggable right-edge frame holds,
 *   Auto-Key, Perform Record, 1-Tap Quick Motion, 1-Tap Easing/Speed Graph, Loop/In-Out, and Audio Waveform!
 */
@Composable
fun NextGenTimelineSheet(
    uiState: DreamsUiState,
    onSetSheetMode: (TimelineSheetMode) -> Unit,
    onSetWorkMode: (TimelineWorkMode) -> Unit,
    onTogglePlay: () -> Unit,
    onStepFrame: (Int) -> Unit,
    onScrubFrame: (Float, Boolean) -> Unit,
    onAddFbfFrame: (Boolean) -> Unit,
    onAdjustFrameHold: (trackId: String, frameId: String, deltaFrames: Int) -> Unit,
    onToggleOnionSkin: () -> Unit,
    onOpenOnionSettings: () -> Unit,
    onToggleAutoKey: () -> Unit,
    onTogglePerform: () -> Unit,
    onOpenQuickMotion: () -> Unit,
    onOpenEasingEditor: () -> Unit,
    onCycleLoopMode: () -> Unit,
    onAddKeyframe: () -> Unit,
    onSelectKeyframe: (String?) -> Unit,
    onMoveKeyframe: (trackId: String, keyframeId: String, newFrameIndex: Int) -> Unit,
    onDeleteKeyframe: () -> Unit,
    onSelectTrack: (String) -> Unit,
    onToggleTrackVis: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onImportAudio: () -> Unit,
    onOpenShapeStudio: () -> Unit,
    onOpenTextStudio: () -> Unit,
    onOpenMaskEditor: () -> Unit,
    onOpenCameraFx: () -> Unit,
    onToggleMagneticSnap: () -> Unit,
    onToggleAlignBar: () -> Unit,
    onAlignTrack: (AlignAction) -> Unit,
    onAutoDetectBeats: () -> Unit,
    onDropBeatMarker: () -> Unit,
    onMoveTrackStart: (trackId: String, deltaFrames: Int) -> Unit,
    onOpenEasyMotion: () -> Unit,
    onStartDrawPath: () -> Unit,
    onStartVisualAB: () -> Unit,
    onOpenBackgroundStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current

    when (uiState.timelineSheetMode) {
        TimelineSheetMode.COLLAPSED -> {
            // Minimal unobstructed bottom-center floating pill
            Row(
                modifier = modifier
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.barBg)
                    .border(1.dp, palette.hairline, RoundedCornerShape(22.dp))
                    .pointerInput(Unit) {
                        var dragSum = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dragSum = 0f },
                            onVerticalDrag = { ch, amt -> ch.consume(); dragSum += amt },
                            onDragEnd = {
                                if (dragSum < -24f) onSetSheetMode(TimelineSheetMode.EXPANDED)
                                else if (dragSum > 24f) onSetSheetMode(TimelineSheetMode.FLIPBOOK)
                            }
                        )
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("timeline_collapsed_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSetSheetMode(TimelineSheetMode.EXPANDED) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Open Timeline", tint = ProcreateBlue, modifier = Modifier.size(18.dp))
                    Text("Timeline", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "F${uiState.playback.discreteFrameIndex + 1}/${uiState.project.durationFrames}",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.elevated)
                        .clickable { onSetSheetMode(TimelineSheetMode.FLIPBOOK) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("open_flipbook_pill"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.AutoStories, contentDescription = "Flipbook", tint = palette.textPrimary, modifier = Modifier.size(15.dp))
                        Text("Flipbook", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        TimelineSheetMode.FLIPBOOK -> {
            // Compact Floating Flipbook Bar (FlipaClip simplicity!)
            Row(
                modifier = modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.barBg)
                    .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("flipbook_floating_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallCircleIconBtn(Icons.Rounded.ChevronLeft, "Prev Frame") { onStepFrame(-1) }
                SmallCircleIconBtn(
                    icon = if (uiState.playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    desc = "Play",
                    bg = ProcreateBlue,
                    tint = Color.White,
                    onClick = onTogglePlay
                )
                SmallCircleIconBtn(Icons.Rounded.ChevronRight, "Next Frame") { onStepFrame(1) }

                Text(
                    text = "F${uiState.playback.discreteFrameIndex + 1}",
                    style = TimecodeTextStyle.copy(fontSize = 13.sp),
                    color = palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                TimelinePillBtn(
                    label = "+ Frame",
                    active = true,
                    accent = ProcreateBlue,
                    onClick = { onAddFbfFrame(false) },
                    testTag = "flipbook_add_frame"
                )
                TimelinePillBtn("Dup", false, ProcreateBlue, onClick = { onAddFbfFrame(true) })
                TimelinePillBtn(
                    label = "Onion",
                    active = uiState.project.onionSkin.enabled,
                    accent = ProcreateOnionNextGreen,
                    onClick = onToggleOnionSkin
                )
                TimelinePillBtn("Full", false, ProcreateBlue, onClick = { onSetSheetMode(TimelineSheetMode.EXPANDED) })
                SmallCircleIconBtn(Icons.Rounded.KeyboardArrowDown, "Collapse") { onSetSheetMode(TimelineSheetMode.COLLAPSED) }
            }
        }

        TimelineSheetMode.EXPANDED -> {
            ExpandedTimelinePanel(
                uiState = uiState,
                onSetSheetMode = onSetSheetMode,
                onSetWorkMode = onSetWorkMode,
                onTogglePlay = onTogglePlay,
                onStepFrame = onStepFrame,
                onScrubFrame = onScrubFrame,
                onAddFbfFrame = onAddFbfFrame,
                onAdjustFrameHold = onAdjustFrameHold,
                onToggleOnionSkin = onToggleOnionSkin,
                onOpenOnionSettings = onOpenOnionSettings,
                onToggleAutoKey = onToggleAutoKey,
                onTogglePerform = onTogglePerform,
                onOpenQuickMotion = onOpenQuickMotion,
                onOpenEasingEditor = onOpenEasingEditor,
                onCycleLoopMode = onCycleLoopMode,
                onAddKeyframe = onAddKeyframe,
                onSelectKeyframe = onSelectKeyframe,
                onMoveKeyframe = onMoveKeyframe,
                onDeleteKeyframe = onDeleteKeyframe,
                onSelectTrack = onSelectTrack,
                onToggleTrackVis = onToggleTrackVis,
                onToggleTrackMute = onToggleTrackMute,
                onImportAudio = onImportAudio,
                onOpenShapeStudio = onOpenShapeStudio,
                onOpenTextStudio = onOpenTextStudio,
                onOpenMaskEditor = onOpenMaskEditor,
                onOpenCameraFx = onOpenCameraFx,
                onToggleMagneticSnap = onToggleMagneticSnap,
                onToggleAlignBar = onToggleAlignBar,
                onAlignTrack = onAlignTrack,
                onAutoDetectBeats = onAutoDetectBeats,
                onDropBeatMarker = onDropBeatMarker,
                onMoveTrackStart = onMoveTrackStart,
                onOpenEasyMotion = onOpenEasyMotion,
                onStartDrawPath = onStartDrawPath,
                onStartVisualAB = onStartVisualAB,
                onOpenBackgroundStudio = onOpenBackgroundStudio,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun ExpandedTimelinePanel(
    uiState: DreamsUiState,
    onSetSheetMode: (TimelineSheetMode) -> Unit,
    onSetWorkMode: (TimelineWorkMode) -> Unit,
    onTogglePlay: () -> Unit,
    onStepFrame: (Int) -> Unit,
    onScrubFrame: (Float, Boolean) -> Unit,
    onAddFbfFrame: (Boolean) -> Unit,
    onAdjustFrameHold: (String, String, Int) -> Unit,
    onToggleOnionSkin: () -> Unit,
    onOpenOnionSettings: () -> Unit,
    onToggleAutoKey: () -> Unit,
    onTogglePerform: () -> Unit,
    onOpenQuickMotion: () -> Unit,
    onOpenEasingEditor: () -> Unit,
    onCycleLoopMode: () -> Unit,
    onAddKeyframe: () -> Unit,
    onSelectKeyframe: (String?) -> Unit,
    onMoveKeyframe: (String, String, Int) -> Unit,
    onDeleteKeyframe: () -> Unit,
    onSelectTrack: (String) -> Unit,
    onToggleTrackVis: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onImportAudio: () -> Unit,
    onOpenShapeStudio: () -> Unit,
    onOpenTextStudio: () -> Unit,
    onOpenMaskEditor: () -> Unit,
    onOpenCameraFx: () -> Unit,
    onToggleMagneticSnap: () -> Unit,
    onToggleAlignBar: () -> Unit,
    onAlignTrack: (AlignAction) -> Unit,
    onAutoDetectBeats: () -> Unit,
    onDropBeatMarker: () -> Unit,
    onMoveTrackStart: (trackId: String, deltaFrames: Int) -> Unit,
    onOpenEasyMotion: () -> Unit,
    onStartDrawPath: () -> Unit,
    onStartVisualAB: () -> Unit,
    onOpenBackgroundStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    val density = LocalDensity.current
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val pxPerFrame = with(density) { uiState.timelineZoomDpPerFrame.dp.toPx() }
    val timelineWidthDp = (uiState.project.durationFrames * uiState.timelineZoomDpPerFrame).dp + 72.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.barBg)
            .navigationBarsPadding()
            .testTag("timeline_expanded_sheet")
    ) {
        // Drag handle: swipe down to collapse, long swipe down for Flipbook Mode
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .pointerInput(Unit) {
                    var totalDrag = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onVerticalDrag = { ch, amt -> ch.consume(); totalDrag += amt },
                        onDragEnd = {
                            when {
                                totalDrag > 120f -> onSetSheetMode(TimelineSheetMode.FLIPBOOK)
                                totalDrag > 28f -> onSetSheetMode(TimelineSheetMode.COLLAPSED)
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).align(Alignment.TopCenter).background(palette.hairline))
            Box(Modifier.width(42.dp).height(4.dp).clip(CircleShape).background(palette.textSecondary.copy(alpha = 0.5f)))
        }

        // Top Action Control Strip (Dual-Mode Switch + Transport + Mode-specific Controls)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Dual-Mode Switch: Draw FBF vs Motion
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.elevated)
                    .padding(2.dp)
            ) {
                TimelineWorkMode.entries.forEach { mode ->
                    val sel = uiState.timelineWorkMode == mode
                    Text(
                        text = mode.label,
                        color = if (sel) Color.White else palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) ProcreateBlue else Color.Transparent)
                            .clickable { onSetWorkMode(mode) }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                            .testTag("work_mode_${mode.name}")
                    )
                }
            }

            // Transport Cluster
            SmallCircleIconBtn(Icons.Rounded.ChevronLeft, "Prev Frame") { onStepFrame(-1) }
            SmallCircleIconBtn(
                icon = if (uiState.playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                desc = "Play/Pause",
                bg = if (uiState.playback.isPlaying) ProcreateBlue else palette.textPrimary,
                tint = if (uiState.playback.isPlaying) Color.White else palette.surface,
                onClick = onTogglePlay,
                testTag = "timeline_play_button"
            )
            SmallCircleIconBtn(Icons.Rounded.ChevronRight, "Next Frame") { onStepFrame(1) }

            Text(
                text = AnimationMath.formatTimecode(uiState.playback.currentFrame, uiState.project.fps),
                style = TimecodeTextStyle.copy(fontSize = 12.sp),
                color = ProcreateBlue
            )

            // Context-sensitive controls: Clean Draw FBF vs Beginner-First + Pro Motion Mode
            if (uiState.timelineWorkMode == TimelineWorkMode.DRAW_FBF) {
                TimelinePillBtn("+ Frame", true, ProcreateBlue, onClick = { onAddFbfFrame(false) }, testTag = "fbf_add_frame_btn")
                TimelinePillBtn("Duplicate", false, ProcreateBlue, onClick = { onAddFbfFrame(true) }, testTag = "fbf_dup_frame_btn")
                TimelinePillBtn(
                    label = "Split / BG",
                    active = uiState.project.backgroundStyle.mode == com.example.domain.model.BackgroundMode.SPLIT_ZONES || uiState.editingSplitLines,
                    accent = Color(0xFF00E5FF),
                    onClick = onOpenBackgroundStudio,
                    testTag = "fbf_split_bg_btn"
                )
                TimelinePillBtn(
                    label = "Onion",
                    active = uiState.project.onionSkin.enabled,
                    accent = ProcreateOnionNextGreen,
                    onClick = onToggleOnionSkin,
                    testTag = "fbf_onion_toggle"
                )
                SmallCircleIconBtn(Icons.Rounded.Tune, "Onion Settings", onClick = onOpenOnionSettings)
            } else {
                // Beginner-first Visual Motion & Creation Strip
                TimelinePillBtn(
                    label = "Animate",
                    active = uiState.activePopover == com.example.domain.model.ActivePopover.EASY_MOTION,
                    accent = ProcreateMotionPurple,
                    onClick = onOpenEasyMotion,
                    testTag = "motion_easy_animate_btn"
                )
                TimelinePillBtn(
                    label = "Draw Path",
                    active = uiState.drawPathSession != null,
                    accent = Color(0xFF00E5FF),
                    onClick = onStartDrawPath,
                    testTag = "motion_draw_path_btn"
                )
                TimelinePillBtn(
                    label = "A → B",
                    active = uiState.visualABSession != null,
                    accent = ProcreateAudioGreen,
                    onClick = onStartVisualAB,
                    testTag = "motion_visual_ab_btn"
                )
                TimelinePillBtn("+ Shape", uiState.selectedTrack?.type == TrackType.VECTOR_SHAPE, ProcreateBlue, onClick = onOpenShapeStudio, testTag = "motion_shape_btn")
                TimelinePillBtn("+ Text", uiState.selectedTrack?.type == TrackType.TEXT, Color(0xFFFF9F0A), onClick = onOpenTextStudio, testTag = "motion_text_btn")
                TimelinePillBtn(
                    label = "BG / Split",
                    active = uiState.project.backgroundStyle.mode == com.example.domain.model.BackgroundMode.SPLIT_ZONES || uiState.editingSplitLines,
                    accent = Color(0xFF00E5FF),
                    onClick = onOpenBackgroundStudio,
                    testTag = "motion_split_bg_btn"
                )
                // Pro Motion Controls (100% preserved)
                TimelinePillBtn(
                    label = "Align",
                    active = uiState.showAlignBar,
                    accent = ProcreateBlue,
                    onClick = onToggleAlignBar,
                    testTag = "motion_align_toggle"
                )
                TimelinePillBtn(
                    label = if (uiState.magneticSnapEnabled) "Snap ON" else "Snap",
                    active = uiState.magneticSnapEnabled,
                    accent = Color(0xFF00E5FF),
                    onClick = onToggleMagneticSnap,
                    testTag = "motion_snap_toggle"
                )
                TimelinePillBtn(
                    label = "Mask",
                    active = (uiState.selectedTrack?.revealMask?.type ?: RevealMaskType.NONE) != RevealMaskType.NONE || uiState.editingMaskHandles,
                    accent = Color(0xFF00E5FF),
                    onClick = onOpenMaskEditor,
                    testTag = "motion_mask_btn"
                )
                TimelinePillBtn(
                    label = "Camera/FX",
                    active = uiState.project.tracks.any { it.type == TrackType.CAMERA } || uiState.project.globalMotionBlurEnabled,
                    accent = ProcreateAudioGreen,
                    onClick = onOpenCameraFx,
                    testTag = "motion_camera_fx_btn"
                )
                TimelinePillBtn(
                    label = "Perform",
                    active = uiState.isPerformRecording,
                    accent = ProcreatePerformRed,
                    onClick = onTogglePerform,
                    testTag = "motion_perform_button"
                )
                TimelinePillBtn(
                    label = if (uiState.autoKeyEnabled) "Auto-Key ON" else "Auto-Key",
                    active = uiState.autoKeyEnabled,
                    accent = ProcreateKeyframeGold,
                    onClick = onToggleAutoKey,
                    testTag = "motion_autokey_button"
                )
                TimelinePillBtn("Easing", false, ProcreateBlue, onClick = onOpenEasingEditor, testTag = "easing_editor_button")
                TimelinePillBtn("+ Key", false, ProcreateKeyframeGold, onClick = onAddKeyframe, testTag = "add_key_button")
                TimelinePillBtn("Quick Motion", false, ProcreateMotionPurple, onClick = onOpenQuickMotion, testTag = "quick_motion_button")
                if (uiState.selectedKeyframeId != null) {
                    SmallCircleIconBtn(Icons.Rounded.Delete, "Delete Keyframe", bg = ProcreatePerformRed.copy(alpha = 0.2f), tint = ProcreatePerformRed, onClick = onDeleteKeyframe)
                }
            }

            TimelinePillBtn(
                label = uiState.project.loopMode.label,
                active = uiState.project.loopMode != com.example.domain.model.LoopMode.OFF,
                accent = ProcreateBlue,
                onClick = onCycleLoopMode
            )
            TimelinePillBtn("+ Audio", false, ProcreateAudioGreen, onClick = onImportAudio, testTag = "import_audio_button")
            TimelinePillBtn("Auto Beats", uiState.project.beatMarkers.any { !it.isManual }, Color(0xFF00E5FF), onClick = onAutoDetectBeats, testTag = "audio_auto_beats_btn")
            TimelinePillBtn("Drop Beat", uiState.project.beatMarkers.any { it.frameIndex == uiState.playback.discreteFrameIndex }, ProcreateKeyframeGold, onClick = onDropBeatMarker, testTag = "audio_drop_beat_btn")
            SmallCircleIconBtn(Icons.Rounded.AutoStories, "Flipbook Mode") { onSetSheetMode(TimelineSheetMode.FLIPBOOK) }
            SmallCircleIconBtn(Icons.Rounded.KeyboardArrowDown, "Collapse") { onSetSheetMode(TimelineSheetMode.COLLAPSED) }
        }

        // Quick 1-Tap Alignment Bar (Center H/V, Edges, Fit Stage) in Motion Mode
        if (uiState.timelineWorkMode == TimelineWorkMode.MOTION && uiState.showAlignBar) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface.copy(alpha = 0.85f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("ALIGN", color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                AlignAction.entries.forEach { action ->
                    TimelinePillBtn(
                        label = action.label,
                        active = false,
                        accent = ProcreateBlue,
                        testTag = "align_${action.name}",
                        onClick = { onAlignTrack(action) }
                    )
                }
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

        // Scrubbable Frame Ruler + Track Body
        val headerW = 94.dp
        Row(modifier = Modifier.fillMaxWidth().height(26.dp)) {
            Box(
                modifier = Modifier.width(headerW).fillMaxHeight().background(palette.surface).padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text("${uiState.project.fps} FPS", color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(palette.hairline))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
                    .pointerInput(pxPerFrame, uiState.project.durationFrames) {
                        detectTapGestures { o -> onScrubFrame(o.x / pxPerFrame, true) }
                    }
                    .pointerInput(pxPerFrame, uiState.project.durationFrames) {
                        detectHorizontalDragGestures { ch, _ -> ch.consume(); onScrubFrame(ch.position.x / pxPerFrame, true) }
                    }
            ) {
                Canvas(modifier = Modifier.width(timelineWidthDp).fillMaxHeight()) {
                    val h = size.height
                    // Loop In/Out highlight bar
                    val inX = uiState.project.inFrame * pxPerFrame
                    val outX = (uiState.project.outFrame + 1) * pxPerFrame
                    drawRect(ProcreateBlue.copy(alpha = 0.14f), Offset(inX, 0f), Size((outX - inX).coerceAtLeast(4f), 4.dp.toPx()))

                    for (f in 0..uiState.project.durationFrames) {
                        val x = f * pxPerFrame
                        val major = f % uiState.project.fps == 0
                        drawLine(
                            color = if (major) palette.textSecondary else palette.hairline,
                            start = Offset(x, h - if (major) 12.dp.toPx() else 6.dp.toPx()),
                            end = Offset(x, h),
                            strokeWidth = if (major) 1.5.dp.toPx() else 1.dp.toPx()
                        )
                    }
                    // Audio Beat Marker pins on ruler (Cyan = Auto-detected, Gold = Manual)
                    uiState.project.beatMarkers.forEach { bm ->
                        val bx = bm.frameIndex * pxPerFrame
                        val pinColor = if (bm.isManual) ProcreateKeyframeGold else Color(0xFF00E5FF)
                        drawLine(pinColor, Offset(bx, 6.dp.toPx()), Offset(bx, h), 1.6.dp.toPx())
                        val r = 3.5.dp.toPx()
                        val diamond = Path().apply {
                            moveTo(bx, 2.dp.toPx())
                            lineTo(bx + r, 2.dp.toPx() + r)
                            lineTo(bx, 2.dp.toPx() + r * 2f)
                            lineTo(bx - r, 2.dp.toPx() + r)
                            close()
                        }
                        drawPath(diamond, pinColor)
                    }
                    // Playhead cap
                    val px = uiState.playback.currentFrame * pxPerFrame
                    drawCircle(
                        color = if (uiState.isPerformRecording) ProcreatePerformRed else ProcreateBlue,
                        radius = 5.5.dp.toPx(),
                        center = Offset(px, h * 0.5f)
                    )
                }
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

        // Tracks & Clips Area (Vertically scrollable when > 3 tracks)
        val trackHeight = 52.dp
        val visibleTracksHeight = (trackHeight * uiState.project.tracks.size.coerceAtMost(3)).coerceAtLeast(60.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(visibleTracksHeight)
        ) {
            // Left Track Headers (synced vertical scroll)
            Column(
                modifier = Modifier
                    .width(headerW)
                    .fillMaxHeight()
                    .background(palette.surface)
                    .verticalScroll(vScroll)
            ) {
                uiState.project.tracks.forEach { track ->
                    val sel = track.id == uiState.selectedTrackId
                    val parentName = track.parentTrackId?.let { pid ->
                        uiState.project.tracks.firstOrNull { it.id == pid }?.name
                    }
                    val typeTag = when (track.type) {
                        TrackType.VECTOR_SHAPE -> "VEC"
                        TrackType.TEXT -> "TXT"
                        TrackType.CAMERA -> "CAM"
                        TrackType.AUDIO -> "AUD"
                        TrackType.GROUP -> "GRP"
                        TrackType.DRAWING -> null
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(trackHeight)
                            .background(if (sel) palette.elevated else palette.surface)
                            .clickable { onSelectTrack(track.id) }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (typeTag != null) {
                                    Text(
                                        text = typeTag,
                                        color = Color(track.accentColorArgb),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = track.name,
                                    color = if (sel) ProcreateBlue else palette.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (parentName != null || track.motionBlurEnabled) {
                                Text(
                                    text = buildString {
                                        if (parentName != null) append("↳ $parentName")
                                        if (track.motionBlurEnabled) {
                                            if (isNotEmpty()) append(" · ")
                                            append("MB")
                                        }
                                    },
                                    color = ProcreateKeyframeGold,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = when {
                                track.type == TrackType.AUDIO && track.isMuted -> Icons.Rounded.VolumeOff
                                track.type == TrackType.AUDIO -> Icons.Rounded.VolumeUp
                                track.isVisible -> Icons.Rounded.Visibility
                                else -> Icons.Rounded.VisibilityOff
                            },
                            contentDescription = "Track toggle",
                            tint = if (track.type == TrackType.AUDIO) ProcreateAudioGreen else palette.textSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable {
                                    if (track.type == TrackType.AUDIO) onToggleTrackMute(track.id)
                                    else onToggleTrackVis(track.id)
                                }
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                }
            }

            Box(Modifier.width(1.dp).fillMaxHeight().background(palette.hairline))

            // Right Synchronized Track Lanes (synced horizontal & vertical scroll)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
            ) {
                Box(modifier = Modifier.width(timelineWidthDp).fillMaxHeight()) {
                    // Beat Marker Vertical Snap Lines across all track lanes
                    if (uiState.project.beatMarkers.isNotEmpty()) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            uiState.project.beatMarkers.forEach { bm ->
                                val bx = bm.frameIndex * pxPerFrame
                                val col = if (bm.isManual) ProcreateKeyframeGold.copy(alpha = 0.28f) else Color(0xFF00E5FF).copy(alpha = 0.25f)
                                drawLine(col, Offset(bx, 0f), Offset(bx, size.height), 1.2.dp.toPx())
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(vScroll)
                    ) {
                        uiState.project.tracks.forEach { track ->
                            val accent = Color(track.accentColorArgb)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(trackHeight)
                                    .background(if (track.id == uiState.selectedTrackId) palette.elevated.copy(alpha = 0.35f) else Color.Transparent)
                            ) {
                                when (track.type) {
                                    TrackType.AUDIO -> {
                                        // Audio Waveform Renderer
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            for (clip in track.audioClips) {
                                                val l = clip.startFrame * pxPerFrame
                                                val w = (clip.durationFrames * pxPerFrame).coerceAtLeast(24f)
                                                drawRoundRect(
                                                    color = ProcreateAudioGreen.copy(alpha = 0.16f),
                                                    topLeft = Offset(l + 2f, 6.dp.toPx()),
                                                    size = Size(w - 4f, size.height - 12.dp.toPx()),
                                                    cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                                                )
                                                val peaks = clip.waveformPeaks
                                                if (peaks.isNotEmpty()) {
                                                    val cy = size.height * 0.5f
                                                    val maxH = (size.height - 16.dp.toPx()) * 0.5f
                                                    val step = (w - 8f) / peaks.size
                                                    peaks.forEachIndexed { idx, amp ->
                                                        val bx = l + 4f + idx * step
                                                        val bh = (amp * maxH).coerceAtLeast(2f)
                                                        drawLine(
                                                            color = if (track.isMuted) palette.textMuted else ProcreateAudioGreen,
                                                            start = Offset(bx, cy - bh),
                                                            end = Offset(bx, cy + bh),
                                                            strokeWidth = (step * 0.6f).coerceIn(1.5f, 4f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    TrackType.VECTOR_SHAPE, TrackType.TEXT, TrackType.CAMERA -> {
                                        // Live Vector / Kinetic Text / 2D Camera Clip Bar (draggable to offset startFrame with beat snapping)
                                        val startDp = (track.startFrame * uiState.timelineZoomDpPerFrame).dp
                                        val spanFrames = (uiState.project.durationFrames - track.startFrame).coerceAtLeast(4)
                                        val barW = (spanFrames * uiState.timelineZoomDpPerFrame).dp
                                        val barH = if (uiState.timelineWorkMode == TimelineWorkMode.MOTION) 24.dp else 38.dp
                                        var trackDragAccum by remember(track.id) { mutableFloatStateOf(0f) }

                                        val subtitle = buildString {
                                            when (track.type) {
                                                TrackType.VECTOR_SHAPE -> append(track.vectorShape?.type?.label ?: "Shape")
                                                TrackType.TEXT -> append(track.liveText?.animPreset?.label ?: "Text")
                                                TrackType.CAMERA -> {
                                                    append("2D Camera")
                                                    if (track.cameraShakeIntensity > 0.01f) append(" · Shake")
                                                }
                                                else -> Unit
                                            }
                                            if (track.revealMask.type != RevealMaskType.NONE) append(" · Mask")
                                        }

                                        Box(
                                            modifier = Modifier
                                                .offset(x = startDp + 1.dp, y = 5.dp)
                                                .width((barW - 2.dp).coerceAtLeast(44.dp))
                                                .height(barH)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(accent.copy(alpha = 0.28f))
                                                .border(1.dp, accent.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                                                .pointerInput(track.id, pxPerFrame) {
                                                    detectHorizontalDragGestures(
                                                        onDragStart = {
                                                            trackDragAccum = 0f
                                                            onSelectTrack(track.id)
                                                        },
                                                        onHorizontalDrag = { ch, drag ->
                                                            if (track.type != TrackType.CAMERA) {
                                                                ch.consume()
                                                                trackDragAccum += drag
                                                                val steps = (trackDragAccum / pxPerFrame).toInt()
                                                                if (steps != 0) {
                                                                    trackDragAccum -= steps * pxPerFrame
                                                                    onMoveTrackStart(track.id, steps)
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                                .clickable { onSelectTrack(track.id) }
                                                .padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = subtitle,
                                                color = palette.textPrimary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    TrackType.DRAWING, TrackType.GROUP -> {
                                        // Drawing Cels with Right-Edge Hold Drag Handles
                                        track.frames.forEach { cel ->
                                            val celLeftDp = (cel.startFrame * uiState.timelineZoomDpPerFrame).dp
                                            val celWidthDp = (cel.durationFrames * uiState.timelineZoomDpPerFrame).dp.coerceAtLeast(18.dp)
                                            val isActive = uiState.playback.discreteFrameIndex in cel.startFrame until cel.endFrameExclusive
                                            val celTop = 5.dp
                                            val celH = if (uiState.timelineWorkMode == TimelineWorkMode.MOTION) 24.dp else 40.dp

                                            Box(
                                                modifier = Modifier
                                                    .offset(x = celLeftDp + 1.dp, y = celTop)
                                                    .width((celWidthDp - 2.dp).coerceAtLeast(14.dp))
                                                    .height(celH)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(accent.copy(alpha = if (isActive) 0.40f else 0.20f))
                                                    .border(
                                                        width = if (isActive) 1.5.dp else 1.dp,
                                                        color = if (isActive) accent else accent.copy(alpha = 0.5f),
                                                        shape = RoundedCornerShape(6.dp)
                                                    )
                                                    .clickable {
                                                        onSelectTrack(track.id)
                                                        onScrubFrame(cel.startFrame.toFloat(), false)
                                                    }
                                            ) {
                                                Text(
                                                    text = cel.label,
                                                    color = palette.textPrimary,
                                                    fontSize = 10.sp,
                                                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp),
                                                    maxLines = 1
                                                )
                                                // Right-edge visible hold drag handle
                                                var accumDragPx by remember(cel.id) { mutableFloatStateOf(0f) }
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.CenterEnd)
                                                        .width(12.dp)
                                                        .fillMaxHeight()
                                                        .background(accent.copy(alpha = 0.45f))
                                                        .pointerInput(cel.id, pxPerFrame) {
                                                            detectHorizontalDragGestures(
                                                                onDragStart = { accumDragPx = 0f },
                                                                onHorizontalDrag = { ch, drag ->
                                                                    ch.consume()
                                                                    accumDragPx += drag
                                                                    val steps = (accumDragPx / pxPerFrame).toInt()
                                                                    if (steps != 0) {
                                                                        accumDragPx -= steps * pxPerFrame
                                                                        onAdjustFrameHold(track.id, cel.id, steps)
                                                                    }
                                                                }
                                                            )
                                                        }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Motion Mode Keyframe Diamond Row (Transform, Opacity, Trim Path, Reveal Mask, Camera)
                                if (track.type != TrackType.AUDIO && uiState.timelineWorkMode == TimelineWorkMode.MOTION) {
                                    track.keyframeTracks.forEach { kfTrack ->
                                        kfTrack.keyframes.forEach { kf ->
                                            val kxDp = (kf.frameIndex * uiState.timelineZoomDpPerFrame).dp
                                            val isSel = kf.id == uiState.selectedKeyframeId
                                            val latestFrameIndex by rememberUpdatedState(kf.frameIndex)
                                            var kfDragAccum by remember(kf.id) { mutableFloatStateOf(0f) }
                                            var kfDragStartFrame by remember(kf.id) { mutableFloatStateOf(kf.frameIndex.toFloat()) }
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = kxDp - 7.dp, y = 33.dp)
                                                    .size(14.dp)
                                                    .pointerInput(kf.id, pxPerFrame) {
                                                        detectHorizontalDragGestures(
                                                            onDragStart = {
                                                                kfDragAccum = 0f
                                                                kfDragStartFrame = latestFrameIndex.toFloat()
                                                                onSelectTrack(track.id)
                                                                onSelectKeyframe(kf.id)
                                                            },
                                                            onHorizontalDrag = { ch, drag ->
                                                                ch.consume()
                                                                kfDragAccum += drag
                                                                val target = (kfDragStartFrame + kfDragAccum / pxPerFrame).roundToInt()
                                                                onMoveKeyframe(track.id, kf.id, target)
                                                            }
                                                        )
                                                    }
                                                    .clickable {
                                                        onSelectTrack(track.id)
                                                        onSelectKeyframe(kf.id)
                                                        onScrubFrame(kf.frameIndex.toFloat(), false)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Canvas(modifier = Modifier.size(11.dp)) {
                                                    val r = size.width * 0.5f
                                                    val p = Path().apply {
                                                        moveTo(r, 0f); lineTo(size.width, r); lineTo(r, size.height); lineTo(0f, r); close()
                                                    }
                                                    drawPath(
                                                        p,
                                                        when {
                                                            isSel -> ProcreateBlue
                                                            kf.isRecordedByPerform -> ProcreatePerformRed
                                                            kfTrack.property == KeyframeProperty.MASK -> Color(0xFF00E5FF)
                                                            kfTrack.property == KeyframeProperty.TRIM_PATH -> ProcreateMotionPurple
                                                            else -> ProcreateKeyframeGold
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                        }
                    }

                    // Continuous Playhead Laser Needle
                    val playheadDp = (uiState.playback.currentFrame * uiState.timelineZoomDpPerFrame).dp
                    Box(
                        modifier = Modifier
                            .offset(x = playheadDp)
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(if (uiState.isPerformRecording) ProcreatePerformRed else ProcreateBlue)
                    )
                }
            }
        }
    }
}

/**
 * 1-Tap CapCut-Style Quick Motion Presets Popover generating editable keyframes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickMotionPopover(
    onApplyPreset: (QuickMotionPreset) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    ProcreatePopoverHost(
        alignment = Alignment.Center,
        caretBiasFraction = 0.5f,
        maxWidth = 320.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp).testTag("quick_motion_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ProcreateMotionPurple, modifier = Modifier.size(18.dp))
                Text("Quick Motion Presets", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("1-tap motion generates real editable keyframes from the playhead.", color = palette.textSecondary, fontSize = 11.sp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickMotionPreset.entries.forEach { preset ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.elevated)
                            .border(1.dp, ProcreateMotionPurple.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable { onApplyPreset(preset) }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("qm_${preset.name}")
                    ) {
                        Text(preset.label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/**
 * 1-Tap Easing Presets + Interactive Cubic-Bezier Speed Graph Editor Popover.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EasingSpeedGraphPopover(
    initialEasing: KeyframeEasing = KeyframeEasing.EaseInOut,
    onSelectEasing: (KeyframeEasing) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    var p1x by remember(initialEasing) { mutableFloatStateOf(initialEasing.x1.coerceIn(0f, 1f)) }
    var p1y by remember(initialEasing) { mutableFloatStateOf(initialEasing.y1.coerceIn(-0.3f, 1.3f)) }
    var p2x by remember(initialEasing) { mutableFloatStateOf(initialEasing.x2.coerceIn(0f, 1f)) }
    var p2y by remember(initialEasing) { mutableFloatStateOf(initialEasing.y2.coerceIn(-0.3f, 1.3f)) }

    ProcreatePopoverHost(
        alignment = Alignment.Center,
        caretBiasFraction = 0.5f,
        maxWidth = 336.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp).testTag("easing_speed_graph_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Easing & Speed Graph", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)

            // 1-Tap Easing Presets
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EasingPreset.entries.forEach { preset ->
                    Text(
                        text = preset.label,
                        color = palette.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.elevated)
                            .border(1.dp, palette.hairline, RoundedCornerShape(8.dp))
                            .clickable {
                                p1x = preset.easing.x1; p1y = preset.easing.y1.coerceIn(0f, 1f)
                                p2x = preset.easing.x2; p2y = preset.easing.y2.coerceIn(0f, 1f)
                                onSelectEasing(preset.easing)
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }
            }

            // Interactive Cubic-Bezier Curve Graph
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.elevated)
                    .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
            ) {
                var activeHandle = remember { 0 }
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { pt ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val d1 = hypot(pt.x - p1x * w, pt.y - (1f - p1y) * h)
                                    val d2 = hypot(pt.x - p2x * w, pt.y - (1f - p2y) * h)
                                    activeHandle = if (d1 <= d2) 1 else 2
                                },
                                onDrag = { ch, _ ->
                                    ch.consume()
                                    val nx = (ch.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val ny = (1f - ch.position.y / size.height.coerceAtLeast(1)).coerceIn(-0.3f, 1.3f)
                                    if (activeHandle == 1) { p1x = nx; p1y = ny } else { p2x = nx; p2y = ny }
                                },
                                onDragEnd = {
                                    onSelectEasing(KeyframeEasing(p1x, p1y, p2x, p2y, "Custom Bezier"))
                                }
                            )
                        }
                ) {
                    val w = size.width; val h = size.height
                    // Grid
                    drawLine(palette.hairline, Offset(0f, h), Offset(w, 0f), 1.dp.toPx())
                    val start = Offset(0f, h)
                    val end = Offset(w, 0f)
                    val c1 = Offset(p1x * w, (1f - p1y) * h)
                    val c2 = Offset(p2x * w, (1f - p2y) * h)

                    drawLine(ProcreateKeyframeGold.copy(alpha = 0.6f), start, c1, 1.5.dp.toPx())
                    drawLine(ProcreateKeyframeGold.copy(alpha = 0.6f), end, c2, 1.5.dp.toPx())

                    val curve = Path().apply {
                        moveTo(start.x, start.y)
                        cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
                    }
                    drawPath(curve, ProcreateBlue, style = Stroke(2.6.dp.toPx()))
                    drawCircle(Color.White, 7.dp.toPx(), c1)
                    drawCircle(ProcreateKeyframeGold, 4.5.dp.toPx(), c1)
                    drawCircle(Color.White, 7.dp.toPx(), c2)
                    drawCircle(ProcreateKeyframeGold, 4.5.dp.toPx(), c2)
                }
            }
            Text("Drag gold handles to customize Cubic-Bezier speed curve.", color = palette.textMuted, fontSize = 10.sp)
        }
    }
}

@Composable
fun OnionSettingsPopover(
    prevCount: Int,
    nextCount: Int,
    maxOpacity: Float,
    onUpdate: (Int, Int, Float) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    ProcreatePopoverHost(
        alignment = Alignment.Center,
        caretBiasFraction = 0.5f,
        maxWidth = 300.dp,
        onDismiss = onDismiss
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Onion Skin Settings", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Previous Frames (Red): $prevCount", color = ProcreateOnionPrevRed, fontSize = 12.sp)
            Slider(
                value = prevCount.toFloat(),
                onValueChange = { onUpdate(it.roundToInt(), nextCount, maxOpacity) },
                valueRange = 0f..5f,
                steps = 4,
                colors = SliderDefaults.colors(thumbColor = ProcreateOnionPrevRed, activeTrackColor = ProcreateOnionPrevRed)
            )
            Text("Next Frames (Green): $nextCount", color = ProcreateOnionNextGreen, fontSize = 12.sp)
            Slider(
                value = nextCount.toFloat(),
                onValueChange = { onUpdate(prevCount, it.roundToInt(), maxOpacity) },
                valueRange = 0f..5f,
                steps = 4,
                colors = SliderDefaults.colors(thumbColor = ProcreateOnionNextGreen, activeTrackColor = ProcreateOnionNextGreen)
            )
            Text("Opacity: ${(maxOpacity * 100).roundToInt()}%", color = palette.textSecondary, fontSize = 12.sp)
            Slider(
                value = maxOpacity,
                onValueChange = { onUpdate(prevCount, nextCount, it) },
                valueRange = 0.1f..0.8f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue)
            )
        }
    }
}

@Composable
private fun SmallCircleIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    bg: Color = LocalProcreatePalette.current.elevated,
    tint: Color = LocalProcreatePalette.current.textPrimary,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun TimelinePillBtn(
    label: String,
    active: Boolean,
    accent: Color,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    Text(
        text = label,
        color = if (active) Color.White else palette.textPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) accent else palette.elevated)
            .border(1.dp, if (active) accent else palette.hairline, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    )
}
