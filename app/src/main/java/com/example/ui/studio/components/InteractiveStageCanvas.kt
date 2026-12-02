package com.example.ui.studio.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.domain.math.AnimationMath
import com.example.domain.model.BackgroundMode
import com.example.domain.model.BackgroundStyle
import com.example.domain.model.DrawingGuideConfig
import com.example.domain.model.DrawingGuideType
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeValue
import com.example.domain.model.MotionPathDrawSession
import com.example.domain.model.RevealMaskState
import com.example.domain.model.RevealMaskType
import com.example.domain.model.SecondaryMode
import com.example.domain.model.SelectionShape
import com.example.domain.model.SnapGuideLine
import com.example.domain.model.SplitCanvasConfig
import com.example.domain.model.SymmetryMode
import com.example.domain.model.TimelineSheetMode
import com.example.domain.model.TimelineWorkMode
import com.example.domain.model.Track
import com.example.domain.model.Transform2D
import com.example.domain.model.TransformMode
import com.example.domain.model.VisualABSession
import com.example.engine.bitmap.BitmapLayerStore
import com.example.engine.bitmap.SplitCanvasEngine
import com.example.ui.studio.DreamsUiState
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateAudioGreen
import com.example.ui.theme.ProcreateBlue
import com.example.ui.theme.ProcreateKeyframeGold
import com.example.ui.theme.ProcreatePerformRed
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hardware-accelerated edge-to-edge Procreate Stage Canvas.
 * Supports:
 * - GPU-accelerated 2-finger Pan/Zoom/Twist + quick-pinch to fit
 * - 2-finger tap Undo / 3-finger tap Redo
 * - Pen Only (Palm Rejection) where single finger never draws while 2-finger navigation works
 * - Stylus pressure & velocity drawing + 400ms stationary hold QuickShape snapping
 * - Long-press Eyedropper Loupe magnifying ring
 * - Live Selection (Rectangle / Freehand Lasso / Magic Wand + marching ants)
 * - Interactive Transform & 5x5 Warp Mesh / Distort handles
 * - Live Liquify displacement drag
 * - Motion Mode On-Canvas Bezier Motion Path with draggable curve handles + Pivot Crosshair + Auto-Key / Perform live drag
 * - Drawing Guides (2D Grid, Isometric, 1-Pt/2-Pt Perspective, Assisted Symmetry axes)
 */
