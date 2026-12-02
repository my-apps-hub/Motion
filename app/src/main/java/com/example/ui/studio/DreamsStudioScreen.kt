package com.example.ui.studio

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ActivePopover
import com.example.domain.model.PrimaryTool
import com.example.domain.model.SecondaryMode
import com.example.ui.studio.components.ActionsWrenchPopover
import com.example.ui.studio.components.AddTextPopover
import com.example.ui.studio.components.AdjustmentAndLiquifyBar
import com.example.ui.studio.components.AdjustmentsMenuPopover
import com.example.ui.studio.components.BrushLibraryPopover
import com.example.ui.studio.components.CameraAndMotionFxPopover
import com.example.ui.studio.components.ColorStudioPopover
import com.example.ui.studio.components.EasingSpeedGraphPopover
import com.example.ui.studio.components.ExportOverlayDialog
import com.example.ui.studio.components.GalleryOverlay
import com.example.ui.studio.components.InteractiveStageCanvas
import com.example.ui.studio.components.KineticTextStudioPopover
import com.example.ui.studio.components.LayersPopover
import com.example.ui.studio.components.NextGenTimelineSheet
import com.example.ui.studio.components.OnionSettingsPopover
import com.example.ui.studio.components.ProcreateSidebar
import com.example.ui.studio.components.ProcreateTopBar
import com.example.ui.studio.components.QuickModifyPopover
import com.example.ui.studio.components.QuickMotionPopover
import com.example.ui.studio.components.ReferenceCompanionWindow
import com.example.ui.studio.components.RevealMaskPopover
import com.example.ui.studio.components.SelectionToolBar
import com.example.ui.studio.components.ShapeStudioPopover
import com.example.ui.studio.components.TransformToolBar
import com.example.domain.model.BackgroundMode
import com.example.domain.model.KeyframeEasing
import com.example.ui.studio.components.BackgroundStudioPopover
import com.example.ui.studio.components.BeginnerQuickGuidePopover
import com.example.ui.studio.components.DrawMotionPathHudBar
import com.example.ui.studio.components.EasyMotionCardPopover
import com.example.ui.studio.components.GradientHandlesHudBar
import com.example.ui.studio.components.SplitCanvasHudBar
import com.example.ui.studio.components.VisualABHudBar
import com.example.ui.theme.LocalProcreatePalette
import com.example.ui.theme.ProcreateBlue
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Root Dreams Studio Workspace combining 1:1 Procreate iOS/Pocket drawing chrome
 * with Next-Gen Collapsible Draw FBF / Motion Animation Studio, Gallery, and Export.
 */
