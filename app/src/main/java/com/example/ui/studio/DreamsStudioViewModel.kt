package com.example.ui.studio

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.math.AnimationMath
import com.example.domain.model.ActionsTab
import com.example.domain.model.ActivePopover
import com.example.domain.model.AdjustmentSession
import com.example.domain.model.AdjustmentType
import com.example.domain.model.AnimationProject
import com.example.domain.model.AudioClip
import com.example.domain.model.BrushSetId
import com.example.domain.model.CanvasPreset
import com.example.domain.model.CanvasResolution
import com.example.domain.model.ColorPalette
import com.example.domain.model.ColorTab
import com.example.domain.model.DrawingGuideConfig
import com.example.domain.model.DrawingGuideType
import com.example.domain.model.EasingPreset
import com.example.domain.model.ExportFormat
import com.example.domain.model.Frame
import com.example.domain.model.HarmonyMode
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeEasing
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeValue
import com.example.domain.model.Layer
import com.example.domain.model.LiquifyTool
import com.example.domain.model.LoopMode
import com.example.domain.model.PrimaryTool
import com.example.domain.model.QuickMotionPreset
import com.example.domain.model.ReferenceWindowState
import com.example.domain.model.SecondaryMode
import com.example.domain.model.SelectionSession
import com.example.domain.model.SelectionShape
import com.example.domain.model.StageCamera
import com.example.domain.model.StudioBlendMode
import com.example.domain.model.StudioBrush
import com.example.domain.model.StudioPrefs
import com.example.domain.model.SymmetryMode
import com.example.domain.model.TextOverlayDraft
import com.example.domain.model.TimelineSheetMode
import com.example.domain.model.TimelineWorkMode
import com.example.domain.model.Track
import com.example.domain.model.TrackType
import com.example.domain.model.AlignAction
import com.example.domain.model.BackgroundMode
import com.example.domain.model.BackgroundStyle
import com.example.domain.model.BeatMarker
import com.example.domain.model.EasyMotionPreset
import com.example.domain.model.EasyMotionTab
import com.example.domain.model.LiveTextData
import com.example.domain.model.LiveTextWeight
import com.example.domain.model.MotionFeel
import com.example.domain.model.MotionPathDrawSession
import com.example.domain.model.RevealMaskState
import com.example.domain.model.RevealMaskType
import com.example.domain.model.SplitCanvasConfig
import com.example.domain.model.SplitCanvasPreset
import com.example.domain.model.SplitDividerLine
import com.example.domain.model.TextAnimPreset
import com.example.domain.model.Transform2D
import com.example.domain.model.TransformMode
import com.example.domain.model.TransformSession
import com.example.domain.model.TrimPathState
import com.example.domain.model.VectorShapeData
import com.example.domain.model.VectorShapeType
import com.example.domain.model.VisualABSession
import com.example.engine.animation.MotionEngine
import com.example.engine.animation.MotionGraphicsHelpers
import com.example.engine.animation.MotionPathFitter
import com.example.engine.animation.TimeLapseRecorder
import com.example.engine.audio.StudioAudioEngine
import com.example.engine.bitmap.BitmapLayerStore
import com.example.engine.bitmap.BrushRenderEngine
import com.example.engine.bitmap.PixelOpsEngine
import com.example.engine.bitmap.SplitCanvasEngine
import com.example.engine.export.ExportEngine
import com.example.engine.storage.ProjectStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs

/**
 * Production AndroidViewModel orchestrating Dreams Studio:
 * - Real pixel BitmapLayerStore + Brush/Smudge/QuickShape/ColorDrop/Selection/Transform/Liquify
 * - Strict State Guard automatically committing or cancelling modal tool sessions on context switches
 * - Next-Gen Animation (Draw FBF + Motion Auto-Key + Bezier Motion Path + Quick Motion + Perform + Audio)
 * - Auto-saving Offline Gallery Storage + Time-Lapse Recorder + Multi-format Export Engine
 */
class DreamsStudioViewModel(application: Application) : AndroidViewModel(application) {

    val bitmapStore = BitmapLayerStore()
    private val storageManager = ProjectStorageManager(application)
    private val audioEngine = StudioAudioEngine(application)
    private val exportEngine = ExportEngine(application)
    private val timeLapseRecorder = TimeLapseRecorder()

    private val _uiState: MutableStateFlow<DreamsUiState>
    val uiState: StateFlow<DreamsUiState>

    // History Snapshot Model (Dynamic resolution-capped undo/redo)
    private data class HistoryEntry(
        val label: String,
        val project: AnimationProject,
        val frameId: String?,
        val layerId: String?,
        val layerSnapshot: Bitmap?
    )

    private val undoStack = ArrayDeque<HistoryEntry>()
    private val redoStack = ArrayDeque<HistoryEntry>()

    // Active stroke / modal pixel buffers
    private var preStrokeBackup: Bitmap? = null
    private val rawStrokeSamples = mutableListOf<BrushRenderEngine.LiveStrokeSample>()
    private var lastStabilizedSample: BrushRenderEngine.LiveStrokeSample? = null
    private var lastStrokeTimeNanos: Long = 0L

    private var selectionMaskBitmap: Bitmap? = null
    private var selectionMaskProxyBitmap: Bitmap? = null
    private var clipboardBitmap: Bitmap? = null
    private var modalSourceBitmap: Bitmap? = null
    private var modalPreviewBitmap: Bitmap? = null
    private var modalProxyBitmap: Bitmap? = null
    private var referenceImageBitmap: Bitmap? = null

    private data class LiquifyStampRecord(
        val cx: Float,
        val cy: Float,
        val dx: Float,
        val dy: Float,
        val radius: Float,
        val strength: Float,
        val tool: LiquifyTool
    )

    private val liquifyStamps = mutableListOf<LiquifyStampRecord>()

    private val performSamples = mutableListOf<MotionEngine.PerformSample>()
    private var playbackJob: Job? = null
    private var toastJob: Job? = null
    private var timeLapsePlayJob: Job? = null
    private var autoSaveJob: Job? = null
    private var colorDropHoldJob: Job? = null
    private var colorDropBackupBitmap: Bitmap? = null
    private var colorDropAnchorCanvasX: Float = 0f
    private var colorDropAnchorCanvasY: Float = 0f
    private var colorDropThresholdStartX: Float = 0f
    private var colorDropThresholdBase: Float = 0.22f
    private var colorDropLastScreenX: Float = 0f
    private var colorDropLastScreenY: Float = 0f

    init {
        val starter = StarterStudioFactory.createStarterProject(bitmapStore)
        val firstTrack = starter.tracks.firstOrNull { it.type == TrackType.DRAWING }
        val firstFrame = firstTrack?.frames?.firstOrNull()
        val firstLayer = firstFrame?.layers?.lastOrNull()

        _uiState = MutableStateFlow(
            DreamsUiState(
                project = starter,
                selectedTrackId = firstTrack?.id,
                selectedLayerId = firstLayer?.id
            )
        )
        uiState = _uiState.asStateFlow()

        refreshComposite(recordTimeLapse = true)
        initializeStarterDemoAudio(starter.id, starter.durationFrames, starter.fps)
        scheduleAutoSave()
        refreshGallery()
    }

    private fun initializeStarterDemoAudio(projectId: String, durationFrames: Int, fps: Int) {
        viewModelScope.launch {
            val durationMs = ((durationFrames.toFloat() / fps.coerceAtLeast(1)) * 1000f).toInt().coerceAtLeast(2000)
            val (wavFile, peaks) = audioEngine.ensureDemoBeatWav(storageManager.audioDirectoryFor(projectId), durationMs)
            if (_uiState.value.project.id == projectId) {
                _uiState.update { st ->
                    st.copy(
                        project = st.project.copy(
                            tracks = st.project.tracks.map { t ->
                                if (t.id == "track_audio") {
                                    t.copy(
                                        audioClips = t.audioClips.map { c ->
                                            if (c.sourceUri == "bundled://demo_beat") {
                                                c.copy(sourceUri = wavFile.absolutePath, waveformPeaks = peaks)
                                            } else c
                                        }
                                    )
                                } else t
                            }
                        )
                    )
                }
                audioEngine.prepare(wavFile.absolutePath)
            }
        }
    }

    private fun activeTrackMotionTransform(state: DreamsUiState = _uiState.value): Transform2D {
        val track = state.selectedTrack ?: return Transform2D.Identity
        return AnimationMath.composeWorldTransform(
            track = track,
            allTracks = state.project.tracks,
            frameTime = state.playback.currentFrame,
            canvasWidth = state.project.resolution.widthPx.toFloat(),
            canvasHeight = state.project.resolution.heightPx.toFloat()
        )
    }

    private fun stageToLocal(stageX: Float, stageY: Float, state: DreamsUiState = _uiState.value): Pair<Float, Float> {
        return BitmapLayerStore.stagePointToTrackLocal(
            stageX = stageX,
            stageY = stageY,
            width = state.project.resolution.widthPx.toFloat(),
            height = state.project.resolution.heightPx.toFloat(),
            transform = activeTrackMotionTransform(state)
        )
    }

    private fun stageDeltaToLocal(dx: Float, dy: Float, state: DreamsUiState = _uiState.value): Pair<Float, Float> {
        return BitmapLayerStore.stageDeltaToTrackLocalDelta(dx, dy, activeTrackMotionTransform(state))
    }

    private fun updateSelectionOverlayFromMask() {
        val oldOverlay = _uiState.value.selectionOverlayBitmap
        val newOverlay = selectionMaskBitmap?.let { PixelOpsEngine.buildSelectionOverlayBitmap(it) }
        _uiState.update { it.copy(selectionOverlayBitmap = newOverlay, renderRevision = it.renderRevision + 1L) }
        oldOverlay?.recycle()
    }

    fun getSelectionMask(): Bitmap? = selectionMaskBitmap
    fun getReferenceImage(): Bitmap? = referenceImageBitmap
    fun getTimeLapseSnapshot(index: Int): Bitmap? = timeLapseRecorder.getSnapshot(index)

    // ──────────────────────────────────────────────
    // STRICT STATE GUARD (AUTO-COMMIT / AUTO-CANCEL)
    // ──────────────────────────────────────────────

    /**
     * Ensures any active Transform, Adjustment, Liquify, or Selection session is cleanly
     * committed (if modified) or cancelled (if untouched) bound strictly to its original
     * targetFrameId & targetLayerId before switching frame, layer, tool, or opening Gallery/Export.
     */
    fun enforceStateGuard(keepSelection: Boolean = false) {
        val state = _uiState.value
        state.transformSession?.let { session ->
            if (session.isModified) commitTransformInternal(session) else cancelModalSessionInternal()
        }
        state.adjustmentSession?.let { session ->
            if (session.isModified) commitAdjustmentInternal(session) else cancelModalSessionInternal()
        }
        if (!keepSelection && state.secondaryMode == SecondaryMode.SELECTION) {
            _uiState.update { it.copy(secondaryMode = SecondaryMode.NONE) }
        }
        if (state.drawPathSession != null || state.visualABSession != null || state.editingSplitLines || state.editingGradientHandles) {
            _uiState.update {
                it.copy(
                    drawPathSession = null,
                    visualABSession = null,
                    editingSplitLines = false,
                    editingGradientHandles = false
                )
            }
        }
    }

    // ──────────────────────────────────────────────
    // COMPOSITING, TOASTS & HISTORY
    // ──────────────────────────────────────────────

