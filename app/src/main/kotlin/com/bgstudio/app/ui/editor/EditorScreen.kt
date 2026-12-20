package com.bgstudio.app.ui.editor

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bgstudio.app.domain.CanvasFillMode
import com.bgstudio.app.domain.CropParams
import com.bgstudio.app.domain.ImageProcessor
import com.bgstudio.app.ui.theme.StudioObsidian
import com.bgstudio.app.ui.theme.StudioOutline
import com.bgstudio.app.ui.theme.StudioPrimary
import com.bgstudio.app.ui.theme.StudioSecondary
import com.bgstudio.app.ui.theme.StudioSurface
import com.bgstudio.app.ui.theme.StudioSurfaceElevated
import com.bgstudio.app.ui.theme.StudioTextPrimary
import com.bgstudio.app.ui.theme.StudioTextSecondary
import kotlinx.coroutines.delay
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
    val snackbarHostState = remember { SnackbarHostState() }

    val context = LocalContext.current
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val deviceWidthPx = with(density) { config.screenWidthDp.dp.roundToPx() }.coerceAtLeast(1080)
    val deviceHeightPx = with(density) { config.screenHeightDp.dp.roundToPx() }.coerceAtLeast(2400)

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
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(StudioObsidian)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Studio Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = StudioTextPrimary
                    )
                }

                // Simulated Preview Mode Toggle Pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(StudioSurfaceElevated)
                        .border(1.dp, StudioOutline.copy(alpha = 0.6f), CircleShape)
                        .clickable { viewModel.cyclePreviewOverlay() }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Smartphone,
                        contentDescription = null,
                        tint = StudioSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = state.previewOverlay.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Dedicated Hold-to-Compare Original button
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isHoldingOriginal) StudioPrimary.copy(alpha = 0.25f) else Color.Transparent)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        isHoldingOriginal = true
                                        tryAwaitRelease()
                                        isHoldingOriginal = false
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Compare,
                            contentDescription = "按住对比原图",
                            tint = if (isHoldingOriginal) StudioPrimary else StudioTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = { viewModel.resetAll() }) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "重置",
                            tint = StudioTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(StudioPrimary)
                            .clickable(enabled = state.activeBitmap != null && !state.isUpscaling) {
                                showExportSheet = true
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "应用",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Center Interactive Wallpaper Preview Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                val activeBitmap = state.activeBitmap
                val originalBitmap = state.originalBitmap

                if (state.isLoadingImage || activeBitmap == null) {
                    CircularProgressIndicator(color = StudioPrimary)
                } else {
                    val targetRatio = ImageProcessor.targetAspectRatio(
                        mode = state.crop.aspectMode,
                        deviceWidth = deviceWidthPx,
                        deviceHeight = deviceHeightPx,
                        sourceWidth = if (state.crop.rotationDegrees % 180 == 0) activeBitmap.width else activeBitmap.height,
                        sourceHeight = if (state.crop.rotationDegrees % 180 == 0) activeBitmap.height else activeBitmap.width
                    )

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(targetRatio, matchHeightConstraintsFirst = true)
                            .clip(RoundedCornerShape(24.dp))
                            .border(
                                width = 1.5.dp,
                                color = StudioOutline.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(24.dp)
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
                                        viewModel.resetCropPosition()
                                    }
                                )
                            }
                    ) {
                        val canvasWidthPx = constraints.maxWidth.toFloat()

                        val activeImageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
                        val originalImageBitmap = remember(originalBitmap) { originalBitmap?.asImageBitmap() }

                        val colorFilter = remember(state.adjustments, isHoldingOriginal) {
                            if (isHoldingOriginal) null
                            else ColorFilter.colorMatrix(
                                ColorMatrix(ImageProcessor.buildColorMatrixValues(state.adjustments))
                            )
                        }

                        // Seamless Background Extension Layer (Mirror Blur or Atmosphere Fade)
                        if (state.crop.fillMode == CanvasFillMode.GRADIENT_COLOR) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color(state.edgeColors.first),
                                                Color(state.edgeColors.second)
                                            )
                                        )
                                    )
                            )
                        } else if (state.crop.fillMode == CanvasFillMode.BLUR_BACKGROUND) {
                            MirrorBlurredBackgroundLayer(
                                bitmap = activeBitmap,
                                crop = state.crop,
                                colorFilter = colorFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .blur(26.dp)
                            )
                        }

                        val blurMod = if (!isHoldingOriginal && state.adjustments.blurRadius > 0.5f) {
                            Modifier.blur(state.adjustments.blurRadius.dp)
                        } else {
                            Modifier
                        }

                        // Main Wallpaper Layer drawn via unclipped Canvas (zero black borders on pan!)
                        if (state.showUpscaleCompare && originalImageBitmap != null && state.hasUpscaled) {
                            WallpaperCanvasLayer(
                                imageBitmap = activeImageBitmap,
                                crop = state.crop,
                                colorFilter = colorFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(blurMod)
                            )
                            WallpaperCanvasLayer(
                                imageBitmap = originalImageBitmap,
                                crop = state.crop,
                                colorFilter = colorFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(blurMod)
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
                                activeImageBitmap
                            }
                            WallpaperCanvasLayer(
                                imageBitmap = displayImg,
                                crop = state.crop,
                                colorFilter = colorFilter,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(blurMod)
                            )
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
                                            if (canvasWidthPx > 0f) {
                                                splitFraction = (splitFraction + dragAmount / canvasWidthPx)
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
                                Text(
                                    text = originalBitmap?.let { "原图 ${it.width}×${it.height}" } ?: "原图",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                                Text(
                                    text = state.upscaledBitmap?.let { "超分后 ${it.width}×${it.height}" }
                                        ?: (state.activeUpscaleLabel ?: "超分后"),
                                    color = Color(0xFF34D399),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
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

            // Bottom Studio Panel Container
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(StudioSurface)
                    .border(
                        width = 1.dp,
                        color = StudioOutline.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    )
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
                        val maxOut = state.maxOutputCap.maxSide
                        val (predictedRes, isCapped) = if (orig != null) {
                            val scale = state.selectedUpscaleScale.factor
                            val rawW = orig.width * scale
                            val rawH = orig.height * scale
                            if (maxOut != null && (rawW > maxOut || rawH > maxOut)) {
                                val f = maxOut.toFloat() / max(rawW, rawH)
                                "${(orig.width * f).toInt() * scale}×${(orig.height * f).toInt() * scale}" to true
                            } else {
                                "${rawW}×${rawH}" to false
                            }
                        } else {
                            "-" to false
                        }
                        UpscalePanel(
                            selectedFamily = state.selectedUpscaleFamily,
                            selectedScale = state.selectedUpscaleScale,
                            activeLabel = state.activeUpscaleLabel,
                            sourceResolution = orig?.let { "${it.width}×${it.height}" } ?: "-",
                            predictedResolution = predictedRes,
                            isCappedByLimit = isCapped,
                            upscaledResolution = up?.let { "${it.width}×${it.height}" },
                            telemetry = state.upscaleTelemetry,
                            useVulkanGpu = state.useVulkanGpu,
                            tilePreset = state.tilePreset,
                            maxOutputCap = state.maxOutputCap,
                            isUpscaling = state.isUpscaling,
                            progress = state.upscaleProgress,
                            showCompare = state.showUpscaleCompare,
                            onSelectFamily = { viewModel.selectUpscaleFamily(it) },
                            onSelectScale = { viewModel.selectUpscaleScale(it) },
                            onSetUseVulkan = { viewModel.setUseVulkanGpu(it) },
                            onSetTilePreset = { viewModel.setTilePreset(it) },
                            onSetMaxOutputCap = { viewModel.setMaxOutputCap(it) },
                            onRunUpscale = { viewModel.runUpscale() },
                            onCancelUpscale = { viewModel.cancelUpscale() },
                            onToggleCompare = { viewModel.toggleUpscaleCompare() },
                            onSaveUpscaledRaw = { viewModel.saveUpscaledRawToGallery() },
                            onClearUpscaled = { viewModel.clearUpscaled() }
                        )
                    }
                }

                // Bottom 4-Tab Dock
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioObsidian.copy(alpha = 0.6f))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StudioTabItem(
                        tab = EditorTab.PRESETS,
                        icon = Icons.Rounded.Palette,
                        selected = state.selectedTab == EditorTab.PRESETS,
                        onClick = { viewModel.selectTab(EditorTab.PRESETS) }
                    )
                    StudioTabItem(
                        tab = EditorTab.ADJUST,
                        icon = Icons.Rounded.Tune,
                        selected = state.selectedTab == EditorTab.ADJUST,
                        onClick = { viewModel.selectTab(EditorTab.ADJUST) }
                    )
                    StudioTabItem(
                        tab = EditorTab.CROP,
                        icon = Icons.Rounded.Crop,
                        selected = state.selectedTab == EditorTab.CROP,
                        onClick = { viewModel.selectTab(EditorTab.CROP) }
                    )
                    StudioTabItem(
                        tab = EditorTab.UPSCALE,
                        icon = Icons.Rounded.AutoAwesome,
                        selected = state.selectedTab == EditorTab.UPSCALE,
                        onClick = { viewModel.selectTab(EditorTab.UPSCALE) }
                    )
                }
            }
        }
    }

    if (showExportSheet) {
        ExportBottomSheet(
            isExporting = state.isExporting,
            onDismiss = { showExportSheet = false },
            onOpenSystemWallpaper = {
                viewModel.prepareSystemWallpaperIntent(deviceWidthPx, deviceHeightPx) { intent ->
                    showExportSheet = false
                    runCatching { context.startActivity(intent) }
                }
            },
            onApplyWallpaper = { target ->
                viewModel.applyAsWallpaper(target, deviceWidthPx, deviceHeightPx)
                showExportSheet = false
            },
            onSaveGallery = { format ->
                viewModel.saveWallpaperToGallery(format, deviceWidthPx, deviceHeightPx)
                showExportSheet = false
            }
        )
    }
}

