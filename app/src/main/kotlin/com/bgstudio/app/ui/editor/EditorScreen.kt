package com.bgstudio.app.ui.editor

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.scale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bgstudio.app.data.ImageIO
import com.bgstudio.app.domain.CanvasFillMode
import com.bgstudio.app.domain.CropParams
import com.bgstudio.app.domain.ImageProcessor
import com.bgstudio.app.domain.UpscaleScale
import com.bgstudio.app.ui.theme.StudioObsidian
import com.bgstudio.app.ui.theme.StudioOutline
import com.bgstudio.app.ui.theme.StudioPrimary
import com.bgstudio.app.ui.theme.StudioSurface
import com.bgstudio.app.ui.util.StudioHaptics
import com.bgstudio.app.ui.util.getRealScreenSizePx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val preferredExportFormat by viewModel.preferredExportFormat.collectAsStateWithLifecycle()
    val lastUsedAdjustments by viewModel.lastUsedAdjustments.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val context = LocalContext.current
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val (deviceWidthPx, deviceHeightPx) = remember(context, windowInfo.containerSize) {
        getRealScreenSizePx(context)
    }

    // Flush silent auto-save when app moves to background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.flushAutoSave()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var pendingStorageAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingStorageAction
        pendingStorageAction = null
        if (granted) {
            action?.invoke()
        } else {
            viewModel.showSnackbar("需要存储写入权限才能保存到相册")
        }
    }

    fun runWithGalleryPermission(action: () -> Unit) {
        if (ImageIO.hasLegacyStoragePermission(context)) {
            action()
        } else {
            pendingStorageAction = action
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    var showExportSheet by remember { mutableStateOf(false) }
    var isHoldingOriginal by remember { mutableStateOf(false) }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var lastTransformTime by remember { mutableLongStateOf(0L) }
    var showGrid by remember { mutableStateOf(false) }

    val gridAlpha by animateFloatAsState(
        targetValue = if (showGrid) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "grid_alpha"
    )

    LaunchedEffect(lastTransformTime) {
        if (lastTransformTime > 0L) {
            showGrid = true
            delay(450L)
            showGrid = false
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(StudioObsidian)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            EditorTopBar(
                previewOverlay = state.previewOverlay,
                isHoldingOriginal = isHoldingOriginal,
                canApply = state.activeBitmap != null && !state.isUpscaling,
                onBack = onBack,
                onCyclePreviewOverlay = { viewModel.cyclePreviewOverlay() },
                onHoldOriginalChange = { isHoldingOriginal = it },
                onApplyClick = { showExportSheet = true }
            )

            // Dynamic Workspace Stage: Preview Canvas scales smoothly as the bottom drawer is dragged
            val handleBarHeightDp = 26.dp
            val defaultHalfHeightDp = 248.dp
            val minPreviewHeightDp = 220.dp
            val maxOverdragPx = with(density) { 18.dp.toPx() }
            var drawerPx by remember { mutableFloatStateOf(-1f) }
            var drawerSnapJob by remember { mutableStateOf<Job?>(null) }
            var resolvedHalfDrawerPx by remember { mutableFloatStateOf(with(density) { defaultHalfHeightDp.toPx() }) }
            var resolvedExpandedDrawerPx by remember { mutableFloatStateOf(with(density) { 380.dp.toPx() }) }

            // Only scrollable list/grid tabs (Presets & Adjust) expand taller than standard height;
            // fixed-control tabs (Crop & Upscale) fit 100% at standard height with zero empty void below.
            val canExpandBeyondHalf = state.selectedTab == EditorTab.PRESETS || state.selectedTab == EditorTab.ADJUST

            fun animateDrawerTo(target: Float, initialVelocityPxPerSec: Float = 0f, haptic: Boolean = false) {
                drawerSnapJob?.cancel()
                val startVal = if (drawerPx < 0f) resolvedHalfDrawerPx else drawerPx
                val clampedTarget = target.coerceIn(0f, resolvedExpandedDrawerPx)
                val delta = clampedTarget - startVal
                // Only preserve velocity if it points toward target (prevents any backward flash/overshoot)
                val safeVelocity = if (delta * initialVelocityPxPerSec > 0f) {
                    initialVelocityPxPerSec.coerceIn(-2400f, 2400f)
                } else {
                    0f
                }
                if (haptic) StudioHaptics.sliderDefaultDetent(view)
                drawerSnapJob = coroutineScope.launch {
                    animate(
                        initialValue = startVal,
                        targetValue = clampedTarget,
                        initialVelocity = safeVelocity,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ) { value, _ ->
                        drawerPx = value
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val stageHeightPx = constraints.maxHeight.toFloat()
                val handleBarPx = with(density) { handleBarHeightDp.toPx() }
                val maxDrawerContentPx = (stageHeightPx - handleBarPx - with(density) { minPreviewHeightDp.toPx() })
                    .coerceAtLeast(with(density) { 180.dp.toPx() })
                val halfDrawerContentPx = min(
                    with(density) { defaultHalfHeightDp.toPx() },
                    maxDrawerContentPx * 0.72f
                ).coerceAtLeast(0f)
                val expandedDrawerContentPx = maxDrawerContentPx.coerceAtLeast(halfDrawerContentPx)
                val tabMaxDrawerContentPx = if (canExpandBeyondHalf) expandedDrawerContentPx else halfDrawerContentPx

                LaunchedEffect(halfDrawerContentPx, expandedDrawerContentPx) {
                    resolvedHalfDrawerPx = halfDrawerContentPx
                    resolvedExpandedDrawerPx = expandedDrawerContentPx
                    if (drawerPx < 0f && halfDrawerContentPx > 0f) {
                        drawerPx = halfDrawerContentPx
                    } else if (drawerPx > tabMaxDrawerContentPx) {
                        drawerPx = tabMaxDrawerContentPx
                    }
                }

                // If user switches from an expanded tall tab to a fixed-content tab (Crop/Upscale),
                // smoothly settle back to standard height so there is never empty space below.
                LaunchedEffect(canExpandBeyondHalf) {
                    if (!canExpandBeyondHalf && drawerPx > halfDrawerContentPx + 1f) {
                        animateDrawerTo(target = halfDrawerContentPx, haptic = false)
                    }
                }

                val currentDrawerContentPx = (
                    if (drawerPx < 0f) halfDrawerContentPx else drawerPx
                ).coerceIn(0f, tabMaxDrawerContentPx + maxOverdragPx)

                val handleTopPx = stageHeightPx - handleBarPx - currentDrawerContentPx
                val handleBottomPx = stageHeightPx - currentDrawerContentPx
                val handleSlopPadPx = with(density) { 8.dp.toPx() }

                val liveHandleTopPx by rememberUpdatedState(handleTopPx)
                val liveHandleBottomPx by rememberUpdatedState(handleBottomPx)
                val liveDrawerPx by rememberUpdatedState(currentDrawerContentPx)
                val liveHalfPx by rememberUpdatedState(halfDrawerContentPx)
                val liveTabMaxPx by rememberUpdatedState(tabMaxDrawerContentPx)
                val liveCanExpand by rememberUpdatedState(canExpandBeyondHalf)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                val inHandleBand = down.position.y in
                                    (liveHandleTopPx - handleSlopPadPx)..(liveHandleBottomPx + handleSlopPadPx)
                                if (!inHandleBand) return@awaitEachGesture

                                down.consume()
                                drawerSnapJob?.cancel()
                                val startY = down.position.y
                                val startDrawer = liveDrawerPx
                                var isDragging = false
                                val velocityTracker = VelocityTracker()
                                velocityTracker.addPosition(down.uptimeMillis, down.position)

                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val dy = change.position.y - startY
                                    if (!isDragging && kotlin.math.abs(dy) > viewConfiguration.touchSlop) {
                                        isDragging = true
                                    }
                                    if (isDragging) {
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        val rawTarget = startDrawer - dy
                                        val maxAllowed = liveTabMaxPx
                                        drawerPx = when {
                                            rawTarget < 0f -> 0f
                                            rawTarget <= maxAllowed -> rawTarget
                                            else -> maxAllowed + ((rawTarget - maxAllowed) * 0.16f).coerceAtMost(maxOverdragPx)
                                        }
                                    }
                                }

                                if (!isDragging) {
                                    val nowPx = if (drawerPx < 0f) liveHalfPx else drawerPx
                                    val target = if (nowPx < liveHalfPx * 0.45f) liveHalfPx else 0f
                                    animateDrawerTo(target = target, haptic = true)
                                } else {
                                    val vy = velocityTracker.calculateVelocity().y
                                    val nowPx = if (drawerPx < 0f) liveHalfPx else drawerPx
                                    val current = nowPx.coerceIn(0f, liveTabMaxPx)
                                    val detents = if (liveCanExpand) {
                                        listOf(0f, liveHalfPx, liveTabMaxPx)
                                    } else {
                                        listOf(0f, liveHalfPx)
                                    }
                                    val target = when {
                                        vy < -480f -> detents.firstOrNull { it > current + 16f } ?: detents.last()
                                        vy > 480f -> detents.lastOrNull { it < current - 16f } ?: detents.first()
                                        else -> detents.minByOrNull { kotlin.math.abs(it - current) } ?: liveHalfPx
                                    }
                                    animateDrawerTo(target = target, initialVelocityPxPerSec = -vy, haptic = true)
                                }
                            }
                        }
                ) {
                    // Center Interactive Wallpaper Preview Canvas (scales smoothly with drawer height, invariant across tabs)
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val activePreview = state.activePreviewBitmap
                        val originalPreview = state.originalPreviewBitmap
                        val originalBitmap = state.originalBitmap

                        if (state.isLoadingImage || activePreview == null) {
                            CircularProgressIndicator(color = StudioPrimary)
                        } else {
                            val targetRatio = ImageProcessor.targetAspectRatio(
                                mode = state.crop.aspectMode,
                                deviceWidth = deviceWidthPx,
                                deviceHeight = deviceHeightPx,
                                sourceWidth = if (state.crop.rotationDegrees % 180 == 0) activePreview.width else activePreview.height,
                                sourceHeight = if (state.crop.rotationDegrees % 180 == 0) activePreview.height else activePreview.width
                            ).coerceIn(0.2f, 5f)

                            val stageW = maxWidth
                            val stageH = maxHeight
                            val stageRatio = if (stageH.value > 0f) stageW.value / stageH.value else 0.5f
                            val (canvasW, canvasH) = if (targetRatio >= stageRatio) {
                                stageW to (stageW / targetRatio)
                            } else {
                                (stageH * targetRatio) to stageH
                            }
                            val previewCorner = if (targetRatio > 0.85f) 14.dp else 24.dp

                            BoxWithConstraints(
                                modifier = Modifier
                                    .size(width = canvasW, height = canvasH)
                                    .clip(RoundedCornerShape(previewCorner))
                                    .border(
                                        width = 1.5.dp,
                                        color = StudioOutline.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(previewCorner)
                                    )
                            .background(Color.Black)
                            .clipToBounds()
                            .pointerInput(targetRatio) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    if (size.width > 0 && size.height > 0) {
                                        lastTransformTime = System.currentTimeMillis()
                                        viewModel.updateCropGesture(
                                            scaleDelta = zoom,
                                            panXNorm = pan.x / size.width.toFloat(),
                                            panYNorm = pan.y / size.height.toFloat(),
                                            canvasAspectRatio = targetRatio
                                        )
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        StudioHaptics.confirmAction(view)
                                        viewModel.resetCropPosition()
                                    }
                                )
                            }
                    ) {
                        val canvasWidthPx = constraints.maxWidth.toFloat()
                        val canvasHeightPx = constraints.maxHeight.toFloat()

                        val activeImageBitmap = remember(activePreview) { activePreview.asImageBitmap() }
                        val originalImageBitmap = remember(originalPreview) { originalPreview?.asImageBitmap() }

                        val colorMatrixValues = remember(state.adjustments, isHoldingOriginal) {
                            if (isHoldingOriginal) null
                            else ImageProcessor.buildColorMatrixValues(state.adjustments)
                        }
                        val colorFilter = remember(colorMatrixValues) {
                            colorMatrixValues?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }
                        }
                        val androidColorFilter = remember(colorMatrixValues) {
                            colorMatrixValues?.let { android.graphics.ColorMatrixColorFilter(it) }
                        }

                        // Pre-blurred fallback bitmaps for API < 31 (where Modifier.blur is a no-op)
                        val supportsRenderEffectBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        val legacyBlurredBgBitmap by produceState<android.graphics.Bitmap?>(
                            initialValue = null,
                            key1 = activePreview,
                            key2 = state.crop.fillMode == CanvasFillMode.BLUR_BACKGROUND && !supportsRenderEffectBlur
                        ) {
                            value = if (state.crop.fillMode == CanvasFillMode.BLUR_BACKGROUND && !supportsRenderEffectBlur) {
                                withContext(Dispatchers.Default) {
                                    val maxDim = 240
                                    val scale = maxDim.toFloat() / max(activePreview.width, activePreview.height).coerceAtLeast(1)
                                    val sw = (activePreview.width * scale).roundToInt().coerceAtLeast(32)
                                    val sh = (activePreview.height * scale).roundToInt().coerceAtLeast(32)
                                    val small = activePreview.scale(sw, sh, filter = true)
                                    ImageProcessor.stackBlurInPlace(small, 16)
                                    small
                                }
                            } else {
                                null
                            }
                        }

                        val needLegacyMainBlur = !supportsRenderEffectBlur && !isHoldingOriginal && state.adjustments.blurRadius >= 0.5f
                        val legacyBlurKey = if (needLegacyMainBlur) (state.adjustments.blurRadius * 2f).roundToInt() else 0
                        val legacyBlurredMainImage by produceState<ImageBitmap?>(
                            initialValue = null,
                            key1 = activePreview,
                            key2 = legacyBlurKey
                        ) {
                            if (legacyBlurKey > 0) {
                                kotlinx.coroutines.delay(40)
                                value = withContext(Dispatchers.Default) {
                                    val maxDim = 600
                                    val scale = min(1f, maxDim.toFloat() / max(activePreview.width, activePreview.height).coerceAtLeast(1))
                                    val sw = (activePreview.width * scale).roundToInt().coerceAtLeast(32)
                                    val sh = (activePreview.height * scale).roundToInt().coerceAtLeast(32)
                                    val copy = activePreview.scale(sw, sh, filter = true)
                                    val r = (state.adjustments.blurRadius * (sh / 800f)).roundToInt().coerceIn(1, 45)
                                    ImageProcessor.stackBlurInPlace(copy, r)
                                    copy.asImageBitmap()
                                }
                            } else {
                                value = null
                            }
                        }
                        val needLegacyOrigBlur = needLegacyMainBlur && state.showUpscaleCompare && state.hasUpscaled && originalPreview != null
                        val legacyBlurredOrigImage by produceState<ImageBitmap?>(
                            initialValue = null,
                            key1 = originalPreview,
                            key2 = if (needLegacyOrigBlur) legacyBlurKey else 0
                        ) {
                            val orig = originalPreview
                            if (needLegacyOrigBlur && orig != null) {
                                kotlinx.coroutines.delay(40)
                                value = withContext(Dispatchers.Default) {
                                    val maxDim = 600
                                    val scale = min(1f, maxDim.toFloat() / max(orig.width, orig.height).coerceAtLeast(1))
                                    val sw = (orig.width * scale).roundToInt().coerceAtLeast(32)
                                    val sh = (orig.height * scale).roundToInt().coerceAtLeast(32)
                                    val copy = orig.scale(sw, sh, filter = true)
                                    val r = (state.adjustments.blurRadius * (sh / 800f)).roundToInt().coerceIn(1, 45)
                                    ImageProcessor.stackBlurInPlace(copy, r)
                                    copy.asImageBitmap()
                                }
                            } else {
                                value = null
                            }
                        }

                        val blurMod = if (supportsRenderEffectBlur && !isHoldingOriginal && state.adjustments.blurRadius >= 0.5f) {
                            val blurDp = with(density) {
                                (state.adjustments.blurRadius * (canvasHeightPx / 800f)).coerceAtLeast(0.5f).toDp()
                            }
                            Modifier.blur(blurDp)
                        } else {
                            Modifier
                        }

                        // Composite background + foreground layer so RenderEffect blur matches export 1:1
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(blurMod)
                        ) {
                            // Seamless Background Extension Layer (Mirror Blur or Atmosphere Fade)
                            if (state.crop.fillMode == CanvasFillMode.GRADIENT_COLOR) {
                                AtmosphereGradientBackgroundLayer(
                                    edgeColorPalette = state.edgeColorPalette,
                                    imageWidth = activePreview.width,
                                    imageHeight = activePreview.height,
                                    crop = state.crop,
                                    androidColorFilter = androidColorFilter,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (state.crop.fillMode == CanvasFillMode.BLUR_BACKGROUND) {
                                MirrorBlurredBackgroundLayer(
                                    bitmap = if (supportsRenderEffectBlur) activePreview else (legacyBlurredBgBitmap ?: activePreview),
                                    crop = state.crop,
                                    androidColorFilter = androidColorFilter,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(if (supportsRenderEffectBlur) Modifier.blur(26.dp) else Modifier)
                                )
                            }

                            // Main Wallpaper Layer drawn via unclipped Canvas (zero black borders on pan!)
                            val effectiveActiveImage = if (needLegacyMainBlur && legacyBlurredMainImage != null) {
                                legacyBlurredMainImage!!
                            } else {
                                activeImageBitmap
                            }
                            val effectiveOrigCompareImage = if (needLegacyOrigBlur && legacyBlurredOrigImage != null) {
                                legacyBlurredOrigImage!!
                            } else {
                                originalImageBitmap
                            }
                            if (state.showUpscaleCompare && effectiveOrigCompareImage != null && state.hasUpscaled) {
                                WallpaperCanvasLayer(
                                    imageBitmap = effectiveActiveImage,
                                    crop = state.crop,
                                    colorFilter = colorFilter,
                                    modifier = Modifier.fillMaxSize()
                                )
                                WallpaperCanvasLayer(
                                    imageBitmap = effectiveOrigCompareImage,
                                    crop = state.crop,
                                    colorFilter = colorFilter,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawWithContent {
                                            clipRect(right = size.width * splitFraction) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                )
                            } else {
                                val displayImg = if (isHoldingOriginal && originalImageBitmap != null) {
                                    originalImageBitmap
                                } else {
                                    effectiveActiveImage
                                }
                                WallpaperCanvasLayer(
                                    imageBitmap = displayImg,
                                    crop = state.crop,
                                    colorFilter = colorFilter,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Dim Overlay + Vignette + Top/Bottom Gradients
                        if (!isHoldingOriginal) {
                            if (state.adjustments.dimAlpha > 0.005f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = state.adjustments.dimAlpha))
                                )
                            }
                            if (state.adjustments.vignetteAlpha > 0.005f) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val radius = max(size.width, size.height) * 0.72f
                                    drawRect(
                                        brush = Brush.radialGradient(
                                            0f to Color.Transparent,
                                            0.42f to Color.Transparent,
                                            1f to Color.Black.copy(alpha = state.adjustments.vignetteAlpha),
                                            center = center,
                                            radius = radius
                                        )
                                    )
                                }
                            }
                            if (state.adjustments.topGradientAlpha > 0.005f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(state.adjustments.topGradientHeight)
                                        .align(Alignment.TopCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Black.copy(alpha = state.adjustments.topGradientAlpha),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )
                            }
                            if (state.adjustments.bottomGradientAlpha > 0.005f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(state.adjustments.bottomGradientHeight)
                                        .align(Alignment.BottomCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Transparent,
                                                    Color.Black.copy(alpha = state.adjustments.bottomGradientAlpha)
                                                )
                                            )
                                        )
                                )
                            }
                        }

                        // Rule-of-Thirds Composition Grid (fades in while dragging/zooming)
                        if (gridAlpha > 0.01f) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val lineColor = Color.White.copy(alpha = 0.45f * gridAlpha)
                                val strokePx = 1.dp.toPx()
                                val w = size.width
                                val h = size.height
                                drawLine(lineColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokePx)
                                drawLine(lineColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokePx)
                                drawLine(lineColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokePx)
                                drawLine(lineColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokePx)
                            }
                        }

                        // Simulated Home / Lock Screen Overlay
                        if (!isHoldingOriginal && !state.showUpscaleCompare) {
                            SimulatedWallpaperOverlay(mode = state.previewOverlay)
                        }

                        // Split Compare Handle
                        if (state.showUpscaleCompare && state.hasUpscaled) {
                            val handleX = (canvasWidthPx * splitFraction).roundToInt()
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        detectHorizontalDragGestures { _, dragAmount ->
                                            val widthPx = size.width.toFloat()
                                            if (widthPx > 0f) {
                                                splitFraction = (splitFraction + dragAmount / widthPx)
                                                    .coerceIn(0.05f, 0.95f)
                                            }
                                        }
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(handleX - 1, 0) }
                                        .width(2.dp)
                                        .fillMaxHeight()
                                        .background(Color.White.copy(alpha = 0.9f))
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .offset { IntOffset(handleX - 18.dp.roundToPx(), 0) }
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.7f))
                                        .border(1.5.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.UnfoldMore,
                                        contentDescription = "拖动对比",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .graphicsLayer { rotationZ = 90f }
                                    )
                                }
                                val originalResText = originalBitmap?.let { "${it.width}×${it.height}" }
                                val upscaledTitle = if (state.upscaledBitmap != null) {
                                    "超分后"
                                } else {
                                    state.activeUpscaleLabel ?: "超分后"
                                }
                                val upscaledResText = state.upscaledBitmap?.let { "${it.width}×${it.height}" }
                                val useCompactBadges = canvasW < 240.dp

                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .padding(horizontal = 7.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.TopStart
                                    ) {
                                        CompareOverlayBadge(
                                            title = "原图",
                                            resolution = originalResText,
                                            accentColor = Color.White,
                                            subtitleColor = Color.White.copy(alpha = 0.78f),
                                            compact = useCompactBadges,
                                            horizontalAlignment = Alignment.Start
                                        )
                                    }
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.TopEnd
                                    ) {
                                        CompareOverlayBadge(
                                            title = upscaledTitle,
                                            resolution = upscaledResText,
                                            accentColor = Color(0xFF34D399),
                                            subtitleColor = Color(0xFF34D399).copy(alpha = 0.86f),
                                            compact = useCompactBadges,
                                            horizontalAlignment = Alignment.End,
                                            titleFontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        // Hold-to-compare badge
                        if (isHoldingOriginal) {
                            Text(
                                text = "原图对比中",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 12.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Draggable Floating Panel Container (unified height across all 4 tabs, cohesive surface)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            .background(StudioSurface)
                            .border(
                                width = 0.5.dp,
                                color = Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                            )
                    ) {
                        // Drag Handle Strip (gesture handled in stationary parent stage coordinates above)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(handleBarHeightDp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f))
                            )
                        }

                        if (currentDrawerContentPx > 1f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(with(density) { currentDrawerContentPx.toDp() })
                                    .clipToBounds()
                            ) {
                                when (state.selectedTab) {
                                    EditorTab.PRESETS -> PresetsPanel(
                                        presets = presets,
                                        activePresetId = state.activePresetId,
                                        onApplyPreset = { viewModel.applyPreset(it) },
                                        onSavePreset = { viewModel.saveCustomPreset(it) },
                                        onDeletePreset = { viewModel.deleteCustomPreset(it) }
                                    )
                                    EditorTab.ADJUST -> AdjustPanel(
                                        adjustments = state.adjustments,
                                        onUpdate = { viewModel.updateAdjustments(it) }
                                    )
                                    EditorTab.CROP -> CropPanel(
                                        crop = state.crop,
                                        deviceRatioText = "${deviceWidthPx}×${deviceHeightPx}",
                                        onAspectModeChange = { viewModel.setAspectMode(it) },
                                        onFillModeChange = { viewModel.setCanvasFillMode(it) },
                                        onRotate90 = { viewModel.rotate90() },
                                        onFlipHorizontal = { viewModel.toggleFlipHorizontal() },
                                        onResetCrop = { viewModel.resetCrop() }
                                    )
                                    EditorTab.UPSCALE -> {
                                        val orig = state.originalBitmap
                                        val up = state.upscaledBitmap
                                        val scaleFactor = state.selectedUpscaleScale.factor
                                        val rawW = (orig?.width ?: 0) * scaleFactor
                                        val rawH = (orig?.height ?: 0) * scaleFactor
                                        val rawLongest = max(rawW, rawH)
                                        val predictedRes = if (orig != null) "${rawW}×${rawH}" else "-"
                                        val meetsScreenSharpness = orig != null &&
                                            min(rawW, rawH) >= deviceWidthPx && max(rawW, rawH) >= deviceHeightPx
                                        val suggest4x = orig != null &&
                                            !meetsScreenSharpness &&
                                            state.selectedUpscaleScale == UpscaleScale.X2
                                        val exceeds8K = orig != null &&
                                            rawLongest > 8192
                                        UpscalePanel(
                                            selectedFamily = state.selectedUpscaleFamily,
                                            selectedScale = state.selectedUpscaleScale,
                                            activeLabel = state.activeUpscaleLabel,
                                            sourceResolution = orig?.let { "${it.width}×${it.height}" } ?: "-",
                                            predictedResolution = predictedRes,
                                            meetsScreenSharpness = meetsScreenSharpness,
                                            suggest4x = suggest4x,
                                            exceeds8K = exceeds8K,
                                            upscaledResolution = up?.let { "${it.width}×${it.height}" },
                                            telemetry = state.upscaleTelemetry,
                                            useVulkanGpu = state.useVulkanGpu,
                                            isUpscaling = state.isUpscaling,
                                            progress = state.upscaleProgress,
                                            etaText = state.upscaleEtaText,
                                            showCompare = state.showUpscaleCompare,
                                            onSelectFamily = { viewModel.selectUpscaleFamily(it) },
                                            onSelectScale = { viewModel.selectUpscaleScale(it) },
                                            onSetUseVulkan = { viewModel.setUseVulkanGpu(it) },
                                            onRunUpscale = { viewModel.runUpscale() },
                                            onCancelUpscale = { viewModel.cancelUpscale() },
                                            onToggleCompare = { viewModel.toggleUpscaleCompare() },
                                            onSaveUpscaledRaw = {
                                                runWithGalleryPermission { viewModel.saveUpscaledRawToGallery() }
                                            },
                                            onClearUpscaled = { viewModel.clearUpscaled() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Fixed Console: Clean Quick-Action Bar + 4-Tab Bar (unified StudioSurface)
            val hasAnyEdits = !state.adjustments.isDefault || state.crop != CropParams()
            val hasLastUsed = lastUsedAdjustments != null
            val isMatchingLastUsed = lastUsedAdjustments != null && lastUsedAdjustments == state.adjustments
            val canReuseLast = hasLastUsed && !isMatchingLastUsed

            fun onSelectTabWithDrawer(tab: EditorTab) {
                val halfTargetPx = resolvedHalfDrawerPx
                val current = if (drawerPx < 0f) halfTargetPx else drawerPx
                if (state.selectedTab == tab) {
                    // Tapping active tab toggles collapse / half-expand
                    val target = if (current < halfTargetPx * 0.45f) halfTargetPx else 0f
                    animateDrawerTo(target = target, haptic = true)
                } else {
                    viewModel.selectTab(tab)
                    if (current < 12f) {
                        animateDrawerTo(target = halfTargetPx, haptic = false)
                    }
                }
            }

            EditorBottomConsole(
                selectedTab = state.selectedTab,
                canUndo = state.canUndo,
                canRedo = state.canRedo,
                hasAnyEdits = hasAnyEdits,
                canReuseLast = canReuseLast,
                isMatchingLastUsed = isMatchingLastUsed,
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onResetAll = { viewModel.resetAll() },
                onReuseLast = { viewModel.applyLastUsedAdjustments() },
                onSelectTab = ::onSelectTabWithDrawer
            )
        }
    }

    if (showExportSheet) {
        ExportBottomSheet(
            isExporting = state.isExporting,
            preferredFormat = preferredExportFormat,
            onDismiss = { showExportSheet = false },
            onOpenSystemWallpaper = {
                viewModel.prepareSystemWallpaperIntent(deviceWidthPx, deviceHeightPx) { intent ->
                    showExportSheet = false
                    runCatching { context.startActivity(intent) }.onFailure {
                        viewModel.showSnackbar("无法唤起系统壁纸设置页，请尝试直接设为壁纸")
                    }
                }
            },
            onApplyWallpaper = { target ->
                viewModel.applyAsWallpaper(target, deviceWidthPx, deviceHeightPx)
                showExportSheet = false
            },
            onSaveGallery = { format ->
                showExportSheet = false
                runWithGalleryPermission {
                    viewModel.saveWallpaperToGallery(format, deviceWidthPx, deviceHeightPx)
                }
            }
        )
    }
}

@Composable
private fun CompareOverlayBadge(
    title: String,
    resolution: String?,
    accentColor: Color,
    subtitleColor: Color,
    compact: Boolean,
    horizontalAlignment: Alignment.Horizontal,
    titleFontWeight: FontWeight = FontWeight.Medium
) {
    if (compact) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.64f))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalAlignment = horizontalAlignment
        ) {
            Text(
                text = title,
                color = accentColor,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = titleFontWeight,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (resolution != null) {
                Text(
                    text = resolution,
                    color = subtitleColor,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Text(
            text = if (resolution != null) "$title $resolution" else title,
            color = accentColor,
            fontSize = 10.sp,
            fontWeight = titleFontWeight,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.64f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
