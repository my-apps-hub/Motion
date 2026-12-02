package com.example.ui.studio.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ActionsTab
import com.example.domain.model.AdjustmentType
import com.example.domain.model.DrawingGuideConfig
import com.example.domain.model.DrawingGuideType
import com.example.domain.model.ExportFormat
import com.example.domain.model.StudioPrefs
import com.example.domain.model.SymmetryMode
import com.example.domain.model.TextOverlayDraft
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateBlue
import kotlin.math.roundToInt

/**
 * Actions (Wrench) 5-Tab Floating Popover:
 * Add | Canvas | Share | Video (Time-Lapse) | Prefs
 */
@Composable
fun ActionsWrenchPopover(
    uiState: DreamsUiState,
    timeLapseFrame: Bitmap?,
    onSelectTab: (ActionsTab) -> Unit,
    onInsertPhoto: () -> Unit,
    onOpenAddText: () -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onCopyCanvas: () -> Unit,
    onPaste: () -> Unit,
    onResizeCanvas: (Int, Int, String) -> Unit,
    onUpdateGuide: ((DrawingGuideConfig) -> DrawingGuideConfig) -> Unit,
    onToggleReference: () -> Unit,
    onLoadReferenceImage: () -> Unit,
    onFlipCanvas: (Boolean) -> Unit,
    onOpenExport: (ExportFormat) -> Unit,
    onToggleTimeLapseReplay: () -> Unit,
    onScrubTimeLapse: (Int) -> Unit,
    onUpdatePrefs: ((StudioPrefs) -> StudioPrefs) -> Unit,
    onOpenBackgroundStudio: () -> Unit,
    onOpenQuickGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current

    ProcreatePopoverHost(
        alignment = Alignment.TopStart,
        caretBiasFraction = 0.24f,
        maxWidth = 348.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("actions_wrench_popover")
        ) {
            // 5-Tab Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ActionsTab.entries.forEach { tab ->
                    val sel = tab == uiState.actionsTab
                    Text(
                        text = tab.label,
                        color = if (sel) Color.White else palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) ProcreateBlue else Color.Transparent)
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("actions_tab_${tab.name}")
                    )
                }
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (uiState.actionsTab) {
                    ActionsTab.ADD -> {
                        PopoverActionRow("Insert a Photo (New Layer + Transform)", onInsertPhoto, "action_insert_photo")
                        PopoverActionRow("Add Text (Editable + Rasterize)", onOpenAddText, "action_add_text")
                        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniActionButton("Cut", Modifier.weight(1f), onCut)
                            MiniActionButton("Copy", Modifier.weight(1f), onCopy)
                            MiniActionButton("Copy All", Modifier.weight(1f), onCopyCanvas)
                            MiniActionButton("Paste", Modifier.weight(1f), onPaste)
                        }
                    }

                    ActionsTab.CANVAS -> {
                        PopoverActionRow("Background Studio & Split Zones", onOpenBackgroundStudio, "action_bg_split_studio")
                        val guide = uiState.project.drawingGuide
                        PopoverToggleRow(
                            label = "Drawing Guide",
                            checked = guide.enabled,
                            onCheckedChange = { on -> onUpdateGuide { it.copy(enabled = on) } }
                        )
                        if (guide.enabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                DrawingGuideType.entries.filter { it != DrawingGuideType.NONE }.forEach { t ->
                                    val sel = guide.type == t
                                    Text(
                                        text = t.label,
                                        color = if (sel) Color.White else palette.textSecondary,
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (sel) ProcreateBlue else palette.elevated)
                                            .clickable {
                                                onUpdateGuide {
                                                    it.copy(
                                                        type = t,
                                                        assistedDrawing = if (t == DrawingGuideType.SYMMETRY) true else it.assistedDrawing
                                                    )
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            if (guide.type == DrawingGuideType.SYMMETRY) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    SymmetryMode.entries.forEach { sm ->
                                        val sel = guide.symmetryMode == sm
                                        Text(
                                            text = sm.label,
                                            color = if (sel) Color.White else palette.textSecondary,
                                            fontSize = 11.sp,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(if (sel) ProcreateBlue else palette.elevated)
                                                .clickable { onUpdateGuide { it.copy(symmetryMode = sm, assistedDrawing = true) } }
                                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                PopoverToggleRow(
                                    label = "Assisted Mirror",
                                    checked = guide.assistedDrawing,
                                    onCheckedChange = { on -> onUpdateGuide { it.copy(assistedDrawing = on) } }
                                )
                            }
                        }

                        PopoverToggleRow(
                            label = "Reference Companion Window",
                            checked = uiState.referenceWindow.isVisible,
                            onCheckedChange = { onToggleReference() }
                        )
                        if (uiState.referenceWindow.isVisible) {
                            PopoverActionRow("Import Reference Image...", onLoadReferenceImage, "action_ref_img")
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniActionButton("Flip Canvas H", Modifier.weight(1f)) { onFlipCanvas(true) }
                            MiniActionButton("Flip Canvas V", Modifier.weight(1f)) { onFlipCanvas(false) }
                        }

                        Text("Crop & Resize", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniActionButton("1080p", Modifier.weight(1f)) { onResizeCanvas(1280, 720, "1080p HD") }
                            MiniActionButton("Square", Modifier.weight(1f)) { onResizeCanvas(1024, 1024, "Square") }
                            MiniActionButton("9:16", Modifier.weight(1f)) { onResizeCanvas(720, 1280, "Vertical") }
                        }

                        // Canvas Info readout
                        val r = uiState.project.resolution
                        Text(
                            text = "Canvas Info: ${r.widthPx}×${r.heightPx}px · ${uiState.project.fps} FPS · ${uiState.project.durationFrames} Frames",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    }

                    ActionsTab.SHARE -> {
                        ExportFormat.entries.forEach { fmt ->
                            PopoverActionRow("Export ${fmt.label}", { onOpenExport(fmt) }, "share_${fmt.name}")
                        }
                    }

                    ActionsTab.VIDEO -> {
                        Text(
                            text = "Time-Lapse Recording (${uiState.timeLapseFrameCount} snapshots)",
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            if (timeLapseFrame != null && !timeLapseFrame.isRecycled) {
                                Image(
                                    bitmap = timeLapseFrame.asImageBitmap(),
                                    contentDescription = "Time-Lapse Preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.matchParentSize()
                                )
                            } else {
                                Text("Draw to capture Time-Lapse", color = palette.textSecondary, fontSize = 12.sp)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(ProcreateBlue)
                                    .clickable(onClick = onToggleTimeLapseReplay),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (uiState.isTimeLapsePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Replay Time-Lapse",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Slider(
                                value = uiState.timeLapseReplayIndex.toFloat(),
                                onValueChange = { onScrubTimeLapse(it.roundToInt()) },
                                valueRange = 0f..(uiState.timeLapseFrameCount - 1).coerceAtLeast(1).toFloat(),
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        PopoverActionRow("Export Time-Lapse Video (MP4)", { onOpenExport(ExportFormat.TIMELAPSE_MP4) }, "export_timelapse_btn")
                    }

                    ActionsTab.PREFS -> {
                        val p = uiState.prefs
                        PopoverActionRow("Beginner Quick Guide (4 Interactive Tips)", onOpenQuickGuide, "action_quick_guide")
                        PopoverToggleRow("Light Interface", p.lightInterface) { on -> onUpdatePrefs { it.copy(lightInterface = on) } }
                        PopoverToggleRow("Right-hand Interface", p.rightHandInterface) { on -> onUpdatePrefs { it.copy(rightHandInterface = on) } }
                        PopoverToggleRow("Brush Cursor", p.brushCursor) { on -> onUpdatePrefs { it.copy(brushCursor = on) } }
                        PopoverToggleRow("Pen Only (Palm Rejection)", p.penOnly) { on -> onUpdatePrefs { it.copy(penOnly = on) } }
                    }
                }
            }
        }
    }
}

@Composable
fun AdjustmentsMenuPopover(
    onSelectAdjustment: (AdjustmentType) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    ProcreatePopoverHost(
        alignment = Alignment.TopStart,
        caretBiasFraction = 0.36f,
        maxWidth = 248.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .testTag("adjustments_menu_popover"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Adjustments",
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
            AdjustmentType.entries.forEach { adj ->
                PopoverActionRow(adj.label, { onSelectAdjustment(adj) }, "adj_${adj.name}")
            }
        }
    }
}

@Composable
fun QuickModifyPopover(
    streamline: Float,
    colorDropThreshold: Float,
    onStreamlineChange: (Float) -> Unit,
    onThresholdChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    ProcreatePopoverHost(
        alignment = Alignment.CenterStart,
        caretBiasFraction = 0.2f,
        maxWidth = 280.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Quick Modify", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("StreamLine Stabilization: ${(streamline * 100).roundToInt()}%", color = palette.textSecondary, fontSize = 12.sp)
            Slider(
                value = streamline,
                onValueChange = onStreamlineChange,
                valueRange = 0f..0.92f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue)
            )
            Text("ColorDrop Threshold: ${(colorDropThreshold * 100).roundToInt()}%", color = palette.textSecondary, fontSize = 12.sp)
            Slider(
                value = colorDropThreshold,
                onValueChange = onThresholdChange,
                valueRange = 0.02f..0.95f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue)
            )
            Text("Tip: Hold Modify or Canvas to launch Eyedropper Loupe", color = palette.textMuted, fontSize = 10.sp)
        }
    }
}

