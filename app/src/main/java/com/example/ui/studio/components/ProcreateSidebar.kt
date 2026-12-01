package com.example.ui.studio.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateBlue
import kotlin.math.roundToInt

/**
 * Authentic Procreate Floating Sidebar Pill:
 * - Top vertical Brush Size slider + live % tooltip + memory notch markers + live canvas circle preview callback
 * - Middle square Modify button (tap: quick StreamLine/ColorDrop threshold; long-press: Eyedropper Loupe)
 * - Bottom vertical Brush Opacity slider
 * - Rounded Undo / Redo pill directly below
 * Automatically mirrors to the right edge when Right-hand Interface is toggled in Prefs.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProcreateSidebar(
    uiState: DreamsUiState,
    onSizeChange: (Float) -> Unit,
    onSizeDragStateChange: (Boolean) -> Unit,
    onSaveSizeNotch: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onTapModify: () -> Unit,
    onHoldModifyEyedropper: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    var draggingSize by remember { mutableStateOf(false) }
    var draggingOpacity by remember { mutableStateOf(false) }
    val isRightHand = uiState.prefs.rightHandInterface

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isRightHand && (draggingSize || draggingOpacity)) {
            LivePercentTooltip(
                label = if (draggingSize) "Size" else "Opacity",
                percent = if (draggingSize) (uiState.brushSizeFraction * 100f).roundToInt() else (uiState.brushOpacity * 100f).roundToInt()
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Main Frosted Slider Pill
            Column(
                modifier = Modifier
                    .width(42.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.barBg)
                    .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top Vertical Brush Size Slider
                VerticalProcreateSlider(
                    value = uiState.brushSizeFraction,
                    notches = uiState.sizeMemoryNotches,
                    accentColor = ProcreateBlue,
                    onValueChange = onSizeChange,
                    onDraggingChange = { isDragging ->
                        draggingSize = isDragging
                        onSizeDragStateChange(isDragging)
                    },
                    onDoubleTapNotch = onSaveSizeNotch,
                    modifier = Modifier
                        .width(34.dp)
                        .height(112.dp)
                        .testTag("sidebar_brush_size_slider")
                )

                // Middle Square Modify Button (Tap = Quick Modify Popover, Hold = Eyedropper)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.elevated)
                        .border(1.2.dp, palette.textSecondary.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                        .combinedClickable(
                            onClick = onTapModify,
                            onLongClick = onHoldModifyEyedropper
                        )
                        .testTag("sidebar_modify_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .border(1.5.dp, palette.textPrimary, RoundedCornerShape(3.dp))
                    )
                }

                // Bottom Vertical Brush Opacity Slider
                VerticalProcreateSlider(
                    value = uiState.brushOpacity,
                    notches = uiState.opacityMemoryNotches,
                    accentColor = palette.textPrimary,
                    onValueChange = onOpacityChange,
                    onDraggingChange = { draggingOpacity = it },
                    onDoubleTapNotch = {},
                    modifier = Modifier
                        .width(34.dp)
                        .height(104.dp)
                        .testTag("sidebar_brush_opacity_slider")
                )
            }

            // Rounded Undo / Redo Pill Directly Below
            Column(
                modifier = Modifier
                    .width(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.barBg)
                    .border(1.dp, palette.hairline, RoundedCornerShape(14.dp))
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(enabled = uiState.canUndo, onClick = onUndo)
                        .testTag("sidebar_undo_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.sidebar_undo),
                        tint = if (uiState.canUndo) palette.textPrimary else palette.textMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .width(22.dp)
                        .height(1.dp)
                        .background(palette.hairline)
                )

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(enabled = uiState.canRedo, onClick = onRedo)
                        .testTag("sidebar_redo_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = stringResource(R.string.sidebar_redo),
                        tint = if (uiState.canRedo) palette.textPrimary else palette.textMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (!isRightHand && (draggingSize || draggingOpacity)) {
            LivePercentTooltip(
                label = if (draggingSize) "Size" else "Opacity",
                percent = if (draggingSize) (uiState.brushSizeFraction * 100f).roundToInt() else (uiState.brushOpacity * 100f).roundToInt()
            )
        }
    }
}

@Composable
private fun LivePercentTooltip(label: String, percent: Int) {
    val palette = LocalProcreatePalette.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.barBg)
            .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        Text(text = "$percent%", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerticalProcreateSlider(
    value: Float,
    notches: List<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onDoubleTapNotch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current

    Canvas(
        modifier = modifier
            .combinedClickable(
                onClick = {},
                onDoubleClick = onDoubleTapNotch
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        onDraggingChange(true)
                        val v = (1f - offset.y / size.height.coerceAtLeast(1)).coerceIn(0.01f, 1f)
                        onValueChange(v)
                    },
                    onDragEnd = { onDraggingChange(false) },
                    onDragCancel = { onDraggingChange(false) },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val v = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0.01f, 1f)
                        onValueChange(v)
                    }
                )
            }
    ) {
        val trackWidth = 6.dp.toPx()
        val cx = size.width * 0.5f
        val topPad = 8.dp.toPx()
        val bottomPad = 8.dp.toPx()
        val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val thumbY = topPad + (1f - value.coerceIn(0f, 1f)) * usableH

        // Background track
        drawRoundRect(
            color = palette.highest,
            topLeft = Offset(cx - trackWidth * 0.5f, topPad),
            size = Size(trackWidth, usableH),
            cornerRadius = CornerRadius(trackWidth, trackWidth)
        )

        // Active fill from bottom
        drawRoundRect(
            color = accentColor.copy(alpha = 0.85f),
            topLeft = Offset(cx - trackWidth * 0.5f, thumbY),
            size = Size(trackWidth, (topPad + usableH - thumbY).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(trackWidth, trackWidth)
        )

        // Memory notch ticks
        for (notch in notches) {
            val ny = topPad + (1f - notch.coerceIn(0f, 1f)) * usableH
            drawLine(
                color = Color.White.copy(alpha = 0.65f),
                start = Offset(cx - 7.dp.toPx(), ny),
                end = Offset(cx - 3.dp.toPx(), ny),
                strokeWidth = 1.4.dp.toPx()
            )
        }

        // Thumb capsule
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(cx - 9.dp.toPx(), thumbY - 3.dp.toPx()),
            size = Size(18.dp.toPx(), 6.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
    }
}
