package com.example.ui.studio.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AdjustmentSession
import com.example.domain.model.AdjustmentType
import com.example.domain.model.LiquifyTool
import com.example.domain.model.ReferenceWindowState
import com.example.domain.model.SelectionSession
import com.example.domain.model.SelectionShape
import com.example.domain.model.TransformMode
import com.example.domain.model.TransformSession
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateBlue
import com.example.ui.theme.ProcreatePerformRed
import kotlin.math.roundToInt

/**
 * Floating bottom frosted toolbar when Selection (S-Ribbon) is active.
 */
@Composable
fun SelectionToolBar(
    session: SelectionSession,
    onSelectShape: (SelectionShape) -> Unit,
    onToleranceChange: (Float) -> Unit,
    onInvert: () -> Unit,
    onFeather: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onDeselect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.barBg)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
            .padding(10.dp)
            .testTag("selection_bottom_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SelectionShape.entries.forEach { shape ->
                BottomBarPill(shape.label, session.shape == shape, onClick = { onSelectShape(shape) })
            }
            BottomBarPill("Invert", session.isInverted, onInvert)
            BottomBarPill("Feather", session.featherPx > 0f, onFeather)
            BottomBarPill("Copy", false, onCopy)
            BottomBarPill("Paste", false, onPaste)
            BottomBarPill("Clear", false, onClear)
            BottomBarPill("Done", false, onDeselect, highlight = true)
        }
        if (session.shape == SelectionShape.AUTOMATIC) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tolerance ${(session.tolerance * 100).roundToInt()}%", color = palette.textSecondary, fontSize = 11.sp)
                Slider(
                    value = session.tolerance,
                    onValueChange = onToleranceChange,
                    valueRange = 0.05f..0.85f,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue),
                    modifier = Modifier.weight(1f).height(24.dp)
                )
            }
        }
    }
}

/**
 * Floating bottom frosted toolbar when Transform (Arrow) is active.
 */
@Composable
fun TransformToolBar(
    session: TransformSession,
    onSelectMode: (TransformMode) -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onRotate45: () -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.barBg)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
            .padding(10.dp)
            .testTag("transform_bottom_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TransformMode.entries.forEach { mode ->
                BottomBarPill(mode.label, session.mode == mode, onClick = { onSelectMode(mode) })
            }
            BottomBarPill("Flip H", session.flipH, onFlipH)
            BottomBarPill("Flip V", session.flipV, onFlipV)
            BottomBarPill("Rot 45°", false, onRotate45)
            BottomBarPill("Cancel", false, onCancel, destructive = true)
            BottomBarPill("Apply", true, onApply)
        }
    }
}

/**
 * Floating bottom live-preview toolbar for Adjustments (HSB, Color Balance, Curves,
 * Gaussian Blur, Motion Blur, Chromatic Aberration) and Liquify.
 */
