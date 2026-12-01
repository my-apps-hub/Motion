package com.example.ui.studio.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.domain.model.BrushSetId
import com.example.domain.model.StudioBrush
import com.example.engine.bitmap.BrushRenderEngine
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateBlue
import kotlin.math.roundToInt

/**
 * 2-Column Procreate Brush Library Popover:
 * - Left Column: 7 authentic Brush Sets (Sketching, Inking, Drawing, Painting, Airbrushing, Calligraphy, Textures)
 * - Right Column: Procedural brushes with real rendered curved stroke preview thumbnails
 * - Tapping the currently selected brush toggles inline Brush Studio sliders (Spacing, StreamLine, Jitter, Taper, Grain)
 */
@Composable
fun BrushLibraryPopover(
    uiState: DreamsUiState,
    onSelectSet: (BrushSetId) -> Unit,
    onSelectBrush: (String) -> Unit,
    onUpdateActiveBrush: ((StudioBrush) -> StudioBrush) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    var showBrushStudio by remember { mutableStateOf(false) }

    val visibleBrushes = remember(uiState.brushes, uiState.selectedBrushSet) {
        uiState.brushes.filter { it.setId == uiState.selectedBrushSet }
    }

    val previewCache = remember { mutableMapOf<String, Bitmap>() }
    val previewInkColor = if (palette.isLight) android.graphics.Color.BLACK else android.graphics.Color.WHITE

    ProcreatePopoverHost(
        alignment = Alignment.TopEnd,
        caretBiasFraction = 0.62f,
        maxWidth = 372.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 430.dp)
                .testTag("brush_library_popover")
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (showBrushStudio) "Brush Studio · ${uiState.activeBrush.name}" else "Brush Library",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (showBrushStudio) "Done" else "Studio",
                    color = ProcreateBlue,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showBrushStudio = !showBrushStudio }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("toggle_brush_studio_button")
                )
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

            if (showBrushStudio) {
                val b = uiState.activeBrush
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val liveThumb = remember(b.spacing, b.streamline, b.jitter, b.taper, b.grain, b.hardness, palette.isLight) {
                        BrushRenderEngine.generateBrushPreviewBitmap(b, width = 320, height = 64, inkColor = previewInkColor)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.elevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = liveThumb.asImageBitmap(),
                            contentDescription = b.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(54.dp)
                        )
                    }

                    BrushStudioSliderRow("StreamLine", b.streamline, 0f..0.95f) { v -> onUpdateActiveBrush { it.copy(streamline = v) } }
                    BrushStudioSliderRow("Spacing", b.spacing, 0.02f..0.55f) { v -> onUpdateActiveBrush { it.copy(spacing = v) } }
                    BrushStudioSliderRow("Jitter", b.jitter, 0f..0.85f) { v -> onUpdateActiveBrush { it.copy(jitter = v) } }
                    BrushStudioSliderRow("Taper", b.taper, 0f..1f) { v -> onUpdateActiveBrush { it.copy(taper = v) } }
                    BrushStudioSliderRow("Grain", b.grain, 0f..1f) { v -> onUpdateActiveBrush { it.copy(grain = v) } }
                }
            } else {
                // 2-Column Layout: Left = 7 Brush Sets, Right = Procedural Brushes with real stroke thumbnails
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    // Left Set List
                    LazyColumn(
                        modifier = Modifier
                            .width(114.dp)
                            .fillMaxHeight()
                            .background(palette.elevated.copy(alpha = 0.55f))
                            .padding(vertical = 6.dp)
                    ) {
                        items(BrushSetId.entries) { set ->
                            val selected = set == uiState.selectedBrushSet
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) ProcreateBlue else Color.Transparent)
                                    .clickable { onSelectSet(set) }
                                    .padding(horizontal = 8.dp, vertical = 9.dp)
                                    .testTag("brush_set_${set.name}")
                            ) {
                                Text(
                                    text = set.displayName,
                                    color = if (selected) Color.White else palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Box(Modifier.width(1.dp).fillMaxHeight().background(palette.hairline))

                    // Right Brush List with real rendered curved stroke preview thumbnails
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(visibleBrushes, key = { it.id }) { brush ->
                            val isSelected = brush.id == uiState.activeBrushId
                            val cacheKey = "${brush.id}_${palette.isLight}_${brush.grain}_${brush.jitter}"
                            val previewBmp = previewCache.getOrPut(cacheKey) {
                                BrushRenderEngine.generateBrushPreviewBitmap(brush, width = 260, height = 52, inkColor = previewInkColor)
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) ProcreateBlue.copy(alpha = 0.20f) else palette.elevated)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) ProcreateBlue else palette.hairline,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        if (isSelected) {
                                            showBrushStudio = true
                                        } else {
                                            onSelectBrush(brush.id)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("brush_item_${brush.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = brush.name,
                                        color = if (isSelected) ProcreateBlue else palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (isSelected) {
                                        Text(text = "Tap to Edit", color = ProcreateBlue, fontSize = 10.sp)
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Image(
                                    bitmap = previewBmp.asImageBitmap(),
                                    contentDescription = brush.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrushStudioSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val palette = LocalProcreatePalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, color = palette.textSecondary, fontSize = 12.sp)
            Text(text = "${(value * 100f).roundToInt()}%", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue, inactiveTrackColor = palette.highest),
            modifier = Modifier.height(26.dp)
        )
    }
}