/**
 * Seamless mirror-reflected background aligned 1:1 with the foreground image rect.
 */
@Composable
private fun MirrorBlurredBackgroundLayer(
    bitmap: android.graphics.Bitmap,
    crop: CropParams,
    colorFilter: ColorFilter?,
    modifier: Modifier = Modifier
) {
    val androidPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG) }
    val androidMatrix = remember { android.graphics.Matrix() }

    Canvas(modifier = modifier) {
        val cw = size.width
        val ch = size.height
        val iw = bitmap.width.toFloat()
        val ih = bitmap.height.toFloat()
        if (cw <= 0f || ch <= 0f || iw <= 0f || ih <= 0f) return@Canvas

        val isRotated90 = crop.rotationDegrees % 180 != 0
        val orientedW = if (isRotated90) ih else iw
        val orientedH = if (isRotated90) iw else ih
        val finalScale = min(cw / orientedW, ch / orientedH) * crop.scale

        androidMatrix.reset()
        androidMatrix.postTranslate(-iw / 2f, -ih / 2f)
        if (crop.flipHorizontal) androidMatrix.postScale(-1f, 1f)
        if (crop.rotationDegrees % 360 != 0) androidMatrix.postRotate(crop.rotationDegrees.toFloat())
        androidMatrix.postScale(finalScale, finalScale)
        androidMatrix.postTranslate(cw / 2f + crop.offsetX * cw, ch / 2f + crop.offsetY * ch)

        val shader = android.graphics.BitmapShader(
            bitmap,
            android.graphics.Shader.TileMode.MIRROR,
            android.graphics.Shader.TileMode.MIRROR
        )
        shader.setLocalMatrix(androidMatrix)
        androidPaint.shader = shader
        androidPaint.colorFilter = null

        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, cw, ch, androidPaint)
        }
    }
}