@Composable
fun InteractiveStageCanvas(
    uiState: DreamsUiState,
    isAdjustingBrushSize: Boolean,
    onBeginStroke: (Float, Float, Float) -> Unit,
    onContinueStroke: (Float, Float, Float) -> Unit,
    onEndStroke: () -> Unit,
    onTriggerQuickShape: () -> Unit,
    onSampleEyedropper: (screenX: Float, screenY: Float, canvasX: Float, canvasY: Float, commit: Boolean) -> Unit,
    onCameraTransform: (panX: Float, panY: Float, zoomFactor: Float, rotDelta: Float) -> Unit,
    onResetCamera: () -> Unit,
    onTwoFingerTapUndo: () -> Unit,
    onThreeFingerTapRedo: () -> Unit,
    onSelectionRectUpdate: (Float, Float, Float, Float, Boolean) -> Unit,
    onSelectionLassoUpdate: (List<Pair<Float, Float>>, Boolean) -> Unit,
    onMagicWandTap: (Float, Float) -> Unit,
    onTransformDrag: (dx: Float, dy: Float, scale: Float, rot: Float, isDragging: Boolean) -> Unit,
    onTransformFinishHighRes: () -> Unit,
    onDragWarpNode: (nodeIdx: Int, dx: Float, dy: Float, isDragging: Boolean) -> Unit,
    onDragDistortCorner: (cornerIdx: Int, dx: Float, dy: Float, isDragging: Boolean) -> Unit,
    onLiquifyDrag: (canvasX: Float, canvasY: Float, dx: Float, dy: Float, isDragging: Boolean) -> Unit,
    onLiveMotionDrag: (dx: Float, dy: Float, scale: Float, rot: Float) -> Unit,
    onClearSnapGuides: () -> Unit,
    onMovePivot: (anchorX: Float, anchorY: Float) -> Unit,
    onDragMotionPathControl: (keyframeId: String, dx: Float, dy: Float) -> Unit,
    onUpdateRevealMask: ((RevealMaskState) -> RevealMaskState) -> Unit,
    onMoveSplitLineHandle: (lineId: String, handleType: Int, normX: Float, normY: Float) -> Unit,
    onUpdateGradientHandle: (isEnd: Boolean, normX: Float, normY: Float) -> Unit,
    onBeginDrawMotionPath: (canvasX: Float, canvasY: Float) -> Unit,
    onAppendDrawMotionPath: (canvasX: Float, canvasY: Float) -> Unit,
    onFinishDrawMotionPath: () -> Unit,
    onDragVisualABGhost: (isB: Boolean, dx: Float, dy: Float, scale: Float, rot: Float) -> Unit,
    onSelectVisualABGhost: (isB: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalProcreatePalette.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // Animated marching ants phase
    val antsTransition = rememberInfiniteTransition(label = "marching_ants")
    val antsPhase by antsTransition.animateFloat(
        initialValue = 0f,
        targetValue = 20f,
        animationSpec = infiniteRepeatable(tween(600, easing = LinearEasing), RepeatMode.Restart),
        label = "ants_phase"
    )

    // Live cursor & gesture state
    var cursorCanvasPos by remember { mutableStateOf<Offset?>(null) }
    var activeQuickShapeJob by remember { mutableStateOf<Job?>(null) }
    var activeEyedropperJob by remember { mutableStateOf<Job?>(null) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.stageBg)
            .clipToBounds()
            .testTag("interactive_stage_canvas")
    ) {
        val viewW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val viewH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val projW = uiState.project.resolution.widthPx.toFloat()
        val projH = uiState.project.resolution.heightPx.toFloat()
        val fitMarginPx = with(density) { 44.dp.toPx() }
        val fitScale = min((viewW - fitMarginPx * 2f).coerceAtLeast(64f) / projW, (viewH - fitMarginPx * 2f).coerceAtLeast(64f) / projH)
        val cam = uiState.stageCamera
        val latestUiState by rememberUpdatedState(uiState)
        val latestViewW by rememberUpdatedState(viewW)
        val latestViewH by rememberUpdatedState(viewH)
        val latestFitScale by rememberUpdatedState(fitScale)

        fun screenToCanvas(screenPt: Offset): Offset {
            val c = latestUiState.stageCamera
            val dx = screenPt.x - (latestViewW * 0.5f + c.panX)
            val dy = screenPt.y - (latestViewH * 0.5f + c.panY)
            val rad = Math.toRadians((-c.rotationDegrees).toDouble())
            val rx = (dx * cos(rad) - dy * sin(rad)).toFloat()
            val ry = (dx * sin(rad) + dy * cos(rad)).toFloat()
            val invScale = 1f / (c.zoom * latestFitScale).coerceAtLeast(0.05f)
            return Offset(rx * invScale + projW * 0.5f, ry * invScale + projH * 0.5f)
        }

        fun screenDeltaToCanvasDelta(delta: Offset): Offset {
            val c = latestUiState.stageCamera
            val rad = Math.toRadians((-c.rotationDegrees).toDouble())
            val rx = (delta.x * cos(rad) - delta.y * sin(rad)).toFloat()
            val ry = (delta.x * sin(rad) + delta.y * cos(rad)).toFloat()
            val invScale = 1f / (c.zoom * latestFitScale).coerceAtLeast(0.05f)
            return Offset(rx * invScale, ry * invScale)
        }

        fun activeTrackTransform(state: DreamsUiState): Transform2D {
            val track = state.selectedTrack ?: return Transform2D.Identity
            return AnimationMath.composeWorldTransform(
                track = track,
                allTracks = state.project.tracks,
                frameTime = state.playback.currentFrame,
                canvasWidth = projW,
                canvasHeight = projH
            )
        }

        val stageBitmap = uiState.stageBitmap

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(projW, projH) {
                    awaitPointerEventScope {
                        var isDrawing = false
                        var isEyedropping = false
                        var multiTouchActive = false
                        var maxPointersSeen = 0
                        var multiTouchMoved = false
                        var gestureStartTime = 0L
                        var prevCentroid = Offset.Zero
                        var prevSpan = 0f
                        var prevAngle = 0f
                        var prevSingleScreen = Offset.Zero
                        var selStartCanvas = Offset.Zero
                        val lassoBuffer = mutableListOf<Pair<Float, Float>>()
                        var activeWarpNode = -1
                        var activeDistortCorner = -1
                        var activeMotionCtrlKfId: String? = null
                        var draggingPivot = false
                        var activeMaskHandle = -1 // 0=center, 1=left, 2=right, 3=top, 4=bottom
                        var activeSplitLineId: String? = null
                        var activeSplitHandleType = -1 // 0=mid, 1=p1, 2=p2
                        var activeGradientHandle = -1 // 0=start, 1=end
                        var sketchingMotionPath = false
                        var draggingVisualABGhost: Boolean? = null // false=A, true=B

                        while (true) {
                            val event = awaitPointerEvent()
                            val state = latestUiState
                            val activeChanges = event.changes.filter { it.pressed }
                            val count = activeChanges.size

                            if (count > maxPointersSeen) maxPointersSeen = count

                            // ── MULTI-TOUCH (2+ FINGERS): PAN / ZOOM / TWIST / 2-TAP UNDO / 3-TAP REDO ──
                            if (count >= 2) {
                                activeQuickShapeJob?.cancel()
                                activeEyedropperJob?.cancel()
                                if (isDrawing) {
                                    onEndStroke()
                                    isDrawing = false
                                    cursorCanvasPos = null
                                }
                                val p0 = activeChanges[0].position
                                val p1 = activeChanges[1].position
                                val centroid = (p0 + p1) * 0.5f
                                val span = hypot(p1.x - p0.x, p1.y - p0.y).coerceAtLeast(10f)
                                val angle = Math.toDegrees(atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())).toFloat()

                                if (!multiTouchActive) {
                                    multiTouchActive = true
                                    multiTouchMoved = false
                                    gestureStartTime = System.currentTimeMillis()
                                    prevCentroid = centroid
                                    prevSpan = span
                                    prevAngle = angle
                                } else {
                                    val panDelta = centroid - prevCentroid
                                    val zoomDelta = (span / prevSpan).coerceIn(0.6f, 1.6f)
                                    var rotDelta = angle - prevAngle
                                    if (rotDelta > 180f) rotDelta -= 360f
                                    if (rotDelta < -180f) rotDelta += 360f

                                    if (hypot(panDelta.x, panDelta.y) > 4f || kotlin.math.abs(zoomDelta - 1f) > 0.03f || kotlin.math.abs(rotDelta) > 2f) {
                                        multiTouchMoved = true
                                        if (state.secondaryMode == SecondaryMode.TRANSFORM) {
                                            val cDelta = screenDeltaToCanvasDelta(panDelta)
                                            onTransformDrag(cDelta.x, cDelta.y, zoomDelta, rotDelta, true)
                                        } else if (state.visualABSession != null) {
                                            val cDelta = screenDeltaToCanvasDelta(panDelta)
                                            onDragVisualABGhost(state.visualABSession.activeGhostIsB, cDelta.x, cDelta.y, zoomDelta, rotDelta)
                                        } else if (state.isPerformRecording || (state.timelineSheetMode == TimelineSheetMode.EXPANDED && state.timelineWorkMode == TimelineWorkMode.MOTION)) {
                                            val cDelta = screenDeltaToCanvasDelta(panDelta)
                                            onLiveMotionDrag(cDelta.x, cDelta.y, zoomDelta, rotDelta)
                                        } else {
                                            onCameraTransform(panDelta.x, panDelta.y, zoomDelta, rotDelta)
                                        }
                                    }
                                    prevCentroid = centroid
                                    prevSpan = span
                                    prevAngle = angle
                                }
                                activeChanges.forEach { it.consume() }
                                continue
                            }

                            // ── RELEASE ALL POINTERS ──
                            if (count == 0) {
                                activeQuickShapeJob?.cancel()
                                activeEyedropperJob?.cancel()
                                if (multiTouchActive) {
                                    val elapsed = System.currentTimeMillis() - gestureStartTime
                                    if (!multiTouchMoved && elapsed < 320L) {
                                        if (maxPointersSeen == 2) onTwoFingerTapUndo()
                                        else if (maxPointersSeen >= 3) onThreeFingerTapRedo()
                                    } else if (state.stageCamera.zoom < 0.48f) {
                                        onResetCamera() // Quick-pinch to fit!
                                    }
                                    if (state.secondaryMode == SecondaryMode.TRANSFORM) {
                                        onTransformFinishHighRes()
                                    }
                                    multiTouchActive = false
                                    maxPointersSeen = 0
                                }
                                if (isEyedropping) {
                                    val c = screenToCanvas(prevSingleScreen)
                                    onSampleEyedropper(prevSingleScreen.x, prevSingleScreen.y, c.x, c.y, true)
                                    isEyedropping = false
                                }
                                if (isDrawing) {
                                    onEndStroke()
                                    isDrawing = false
                                }
                                if (state.secondaryMode == SecondaryMode.SELECTION && selStartCanvas != Offset.Zero) {
                                    val shape = state.selectionSession?.shape ?: SelectionShape.RECTANGLE
                                    val endC = screenToCanvas(prevSingleScreen)
                                    if (shape == SelectionShape.RECTANGLE) {
                                        onSelectionRectUpdate(selStartCanvas.x, selStartCanvas.y, endC.x, endC.y, true)
                                    } else if (shape == SelectionShape.FREEHAND && lassoBuffer.size >= 3) {
                                        onSelectionLassoUpdate(lassoBuffer.toList(), true)
                                    }
                                    selStartCanvas = Offset.Zero
                                    lassoBuffer.clear()
                                }
                                if (state.secondaryMode == SecondaryMode.TRANSFORM) {
                                    onTransformFinishHighRes()
                                }
                                if (sketchingMotionPath) {
                                    sketchingMotionPath = false
                                    onFinishDrawMotionPath()
                                }
                                activeWarpNode = -1
                                activeDistortCorner = -1
                                activeMotionCtrlKfId = null
                                draggingPivot = false
                                activeMaskHandle = -1
                                activeSplitLineId = null
                                activeSplitHandleType = -1
                                activeGradientHandle = -1
                                draggingVisualABGhost = null
                                if (state.activeSnapGuides.isNotEmpty()) {
                                    onClearSnapGuides()
                                }
                                cursorCanvasPos = null
                                maxPointersSeen = 0
                                continue
                            }

                            // ── SINGLE POINTER (STYLUS OR FINGER) ──
                            if (multiTouchActive) continue
                            val ch = activeChanges.first()
                            val screenPt = ch.position
                            val canvasPt = screenToCanvas(screenPt)
                            val pressure = ch.pressure.takeIf { it > 0.01f } ?: 0.85f
                            val isStylus = ch.type == PointerType.Stylus || ch.type == PointerType.Eraser

                            when (event.type) {
                                PointerEventType.Press -> {
                                    prevSingleScreen = screenPt
                                    val motionInteractive = state.isPerformRecording ||
                                        (state.timelineSheetMode == TimelineSheetMode.EXPANDED && state.timelineWorkMode == TimelineWorkMode.MOTION)

                                    when {
                                        // 0a. Draw Motion Path with Stylus
                                        state.drawPathSession != null -> {
                                            sketchingMotionPath = true
                                            onBeginDrawMotionPath(canvasPt.x, canvasPt.y)
                                            ch.consume()
                                        }

                                        // 0b. Visual A -> B Ghost Drag Mode
                                        state.visualABSession != null -> {
                                            val ab = state.visualABSession
                                            val posA = Offset(projW * ab.transformA.anchorX + ab.transformA.translateX, projH * ab.transformA.anchorY + ab.transformA.translateY)
                                            val posB = Offset(projW * ab.transformB.anchorX + ab.transformB.translateX, projH * ab.transformB.anchorY + ab.transformB.translateY)
                                            val dA = hypot(canvasPt.x - posA.x, canvasPt.y - posA.y)
                                            val dB = hypot(canvasPt.x - posB.x, canvasPt.y - posB.y)
                                            val targetIsB = dB <= dA
                                            draggingVisualABGhost = targetIsB
                                            onSelectVisualABGhost(targetIsB)
                                            ch.consume()
                                        }

                                        // 0c. Split Canvas Interactive Divider Handles
                                        state.editingSplitLines && state.project.backgroundStyle.splitConfig.lines.isNotEmpty() -> {
                                            val hit = findNearestSplitHandle(state.project.backgroundStyle.splitConfig, projW, projH, canvasPt)
                                            if (hit != null) {
                                                activeSplitLineId = hit.first
                                                activeSplitHandleType = hit.second
                                            }
                                            ch.consume()
                                        }

                                        // 0d. Background Studio Gradient Angle Handles
                                        state.editingGradientHandles -> {
                                            val bg = state.project.backgroundStyle
                                            val pStart = Offset(bg.gradientStartX * projW, bg.gradientStartY * projH)
                                            val pEnd = Offset(bg.gradientEndX * projW, bg.gradientEndY * projH)
                                            val dStart = hypot(canvasPt.x - pStart.x, canvasPt.y - pStart.y)
                                            val dEnd = hypot(canvasPt.x - pEnd.x, canvasPt.y - pEnd.y)
                                            activeGradientHandle = if (dEnd <= dStart) 1 else 0
                                            ch.consume()
                                        }

                                        // 0. Eyedropper already summoned via Modify button hold
                                        state.eyedropper.isVisible -> {
                                            isEyedropping = true
                                            onSampleEyedropper(screenPt.x, screenPt.y, canvasPt.x, canvasPt.y, false)
                                            ch.consume()
                                        }

                                        // 1. Transform / Warp / Distort Handles (hit-test in track-local cel space)
                                        state.secondaryMode == SecondaryMode.TRANSFORM -> {
                                            val ts = state.transformSession
                                            val trackT = activeTrackTransform(state)
                                            val (lx, ly) = BitmapLayerStore.stagePointToTrackLocal(canvasPt.x, canvasPt.y, projW, projH, trackT)
                                            val localPt = Offset(lx, ly)
                                            if (ts?.mode == TransformMode.WARP) {
                                                activeWarpNode = findNearestWarpNode(localPt, projW, projH, ts.warpMeshOffsets, ts.translateX, ts.translateY)
                                            } else if (ts?.mode == TransformMode.DISTORT) {
                                                activeDistortCorner = findNearestDistortCorner(localPt, projW, projH, ts.distortOffsets, ts.translateX, ts.translateY)
                                            }
                                            ch.consume()
                                        }

                                        // 2. Selection Mode (Rect, Freehand, Automatic Magic Wand)
                                        state.secondaryMode == SecondaryMode.SELECTION -> {
                                            val shape = state.selectionSession?.shape ?: SelectionShape.RECTANGLE
                                            if (shape == SelectionShape.AUTOMATIC) {
                                                onMagicWandTap(canvasPt.x, canvasPt.y)
                                            } else {
                                                selStartCanvas = canvasPt
                                                lassoBuffer.clear()
                                                lassoBuffer += (canvasPt.x to canvasPt.y)
                                            }
                                            ch.consume()
                                        }

                                        // 3. Liquify Drag Mode
                                        state.secondaryMode == SecondaryMode.LIQUIFY -> {
                                            cursorCanvasPos = canvasPt
                                            ch.consume()
                                        }

                                        // 4. Motion Mode (Reveal Mask Handles / Pivot Handle / Motion Path Bezier Handle / Direct Auto-Key Drag)
                                        motionInteractive -> {
                                            val track = state.selectedTrack
                                            if (track != null) {
                                                val evalState = AnimationMath.evaluateTrackAtFrame(track, state.playback.currentFrame)
                                                val evalMask = evalState.revealMask ?: track.revealMask
                                                if (state.editingMaskHandles && track.isVisualMotionTrack && evalMask.type != RevealMaskType.NONE) {
                                                    activeMaskHandle = findNearestMaskHandle(evalMask, projW, projH, canvasPt)
                                                }
                                                if (activeMaskHandle < 0) {
                                                    val worldT = activeTrackTransform(state)
                                                    val pivotPos = Offset(projW * worldT.anchorX + worldT.translateX, projH * worldT.anchorY + worldT.translateY)
                                                    if (hypot(canvasPt.x - pivotPos.x, canvasPt.y - pivotPos.y) < 48f) {
                                                        draggingPivot = true
                                                    } else {
                                                        activeMotionCtrlKfId = findNearestMotionControlHandle(track, evalState.transform, projW, projH, canvasPt)
                                                    }
                                                }
                                            }
                                            ch.consume()
                                        }

                                        // 5. Standard Drawing / Smudge / Eraser Mode (Respects Pen Only Palm Rejection)
                                        else -> {
                                            if (state.prefs.penOnly && !isStylus) {
                                                // Palm rejection active: single finger does not draw
                                                continue
                                            }
                                            isDrawing = true
                                            cursorCanvasPos = canvasPt
                                            onBeginStroke(canvasPt.x, canvasPt.y, pressure)

                                            // Long-press still before moving -> Eyedropper Loupe
                                            activeEyedropperJob?.cancel()
                                            activeEyedropperJob = scope.launch {
                                                delay(520L)
                                                if (isDrawing && hypot(prevSingleScreen.x - screenPt.x, prevSingleScreen.y - screenPt.y) < 8f) {
                                                    isDrawing = false
                                                    isEyedropping = true
                                                    onEndStroke()
                                                    onSampleEyedropper(screenPt.x, screenPt.y, canvasPt.x, canvasPt.y, false)
                                                }
                                            }
                                            ch.consume()
                                        }
                                    }
                                }

                                PointerEventType.Move -> {
                                    val screenDelta = screenPt - prevSingleScreen
                                    val cDelta = screenDeltaToCanvasDelta(screenDelta)
                                    prevSingleScreen = screenPt

                                    if (hypot(screenDelta.x, screenDelta.y) > 4f) {
                                        activeEyedropperJob?.cancel()
                                    }

                                    when {
                                        sketchingMotionPath -> {
                                            onAppendDrawMotionPath(canvasPt.x, canvasPt.y)
                                            ch.consume()
                                        }

                                        draggingVisualABGhost != null -> {
                                            onDragVisualABGhost(draggingVisualABGhost!!, cDelta.x, cDelta.y, 1f, 0f)
                                            ch.consume()
                                        }

                                        activeSplitLineId != null && activeSplitHandleType >= 0 -> {
                                            onMoveSplitLineHandle(
                                                activeSplitLineId!!,
                                                activeSplitHandleType,
                                                canvasPt.x / projW,
                                                canvasPt.y / projH
                                            )
                                            ch.consume()
                                        }

                                        activeGradientHandle >= 0 -> {
                                            onUpdateGradientHandle(
                                                activeGradientHandle == 1,
                                                canvasPt.x / projW,
                                                canvasPt.y / projH
                                            )
                                            ch.consume()
                                        }

                                        isEyedropping -> {
                                            onSampleEyedropper(screenPt.x, screenPt.y, canvasPt.x, canvasPt.y, false)
                                            ch.consume()
                                        }

                                        state.secondaryMode == SecondaryMode.TRANSFORM -> {
                                            when {
                                                activeWarpNode >= 0 -> onDragWarpNode(activeWarpNode, cDelta.x, cDelta.y, true)
                                                activeDistortCorner >= 0 -> onDragDistortCorner(activeDistortCorner, cDelta.x, cDelta.y, true)
                                                else -> onTransformDrag(cDelta.x, cDelta.y, 1f, 0f, true)
                                            }
                                            ch.consume()
                                        }

                                        state.secondaryMode == SecondaryMode.SELECTION -> {
                                            val shape = state.selectionSession?.shape ?: SelectionShape.RECTANGLE
                                            if (shape == SelectionShape.RECTANGLE && selStartCanvas != Offset.Zero) {
                                                onSelectionRectUpdate(selStartCanvas.x, selStartCanvas.y, canvasPt.x, canvasPt.y, false)
                                            } else if (shape == SelectionShape.FREEHAND && selStartCanvas != Offset.Zero) {
                                                lassoBuffer += (canvasPt.x to canvasPt.y)
                                                onSelectionLassoUpdate(lassoBuffer.toList(), false)
                                            }
                                            ch.consume()
                                        }

                                        state.secondaryMode == SecondaryMode.LIQUIFY -> {
                                            cursorCanvasPos = canvasPt
                                            onLiquifyDrag(canvasPt.x, canvasPt.y, cDelta.x, cDelta.y, true)
                                            ch.consume()
                                        }

                                        state.isPerformRecording || (state.timelineSheetMode == TimelineSheetMode.EXPANDED && state.timelineWorkMode == TimelineWorkMode.MOTION) -> {
                                            when {
                                                activeMaskHandle >= 0 -> {
                                                    val ndx = cDelta.x / projW
                                                    val ndy = cDelta.y / projH
                                                    onUpdateRevealMask { m ->
                                                        when (activeMaskHandle) {
                                                            0 -> m.copy(
                                                                centerX = (m.centerX + ndx).coerceIn(0f, 1f),
                                                                centerY = (m.centerY + ndy).coerceIn(0f, 1f)
                                                            )
                                                            1 -> m.copy(width = (m.width - ndx * 2f).coerceIn(0.02f, 1.45f))
                                                            2 -> m.copy(width = (m.width + ndx * 2f).coerceIn(0.02f, 1.45f))
                                                            3 -> m.copy(height = (m.height - ndy * 2f).coerceIn(0.02f, 1.45f))
                                                            4 -> m.copy(height = (m.height + ndy * 2f).coerceIn(0.02f, 1.45f))
                                                            else -> m
                                                        }
                                                    }
                                                }
                                                draggingPivot -> {
                                                    val eval = activeTrackTransform(state)
                                                    onMovePivot((canvasPt.x - eval.translateX) / projW, (canvasPt.y - eval.translateY) / projH)
                                                }
                                                activeMotionCtrlKfId != null -> onDragMotionPathControl(activeMotionCtrlKfId!!, cDelta.x, cDelta.y)
                                                else -> onLiveMotionDrag(cDelta.x, cDelta.y, 1f, 0f)
                                            }
                                            ch.consume()
                                        }

                                        isDrawing -> {
                                            cursorCanvasPos = canvasPt
                                            onContinueStroke(canvasPt.x, canvasPt.y, pressure)

                                            // Reset 400ms stationary QuickShape timer
                                            activeQuickShapeJob?.cancel()
                                            activeQuickShapeJob = scope.launch {
                                                delay(400L)
                                                if (isDrawing) {
                                                    onTriggerQuickShape()
                                                }
                                            }
                                            ch.consume()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            // GPU-accelerated stage surface layer
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = cam.panX
                        translationY = cam.panY
                        scaleX = cam.zoom
                        scaleY = cam.zoom
                        rotationZ = cam.rotationDegrees
                    }
            ) {
                val drawW = projW * fitScale
                val drawH = projH * fitScale
                val left = (size.width - drawW) * 0.5f
                val top = (size.height - drawH) * 0.5f

                // Subtle stage shadow
                drawRect(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = Offset(left - 3f, top + 6f),
                    size = Size(drawW + 6f, drawH + 6f)
                )

                // Composited Stage Bitmap
                if (stageBitmap != null && !stageBitmap.isRecycled) {
                    drawImage(
                        image = stageBitmap.asImageBitmap(),
                        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                        dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
                    )
                }

                // Drawing Guides Overlay (2D Grid, Isometric, Perspective, Symmetry)
                if (uiState.project.drawingGuide.enabled) {
                    drawDrawingGuideOverlay(
                        left = left, top = top, width = drawW, height = drawH,
                        scale = fitScale, config = uiState.project.drawingGuide
                    )
                }

                val trackEval = activeTrackTransform(uiState)
                val trackPivotScreen = Offset(left + projW * trackEval.anchorX * fitScale, top + projH * trackEval.anchorY * fitScale)

                // Active Selection Overlay (Magic Wand / Feathered Mask + Marching Ants in track-local space)
                val selOverlayBmp = uiState.selectionOverlayBitmap
                if (uiState.selectionSession != null || (selOverlayBmp != null && !selOverlayBmp.isRecycled)) {
                    withTransform({
                        translate(trackEval.translateX * fitScale, trackEval.translateY * fitScale)
                        rotate(trackEval.rotationDegrees, trackPivotScreen)
                        scale(trackEval.scaleX, trackEval.scaleY, trackPivotScreen)
                    }) {
                        if (selOverlayBmp != null && !selOverlayBmp.isRecycled) {
                            drawImage(
                                image = selOverlayBmp.asImageBitmap(),
                                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
                            )
                        }
                        uiState.selectionSession?.let { sel ->
                            drawSelectionOverlay(
                                left = left, top = top, scale = fitScale,
                                shape = sel.shape,
                                rectLeft = sel.rectLeft, rectTop = sel.rectTop, rectRight = sel.rectRight, rectBottom = sel.rectBottom,
                                lasso = sel.lassoPoints,
                                antsPhase = antsPhase
                            )
                        }
                    }
                }

                // Active Transform / Warp 5x5 / Distort Overlay (aligned to active track Motion transform)
                uiState.transformSession?.let { ts ->
                    withTransform({
                        translate(trackEval.translateX * fitScale, trackEval.translateY * fitScale)
                        rotate(trackEval.rotationDegrees, trackPivotScreen)
                        scale(trackEval.scaleX, trackEval.scaleY, trackPivotScreen)
                    }) {
                        drawTransformOverlay(
                            left = left, top = top, projW = projW, projH = projH, scale = fitScale,
                            mode = ts.mode, tx = ts.translateX, ty = ts.translateY,
                            distortOffsets = ts.distortOffsets, warpOffsets = ts.warpMeshOffsets
                        )
                    }
                }

                // On-Canvas Motion Path + Draggable Bezier Control Handles + Pivot Crosshair + Smart Snap Guides + Mask Handles
                if (uiState.timelineSheetMode == TimelineSheetMode.EXPANDED &&
                    uiState.timelineWorkMode == TimelineWorkMode.MOTION
                ) {
                    if (uiState.activeSnapGuides.isNotEmpty()) {
                        drawSmartSnapGuidesOverlay(
                            guides = uiState.activeSnapGuides,
                            left = left,
                            top = top,
                            width = drawW,
                            height = drawH,
                            scale = fitScale
                        )
                    }
                    uiState.selectedTrack?.let { track ->
                        drawMotionPathAndPivotOverlay(
                            track = track,
                            allTracks = uiState.project.tracks,
                            currentFrame = uiState.playback.currentFrame,
                            left = left, top = top, projW = projW, projH = projH, scale = fitScale
                        )
                        if (uiState.editingMaskHandles && track.isVisualMotionTrack) {
                            val mask = AnimationMath.evaluateTrackAtFrame(track, uiState.playback.currentFrame).revealMask
                                ?: track.revealMask
                            if (mask.type != RevealMaskType.NONE) {
                                drawRevealMaskHandlesOverlay(
                                    mask = mask,
                                    left = left,
                                    top = top,
                                    projW = projW,
                                    projH = projH,
                                    scale = fitScale
                                )
                            }
                        }
                    }
                }

                // Hovered Split Zone Highlight while dragging Stylus ColorDrop over a Split Zone
                val hoveredZoneKey = uiState.colorDrop.hoveredSplitZoneKey
                if (uiState.colorDrop.isDragging && hoveredZoneKey != null &&
                    uiState.project.backgroundStyle.splitConfig.lines.isNotEmpty()
                ) {
                    drawHoveredSplitZoneHighlight(
                        config = uiState.project.backgroundStyle.splitConfig,
                        hoveredZoneKey = hoveredZoneKey,
                        fillPreviewColor = Color(uiState.activeColorArgb),
                        left = left,
                        top = top,
                        projW = projW,
                        projH = projH,
                        scale = fitScale
                    )
                }

                // Interactive Split Canvas Divider Handles Overlay
                if (uiState.editingSplitLines && uiState.project.backgroundStyle.splitConfig.lines.isNotEmpty()) {
                    drawSplitCanvasHandlesOverlay(
                        config = uiState.project.backgroundStyle.splitConfig,
                        left = left,
                        top = top,
                        projW = projW,
                        projH = projH,
                        scale = fitScale
                    )
                }

                // Interactive Background Gradient Start/End Handles Overlay
                if (uiState.editingGradientHandles) {
                    drawGradientHandlesOverlay(
                        bg = uiState.project.backgroundStyle,
                        left = left,
                        top = top,
                        projW = projW,
                        projH = projH,
                        scale = fitScale
                    )
                }

                // Draw Motion Path Live Stylus Curve Overlay
                uiState.drawPathSession?.let { dp ->
                    drawSketchMotionPathOverlay(
                        session = dp,
                        left = left,
                        top = top,
                        scale = fitScale
                    )
                }

                // Visual A -> B Green Start Ghost & Red End Ghost Overlay
                uiState.visualABSession?.let { ab ->
                    drawVisualABOverlay(
                        session = ab,
                        left = left,
                        top = top,
                        projW = projW,
                        projH = projH,
                        scale = fitScale
                    )
                }

                // Live Brush Cursor Ring while drawing / liquifying
                if (uiState.prefs.brushCursor && cursorCanvasPos != null) {
                    val c = cursorCanvasPos!!
                    val screenX = left + c.x * fitScale
                    val screenY = top + c.y * fitScale
                    val radiusPx = if (uiState.secondaryMode == SecondaryMode.LIQUIFY) {
                        (uiState.adjustmentSession?.liquifySize ?: 100f) * fitScale
                    } else {
                        uiState.activeBrush.sizePx(uiState.brushSizeFraction) * 0.5f * fitScale
                    }
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = radiusPx.coerceAtLeast(3f),
                        center = Offset(screenX, screenY),
                        style = Stroke(width = 1.4.dp.toPx() / cam.zoom.coerceAtLeast(0.5f))
                    )
                }

                // Live Brush Size Preview Circle in Stage Center while dragging Size Slider
                if (isAdjustingBrushSize) {
                    val previewRadius = uiState.activeBrush.sizePx(uiState.brushSizeFraction) * 0.5f * fitScale
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    drawCircle(color = Color(uiState.activeColorArgb).copy(alpha = 0.25f), radius = previewRadius, center = center)
                    drawCircle(color = Color.White, radius = previewRadius, center = center, style = Stroke(width = 2.dp.toPx()))
                }

                // Perform Mode Glowing Red Stage Border
                if (uiState.isPerformRecording) {
                    drawRect(
                        color = ProcreatePerformRed,
                        topLeft = Offset(left, top),
                        size = Size(drawW, drawH),
                        style = Stroke(width = 4.dp.toPx() / cam.zoom.coerceAtLeast(0.5f))
                    )
                }
            }

            // Floating Eyedropper Magnifying Ring (Split Top: Sampled / Bottom: Previous)
            if (uiState.eyedropper.isVisible) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = uiState.eyedropper.screenX
                    val cy = (uiState.eyedropper.screenY - 56.dp.toPx()).coerceAtLeast(64.dp.toPx())
                    val r = 42.dp.toPx()
                    val ringStroke = 11.dp.toPx()
                    // Top half: Newly sampled color
                    drawArc(
                        color = Color(uiState.eyedropper.sampledColorArgb),
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(cx - r, cy - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = ringStroke)
                    )
                    // Bottom half: Previous active color
                    drawArc(
                        color = Color(uiState.eyedropper.previousColorArgb),
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(cx - r, cy - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = ringStroke)
                    )
                    drawCircle(color = Color.White, radius = r + ringStroke * 0.5f, center = Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
                    drawCircle(color = Color.Black.copy(alpha = 0.6f), radius = 3.dp.toPx(), center = Offset(cx, cy))
                }
            }
        }
    }
}

private fun DrawScope.drawDrawingGuideOverlay(
    left: Float, top: Float, width: Float, height: Float, scale: Float, config: DrawingGuideConfig
) {
    val lineColor = ProcreateBlue.copy(alpha = config.opacity.coerceIn(0.15f, 0.85f))
    val strokeW = 1.2.dp.toPx()
    when (config.type) {
        DrawingGuideType.NONE -> Unit
        DrawingGuideType.GRID_2D -> {
            val step = (config.gridSizePx * scale).coerceAtLeast(18f)
            var x = left + step
            while (x < left + width) { drawLine(lineColor, Offset(x, top), Offset(x, top + height), strokeW); x += step }
            var y = top + step
            while (y < top + height) { drawLine(lineColor, Offset(left, y), Offset(left + width, y), strokeW); y += step }
        }
        DrawingGuideType.ISOMETRIC -> {
            val step = (config.gridSizePx * scale).coerceAtLeast(28f)
            var x = left - height
            while (x < left + width + height) {
                drawLine(lineColor, Offset(x, top), Offset(x + height * 1.732f, top + height), strokeW)
                drawLine(lineColor, Offset(x, top + height), Offset(x + height * 1.732f, top), strokeW)
                x += step * 1.6f
            }
        }
        DrawingGuideType.PERSPECTIVE_1PT -> {
            val vp = Offset(left + width * 0.5f, top + height * 0.45f)
            drawLine(lineColor, Offset(left, vp.y), Offset(left + width, vp.y), strokeW * 1.3f)
            for (i in 0..11) {
                val a = (i / 12f) * (2f * PI.toFloat())
                drawLine(lineColor, vp, Offset(vp.x + cos(a) * width, vp.y + sin(a) * width), strokeW)
            }
            drawCircle(ProcreateBlue, 5.dp.toPx(), vp)
        }
        DrawingGuideType.PERSPECTIVE_2PT -> {
            val vp1 = Offset(left + width * 0.08f, top + height * 0.5f)
            val vp2 = Offset(left + width * 0.92f, top + height * 0.5f)
            drawLine(lineColor, Offset(left, vp1.y), Offset(left + width, vp1.y), strokeW * 1.3f)
            for (i in -4..4) {
                val rad = i * 0.22f
                drawLine(lineColor, vp1, Offset(vp1.x + cos(rad) * width, vp1.y + sin(rad) * width), strokeW)
                drawLine(lineColor, vp2, Offset(vp2.x - cos(rad) * width, vp2.y + sin(rad) * width), strokeW)
            }
            drawCircle(ProcreateBlue, 5.dp.toPx(), vp1)
            drawCircle(ProcreateBlue, 5.dp.toPx(), vp2)
        }
        DrawingGuideType.SYMMETRY -> {
            val cx = left + width * 0.5f
            val cy = top + height * 0.5f
            when (config.symmetryMode) {
                SymmetryMode.VERTICAL -> drawLine(lineColor, Offset(cx, top), Offset(cx, top + height), strokeW * 1.6f)
                SymmetryMode.HORIZONTAL -> drawLine(lineColor, Offset(left, cy), Offset(left + width, cy), strokeW * 1.6f)
                SymmetryMode.QUADRANT -> {
                    drawLine(lineColor, Offset(cx, top), Offset(cx, top + height), strokeW * 1.6f)
                    drawLine(lineColor, Offset(left, cy), Offset(left + width, cy), strokeW * 1.6f)
                }
                SymmetryMode.RADIAL -> {
                    for (i in 0 until 4) {
                        val a = i * (PI.toFloat() / 4f)
                        val r = hypot(width, height) * 0.5f
                        drawLine(lineColor, Offset(cx - cos(a) * r, cy - sin(a) * r), Offset(cx + cos(a) * r, cy + sin(a) * r), strokeW * 1.4f)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSelectionOverlay(
    left: Float, top: Float, scale: Float,
    shape: SelectionShape,
    rectLeft: Float, rectTop: Float, rectRight: Float, rectBottom: Float,
    lasso: List<Pair<Float, Float>>,
    antsPhase: Float
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), antsPhase)
    val strokeW = 2.dp.toPx()
    if (shape == SelectionShape.RECTANGLE && (rectRight != rectLeft || rectBottom != rectTop)) {
        val l = left + min(rectLeft, rectRight) * scale
        val t = top + min(rectTop, rectBottom) * scale
        val w = kotlin.math.abs(rectRight - rectLeft) * scale
        val h = kotlin.math.abs(rectBottom - rectTop) * scale
        drawRect(Color.Black, Offset(l, t), Size(w, h), style = Stroke(strokeW))
        drawRect(Color.White, Offset(l, t), Size(w, h), style = Stroke(strokeW, pathEffect = dash))
    } else if (shape == SelectionShape.FREEHAND && lasso.size >= 2) {
        val p = Path().apply {
            moveTo(left + lasso.first().first * scale, top + lasso.first().second * scale)
            for (i in 1 until lasso.size) lineTo(left + lasso[i].first * scale, top + lasso[i].second * scale)
            close()
        }
        drawPath(p, Color.Black, style = Stroke(strokeW))
        drawPath(p, Color.White, style = Stroke(strokeW, pathEffect = dash))
    }
}

private fun DrawScope.drawTransformOverlay(
    left: Float, top: Float, projW: Float, projH: Float, scale: Float,
    mode: TransformMode, tx: Float, ty: Float,
    distortOffsets: List<Pair<Float, Float>>,
    warpOffsets: List<Pair<Float, Float>>
) {
    val strokeW = 1.8.dp.toPx()
    val handleR = 6.dp.toPx()
    when (mode) {
        TransformMode.WARP -> {
            // Draw 5x5 Warp Mesh lattice & draggable control nodes
            val pts = Array(5) { r ->
                Array(5) { c ->
                    val off = warpOffsets.getOrNull(r * 5 + c) ?: (0f to 0f)
                    val x = left + ((c / 4f) * projW + off.first + tx) * scale
                    val y = top + ((r / 4f) * projH + off.second + ty) * scale
                    Offset(x, y)
                }
            }
            for (r in 0..4) for (c in 0..4) {
                if (c < 4) drawLine(ProcreateBlue.copy(alpha = 0.8f), pts[r][c], pts[r][c + 1], strokeW)
                if (r < 4) drawLine(ProcreateBlue.copy(alpha = 0.8f), pts[r][c], pts[r + 1][c], strokeW)
            }
            for (r in 0..4) for (c in 0..4) {
                drawCircle(Color.White, handleR * 0.85f, pts[r][c])
                drawCircle(ProcreateBlue, handleR * 0.55f, pts[r][c])
            }
        }
        TransformMode.DISTORT -> {
            val corners = listOf(
                Offset(left + (distortOffsets[0].first + tx) * scale, top + (distortOffsets[0].second + ty) * scale),
                Offset(left + (projW + distortOffsets[1].first + tx) * scale, top + (distortOffsets[1].second + ty) * scale),
                Offset(left + (projW + distortOffsets[2].first + tx) * scale, top + (projH + distortOffsets[2].second + ty) * scale),
                Offset(left + (distortOffsets[3].first + tx) * scale, top + (projH + distortOffsets[3].second + ty) * scale)
            )
            val path = Path().apply {
                moveTo(corners[0].x, corners[0].y)
                lineTo(corners[1].x, corners[1].y)
                lineTo(corners[2].x, corners[2].y)
                lineTo(corners[3].x, corners[3].y)
                close()
            }
            drawPath(path, ProcreateBlue, style = Stroke(strokeW))
            corners.forEach {
                drawCircle(Color.White, handleR, it)
                drawCircle(ProcreateBlue, handleR * 0.65f, it)
            }
        }
        else -> {
            val x = left + tx * scale
            val y = top + ty * scale
            val w = projW * scale
            val h = projH * scale
            drawRect(ProcreateBlue, Offset(x, y), Size(w, h), style = Stroke(strokeW))
            listOf(Offset(x, y), Offset(x + w, y), Offset(x + w, y + h), Offset(x, y + h)).forEach {
                drawCircle(Color.White, handleR, it)
                drawCircle(ProcreateBlue, handleR * 0.65f, it)
            }
        }
    }
}

private fun DrawScope.drawSmartSnapGuidesOverlay(
    guides: List<SnapGuideLine>,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    scale: Float
) {
    val cyan = Color(0xFF00E5FF)
    val magenta = Color(0xFFFF2D95)
    val strokeW = 1.6.dp.toPx()
    val glowW = 4.dp.toPx()
    guides.forEach { g ->
        val col = if (g.isCanvasGuide) cyan else magenta
        if (g.isVertical) {
            val sx = left + g.positionPx * scale
            drawLine(col.copy(alpha = 0.24f), Offset(sx, top), Offset(sx, top + height), glowW)
            drawLine(col, Offset(sx, top), Offset(sx, top + height), strokeW)
        } else {
            val sy = top + g.positionPx * scale
            drawLine(col.copy(alpha = 0.24f), Offset(left, sy), Offset(left + width, sy), glowW)
            drawLine(col, Offset(left, sy), Offset(left + width, sy), strokeW)
        }
    }
}

private fun DrawScope.drawRevealMaskHandlesOverlay(
    mask: RevealMaskState,
    left: Float,
    top: Float,
    projW: Float,
    projH: Float,
    scale: Float
) {
    val cyan = Color(0xFF00E5FF)
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
    val cx = left + mask.centerX * projW * scale
    val cy = top + mask.centerY * projH * scale
    val rw = mask.width * projW * scale
    val rh = mask.height * projH * scale
    val ml = cx - rw * 0.5f
    val mt = cy - rh * 0.5f
    val strokeW = 2.dp.toPx()
    val handleR = 7.dp.toPx()

    withTransform({
        rotate(mask.angleDegrees, Offset(cx, cy))
    }) {
        when (mask.type) {
            RevealMaskType.CIRCLE -> {
                drawOval(cyan, topLeft = Offset(ml, mt), size = Size(rw, rh), style = Stroke(strokeW, pathEffect = dash))
            }
            RevealMaskType.LINEAR_WIPE -> {
                val wipeX = left + (mask.centerX - 0.5f + mask.width).coerceIn(0f, 1.3f) * projW * scale
                drawLine(cyan, Offset(wipeX, top), Offset(wipeX, top + projH * scale), strokeW * 1.4f, pathEffect = dash)
            }
            else -> {
                drawRect(cyan, topLeft = Offset(ml, mt), size = Size(rw, rh), style = Stroke(strokeW, pathEffect = dash))
            }
        }
    }

    val handles = listOf(
        Offset(cx, cy),
        Offset(ml, cy),
        Offset(ml + rw, cy),
        Offset(cx, mt),
        Offset(cx, mt + rh)
    )
    handles.forEachIndexed { idx, pt ->
        drawCircle(Color.White, handleR, pt)
        drawCircle(if (idx == 0) ProcreateBlue else cyan, handleR * 0.62f, pt)
    }
}

private fun findNearestMaskHandle(
    mask: RevealMaskState,
    projW: Float,
    projH: Float,
    pt: Offset
): Int {
    val cx = mask.centerX * projW
    val cy = mask.centerY * projH
    val hw = mask.width * projW * 0.5f
    val hh = mask.height * projH * 0.5f
    val pts = listOf(
        Offset(cx, cy),
        Offset(cx - hw, cy),
        Offset(cx + hw, cy),
        Offset(cx, cy - hh),
        Offset(cx, cy + hh)
    )
    var bestIdx = -1
    var bestDist = 64f
    pts.forEachIndexed { idx, hPt ->
        val d = hypot(pt.x - hPt.x, pt.y - hPt.y)
        if (d < bestDist) {
            bestDist = d
            bestIdx = idx
        }
    }
    return bestIdx
}

private fun DrawScope.drawMotionPathAndPivotOverlay(
    track: Track,
    allTracks: List<Track>,
    currentFrame: Float,
    left: Float, top: Float, projW: Float, projH: Float, scale: Float
) {
    val transformKeys = track.keyframeTrackFor(KeyframeProperty.TRANSFORM)?.sortedKeyframes ?: emptyList()
    val localEval = AnimationMath.evaluateTrackAtFrame(track, currentFrame).transform
    val worldEval = AnimationMath.composeWorldTransform(track, allTracks, currentFrame, projW, projH)
    val baseAnchorX = projW * localEval.anchorX
    val baseAnchorY = projH * localEval.anchorY

    // Draw dotted quadratic Bezier trajectory between consecutive position keyframes
    if (transformKeys.size >= 2) {
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (i in 0 until transformKeys.size - 1) {
            val k0 = transformKeys[i]
            val k1 = transformKeys[i + 1]
            val t0 = (k0.value as? KeyframeValue.Transform)?.value ?: continue
            val t1 = (k1.value as? KeyframeValue.Transform)?.value ?: continue

            val p0 = Offset(left + (baseAnchorX + t0.translateX) * scale, top + (baseAnchorY + t0.translateY) * scale)
            val p1 = Offset(left + (baseAnchorX + t1.translateX) * scale, top + (baseAnchorY + t1.translateY) * scale)
            val ctrl = Offset(
                left + (baseAnchorX + (t0.translateX + t1.translateX) * 0.5f + t0.pathControlDx) * scale,
                top + (baseAnchorY + (t0.translateY + t1.translateY) * 0.5f + t0.pathControlDy) * scale
            )

            val path = Path().apply {
                moveTo(p0.x, p0.y)
                quadraticTo(ctrl.x, ctrl.y, p1.x, p1.y)
            }
            drawPath(path, ProcreateKeyframeGold.copy(alpha = 0.9f), style = Stroke(2.2.dp.toPx(), pathEffect = dashEffect))

            // Draggable Bezier curve control handle
            drawLine(ProcreateBlue.copy(alpha = 0.55f), p0, ctrl, 1.dp.toPx())
            drawLine(ProcreateBlue.copy(alpha = 0.55f), ctrl, p1, 1.dp.toPx())
            drawCircle(Color.White, 6.dp.toPx(), ctrl)
            drawCircle(ProcreateBlue, 4.dp.toPx(), ctrl)

            // Keyframe node dots
            drawCircle(ProcreateKeyframeGold, 5.dp.toPx(), p0)
            if (i == transformKeys.lastIndex - 1) drawCircle(ProcreateKeyframeGold, 5.dp.toPx(), p1)
        }
    }

    // Draggable Pivot / Anchor Crosshair on active layer (parent-aware world position)
    val pivotScreen = Offset(
        left + (projW * worldEval.anchorX + worldEval.translateX) * scale,
        top + (projH * worldEval.anchorY + worldEval.translateY) * scale
    )
    val r = 11.dp.toPx()
    drawCircle(Color.White, r, pivotScreen, style = Stroke(2.dp.toPx()))
    drawCircle(ProcreateBlue, 4.dp.toPx(), pivotScreen)
    drawLine(Color.White, Offset(pivotScreen.x - r - 4f, pivotScreen.y), Offset(pivotScreen.x + r + 4f, pivotScreen.y), 1.6.dp.toPx())
    drawLine(Color.White, Offset(pivotScreen.x, pivotScreen.y - r - 4f), Offset(pivotScreen.x, pivotScreen.y + r + 4f), 1.6.dp.toPx())
}

private fun findNearestWarpNode(
    pt: Offset, projW: Float, projH: Float, offsets: List<Pair<Float, Float>>, tx: Float, ty: Float
): Int {
    var bestIdx = -1
    var bestDist = 72f
    for (r in 0..4) for (c in 0..4) {
        val idx = r * 5 + c
        val off = offsets.getOrNull(idx) ?: (0f to 0f)
        val nx = (c / 4f) * projW + off.first + tx
        val ny = (r / 4f) * projH + off.second + ty
        val d = hypot(pt.x - nx, pt.y - ny)
        if (d < bestDist) { bestDist = d; bestIdx = idx }
    }
    return bestIdx
}

private fun findNearestDistortCorner(
    pt: Offset, projW: Float, projH: Float, offsets: List<Pair<Float, Float>>, tx: Float, ty: Float
): Int {
    val corners = listOf(
        Offset(offsets[0].first + tx, offsets[0].second + ty),
        Offset(projW + offsets[1].first + tx, offsets[1].second + ty),
        Offset(projW + offsets[2].first + tx, projH + offsets[2].second + ty),
        Offset(offsets[3].first + tx, projH + offsets[3].second + ty)
    )
    var best = -1
    var bestD = 84f
    corners.forEachIndexed { idx, c ->
        val d = hypot(pt.x - c.x, pt.y - c.y)
        if (d < bestD) { bestD = d; best = idx }
    }
    return best
}

private fun findNearestMotionControlHandle(
    track: com.example.domain.model.Track,
    eval: Transform2D,
    projW: Float,
    projH: Float,
    pt: Offset
): String? {
    val keys = track.keyframeTrackFor(KeyframeProperty.TRANSFORM)?.sortedKeyframes ?: return null
    val baseAnchorX = projW * eval.anchorX
    val baseAnchorY = projH * eval.anchorY
    var bestId: String? = null
    var bestDist = 72f
    for (i in 0 until keys.size - 1) {
        val t0 = (keys[i].value as? KeyframeValue.Transform)?.value ?: continue
        val t1 = (keys[i + 1].value as? KeyframeValue.Transform)?.value ?: continue
        val cx = baseAnchorX + (t0.translateX + t1.translateX) * 0.5f + t0.pathControlDx
        val cy = baseAnchorY + (t0.translateY + t1.translateY) * 0.5f + t0.pathControlDy
        val d = hypot(pt.x - cx, pt.y - cy)
        if (d < bestDist) { bestDist = d; bestId = keys[i].id }
    }
    return bestId
}

private fun findNearestSplitHandle(
    config: SplitCanvasConfig,
    projW: Float,
    projH: Float,
    pt: Offset
): Pair<String, Int>? {
    var best: Pair<String, Int>? = null
    var bestDist = 76f
    for (line in config.lines) {
        val seg = SplitCanvasEngine.clipInfiniteLineToCanvas(line, projW, projH)
        val p1 = seg?.let { Offset(it.first.x, it.first.y) } ?: Offset(line.x1 * projW, line.y1 * projH)
        val p2 = seg?.let { Offset(it.second.x, it.second.y) } ?: Offset(line.x2 * projW, line.y2 * projH)
        val mid = Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f)
        val h1 = Offset(p1.x + (p2.x - p1.x) * 0.14f, p1.y + (p2.y - p1.y) * 0.14f)
        val h2 = Offset(p1.x + (p2.x - p1.x) * 0.86f, p1.y + (p2.y - p1.y) * 0.86f)

        val dMid = hypot(pt.x - mid.x, pt.y - mid.y)
        if (dMid < bestDist) { bestDist = dMid; best = line.id to 0 }
        val d1 = hypot(pt.x - h1.x, pt.y - h1.y)
        if (d1 < bestDist) { bestDist = d1; best = line.id to 1 }
        val d2 = hypot(pt.x - h2.x, pt.y - h2.y)
        if (d2 < bestDist) { bestDist = d2; best = line.id to 2 }
    }
    return best
}

private fun DrawScope.drawHoveredSplitZoneHighlight(
    config: SplitCanvasConfig,
    hoveredZoneKey: String,
    fillPreviewColor: Color,
    left: Float,
    top: Float,
    projW: Float,
    projH: Float,
    scale: Float
) {
    val zones = SplitCanvasEngine.computeSplitZones(config.lines, projW, projH)
    val match = zones.firstOrNull { it.zoneKey == hoveredZoneKey } ?: return
    if (match.vertices.size < 3) return
    val path = Path().apply {
        moveTo(left + match.vertices[0].x * scale, top + match.vertices[0].y * scale)
        for (i in 1 until match.vertices.size) {
            lineTo(left + match.vertices[i].x * scale, top + match.vertices[i].y * scale)
        }
        close()
    }
    drawPath(path, fillPreviewColor.copy(alpha = 0.34f))
    drawPath(path, Color(0xFF00E5FF), style = Stroke(width = 3.dp.toPx()))
}

private fun DrawScope.drawSplitCanvasHandlesOverlay(
    config: SplitCanvasConfig,
    left: Float,
    top: Float,
    projW: Float,
    projH: Float,
    scale: Float
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
    val cyan = Color(0xFF00E5FF)
    for (line in config.lines) {
        val seg = SplitCanvasEngine.clipInfiniteLineToCanvas(line, projW, projH) ?: continue
        val p1 = Offset(left + seg.first.x * scale, top + seg.first.y * scale)
        val p2 = Offset(left + seg.second.x * scale, top + seg.second.y * scale)
        val mid = Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f)
        val h1 = Offset(p1.x + (p2.x - p1.x) * 0.14f, p1.y + (p2.y - p1.y) * 0.14f)
        val h2 = Offset(p1.x + (p2.x - p1.x) * 0.86f, p1.y + (p2.y - p1.y) * 0.86f)

        drawLine(cyan, p1, p2, strokeWidth = 2.dp.toPx(), pathEffect = dash)
        // Endpoint angle handles
        for (h in listOf(h1, h2)) {
            drawCircle(Color.White, 9.dp.toPx(), h)
            drawCircle(ProcreateBlue, 6.dp.toPx(), h)
        }
        // Midpoint translate handle
        drawCircle(Color.White, 11.dp.toPx(), mid)
        drawCircle(cyan, 7.5.dp.toPx(), mid)
    }
}

private fun DrawScope.drawGradientHandlesOverlay(
    bg: BackgroundStyle,
    left: Float,
    top: Float,
    projW: Float,
    projH: Float,
    scale: Float
) {
    val p1 = Offset(left + bg.gradientStartX * projW * scale, top + bg.gradientStartY * projH * scale)
    val p2 = Offset(left + bg.gradientEndX * projW * scale, top + bg.gradientEndY * projH * scale)
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
    drawLine(Color.White.copy(alpha = 0.85f), p1, p2, strokeWidth = 2.2.dp.toPx(), pathEffect = dash)
    val c1 = Color(bg.gradientColors.firstOrNull() ?: 0xFF0A84FFL)
    val c2 = Color(bg.gradientColors.lastOrNull() ?: 0xFFFF375FL)
    drawCircle(Color.White, 13.dp.toPx(), p1)
    drawCircle(c1, 9.5.dp.toPx(), p1)
    drawCircle(Color.White, 13.dp.toPx(), p2)
    drawCircle(c2, 9.5.dp.toPx(), p2)
}

private fun DrawScope.drawSketchMotionPathOverlay(
    session: MotionPathDrawSession,
    left: Float,
    top: Float,
    scale: Float
) {
    val pts = session.rawPoints
    if (pts.isEmpty()) return
    val cyan = Color(0xFF00E5FF)
    val path = Path().apply {
        moveTo(left + pts[0].first * scale, top + pts[0].second * scale)
        for (i in 1 until pts.size) {
            lineTo(left + pts[i].first * scale, top + pts[i].second * scale)
        }
    }
    drawPath(path, cyan.copy(alpha = 0.35f), style = Stroke(width = 9.dp.toPx()))
    drawPath(path, cyan, style = Stroke(width = 3.dp.toPx()))

    val startPt = Offset(left + pts.first().first * scale, top + pts.first().second * scale)
    val endPt = Offset(left + pts.last().first * scale, top + pts.last().second * scale)
    drawCircle(ProcreateAudioGreen, 8.dp.toPx(), startPt)
    drawCircle(Color.White, 8.dp.toPx(), startPt, style = Stroke(2.dp.toPx()))
    drawCircle(ProcreatePerformRed, 8.dp.toPx(), endPt)
    drawCircle(Color.White, 8.dp.toPx(), endPt, style = Stroke(2.dp.toPx()))
}

private fun DrawScope.drawVisualABOverlay(
    session: VisualABSession,
    left: Float,
    top: Float,
    projW: Float,
    projH: Float,
    scale: Float
) {
    val tA = session.transformA
    val tB = session.transformB
    val cA = Offset(left + (projW * tA.anchorX + tA.translateX) * scale, top + (projH * tA.anchorY + tA.translateY) * scale)
    val cB = Offset(left + (projW * tB.anchorX + tB.translateX) * scale, top + (projH * tB.anchorY + tB.translateY) * scale)
    val boxW = projW * 0.24f * scale
    val boxH = projH * 0.24f * scale
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)

    // Curved connecting arrow from Green A -> Red B
    val midCtrl = Offset((cA.x + cB.x) * 0.5f, (cA.y + cB.y) * 0.5f - 28.dp.toPx())
    val arrowPath = Path().apply {
        moveTo(cA.x, cA.y)
        quadraticTo(midCtrl.x, midCtrl.y, cB.x, cB.y)
    }
    drawPath(arrowPath, Color.White.copy(alpha = 0.9f), style = Stroke(2.5.dp.toPx(), pathEffect = dash))

    // Green Start Ghost (A)
    withTransform({
        rotate(tA.rotationDegrees, cA)
        scale(tA.scaleX.coerceIn(0.25f, 3f), tA.scaleY.coerceIn(0.25f, 3f), cA)
    }) {
        drawRect(
            color = ProcreateAudioGreen.copy(alpha = if (!session.activeGhostIsB) 0.24f else 0.12f),
            topLeft = Offset(cA.x - boxW * 0.5f, cA.y - boxH * 0.5f),
            size = Size(boxW, boxH)
        )
        drawRect(
            color = ProcreateAudioGreen,
            topLeft = Offset(cA.x - boxW * 0.5f, cA.y - boxH * 0.5f),
            size = Size(boxW, boxH),
            style = Stroke(width = if (!session.activeGhostIsB) 3.dp.toPx() else 1.8.dp.toPx())
        )
    }
    drawCircle(ProcreateAudioGreen, 11.dp.toPx(), cA)
    drawCircle(Color.White, 11.dp.toPx(), cA, style = Stroke(2.dp.toPx()))

    // Red End Ghost (B)
    withTransform({
        rotate(tB.rotationDegrees, cB)
        scale(tB.scaleX.coerceIn(0.25f, 3f), tB.scaleY.coerceIn(0.25f, 3f), cB)
    }) {
        drawRect(
            color = ProcreatePerformRed.copy(alpha = if (session.activeGhostIsB) 0.24f else 0.12f),
            topLeft = Offset(cB.x - boxW * 0.5f, cB.y - boxH * 0.5f),
            size = Size(boxW, boxH)
        )
        drawRect(
            color = ProcreatePerformRed,
            topLeft = Offset(cB.x - boxW * 0.5f, cB.y - boxH * 0.5f),
            size = Size(boxW, boxH),
            style = Stroke(width = if (session.activeGhostIsB) 3.dp.toPx() else 1.8.dp.toPx())
        )
    }
    drawCircle(ProcreatePerformRed, 11.dp.toPx(), cB)
    drawCircle(Color.White, 11.dp.toPx(), cB, style = Stroke(2.dp.toPx()))
}