@Composable
fun DreamsStudioScreen(
    viewModel: DreamsStudioViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalProcreatePalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    var isAdjustingBrushSize by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker for Insert Photo & Reference Image
    val insertPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.insertPhotoFromUri(it) } }

    val referenceImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.loadReferenceImageFromUri(it) } }

    // SAF Audio picker for MP3/WAV/M4A import
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importAudioFromUri(it) } }

    // Handle Android system Back cleanly for popovers, interactive HUDs, and active modal tools
    BackHandler(
        enabled = uiState.activePopover != ActivePopover.NONE ||
            uiState.secondaryMode != SecondaryMode.NONE ||
            uiState.drawPathSession != null ||
            uiState.visualABSession != null ||
            uiState.editingSplitLines ||
            uiState.editingGradientHandles
    ) {
        when {
            uiState.activePopover != ActivePopover.NONE -> viewModel.dismissPopover()
            uiState.drawPathSession != null -> viewModel.cancelDrawMotionPath()
            uiState.visualABSession != null -> viewModel.cancelVisualABMode()
            uiState.editingSplitLines -> viewModel.toggleSplitLineEditing(false)
            uiState.editingGradientHandles -> viewModel.toggleGradientHandleEditing(false)
            else -> viewModel.enforceStateGuard()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.stageBg)
            .testTag("dreams_studio_root")
    ) {
        val rootWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val rootHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        fun mapRootOffsetToCanvas(rootPt: Offset): Offset {
            val projW = uiState.project.resolution.widthPx.toFloat()
            val projH = uiState.project.resolution.heightPx.toFloat()
            val margin = with(density) { 44.dp.toPx() }
            val fitScale = min((rootWidthPx - margin * 2f).coerceAtLeast(64f) / projW, (rootHeightPx - margin * 2f).coerceAtLeast(64f) / projH)
            val cam = uiState.stageCamera
            val dx = rootPt.x - (rootWidthPx * 0.5f + cam.panX)
            val dy = rootPt.y - (rootHeightPx * 0.5f + cam.panY)
            val rad = Math.toRadians((-cam.rotationDegrees).toDouble())
            val rx = (dx * cos(rad) - dy * sin(rad)).toFloat()
            val ry = (dx * sin(rad) + dy * cos(rad)).toFloat()
            val inv = 1f / (cam.zoom * fitScale).coerceAtLeast(0.05f)
            return Offset(rx * inv + projW * 0.5f, ry * inv + projH * 0.5f)
        }

        // 1. EDGE-TO-EDGE HARDWARE-ACCELERATED STAGE CANVAS (Extends beneath translucent bars)
        InteractiveStageCanvas(
            uiState = uiState,
            isAdjustingBrushSize = isAdjustingBrushSize,
            onBeginStroke = viewModel::beginStroke,
            onContinueStroke = viewModel::continueStroke,
            onEndStroke = viewModel::endStroke,
            onTriggerQuickShape = viewModel::triggerQuickShapeIfEligible,
            onSampleEyedropper = viewModel::sampleEyedropperAt,
            onCameraTransform = viewModel::transformStageCamera,
            onResetCamera = viewModel::resetStageCamera,
            onTwoFingerTapUndo = viewModel::undo,
            onThreeFingerTapRedo = viewModel::redo,
            onSelectionRectUpdate = viewModel::updateSelectionRect,
            onSelectionLassoUpdate = viewModel::updateSelectionLasso,
            onMagicWandTap = viewModel::triggerMagicWandAt,
            onTransformDrag = viewModel::updateTransformGesture,
            onTransformFinishHighRes = viewModel::finishTransformDragHighRes,
            onDragWarpNode = viewModel::dragWarpMeshNode,
            onDragDistortCorner = viewModel::dragDistortCorner,
            onLiquifyDrag = viewModel::applyLiquifyDrag,
            onLiveMotionDrag = viewModel::applyLiveMotionTransform,
            onClearSnapGuides = viewModel::clearSnapGuides,
            onMovePivot = viewModel::updateTrackPivot,
            onDragMotionPathControl = viewModel::updateMotionPathControl,
            onUpdateRevealMask = viewModel::updateSelectedRevealMask,
            onMoveSplitLineHandle = viewModel::moveSplitLineHandle,
            onUpdateGradientHandle = viewModel::updateGradientHandle,
            onBeginDrawMotionPath = viewModel::beginSketchingMotionPath,
            onAppendDrawMotionPath = viewModel::appendDrawMotionPathPoint,
            onFinishDrawMotionPath = viewModel::finishSketchingMotionPath,
            onDragVisualABGhost = viewModel::dragVisualABGhost,
            onSelectVisualABGhost = viewModel::selectVisualABGhost,
            modifier = Modifier.fillMaxSize()
        )

        // 2. FLOATING PROCREATE TOP TOOLBAR
        ProcreateTopBar(
            uiState = uiState,
            onOpenGallery = { viewModel.togglePopover(ActivePopover.GALLERY) },
            onToggleActions = { viewModel.togglePopover(ActivePopover.ACTIONS) },
            onToggleAdjustments = { viewModel.togglePopover(ActivePopover.ADJUSTMENTS) },
            onToggleSelection = viewModel::toggleSelectionMode,
            onToggleTransform = viewModel::startTransformMode,
            onSelectBrush = { viewModel.selectPrimaryTool(PrimaryTool.BRUSH) },
            onSelectSmudge = { viewModel.selectPrimaryTool(PrimaryTool.SMUDGE) },
            onSelectEraser = { viewModel.selectPrimaryTool(PrimaryTool.ERASER) },
            onToggleLayers = { viewModel.togglePopover(ActivePopover.LAYERS) },
            onToggleColor = { viewModel.togglePopover(ActivePopover.COLOR) },
            onColorDropDragStart = { pt ->
                val c = mapRootOffsetToCanvas(pt)
                viewModel.updateColorDropDrag(true, pt.x, pt.y, c.x, c.y)
            },
            onColorDropDragMove = { pt ->
                val c = mapRootOffsetToCanvas(pt)
                viewModel.updateColorDropDrag(true, pt.x, pt.y, c.x, c.y)
            },
            onColorDropDragEnd = { pt ->
                if (uiState.colorDrop.isAdjustingThreshold || (pt.x > 0f && pt.y > 90f)) {
                    val c = mapRootOffsetToCanvas(pt)
                    viewModel.executeColorDropAt(c.x, c.y)
                } else {
                    viewModel.updateColorDropDrag(false, 0f, 0f)
                }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // 3. FLOATING FROSTED SIDEBAR PILL (Left by default; flips to Right when Right-hand Interface is ON)
        ProcreateSidebar(
            uiState = uiState,
            onSizeChange = viewModel::setBrushSizeFraction,
            onSizeDragStateChange = { isAdjustingBrushSize = it },
            onSaveSizeNotch = viewModel::saveSizeMemoryNotch,
            onOpacityChange = viewModel::setBrushOpacity,
            onTapModify = { viewModel.togglePopover(ActivePopover.MODIFY_QUICK) },
            onHoldModifyEyedropper = {
                viewModel.sampleEyedropperAt(
                    rootWidthPx * 0.5f,
                    rootHeightPx * 0.5f,
                    uiState.project.resolution.widthPx * 0.5f,
                    uiState.project.resolution.heightPx * 0.5f,
                    commit = false
                )
            },
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            modifier = Modifier
                .align(if (uiState.prefs.rightHandInterface) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 8.dp)
        )

        // 4. TOP-CENTER PROCREATE TOAST PILL ("Undo Brush Stroke", "QuickShape Circle", "Alpha Lock On", etc.)
        AnimatedVisibility(
            visible = uiState.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.barBg)
                    .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = uiState.toastMessage.orEmpty(),
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 5. FLOATING REFERENCE COMPANION WINDOW
        ReferenceCompanionWindow(
            state = uiState.referenceWindow,
            canvasBitmap = uiState.stageBitmap,
            referenceImage = viewModel.getReferenceImage(),
            onMove = { dx, dy ->
                viewModel.updateReferenceWindow {
                    it.copy(
                        offsetX = (it.offsetX + dx).coerceIn(0f, rootWidthPx - 140f),
                        offsetY = (it.offsetY + dy).coerceIn(60f, rootHeightPx - 160f)
                    )
                }
            },
            onToggleSource = {
                viewModel.updateReferenceWindow { it.copy(showCanvasOverview = !it.showCanvasOverview) }
            },
            onPickColor = { argb ->
                viewModel.setActiveColor(argb)
                viewModel.showToast("Picked from Reference")
            },
            onClose = viewModel::toggleReferenceWindow
        )

        // 6. BOTTOM AREA: ACTIVE MODAL TOOL BAR OR COLLAPSIBLE NEXT-GEN TIMELINE SHEET
        when (uiState.secondaryMode) {
            SecondaryMode.SELECTION -> {
                uiState.selectionSession?.let { sel ->
                    SelectionToolBar(
                        session = sel,
                        onSelectShape = viewModel::setSelectionShape,
                        onToleranceChange = viewModel::setSelectionTolerance,
                        onInvert = viewModel::invertSelection,
                        onFeather = { viewModel.featherSelection(8f) },
                        onCopy = { viewModel.copySelection(false) },
                        onPaste = viewModel::pasteClipboardToNewLayer,
                        onClear = viewModel::clearSelectedPixels,
                        onDeselect = viewModel::deselect,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            SecondaryMode.TRANSFORM -> {
                uiState.transformSession?.let { ts ->
                    TransformToolBar(
                        session = ts,
                        onSelectMode = viewModel::setTransformMode,
                        onFlipH = { viewModel.flipTransform(true) },
                        onFlipV = { viewModel.flipTransform(false) },
                        onRotate45 = viewModel::rotateTransform45,
                        onCancel = viewModel::cancelTransform,
                        onApply = viewModel::applyTransform,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            SecondaryMode.ADJUSTMENT, SecondaryMode.LIQUIFY -> {
                uiState.adjustmentSession?.let { adj ->
                    AdjustmentAndLiquifyBar(
                        session = adj,
                        onUpdate = viewModel::updateAdjustment,
                        onCancel = viewModel::cancelAdjustment,
                        onApply = viewModel::applyAdjustment,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            SecondaryMode.NONE -> {
                when {
                    uiState.drawPathSession != null -> {
                        DrawMotionPathHudBar(
                            session = uiState.drawPathSession!!,
                            fps = uiState.project.fps,
                            onUpdateOptions = viewModel::updateDrawMotionPathOptions,
                            onCancel = viewModel::cancelDrawMotionPath,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    uiState.visualABSession != null -> {
                        VisualABHudBar(
                            session = uiState.visualABSession!!,
                            fps = uiState.project.fps,
                            onSelectGhost = viewModel::selectVisualABGhost,
                            onSetScaleRot = viewModel::setVisualABGhostScaleRot,
                            onSetDuration = viewModel::setVisualABDuration,
                            onSetFeel = viewModel::setVisualABFeel,
                            onCancel = viewModel::cancelVisualABMode,
                            onApplyAndPlay = viewModel::commitVisualABAndPlay,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    uiState.editingSplitLines -> {
                        SplitCanvasHudBar(
                            uiState = uiState,
                            onApplyPreset = { viewModel.applySplitPreset(it, openStageHandles = true) },
                            onAddLine = viewModel::addCustomSplitLine,
                            onToggleShowLines = {
                                viewModel.updateSplitDividerStyle(show = !uiState.project.backgroundStyle.splitConfig.showDividers)
                            },
                            onBakeToLayer = viewModel::bakeSplitZonesToNewLayer,
                            onDone = viewModel::applySplitZonesToBackground,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    uiState.editingGradientHandles -> {
                        val isRadial = uiState.project.backgroundStyle.mode == BackgroundMode.RADIAL_GRADIENT
                        GradientHandlesHudBar(
                            isRadial = isRadial,
                            onToggleRadial = {
                                viewModel.setBackgroundGradient(
                                    if (isRadial) BackgroundMode.LINEAR_GRADIENT else BackgroundMode.RADIAL_GRADIENT,
                                    uiState.project.backgroundStyle.gradientColors
                                )
                            },
                            onDone = { viewModel.toggleGradientHandleEditing(false) },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    else -> {
                        NextGenTimelineSheet(
                            uiState = uiState,
                            onSetSheetMode = viewModel::setTimelineSheetMode,
                            onSetWorkMode = viewModel::setTimelineWorkMode,
                            onTogglePlay = viewModel::togglePlayback,
                            onStepFrame = viewModel::stepFrame,
                            onScrubFrame = viewModel::scrubToFrame,
                            onAddFbfFrame = viewModel::addFbfFrame,
                            onAdjustFrameHold = viewModel::adjustFrameHoldDuration,
                            onToggleOnionSkin = viewModel::toggleOnionSkin,
                            onOpenOnionSettings = { viewModel.togglePopover(ActivePopover.ONION_SETTINGS) },
                            onToggleAutoKey = viewModel::toggleAutoKey,
                            onTogglePerform = viewModel::togglePerformRecording,
                            onOpenQuickMotion = { viewModel.togglePopover(ActivePopover.QUICK_MOTION) },
                            onOpenEasingEditor = { viewModel.togglePopover(ActivePopover.EASING_EDITOR) },
                            onCycleLoopMode = viewModel::cycleLoopMode,
                            onAddKeyframe = viewModel::addTransformKeyframeAtPlayhead,
                            onSelectKeyframe = viewModel::selectKeyframe,
                            onMoveKeyframe = viewModel::moveKeyframe,
                            onDeleteKeyframe = viewModel::deleteSelectedKeyframe,
                            onSelectTrack = viewModel::selectTrack,
                            onToggleTrackVis = viewModel::toggleTrackVisibility,
                            onToggleTrackMute = viewModel::toggleTrackMute,
                            onImportAudio = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            onOpenShapeStudio = { viewModel.togglePopover(ActivePopover.SHAPE_STUDIO) },
                            onOpenTextStudio = { viewModel.togglePopover(ActivePopover.TEXT_STUDIO) },
                            onOpenMaskEditor = { viewModel.togglePopover(ActivePopover.MASK_EDITOR) },
                            onOpenCameraFx = { viewModel.togglePopover(ActivePopover.CAMERA_FX) },
                            onToggleMagneticSnap = viewModel::toggleMagneticSnap,
                            onToggleAlignBar = viewModel::toggleAlignBar,
                            onAlignTrack = viewModel::alignSelectedTrack,
                            onAutoDetectBeats = viewModel::autoDetectAudioBeats,
                            onDropBeatMarker = viewModel::dropManualBeatMarker,
                            onMoveTrackStart = viewModel::moveTrackStartFrame,
                            onOpenEasyMotion = { viewModel.togglePopover(ActivePopover.EASY_MOTION) },
                            onStartDrawPath = viewModel::startDrawMotionPath,
                            onStartVisualAB = viewModel::startVisualABMode,
                            onOpenBackgroundStudio = { viewModel.togglePopover(ActivePopover.BACKGROUND_STUDIO) },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }

        // 7. FLOATING COLORDROP DROPLET & LIVE THRESHOLD PROGRESS BAR
        if (uiState.colorDrop.isDragging) {
            if (uiState.colorDrop.isAdjustingThreshold) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 56.dp)
                        .width(240.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.barBg)
                        .border(1.dp, palette.hairline, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "ColorDrop Threshold  ${(uiState.colorDrop.threshold * 100f).roundToInt()}%",
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.hairline)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(uiState.colorDrop.threshold.coerceIn(0.02f, 1f))
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(ProcreateBlue)
                        )
                    }
                }
            }
            if (uiState.colorDrop.hoveredSplitZoneKey != null && !uiState.colorDrop.isAdjustingThreshold) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.barBg)
                        .border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Release to fill Split Zone cleanly",
                        color = Color(0xFF00E5FF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (uiState.colorDrop.screenX - 24f).roundToInt(),
                            (uiState.colorDrop.screenY - 24f).roundToInt()
                        )
                    }
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(uiState.activeColorArgb))
                    .border(
                        width = 3.5.dp,
                        color = when {
                            uiState.colorDrop.hoveredSplitZoneKey != null -> Color(0xFF00E5FF)
                            uiState.colorDrop.isAdjustingThreshold -> ProcreateBlue
                            else -> Color.White
                        },
                        shape = CircleShape
                    )
            )
        }

        // 8. FLOATING FROSTED POPOVERS & OVERLAYS
        when (uiState.activePopover) {
            ActivePopover.BRUSHES -> BrushLibraryPopover(
                uiState = uiState,
                onSelectSet = viewModel::setBrushSet,
                onSelectBrush = viewModel::selectBrush,
                onUpdateActiveBrush = viewModel::updateActiveBrushParam,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.COLOR -> ColorStudioPopover(
                uiState = uiState,
                onSelectTab = viewModel::setColorTab,
                onSelectHarmony = viewModel::setHarmonyMode,
                onPickColor = viewModel::setActiveColor,
                onSelectPalette = viewModel::selectPalette,
                onAddSwatch = viewModel::addCustomSwatch,
                onRemoveSwatch = viewModel::removeCustomSwatch,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.LAYERS -> LayersPopover(
                uiState = uiState,
                bitmapStore = viewModel.bitmapStore,
                onAddLayer = viewModel::addLayer,
                onSelectLayer = viewModel::selectLayer,
                onToggleVisibility = viewModel::toggleLayerVisibility,
                onToggleAlphaLock = viewModel::toggleLayerAlphaLock,
                onToggleClippingMask = viewModel::toggleLayerClippingMask,
                onSetOpacity = viewModel::setLayerOpacity,
                onSetBlendMode = viewModel::setLayerBlendMode,
                onMergeDown = viewModel::mergeDownLayer,
                onDuplicateLayer = viewModel::duplicateLayer,
                onClearLayer = viewModel::clearLayer,
                onDeleteLayer = viewModel::deleteLayer,
                onOpenBackgroundStudio = { viewModel.togglePopover(ActivePopover.BACKGROUND_STUDIO) },
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.ACTIONS -> ActionsWrenchPopover(
                uiState = uiState,
                timeLapseFrame = viewModel.getTimeLapseSnapshot(uiState.timeLapseReplayIndex),
                onSelectTab = viewModel::setActionsTab,
                onInsertPhoto = {
                    insertPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onOpenAddText = { viewModel.togglePopover(ActivePopover.ADD_TEXT) },
                onCut = viewModel::cutSelection,
                onCopy = { viewModel.copySelection(false) },
                onCopyCanvas = { viewModel.copySelection(true) },
                onPaste = viewModel::pasteClipboardToNewLayer,
                onResizeCanvas = viewModel::resizeCanvas,
                onUpdateGuide = viewModel::updateDrawingGuide,
                onToggleReference = viewModel::toggleReferenceWindow,
                onLoadReferenceImage = {
                    referenceImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onFlipCanvas = viewModel::flipCanvas,
                onOpenExport = { fmt ->
                    viewModel.selectExportFormat(fmt)
                    viewModel.togglePopover(ActivePopover.EXPORT)
                },
                onToggleTimeLapseReplay = viewModel::toggleTimeLapseReplay,
                onScrubTimeLapse = viewModel::scrubTimeLapse,
                onUpdatePrefs = viewModel::updatePrefs,
                onOpenBackgroundStudio = { viewModel.togglePopover(ActivePopover.BACKGROUND_STUDIO) },
                onOpenQuickGuide = { viewModel.togglePopover(ActivePopover.QUICK_GUIDE) },
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.ADJUSTMENTS -> AdjustmentsMenuPopover(
                onSelectAdjustment = viewModel::startAdjustment,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.MODIFY_QUICK -> QuickModifyPopover(
                streamline = uiState.activeBrush.streamline,
                colorDropThreshold = uiState.prefs.colorDropThreshold,
                onStreamlineChange = { sl -> viewModel.updateActiveBrushParam { it.copy(streamline = sl) } },
                onThresholdChange = viewModel::setColorDropThreshold,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.ADD_TEXT -> AddTextPopover(
                draft = uiState.textDraft,
                onUpdateDraft = viewModel::updateTextDraft,
                onAddLiveText = { viewModel.addLiveTextTrack(uiState.textDraft.text) },
                onRasterize = viewModel::rasterizeTextToNewLayer,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.QUICK_MOTION -> QuickMotionPopover(
                onApplyPreset = viewModel::applyQuickMotionPreset,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.EASING_EDITOR -> {
                val trackKfs = uiState.selectedTrack?.keyframeTracks?.flatMap { it.keyframes }.orEmpty()
                val activeEasing = trackKfs.firstOrNull { it.id == uiState.selectedKeyframeId }?.easingToNext
                    ?: trackKfs.minByOrNull { abs(it.frameIndex - uiState.playback.discreteFrameIndex) }?.easingToNext
                    ?: KeyframeEasing.EaseInOut
                EasingSpeedGraphPopover(
                    initialEasing = activeEasing,
                    onSelectEasing = viewModel::applyEasingToSelectedKeyframe,
                    onDismiss = viewModel::dismissPopover
                )
            }

            ActivePopover.ONION_SETTINGS -> OnionSettingsPopover(
                prevCount = uiState.project.onionSkin.previousFrameCount,
                nextCount = uiState.project.onionSkin.nextFrameCount,
                maxOpacity = uiState.project.onionSkin.maxOpacity,
                onUpdate = viewModel::updateOnionSkinSettings,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.EXPORT -> ExportOverlayDialog(
                exportState = uiState.exportState,
                onSelectFormat = viewModel::selectExportFormat,
                onRenderExport = { viewModel.startExport() },
                onSaveToDownloads = viewModel::saveLastExportToDownloads,
                onShare = {
                    viewModel.buildShareIntentForLastExport()?.let { intent ->
                        context.startActivity(Intent.createChooser(intent, "Share Export"))
                    }
                },
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.GALLERY -> GalleryOverlay(
                activeProjectId = uiState.project.id,
                projects = uiState.galleryProjects,
                onOpenProject = viewModel::openProjectFromGallery,
                onCreateProject = viewModel::createNewProject,
                onDuplicateProject = viewModel::duplicateGalleryProject,
                onDeleteProject = viewModel::deleteGalleryProject,
                onClose = viewModel::dismissPopover
            )

            ActivePopover.SHAPE_STUDIO -> ShapeStudioPopover(
                uiState = uiState,
                onAddShape = viewModel::addVectorShapeTrack,
                onUpdateShape = viewModel::updateSelectedVectorShape,
                onAddTrimKey = viewModel::addTrimPathKeyframeAtPlayhead,
                onApplyDrawOnPreset = viewModel::applyTrimDrawOnPreset,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.TEXT_STUDIO -> KineticTextStudioPopover(
                uiState = uiState,
                onAddLiveText = { viewModel.addLiveTextTrack(uiState.textDraft.text) },
                onUpdateLiveText = viewModel::updateSelectedLiveText,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.MASK_EDITOR -> RevealMaskPopover(
                uiState = uiState,
                onUpdateMask = viewModel::updateSelectedRevealMask,
                onAddMaskKey = viewModel::addRevealMaskKeyframeAtPlayhead,
                onApplyRevealPreset = viewModel::applyMaskRevealAnimationPreset,
                onToggleCanvasHandles = {
                    viewModel.toggleMaskHandleEditing()
                    viewModel.dismissPopover()
                },
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.CAMERA_FX -> CameraAndMotionFxPopover(
                uiState = uiState,
                onEnsureCamera = viewModel::ensureOrSelectCameraTrack,
                onUpdateCameraTransform = viewModel::updateCameraTransform,
                onUpdateCameraShake = viewModel::updateCameraShake,
                onToggleTrackMotionBlur = viewModel::toggleTrackMotionBlur,
                onToggleGlobalMotionBlur = viewModel::toggleGlobalMotionBlur,
                onSetParent = viewModel::setTrackParent,
                onStaggerTracks = viewModel::staggerMotionTracks,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.BACKGROUND_STUDIO -> BackgroundStudioPopover(
                uiState = uiState,
                onSetBackgroundMode = viewModel::setBackgroundMode,
                onSetSolidColor = viewModel::setBackgroundSolidColor,
                onSetGradient = viewModel::setBackgroundGradient,
                onSetGradientStop = viewModel::setGradientStopColor,
                onToggleThirdStop = viewModel::toggleGradientThirdStop,
                onEditGradientHandles = { viewModel.toggleGradientHandleEditing(true) },
                onApplySplitPreset = { viewModel.applySplitPreset(it, openStageHandles = true) },
                onAddCustomSplitLine = viewModel::addCustomSplitLine,
                onEditSplitLines = { viewModel.toggleSplitLineEditing(true) },
                onUpdateSplitDividerStyle = viewModel::updateSplitDividerStyle,
                onApplySplitToBackground = viewModel::applySplitZonesToBackground,
                onBakeSplitToLayer = viewModel::bakeSplitZonesToNewLayer,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.EASY_MOTION -> EasyMotionCardPopover(
                uiState = uiState,
                onSelectTab = viewModel::setEasyMotionTab,
                onSetDurationFrames = viewModel::setEasyMotionDuration,
                onSetFeel = viewModel::setEasyMotionFeel,
                onApplyPreset = viewModel::applyEasyMotionPreset,
                onStartDrawPath = viewModel::startDrawMotionPath,
                onStartVisualAB = viewModel::startVisualABMode,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.QUICK_GUIDE -> BeginnerQuickGuidePopover(
                onTryColorDrop = { viewModel.togglePopover(ActivePopover.COLOR) },
                onTrySplitCanvas = {
                    viewModel.applySplitPreset(
                        com.example.domain.model.SplitCanvasPreset.DIAGONAL,
                        openStageHandles = true
                    )
                },
                onTryDrawPath = viewModel::startDrawMotionPath,
                onTryVisualAB = viewModel::startVisualABMode,
                onDismiss = viewModel::dismissPopover
            )

            ActivePopover.NONE, ActivePopover.TIMELAPSE, ActivePopover.DRAWING_GUIDE -> Unit
        }
    }
}