@Composable
fun AdjustmentAndLiquifyBar(
    session: AdjustmentSession,
    onUpdate: ((AdjustmentSession) -> AdjustmentSession) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.barBg)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
            .padding(12.dp)
            .testTag("adjustment_bottom_bar"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(session.type.label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BottomBarPill("Cancel", false, onCancel, destructive = true)
                BottomBarPill("Apply", true, onApply)
            }
        }

        when (session.type) {
            AdjustmentType.HSB -> {
                AdjSlider("Hue", session.hueShift, -180f..180f) { v -> onUpdate { it.copy(hueShift = v) } }
                AdjSlider("Saturation", session.saturation, 0f..2f) { v -> onUpdate { it.copy(saturation = v) } }
                AdjSlider("Brightness", session.brightness, 0.2f..2f) { v -> onUpdate { it.copy(brightness = v) } }
            }
            AdjustmentType.COLOR_BALANCE -> {
                AdjSlider("Red / Cyan", session.redBalance, -1f..1f) { v -> onUpdate { it.copy(redBalance = v) } }
                AdjSlider("Green / Mag", session.greenBalance, -1f..1f) { v -> onUpdate { it.copy(greenBalance = v) } }
                AdjSlider("Blue / Yel", session.blueBalance, -1f..1f) { v -> onUpdate { it.copy(blueBalance = v) } }
            }
            AdjustmentType.CURVES -> {
                AdjSlider("Shadows", session.shadows, -0.45f..0.45f) { v -> onUpdate { it.copy(shadows = v) } }
                AdjSlider("Midtones", session.midtones, -0.45f..0.45f) { v -> onUpdate { it.copy(midtones = v) } }
                AdjSlider("Highlights", session.highlights, -0.45f..0.45f) { v -> onUpdate { it.copy(highlights = v) } }
            }
            AdjustmentType.GAUSSIAN_BLUR -> {
                AdjSlider("Radius", session.blurRadius, 0f..24f) { v -> onUpdate { it.copy(blurRadius = v) } }
            }
            AdjustmentType.MOTION_BLUR -> {
                AdjSlider("Distance", session.blurRadius, 0f..24f) { v -> onUpdate { it.copy(blurRadius = v) } }
                AdjSlider("Angle", session.motionAngleDeg, 0f..360f) { v -> onUpdate { it.copy(motionAngleDeg = v) } }
            }
            AdjustmentType.CHROMATIC_ABERRATION -> {
                AdjSlider("Shift", session.chromaticShiftPx, 0f..24f) { v -> onUpdate { it.copy(chromaticShiftPx = v) } }
            }
            AdjustmentType.LIQUIFY -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiquifyTool.entries.forEach { lt ->
                        BottomBarPill(lt.label, session.liquifyTool == lt, onClick = { onUpdate { it.copy(liquifyTool = lt) } })
                    }
                }
                AdjSlider("Size", session.liquifySize, 32f..220f) { v -> onUpdate { it.copy(liquifySize = v) } }
                AdjSlider("Pressure", session.liquifyStrength, 0.1f..1f) { v -> onUpdate { it.copy(liquifyStrength = v) } }
            }
        }
    }
}

/**
 * Draggable & Interactive Reference Companion floating window:
 * Displays live Canvas overview or imported Reference image, supporting direct 1-tap Eyedropper picking!
 */
@Composable
fun ReferenceCompanionWindow(
    state: ReferenceWindowState,
    canvasBitmap: Bitmap?,
    referenceImage: Bitmap?,
    onMove: (Float, Float) -> Unit,
    onToggleSource: () -> Unit,
    onPickColor: (Long) -> Unit,
    onClose: () -> Unit
) {
    if (!state.isVisible) return
    val palette = LocalProcreatePalette.current
    val activeBmp = if (state.showCanvasOverview || referenceImage == null) canvasBitmap else referenceImage

    Column(
        modifier = Modifier
            .offset { IntOffset(state.offsetX.roundToInt(), state.offsetY.roundToInt()) }
            .width(state.widthDp.dp)
            .shadow(14.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface.copy(alpha = 0.94f))
            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
            .testTag("reference_companion_window")
    ) {
        // Drag handle header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.elevated)
                .pointerInput(Unit) {
                    detectDragGestures { ch, drag -> ch.consume(); onMove(drag.x, drag.y) }
                }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (state.showCanvasOverview) "Ref · Canvas" else "Ref · Image",
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onToggleSource)
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close reference", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
            }
        }

        // Tap anywhere on Reference image to sample color directly!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(state.heightDp.dp)
                .background(Color.Black)
                .pointerInput(activeBmp) {
                    detectTapGestures { offset ->
                        val bmp = activeBmp ?: return@detectTapGestures
                        if (bmp.isRecycled) return@detectTapGestures
                        val px = ((offset.x / size.width.coerceAtLeast(1)) * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                        val py = ((offset.y / size.height.coerceAtLeast(1)) * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                        val sampled = bmp.getPixel(px, py).toLong() and 0xFFFFFFFFL
                        onPickColor(sampled)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (activeBmp != null && !activeBmp.isRecycled) {
                Image(
                    bitmap = activeBmp.asImageBitmap(),
                    contentDescription = "Reference preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
    }
}

@Composable
private fun BottomBarPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    highlight: Boolean = false,
    destructive: Boolean = false
) {
    val palette = LocalProcreatePalette.current
    val bg = when {
        active || highlight -> ProcreateBlue
        destructive -> ProcreatePerformRed.copy(alpha = 0.20f)
        else -> palette.elevated
    }
    val fg = when {
        active || highlight -> Color.White
        destructive -> ProcreatePerformRed
        else -> palette.textPrimary
    }
    Text(
        text = label,
        color = fg,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun AdjSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val palette = LocalProcreatePalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = palette.textSecondary, fontSize = 11.sp, modifier = Modifier.width(72.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue),
            modifier = Modifier.weight(1f).height(24.dp)
        )
    }
}
