package com.example.ui.studio.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ColorTab
import com.example.domain.model.HarmonyMode
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateBlue
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 5-Tab Procreate Color Popover:
 * 1. Disc (outer Hue ring + inner S/B disc)
 * 2. Classic (S/B square + H, S, B sliders)
 * 3. Harmony (Complementary, Split Complementary, Analogous, Triadic, Tetradic)
 * 4. Value (HSB/RGB sliders + Hex input)
 * 5. Palettes (Built-in palettes + add/delete custom swatches)
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ColorStudioPopover(
    uiState: DreamsUiState,
    onSelectTab: (ColorTab) -> Unit,
    onSelectHarmony: (HarmonyMode) -> Unit,
    onPickColor: (Long) -> Unit,
    onSelectPalette: (String) -> Unit,
    onAddSwatch: (Long) -> Unit,
    onRemoveSwatch: (String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    val initialHsv = remember(uiState.activeColorArgb) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(uiState.activeColorArgb.toInt(), it) }
    }
    var hue by remember(uiState.activeColorArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(uiState.activeColorArgb) { mutableFloatStateOf(initialHsv[1]) }
    var bri by remember(uiState.activeColorArgb) { mutableFloatStateOf(initialHsv[2]) }

    fun emitHsv(h: Float, s: Float, v: Float) {
        hue = ((h % 360f) + 360f) % 360f
        sat = s.coerceIn(0f, 1f)
        bri = v.coerceIn(0f, 1f)
        val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, bri)).toLong() and 0xFFFFFFFFL
        onPickColor(argb)
    }

    ProcreatePopoverHost(
        alignment = Alignment.TopEnd,
        caretBiasFraction = 0.92f,
        maxWidth = 340.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .testTag("color_studio_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Title + Split Active / Previous Swatch Preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Colors",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, palette.hairline, RoundedCornerShape(8.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(22.dp)
                            .background(Color(uiState.previousColorArgb))
                            .clickable { onPickColor(uiState.previousColorArgb) }
                    )
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(22.dp)
                            .background(Color(uiState.activeColorArgb))
                    )
                }
            }

            // Tab Body
            when (uiState.colorTab) {
                ColorTab.DISC -> {
                    ProcreateColorDisc(
                        hue = hue,
                        sat = sat,
                        bri = bri,
                        onChange = { h, s, v -> emitHsv(h, s, v) },
                        modifier = Modifier
                            .size(216.dp)
                            .align(Alignment.CenterHorizontally)
                    )
                }

                ColorTab.CLASSIC -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SaturationBrightnessSquare(
                            hue = hue,
                            sat = sat,
                            bri = bri,
                            onChange = { s, v -> emitHsv(hue, s, v) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(152.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        ColorChannelSlider("Hue", hue / 360f, "${hue.roundToInt()}°") { emitHsv(it * 360f, sat, bri) }
                        ColorChannelSlider("Sat", sat, "${(sat * 100).roundToInt()}%") { emitHsv(hue, it, bri) }
                        ColorChannelSlider("Bri", bri, "${(bri * 100).roundToInt()}%") { emitHsv(hue, sat, it) }
                    }
                }

                ColorTab.HARMONY -> {
                    val offsets = when (uiState.harmonyMode) {
                        HarmonyMode.COMPLEMENTARY -> listOf(0f, 180f)
                        HarmonyMode.SPLIT_COMP -> listOf(0f, 150f, 210f)
                        HarmonyMode.ANALOGOUS -> listOf(-30f, 0f, 30f)
                        HarmonyMode.TRIADIC -> listOf(0f, 120f, 240f)
                        HarmonyMode.TETRADIC -> listOf(0f, 90f, 180f, 270f)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            HarmonyMode.entries.forEach { mode ->
                                val sel = mode == uiState.harmonyMode
                                Text(
                                    text = mode.label,
                                    color = if (sel) Color.White else palette.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) ProcreateBlue else palette.elevated)
                                        .clickable { onSelectHarmony(mode) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        HarmonyWheelCanvas(
                            hue = hue,
                            sat = sat,
                            bri = bri,
                            offsets = offsets,
                            onChange = { h, s -> emitHsv(h, s, bri) },
                            modifier = Modifier.size(164.dp)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            offsets.forEach { deg ->
                                val h = ((hue + deg) % 360f + 360f) % 360f
                                val argb = android.graphics.Color.HSVToColor(floatArrayOf(h, sat.coerceAtLeast(0.35f), bri.coerceAtLeast(0.45f))).toLong() and 0xFFFFFFFFL
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                                        .clickable { onPickColor(argb) }
                                )
                            }
                        }
                    }
                }

                ColorTab.VALUE -> {
                    val cInt = uiState.activeColorArgb.toInt()
                    val r = android.graphics.Color.red(cInt)
                    val g = android.graphics.Color.green(cInt)
                    val b = android.graphics.Color.blue(cInt)
                    var hexInput by remember(uiState.activeColorArgb) {
                        mutableStateOf("#%02X%02X%02X".format(r, g, b))
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ColorChannelSlider("H", hue / 360f, "${hue.roundToInt()}°") { emitHsv(it * 360f, sat, bri) }
                        ColorChannelSlider("S", sat, "${(sat * 100).roundToInt()}%") { emitHsv(hue, it, bri) }
                        ColorChannelSlider("B", bri, "${(bri * 100).roundToInt()}%") { emitHsv(hue, sat, it) }
                        ColorChannelSlider("R", r / 255f, "$r") { nv ->
                            val argb = android.graphics.Color.rgb((nv * 255).roundToInt(), g, b).toLong() and 0xFFFFFFFFL
                            onPickColor(argb)
                        }
                        ColorChannelSlider("G", g / 255f, "$g") { nv ->
                            val argb = android.graphics.Color.rgb(r, (nv * 255).roundToInt(), b).toLong() and 0xFFFFFFFFL
                            onPickColor(argb)
                        }
                        ColorChannelSlider("B", b / 255f, "$b") { nv ->
                            val argb = android.graphics.Color.rgb(r, g, (nv * 255).roundToInt()).toLong() and 0xFFFFFFFFL
                            onPickColor(argb)
                        }

                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = hexInput,
                            onValueChange = { txt ->
                                hexInput = txt.uppercase().take(7)
                                if (hexInput.matches(Regex("^#[0-9A-F]{6}$"))) {
                                    runCatching {
                                        val parsed = android.graphics.Color.parseColor(hexInput).toLong() and 0xFFFFFFFFL
                                        onPickColor(parsed)
                                    }
                                }
                            },
                            label = { Text("Hex", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                ColorTab.PALETTES -> {
                    val activePalette = uiState.colorPalettes.firstOrNull { it.id == uiState.activePaletteId }
                        ?: uiState.colorPalettes.first()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            uiState.colorPalettes.forEach { pal ->
                                val sel = pal.id == activePalette.id
                                Text(
                                    text = pal.name,
                                    color = if (sel) Color.White else palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) ProcreateBlue else palette.elevated)
                                        .clickable { onSelectPalette(pal.id) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            activePalette.swatches.forEach { sw ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(sw))
                                        .border(
                                            width = if (sw == uiState.activeColorArgb) 2.dp else 1.dp,
                                            color = if (sw == uiState.activeColorArgb) ProcreateBlue else palette.hairline,
                                            shape = RoundedCornerShape(7.dp)
                                        )
                                        .combinedClickable(
                                            onClick = { onPickColor(sw) },
                                            onLongClick = { onRemoveSwatch(activePalette.id, sw) }
                                        )
                                )
                            }
                            // + Add active color swatch
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(palette.elevated)
                                    .border(1.dp, palette.hairline, RoundedCornerShape(7.dp))
                                    .clickable { onAddSwatch(uiState.activeColorArgb) }
                                    .testTag("add_custom_swatch_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add swatch", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = "Tap swatch to apply · Long-press swatch to delete",
                            color = palette.textMuted,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // Bottom 5-Tab Bar: Disc | Classic | Harmony | Value | Palettes
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ColorTab.entries.forEach { tab ->
                    val sel = tab == uiState.colorTab
                    Text(
                        text = tab.label,
                        color = if (sel) ProcreateBlue else palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                            .testTag("color_tab_${tab.name}")
                    )
                }
            }
        }
    }
}

@Composable
private fun ProcreateColorDisc(
    hue: Float,
    sat: Float,
    bri: Float,
    onChange: (Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val hueColors = remember {
        listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
    }
    var draggingRing by remember { mutableStateOf(false) }
    val latestHue by rememberUpdatedState(hue)
    val latestSat by rememberUpdatedState(sat)
    val latestBri by rememberUpdatedState(bri)
    val latestOnChange by rememberUpdatedState(onChange)

    fun handlePoint(pt: Offset, sizePx: Float, isStart: Boolean) {
        val cx = sizePx * 0.5f
        val cy = sizePx * 0.5f
        val dx = pt.x - cx
        val dy = pt.y - cy
        val dist = hypot(dx, dy)
        val innerR = sizePx * 0.34f
        if (isStart) {
            draggingRing = dist >= innerR
        }
        if (draggingRing) {
            val angle = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()) + 360f) % 360f
            latestOnChange(angle, latestSat, latestBri)
        } else {
            val clampedX = (dx / innerR).coerceIn(-1f, 1f)
            val clampedY = (dy / innerR).coerceIn(-1f, 1f)
            val newSat = ((clampedX + 1f) * 0.5f).coerceIn(0f, 1f)
            val newBri = (1f - (clampedY + 1f) * 0.5f).coerceIn(0f, 1f)
            latestOnChange(latestHue, newSat, newBri)
        }
    }

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset -> handlePoint(offset, size.width.toFloat(), true) }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset -> handlePoint(offset, size.width.toFloat(), true) },
                    onDrag = { change, _ -> change.consume(); handlePoint(change.position, size.width.toFloat(), false) }
                )
            }
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val ringStroke = size.width * 0.12f
        val ringRadius = size.width * 0.42f
        val innerR = size.width * 0.33f

        // Outer Hue Ring
        drawCircle(
            brush = Brush.sweepGradient(hueColors, Offset(cx, cy)),
            radius = ringRadius,
            center = Offset(cx, cy),
            style = Stroke(width = ringStroke)
        )

        // Inner S/B Disc
        val pureHueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
        drawCircle(
            brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor), startX = cx - innerR, endX = cx + innerR),
            radius = innerR,
            center = Offset(cx, cy)
        )
        drawCircle(
            brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = cy - innerR, endY = cy + innerR),
            radius = innerR,
            center = Offset(cx, cy)
        )

        // Hue Ring Indicator
        val hRad = Math.toRadians(hue.toDouble())
        val hx = cx + cos(hRad).toFloat() * ringRadius
        val hy = cy + sin(hRad).toFloat() * ringRadius
        drawCircle(Color.White, 8.dp.toPx(), Offset(hx, hy), style = Stroke(2.5.dp.toPx()))

        // Inner S/B Indicator
        val ix = cx + (sat * 2f - 1f) * innerR * 0.85f
        val iy = cy + ((1f - bri) * 2f - 1f) * innerR * 0.85f
        drawCircle(Color.White, 7.dp.toPx(), Offset(ix, iy), style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun SaturationBrightnessSquare(
    hue: Float, sat: Float, bri: Float, onChange: (Float, Float) -> Unit, modifier: Modifier = Modifier
) {
    val latestOnChange by rememberUpdatedState(onChange)
    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    latestOnChange((o.x / size.width).coerceIn(0f, 1f), (1f - o.y / size.height).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { ch, _ ->
                    ch.consume()
                    latestOnChange((ch.position.x / size.width).coerceIn(0f, 1f), (1f - ch.position.y / size.height).coerceIn(0f, 1f))
                }
            }
    ) {
        val pure = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
        drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val px = sat * size.width
        val py = (1f - bri) * size.height
        drawCircle(Color.White, 8.dp.toPx(), Offset(px, py), style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun HarmonyWheelCanvas(
    hue: Float, sat: Float, bri: Float, offsets: List<Float>, onChange: (Float, Float) -> Unit, modifier: Modifier = Modifier
) {
    val hueColors = remember { listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red) }
    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures { ch, _ ->
                ch.consume()
                val cx = size.width * 0.5f; val cy = size.height * 0.5f
                val dx = ch.position.x - cx; val dy = ch.position.y - cy
                val ang = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()) + 360f) % 360f
                val s = (hypot(dx, dy) / (size.width * 0.45f)).coerceIn(0.15f, 1f)
                onChange(ang, s)
            }
        }
    ) {
        val cx = size.width * 0.5f; val cy = size.height * 0.5f
        val r = size.width * 0.46f
        drawCircle(Brush.sweepGradient(hueColors, Offset(cx, cy)), r, Offset(cx, cy))
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
        offsets.forEachIndexed { idx, deg ->
            val rad = Math.toRadians(((hue + deg) % 360f).toDouble())
            val mx = cx + cos(rad).toFloat() * r * sat.coerceIn(0.35f, 0.9f)
            val my = cy + sin(rad).toFloat() * r * sat.coerceIn(0.35f, 0.9f)
            drawCircle(Color.White, if (idx == 0) 8.dp.toPx() else 6.dp.toPx(), Offset(mx, my), style = Stroke(2.dp.toPx()))
        }
    }
}

@Composable
private fun ColorChannelSlider(label: String, value: Float, readout: String, onChange: (Float) -> Unit) {
    val palette = LocalProcreatePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = label, color = palette.textSecondary, fontSize = 11.sp, modifier = Modifier.width(24.dp))
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = ProcreateBlue, inactiveTrackColor = palette.highest),
            modifier = Modifier.weight(1f).height(26.dp)
        )
        Text(text = readout, color = palette.textPrimary, fontSize = 11.sp, modifier = Modifier.width(36.dp))
    }
}
