package com.example.ui.studio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.math.AnimationMath
import com.example.domain.model.LiveTextData
import com.example.domain.model.LiveTextWeight
import com.example.domain.model.RevealMaskState
import com.example.domain.model.RevealMaskType
import com.example.domain.model.TextAnimPreset
import com.example.domain.model.TrackType
import com.example.domain.model.Transform2D
import com.example.domain.model.TrimPathState
import com.example.domain.model.VectorShapeData
import com.example.domain.model.VectorShapeType
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateAudioGreen
import com.example.ui.theme.ProcreateBlue
import com.example.ui.theme.ProcreateKeyframeGold
import com.example.ui.theme.ProcreateMotionPurple
import kotlin.math.roundToInt

private val QuickColorSwatches = listOf(
    0x00000000L, // Transparent (No Fill/Stroke)
    0xFFFFFFFFL,
    0xFF0E0E10L,
    0xFF0A84FFL,
    0xFFFF375FL,
    0xFFFF9F0AL,
    0xFF30D158L,
    0xFFBF5AF2L,
    0xFF64D2FFL,
    0xFFFFD60AL
)

/**
 * Live Vector Shape Studio & Trim Path Popover:
 * - 1-tap Add Shape (Rect, Circle, Line, Arrow, Star)
 * - Live Fill / Stroke / Stroke Width / Corner Radius / Size editing
 * - Keyframeable Trim Path (Start, End, Offset 0..100%) + 1-tap "Animate Draw-On"
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShapeStudioPopover(
    uiState: DreamsUiState,
    onAddShape: (VectorShapeType) -> Unit,
    onUpdateShape: ((VectorShapeData) -> VectorShapeData) -> Unit,
    onAddTrimKey: () -> Unit,
    onApplyDrawOnPreset: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val selectedTrack = uiState.selectedTrack
    val isShapeTrack = selectedTrack?.type == TrackType.VECTOR_SHAPE
    val shape = selectedTrack?.vectorShape
    val evalTrim = if (isShapeTrack && selectedTrack != null) {
        AnimationMath.evaluateTrackAtFrame(selectedTrack, uiState.playback.currentFrame).trimPath
            ?: shape?.trimPath ?: TrimPathState.Full
    } else TrimPathState.Full

    ProcreatePopoverHost(
        alignment = Alignment.Center,
        caretBiasFraction = 0.3f,
        maxWidth = 352.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
                .testTag("shape_studio_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Vector Shape & Trim Path", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)

            // Add New Live Vector Shape Row
            Text("Add Live Vector Layer", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VectorShapeType.entries.forEach { st ->
                    StudioChip(
                        label = "+ ${st.label}",
                        selected = isShapeTrack && shape?.type == st,
                        accent = ProcreateBlue,
                        testTag = "add_shape_${st.name}",
                        onClick = { onAddShape(st) }
                    )
                }
            }

            if (isShapeTrack && shape != null) {
                SectionDivider()
                Text("Edit: ${selectedTrack.name}", color = ProcreateBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                // Fill Color Swatches
                Text("Fill Color", color = palette.textSecondary, fontSize = 11.sp)
                ColorSwatchRow(
                    selectedArgb = shape.fillColorArgb,
                    onPick = { c -> onUpdateShape { it.copy(fillColorArgb = c) } }
                )

                // Stroke Color Swatches
                Text("Stroke Color", color = palette.textSecondary, fontSize = 11.sp)
                ColorSwatchRow(
                    selectedArgb = shape.strokeColorArgb,
                    onPick = { c -> onUpdateShape { it.copy(strokeColorArgb = c) } }
                )

                CompactSlider(
                    label = "Stroke Width: ${shape.strokeWidthPx.roundToInt()} px",
                    value = shape.strokeWidthPx,
                    range = 0f..48f,
                    onChange = { v -> onUpdateShape { it.copy(strokeWidthPx = v) } }
                )

                CompactSlider(
                    label = "Width: ${shape.widthPx.roundToInt()} px",
                    value = shape.widthPx,
                    range = 48f..960f,
                    onChange = { v -> onUpdateShape { it.copy(widthPx = v) } }
                )

                if (shape.type != VectorShapeType.LINE) {
                    CompactSlider(
                        label = "Height: ${shape.heightPx.roundToInt()} px",
                        value = shape.heightPx,
                        range = 48f..860f,
                        onChange = { v -> onUpdateShape { it.copy(heightPx = v) } }
                    )
                }

                if (shape.type == VectorShapeType.RECTANGLE) {
                    CompactSlider(
                        label = "Corner Radius: ${shape.cornerRadiusPx.roundToInt()} px",
                        value = shape.cornerRadiusPx,
                        range = 0f..160f,
                        onChange = { v -> onUpdateShape { it.copy(cornerRadiusPx = v) } }
                    )
                }

                if (shape.type == VectorShapeType.STAR) {
                    CompactSlider(
                        label = "Star Points: ${shape.starPoints}",
                        value = shape.starPoints.toFloat(),
                        range = 3f..10f,
                        onChange = { v -> onUpdateShape { it.copy(starPoints = v.roundToInt()) } }
                    )
                }

                SectionDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Trim Path Animation", color = ProcreateKeyframeGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioChip("+ Key", true, ProcreateKeyframeGold, testTag = "keyframe_trim_btn", onClick = onAddTrimKey)
                        StudioChip("Draw-On", true, ProcreateMotionPurple, testTag = "preset_trim_drawon", onClick = onApplyDrawOnPreset)
                    }
                }

                CompactSlider(
                    label = "Trim Start: ${(evalTrim.trimStart * 100f).roundToInt()}%",
                    value = evalTrim.trimStart,
                    range = 0f..1f,
                    accent = ProcreateKeyframeGold,
                    onChange = { v -> onUpdateShape { it.copy(trimPath = evalTrim.copy(trimStart = v)) } }
                )
                CompactSlider(
                    label = "Trim End: ${(evalTrim.trimEnd * 100f).roundToInt()}%",
                    value = evalTrim.trimEnd,
                    range = 0f..1f,
                    accent = ProcreateKeyframeGold,
                    onChange = { v -> onUpdateShape { it.copy(trimPath = evalTrim.copy(trimEnd = v)) } }
                )
                CompactSlider(
                    label = "Trim Offset: ${(evalTrim.trimOffset * 100f).roundToInt()}%",
                    value = evalTrim.trimOffset,
                    range = 0f..1f,
                    accent = ProcreateKeyframeGold,
                    onChange = { v -> onUpdateShape { it.copy(trimPath = evalTrim.copy(trimOffset = v)) } }
                )
            } else {
                Text(
                    "Tap any shape above to create a crisp live vector track with keyframeable Trim Path.",
                    color = palette.textMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

/**
 * Live Editable Kinetic Typography Popover:
 * - Create or live-edit a Text track directly on the timeline (no forced rasterization)
 * - Weight, Size, Color, Tracking, Line Height, Alignment, Background Pill Box
 * - 1-Tap Text Animation Presets (Typewriter, Word Pop, Line Slide-Up, Tracking Expand, Blur Fade-In)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KineticTextStudioPopover(
    uiState: DreamsUiState,
    onAddLiveText: () -> Unit,
    onUpdateLiveText: ((LiveTextData) -> LiveTextData) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val selectedTrack = uiState.selectedTrack
    val isTextTrack = selectedTrack?.type == TrackType.TEXT
    val data = selectedTrack?.liveText

    ProcreatePopoverHost(
        alignment = Alignment.Center,
        caretBiasFraction = 0.45f,
        maxWidth = 356.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
                .testTag("kinetic_text_popover"),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Kinetic Typography", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                StudioChip("+ New Text", true, ProcreateBlue, testTag = "add_new_live_text_btn", onClick = onAddLiveText)
            }

            if (isTextTrack && data != null) {
                OutlinedTextField(
                    value = data.text,
                    onValueChange = { txt -> onUpdateLiveText { it.copy(text = txt) } },
                    label = { Text("Live Text (multiline supported)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("live_text_input")
                )

                Text("1-Tap Text Animation Preset", color = ProcreateMotionPurple, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextAnimPreset.entries.forEach { preset ->
                        StudioChip(
                            label = preset.label,
                            selected = data.animPreset == preset,
                            accent = ProcreateMotionPurple,
                            testTag = "text_preset_${preset.name}",
                            onClick = { onUpdateLiveText { it.copy(animPreset = preset) } }
                        )
                    }
                }

                if (data.animPreset != TextAnimPreset.NONE) {
                    CompactSlider(
                        label = "Anim Start: F${data.animStartFrame + 1}",
                        value = data.animStartFrame.toFloat(),
                        range = 0f..(uiState.project.durationFrames - 2).coerceAtLeast(1).toFloat(),
                        accent = ProcreateMotionPurple,
                        onChange = { v -> onUpdateLiveText { it.copy(animStartFrame = v.roundToInt()) } }
                    )
                    CompactSlider(
                        label = "Anim Duration: ${data.animDurationFrames} frames",
                        value = data.animDurationFrames.toFloat(),
                        range = 4f..48f,
                        accent = ProcreateMotionPurple,
                        onChange = { v -> onUpdateLiveText { it.copy(animDurationFrames = v.roundToInt()) } }
                    )
                }

                SectionDivider()
                Text("Weight & Alignment", color = palette.textSecondary, fontSize = 11.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    LiveTextWeight.entries.forEach { w ->
                        StudioChip(
                            label = w.label,
                            selected = data.fontWeight == w,
                            accent = ProcreateBlue,
                            onClick = { onUpdateLiveText { it.copy(fontWeight = w) } }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Left", "Center", "Right").forEachIndexed { idx, lbl ->
                        val sel = data.alignment == idx
                        Text(
                            text = lbl,
                            color = if (sel) Color.White else palette.textSecondary,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) ProcreateBlue else palette.elevated)
                                .clickable { onUpdateLiveText { it.copy(alignment = idx) } }
                                .padding(vertical = 7.dp)
                        )
                    }
                }

                Text("Text Color", color = palette.textSecondary, fontSize = 11.sp)
                ColorSwatchRow(
                    selectedArgb = data.colorArgb,
                    onPick = { c -> onUpdateLiveText { it.copy(colorArgb = if (c == 0x00000000L) 0xFFFFFFFFL else c) } }
                )

                CompactSlider(
                    label = "Size: ${data.fontSizePx.roundToInt()} px",
                    value = data.fontSizePx,
                    range = 20f..180f,
                    onChange = { v -> onUpdateLiveText { it.copy(fontSizePx = v) } }
                )
                CompactSlider(
                    label = "Letter Spacing: ${"%.2f".format(data.letterSpacingEm)} em",
                    value = data.letterSpacingEm,
                    range = -0.05f..0.45f,
                    onChange = { v -> onUpdateLiveText { it.copy(letterSpacingEm = v) } }
                )
                CompactSlider(
                    label = "Line Height: ${"%.2f".format(data.lineHeightMultiplier)}x",
                    value = data.lineHeightMultiplier,
                    range = 0.9f..2.0f,
                    onChange = { v -> onUpdateLiveText { it.copy(lineHeightMultiplier = v) } }
                )

                SectionDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Background Pill Box", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = data.bgPillEnabled,
                        onCheckedChange = { checked -> onUpdateLiveText { it.copy(bgPillEnabled = checked) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ProcreateBlue)
                    )
                }
                if (data.bgPillEnabled) {
                    ColorSwatchRow(
                        selectedArgb = data.bgPillColorArgb,
                        onPick = { c -> onUpdateLiveText { it.copy(bgPillColorArgb = c) } }
                    )
                    CompactSlider(
                        label = "Pill Radius: ${data.bgPillRadiusPx.roundToInt()} px",
                        value = data.bgPillRadiusPx,
                        range = 0f..64f,
                        onChange = { v -> onUpdateLiveText { it.copy(bgPillRadiusPx = v) } }
                    )
                }
            } else {
                Text(
                    "Create a live editable Kinetic Typography track with Typewriter, Word Pop, Slide-Up, Tracking, and Blur Fade presets.",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                Button(
                    onClick = onAddLiveText,
                    colors = ButtonDefaults.buttonColors(containerColor = ProcreateBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Add Live Kinetic Text Track", color = Color.White)
                }
            }
        }
    }
}

/**
 * 1-Tap Animated Reveal Mask Popover (None / Box Mask / Circle Spotlight / Linear Wipe):
 * - On-canvas mask handle editing toggle
 * - Feather / Softness, Angle, Invert toggle, and keyframeable bounds
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RevealMaskPopover(
    uiState: DreamsUiState,
    onUpdateMask: ((RevealMaskState) -> RevealMaskState) -> Unit,
    onAddMaskKey: () -> Unit,
    onApplyRevealPreset: (RevealMaskType) -> Unit,
    onToggleCanvasHandles: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val track = uiState.selectedTrack
    val mask = if (track != null && track.isVisualMotionTrack) {
        AnimationMath.evaluateTrackAtFrame(track, uiState.playback.currentFrame).revealMask ?: track.revealMask
    } else RevealMaskState.None

    ProcreatePopoverHost(
        alignment = Alignment.Center,
        caretBiasFraction = 0.55f,
        maxWidth = 344.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
                .testTag("reveal_mask_popover"),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Animated Reveal Mask", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (mask.type != RevealMaskType.NONE) {
                    StudioChip(
                        label = if (uiState.editingMaskHandles) "Handles ON" else "Edit on Stage",
                        selected = uiState.editingMaskHandles,
                        accent = Color(0xFF00E5FF),
                        testTag = "toggle_mask_handles_btn",
                        onClick = onToggleCanvasHandles
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RevealMaskType.entries.forEach { t ->
                    StudioChip(
                        label = t.label,
                        selected = mask.type == t,
                        accent = ProcreateBlue,
                        testTag = "mask_type_${t.name}",
                        onClick = { onUpdateMask { it.copy(type = t) } }
                    )
                }
            }

            if (mask.type != RevealMaskType.NONE) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioChip("+ Key Mask", true, ProcreateKeyframeGold, testTag = "add_mask_key_btn", onClick = onAddMaskKey)
                    StudioChip("1-Tap Reveal Anim", true, ProcreateMotionPurple, testTag = "animate_mask_preset_btn") {
                        onApplyRevealPreset(mask.type)
                    }
                }

                CompactSlider(
                    label = "Width / Wipe Progress: ${(mask.width * 100f).roundToInt()}%",
                    value = mask.width,
                    range = 0.02f..1.35f,
                    onChange = { v -> onUpdateMask { it.copy(width = v) } }
                )
                if (mask.type != RevealMaskType.LINEAR_WIPE) {
                    CompactSlider(
                        label = "Height: ${(mask.height * 100f).roundToInt()}%",
                        value = mask.height,
                        range = 0.02f..1.35f,
                        onChange = { v -> onUpdateMask { it.copy(height = v) } }
                    )
                }
                CompactSlider(
                    label = "Feather Softness: ${mask.featherPx.roundToInt()} px",
                    value = mask.featherPx,
                    range = 0f..64f,
                    onChange = { v -> onUpdateMask { it.copy(featherPx = v) } }
                )
                CompactSlider(
                    label = "Angle: ${mask.angleDegrees.roundToInt()}°",
                    value = mask.angleDegrees,
                    range = -180f..180f,
                    onChange = { v -> onUpdateMask { it.copy(angleDegrees = v) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Invert Mask", color = palette.textPrimary, fontSize = 12.sp)
                    Switch(
                        checked = mask.invert,
                        onCheckedChange = { inv -> onUpdateMask { it.copy(invert = inv) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ProcreateBlue)
                    )
                }
            }
        }
    }
}

/**
 * 2D Scene Camera, Camera Shake, Auto Velocity Motion Blur, Layer Parenting & Auto-Stagger Popover.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CameraAndMotionFxPopover(
    uiState: DreamsUiState,
    onEnsureCamera: () -> Unit,
    onUpdateCameraTransform: ((Transform2D) -> Transform2D) -> Unit,
    onUpdateCameraShake: (intensity: Float, frequency: Float) -> Unit,
    onToggleTrackMotionBlur: (trackId: String, enabled: Boolean, strength: Float) -> Unit,
    onToggleGlobalMotionBlur: (enabled: Boolean, strength: Float) -> Unit,
    onSetParent: (childId: String, parentId: String?) -> Unit,
    onStaggerTracks: (stepFrames: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val camTrack = uiState.project.tracks.firstOrNull { it.type == TrackType.CAMERA }
    val camEval = camTrack?.let { AnimationMath.evaluateTrackAtFrame(it, uiState.playback.currentFrame).transform }
        ?: Transform2D.Identity
    val selTrack = uiState.selectedTrack

    ProcreatePopoverHost(
        alignment = Alignment.Center,
        caretBiasFraction = 0.7f,
        maxWidth = 356.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
                .testTag("camera_fx_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. 2D Scene Camera & Shake
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("2D Scene Camera", color = ProcreateAudioGreen, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                StudioChip(
                    label = if (camTrack == null) "+ Add Camera" else "Select Camera",
                    selected = camTrack != null && uiState.selectedTrackId == camTrack.id,
                    accent = ProcreateAudioGreen,
                    testTag = "add_select_camera_btn",
                    onClick = onEnsureCamera
                )
            }

            if (camTrack != null) {
                CompactSlider(
                    label = "Camera Zoom: ${(camEval.scaleX * 100f).roundToInt()}%",
                    value = camEval.scaleX,
                    range = 0.4f..2.6f,
                    accent = ProcreateAudioGreen,
                    onChange = { z -> onUpdateCameraTransform { it.copy(scaleX = z, scaleY = z) } }
                )
                CompactSlider(
                    label = "Camera Rotate: ${camEval.rotationDegrees.roundToInt()}°",
                    value = camEval.rotationDegrees,
                    range = -45f..45f,
                    accent = ProcreateAudioGreen,
                    onChange = { r -> onUpdateCameraTransform { it.copy(rotationDegrees = r) } }
                )
                Text("Camera Shake Presets", color = palette.textSecondary, fontSize = 11.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioChip("Off", camTrack.cameraShakeIntensity <= 0.01f, ProcreateAudioGreen) { onUpdateCameraShake(0f, 6f) }
                    StudioChip("Handheld", camTrack.cameraShakeIntensity in 0.15f..0.35f, ProcreateAudioGreen) { onUpdateCameraShake(0.24f, 4.5f) }
                    StudioChip("Action", camTrack.cameraShakeIntensity in 0.45f..0.75f, ProcreateAudioGreen) { onUpdateCameraShake(0.58f, 11f) }
                    StudioChip("Impact", camTrack.cameraShakeIntensity > 0.75f, ProcreateAudioGreen) { onUpdateCameraShake(0.92f, 16f) }
                }
                CompactSlider(
                    label = "Shake Intensity: ${(camTrack.cameraShakeIntensity * 100f).roundToInt()}%",
                    value = camTrack.cameraShakeIntensity,
                    range = 0f..1f,
                    accent = ProcreateAudioGreen,
                    onChange = { v -> onUpdateCameraShake(v, camTrack.cameraShakeFrequency) }
                )
                CompactSlider(
                    label = "Shake Frequency: ${"%.1f".format(camTrack.cameraShakeFrequency)} Hz",
                    value = camTrack.cameraShakeFrequency,
                    range = 1f..22f,
                    accent = ProcreateAudioGreen,
                    onChange = { f -> onUpdateCameraShake(camTrack.cameraShakeIntensity, f) }
                )
            }

            SectionDivider()

            // 2. Auto Velocity Motion Blur (Per-Track + Global)
            Text("Auto Velocity Motion Blur", color = ProcreateBlue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Global Motion Blur", color = palette.textPrimary, fontSize = 12.sp)
                Switch(
                    checked = uiState.project.globalMotionBlurEnabled,
                    onCheckedChange = { on -> onToggleGlobalMotionBlur(on, uiState.project.globalMotionBlurStrength) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ProcreateBlue)
                )
            }
            if (uiState.project.globalMotionBlurEnabled) {
                CompactSlider(
                    label = "Global Blur Strength: ${(uiState.project.globalMotionBlurStrength * 100f).roundToInt()}%",
                    value = uiState.project.globalMotionBlurStrength,
                    range = 0.15f..1.35f,
                    onChange = { s -> onToggleGlobalMotionBlur(true, s) }
                )
            }
            if (selTrack != null && selTrack.isVisualMotionTrack) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Track Blur (${selTrack.name})", color = palette.textPrimary, fontSize = 12.sp)
                    Switch(
                        checked = selTrack.motionBlurEnabled,
                        onCheckedChange = { on -> onToggleTrackMotionBlur(selTrack.id, on, selTrack.motionBlurStrength) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ProcreateBlue)
                    )
                }
                if (selTrack.motionBlurEnabled) {
                    CompactSlider(
                        label = "Track Blur Strength: ${(selTrack.motionBlurStrength * 100f).roundToInt()}%",
                        value = selTrack.motionBlurStrength,
                        range = 0.15f..1.35f,
                        onChange = { s -> onToggleTrackMotionBlur(selTrack.id, true, s) }
                    )
                }
            }

            SectionDivider()

            // 3. Layer Parenting (Link to Parent)
            if (selTrack != null && selTrack.isVisualMotionTrack) {
                Text("Layer Parenting (${selTrack.name})", color = ProcreateKeyframeGold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                val candidates = uiState.project.tracks.filter {
                    it.isVisualMotionTrack && it.id != selTrack.id &&
                        !AnimationMath.wouldCreateParentCycle(selTrack.id, it.id, uiState.project.tracks)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioChip(
                        label = "No Parent",
                        selected = selTrack.parentTrackId == null,
                        accent = ProcreateKeyframeGold,
                        testTag = "parent_none_btn",
                        onClick = { onSetParent(selTrack.id, null) }
                    )
                    candidates.forEach { cand ->
                        StudioChip(
                            label = "↳ ${cand.name}",
                            selected = selTrack.parentTrackId == cand.id,
                            accent = ProcreateKeyframeGold,
                            testTag = "parent_link_${cand.id}",
                            onClick = { onSetParent(selTrack.id, cand.id) }
                        )
                    }
                }
            }

            SectionDivider()

            // 4. 1-Tap Auto-Stagger Cascading Entrances
            Text("1-Tap Auto-Stagger Tracks", color = ProcreateMotionPurple, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Offset visible tracks sequentially for instant cascading motion.", color = palette.textMuted, fontSize = 11.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5, 8).forEach { step ->
                    StudioChip(
                        label = "Stagger +${step}f",
                        selected = false,
                        accent = ProcreateMotionPurple,
                        testTag = "stagger_${step}f_btn",
                        onClick = { onStaggerTracks(step) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    selectedArgb: Long,
    onPick: (Long) -> Unit
) {
    val palette = LocalProcreatePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QuickColorSwatches.forEach { argb ->
            val isSel = argb == selectedArgb
            val isClear = argb == 0x00000000L
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (isClear) palette.elevated else Color(argb))
                    .border(
                        width = if (isSel) 2.5.dp else 1.dp,
                        color = if (isSel) ProcreateBlue else palette.hairline,
                        shape = CircleShape
                    )
                    .clickable { onPick(argb) },
                contentAlignment = Alignment.Center
            ) {
                if (isClear) {
                    Text("∅", color = palette.textSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun CompactSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color = ProcreateBlue,
    onChange: (Float) -> Unit
) {
    val palette = LocalProcreatePalette.current
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(label, color = palette.textSecondary, fontSize = 11.sp)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accent)
        )
    }
}

@Composable
private fun StudioChip(
    label: String,
    selected: Boolean,
    accent: Color,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    Text(
        text = label,
        color = if (selected) Color.White else palette.textPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent else palette.elevated)
            .border(1.dp, if (selected) accent else palette.hairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    )
}

@Composable
private fun SectionDivider() {
    val palette = LocalProcreatePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .background(palette.hairline)
            .heightIn(min = 1.dp)
    )
}