/**
 * Renders the full unclipped source bitmap with exact scale, pan, rotation, and flip.
 * When extending canvas (Mirror Blur / Atmosphere Fade), applies wide 15% edge feathering (DstIn)
 * so there are zero harsh rectangular seams.
 */
@Composable
private fun WallpaperCanvasLayer(
    imageBitmap: ImageBitmap,
    crop: CropParams,
    colorFilter: ColorFilter?,
    modifier: Modifier = Modifier
) {
    val needsFeather = crop.fillMode != CanvasFillMode.CROP_FILL
    val layerModifier = if (needsFeather) {
        modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    } else {
        modifier
    }

    Canvas(modifier = layerModifier) {
        val cw = size.width
        val ch = size.height
        val iw = imageBitmap.width.toFloat()
        val ih = imageBitmap.height.toFloat()
        if (cw <= 0f || ch <= 0f || iw <= 0f || ih <= 0f) return@Canvas

        val isRotated90 = crop.rotationDegrees % 180 != 0
        val orientedW = if (isRotated90) ih else iw
        val orientedH = if (isRotated90) iw else ih

        val baseScale = when (crop.fillMode) {
            CanvasFillMode.CROP_FILL -> max(cw / orientedW, ch / orientedH)
            CanvasFillMode.BLUR_BACKGROUND, CanvasFillMode.GRADIENT_COLOR -> min(cw / orientedW, ch / orientedH)
        }
        val finalScale = baseScale * crop.scale

        val drawW = (iw * finalScale).roundToInt().coerceAtLeast(1)
        val drawH = (ih * finalScale).roundToInt().coerceAtLeast(1)
        val centerX = cw / 2f + crop.offsetX * cw
        val centerY = ch / 2f + crop.offsetY * ch

        withTransform({
            translate(left = centerX, top = centerY)
            if (crop.rotationDegrees % 360 != 0) {
                rotate(degrees = crop.rotationDegrees.toFloat(), pivot = Offset.Zero)
            }
            if (crop.flipHorizontal) {
                scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
            }
        }) {
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(-drawW / 2, -drawH / 2),
                dstSize = IntSize(drawW, drawH),
                colorFilter = colorFilter,
                filterQuality = FilterQuality.Medium
            )
        }

        // Apply wide feathered alpha fade along any exposed edges of the foreground image
        if (needsFeather) {
            val fgW = orientedW * finalScale
            val fgH = orientedH * finalScale
            val fgLeft = centerX - fgW / 2f
            val fgTop = centerY - fgH / 2f
            val fgRight = centerX + fgW / 2f
            val fgBottom = centerY + fgH / 2f

            val needTop = fgTop > 2f
            val needBottom = fgBottom < ch - 2f
            if ((needTop || needBottom) && fgH > 4f) {
                val feather = (fgH * 0.15f).coerceAtLeast(16f)
                val topStop = if (needTop) (feather / fgH).coerceIn(0.02f, 0.35f) else 0f
                val botStop = if (needBottom) (1f - feather / fgH).coerceIn(0.65f, 0.98f) else 1f
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to if (needTop) Color.Transparent else Color.Black,
                        topStop to Color.Black,
                        botStop to Color.Black,
                        1f to if (needBottom) Color.Transparent else Color.Black,
                        startY = fgTop,
                        endY = fgBottom
                    ),
                    topLeft = Offset(fgLeft - 2f, fgTop - 2f),
                    size = Size(fgW + 4f, fgH + 4f),
                    blendMode = BlendMode.DstIn
                )
            }

            val needLeft = fgLeft > 2f
            val needRight = fgRight < cw - 2f
            if ((needLeft || needRight) && fgW > 4f) {
                val feather = (fgW * 0.15f).coerceAtLeast(16f)
                val leftStop = if (needLeft) (feather / fgW).coerceIn(0.02f, 0.35f) else 0f
                val rightStop = if (needRight) (1f - feather / fgW).coerceIn(0.65f, 0.98f) else 1f
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to if (needLeft) Color.Transparent else Color.Black,
                        leftStop to Color.Black,
                        rightStop to Color.Black,
                        1f to if (needRight) Color.Transparent else Color.Black,
                        startX = fgLeft,
                        endX = fgRight
                    ),
                    topLeft = Offset(fgLeft - 2f, fgTop - 2f),
                    size = Size(fgW + 4f, fgH + 4f),
                    blendMode = BlendMode.DstIn
                )
            }
        }
    }
}

@Composable
private fun StudioTabItem(
    tab: EditorTab,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tint = if (selected) StudioPrimary else StudioTextSecondary
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = tab.label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = tint
        )
    }
}
