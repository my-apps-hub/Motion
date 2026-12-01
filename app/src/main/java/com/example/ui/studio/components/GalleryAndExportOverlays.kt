package com.example.ui.studio.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.CanvasPreset
import com.example.domain.model.ExportFormat
import com.example.domain.model.ExportState
import com.example.domain.model.ProjectSummary
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateBlue
import com.example.ui.theme.ProcreatePerformRed

/**
 * Full-screen Procreate-style Project Gallery with project thumbnails (Open / Duplicate / Delete)
 * and 1-tap New Canvas Presets (1080p, 4K, Square, Tablet, Vertical, Custom).
 */
@Composable
fun GalleryOverlay(
    activeProjectId: String,
    projects: List<ProjectSummary>,
    onOpenProject: (String) -> Unit,
    onCreateProject: (CanvasPreset, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalProcreatePalette.current
    var showCustomForm by remember { mutableStateOf(false) }
    var customW by remember { mutableStateOf("1280") }
    var customH by remember { mutableStateOf("720") }
    var customFps by remember { mutableStateOf("24") }
    var customTitle by remember { mutableStateOf("New Animation") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.stageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("gallery_overlay")
    ) {
        // Gallery Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Dreams Studio Gallery",
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ProcreateBlue)
                        .clickable { showCustomForm = !showCustomForm }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("gallery_custom_canvas_btn")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("Custom", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.testTag("gallery_close_btn")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Gallery", tint = palette.textPrimary)
                }
            }
        }

        // Quick New Canvas Presets Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CanvasPreset.Presets.forEach { preset ->
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.hairline, RoundedCornerShape(11.dp))
                        .clickable { onCreateProject(preset, preset.label) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("preset_${preset.id}")
                ) {
                    Text("+ ${preset.label}", color = ProcreateBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${preset.widthPx}×${preset.heightPx} · ${preset.fps} FPS", color = palette.textSecondary, fontSize = 10.sp)
                }
            }
        }

        if (showCustomForm) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.hairline, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = customTitle, onValueChange = { customTitle = it }, label = { Text("Project Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = customW, onValueChange = { customW = it.filter(Char::isDigit).take(4) }, label = { Text("Width") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = customH, onValueChange = { customH = it.filter(Char::isDigit).take(4) }, label = { Text("Height") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = customFps, onValueChange = { customFps = it.filter(Char::isDigit).take(2) }, label = { Text("FPS") }, singleLine = true, modifier = Modifier.weight(0.8f))
                }
                Button(
                    onClick = {
                        val w = (customW.toIntOrNull() ?: 1280).coerceIn(256, 2048)
                        val h = (customH.toIntOrNull() ?: 720).coerceIn(256, 2048)
                        val fps = (customFps.toIntOrNull() ?: 12).coerceIn(1, 60)
                        onCreateProject(CanvasPreset("custom", "Custom", w, h, fps), customTitle.ifBlank { "Untitled" })
                        showCustomForm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ProcreateBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Create Custom Canvas", color = Color.White)
                }
            }
        }

        // Saved Projects Grid
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 172.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(projects, key = { it.id }) { proj ->
                val isCurrent = proj.id == activeProjectId
                val thumbBmp = remember(proj.thumbnailPath, proj.modifiedAtEpochMs) {
                    proj.thumbnailPath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
                }

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(if (isCurrent) 2.dp else 1.dp, if (isCurrent) ProcreateBlue else palette.hairline, RoundedCornerShape(14.dp))
                        .clickable { onOpenProject(proj.id) }
                        .padding(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF141822)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumbBmp != null) {
                            Image(
                                bitmap = thumbBmp.asImageBitmap(),
                                contentDescription = proj.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = proj.title,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${proj.widthPx}×${proj.heightPx} · ${proj.fps}fps · ${proj.frameCount}f",
                        color = palette.textSecondary,
                        fontSize = 10.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(onClick = { onDuplicateProject(proj.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                        }
                        if (!isCurrent) {
                            IconButton(onClick = { onDeleteProject(proj.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ProcreatePerformRed, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Multi-Format Export Dialog showing rendered file size, Save to Downloads, and native Android Share.
 */
@Composable
fun ExportOverlayDialog(
    exportState: ExportState,
    onSelectFormat: (ExportFormat) -> Unit,
    onRenderExport: () -> Unit,
    onSaveToDownloads: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalProcreatePalette.current

    ProcreatePopoverHost(
        alignment = Alignment.Center,
        caretBiasFraction = 0.5f,
        maxWidth = 360.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("export_overlay_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Export & Share", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Export", tint = palette.textSecondary)
                }
            }

            ExportFormat.entries.forEach { fmt ->
                val sel = fmt == exportState.selectedFormat
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) ProcreateBlue.copy(alpha = 0.20f) else palette.elevated)
                        .border(if (sel) 1.5.dp else 1.dp, if (sel) ProcreateBlue else palette.hairline, RoundedCornerShape(10.dp))
                        .clickable { onSelectFormat(fmt) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("export_format_${fmt.name}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(fmt.label, color = if (sel) ProcreateBlue else palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(".${fmt.extension.uppercase()}", color = palette.textSecondary, fontSize = 11.sp)
                }
            }

            if (exportState.isExporting) {
                LinearProgressIndicator(
                    progress = { exportState.progress.coerceIn(0f, 1f) },
                    color = ProcreateBlue,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                )
            }

            exportState.statusMessage?.let { msg ->
                Text(msg, color = ProcreateBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }

            Button(
                onClick = onRenderExport,
                enabled = !exportState.isExporting,
                colors = ButtonDefaults.buttonColors(containerColor = ProcreateBlue),
                modifier = Modifier.fillMaxWidth().testTag("export_render_btn")
            ) {
                Text(if (exportState.isExporting) "Rendering..." else "Render ${exportState.selectedFormat.label}", color = Color.White)
            }

            if (exportState.lastFilePath != null && !exportState.isExporting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveToDownloads,
                        modifier = Modifier.weight(1f).testTag("export_save_btn")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save (${exportState.lastFileSizeLabel ?: ""})", fontSize = 12.sp)
                    }
                    Button(
                        onClick = onShare,
                        colors = ButtonDefaults.buttonColors(containerColor = ProcreateBlue),
                        modifier = Modifier.weight(1f).testTag("export_share_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