@Composable
fun AddTextPopover(
    draft: TextOverlayDraft,
    onUpdateDraft: ((TextOverlayDraft) -> TextOverlayDraft) -> Unit,
    onAddLiveText: () -> Unit,
    onRasterize: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    ProcreatePopoverHost(
        alignment = Alignment.TopCenter,
        caretBiasFraction = 0.5f,
        maxWidth = 320.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Add Text Layer", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = draft.text,
                onValueChange = { txt -> onUpdateDraft { it.copy(text = txt) } },
                label = { Text("Text") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Font Size: ${draft.fontSizeSp.roundToInt()} pt", color = palette.textSecondary, fontSize = 12.sp)
            Slider(
                value = draft.fontSizeSp,
                onValueChange = { sz -> onUpdateDraft { it.copy(fontSizeSp = sz) } },
                valueRange = 20f..140f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Left", "Center", "Right").forEachIndexed { idx, lbl ->
                    val sel = draft.alignment == idx
                    Text(
                        text = lbl,
                        color = if (sel) Color.White else palette.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) ProcreateBlue else palette.elevated)
                            .clickable { onUpdateDraft { it.copy(alignment = idx) } }
                            .padding(vertical = 7.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Button(
                onClick = onAddLiveText,
                colors = ButtonDefaults.buttonColors(containerColor = ProcreateBlue),
                modifier = Modifier.fillMaxWidth().testTag("add_live_kinetic_text_btn")
            ) {
                Text("Add Live Kinetic Text", color = Color.White)
            }
            Button(
                onClick = onRasterize,
                colors = ButtonDefaults.buttonColors(containerColor = palette.elevated),
                modifier = Modifier.fillMaxWidth().testTag("rasterize_text_btn")
            ) {
                Text("Rasterize to Paint Layer", color = palette.textPrimary)
            }
        }
    }
}

@Composable
private fun PopoverActionRow(label: String, onClick: () -> Unit, testTag: String) {
    val palette = LocalProcreatePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(palette.elevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        Text(text = label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MiniActionButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalProcreatePalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.elevated)
            .border(1.dp, palette.hairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun PopoverToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalProcreatePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(palette.elevated)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = palette.textPrimary, fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ProcreateBlue)
        )
    }
}