    private fun refreshComposite(recordTimeLapse: Boolean = false) {
        val st = _uiState.value
        val previewFrameId = st.transformSession?.targetFrameId ?: st.adjustmentSession?.targetFrameId
        val previewLayerId = st.transformSession?.targetLayerId ?: st.adjustmentSession?.targetLayerId

        val composite = bitmapStore.compositeStage(
            project = st.project,
            frameTime = st.playback.currentFrame,
            selectedTrackId = st.selectedTrackId,
            includeOnionSkin = !st.playback.isPlaying && st.project.onionSkin.enabled,
            previewOverrideFrameId = previewFrameId,
            previewOverrideLayerId = previewLayerId,
            previewOverrideBitmap = modalPreviewBitmap
        )

        if (recordTimeLapse && st.project.timeLapseEnabled) {
            timeLapseRecorder.captureSnapshot(composite)
        }

        _uiState.update {
            it.copy(
                stageBitmap = composite,
                renderRevision = it.renderRevision + 1L,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                timeLapseFrameCount = timeLapseRecorder.frameCount
            )
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(1800L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    private fun pushHistory(label: String, frameId: String?, layerId: String?, snapshotBefore: Bitmap?) {
        val proj = _uiState.value.project
        val cap = bitmapStore.recommendedUndoCap(proj.resolution.widthPx, proj.resolution.heightPx)
        undoStack.addLast(HistoryEntry(label, proj, frameId, layerId, snapshotBefore))
        while (undoStack.size > cap) {
            undoStack.removeFirstOrNull()?.layerSnapshot?.recycle()
        }
        redoStack.forEach { it.layerSnapshot?.recycle() }
        redoStack.clear()
        _uiState.update { it.copy(canUndo = true, canRedo = false) }
    }

    fun undo() {
        enforceStateGuard(keepSelection = true)
        val entry = undoStack.removeLastOrNull() ?: return
        val currentProj = _uiState.value.project
        val currentLayerCopy = if (entry.frameId != null && entry.layerId != null) {
            bitmapStore.getExisting(entry.frameId, entry.layerId)?.copy(Bitmap.Config.ARGB_8888, true)
        } else null
        redoStack.addLast(HistoryEntry(entry.label, currentProj, entry.frameId, entry.layerId, currentLayerCopy))

        if (entry.frameId != null && entry.layerId != null && entry.layerSnapshot != null) {
            bitmapStore.putBitmap(entry.frameId, entry.layerId, entry.layerSnapshot.copy(Bitmap.Config.ARGB_8888, true))
        }
        _uiState.update { it.copy(project = entry.project) }
        refreshComposite()
        showToast("Undo ${entry.label}")
        scheduleAutoSave()
    }

    fun redo() {
        enforceStateGuard(keepSelection = true)
        val entry = redoStack.removeLastOrNull() ?: return
        val currentProj = _uiState.value.project
        val currentLayerCopy = if (entry.frameId != null && entry.layerId != null) {
            bitmapStore.getExisting(entry.frameId, entry.layerId)?.copy(Bitmap.Config.ARGB_8888, true)
        } else null
        undoStack.addLast(HistoryEntry(entry.label, currentProj, entry.frameId, entry.layerId, currentLayerCopy))

        if (entry.frameId != null && entry.layerId != null && entry.layerSnapshot != null) {
            bitmapStore.putBitmap(entry.frameId, entry.layerId, entry.layerSnapshot.copy(Bitmap.Config.ARGB_8888, true))
        }
        _uiState.update { it.copy(project = entry.project) }
        refreshComposite()
        showToast("Redo ${entry.label}")
        scheduleAutoSave()
    }

    // ──────────────────────────────────────────────
    // POPOVER & TOOL NAVIGATION
    // ──────────────────────────────────────────────

    fun togglePopover(popover: ActivePopover) {
        if (popover == ActivePopover.GALLERY || popover == ActivePopover.EXPORT) {
            enforceStateGuard()
        }
        _uiState.update { state ->
            val next = if (state.activePopover == popover) ActivePopover.NONE else popover
            state.copy(activePopover = next)
        }
        if (popover == ActivePopover.GALLERY) {
            refreshGallery()
        }
    }

    fun dismissPopover() {
        _uiState.update { it.copy(activePopover = ActivePopover.NONE) }
    }

    fun selectPrimaryTool(tool: PrimaryTool) {
        enforceStateGuard(keepSelection = true)
        _uiState.update { state ->
            val reopenBrushes = state.primaryTool == tool && tool != PrimaryTool.SMUDGE && state.activePopover != ActivePopover.BRUSHES
            state.copy(
                primaryTool = tool,
                activePopover = if (reopenBrushes) ActivePopover.BRUSHES else ActivePopover.NONE
            )
        }
    }

    fun setActionsTab(tab: ActionsTab) = _uiState.update { it.copy(actionsTab = tab) }
    fun setColorTab(tab: ColorTab) = _uiState.update { it.copy(colorTab = tab) }
    fun setHarmonyMode(mode: HarmonyMode) = _uiState.update { it.copy(harmonyMode = mode) }
    fun setBrushSet(set: BrushSetId) = _uiState.update { it.copy(selectedBrushSet = set) }

    fun selectBrush(brushId: String) {
        _uiState.update { state ->
            val brush = state.brushes.firstOrNull { it.id == brushId } ?: return@update state
            state.copy(
                activeBrushId = brush.id,
                brushSizeFraction = brush.defaultSizeFraction,
                brushOpacity = brush.defaultOpacity
            )
        }
    }

    fun updateActiveBrushParam(transform: (StudioBrush) -> StudioBrush) {
        _uiState.update { state ->
            state.copy(
                brushes = state.brushes.map { b ->
                    if (b.id == state.activeBrushId) transform(b) else b
                }
            )
        }
    }

    fun setBrushSizeFraction(value: Float) = _uiState.update { it.copy(brushSizeFraction = value.coerceIn(0.01f, 1f)) }
    fun setBrushOpacity(value: Float) = _uiState.update { it.copy(brushOpacity = value.coerceIn(0.05f, 1f)) }

    fun saveSizeMemoryNotch() {
        val current = _uiState.value.brushSizeFraction
        _uiState.update { state ->
            val updated = (state.sizeMemoryNotches + current).takeLast(4)
            state.copy(sizeMemoryNotches = updated)
        }
        showToast("Size Notch Saved (${(current * 100).toInt()}%)")
    }

    fun setActiveColor(argb: Long) {
        _uiState.update { state ->
            if (state.activeColorArgb == argb) state
            else state.copy(previousColorArgb = state.activeColorArgb, activeColorArgb = argb)
        }
    }

    fun addCustomSwatch(argb: Long) {
        _uiState.update { state ->
            val updated = state.colorPalettes.map { pal ->
                if (pal.id == state.activePaletteId) pal.copy(swatches = (pal.swatches + argb).distinct().takeLast(30))
                else pal
            }
            state.copy(colorPalettes = updated)
        }
        showToast("Swatch Added")
    }

    fun removeCustomSwatch(paletteId: String, argb: Long) {
        _uiState.update { state ->
            val updated = state.colorPalettes.map { pal ->
                if (pal.id == paletteId && pal.swatches.size > 1) pal.copy(swatches = pal.swatches.filterNot { it == argb })
                else pal
            }
            state.copy(colorPalettes = updated)
        }
    }

    fun selectPalette(paletteId: String) = _uiState.update { it.copy(activePaletteId = paletteId) }

    // ──────────────────────────────────────────────
    // REAL PIXEL DRAWING, SMUDGING & QUICKSHAPE
    // ──────────────────────────────────────────────

    fun beginStroke(canvasX: Float, canvasY: Float, pressure: Float) {
        val state = _uiState.value
        val frame = state.activeFrame ?: return
        val layer = state.activeLayer ?: return
        if (layer.isLocked || state.selectedTrack?.isLocked == true) {
            showToast("Layer is Locked")
            return
        }
        if (state.activePopover != ActivePopover.NONE) dismissPopover()

        val w = state.project.resolution.widthPx
        val h = state.project.resolution.heightPx
        val bmp = bitmapStore.getOrCreate(frame.id, layer.id, w, h)
        preStrokeBackup?.recycle()
        preStrokeBackup = bmp.copy(Bitmap.Config.ARGB_8888, true)

        val (localX, localY) = stageToLocal(canvasX, canvasY, state)
        val sample = BrushRenderEngine.LiveStrokeSample(localX, localY, pressure.coerceIn(0.2f, 1.3f), 0f)
        rawStrokeSamples.clear()
        rawStrokeSamples += sample
        lastStabilizedSample = sample
        lastStrokeTimeNanos = System.nanoTime()

        when (state.primaryTool) {
            PrimaryTool.BRUSH, PrimaryTool.ERASER -> {
                BrushRenderEngine.drawSegment(
                    targetBitmap = bmp,
                    p0 = sample,
                    p1 = sample,
                    brush = state.activeBrush,
                    sizeFraction = state.brushSizeFraction,
                    opacity = state.brushOpacity,
                    colorArgb = state.activeColorArgb.toInt(),
                    isEraser = state.primaryTool == PrimaryTool.ERASER,
                    alphaLock = layer.alphaLock,
                    guideConfig = state.project.drawingGuide,
                    selectionMask = selectionMaskBitmap
                )
            }
            PrimaryTool.SMUDGE -> Unit
        }
        refreshComposite()
    }

    fun continueStroke(canvasX: Float, canvasY: Float, pressure: Float) {
        val state = _uiState.value
        val frame = state.activeFrame ?: return
        val layer = state.activeLayer ?: return
        val prev = lastStabilizedSample ?: return
        val bmp = bitmapStore.getExisting(frame.id, layer.id) ?: return

        val now = System.nanoTime()
        val dtSec = ((now - lastStrokeTimeNanos) / 1_000_000_000.0).toFloat().coerceAtLeast(0.004f)
        lastStrokeTimeNanos = now

        val (localX, localY) = stageToLocal(canvasX, canvasY, state)
        val (sx, sy) = BrushRenderEngine.stabilizePoint(
            prevX = prev.x,
            prevY = prev.y,
            rawX = localX,
            rawY = localY,
            streamline = state.activeBrush.streamline
        )
        val dist = kotlin.math.hypot(sx - prev.x, sy - prev.y)
        val velocity = dist / dtSec
        val next = BrushRenderEngine.LiveStrokeSample(sx, sy, pressure.coerceIn(0.2f, 1.3f), velocity)
        rawStrokeSamples += next

        when (state.primaryTool) {
            PrimaryTool.BRUSH, PrimaryTool.ERASER -> {
                BrushRenderEngine.drawSegment(
                    targetBitmap = bmp,
                    p0 = prev,
                    p1 = next,
                    brush = state.activeBrush,
                    sizeFraction = state.brushSizeFraction,
                    opacity = state.brushOpacity,
                    colorArgb = state.activeColorArgb.toInt(),
                    isEraser = state.primaryTool == PrimaryTool.ERASER,
                    alphaLock = layer.alphaLock,
                    guideConfig = state.project.drawingGuide,
                    selectionMask = selectionMaskBitmap
                )
            }
            PrimaryTool.SMUDGE -> {
                BrushRenderEngine.smudgeSegment(
                    targetBitmap = bmp,
                    p0 = prev,
                    p1 = next,
                    brush = state.activeBrush,
                    sizeFraction = state.brushSizeFraction,
                    opacity = state.brushOpacity,
                    alphaLock = layer.alphaLock,
                    guideConfig = state.project.drawingGuide,
                    selectionMask = selectionMaskBitmap
                )
            }
        }
        lastStabilizedSample = next
        refreshComposite()
    }

    fun triggerQuickShapeIfEligible() {
        val state = _uiState.value
        if (state.primaryTool != PrimaryTool.BRUSH) return
        val frame = state.activeFrame ?: return
        val layer = state.activeLayer ?: return
        val backup = preStrokeBackup ?: return
        if (rawStrokeSamples.size < 6) return

        // Restore pre-stroke buffer and render crisp snapped geometric shape
        val restored = backup.copy(Bitmap.Config.ARGB_8888, true)
        val label = BrushRenderEngine.trySnapQuickShape(
            targetBitmap = restored,
            rawPoints = rawStrokeSamples.toList(),
            brush = state.activeBrush,
            sizeFraction = state.brushSizeFraction,
            opacity = state.brushOpacity,
            colorArgb = state.activeColorArgb.toInt(),
            alphaLock = layer.alphaLock,
            guideConfig = state.project.drawingGuide,
            selectionMask = selectionMaskBitmap
        )
        if (label != null) {
            bitmapStore.putBitmap(frame.id, layer.id, restored)
            refreshComposite()
            showToast(label)
        } else {
            restored.recycle()
        }
    }

    fun endStroke() {
        val state = _uiState.value
        val frame = state.activeFrame
        val layer = state.activeLayer
        val backup = preStrokeBackup
        if (frame != null && layer != null && backup != null) {
            val label = when (state.primaryTool) {
                PrimaryTool.BRUSH -> "Brush Stroke"
                PrimaryTool.SMUDGE -> "Smudge"
                PrimaryTool.ERASER -> "Eraser"
            }
            pushHistory(label, frame.id, layer.id, backup)
            preStrokeBackup = null
            refreshComposite(recordTimeLapse = true)
            scheduleAutoSave()
        }
        rawStrokeSamples.clear()
        lastStabilizedSample = null
    }

    // ──────────────────────────────────────────────
    // COLORDROP FLOOD FILL & EYEDROPPER LOUPE
    // ──────────────────────────────────────────────

    fun updateColorDropDrag(
        active: Boolean,
        screenX: Float,
        screenY: Float,
        canvasX: Float = -1f,
        canvasY: Float = -1f
    ) {
        if (!active) {
            colorDropHoldJob?.cancel()
            colorDropHoldJob = null
            // Restore backup if cancelled mid-threshold adjustment
            val backup = colorDropBackupBitmap
            if (backup != null) {
                val state = _uiState.value
                val frame = state.activeFrame
                val layer = state.activeLayer
                if (frame != null && layer != null) {
                    bitmapStore.putBitmap(frame.id, layer.id, backup)
                    refreshComposite(recordTimeLapse = false)
                }
                colorDropBackupBitmap = null
            }
            _uiState.update {
                it.copy(
                    colorDrop = it.colorDrop.copy(
                        isDragging = false,
                        isAdjustingThreshold = false,
                        hoveredSplitZoneKey = null
                    )
                )
            }
            return
        }

        val state = _uiState.value
        val cd = state.colorDrop
        val bg = state.project.backgroundStyle
        val w = state.project.resolution.widthPx.toFloat()
        val h = state.project.resolution.heightPx.toFloat()
        val isSplitDropActive = (bg.mode == BackgroundMode.SPLIT_ZONES || state.editingSplitLines) &&
            bg.splitConfig.lines.isNotEmpty() &&
            canvasX in 0f..w && canvasY in 0f..h
        val hoveredZone = if (isSplitDropActive) {
            SplitCanvasEngine.findZoneKeyAt(bg.splitConfig.lines, canvasX, canvasY, w, h)
        } else null

        if (cd.isAdjustingThreshold) {
            val deltaX = screenX - colorDropThresholdStartX
            val newThreshold = (colorDropThresholdBase + deltaX / 420f).coerceIn(0.02f, 0.95f)
            _uiState.update {
                it.copy(
                    prefs = it.prefs.copy(colorDropThreshold = newThreshold),
                    colorDrop = it.colorDrop.copy(
                        isDragging = true,
                        screenX = screenX,
                        screenY = screenY,
                        canvasX = canvasX,
                        canvasY = canvasY,
                        hoveredSplitZoneKey = hoveredZone,
                        threshold = newThreshold
                    )
                )
            }
            applyLiveColorDropPreview(newThreshold)
            return
        }

        val movedDist = kotlin.math.hypot(
            (screenX - colorDropLastScreenX).toDouble(),
            (screenY - colorDropLastScreenY).toDouble()
        ).toFloat()

        if (!cd.isDragging || movedDist > 16f) {
            colorDropLastScreenX = screenX
            colorDropLastScreenY = screenY
            colorDropHoldJob?.cancel()
            // Hold 300ms over a paintable region (not a split zone) to reveal live ColorDrop Threshold slider HUD
            if (!isSplitDropActive && screenY > 90f && canvasX in 0f..w && canvasY in 0f..h) {
                colorDropHoldJob = viewModelScope.launch {
                    delay(300L)
                    enterLiveColorDropThresholdMode(screenX, canvasX, canvasY)
                }
            }
        }

        _uiState.update {
            it.copy(
                colorDrop = it.colorDrop.copy(
                    isDragging = true,
                    screenX = screenX,
                    screenY = screenY,
                    canvasX = canvasX,
                    canvasY = canvasY,
                    hoveredSplitZoneKey = hoveredZone,
                    threshold = it.prefs.colorDropThreshold
                )
            )
        }
    }

    private fun enterLiveColorDropThresholdMode(screenX: Float, canvasX: Float, canvasY: Float) {
        val state = _uiState.value
        if (!state.colorDrop.isDragging) return
        val frame = state.activeFrame ?: return
        val layer = state.activeLayer ?: return
        if (layer.isLocked) return

        val w = state.project.resolution.widthPx
        val h = state.project.resolution.heightPx
        val bmp = bitmapStore.getOrCreate(frame.id, layer.id, w, h)
        val (localX, localY) = stageToLocal(canvasX, canvasY, state)
        colorDropBackupBitmap = bmp.copy(Bitmap.Config.ARGB_8888, true)
        colorDropAnchorCanvasX = localX
        colorDropAnchorCanvasY = localY
        colorDropThresholdStartX = screenX
        colorDropThresholdBase = state.prefs.colorDropThreshold

        _uiState.update {
            it.copy(
                colorDrop = it.colorDrop.copy(
                    isAdjustingThreshold = true,
                    threshold = colorDropThresholdBase
                )
            )
        }
        applyLiveColorDropPreview(colorDropThresholdBase)
    }

    private fun applyLiveColorDropPreview(threshold: Float) {
        val backup = colorDropBackupBitmap ?: return
        val state = _uiState.value
        val frame = state.activeFrame ?: return
        val layer = state.activeLayer ?: return
        val w = state.project.resolution.widthPx
        val h = state.project.resolution.heightPx
        val bmp = bitmapStore.getOrCreate(frame.id, layer.id, w, h)
        val c = Canvas(bmp)
        c.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        c.drawBitmap(backup, 0f, 0f, null)

        PixelOpsEngine.floodFill(
            bitmap = bmp,
            startX = colorDropAnchorCanvasX.toInt(),
            startY = colorDropAnchorCanvasY.toInt(),
            fillColor = state.activeColorArgb.toInt(),
            threshold = threshold,
            alphaLock = layer.alphaLock,
            selectionMask = selectionMaskBitmap
        )
        refreshComposite(recordTimeLapse = false)
    }

    fun setColorDropThreshold(threshold: Float) {
        val clamped = threshold.coerceIn(0.02f, 0.95f)
        _uiState.update {
            it.copy(
                prefs = it.prefs.copy(colorDropThreshold = clamped),
                colorDrop = it.colorDrop.copy(threshold = clamped)
            )
        }
    }

    fun executeColorDropAt(canvasX: Float, canvasY: Float) {
        colorDropHoldJob?.cancel()
        colorDropHoldJob = null
        val state = _uiState.value
        val w = state.project.resolution.widthPx
        val h = state.project.resolution.heightPx
        val bg = state.project.backgroundStyle

        // 1. Smart Canvas Split Zone Drop: fills ONLY the targeted split zone cleanly with anti-aliased edges!
        if ((bg.mode == BackgroundMode.SPLIT_ZONES || state.editingSplitLines) &&
            bg.splitConfig.lines.isNotEmpty() &&
            canvasX in 0f..w.toFloat() && canvasY in 0f..h.toFloat()
        ) {
            val zoneKey = SplitCanvasEngine.findZoneKeyAt(bg.splitConfig.lines, canvasX, canvasY, w.toFloat(), h.toFloat())
            pushHistory("Fill Split Zone", null, null, null)
            _uiState.update { st ->
                val curBg = st.project.backgroundStyle
                val nextSplit = curBg.splitConfig.copy(
                    enabled = true,
                    zoneColors = curBg.splitConfig.zoneColors + (zoneKey to st.activeColorArgb)
                )
                st.copy(
                    project = st.project.copy(
                        backgroundStyle = curBg.copy(
                            mode = BackgroundMode.SPLIT_ZONES,
                            splitConfig = nextSplit
                        )
                    ),
                    colorDrop = st.colorDrop.copy(
                        isDragging = false,
                        isAdjustingThreshold = false,
                        hoveredSplitZoneKey = null
                    )
                )
            }
            refreshComposite(recordTimeLapse = true)
            showToast("Filled Split Zone")
            scheduleAutoSave()
            return
        }

        // 2. Vector Shape Track Drop: instantly recolors live Vector Shape fill!
        val selTrack = state.selectedTrack
        if (selTrack != null && selTrack.type == TrackType.VECTOR_SHAPE && selTrack.vectorShape != null) {
            pushHistory("ColorDrop Shape", null, null, null)
            _uiState.update { st ->
                st.copy(
                    project = st.project.copy(
                        tracks = st.project.tracks.map { t ->
                            if (t.id == selTrack.id && t.vectorShape != null) {
                                t.copy(vectorShape = t.vectorShape.copy(fillColorArgb = st.activeColorArgb))
                            } else t
                        }
                    ),
                    colorDrop = st.colorDrop.copy(isDragging = false, isAdjustingThreshold = false, hoveredSplitZoneKey = null)
                )
            }
            refreshComposite(recordTimeLapse = true)
            showToast("Filled Vector Shape")
            scheduleAutoSave()
            return
        }

        // 3. Drawing Layer Flood-Fill (falls back to Background Solid Color if no drawing layer is active)
        val frame = state.activeFrame
        val layer = state.activeLayer
        if (frame == null || layer == null) {
            setBackgroundSolidColor(state.activeColorArgb)
            _uiState.update { it.copy(colorDrop = it.colorDrop.copy(isDragging = false, isAdjustingThreshold = false, hoveredSplitZoneKey = null)) }
            return
        }
        if (layer.isLocked) {
            _uiState.update { it.copy(colorDrop = it.colorDrop.copy(isDragging = false, isAdjustingThreshold = false, hoveredSplitZoneKey = null)) }
            showToast("Layer is Locked")
            return
        }

        val liveBackup = colorDropBackupBitmap
        if (state.colorDrop.isAdjustingThreshold && liveBackup != null) {
            colorDropBackupBitmap = null
            pushHistory("ColorDrop", frame.id, layer.id, liveBackup)
            _uiState.update {
                it.copy(colorDrop = it.colorDrop.copy(isDragging = false, isAdjustingThreshold = false, hoveredSplitZoneKey = null))
            }
            refreshComposite(recordTimeLapse = true)
            showToast("ColorDrop (${(state.prefs.colorDropThreshold * 100).toInt()}%)")
            scheduleAutoSave()
            return
        }

        val bmp = bitmapStore.getOrCreate(frame.id, layer.id, w, h)
        val backup = bmp.copy(Bitmap.Config.ARGB_8888, true)
        val (localX, localY) = stageToLocal(canvasX, canvasY, state)

        PixelOpsEngine.floodFill(
            bitmap = bmp,
            startX = localX.toInt(),
            startY = localY.toInt(),
            fillColor = state.activeColorArgb.toInt(),
            threshold = state.prefs.colorDropThreshold,
            alphaLock = layer.alphaLock,
            selectionMask = selectionMaskBitmap
        )
        pushHistory("ColorDrop", frame.id, layer.id, backup)
        _uiState.update {
            it.copy(colorDrop = it.colorDrop.copy(isDragging = false, isAdjustingThreshold = false, hoveredSplitZoneKey = null))
        }
        refreshComposite(recordTimeLapse = true)
        showToast("ColorDrop (${(state.prefs.colorDropThreshold * 100).toInt()}%)")
        scheduleAutoSave()
    }

    fun sampleEyedropperAt(screenX: Float, screenY: Float, canvasX: Float, canvasY: Float, commit: Boolean = false) {
        val stage = _uiState.value.stageBitmap ?: return
        val ix = canvasX.toInt().coerceIn(0, stage.width - 1)
        val iy = canvasY.toInt().coerceIn(0, stage.height - 1)
        val sampled = stage.getPixel(ix, iy).toLong() and 0xFFFFFFFFL

        _uiState.update { state ->
            state.copy(
                eyedropper = state.eyedropper.copy(
                    isVisible = !commit,
                    screenX = screenX,
                    screenY = screenY,
                    sampledColorArgb = sampled,
                    previousColorArgb = state.activeColorArgb
                ),
                activeColorArgb = if (commit) sampled else state.activeColorArgb,
                previousColorArgb = if (commit) state.activeColorArgb else state.previousColorArgb
            )
        }
        if (commit) {
            showToast("Color Picked")
        }
    }

    fun dismissEyedropper() {
        _uiState.update { it.copy(eyedropper = it.eyedropper.copy(isVisible = false)) }
    }

    // ──────────────────────────────────────────────
    // LAYERS MANAGEMENT
    // ──────────────────────────────────────────────

    fun selectLayer(layerId: String) {
        enforceStateGuard()
        _uiState.update { it.copy(selectedLayerId = layerId) }
    }

    fun addLayer() {
        enforceStateGuard()
        val state = _uiState.value
        val track = state.selectedTrack ?: return
        val frame = state.activeFrame ?: return
        val newLayerId = "l_${UUID.randomUUID().toString().take(8)}"
        val newLayer = Layer(id = newLayerId, name = "Layer ${frame.layers.size + 1}")
        bitmapStore.getOrCreate(frame.id, newLayerId, state.project.resolution.widthPx, state.project.resolution.heightPx)

        pushHistory("Add Layer", null, null, null)
        mutateFrame(track.id, frame.id) { f -> f.copy(layers = f.layers + newLayer) }
        _uiState.update { it.copy(selectedLayerId = newLayerId) }
        refreshComposite()
        showToast("Layer Added")
    }

    fun duplicateLayer(layerId: String) {
        enforceStateGuard()
        val state = _uiState.value
        val track = state.selectedTrack ?: return
        val frame = state.activeFrame ?: return
        val src = frame.layers.firstOrNull { it.id == layerId } ?: return
        val copyId = "l_${UUID.randomUUID().toString().take(8)}"
        bitmapStore.duplicateLayer(frame.id, src.id, frame.id, copyId, state.project.resolution.widthPx, state.project.resolution.heightPx)

        pushHistory("Duplicate Layer", null, null, null)
        mutateFrame(track.id, frame.id) { f ->
            val idx = f.layers.indexOfFirst { it.id == layerId }
            val next = f.layers.toMutableList()
            next.add((idx + 1).coerceAtMost(next.size), src.copy(id = copyId, name = "${src.name} Copy"))
            f.copy(layers = next)
        }
        _uiState.update { it.copy(selectedLayerId = copyId) }
        refreshComposite()
        showToast("Layer Duplicated")
    }

    fun deleteLayer(layerId: String) {
        enforceStateGuard()
        val state = _uiState.value
        val track = state.selectedTrack ?: return
        val frame = state.activeFrame ?: return
        if (frame.layers.size <= 1) {
            clearLayer(layerId)
            return
        }
        pushHistory("Delete Layer", frame.id, layerId, bitmapStore.getExisting(frame.id, layerId)?.copy(Bitmap.Config.ARGB_8888, true))
        bitmapStore.removeLayer(frame.id, layerId)
        mutateFrame(track.id, frame.id) { f -> f.copy(layers = f.layers.filterNot { it.id == layerId }) }
        _uiState.update { st -> st.copy(selectedLayerId = st.activeFrame?.layers?.lastOrNull()?.id) }
        refreshComposite()
        showToast("Layer Deleted")
    }

    fun clearLayer(layerId: String) {
        enforceStateGuard()
        val state = _uiState.value
        val frame = state.activeFrame ?: return
        val backup = bitmapStore.getExisting(frame.id, layerId)?.copy(Bitmap.Config.ARGB_8888, true)
        pushHistory("Clear Layer", frame.id, layerId, backup)
        bitmapStore.clearLayer(frame.id, layerId, state.project.resolution.widthPx, state.project.resolution.heightPx)
        refreshComposite(recordTimeLapse = true)
        showToast("Layer Cleared")
    }

    fun mergeDownLayer(layerId: String) {
        enforceStateGuard()
        val state = _uiState.value
        val track = state.selectedTrack ?: return
        val frame = state.activeFrame ?: return
        val idx = frame.layers.indexOfFirst { it.id == layerId }
        if (idx <= 0) {
            showToast("No Layer Below to Merge")
            return
        }
        val upper = frame.layers[idx]
        val lower = frame.layers[idx - 1]
        val backup = bitmapStore.getExisting(frame.id, lower.id)?.copy(Bitmap.Config.ARGB_8888, true)
        pushHistory("Merge Down", frame.id, lower.id, backup)
        bitmapStore.mergeDown(frame.id, upper, lower, state.project.resolution.widthPx, state.project.resolution.heightPx)
        mutateFrame(track.id, frame.id) { f -> f.copy(layers = f.layers.filterNot { it.id == upper.id }) }
        _uiState.update { it.copy(selectedLayerId = lower.id) }
        refreshComposite(recordTimeLapse = true)
        showToast("Merged Down")
    }

    fun toggleLayerVisibility(layerId: String) {
        mutateLayer(layerId) { it.copy(isVisible = !it.isVisible) }
        refreshComposite()
    }

    fun toggleLayerAlphaLock(layerId: String) {
        var enabled = false
        mutateLayer(layerId) { enabled = !it.alphaLock; it.copy(alphaLock = enabled) }
        showToast(if (enabled) "Alpha Lock On" else "Alpha Lock Off")
    }

    fun toggleLayerClippingMask(layerId: String) {
        var enabled = false
        mutateLayer(layerId) { enabled = !it.isClippingMask; it.copy(isClippingMask = enabled) }
        refreshComposite()
        showToast(if (enabled) "Clipping Mask On" else "Clipping Mask Off")
    }

    fun setLayerOpacity(layerId: String, opacity: Float) {
        mutateLayer(layerId) { it.copy(opacity = opacity.coerceIn(0f, 1f)) }
        refreshComposite()
    }

    fun setLayerBlendMode(layerId: String, blendMode: StudioBlendMode) {
        mutateLayer(layerId) { it.copy(blendMode = blendMode) }
        refreshComposite()
        showToast("Blend: ${blendMode.displayName}")
    }

    private fun mutateLayer(layerId: String, transform: (Layer) -> Layer) {
        val track = _uiState.value.selectedTrack ?: return
        val frame = _uiState.value.activeFrame ?: return
        mutateFrame(track.id, frame.id) { f ->
            f.copy(layers = f.layers.map { if (it.id == layerId) transform(it) else it })
        }
    }

    private fun mutateFrame(trackId: String, frameId: String, transform: (Frame) -> Frame) {
        _uiState.update { state ->
            state.copy(
                project = state.project.copy(
                    tracks = state.project.tracks.map { t ->
                        if (t.id != trackId) t
                        else t.copy(frames = t.frames.map { if (it.id == frameId) transform(it) else it })
                    }
                )
            )
        }
        scheduleAutoSave()
    }

    // ──────────────────────────────────────────────
    // SELECTION ENGINE (RECT, LASSO, MAGIC WAND)
    // ──────────────────────────────────────────────

    fun toggleSelectionMode() {
        val st = _uiState.value
        if (st.secondaryMode == SecondaryMode.SELECTION) {
            _uiState.update { it.copy(secondaryMode = SecondaryMode.NONE) }
            return
        }
        enforceStateGuard(keepSelection = true)
        val frame = st.activeFrame ?: return
        val layer = st.activeLayer ?: return
        val existing = st.selectionSession ?: SelectionSession(frame.id, layer.id)
        _uiState.update {
            it.copy(
                secondaryMode = SecondaryMode.SELECTION,
                activePopover = ActivePopover.NONE,
                selectionSession = existing.copy(targetFrameId = frame.id, targetLayerId = layer.id)
            )
        }
    }

    fun setSelectionShape(shape: SelectionShape) {
        _uiState.update { it.copy(selectionSession = it.selectionSession?.copy(shape = shape)) }
    }

    fun setSelectionTolerance(tol: Float) {
        _uiState.update { it.copy(selectionSession = it.selectionSession?.copy(tolerance = tol.coerceIn(0.05f, 0.9f))) }
    }

    fun updateSelectionRect(left: Float, top: Float, right: Float, bottom: Float, commitMask: Boolean) {
        val st = _uiState.value
        val sess = st.selectionSession ?: return
        val w = st.project.resolution.widthPx
        val h = st.project.resolution.heightPx
        val (l0, t0) = stageToLocal(left, top, st)
        val (r0, b0) = stageToLocal(right, bottom, st)
        if (commitMask) {
            selectionMaskBitmap?.recycle()
            selectionMaskBitmap = PixelOpsEngine.buildRectangleMask(w, h, l0, t0, r0, b0)
            updateSelectionOverlayFromMask()
        }
        _uiState.update {
            it.copy(
                selectionSession = sess.copy(
                    rectLeft = l0, rectTop = t0, rectRight = r0, rectBottom = b0,
                    hasMask = commitMask || sess.hasMask
                ),
                renderRevision = it.renderRevision + 1L
            )
        }
    }

    fun updateSelectionLasso(points: List<Pair<Float, Float>>, commitMask: Boolean) {
        val st = _uiState.value
        val sess = st.selectionSession ?: return
        val w = st.project.resolution.widthPx
        val h = st.project.resolution.heightPx
        val localPoints = points.map { (px, py) -> stageToLocal(px, py, st) }
        if (commitMask && localPoints.size >= 3) {
            selectionMaskBitmap?.recycle()
            selectionMaskBitmap = PixelOpsEngine.buildLassoMask(w, h, localPoints)
            updateSelectionOverlayFromMask()
        }
        _uiState.update {
            it.copy(
                selectionSession = sess.copy(lassoPoints = localPoints, hasMask = commitMask || sess.hasMask),
                renderRevision = it.renderRevision + 1L
            )
        }
    }

    fun triggerMagicWandAt(canvasX: Float, canvasY: Float) {
        val st = _uiState.value
        val sess = st.selectionSession ?: return
        val frame = st.activeFrame ?: return
        val layer = st.activeLayer ?: return
        val bmp = bitmapStore.getOrCreate(frame.id, layer.id, st.project.resolution.widthPx, st.project.resolution.heightPx)
        val (localX, localY) = stageToLocal(canvasX, canvasY, st)
        selectionMaskBitmap?.recycle()
        selectionMaskBitmap = PixelOpsEngine.buildMagicWandMask(bmp, localX.toInt(), localY.toInt(), sess.tolerance)
        _uiState.update { it.copy(selectionSession = sess.copy(hasMask = true)) }
        updateSelectionOverlayFromMask()
        showToast("Automatic Selection")
    }

    fun invertSelection() {
        val mask = selectionMaskBitmap ?: return
        val inverted = PixelOpsEngine.invertMask(mask)
        mask.recycle()
        selectionMaskBitmap = inverted
        _uiState.update { it.copy(selectionSession = it.selectionSession?.copy(isInverted = !(it.selectionSession.isInverted))) }
        updateSelectionOverlayFromMask()
        showToast("Selection Inverted")
    }

    fun featherSelection(radiusPx: Float) {
        val mask = selectionMaskBitmap ?: return
        val feathered = PixelOpsEngine.featherMask(mask, radiusPx)
        mask.recycle()
        selectionMaskBitmap = feathered
        _uiState.update { it.copy(selectionSession = it.selectionSession?.copy(featherPx = radiusPx)) }
        updateSelectionOverlayFromMask()
        showToast("Feathered ${radiusPx.toInt()}px")
    }

    fun copySelection(copyMergedCanvas: Boolean = false) {
        val st = _uiState.value
        val source = if (copyMergedCanvas) {
            st.stageBitmap ?: return
        } else {
            val f = st.activeFrame ?: return
            val l = st.activeLayer ?: return
            bitmapStore.getExisting(f.id, l.id) ?: return
        }
        clipboardBitmap?.recycle()
        clipboardBitmap = PixelOpsEngine.copyMaskedPixels(source, if (copyMergedCanvas) null else selectionMaskBitmap)
        _uiState.update { it.copy(hasClipboardBitmap = true) }
        showToast(if (copyMergedCanvas) "Copied Canvas" else "Copied Selection")
    }

    fun cutSelection() {
        copySelection(copyMergedCanvas = false)
        clearSelectedPixels()
    }

    fun pasteClipboardToNewLayer() {
        val clip = clipboardBitmap ?: run { showToast("Clipboard Empty"); return }
        enforceStateGuard()
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        val frame = st.activeFrame ?: return
        val newLayerId = "l_paste_${UUID.randomUUID().toString().take(6)}"
        bitmapStore.putBitmap(frame.id, newLayerId, clip.copy(Bitmap.Config.ARGB_8888, true))
        pushHistory("Paste", null, null, null)
        mutateFrame(track.id, frame.id) { f -> f.copy(layers = f.layers + Layer(id = newLayerId, name = "Inserted Layer")) }
        _uiState.update { it.copy(selectedLayerId = newLayerId) }
        refreshComposite(recordTimeLapse = true)
        showToast("Pasted to New Layer")
    }

    fun clearSelectedPixels() {
        val st = _uiState.value
        val frame = st.activeFrame ?: return
        val layer = st.activeLayer ?: return
        val bmp = bitmapStore.getExisting(frame.id, layer.id) ?: return
        val backup = bmp.copy(Bitmap.Config.ARGB_8888, true)
        val mask = selectionMaskBitmap
        if (mask != null) {
            PixelOpsEngine.clearMaskedPixels(bmp, mask)
        } else {
            bmp.eraseColor(Color.TRANSPARENT)
        }
        pushHistory("Clear", frame.id, layer.id, backup)
        refreshComposite(recordTimeLapse = true)
        showToast("Cleared")
    }

    fun deselect() {
        selectionMaskBitmap?.recycle()
        selectionMaskBitmap = null
        val oldOverlay = _uiState.value.selectionOverlayBitmap
        _uiState.update {
            it.copy(
                selectionSession = null,
                selectionOverlayBitmap = null,
                secondaryMode = if (it.secondaryMode == SecondaryMode.SELECTION) SecondaryMode.NONE else it.secondaryMode,
                renderRevision = it.renderRevision + 1L
            )
        }
        oldOverlay?.recycle()
        showToast("Deselected")
    }

    // ──────────────────────────────────────────────
    // TRANSFORM & 5x5 WARP ENGINE (HALF-RES PROXY ON DRAG)
    // ──────────────────────────────────────────────

    fun startTransformMode() {
        val st = _uiState.value
        if (st.secondaryMode == SecondaryMode.TRANSFORM) {
            applyTransform()
            return
        }
        enforceStateGuard(keepSelection = true)
        val frame = st.activeFrame ?: return
        val layer = st.activeLayer ?: return
        val w = st.project.resolution.widthPx
        val h = st.project.resolution.heightPx
        val src = bitmapStore.getOrCreate(frame.id, layer.id, w, h)
        modalSourceBitmap?.recycle()
        modalSourceBitmap = src.copy(Bitmap.Config.ARGB_8888, true)
        modalPreviewBitmap?.recycle()
        modalPreviewBitmap = src.copy(Bitmap.Config.ARGB_8888, true)

        _uiState.update {
            it.copy(
                secondaryMode = SecondaryMode.TRANSFORM,
                activePopover = ActivePopover.NONE,
                transformSession = TransformSession(targetFrameId = frame.id, targetLayerId = layer.id)
            )
        }
        refreshComposite()
    }

    fun setTransformMode(mode: TransformMode) {
        _uiState.update { it.copy(transformSession = it.transformSession?.copy(mode = mode)) }
        recomputeTransformPreview(useHalfRes = false)
    }

    fun updateTransformGesture(dx: Float, dy: Float, scaleDelta: Float = 1f, rotDelta: Float = 0f, isDragging: Boolean = true) {
        val (ldx, ldy) = stageDeltaToLocal(dx, dy)
        _uiState.update { st ->
            val cur = st.transformSession ?: return@update st
            st.copy(
                transformSession = cur.copy(
                    translateX = cur.translateX + ldx,
                    translateY = cur.translateY + ldy,
                    scaleX = (cur.scaleX * scaleDelta).coerceIn(0.1f, 5f),
                    scaleY = (cur.scaleY * scaleDelta).coerceIn(0.1f, 5f),
                    rotationDegrees = (cur.rotationDegrees + rotDelta) % 360f,
                    isModified = true
                )
            )
        }
        recomputeTransformPreview(useHalfRes = isDragging)
    }

    fun dragWarpMeshNode(nodeIndex: Int, dx: Float, dy: Float, isDragging: Boolean) {
        val (ldx, ldy) = stageDeltaToLocal(dx, dy)
        _uiState.update { st ->
            val cur = st.transformSession ?: return@update st
            val updated = cur.warpMeshOffsets.toMutableList()
            if (nodeIndex in updated.indices) {
                val old = updated[nodeIndex]
                updated[nodeIndex] = (old.first + ldx) to (old.second + ldy)
            }
            st.copy(transformSession = cur.copy(warpMeshOffsets = updated, isModified = true))
        }
        recomputeTransformPreview(useHalfRes = isDragging)
    }

    fun dragDistortCorner(cornerIndex: Int, dx: Float, dy: Float, isDragging: Boolean) {
        val (ldx, ldy) = stageDeltaToLocal(dx, dy)
        _uiState.update { st ->
            val cur = st.transformSession ?: return@update st
            val updated = cur.distortOffsets.toMutableList()
            if (cornerIndex in updated.indices) {
                val old = updated[cornerIndex]
                updated[cornerIndex] = (old.first + ldx) to (old.second + ldy)
            }
            st.copy(transformSession = cur.copy(distortOffsets = updated, isModified = true))
        }
        recomputeTransformPreview(useHalfRes = isDragging)
    }

    fun finishTransformDragHighRes() {
        recomputeTransformPreview(useHalfRes = false)
    }

    fun flipTransform(horizontal: Boolean) {
        _uiState.update { st ->
            val cur = st.transformSession ?: return@update st
            st.copy(
                transformSession = cur.copy(
                    flipH = if (horizontal) !cur.flipH else cur.flipH,
                    flipV = if (!horizontal) !cur.flipV else cur.flipV,
                    isModified = true
                )
            )
        }
        recomputeTransformPreview(useHalfRes = false)
    }

    fun rotateTransform45() {
        _uiState.update { st ->
            val cur = st.transformSession ?: return@update st
            st.copy(transformSession = cur.copy(rotationDegrees = (cur.rotationDegrees + 45f) % 360f, isModified = true))
        }
        recomputeTransformPreview(useHalfRes = false)
    }

    private fun recomputeTransformPreview(useHalfRes: Boolean) {
        val src = modalSourceBitmap ?: return
        val session = _uiState.value.transformSession ?: return
        val rendered = PixelOpsEngine.renderTransformedBitmap(src, session, useHalfResProxy = useHalfRes)
        modalPreviewBitmap?.recycle()
        modalPreviewBitmap = rendered
        refreshComposite()
    }

    fun applyTransform() {
        val session = _uiState.value.transformSession ?: return
        commitTransformInternal(session)
        showToast("Transform Applied")
    }

    fun cancelTransform() {
        cancelModalSessionInternal()
        showToast("Transform Cancelled")
    }

    private fun commitTransformInternal(session: TransformSession) {
        val src = modalSourceBitmap
        if (src != null) {
            val finalBmp = PixelOpsEngine.renderTransformedBitmap(src, session, useHalfResProxy = false)
            pushHistory("Transform", session.targetFrameId, session.targetLayerId, src.copy(Bitmap.Config.ARGB_8888, true))
            bitmapStore.putBitmap(session.targetFrameId, session.targetLayerId, finalBmp)
        }
        clearModalBuffers()
        _uiState.update { it.copy(transformSession = null, secondaryMode = SecondaryMode.NONE) }
        refreshComposite(recordTimeLapse = true)
        scheduleAutoSave()
    }

    // ──────────────────────────────────────────────
    // ADJUSTMENTS & LIQUIFY (HALF-RES PROXY ON DRAG)
    // ──────────────────────────────────────────────

    fun startAdjustment(type: AdjustmentType) {
        enforceStateGuard(keepSelection = true)
        val st = _uiState.value
        val frame = st.activeFrame ?: return
        val layer = st.activeLayer ?: return
        val src = bitmapStore.getOrCreate(frame.id, layer.id, st.project.resolution.widthPx, st.project.resolution.heightPx)
        modalSourceBitmap?.recycle()
        modalSourceBitmap = src.copy(Bitmap.Config.ARGB_8888, true)
        modalPreviewBitmap?.recycle()
        modalPreviewBitmap = src.copy(Bitmap.Config.ARGB_8888, true)
        modalProxyBitmap?.recycle()
        modalProxyBitmap = if (type == AdjustmentType.LIQUIFY) bitmapStore.createHalfResProxy(src) else null
        selectionMaskProxyBitmap?.recycle()
        selectionMaskProxyBitmap = if (type == AdjustmentType.LIQUIFY) {
            selectionMaskBitmap?.let { mask ->
                val proxy = modalProxyBitmap
                if (proxy != null) Bitmap.createScaledBitmap(mask, proxy.width, proxy.height, true) else null
            }
        } else null
        liquifyStamps.clear()

        _uiState.update {
            it.copy(
                activePopover = ActivePopover.NONE,
                secondaryMode = if (type == AdjustmentType.LIQUIFY) SecondaryMode.LIQUIFY else SecondaryMode.ADJUSTMENT,
                adjustmentSession = AdjustmentSession(targetFrameId = frame.id, targetLayerId = layer.id, type = type)
            )
        }
        refreshComposite()
    }

    fun updateAdjustment(transform: (AdjustmentSession) -> AdjustmentSession) {
        val src = modalSourceBitmap ?: return
        _uiState.update { st ->
            val cur = st.adjustmentSession ?: return@update st
            st.copy(adjustmentSession = transform(cur).copy(isModified = true))
        }
        val updated = _uiState.value.adjustmentSession ?: return
        if (updated.type != AdjustmentType.LIQUIFY) {
            val processed = PixelOpsEngine.applyAdjustment(src, updated, selectionMaskBitmap)
            modalPreviewBitmap?.recycle()
            modalPreviewBitmap = processed
            refreshComposite()
        }
    }

    fun applyLiquifyDrag(canvasX: Float, canvasY: Float, dx: Float, dy: Float, isDragging: Boolean) {
        val state = _uiState.value
        val sess = state.adjustmentSession ?: return
        if (sess.type != AdjustmentType.LIQUIFY) return
        val proxy = modalProxyBitmap ?: modalPreviewBitmap ?: return
        val fullW = state.project.resolution.widthPx.toFloat()
        val scale = proxy.width.toFloat() / fullW
        val (localX, localY) = stageToLocal(canvasX, canvasY, state)
        val (ldx, ldy) = stageDeltaToLocal(dx, dy, state)

        liquifyStamps += LiquifyStampRecord(
            cx = localX,
            cy = localY,
            dx = ldx,
            dy = ldy,
            radius = sess.liquifySize,
            strength = sess.liquifyStrength,
            tool = sess.liquifyTool
        )

        PixelOpsEngine.applyLiquifyStamp(
            bitmap = proxy,
            cx = localX * scale,
            cy = localY * scale,
            dx = ldx * scale,
            dy = ldy * scale,
            radius = sess.liquifySize * scale,
            strength = sess.liquifyStrength,
            tool = sess.liquifyTool,
            selectionMask = selectionMaskProxyBitmap
        )

        val fullBmp = Bitmap.createScaledBitmap(proxy, state.project.resolution.widthPx, state.project.resolution.heightPx, true)
        modalPreviewBitmap?.recycle()
        modalPreviewBitmap = fullBmp
        _uiState.update { it.copy(adjustmentSession = sess.copy(isModified = true)) }
        refreshComposite()
    }

    fun applyAdjustment() {
        val sess = _uiState.value.adjustmentSession ?: return
        commitAdjustmentInternal(sess)
        showToast("${sess.type.label} Applied")
    }

    fun cancelAdjustment() {
        cancelModalSessionInternal()
        showToast("Adjustment Cancelled")
    }

    private fun commitAdjustmentInternal(session: AdjustmentSession) {
        val src = modalSourceBitmap
        val preview = modalPreviewBitmap
        if (src != null && preview != null) {
            pushHistory(session.type.label, session.targetFrameId, session.targetLayerId, src.copy(Bitmap.Config.ARGB_8888, true))
            val finalBitmap = if (session.type == AdjustmentType.LIQUIFY && liquifyStamps.isNotEmpty()) {
                // Replay all liquify stamps at full native resolution so zero sharpness is lost from the drag proxy
                val fullRes = src.copy(Bitmap.Config.ARGB_8888, true)
                for (stamp in liquifyStamps) {
                    PixelOpsEngine.applyLiquifyStamp(
                        bitmap = fullRes,
                        cx = stamp.cx,
                        cy = stamp.cy,
                        dx = stamp.dx,
                        dy = stamp.dy,
                        radius = stamp.radius,
                        strength = stamp.strength,
                        tool = stamp.tool,
                        selectionMask = selectionMaskBitmap
                    )
                }
                fullRes
            } else {
                preview.copy(Bitmap.Config.ARGB_8888, true)
            }
            bitmapStore.putBitmap(session.targetFrameId, session.targetLayerId, finalBitmap)
        }
        clearModalBuffers()
        _uiState.update { it.copy(adjustmentSession = null, secondaryMode = SecondaryMode.NONE) }
        refreshComposite(recordTimeLapse = true)
        scheduleAutoSave()
    }

    private fun cancelModalSessionInternal() {
        clearModalBuffers()
        _uiState.update {
            it.copy(
                transformSession = null,
                adjustmentSession = null,
                secondaryMode = SecondaryMode.NONE
            )
        }
        refreshComposite()
    }

    private fun clearModalBuffers() {
        modalSourceBitmap?.recycle(); modalSourceBitmap = null
        modalPreviewBitmap?.recycle(); modalPreviewBitmap = null
        modalProxyBitmap?.recycle(); modalProxyBitmap = null
        selectionMaskProxyBitmap?.recycle(); selectionMaskProxyBitmap = null
        liquifyStamps.clear()
    }

    // ──────────────────────────────────────────────
    // ACTIONS (WRENCH): PHOTO, TEXT, CANVAS, GUIDES, REFERENCE, PREFS
    // ──────────────────────────────────────────────

    fun insertPhotoFromUri(uri: Uri) {
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }.getOrNull()
            } ?: run { showToast("Could not load photo"); return@launch }

            enforceStateGuard()
            val st = _uiState.value
            val track = st.selectedTrack ?: return@launch
            val frame = st.activeFrame ?: return@launch
            val w = st.project.resolution.widthPx
            val h = st.project.resolution.heightPx

            val layerBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val ratio = kotlin.math.min(w.toFloat() / decoded.width, h.toFloat() / decoded.height)
            val dw = (decoded.width * ratio).toInt()
            val dh = (decoded.height * ratio).toInt()
            val scaled = Bitmap.createScaledBitmap(decoded, dw.coerceAtLeast(1), dh.coerceAtLeast(1), true)
            Canvas(layerBmp).drawBitmap(scaled, (w - dw) * 0.5f, (h - dh) * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG))
            scaled.recycle()
            decoded.recycle()

            val newLayerId = "l_photo_${UUID.randomUUID().toString().take(6)}"
            bitmapStore.putBitmap(frame.id, newLayerId, layerBmp)
            pushHistory("Insert Photo", null, null, null)
            mutateFrame(track.id, frame.id) { f -> f.copy(layers = f.layers + Layer(id = newLayerId, name = "Inserted Photo")) }
            _uiState.update { it.copy(selectedLayerId = newLayerId, activePopover = ActivePopover.NONE) }
            refreshComposite(recordTimeLapse = true)
            startTransformMode()
            showToast("Photo Inserted — Transform Active")
        }
    }

    fun updateTextDraft(transform: (TextOverlayDraft) -> TextOverlayDraft) {
        _uiState.update { it.copy(textDraft = transform(it.textDraft)) }
    }

    fun rasterizeTextToNewLayer() {
        enforceStateGuard()
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        val frame = st.activeFrame ?: return
        val draft = st.textDraft
        val w = st.project.resolution.widthPx
        val h = st.project.resolution.heightPx

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = st.activeColorArgb.toInt()
            textSize = draft.fontSizeSp * 1.4f
            typeface = if (draft.isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textAlign = when (draft.alignment) {
                0 -> Paint.Align.LEFT
                2 -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
        }
        val x = when (draft.alignment) {
            0 -> w * 0.12f
            2 -> w * 0.88f
            else -> w * draft.normX
        }
        canvas.drawText(draft.text.ifBlank { "Dreams Studio" }, x, h * draft.normY, paint)

        val newLayerId = "l_text_${UUID.randomUUID().toString().take(6)}"
        bitmapStore.putBitmap(frame.id, newLayerId, bmp)
        pushHistory("Add Text", null, null, null)
        mutateFrame(track.id, frame.id) { f -> f.copy(layers = f.layers + Layer(id = newLayerId, name = "Text: ${draft.text.take(12)}")) }
        _uiState.update { it.copy(selectedLayerId = newLayerId, activePopover = ActivePopover.NONE) }
        refreshComposite(recordTimeLapse = true)
        showToast("Text Rasterized")
    }

    fun flipCanvas(horizontal: Boolean) {
        enforceStateGuard()
        bitmapStore.flipAllLayers(_uiState.value.project, horizontal)
        refreshComposite(recordTimeLapse = true)
        showToast(if (horizontal) "Canvas Flipped Horizontal" else "Canvas Flipped Vertical")
    }

    fun resizeCanvas(newWidth: Int, newHeight: Int, label: String) {
        enforceStateGuard()
        val proj = _uiState.value.project
        bitmapStore.resizeAllLayers(proj, newWidth, newHeight)
        _uiState.update {
            it.copy(
                project = proj.copy(resolution = CanvasResolution(newWidth, newHeight, label)),
                activePopover = ActivePopover.NONE
            )
        }
        refreshComposite()
        showToast("Resized to ${newWidth}×${newHeight}")
        scheduleAutoSave()
    }

    fun updateDrawingGuide(transform: (DrawingGuideConfig) -> DrawingGuideConfig) {
        _uiState.update { st ->
            st.copy(project = st.project.copy(drawingGuide = transform(st.project.drawingGuide)))
        }
    }

    fun toggleReferenceWindow() {
        _uiState.update { st ->
            st.copy(referenceWindow = st.referenceWindow.copy(isVisible = !st.referenceWindow.isVisible))
        }
    }

    fun updateReferenceWindow(transform: (ReferenceWindowState) -> ReferenceWindowState) {
        _uiState.update { st -> st.copy(referenceWindow = transform(st.referenceWindow)) }
    }

    fun loadReferenceImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            } ?: return@launch
            referenceImageBitmap?.recycle()
            referenceImageBitmap = bmp
            _uiState.update {
                it.copy(referenceWindow = it.referenceWindow.copy(isVisible = true, showCanvasOverview = false, imageUri = uri.toString()))
            }
            showToast("Reference Image Loaded")
        }
    }

    fun updatePrefs(transform: (StudioPrefs) -> StudioPrefs) {
        _uiState.update { it.copy(prefs = transform(it.prefs)) }
    }

    // ──────────────────────────────────────────────
    // STAGE CAMERA (PAN / ZOOM / TWIST / QUICK-PINCH FIT)
    // ──────────────────────────────────────────────

    fun transformStageCamera(panX: Float, panY: Float, zoomFactor: Float, rotationDeg: Float) {
        _uiState.update { st ->
            val cam = st.stageCamera
            st.copy(
                stageCamera = cam.copy(
                    panX = cam.panX + panX,
                    panY = cam.panY + panY,
                    zoom = (cam.zoom * zoomFactor).coerceIn(StageCamera.MIN_ZOOM, StageCamera.MAX_ZOOM),
                    rotationDegrees = (cam.rotationDegrees + rotationDeg) % 360f
                )
            )
        }
    }

    fun resetStageCamera() {
        _uiState.update { it.copy(stageCamera = StageCamera.Default) }
        showToast("Fit to Screen")
    }

    // ──────────────────────────────────────────────
    // NEXT-GEN ANIMATION, MOTION, PERFORM & AUDIO
    // ──────────────────────────────────────────────

    fun setTimelineSheetMode(mode: TimelineSheetMode) {
        _uiState.update { it.copy(timelineSheetMode = mode) }
    }

    fun setTimelineWorkMode(mode: TimelineWorkMode) {
        _uiState.update { it.copy(timelineWorkMode = mode) }
    }

    fun toggleAutoKey() {
        _uiState.update { it.copy(autoKeyEnabled = !it.autoKeyEnabled) }
        showToast(if (_uiState.value.autoKeyEnabled) "Auto-Key ON" else "Auto-Key OFF")
    }

    fun toggleOnionSkin() {
        _uiState.update { st ->
            val next = !st.project.onionSkin.enabled
            st.copy(project = st.project.copy(onionSkin = st.project.onionSkin.copy(enabled = next)))
        }
        refreshComposite()
        showToast(if (_uiState.value.project.onionSkin.enabled) "Onion Skin On" else "Onion Skin Off")
    }

    fun updateOnionSkinSettings(prevCount: Int, nextCount: Int, opacity: Float) {
        _uiState.update { st ->
            st.copy(
                project = st.project.copy(
                    onionSkin = st.project.onionSkin.copy(
                        previousFrameCount = prevCount.coerceIn(0, 5),
                        nextFrameCount = nextCount.coerceIn(0, 5),
                        maxOpacity = opacity.coerceIn(0.1f, 0.85f)
                    )
                )
            )
        }
        refreshComposite()
    }

    fun togglePlayback() {
        if (_uiState.value.playback.isPlaying) pausePlayback() else startPlayback()
    }

    fun startPlayback() {
        enforceStateGuard()
        if (_uiState.value.playback.isPlaying) return
        _uiState.update { it.copy(playback = it.playback.copy(isPlaying = true)) }

        // Start synced audio if available
        val audioTrack = _uiState.value.project.tracks.firstOrNull { it.type == TrackType.AUDIO }
        val clip = audioTrack?.audioClips?.firstOrNull()
        if (audioTrack != null && clip != null && !audioTrack.isMuted) {
            audioEngine.prepare(clip.sourceUri)
            val relativeFrames = (_uiState.value.playback.currentFrame - clip.startFrame).coerceAtLeast(0f)
            val posMs = ((relativeFrames / _uiState.value.project.fps) * 1000f).toInt()
            audioEngine.startSyncedAt(posMs, audioTrack.isMuted)
        }

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            var lastNanos = System.nanoTime()
            var pingPongDir = 1f
            while (isActive && _uiState.value.playback.isPlaying) {
                delay(16L)
                val now = System.nanoTime()
                val dt = ((now - lastNanos) / 1_000_000_000.0).toFloat()
                lastNanos = now

                val st = _uiState.value
                val inF = st.project.inFrame.toFloat()
                val outF = st.project.outFrame.coerceAtLeast(st.project.inFrame + 1).toFloat()
                var nextF = st.playback.currentFrame + dt * st.project.fps * pingPongDir
                var keepPlaying = true
                var loopedBack = false

                when (st.project.loopMode) {
                    LoopMode.OFF -> {
                        if (nextF >= outF) {
                            nextF = outF
                            keepPlaying = false
                        }
                    }
                    LoopMode.LOOP -> {
                        if (nextF > outF) {
                            nextF = inF
                            loopedBack = true
                        }
                    }
                    LoopMode.PING_PONG -> {
                        if (nextF >= outF) { nextF = outF; pingPongDir = -1f }
                        else if (nextF <= inF) { nextF = inF; pingPongDir = 1f }
                    }
                }

                _uiState.update { cur ->
                    cur.copy(playback = cur.playback.copy(currentFrame = nextF, isPlaying = keepPlaying))
                }
                refreshComposite()
                if (loopedBack) {
                    val curAudioTrack = st.project.tracks.firstOrNull { it.type == TrackType.AUDIO }
                    val curClip = curAudioTrack?.audioClips?.firstOrNull()
                    if (curAudioTrack != null && curClip != null && !curAudioTrack.isMuted) {
                        val rel = (nextF - curClip.startFrame).coerceAtLeast(0f)
                        val loopMs = ((rel / st.project.fps) * 1000f).toInt()
                        audioEngine.startSyncedAt(loopMs, false)
                    }
                }
                if (!keepPlaying) {
                    audioEngine.pause()
                    if (_uiState.value.isPerformRecording) stopPerformRecording()
                }
            }
        }
    }

    fun pausePlayback() {
        playbackJob?.cancel()
        playbackJob = null
        audioEngine.pause()
        if (_uiState.value.isPerformRecording) {
            stopPerformRecording()
        }
        _uiState.update { it.copy(playback = it.playback.copy(isPlaying = false)) }
        refreshComposite()
    }

    fun scrubToFrame(frame: Float, emitAudioScrub: Boolean = false) {
        enforceStateGuard()
        if (_uiState.value.playback.isPlaying) pausePlayback()
        val maxF = (_uiState.value.project.durationFrames - 1).coerceAtLeast(0).toFloat()
        val clamped = frame.coerceIn(0f, maxF)
        val prevIdx = _uiState.value.playback.discreteFrameIndex
        _uiState.update { st ->
            val updated = st.copy(playback = st.playback.copy(currentFrame = clamped))
            val validLayer = updated.activeFrame?.layers?.lastOrNull()?.id
            updated.copy(selectedLayerId = validLayer)
        }
        refreshComposite()

        if (emitAudioScrub && clamped.toInt() != prevIdx) {
            val st = _uiState.value
            val audioTrack = st.project.tracks.firstOrNull { it.type == TrackType.AUDIO }
            val clip = audioTrack?.audioClips?.firstOrNull()
            if (audioTrack != null && clip != null && !audioTrack.isMuted) {
                val relFrames = (clamped - clip.startFrame).coerceAtLeast(0f)
                val posMs = ((relFrames / st.project.fps) * 1000f).toInt()
                audioEngine.playScrubSnippet(viewModelScope, clip.sourceUri, posMs, audioTrack.isMuted)
            }
        }
    }

    fun stepFrame(delta: Int) {
        val current = _uiState.value.playback.discreteFrameIndex
        scrubToFrame((current + delta).toFloat(), emitAudioScrub = true)
    }

    /**
     * Draw FBF Mode: Add a fresh blank drawing cel directly after the current frame!
     */
    fun addFbfFrame(duplicateCurrent: Boolean = false) {
        enforceStateGuard()
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (track.type != TrackType.DRAWING) return
        val w = st.project.resolution.widthPx
        val h = st.project.resolution.heightPx
        val curFrame = st.activeFrame
        val sorted = track.frames.sortedBy { it.startFrame }
        val insertStart = curFrame?.endFrameExclusive ?: (sorted.lastOrNull()?.endFrameExclusive ?: 0)
        val newDuration = 6
        val newFrameId = "f_${UUID.randomUUID().toString().take(7)}"
        val newLayers = if (duplicateCurrent && curFrame != null) {
            curFrame.layers.map { oldLayer ->
                val newLid = "l_${UUID.randomUUID().toString().take(7)}"
                bitmapStore.duplicateLayer(curFrame.id, oldLayer.id, newFrameId, newLid, w, h)
                oldLayer.copy(id = newLid)
            }
        } else {
            val newLid = "l_${UUID.randomUUID().toString().take(7)}"
            bitmapStore.getOrCreate(newFrameId, newLid, w, h)
            listOf(Layer(id = newLid, name = "Layer 1"))
        }

        val newFrame = Frame(
            id = newFrameId,
            label = "F${sorted.size + 1}",
            startFrame = insertStart,
            durationFrames = newDuration,
            layers = newLayers
        )

        // Shift any subsequent frames cleanly rightwards
        val rebuilt = sorted.map { f ->
            if (f.startFrame >= insertStart) f.copy(startFrame = f.startFrame + newDuration) else f
        } + newFrame
        val finalDuration = maxOf(st.project.durationFrames, rebuilt.maxOf { it.endFrameExclusive })

        pushHistory(if (duplicateCurrent) "Duplicate Frame" else "Add Frame", null, null, null)
        _uiState.update { state ->
            state.copy(
                project = state.project.copy(
                    durationFrames = finalDuration,
                    outFrame = finalDuration - 1,
                    tracks = state.project.tracks.map { t ->
                        when {
                            t.id == track.id -> t.copy(frames = rebuilt.sortedBy { it.startFrame })
                            t.type == TrackType.DRAWING && t.frames.size == 1 && t.frames.first().startFrame == 0 && t.frames.first().durationFrames >= st.project.durationFrames ->
                                t.copy(frames = listOf(t.frames.first().copy(durationFrames = finalDuration)))
                            else -> t
                        }
                    }
                ),
                playback = state.playback.copy(currentFrame = insertStart.toFloat()),
                selectedLayerId = newLayers.lastOrNull()?.id
            )
        }
        refreshComposite()
        showToast(if (duplicateCurrent) "Frame Duplicated" else "New Frame Added")
        scheduleAutoSave()
    }

    /**
     * Draw FBF Mode: Drag right edge of a frame cel to extend/shorten hold duration.
     */
    fun adjustFrameHoldDuration(trackId: String, frameId: String, deltaFrames: Int) {
        if (deltaFrames == 0) return
        val st = _uiState.value
        val track = st.project.tracks.firstOrNull { it.id == trackId } ?: return
        val sorted = track.frames.sortedBy { it.startFrame }
        val idx = sorted.indexOfFirst { it.id == frameId }
        if (idx < 0) return
        val target = sorted[idx]
        val nextDur = (target.durationFrames + deltaFrames).coerceIn(1, 72)
        val actualDelta = nextDur - target.durationFrames
        if (actualDelta == 0) return

        val rebuilt = sorted.mapIndexed { i, f ->
            when {
                i == idx -> f.copy(durationFrames = nextDur)
                i > idx -> f.copy(startFrame = (f.startFrame + actualDelta).coerceAtLeast(0))
                else -> f
            }
        }
        val finalTotal = maxOf(24, rebuilt.maxOf { it.endFrameExclusive })
        _uiState.update { state ->
            state.copy(
                project = state.project.copy(
                    durationFrames = finalTotal,
                    outFrame = (finalTotal - 1).coerceAtLeast(1),
                    tracks = state.project.tracks.map { t ->
                        when {
                            t.id == trackId -> t.copy(frames = rebuilt)
                            t.type == TrackType.DRAWING && t.frames.size == 1 && t.frames.first().startFrame == 0 && t.frames.first().durationFrames >= st.project.durationFrames ->
                                t.copy(frames = listOf(t.frames.first().copy(durationFrames = finalTotal)))
                            else -> t
                        }
                    }
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    /**
     * Motion Mode Auto-Key & Perform Mode Live Motion Capture:
     * Directly drags/scales/rotates the active track on stage and auto-writes Transform keyframes!
     */
    fun applyLiveMotionTransform(dx: Float, dy: Float, scaleFactor: Float, rotDeltaDeg: Float) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (track.type == TrackType.AUDIO || track.isLocked) return

        val frameIdx = st.playback.discreteFrameIndex
        val currentEval = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame).transform
        var nextTransform = currentEval.copy(
            translateX = currentEval.translateX + dx,
            translateY = currentEval.translateY + dy,
            scaleX = (currentEval.scaleX * scaleFactor).coerceIn(0.1f, 5f),
            scaleY = (currentEval.scaleY * scaleFactor).coerceIn(0.1f, 5f),
            rotationDegrees = (currentEval.rotationDegrees + rotDeltaDeg) % 360f
        )

        // Smart Magnetic Snapping for single-finger dragging in Motion Mode (canvas center/thirds + other layers)
        if (st.magneticSnapEnabled &&
            !st.isPerformRecording &&
            track.type != TrackType.CAMERA &&
            track.parentTrackId == null &&
            abs(scaleFactor - 1f) < 0.005f &&
            abs(rotDeltaDeg) < 0.05f
        ) {
            val snap = MotionGraphicsHelpers.computeMagneticSnap(
                targetTrack = track,
                proposedTransform = nextTransform,
                allTracks = st.project.tracks,
                canvasW = st.project.resolution.widthPx.toFloat(),
                canvasH = st.project.resolution.heightPx.toFloat(),
                frameTime = st.playback.currentFrame
            )
            nextTransform = snap.transform
            _uiState.update { it.copy(activeSnapGuides = snap.guides) }
        } else if (st.activeSnapGuides.isNotEmpty()) {
            _uiState.update { it.copy(activeSnapGuides = emptyList()) }
        }

        if (st.isPerformRecording) {
            performSamples += MotionEngine.PerformSample(frameIdx, nextTransform)
        }

        if (st.autoKeyEnabled || st.isPerformRecording) {
            upsertTransformKeyframe(track.id, frameIdx, nextTransform, fromPerform = st.isPerformRecording)
        } else {
            // Auto-Key OFF: adjust nearest existing keyframe (or base frame 0) without creating extra keys
            val existingKeys = track.keyframeTrackFor(KeyframeProperty.TRANSFORM)?.sortedKeyframes.orEmpty()
            val targetFrame = existingKeys.minByOrNull { abs(it.frameIndex - frameIdx) }?.frameIndex ?: 0
            val existingT = existingKeys.firstOrNull { it.frameIndex == targetFrame }
                ?.let { (it.value as? KeyframeValue.Transform)?.value }
                ?: currentEval
            val appliedDx = nextTransform.translateX - currentEval.translateX
            val appliedDy = nextTransform.translateY - currentEval.translateY
            val shifted = existingT.copy(
                translateX = existingT.translateX + appliedDx,
                translateY = existingT.translateY + appliedDy,
                scaleX = (existingT.scaleX * scaleFactor).coerceIn(0.1f, 5f),
                scaleY = (existingT.scaleY * scaleFactor).coerceIn(0.1f, 5f),
                rotationDegrees = (existingT.rotationDegrees + rotDeltaDeg) % 360f
            )
            upsertTransformKeyframe(track.id, targetFrame, shifted, fromPerform = false)
        }
    }

    fun clearSnapGuides() {
        if (_uiState.value.activeSnapGuides.isNotEmpty()) {
            _uiState.update { it.copy(activeSnapGuides = emptyList()) }
        }
    }

    fun toggleMagneticSnap() {
        val next = !_uiState.value.magneticSnapEnabled
        _uiState.update { it.copy(magneticSnapEnabled = next, activeSnapGuides = emptyList()) }
        showToast(if (next) "Magnetic Snap ON" else "Magnetic Snap OFF")
    }

    fun toggleAlignBar() {
        _uiState.update { it.copy(showAlignBar = !it.showAlignBar) }
    }

    fun alignSelectedTrack(action: AlignAction) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (track.type == TrackType.AUDIO || track.type == TrackType.CAMERA || track.isLocked) return
        val frameIdx = st.playback.discreteFrameIndex
        val current = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame).transform
        val aligned = MotionGraphicsHelpers.computeAlignedTransform(
            action = action,
            track = track,
            currentTransform = current,
            canvasW = st.project.resolution.widthPx.toFloat(),
            canvasH = st.project.resolution.heightPx.toFloat()
        )
        pushHistory("Align ${action.label}", null, null, null)
        upsertTransformKeyframe(track.id, frameIdx, aligned, fromPerform = false)
        showToast("Aligned: ${action.label}")
    }

    fun updateTrackPivot(anchorX: Float, anchorY: Float) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        val safeAx = anchorX.coerceIn(0f, 1f)
        val safeAy = anchorY.coerceIn(0f, 1f)
        val existingChannel = track.keyframeTrackFor(KeyframeProperty.TRANSFORM)
        if (existingChannel == null || existingChannel.keyframes.isEmpty()) {
            val current = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame).transform
            upsertTransformKeyframe(
                trackId = track.id,
                frameIdx = st.playback.discreteFrameIndex,
                transform = current.copy(anchorX = safeAx, anchorY = safeAy),
                fromPerform = false
            )
            return
        }
        // Keep pivot consistent across the track's transform keyframes so scaling/rotation orbits the new pivot
        _uiState.update { state ->
            state.copy(
                project = state.project.copy(
                    tracks = state.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(
                            keyframeTracks = t.keyframeTracks.map { kt ->
                                if (kt.property != KeyframeProperty.TRANSFORM) kt
                                else kt.copy(
                                    keyframes = kt.keyframes.map { kf ->
                                        val tv = (kf.value as? KeyframeValue.Transform)?.value
                                        if (tv != null) kf.copy(value = KeyframeValue.Transform(tv.copy(anchorX = safeAx, anchorY = safeAy)))
                                        else kf
                                    }
                                )
                            }
                        )
                    }
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun updateMotionPathControl(keyframeId: String, deltaDx: Float, deltaDy: Float) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        _uiState.update { state ->
            state.copy(
                project = state.project.copy(
                    tracks = state.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(
                            keyframeTracks = t.keyframeTracks.map { kt ->
                                kt.copy(
                                    keyframes = kt.keyframes.map { kf ->
                                        if (kf.id == keyframeId && kf.value is KeyframeValue.Transform) {
                                            val tv = kf.value.value
                                            kf.copy(
                                                value = KeyframeValue.Transform(
                                                    tv.copy(
                                                        pathControlDx = tv.pathControlDx + deltaDx,
                                                        pathControlDy = tv.pathControlDy + deltaDy
                                                    )
                                                )
                                            )
                                        } else kf
                                    }
                                )
                            }
                        )
                    }
                )
            )
        }
        refreshComposite()
    }

    fun togglePerformRecording() {
        val st = _uiState.value
        if (st.isPerformRecording) {
            stopPerformRecording()
        } else {
            enforceStateGuard()
            performSamples.clear()
            _uiState.update {
                it.copy(
                    isPerformRecording = true,
                    timelineWorkMode = TimelineWorkMode.MOTION,
                    timelineSheetMode = TimelineSheetMode.EXPANDED
                )
            }
            startPlayback()
            showToast("Perform Recording — Drag Layer Live!")
        }
    }

    private fun stopPerformRecording() {
        val samples = performSamples.toList()
        performSamples.clear()
        val track = _uiState.value.selectedTrack
        if (track != null && samples.size >= 2) {
            val smoothed = MotionEngine.simplifyPerformSamples(samples, epsilonPx = 10f)
            val minF = samples.minOf { it.frameIndex }
            val maxF = samples.maxOf { it.frameIndex }
            _uiState.update { st ->
                st.copy(
                    project = st.project.copy(
                        tracks = st.project.tracks.map { t ->
                            if (t.id == track.id) {
                                // Remove dense raw Perform keys recorded inside [minF..maxF] before inserting smoothed keys
                                val prunedChannels = t.keyframeTracks.map { kt ->
                                    if (kt.property != KeyframeProperty.TRANSFORM) kt
                                    else kt.copy(
                                        keyframes = kt.keyframes.filterNot { kf ->
                                            kf.isRecordedByPerform && kf.frameIndex in minF..maxF
                                        }
                                    )
                                }
                                t.copy(
                                    keyframeTracks = MotionEngine.upsertKeyframes(
                                        prunedChannels,
                                        KeyframeProperty.TRANSFORM,
                                        smoothed
                                    )
                                )
                            } else t
                        }
                    ),
                    isPerformRecording = false
                )
            }
            showToast("Perform Saved (${smoothed.size} Smooth Keys)")
        } else {
            _uiState.update { it.copy(isPerformRecording = false) }
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun applyQuickMotionPreset(preset: QuickMotionPreset) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (track.type == TrackType.AUDIO) return
        val startF = st.playback.discreteFrameIndex
        val baseT = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame).transform
        val (tKeys, oKeys) = MotionEngine.buildQuickMotionKeyframes(
            preset = preset,
            startFrame = startF,
            fps = st.project.fps,
            maxFrame = st.project.durationFrames - 1,
            baseTransform = baseT
        )
        pushHistory("Quick Motion: ${preset.label}", null, null, null)
        _uiState.update { state ->
            state.copy(
                project = state.project.copy(
                    tracks = state.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else {
                            var channels = MotionEngine.upsertKeyframes(t.keyframeTracks, KeyframeProperty.TRANSFORM, tKeys)
                            channels = MotionEngine.upsertKeyframes(channels, KeyframeProperty.OPACITY, oKeys)
                            t.copy(keyframeTracks = channels)
                        }
                    }
                ),
                activePopover = ActivePopover.NONE,
                timelineWorkMode = TimelineWorkMode.MOTION
            )
        }
        refreshComposite()
        showToast("Applied ${preset.label}")
        scheduleAutoSave()
    }

    fun selectKeyframe(keyframeId: String?) {
        _uiState.update { it.copy(selectedKeyframeId = keyframeId) }
    }

    fun moveKeyframe(trackId: String, keyframeId: String, newFrameIndex: Int) {
        val cur = _uiState.value
        val rawClamped = newFrameIndex.coerceIn(0, cur.project.durationFrames - 1)
        val snapped = if (cur.magneticSnapEnabled) {
            MotionGraphicsHelpers.snapFrameToBeatMarkers(rawClamped, cur.project.beatMarkers, thresholdFrames = 1)
        } else rawClamped
        _uiState.update { st ->
            st.copy(
                project = st.project.copy(
                    tracks = st.project.tracks.map { t ->
                        if (t.id != trackId) t
                        else t.copy(
                            keyframeTracks = t.keyframeTracks.map { kt ->
                                kt.copy(
                                    keyframes = kt.keyframes.map { kf ->
                                        if (kf.id == keyframeId) kf.copy(frameIndex = snapped) else kf
                                    }.sortedBy { it.frameIndex }
                                )
                            }
                        )
                    }
                )
            )
        }
        refreshComposite()
    }

    fun applyEasingToSelectedKeyframe(easing: KeyframeEasing) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        val targetKfId = st.selectedKeyframeId
            ?: track.keyframeTracks.flatMap { it.keyframes }
                .minByOrNull { abs(it.frameIndex - st.playback.discreteFrameIndex) }?.id
            ?: return

        _uiState.update { state ->
            state.copy(
                project = state.project.copy(
                    tracks = state.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(
                            keyframeTracks = t.keyframeTracks.map { kt ->
                                kt.copy(
                                    keyframes = kt.keyframes.map { kf ->
                                        if (kf.id == targetKfId) kf.copy(easingToNext = easing) else kf
                                    }
                                )
                            }
                        )
                    }
                )
            )
        }
        refreshComposite()
        showToast("Easing: ${easing.name}")
        scheduleAutoSave()
    }

    fun deleteSelectedKeyframe() {
        val kfId = _uiState.value.selectedKeyframeId ?: return
        val track = _uiState.value.selectedTrack ?: return
        pushHistory("Delete Keyframe", null, null, null)
        _uiState.update { st ->
            st.copy(
                project = st.project.copy(
                    tracks = st.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(keyframeTracks = t.keyframeTracks.map { kt -> kt.copy(keyframes = kt.keyframes.filterNot { it.id == kfId }) })
                    }
                ),
                selectedKeyframeId = null
            )
        }
        refreshComposite()
        showToast("Keyframe Deleted")
    }

    fun addTransformKeyframeAtPlayhead() {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (track.type == TrackType.AUDIO) return
        val eval = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame).transform
        upsertTransformKeyframe(track.id, st.playback.discreteFrameIndex, eval, fromPerform = false)
        showToast("Keyframe Added @ F${st.playback.discreteFrameIndex + 1}")
    }

    private fun upsertTransformKeyframe(trackId: String, frameIdx: Int, transform: Transform2D, fromPerform: Boolean) {
        val existingKf = _uiState.value.project.tracks
            .firstOrNull { it.id == trackId }
            ?.keyframeTrackFor(KeyframeProperty.TRANSFORM)
            ?.keyframes
            ?.firstOrNull { it.frameIndex == frameIdx }
        val existingTransform = (existingKf?.value as? KeyframeValue.Transform)?.value
        val preservedTransform = if (existingTransform != null && !fromPerform) {
            transform.copy(
                pathControlDx = existingTransform.pathControlDx,
                pathControlDy = existingTransform.pathControlDy
            )
        } else transform

        val newKf = Keyframe(
            id = existingKf?.id ?: "kf_${UUID.randomUUID().toString().take(7)}",
            frameIndex = frameIdx,
            value = KeyframeValue.Transform(preservedTransform),
            easingToNext = existingKf?.easingToNext ?: KeyframeEasing.EaseInOut,
            isRecordedByPerform = fromPerform
        )
        _uiState.update { st ->
            st.copy(
                project = st.project.copy(
                    tracks = st.project.tracks.map { t ->
                        if (t.id != trackId) t
                        else t.copy(
                            keyframeTracks = MotionEngine.upsertKeyframes(
                                t.keyframeTracks,
                                KeyframeProperty.TRANSFORM,
                                listOf(newKf)
                            )
                        )
                    }
                ),
                selectedKeyframeId = newKf.id
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun cycleLoopMode() {
        val next = when (_uiState.value.project.loopMode) {
            LoopMode.OFF -> LoopMode.LOOP
            LoopMode.LOOP -> LoopMode.PING_PONG
            LoopMode.PING_PONG -> LoopMode.OFF
        }
        _uiState.update { it.copy(project = it.project.copy(loopMode = next)) }
        showToast("Loop: ${next.label}")
    }

    fun setLoopInOut(inFrame: Int, outFrame: Int) {
        val maxF = (_uiState.value.project.durationFrames - 1).coerceAtLeast(1)
        val safeIn = inFrame.coerceIn(0, maxF - 1)
        val safeOut = outFrame.coerceIn(safeIn + 1, maxF)
        _uiState.update { it.copy(project = it.project.copy(inFrame = safeIn, outFrame = safeOut)) }
    }

    fun selectTrack(trackId: String) {
        enforceStateGuard()
        _uiState.update { st ->
            val updated = st.copy(selectedTrackId = trackId)
            updated.copy(selectedLayerId = updated.activeFrame?.layers?.lastOrNull()?.id)
        }
        refreshComposite()
    }

    fun toggleTrackVisibility(trackId: String) {
        _uiState.update { st ->
            st.copy(project = st.project.copy(tracks = st.project.tracks.map { if (it.id == trackId) it.copy(isVisible = !it.isVisible) else it }))
        }
        refreshComposite()
    }

    fun toggleTrackMute(trackId: String) {
        var nowMuted = false
        _uiState.update { st ->
            st.copy(
                project = st.project.copy(
                    tracks = st.project.tracks.map {
                        if (it.id == trackId) {
                            nowMuted = !it.isMuted
                            it.copy(isMuted = nowMuted)
                        } else it
                    }
                )
            )
        }
        val st = _uiState.value
        if (nowMuted) {
            audioEngine.pause()
        } else if (st.playback.isPlaying) {
            val clip = st.project.tracks.firstOrNull { it.id == trackId }?.audioClips?.firstOrNull()
            if (clip != null) {
                audioEngine.prepare(clip.sourceUri)
                val rel = (st.playback.currentFrame - clip.startFrame).coerceAtLeast(0f)
                audioEngine.startSyncedAt(((rel / st.project.fps) * 1000f).toInt(), false)
            }
        }
    }

    fun importAudioFromUri(uri: Uri) {
        viewModelScope.launch {
            val proj = _uiState.value.project
            val imported = audioEngine.importAudioFromUri(uri, storageManager.audioDirectoryFor(proj.id))
            val clipDurationFrames = ((imported.durationMs / 1000f) * proj.fps).toInt().coerceIn(12, proj.durationFrames)
            val newClip = AudioClip(
                id = "aud_${UUID.randomUUID().toString().take(7)}",
                name = imported.name,
                sourceUri = imported.localPath,
                startFrame = 0,
                durationFrames = clipDurationFrames,
                waveformPeaks = imported.waveformPeaks
            )
            _uiState.update { st ->
                val hasAudioTrack = st.project.tracks.any { it.type == TrackType.AUDIO }
                val updatedTracks = if (hasAudioTrack) {
                    st.project.tracks.map { t ->
                        if (t.type == TrackType.AUDIO) t.copy(name = imported.name.take(14), audioClips = listOf(newClip)) else t
                    }
                } else {
                    st.project.tracks + Track(
                        id = "track_audio_${UUID.randomUUID().toString().take(5)}",
                        name = imported.name.take(14),
                        type = TrackType.AUDIO,
                        accentColorArgb = 0xFF32D74BL,
                        audioClips = listOf(newClip)
                    )
                }
                st.copy(project = st.project.copy(tracks = updatedTracks))
            }
            audioEngine.prepare(imported.localPath)
            showToast("Imported ${imported.name}")
            scheduleAutoSave()
        }
    }

    // ──────────────────────────────────────────────
    // MOTION GRAPHICS STUDIO (VECTOR SHAPES, LIVE TEXT, MASKS, PARENTING, STAGGER, 2D CAMERA, BLUR, BEATS)
    // ──────────────────────────────────────────────

    fun addVectorShapeTrack(type: VectorShapeType) {
        enforceStateGuard()
        val st = _uiState.value
        val fillColor = if (type == VectorShapeType.LINE || type == VectorShapeType.ARROW) 0x00000000L else st.activeColorArgb
        val strokeW = if (type == VectorShapeType.LINE || type == VectorShapeType.ARROW) 14f else 10f
        val shape = VectorShapeData(
            type = type,
            widthPx = if (type == VectorShapeType.ELLIPSE || type == VectorShapeType.STAR) 260f else 340f,
            heightPx = if (type == VectorShapeType.LINE) 80f else if (type == VectorShapeType.ELLIPSE || type == VectorShapeType.STAR) 260f else 220f,
            cornerRadiusPx = if (type == VectorShapeType.RECTANGLE) 28f else 0f,
            fillColorArgb = fillColor,
            strokeColorArgb = 0xFFFFFFFFL,
            strokeWidthPx = strokeW,
            trimPath = TrimPathState.Full
        )
        val count = st.project.tracks.count { it.type == TrackType.VECTOR_SHAPE } + 1
        val newTrack = Track(
            id = "track_vec_${UUID.randomUUID().toString().take(6)}",
            name = "${type.label} $count",
            type = TrackType.VECTOR_SHAPE,
            accentColorArgb = 0xFF64D2FFL,
            startFrame = st.playback.discreteFrameIndex,
            vectorShape = shape
        )
        pushHistory("Add ${type.label} Shape", null, null, null)
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(tracks = listOf(newTrack) + cur.project.tracks),
                selectedTrackId = newTrack.id,
                timelineWorkMode = TimelineWorkMode.MOTION,
                activePopover = ActivePopover.SHAPE_STUDIO
            )
        }
        refreshComposite(recordTimeLapse = true)
        showToast("Added Live ${type.label}")
        scheduleAutoSave()
    }

    fun updateSelectedVectorShape(transform: (VectorShapeData) -> VectorShapeData) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (track.type != TrackType.VECTOR_SHAPE) return
        val currentShape = track.vectorShape ?: VectorShapeData()
        val updatedShape = transform(currentShape)
        val trimChanged = updatedShape.trimPath != currentShape.trimPath
        val frameIdx = st.playback.discreteFrameIndex

        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else {
                            val hasTrimKeys = t.keyframeTrackFor(KeyframeProperty.TRIM_PATH)?.keyframes?.isNotEmpty() == true
                            val nextKfTracks = if (trimChanged && (cur.autoKeyEnabled || hasTrimKeys)) {
                                val existing = t.keyframeTrackFor(KeyframeProperty.TRIM_PATH)
                                    ?.keyframes?.firstOrNull { it.frameIndex == frameIdx }
                                val kf = Keyframe(
                                    id = existing?.id ?: "kf_trim_${UUID.randomUUID().toString().take(6)}",
                                    frameIndex = frameIdx,
                                    value = KeyframeValue.TrimPath(updatedShape.trimPath),
                                    easingToNext = existing?.easingToNext ?: KeyframeEasing.EaseInOut
                                )
                                MotionEngine.upsertKeyframes(t.keyframeTracks, KeyframeProperty.TRIM_PATH, listOf(kf))
                            } else t.keyframeTracks
                            t.copy(vectorShape = updatedShape, keyframeTracks = nextKfTracks)
                        }
                    }
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun addTrimPathKeyframeAtPlayhead() {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (track.type != TrackType.VECTOR_SHAPE) return
        val evaluated = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame)
        val trim = evaluated.trimPath ?: track.vectorShape?.trimPath ?: TrimPathState.Full
        val frameIdx = st.playback.discreteFrameIndex
        val kf = Keyframe(
            id = "kf_trim_${UUID.randomUUID().toString().take(6)}",
            frameIndex = frameIdx,
            value = KeyframeValue.TrimPath(trim),
            easingToNext = KeyframeEasing.EaseInOut
        )
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(keyframeTracks = MotionEngine.upsertKeyframes(t.keyframeTracks, KeyframeProperty.TRIM_PATH, listOf(kf)))
                    }
                ),
                selectedKeyframeId = kf.id
            )
        }
        refreshComposite()
        showToast("Trim Path Key @ F${frameIdx + 1}")
        scheduleAutoSave()
    }

    fun applyTrimDrawOnPreset() {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (track.type != TrackType.VECTOR_SHAPE) return
        val startF = st.playback.discreteFrameIndex
        val endF = (startF + (st.project.fps * 1.4f).toInt().coerceAtLeast(8)).coerceAtMost(st.project.durationFrames - 1)
        val k0 = Keyframe("kf_trim_s_${UUID.randomUUID().toString().take(5)}", startF, KeyframeValue.TrimPath(TrimPathState(0f, 0f, 0f)), KeyframeEasing.EaseInOut)
        val k1 = Keyframe("kf_trim_e_${UUID.randomUUID().toString().take(5)}", endF, KeyframeValue.TrimPath(TrimPathState(0f, 1f, 0f)), KeyframeEasing.EaseOut)
        pushHistory("Trim Draw-On", null, null, null)
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(keyframeTracks = MotionEngine.upsertKeyframes(t.keyframeTracks, KeyframeProperty.TRIM_PATH, listOf(k0, k1)))
                    }
                )
            )
        }
        refreshComposite()
        showToast("Animated Trim Draw-On (F${startF + 1}→F${endF + 1})")
        scheduleAutoSave()
    }

    fun addLiveTextTrack(initialText: String = _uiState.value.textDraft.text) {
        enforceStateGuard()
        val st = _uiState.value
        val draft = st.textDraft
        val cleanText = initialText.ifBlank { "Kinetic Title" }
        val textData = LiveTextData(
            text = cleanText,
            fontSizePx = draft.fontSizeSp.coerceIn(24f, 160f),
            fontWeight = if (draft.isBold) LiveTextWeight.BOLD else LiveTextWeight.REGULAR,
            colorArgb = st.activeColorArgb,
            alignment = draft.alignment,
            animPreset = TextAnimPreset.LINE_SLIDE_UP,
            animStartFrame = st.playback.discreteFrameIndex,
            animDurationFrames = (st.project.fps * 1.2f).toInt().coerceIn(8, 36)
        )
        val newTrack = Track(
            id = "track_txt_${UUID.randomUUID().toString().take(6)}",
            name = cleanText.lineSequence().first().take(14),
            type = TrackType.TEXT,
            accentColorArgb = 0xFFFF9F0AL,
            startFrame = st.playback.discreteFrameIndex,
            liveText = textData
        )
        pushHistory("Add Kinetic Text", null, null, null)
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(tracks = listOf(newTrack) + cur.project.tracks),
                selectedTrackId = newTrack.id,
                timelineWorkMode = TimelineWorkMode.MOTION,
                activePopover = ActivePopover.TEXT_STUDIO
            )
        }
        refreshComposite(recordTimeLapse = true)
        showToast("Added Live Kinetic Text")
        scheduleAutoSave()
    }

    fun updateSelectedLiveText(transform: (LiveTextData) -> LiveTextData) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (track.type != TrackType.TEXT) return
        val curData = track.liveText ?: LiveTextData()
        val nextData = transform(curData)
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(
                            name = nextData.text.lineSequence().firstOrNull()?.ifBlank { "Text" }?.take(14) ?: t.name,
                            liveText = nextData
                        )
                    }
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun updateSelectedRevealMask(transform: (RevealMaskState) -> RevealMaskState) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (!track.isVisualMotionTrack) return
        val evaluatedMask = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame).revealMask ?: track.revealMask
        val nextMask = transform(evaluatedMask)
        val frameIdx = st.playback.discreteFrameIndex

        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else {
                            val hasMaskKeys = t.keyframeTrackFor(KeyframeProperty.MASK)?.keyframes?.isNotEmpty() == true
                            val nextKfs = if (nextMask.type != RevealMaskType.NONE && (cur.autoKeyEnabled || hasMaskKeys)) {
                                val existing = t.keyframeTrackFor(KeyframeProperty.MASK)
                                    ?.keyframes?.firstOrNull { it.frameIndex == frameIdx }
                                val kf = Keyframe(
                                    id = existing?.id ?: "kf_mask_${UUID.randomUUID().toString().take(6)}",
                                    frameIndex = frameIdx,
                                    value = KeyframeValue.Mask(nextMask),
                                    easingToNext = existing?.easingToNext ?: KeyframeEasing.EaseInOut
                                )
                                MotionEngine.upsertKeyframes(t.keyframeTracks, KeyframeProperty.MASK, listOf(kf))
                            } else t.keyframeTracks
                            t.copy(revealMask = nextMask, keyframeTracks = nextKfs)
                        }
                    }
                ),
                editingMaskHandles = if (nextMask.type == RevealMaskType.NONE) false else cur.editingMaskHandles
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun addRevealMaskKeyframeAtPlayhead() {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (!track.isVisualMotionTrack) return
        val mask = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame).revealMask ?: track.revealMask
        if (mask.type == RevealMaskType.NONE) {
            showToast("Choose a Mask Shape first")
            return
        }
        val frameIdx = st.playback.discreteFrameIndex
        val kf = Keyframe(
            id = "kf_mask_${UUID.randomUUID().toString().take(6)}",
            frameIndex = frameIdx,
            value = KeyframeValue.Mask(mask),
            easingToNext = KeyframeEasing.EaseInOut
        )
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(keyframeTracks = MotionEngine.upsertKeyframes(t.keyframeTracks, KeyframeProperty.MASK, listOf(kf)))
                    }
                ),
                selectedKeyframeId = kf.id
            )
        }
        refreshComposite()
        showToast("Mask Key @ F${frameIdx + 1}")
        scheduleAutoSave()
    }

    fun applyMaskRevealAnimationPreset(type: RevealMaskType) {
        val st = _uiState.value
        val track = st.selectedTrack ?: return
        if (!track.isVisualMotionTrack || type == RevealMaskType.NONE) return
        val startF = st.playback.discreteFrameIndex
        val endF = (startF + (st.project.fps * 1.1f).toInt().coerceAtLeast(8)).coerceAtMost(st.project.durationFrames - 1)
        val startMask = when (type) {
            RevealMaskType.LINEAR_WIPE -> RevealMaskState(type = type, centerX = 0.5f, centerY = 0.5f, width = 0.02f, height = 1f, featherPx = 12f)
            RevealMaskType.CIRCLE -> RevealMaskState(type = type, centerX = 0.5f, centerY = 0.5f, width = 0.04f, height = 0.04f, featherPx = 14f)
            else -> RevealMaskState(type = RevealMaskType.RECTANGLE, centerX = 0.5f, centerY = 0.5f, width = 0.04f, height = 0.72f, featherPx = 8f)
        }
        val endMask = startMask.copy(width = 1.05f, height = if (type == RevealMaskType.CIRCLE) 1.05f else startMask.height)
        val k0 = Keyframe("kf_mr_0_${UUID.randomUUID().toString().take(5)}", startF, KeyframeValue.Mask(startMask), KeyframeEasing.EaseOut)
        val k1 = Keyframe("kf_mr_1_${UUID.randomUUID().toString().take(5)}", endF, KeyframeValue.Mask(endMask), KeyframeEasing.EaseOut)
        pushHistory("Animate ${type.label}", null, null, null)
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(
                            revealMask = endMask,
                            keyframeTracks = MotionEngine.upsertKeyframes(t.keyframeTracks, KeyframeProperty.MASK, listOf(k0, k1))
                        )
                    }
                )
            )
        }
        refreshComposite()
        showToast("Animated ${type.label} Reveal")
        scheduleAutoSave()
    }

    fun toggleMaskHandleEditing() {
        val st = _uiState.value
        val track = st.selectedTrack
        if (track == null || !track.isVisualMotionTrack) return
        val curMask = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame).revealMask ?: track.revealMask
        if (curMask.type == RevealMaskType.NONE) {
            updateSelectedRevealMask { it.copy(type = RevealMaskType.RECTANGLE) }
        }
        val next = !_uiState.value.editingMaskHandles
        _uiState.update { it.copy(editingMaskHandles = next) }
        showToast(if (next) "Drag Mask Handles on Canvas" else "Mask Handle Editing Done")
    }

    fun setTrackParent(childTrackId: String, parentTrackId: String?) {
        val st = _uiState.value
        if (AnimationMath.wouldCreateParentCycle(childTrackId, parentTrackId, st.project.tracks)) {
            showToast("Circular parent link blocked")
            return
        }
        pushHistory("Link Parent", null, null, null)
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id == childTrackId) t.copy(parentTrackId = parentTrackId) else t
                    }
                )
            )
        }
        refreshComposite()
        val parentName = st.project.tracks.firstOrNull { it.id == parentTrackId }?.name
        showToast(if (parentName != null) "Parented to $parentName" else "Unlinked Parent")
        scheduleAutoSave()
    }

    fun staggerMotionTracks(stepFrames: Int) {
        val st = _uiState.value
        val (updatedTracks, newDuration) = MotionGraphicsHelpers.staggerTracks(
            tracks = st.project.tracks,
            stepFrames = stepFrames,
            currentDurationFrames = st.project.durationFrames
        )
        pushHistory("Stagger +${stepFrames}f", null, null, null)
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = updatedTracks,
                    durationFrames = newDuration,
                    outFrame = (newDuration - 1).coerceAtLeast(1)
                )
            )
        }
        refreshComposite()
        showToast("Auto-Staggered Tracks (+${stepFrames}f)")
        scheduleAutoSave()
    }

    fun moveTrackStartFrame(trackId: String, deltaFrames: Int) {
        if (deltaFrames == 0) return
        val st = _uiState.value
        val target = st.project.tracks.firstOrNull { it.id == trackId } ?: return
        if (!target.isVisualMotionTrack) return
        val rawStart = (target.startFrame + deltaFrames).coerceIn(0, (st.project.durationFrames - 4).coerceAtLeast(0))
        val snappedStart = if (st.magneticSnapEnabled) {
            MotionGraphicsHelpers.snapFrameToBeatMarkers(rawStart, st.project.beatMarkers, thresholdFrames = 1)
        } else rawStart
        val actualDelta = snappedStart - target.startFrame
        if (actualDelta == 0) return

        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != trackId) t
                        else t.copy(
                            startFrame = snappedStart,
                            frames = t.frames.map { f -> f.copy(startFrame = (f.startFrame + actualDelta).coerceAtLeast(0)) },
                            keyframeTracks = t.keyframeTracks.map { kt ->
                                kt.copy(keyframes = kt.keyframes.map { kf ->
                                    kf.copy(frameIndex = (kf.frameIndex + actualDelta).coerceAtLeast(0))
                                }.sortedBy { it.frameIndex })
                            },
                            liveText = t.liveText?.let { lt ->
                                lt.copy(animStartFrame = (lt.animStartFrame + actualDelta).coerceAtLeast(0))
                            }
                        )
                    }
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun ensureOrSelectCameraTrack() {
        val st = _uiState.value
        val existing = st.project.tracks.firstOrNull { it.type == TrackType.CAMERA }
        if (existing != null) {
            _uiState.update { cur ->
                cur.copy(
                    project = cur.project.copy(
                        tracks = cur.project.tracks.map { if (it.id == existing.id) it.copy(isVisible = true) else it }
                    ),
                    selectedTrackId = existing.id,
                    timelineWorkMode = TimelineWorkMode.MOTION
                )
            }
            refreshComposite()
            showToast("Selected 2D Scene Camera")
            return
        }
        val camTrack = Track(
            id = "track_camera_${UUID.randomUUID().toString().take(5)}",
            name = "2D Camera",
            type = TrackType.CAMERA,
            accentColorArgb = 0xFF30D158L,
            isVisible = true
        )
        pushHistory("Add 2D Camera", null, null, null)
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(tracks = listOf(camTrack) + cur.project.tracks),
                selectedTrackId = camTrack.id,
                timelineWorkMode = TimelineWorkMode.MOTION
            )
        }
        refreshComposite()
        showToast("2D Scene Camera Added")
        scheduleAutoSave()
    }

    fun updateCameraTransform(transform: (Transform2D) -> Transform2D) {
        ensureOrSelectCameraTrack()
        val st = _uiState.value
        val camTrack = st.project.tracks.firstOrNull { it.type == TrackType.CAMERA } ?: return
        val current = AnimationMath.evaluateTrackAtFrame(camTrack, st.playback.currentFrame).transform
        val next = transform(current)
        upsertTransformKeyframe(camTrack.id, st.playback.discreteFrameIndex, next, fromPerform = false)
    }

    fun updateCameraShake(intensity: Float, frequency: Float) {
        if (_uiState.value.project.tracks.none { it.type == TrackType.CAMERA }) {
            ensureOrSelectCameraTrack()
        }
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.type == TrackType.CAMERA) {
                            t.copy(
                                cameraShakeIntensity = intensity.coerceIn(0f, 1f),
                                cameraShakeFrequency = frequency.coerceIn(1f, 24f)
                            )
                        } else t
                    }
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun toggleTrackMotionBlur(trackId: String, enabled: Boolean, strength: Float) {
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id == trackId) {
                            t.copy(motionBlurEnabled = enabled, motionBlurStrength = strength.coerceIn(0.1f, 1.4f))
                        } else t
                    }
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun toggleGlobalMotionBlur(enabled: Boolean, strength: Float) {
        _uiState.update { cur ->
            cur.copy(
                project = cur.project.copy(
                    globalMotionBlurEnabled = enabled,
                    globalMotionBlurStrength = strength.coerceIn(0.1f, 1.4f)
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun autoDetectAudioBeats() {
        viewModelScope.launch {
            val st = _uiState.value
            val audioClip = st.project.tracks.firstOrNull { it.type == TrackType.AUDIO }?.audioClips?.firstOrNull()
            if (audioClip == null) {
                showToast("Import an Audio track first")
                return@launch
            }
            val detected = audioEngine.detectBeatMarkers(
                path = audioClip.sourceUri,
                fps = st.project.fps,
                totalFrames = st.project.durationFrames,
                startFrame = audioClip.startFrame
            )
            if (detected.isEmpty()) {
                showToast("No distinct beats detected")
                return@launch
            }
            _uiState.update { cur ->
                val manual = cur.project.beatMarkers.filter { it.isManual }
                val merged = (manual + detected)
                    .distinctBy { it.frameIndex }
                    .sortedBy { it.frameIndex }
                cur.copy(project = cur.project.copy(beatMarkers = merged))
            }
            showToast("Auto-Detected ${detected.size} Beat Markers")
            scheduleAutoSave()
        }
    }

    fun dropManualBeatMarker() {
        val st = _uiState.value
        val frameIdx = st.playback.discreteFrameIndex
        val exists = st.project.beatMarkers.any { it.frameIndex == frameIdx }
        _uiState.update { cur ->
            val updated = if (exists) {
                cur.project.beatMarkers.filterNot { it.frameIndex == frameIdx }
            } else {
                (cur.project.beatMarkers + BeatMarker(
                    id = "beat_man_${UUID.randomUUID().toString().take(5)}",
                    frameIndex = frameIdx,
                    strength = 1f,
                    isManual = true
                )).sortedBy { it.frameIndex }
            }
            cur.copy(project = cur.project.copy(beatMarkers = updated))
        }
        showToast(if (exists) "Removed Beat @ F${frameIdx + 1}" else "Dropped Beat @ F${frameIdx + 1}")
        scheduleAutoSave()
    }

    fun clearBeatMarkers() {
        _uiState.update { cur -> cur.copy(project = cur.project.copy(beatMarkers = emptyList())) }
        showToast("Cleared Beat Markers")
        scheduleAutoSave()
    }

    // ──────────────────────────────────────────────
    // TIME-LAPSE REPLAY
    // ──────────────────────────────────────────────

    fun toggleTimeLapseReplay() {
        if (_uiState.value.isTimeLapsePlaying) {
            timeLapsePlayJob?.cancel()
            _uiState.update { it.copy(isTimeLapsePlaying = false) }
            return
        }
        val count = timeLapseRecorder.frameCount
        if (count == 0) {
            showToast("Draw on canvas to record Time-Lapse")
            return
        }
        _uiState.update { it.copy(isTimeLapsePlaying = true, timeLapseReplayIndex = 0) }
        timeLapsePlayJob?.cancel()
        timeLapsePlayJob = viewModelScope.launch {
            while (isActive && _uiState.value.isTimeLapsePlaying) {
                delay(90L)
                _uiState.update { st ->
                    val next = (st.timeLapseReplayIndex + 1) % timeLapseRecorder.frameCount.coerceAtLeast(1)
                    st.copy(timeLapseReplayIndex = next)
                }
            }
        }
    }

    fun scrubTimeLapse(index: Int) {
        _uiState.update { it.copy(timeLapseReplayIndex = index.coerceIn(0, (timeLapseRecorder.frameCount - 1).coerceAtLeast(0))) }
    }

    // ──────────────────────────────────────────────
    // GALLERY & AUTO-SAVE STORAGE
    // ──────────────────────────────────────────────

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(850L)
            val st = _uiState.value
            storageManager.saveProject(st.project, bitmapStore, st.stageBitmap)
        }
    }

    fun refreshGallery() {
        viewModelScope.launch {
            val st = _uiState.value
            storageManager.saveProject(st.project, bitmapStore, st.stageBitmap)
            val summaries = storageManager.listProjectSummaries()
            _uiState.update { it.copy(galleryProjects = summaries) }
        }
    }

    fun openProjectFromGallery(projectId: String) {
        enforceStateGuard()
        pausePlayback()
        viewModelScope.launch {
            val loaded = storageManager.loadProject(projectId, bitmapStore) ?: return@launch
            undoStack.clear(); redoStack.clear(); timeLapseRecorder.clear()
            val firstTrack = loaded.tracks.firstOrNull { it.type == TrackType.DRAWING }
            val firstLayer = firstTrack?.frames?.firstOrNull()?.layers?.lastOrNull()
            _uiState.update {
                it.copy(
                    project = loaded,
                    selectedTrackId = firstTrack?.id,
                    selectedLayerId = firstLayer?.id,
                    playback = it.playback.copy(currentFrame = 0f, isPlaying = false),
                    stageCamera = StageCamera.Default,
                    activePopover = ActivePopover.NONE
                )
            }
            refreshComposite(recordTimeLapse = true)
            loaded.tracks.firstOrNull { it.type == TrackType.AUDIO }?.audioClips?.firstOrNull()?.let { clip ->
                audioEngine.prepare(clip.sourceUri)
            }
            showToast("Opened ${loaded.title}")
        }
    }

    fun createNewProject(preset: CanvasPreset, customTitle: String = "Untitled Studio") {
        enforceStateGuard()
        pausePlayback()
        viewModelScope.launch {
            storageManager.saveProject(_uiState.value.project, bitmapStore, _uiState.value.stageBitmap)
            bitmapStore.clearAll()
            undoStack.clear(); redoStack.clear(); timeLapseRecorder.clear()
            val created = StarterStudioFactory.createBlankProject(preset, customTitle, bitmapStore)
            val firstTrack = created.tracks.first()
            val firstLayer = firstTrack.frames.first().layers.first()
            _uiState.update {
                it.copy(
                    project = created,
                    selectedTrackId = firstTrack.id,
                    selectedLayerId = firstLayer.id,
                    playback = it.playback.copy(currentFrame = 0f, isPlaying = false),
                    stageCamera = StageCamera.Default,
                    activePopover = ActivePopover.NONE
                )
            }
            refreshComposite(recordTimeLapse = true)
            scheduleAutoSave()
            showToast("Created ${preset.label}")
        }
    }

    fun duplicateGalleryProject(projectId: String) {
        viewModelScope.launch {
            storageManager.duplicateProject(projectId)
            refreshGallery()
            showToast("Project Duplicated")
        }
    }

    fun deleteGalleryProject(projectId: String) {
        viewModelScope.launch {
            if (projectId == _uiState.value.project.id) {
                showToast("Cannot delete active project")
                return@launch
            }
            storageManager.deleteProject(projectId)
            refreshGallery()
            showToast("Project Deleted")
        }
    }

    // ──────────────────────────────────────────────
    // MULTI-FORMAT EXPORT ENGINE
    // ──────────────────────────────────────────────

    fun selectExportFormat(format: ExportFormat) {
        _uiState.update { it.copy(exportState = it.exportState.copy(selectedFormat = format)) }
    }

    fun startExport(format: ExportFormat = _uiState.value.exportState.selectedFormat) {
        enforceStateGuard()
        pausePlayback()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    exportState = it.exportState.copy(
                        isExporting = true,
                        progress = 0.05f,
                        selectedFormat = format,
                        statusMessage = "Rendering ${format.label}..."
                    )
                )
            }
            val st = _uiState.value
            val result = runCatching {
                exportEngine.exportProject(
                    format = format,
                    project = st.project,
                    bitmapStore = bitmapStore,
                    timeLapseRecorder = timeLapseRecorder,
                    activeFrameIndex = st.playback.discreteFrameIndex,
                    selectedTrackId = st.selectedTrackId,
                    onProgress = { p ->
                        _uiState.update { cur -> cur.copy(exportState = cur.exportState.copy(progress = p)) }
                    }
                )
            }

            result.onSuccess { output ->
                _uiState.update { cur ->
                    cur.copy(
                        exportState = cur.exportState.copy(
                            isExporting = false,
                            progress = 1f,
                            lastFilePath = output.file.absolutePath,
                            lastFileSizeLabel = output.formattedSize,
                            lastMimeType = output.mimeType,
                            statusMessage = "Ready (${output.formattedSize})"
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update { cur ->
                    cur.copy(
                        exportState = cur.exportState.copy(
                            isExporting = false,
                            statusMessage = "Export error: ${err.message ?: "failed"}"
                        )
                    )
                }
            }
        }
    }

    fun saveLastExportToDownloads() {
        val path = _uiState.value.exportState.lastFilePath ?: return
        val mime = _uiState.value.exportState.lastMimeType ?: return
        viewModelScope.launch {
            val ok = exportEngine.saveToDownloads(File(path), mime)
            showToast(if (ok) "Saved to Downloads/DreamsStudio" else "Save Failed")
        }
    }

    fun buildShareIntentForLastExport(): Intent? {
        val path = _uiState.value.exportState.lastFilePath ?: return null
        val mime = _uiState.value.exportState.lastMimeType ?: return null
        return runCatching { exportEngine.buildShareIntent(File(path), mime) }.getOrNull()
    }

    // ──────────────────────────────────────────────
    // BACKGROUND STUDIO & SMART CANVAS SPLIT ZONES
    // ──────────────────────────────────────────────

    fun setBackgroundMode(mode: BackgroundMode) {
        pushHistory("Background ${mode.label}", null, null, null)
        _uiState.update { st ->
            val bg = st.project.backgroundStyle
            val updatedBg = if (mode == BackgroundMode.SPLIT_ZONES && bg.splitConfig.lines.isEmpty()) {
                val lines = SplitCanvasEngine.buildPresetDividers(SplitCanvasPreset.TWO_VERTICAL)
                val zones = SplitCanvasEngine.computeSplitZones(
                    lines,
                    st.project.resolution.widthPx.toFloat(),
                    st.project.resolution.heightPx.toFloat()
                )
                val palette = SplitCanvasEngine.defaultZonePalette()
                val zoneMap = zones.mapIndexed { idx, z -> z.zoneKey to palette[idx % palette.size] }.toMap()
                bg.copy(
                    mode = BackgroundMode.SPLIT_ZONES,
                    splitConfig = bg.splitConfig.copy(enabled = true, lines = lines, zoneColors = zoneMap)
                )
            } else {
                bg.copy(
                    mode = mode,
                    splitConfig = bg.splitConfig.copy(enabled = mode == BackgroundMode.SPLIT_ZONES)
                )
            }
            st.copy(
                project = st.project.copy(
                    backgroundColorArgb = updatedBg.solidColorArgb,
                    backgroundStyle = updatedBg
                ),
                editingSplitLines = if (mode == BackgroundMode.SPLIT_ZONES) st.editingSplitLines else false,
                editingGradientHandles = if (mode == BackgroundMode.LINEAR_GRADIENT || mode == BackgroundMode.RADIAL_GRADIENT) st.editingGradientHandles else false
            )
        }
        refreshComposite(recordTimeLapse = true)
        scheduleAutoSave()
    }

    fun setBackgroundSolidColor(argb: Long) {
        pushHistory("Background Color", null, null, null)
        _uiState.update { st ->
            st.copy(
                project = st.project.copy(
                    backgroundColorArgb = argb,
                    backgroundStyle = st.project.backgroundStyle.copy(
                        mode = BackgroundMode.SOLID,
                        solidColorArgb = argb,
                        splitConfig = st.project.backgroundStyle.splitConfig.copy(enabled = false)
                    )
                ),
                editingSplitLines = false,
                editingGradientHandles = false
            )
        }
        refreshComposite(recordTimeLapse = true)
        showToast("Background Updated")
        scheduleAutoSave()
    }

    fun setBackgroundGradient(mode: BackgroundMode, colors: List<Long>) {
        val safeMode = if (mode == BackgroundMode.RADIAL_GRADIENT) BackgroundMode.RADIAL_GRADIENT else BackgroundMode.LINEAR_GRADIENT
        pushHistory("Background Gradient", null, null, null)
        _uiState.update { st ->
            st.copy(
                project = st.project.copy(
                    backgroundStyle = st.project.backgroundStyle.copy(
                        mode = safeMode,
                        gradientColors = colors.ifEmpty { listOf(0xFF101420L, 0xFF0A84FFL) },
                        splitConfig = st.project.backgroundStyle.splitConfig.copy(enabled = false)
                    )
                ),
                editingSplitLines = false
            )
        }
        refreshComposite(recordTimeLapse = true)
        showToast("${safeMode.label} Gradient Applied")
        scheduleAutoSave()
    }

    fun setGradientStopColor(index: Int, argb: Long) {
        _uiState.update { st ->
            val cur = st.project.backgroundStyle.gradientColors.toMutableList()
            if (index in cur.indices) {
                cur[index] = argb
            } else if (cur.size < 3) {
                cur.add(argb)
            }
            st.copy(
                project = st.project.copy(
                    backgroundStyle = st.project.backgroundStyle.copy(gradientColors = cur)
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun toggleGradientThirdStop() {
        _uiState.update { st ->
            val cur = st.project.backgroundStyle.gradientColors
            val next = if (cur.size >= 3) cur.take(2) else cur + st.activeColorArgb
            st.copy(
                project = st.project.copy(
                    backgroundStyle = st.project.backgroundStyle.copy(gradientColors = next)
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun updateGradientHandle(isEnd: Boolean, normX: Float, normY: Float) {
        val nx = normX.coerceIn(0f, 1f)
        val ny = normY.coerceIn(0f, 1f)
        _uiState.update { st ->
            val bg = st.project.backgroundStyle
            val updated = if (isEnd) bg.copy(gradientEndX = nx, gradientEndY = ny) else bg.copy(gradientStartX = nx, gradientStartY = ny)
            st.copy(project = st.project.copy(backgroundStyle = updated))
        }
        refreshComposite()
    }

    fun toggleGradientHandleEditing(enable: Boolean? = null) {
        _uiState.update { st ->
            val next = enable ?: !st.editingGradientHandles
            val bg = st.project.backgroundStyle
            val ensuredBg = if (next && bg.mode != BackgroundMode.LINEAR_GRADIENT && bg.mode != BackgroundMode.RADIAL_GRADIENT) {
                bg.copy(mode = BackgroundMode.LINEAR_GRADIENT)
            } else bg
            st.copy(
                project = st.project.copy(backgroundStyle = ensuredBg),
                editingGradientHandles = next,
                editingSplitLines = if (next) false else st.editingSplitLines,
                activePopover = if (next) ActivePopover.NONE else st.activePopover
            )
        }
        refreshComposite()
    }

    fun applySplitPreset(preset: SplitCanvasPreset, openStageHandles: Boolean = true) {
        val st = _uiState.value
        val w = st.project.resolution.widthPx.toFloat()
        val h = st.project.resolution.heightPx.toFloat()
        val lines = SplitCanvasEngine.buildPresetDividers(preset)
        val zones = SplitCanvasEngine.computeSplitZones(lines, w, h)
        val palette = SplitCanvasEngine.defaultZonePalette()
        val zoneColors = zones.mapIndexed { idx, z -> z.zoneKey to palette[idx % palette.size] }.toMap()

        pushHistory("Split: ${preset.label}", null, null, null)
        _uiState.update { cur ->
            val bg = cur.project.backgroundStyle
            cur.copy(
                project = cur.project.copy(
                    backgroundStyle = bg.copy(
                        mode = BackgroundMode.SPLIT_ZONES,
                        splitConfig = bg.splitConfig.copy(
                            enabled = true,
                            lines = lines,
                            zoneColors = zoneColors
                        )
                    )
                ),
                editingSplitLines = openStageHandles,
                editingGradientHandles = false,
                activePopover = if (openStageHandles) ActivePopover.NONE else cur.activePopover
            )
        }
        refreshComposite(recordTimeLapse = true)
        showToast("${preset.label} Split — Drop Color Swatch into any zone!")
        scheduleAutoSave()
    }

    fun addCustomSplitLine() {
        val st = _uiState.value
        val existing = st.project.backgroundStyle.splitConfig.lines
        val idx = existing.size
        val newLine = when (idx % 4) {
            0 -> SplitDividerLine("split_c_${UUID.randomUUID().toString().take(4)}", 0.5f, 0.05f, 0.5f, 0.95f)
            1 -> SplitDividerLine("split_c_${UUID.randomUUID().toString().take(4)}", 0.05f, 0.5f, 0.95f, 0.5f)
            2 -> SplitDividerLine("split_c_${UUID.randomUUID().toString().take(4)}", 0.1f, 0.88f, 0.9f, 0.12f)
            else -> SplitDividerLine("split_c_${UUID.randomUUID().toString().take(4)}", 0.12f, 0.12f, 0.88f, 0.88f)
        }
        val nextLines = existing + newLine
        val w = st.project.resolution.widthPx.toFloat()
        val h = st.project.resolution.heightPx.toFloat()
        val zones = SplitCanvasEngine.computeSplitZones(nextLines, w, h)
        val palette = SplitCanvasEngine.defaultZonePalette()
        val existingColors = st.project.backgroundStyle.splitConfig.zoneColors
        val nextColors = zones.mapIndexed { i, z ->
            val inherited = existingColors[z.zoneKey.dropLast(1)]
            z.zoneKey to (existingColors[z.zoneKey] ?: inherited ?: palette[i % palette.size])
        }.toMap()

        pushHistory("Add Split Line", null, null, null)
        _uiState.update { cur ->
            val bg = cur.project.backgroundStyle
            cur.copy(
                project = cur.project.copy(
                    backgroundStyle = bg.copy(
                        mode = BackgroundMode.SPLIT_ZONES,
                        splitConfig = bg.splitConfig.copy(
                            enabled = true,
                            lines = nextLines,
                            zoneColors = nextColors
                        )
                    )
                ),
                editingSplitLines = true,
                editingGradientHandles = false
            )
        }
        refreshComposite(recordTimeLapse = true)
        showToast("Added Split Line (${nextLines.size})")
        scheduleAutoSave()
    }

    fun removeSplitLine(lineId: String) {
        val st = _uiState.value
        val nextLines = st.project.backgroundStyle.splitConfig.lines.filterNot { it.id == lineId }
        pushHistory("Remove Split Line", null, null, null)
        _uiState.update { cur ->
            val bg = cur.project.backgroundStyle
            cur.copy(
                project = cur.project.copy(
                    backgroundStyle = bg.copy(
                        mode = if (nextLines.isEmpty()) BackgroundMode.SOLID else BackgroundMode.SPLIT_ZONES,
                        splitConfig = bg.splitConfig.copy(
                            enabled = nextLines.isNotEmpty(),
                            lines = nextLines
                        )
                    )
                ),
                editingSplitLines = nextLines.isNotEmpty() && cur.editingSplitLines
            )
        }
        refreshComposite(recordTimeLapse = true)
        scheduleAutoSave()
    }

    fun moveSplitLineHandle(lineId: String, handleType: Int, normX: Float, normY: Float) {
        val nx = normX.coerceIn(0.02f, 0.98f)
        val ny = normY.coerceIn(0.02f, 0.98f)
        _uiState.update { st ->
            val bg = st.project.backgroundStyle
            val updatedLines = bg.splitConfig.lines.map { line ->
                if (line.id != lineId) line
                else when (handleType) {
                    1 -> line.copy(x1 = nx, y1 = ny)
                    2 -> line.copy(x2 = nx, y2 = ny)
                    else -> {
                        val mx = (line.x1 + line.x2) * 0.5f
                        val my = (line.y1 + line.y2) * 0.5f
                        val dx = nx - mx
                        val dy = ny - my
                        line.copy(
                            x1 = (line.x1 + dx).coerceIn(0f, 1f),
                            y1 = (line.y1 + dy).coerceIn(0f, 1f),
                            x2 = (line.x2 + dx).coerceIn(0f, 1f),
                            y2 = (line.y2 + dy).coerceIn(0f, 1f)
                        )
                    }
                }
            }
            st.copy(
                project = st.project.copy(
                    backgroundStyle = bg.copy(splitConfig = bg.splitConfig.copy(lines = updatedLines))
                )
            )
        }
        refreshComposite()
    }

    fun updateSplitDividerStyle(show: Boolean? = null, widthPx: Float? = null, colorArgb: Long? = null) {
        _uiState.update { st ->
            val bg = st.project.backgroundStyle
            val sc = bg.splitConfig
            st.copy(
                project = st.project.copy(
                    backgroundStyle = bg.copy(
                        splitConfig = sc.copy(
                            showDividers = show ?: sc.showDividers,
                            dividerWidthPx = (widthPx ?: sc.dividerWidthPx).coerceIn(1f, 36f),
                            dividerColorArgb = colorArgb ?: sc.dividerColorArgb
                        )
                    )
                )
            )
        }
        refreshComposite()
        scheduleAutoSave()
    }

    fun toggleSplitLineEditing(enable: Boolean? = null) {
        val st = _uiState.value
        val next = enable ?: !st.editingSplitLines
        if (next && st.project.backgroundStyle.splitConfig.lines.isEmpty()) {
            applySplitPreset(SplitCanvasPreset.TWO_VERTICAL, openStageHandles = true)
            return
        }
        _uiState.update { cur ->
            val bg = cur.project.backgroundStyle
            cur.copy(
                project = cur.project.copy(
                    backgroundStyle = if (next) bg.copy(mode = BackgroundMode.SPLIT_ZONES, splitConfig = bg.splitConfig.copy(enabled = true)) else bg
                ),
                editingSplitLines = next,
                editingGradientHandles = if (next) false else cur.editingGradientHandles,
                activePopover = if (next) ActivePopover.NONE else cur.activePopover
            )
        }
        refreshComposite()
    }

    fun applySplitZonesToBackground() {
        _uiState.update { st ->
            st.copy(
                editingSplitLines = false,
                activePopover = ActivePopover.NONE
            )
        }
        refreshComposite(recordTimeLapse = true)
        showToast("Split Zones Applied to Background")
        scheduleAutoSave()
    }

    fun bakeSplitZonesToNewLayer() {
        val st = _uiState.value
        val drawingTrack = st.project.tracks.firstOrNull { it.id == st.selectedTrackId && it.type == TrackType.DRAWING }
            ?: st.project.tracks.firstOrNull { it.type == TrackType.DRAWING }
            ?: return
        val frame = drawingTrack.frameAt(st.playback.discreteFrameIndex) ?: drawingTrack.frames.firstOrNull() ?: return
        val w = st.project.resolution.widthPx
        val h = st.project.resolution.heightPx
        val bg = st.project.backgroundStyle
        val baked = SplitCanvasEngine.bakeSplitZonesToBitmap(bg.splitConfig, bg.solidColorArgb, w, h)
        val newLayerId = "l_split_${UUID.randomUUID().toString().take(6)}"
        bitmapStore.putBitmap(frame.id, newLayerId, baked)
        pushHistory("Bake Split to Layer", null, null, null)
        mutateFrame(drawingTrack.id, frame.id) { f ->
            f.copy(layers = f.layers + Layer(id = newLayerId, name = "Split Zones"))
        }
        _uiState.update {
            it.copy(
                selectedTrackId = drawingTrack.id,
                selectedLayerId = newLayerId,
                editingSplitLines = false,
                activePopover = ActivePopover.NONE
            )
        }
        refreshComposite(recordTimeLapse = true)
        showToast("Split Zones Baked to New Layer")
        scheduleAutoSave()
    }

    // ──────────────────────────────────────────────
    // BEGINNER-FRIENDLY VISUAL MOTION (DRAW PATH, A -> B, 3-TAB MOTION CARD)
    // ──────────────────────────────────────────────

    private fun resolveMotionTargetTrack(): Track? {
        val st = _uiState.value
        val sel = st.selectedTrack
        if (sel != null && sel.type != TrackType.AUDIO) return sel
        return st.project.tracks.firstOrNull { it.type != TrackType.AUDIO }
    }

    fun startDrawMotionPath() {
        enforceStateGuard()
        pausePlayback()
        val track = resolveMotionTargetTrack() ?: return
        val st = _uiState.value
        val startF = st.playback.discreteFrameIndex
        _uiState.update { cur ->
            cur.copy(
                selectedTrackId = track.id,
                timelineSheetMode = TimelineSheetMode.EXPANDED,
                timelineWorkMode = TimelineWorkMode.MOTION,
                activePopover = ActivePopover.NONE,
                visualABSession = null,
                drawPathSession = MotionPathDrawSession(
                    trackId = track.id,
                    startFrame = startF,
                    durationFrames = cur.easyMotionDurationFrames.coerceIn(6, (cur.project.durationFrames - 1).coerceAtLeast(6)),
                    autoOrientAlongPath = true,
                    feel = cur.easyMotionFeel
                )
            )
        }
        showToast("Sketch motion path on stage with stylus")
    }

    fun beginSketchingMotionPath(canvasX: Float, canvasY: Float) {
        _uiState.update { st ->
            val sess = st.drawPathSession ?: return@update st
            st.copy(drawPathSession = sess.copy(rawPoints = listOf(canvasX to canvasY), isSketching = true))
        }
    }

    fun appendDrawMotionPathPoint(canvasX: Float, canvasY: Float) {
        _uiState.update { st ->
            val sess = st.drawPathSession ?: return@update st
            val last = sess.rawPoints.lastOrNull()
            if (last != null && kotlin.math.hypot(canvasX - last.first, canvasY - last.second) < 5f) {
                return@update st
            }
            st.copy(drawPathSession = sess.copy(rawPoints = sess.rawPoints + (canvasX to canvasY)))
        }
    }

    fun finishSketchingMotionPath() {
        val st = _uiState.value
        val sess = st.drawPathSession ?: return
        val track = st.project.tracks.firstOrNull { it.id == sess.trackId } ?: return
        if (sess.rawPoints.size < 2) {
            _uiState.update { it.copy(drawPathSession = sess.copy(isSketching = false)) }
            return
        }
        val baseT = AnimationMath.evaluateTrackAtFrame(track, sess.startFrame.toFloat()).transform
        val fittedKeys = MotionPathFitter.fitMotionPathKeyframes(
            rawStagePoints = sess.rawPoints,
            baseTransform = baseT,
            canvasWidth = st.project.resolution.widthPx.toFloat(),
            canvasHeight = st.project.resolution.heightPx.toFloat(),
            startFrame = sess.startFrame,
            durationFrames = sess.durationFrames,
            autoOrientAlongPath = sess.autoOrientAlongPath,
            feel = sess.feel
        )
        if (fittedKeys.isEmpty()) {
            _uiState.update { it.copy(drawPathSession = sess.copy(isSketching = false, rawPoints = emptyList())) }
            showToast("Draw a longer path")
            return
        }

        pushHistory("Draw Motion Path", null, null, null)
        _uiState.update { cur ->
            val maxNeededDuration = (fittedKeys.maxOf { it.frameIndex } + 1).coerceAtLeast(cur.project.durationFrames)
            cur.copy(
                project = cur.project.copy(
                    durationFrames = maxNeededDuration,
                    outFrame = maxNeededDuration - 1,
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else t.copy(
                            keyframeTracks = MotionEngine.upsertKeyframes(
                                t.keyframeTracks,
                                KeyframeProperty.TRANSFORM,
                                fittedKeys
                            )
                        )
                    }
                ),
                drawPathSession = null,
                playback = cur.playback.copy(currentFrame = sess.startFrame.toFloat())
            )
        }
        refreshComposite()
        startPlayback()
        showToast("Motion Path Created (${fittedKeys.size} keys)")
        scheduleAutoSave()
    }

    fun updateDrawMotionPathOptions(durationFrames: Int? = null, autoOrient: Boolean? = null, feel: MotionFeel? = null) {
        _uiState.update { st ->
            val sess = st.drawPathSession ?: return@update st
            st.copy(
                easyMotionDurationFrames = durationFrames ?: st.easyMotionDurationFrames,
                easyMotionFeel = feel ?: st.easyMotionFeel,
                drawPathSession = sess.copy(
                    durationFrames = (durationFrames ?: sess.durationFrames).coerceIn(4, 120),
                    autoOrientAlongPath = autoOrient ?: sess.autoOrientAlongPath,
                    feel = feel ?: sess.feel
                )
            )
        }
    }

    fun cancelDrawMotionPath() {
        _uiState.update { it.copy(drawPathSession = null) }
    }

    fun startVisualABMode() {
        enforceStateGuard()
        pausePlayback()
        val track = resolveMotionTargetTrack() ?: return
        val st = _uiState.value
        val startF = st.playback.discreteFrameIndex.coerceIn(0, (st.project.durationFrames - 4).coerceAtLeast(0))
        val endF = (startF + st.easyMotionDurationFrames).coerceIn(startF + 2, (st.project.durationFrames - 1).coerceAtLeast(startF + 2))
        val transformA = AnimationMath.evaluateTrackAtFrame(track, startF.toFloat()).transform
        val existingEnd = AnimationMath.evaluateTrackAtFrame(track, endF.toFloat()).transform
        val isSamePos = kotlin.math.hypot(existingEnd.translateX - transformA.translateX, existingEnd.translateY - transformA.translateY) < 8f &&
            abs(existingEnd.rotationDegrees - transformA.rotationDegrees) < 2f &&
            abs(existingEnd.scaleX - transformA.scaleX) < 0.03f
        val transformB = if (isSamePos) {
            transformA.copy(
                translateX = transformA.translateX + st.project.resolution.widthPx * 0.16f,
                translateY = transformA.translateY - st.project.resolution.heightPx * 0.08f
            )
        } else existingEnd

        val session = VisualABSession(
            trackId = track.id,
            startFrame = startF,
            endFrame = endF,
            transformA = transformA,
            transformB = transformB,
            activeGhostIsB = true,
            feel = st.easyMotionFeel
        )
        pushHistory("Visual A -> B Move", null, null, null)
        _uiState.update { cur ->
            cur.copy(
                selectedTrackId = track.id,
                timelineSheetMode = TimelineSheetMode.EXPANDED,
                timelineWorkMode = TimelineWorkMode.MOTION,
                activePopover = ActivePopover.NONE,
                drawPathSession = null,
                visualABSession = session
            )
        }
        syncVisualABToKeyframes(session)
        showToast("Drag Green Start (A) & Red End (B) ghosts on stage")
    }

    private fun syncVisualABToKeyframes(session: VisualABSession) {
        val keys = MotionPathFitter.buildABKeyframes(
            startFrame = session.startFrame,
            endFrame = session.endFrame,
            transformA = session.transformA,
            transformB = session.transformB,
            feel = session.feel
        )
        _uiState.update { st ->
            st.copy(
                project = st.project.copy(
                    tracks = st.project.tracks.map { t ->
                        if (t.id != session.trackId) t
                        else t.copy(
                            keyframeTracks = MotionEngine.upsertKeyframes(
                                t.keyframeTracks,
                                KeyframeProperty.TRANSFORM,
                                keys
                            )
                        )
                    }
                )
            )
        }
        refreshComposite()
    }

    fun selectVisualABGhost(isB: Boolean) {
        _uiState.update { st ->
            val sess = st.visualABSession ?: return@update st
            st.copy(
                visualABSession = sess.copy(activeGhostIsB = isB),
                playback = st.playback.copy(currentFrame = (if (isB) sess.endFrame else sess.startFrame).toFloat())
            )
        }
        refreshComposite()
    }

    fun dragVisualABGhost(isB: Boolean, dx: Float, dy: Float, scaleFactor: Float = 1f, rotDelta: Float = 0f) {
        val cur = _uiState.value.visualABSession ?: return
        val updated = if (isB) {
            cur.copy(
                activeGhostIsB = true,
                transformB = cur.transformB.copy(
                    translateX = cur.transformB.translateX + dx,
                    translateY = cur.transformB.translateY + dy,
                    scaleX = (cur.transformB.scaleX * scaleFactor).coerceIn(0.15f, 4f),
                    scaleY = (cur.transformB.scaleY * scaleFactor).coerceIn(0.15f, 4f),
                    rotationDegrees = cur.transformB.rotationDegrees + rotDelta
                )
            )
        } else {
            cur.copy(
                activeGhostIsB = false,
                transformA = cur.transformA.copy(
                    translateX = cur.transformA.translateX + dx,
                    translateY = cur.transformA.translateY + dy,
                    scaleX = (cur.transformA.scaleX * scaleFactor).coerceIn(0.15f, 4f),
                    scaleY = (cur.transformA.scaleY * scaleFactor).coerceIn(0.15f, 4f),
                    rotationDegrees = cur.transformA.rotationDegrees + rotDelta
                )
            )
        }
        _uiState.update { it.copy(visualABSession = updated) }
        syncVisualABToKeyframes(updated)
    }

    fun setVisualABGhostScaleRot(isB: Boolean, scale: Float, rotDeg: Float) {
        val cur = _uiState.value.visualABSession ?: return
        val s = scale.coerceIn(0.15f, 4f)
        val updated = if (isB) {
            cur.copy(transformB = cur.transformB.copy(scaleX = s, scaleY = s, rotationDegrees = rotDeg))
        } else {
            cur.copy(transformA = cur.transformA.copy(scaleX = s, scaleY = s, rotationDegrees = rotDeg))
        }
        _uiState.update { it.copy(visualABSession = updated) }
        syncVisualABToKeyframes(updated)
    }

    fun setVisualABDuration(durationFrames: Int) {
        val st = _uiState.value
        val cur = st.visualABSession ?: return
        val maxEnd = (st.project.durationFrames - 1).coerceAtLeast(cur.startFrame + 2)
        val updated = cur.copy(endFrame = (cur.startFrame + durationFrames).coerceIn(cur.startFrame + 2, maxEnd))
        _uiState.update { it.copy(visualABSession = updated, easyMotionDurationFrames = durationFrames) }
        syncVisualABToKeyframes(updated)
    }

    fun setVisualABFeel(feel: MotionFeel) {
        val cur = _uiState.value.visualABSession ?: return
        val updated = cur.copy(feel = feel)
        _uiState.update { it.copy(visualABSession = updated, easyMotionFeel = feel) }
        syncVisualABToKeyframes(updated)
    }

    fun commitVisualABAndPlay() {
        val sess = _uiState.value.visualABSession ?: return
        syncVisualABToKeyframes(sess)
        _uiState.update {
            it.copy(
                visualABSession = null,
                playback = it.playback.copy(currentFrame = sess.startFrame.toFloat())
            )
        }
        refreshComposite()
        startPlayback()
        showToast("A → B Motion Applied (${sess.feel.label})")
        scheduleAutoSave()
    }

    fun cancelVisualABMode() {
        _uiState.update { it.copy(visualABSession = null) }
    }

    fun setEasyMotionTab(tab: EasyMotionTab) {
        _uiState.update { it.copy(easyMotionTab = tab) }
    }

    fun setEasyMotionDuration(frames: Int) {
        _uiState.update { it.copy(easyMotionDurationFrames = frames.coerceIn(4, 96)) }
    }

    fun setEasyMotionFeel(feel: MotionFeel) {
        _uiState.update { it.copy(easyMotionFeel = feel) }
    }

    fun applyEasyMotionPreset(preset: EasyMotionPreset) {
        val st = _uiState.value
        val track = resolveMotionTargetTrack() ?: return
        val baseT = AnimationMath.evaluateTrackAtFrame(track, st.playback.currentFrame).transform
        val bundle = MotionPathFitter.buildEasyMotionPreset(
            preset = preset,
            baseTransform = baseT,
            playheadFrame = st.playback.discreteFrameIndex,
            durationFrames = st.easyMotionDurationFrames,
            projectDurationFrames = st.project.durationFrames,
            feel = st.easyMotionFeel
        )
        pushHistory("Animate: ${preset.label}", null, null, null)
        _uiState.update { cur ->
            cur.copy(
                selectedTrackId = track.id,
                project = cur.project.copy(
                    tracks = cur.project.tracks.map { t ->
                        if (t.id != track.id) t
                        else {
                            var channels = t.keyframeTracks
                            bundle.propertyKeyframes.forEach { (prop, kfs) ->
                                channels = MotionEngine.upsertKeyframes(channels, prop, kfs)
                            }
                            t.copy(
                                keyframeTracks = channels,
                                revealMask = bundle.updatedMask ?: t.revealMask
                            )
                        }
                    }
                ),
                activePopover = ActivePopover.NONE,
                timelineSheetMode = TimelineSheetMode.EXPANDED,
                timelineWorkMode = TimelineWorkMode.MOTION
            )
        }
        refreshComposite()
        startPlayback()
        showToast("Applied ${preset.label}")
        scheduleAutoSave()
    }

    override fun onCleared() {
        playbackJob?.cancel()
        timeLapsePlayJob?.cancel()
        audioEngine.release()
        clearModalBuffers()
        preStrokeBackup?.recycle()
        selectionMaskBitmap?.recycle()
        _uiState.value.selectionOverlayBitmap?.recycle()
        clipboardBitmap?.recycle()
        referenceImageBitmap?.recycle()
        timeLapseRecorder.clear()
        super.onCleared()
    }
}
