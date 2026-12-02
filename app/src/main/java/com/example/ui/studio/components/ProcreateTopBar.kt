package com.example.ui.studio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.hypot
import com.example.R
import com.example.domain.model.ActivePopover
import com.example.domain.model.PrimaryTool
import com.example.domain.model.SecondaryMode
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateBlue

/**
 * 1:1 Procreate / Procreate Pocket iOS Top Toolbar.
 * Exact Left Order:  Gallery | Actions (Wrench) | Adjustments (Wand) | Selection (S-Ribbon) | Transform (Arrow)
 * Exact Right Order: Brush | Smudge (Finger) | Eraser | Layers | Color Swatch (tap=Colors, drag=ColorDrop)
 * Strictly single-row on phones (<420dp) with zero wrapping.
 */
@Composable
fun ProcreateTopBar(
    uiState: DreamsUiState,
    onOpenGallery: () -> Unit,
    onToggleActions: () -> Unit,
    onToggleAdjustments: () -> Unit,
    onToggleSelection: () -> Unit,
    onToggleTransform: () -> Unit,
    onSelectBrush: () -> Unit,
    onSelectSmudge: () -> Unit,
    onSelectEraser: () -> Unit,
    onToggleLayers: () -> Unit,
    onToggleColor: () -> Unit,
    onColorDropDragStart: (Offset) -> Unit,
    onColorDropDragMove: (Offset) -> Unit,
    onColorDropDragEnd: (Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.barBg)
            .statusBarsPadding()
            .testTag("procreate_top_bar")
    ) {
        val isCompactPhone = maxWidth < 420.dp
        val iconSlotSize: Dp = if (isCompactPhone) 32.dp else 40.dp
        val iconSize: Dp = if (isCompactPhone) 18.dp else 21.dp
        val swatchSize: Dp = if (isCompactPhone) 24.dp else 28.dp
        val horizontalPad: Dp = if (isCompactPhone) 6.dp else 14.dp
        val itemGap: Dp = if (isCompactPhone) 1.dp else 4.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = horizontalPad),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // LEFT CLUSTER: Gallery | Actions | Adjustments | Selection | Transform
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(itemGap)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenGallery)
                            .padding(horizontal = if (isCompactPhone) 5.dp else 8.dp, vertical = 6.dp)
                            .testTag("nav_gallery_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.nav_gallery),
                            color = if (uiState.activePopover == ActivePopover.GALLERY) ProcreateBlue else palette.textPrimary,
                            fontSize = if (isCompactPhone) 13.sp else 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }

                    TopBarIconButton(
                        icon = Icons.Rounded.Build,
                        contentDescription = stringResource(R.string.tool_actions),
                        isActive = uiState.activePopover == ActivePopover.ACTIONS,
                        slotSize = iconSlotSize,
                        iconSize = iconSize,
                        testTag = "tool_actions_button",
                        onClick = onToggleActions
                    )

                    TopBarIconButton(
                        icon = Icons.Rounded.AutoFixHigh,
                        contentDescription = stringResource(R.string.tool_adjustments),
                        isActive = uiState.activePopover == ActivePopover.ADJUSTMENTS ||
                            uiState.secondaryMode == SecondaryMode.ADJUSTMENT ||
                            uiState.secondaryMode == SecondaryMode.LIQUIFY,
                        slotSize = iconSlotSize,
                        iconSize = iconSize,
                        testTag = "tool_adjustments_button",
                        onClick = onToggleAdjustments
                    )

                    TopBarIconButton(
                        icon = Icons.Rounded.Gesture,
                        contentDescription = stringResource(R.string.tool_selection),
                        isActive = uiState.secondaryMode == SecondaryMode.SELECTION || uiState.selectionSession?.hasMask == true,
                        slotSize = iconSlotSize,
                        iconSize = iconSize,
                        testTag = "tool_selection_button",
                        onClick = onToggleSelection
                    )

                    TopBarIconButton(
                        icon = Icons.Rounded.NearMe,
                        contentDescription = stringResource(R.string.tool_transform),
                        isActive = uiState.secondaryMode == SecondaryMode.TRANSFORM,
                        slotSize = iconSlotSize,
                        iconSize = iconSize,
                        testTag = "tool_transform_button",
                        onClick = onToggleTransform
                    )
                }

                // RIGHT CLUSTER: Brush | Smudge | Eraser | Layers | Color Swatch (Drag for ColorDrop)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(itemGap)
                ) {
                    TopBarIconButton(
                        icon = Icons.Rounded.Brush,
                        contentDescription = stringResource(R.string.tool_brush),
                        isActive = (uiState.primaryTool == PrimaryTool.BRUSH && uiState.secondaryMode == SecondaryMode.NONE) ||
                            uiState.activePopover == ActivePopover.BRUSHES,
                        slotSize = iconSlotSize,
                        iconSize = iconSize,
                        testTag = "tool_brush_button",
                        onClick = onSelectBrush
                    )

                    TopBarIconButton(
                        icon = Icons.Rounded.TouchApp,
                        contentDescription = stringResource(R.string.tool_smudge),
                        isActive = uiState.primaryTool == PrimaryTool.SMUDGE && uiState.secondaryMode == SecondaryMode.NONE,
                        slotSize = iconSlotSize,
                        iconSize = iconSize,
                        testTag = "tool_smudge_button",
                        onClick = onSelectSmudge
                    )

                    TopBarIconButton(
                        icon = Icons.Rounded.CleaningServices,
                        contentDescription = stringResource(R.string.tool_eraser),
                        isActive = uiState.primaryTool == PrimaryTool.ERASER && uiState.secondaryMode == SecondaryMode.NONE,
                        slotSize = iconSlotSize,
                        iconSize = iconSize,
                        testTag = "tool_eraser_button",
                        onClick = onSelectEraser
                    )

                    TopBarIconButton(
                        icon = Icons.Rounded.Layers,
                        contentDescription = stringResource(R.string.tool_layers),
                        isActive = uiState.activePopover == ActivePopover.LAYERS,
                        slotSize = iconSlotSize,
                        iconSize = iconSize,
                        testTag = "tool_layers_button",
                        onClick = onToggleLayers
                    )

                    Spacer(Modifier.width(if (isCompactPhone) 2.dp else 4.dp))

                    // Circular Color Swatch: Tap for Colors Popover, Silky Stylus/Finger Drag onto Canvas for ColorDrop!
                    var swatchRootPos by remember { mutableStateOf(Offset.Zero) }
                    val dragThresholdPx = with(LocalDensity.current) { 10.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .size(iconSlotSize)
                            .onGloballyPositioned { coords ->
                                swatchRootPos = coords.positionInRoot()
                            }
                            .clip(CircleShape)
                            .pointerInput(dragThresholdPx) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val startLocal = down.position
                                    var dragging = false
                                    var lastRootPt = swatchRootPos + startLocal
                                    down.consume()

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        val currentRootPt = swatchRootPos + change.position
                                        lastRootPt = currentRootPt

                                        if (!change.pressed) {
                                            change.consume()
                                            if (dragging) {
                                                onColorDropDragEnd(currentRootPt)
                                            } else {
                                                onToggleColor()
                                            }
                                            break
                                        }

                                        val dist = hypot(
                                            change.position.x - startLocal.x,
                                            change.position.y - startLocal.y
                                        )
                                        if (!dragging && dist >= dragThresholdPx) {
                                            dragging = true
                                            onColorDropDragStart(currentRootPt)
                                        } else if (dragging) {
                                            onColorDropDragMove(currentRootPt)
                                        }
                                        change.consume()
                                    }
                                }
                            }
                            .testTag("tool_color_swatch"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(swatchSize)
                                .clip(CircleShape)
                                .background(Color(uiState.activeColorArgb))
                                .border(
                                    width = if (uiState.activePopover == ActivePopover.COLOR || uiState.colorDrop.isDragging) 2.5.dp else 1.8.dp,
                                    color = if (uiState.activePopover == ActivePopover.COLOR || uiState.colorDrop.isDragging) ProcreateBlue else Color.White.copy(alpha = 0.85f),
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }

            // 1px Hairline divider matching iOS frosted obsidian bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.hairline)
            )
        }
    }
}

@Composable
private fun TopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    slotSize: Dp,
    iconSize: Dp,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    Box(
        modifier = Modifier
            .size(slotSize)
            .clip(RoundedCornerShape(9.dp))
            .background(if (isActive) ProcreateBlue.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) ProcreateBlue else palette.textPrimary,
            modifier = Modifier.size(iconSize)
        )
    }
}
