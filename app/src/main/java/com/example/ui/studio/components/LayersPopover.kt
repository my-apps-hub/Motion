package com.example.ui.studio.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.example.domain.model.BackgroundMode
import com.example.domain.model.StudioBlendMode
import com.example.engine.bitmap.BitmapLayerStore
import com.example.engine.bitmap.SplitCanvasEngine
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateBlue
import com.example.ui.theme.ProcreatePerformRed
import kotlin.math.roundToInt

/**
 * Procreate Layers Popover with live mini-thumbnails, visibility toggle, opacity slider,
 * Alpha Lock, Clipping Mask, Merge Down, Duplicate, Clear, Delete, and 6 Blend Modes.
 */
@Composable
fun LayersPopover(
    uiState: DreamsUiState,
    bitmapStore: BitmapLayerStore,
    onAddLayer: () -> Unit,
    onSelectLayer: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleAlphaLock: (String) -> Unit,
    onToggleClippingMask: (String) -> Unit,
    onSetOpacity: (String, Float) -> Unit,
    onSetBlendMode: (String, StudioBlendMode) -> Unit,
    onMergeDown: (String) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onClearLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onOpenBackgroundStudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val activeFrame = uiState.activeFrame
    val layersTopDown = activeFrame?.layers?.reversed() ?: emptyList()
    val selectedLayer = uiState.activeLayer

    val supportedBlendModes = remember {
        listOf(
            StudioBlendMode.NORMAL,
            StudioBlendMode.MULTIPLY,
            StudioBlendMode.SCREEN,
            StudioBlendMode.OVERLAY,
            StudioBlendMode.ADD,
            StudioBlendMode.COLOR_BURN
        )
    }

    ProcreatePopoverHost(
        alignment = Alignment.TopEnd,
        caretBiasFraction = 0.80f,
        maxWidth = 330.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .testTag("layers_popover")
        ) {
            // Header + Add Layer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Layers (${layersTopDown.size})",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ProcreateBlue.copy(alpha = 0.18f))
                        .clickable(onClick = onAddLayer)
                        .testTag("add_layer_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Layer", tint = ProcreateBlue, modifier = Modifier.size(19.dp))
                }
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

            // Layer Stack List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(layersTopDown, key = { it.id }) { layer ->
                    val isSelected = layer.id == selectedLayer?.id
                    val thumb = remember(uiState.renderRevision, activeFrame?.id, layer.id) {
                        activeFrame?.let { bitmapStore.generateLayerThumbnail(it.id, layer.id, thumbSize = 72) }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) ProcreateBlue.copy(alpha = 0.22f) else palette.elevated)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) ProcreateBlue else palette.hairline,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectLayer(layer.id) }
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                            .testTag("layer_row_${layer.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (layer.isClippingMask) {
                            Icon(
                                imageVector = Icons.Rounded.SubdirectoryArrowRight,
                                contentDescription = "Clipping Mask",
                                tint = ProcreateBlue,
                                modifier = Modifier.size(14.dp).padding(end = 2.dp)
                            )
                        }

                        // Live Mini Thumbnail
                        Box(
                            modifier = Modifier
                                .size(44.dp, 32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF2B2D36))
                                .border(1.dp, palette.hairline, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = layer.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                        }

                        Spacer(Modifier.width(9.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = layer.name,
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (layer.alphaLock) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "Alpha Lock", tint = ProcreateBlue, modifier = Modifier.size(12.dp))
                                }
                            }
                            Text(
                                text = "${layer.blendMode.displayName} · ${(layer.opacity * 100f).roundToInt()}%",
                                color = palette.textSecondary,
                                fontSize = 10.sp
                            )
                        }

                        Icon(
                            imageVector = if (layer.isVisible) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = "Toggle layer visibility",
                            tint = if (layer.isVisible) ProcreateBlue else palette.textMuted,
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { onToggleVisibility(layer.id) }
                                .testTag("layer_vis_${layer.id}")
                        )
                    }
                }

                // Dedicated Background Studio & Smart Split Row (Procreate authentic bottom background row)
                item(key = "background_studio_row") {
                    val bg = uiState.project.backgroundStyle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.elevated)
                            .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenBackgroundStudio)
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                            .testTag("layers_background_studio_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Live Solid / Gradient / Split preview swatch
                        Box(
                            modifier = Modifier
                                .size(44.dp, 32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, palette.hairline, RoundedCornerShape(6.dp))
                        ) {
                            when (bg.mode) {
                                BackgroundMode.SOLID -> Box(
                                    Modifier.matchParentSize().background(Color(bg.solidColorArgb))
                                )
                                BackgroundMode.LINEAR_GRADIENT -> Box(
                                    Modifier.matchParentSize().background(
                                        Brush.linearGradient(bg.gradientColors.map { Color(it) })
                                    )
                                )
                                BackgroundMode.RADIAL_GRADIENT -> Box(
                                    Modifier.matchParentSize().background(
                                        Brush.radialGradient(bg.gradientColors.map { Color(it) })
                                    )
                                )
                                BackgroundMode.SPLIT_ZONES -> Canvas(Modifier.matchParentSize()) {
                                    drawRect(Color(bg.solidColorArgb))
                                    val zones = SplitCanvasEngine.computeSplitZones(bg.splitConfig.lines, size.width, size.height)
                                    zones.forEach { z ->
                                        val c = bg.splitConfig.zoneColors[z.zoneKey] ?: return@forEach
                                        val path = androidx.compose.ui.graphics.Path().apply {
                                            moveTo(z.vertices[0].x, z.vertices[0].y)
                                            for (i in 1 until z.vertices.size) lineTo(z.vertices[i].x, z.vertices[i].y)
                                            close()
                                        }
                                        drawPath(path, Color(c))
                                    }
                                    if (bg.splitConfig.showDividers) {
                                        bg.splitConfig.lines.forEach { l ->
                                            val seg = SplitCanvasEngine.clipInfiniteLineToCanvas(l, size.width, size.height)
                                            if (seg != null) {
                                                drawLine(Color(bg.splitConfig.dividerColorArgb), Offset(seg.first.x, seg.first.y), Offset(seg.second.x, seg.second.y), 1.5.dp.toPx())
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.width(9.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Background Studio",
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when (bg.mode) {
                                    BackgroundMode.SOLID -> "Solid Color · Tap to change"
                                    BackgroundMode.LINEAR_GRADIENT -> "Linear Gradient (${bg.gradientColors.size} stops)"
                                    BackgroundMode.RADIAL_GRADIENT -> "Radial Gradient (${bg.gradientColors.size} stops)"
                                    BackgroundMode.SPLIT_ZONES -> "Split Zones (${bg.splitConfig.lines.size} lines)"
                                },
                                color = palette.textSecondary,
                                fontSize = 10.sp
                            )
                        }

                        Text(
                            text = "Split / BG",
                            color = ProcreateBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(ProcreateBlue.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Selected Layer Inspector (Opacity, Blend Modes, Alpha Lock, Clipping Mask, Merge/Dup/Clear/Delete)
            if (selectedLayer != null) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Opacity", color = palette.textSecondary, fontSize = 11.sp)
                        Slider(
                            value = selectedLayer.opacity,
                            onValueChange = { onSetOpacity(selectedLayer.id, it) },
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue, inactiveTrackColor = palette.highest),
                            modifier = Modifier.weight(1f).height(24.dp)
                        )
                        Text("${(selectedLayer.opacity * 100f).roundToInt()}%", color = palette.textPrimary, fontSize = 11.sp)
                    }

                    // Blend Modes
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        supportedBlendModes.forEach { bm ->
                            val sel = bm == selectedLayer.blendMode
                            Text(
                                text = bm.displayName,
                                color = if (sel) Color.White else palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) ProcreateBlue else palette.elevated)
                                    .clickable { onSetBlendMode(selectedLayer.id, bm) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Layer Action Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LayerActionChip("Alpha Lock", selectedLayer.alphaLock) { onToggleAlphaLock(selectedLayer.id) }
                        LayerActionChip("Clipping", selectedLayer.isClippingMask) { onToggleClippingMask(selectedLayer.id) }
                        LayerActionChip("Merge Down", false) { onMergeDown(selectedLayer.id) }
                        LayerActionChip("Duplicate", false) { onDuplicateLayer(selectedLayer.id) }
                        LayerActionChip("Clear", false) { onClearLayer(selectedLayer.id) }
                        LayerActionChip("Delete", false, destructive = true) { onDeleteLayer(selectedLayer.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerActionChip(
    label: String,
    active: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val bg = when {
        active -> ProcreateBlue
        destructive -> ProcreatePerformRed.copy(alpha = 0.16f)
        else -> palette.elevated
    }
    val fg = when {
        active -> Color.White
        destructive -> ProcreatePerformRed
        else -> palette.textPrimary
    }
    Text(
        text = label,
        color = fg,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    )
}
