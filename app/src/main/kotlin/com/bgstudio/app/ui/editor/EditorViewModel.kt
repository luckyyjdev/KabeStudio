package com.bgstudio.app.ui.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bgstudio.app.data.ExportFormat
import com.bgstudio.app.data.HistoryEntry
import com.bgstudio.app.data.HistoryRepository
import com.bgstudio.app.data.ImageIO
import com.bgstudio.app.data.PresetRepository
import com.bgstudio.app.data.WallpaperTarget
import com.bgstudio.app.domain.AdjustmentParams
import com.bgstudio.app.domain.BuiltInPresets
import com.bgstudio.app.domain.CanvasFillMode
import com.bgstudio.app.domain.CropAspectMode
import com.bgstudio.app.domain.CropParams
import com.bgstudio.app.domain.ImageProcessor
import com.bgstudio.app.domain.PreviewOverlayMode
import com.bgstudio.app.domain.UpscaleModelFamily
import com.bgstudio.app.domain.UpscaleScale
import com.bgstudio.app.domain.WallpaperPreset
import com.bgstudio.app.upscale.AnimeUpscaler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

enum class EditorTab(val label: String) {
    PRESETS("预设"),
    ADJUST("调色"),
    CROP("裁剪"),
    UPSCALE("超分")
}

enum class UpscaleTilePreset(val label: String, val tileSize: Int) {
    LOW_MEM("省内存", 128),
    BALANCED("均衡", 200),
    FAST("极速", 320)
}

enum class UpscaleMaxCap(val label: String, val maxSide: Int?) {
    CAP_4K("4K", 4096),
    CAP_6K("6K", 6144),
    UNLIMITED("不限制", null)
}

data class EditorUiState(
    val isLoadingImage: Boolean = false,
    val currentHistoryId: String? = null,
    val originalBitmap: Bitmap? = null,
    val upscaledBitmap: Bitmap? = null,
    val activeUpscaleLabel: String? = null,
    val edgeColors: Pair<Int, Int> = android.graphics.Color.BLACK to android.graphics.Color.BLACK,
    val selectedTab: EditorTab = EditorTab.ADJUST,
    val adjustments: AdjustmentParams = AdjustmentParams(),
    val crop: CropParams = CropParams(),
    val activePresetId: String? = null,
    val previewOverlay: PreviewOverlayMode = PreviewOverlayMode.NONE,
    val selectedUpscaleFamily: UpscaleModelFamily = UpscaleModelFamily.REAL_ESRGAN,
    val selectedUpscaleScale: UpscaleScale = UpscaleScale.X2,
    val useVulkanGpu: Boolean = true,
    val tilePreset: UpscaleTilePreset = UpscaleTilePreset.BALANCED,
    val maxOutputCap: UpscaleMaxCap = UpscaleMaxCap.CAP_6K,
    val isUpscaling: Boolean = false,
    val upscaleProgress: Float = 0f,
    val upscaleTelemetry: String? = null,
    val showUpscaleCompare: Boolean = false,
    val isExporting: Boolean = false,
    val snackbarMessage: String? = null
) {
    val activeBitmap: Bitmap?
        get() = upscaledBitmap ?: originalBitmap

    val hasUpscaled: Boolean
        get() = upscaledBitmap != null
}

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val presetRepository = PresetRepository(application)
    private val historyRepository = HistoryRepository(application)

    val presets: StateFlow<List<WallpaperPreset>> = presetRepository.allPresets.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BuiltInPresets.all
    )

    val historyEntries: StateFlow<List<HistoryEntry>> = historyRepository.historyEntries.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private var upscaleCancelFlag = java.util.concurrent.atomic.AtomicBoolean(false)

    fun loadImage(uri: Uri, initialPreset: WallpaperPreset? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImage = true, snackbarMessage = null) }
            val result = ImageIO.loadBitmapFromUri(getApplication(), uri)
            result.fold(
                onSuccess = { bitmap ->
                    val edgeColors = withContext(Dispatchers.Default) {
                        ImageProcessor.extractEdgeColors(bitmap)
                    }
                    val adj = initialPreset?.adjustments ?: AdjustmentParams()
                    val crop = CropParams()
                    val styleLabel = initialPreset?.name ?: "原图"
                    val historyId = runCatching {
                        historyRepository.createEntry(
                            bitmap = bitmap,
                            adjustments = adj,
                            crop = crop,
                            activePresetId = initialPreset?.id,
                            styleLabel = styleLabel
                        )
                    }.getOrNull()

                    _uiState.update { old ->
                        old.upscaledBitmap?.recycle()
                        old.originalBitmap?.recycle()
                        EditorUiState(
                            isLoadingImage = false,
                            currentHistoryId = historyId,
                            originalBitmap = bitmap,
                            edgeColors = edgeColors,
                            selectedTab = if (initialPreset != null) EditorTab.PRESETS else EditorTab.ADJUST,
                            adjustments = adj,
                            crop = crop,
                            activePresetId = initialPreset?.id,
                            previewOverlay = PreviewOverlayMode.HOME_LIGHT_TEXT
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingImage = false,
                            snackbarMessage = "加载图片失败：${err.message ?: "未知错误"}"
                        )
                    }
                }
            )
        }
    }

    fun loadFromHistory(entry: HistoryEntry) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImage = true, snackbarMessage = null) }
            val result = historyRepository.loadEntryBitmap(entry)
            result.fold(
                onSuccess = { bitmap ->
                    val edgeColors = withContext(Dispatchers.Default) {
                        ImageProcessor.extractEdgeColors(bitmap)
                    }
                    _uiState.update { old ->
                        old.upscaledBitmap?.recycle()
                        old.originalBitmap?.recycle()
                        EditorUiState(
                            isLoadingImage = false,
                            currentHistoryId = entry.id,
                            originalBitmap = bitmap,
                            edgeColors = edgeColors,
                            selectedTab = EditorTab.ADJUST,
                            adjustments = entry.adjustments,
                            crop = entry.crop,
                            activePresetId = entry.activePresetId,
                            previewOverlay = PreviewOverlayMode.HOME_LIGHT_TEXT
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingImage = false,
                            snackbarMessage = "读取历史记录失败：${err.message ?: "文件已失效"}"
                        )
                    }
                }
            )
        }
    }

    fun deleteHistoryEntry(entry: HistoryEntry) {
        viewModelScope.launch {
            historyRepository.deleteEntry(entry.id)
        }
    }

    fun renameHistoryEntry(entry: HistoryEntry, newName: String) {
        viewModelScope.launch {
            historyRepository.renameEntry(entry.id, newName)
        }
    }

    fun togglePinHistoryEntry(entry: HistoryEntry) {
        viewModelScope.launch {
            historyRepository.togglePinEntry(entry.id)
        }
    }

    fun duplicateHistoryEntry(entry: HistoryEntry) {
        viewModelScope.launch {
            historyRepository.duplicateEntry(entry)
        }
    }

    private fun persistCurrentHistory(bitmapSnapshot: Bitmap? = _uiState.value.activeBitmap, recycleAfter: List<Bitmap?> = emptyList()) {
        val state = _uiState.value
        val id = state.currentHistoryId
        val styleLabel = presets.value.find { it.id == state.activePresetId }?.name
            ?: if (state.adjustments.isDefault) "原图" else "自定义调色"
        viewModelScope.launch {
            if (id != null) {
                historyRepository.updateEntry(
                    id = id,
                    sourceBitmap = bitmapSnapshot,
                    adjustments = state.adjustments,
                    crop = state.crop,
                    activePresetId = state.activePresetId,
                    styleLabel = styleLabel
                )
            }
            recycleAfter.forEach { it?.recycle() }
        }
    }

    fun selectTab(tab: EditorTab) {
        _uiState.update {
            it.copy(
                selectedTab = tab,
                showUpscaleCompare = tab == EditorTab.UPSCALE && it.upscaledBitmap != null
            )
        }
    }

    fun cyclePreviewOverlay() {
        val modes = PreviewOverlayMode.entries
        _uiState.update { state ->
            val next = modes[(modes.indexOf(state.previewOverlay) + 1) % modes.size]
            state.copy(previewOverlay = next)
        }
    }

    fun updateAdjustments(transform: (AdjustmentParams) -> AdjustmentParams) {
        _uiState.update {
            it.copy(
                adjustments = transform(it.adjustments),
                activePresetId = null
            )
        }
    }

    fun applyPreset(preset: WallpaperPreset) {
        _uiState.update {
            it.copy(
                adjustments = preset.adjustments,
                activePresetId = preset.id
            )
        }
    }

    fun saveCustomPreset(name: String) {
        val currentAdj = _uiState.value.adjustments
        viewModelScope.launch {
            presetRepository.saveCustomPreset(name, currentAdj)
            _uiState.update { it.copy(snackbarMessage = "已保存预设「${name.trim().ifEmpty { "自定义预设" }}」") }
        }
    }

    fun deleteCustomPreset(preset: WallpaperPreset) {
        if (preset.isBuiltIn) return
        viewModelScope.launch {
            presetRepository.deleteCustomPreset(preset.id)
            _uiState.update { it.copy(snackbarMessage = "已删除预设「${preset.name}」") }
        }
    }

    fun setAspectMode(mode: CropAspectMode) {
        _uiState.update {
            it.copy(crop = it.crop.copy(aspectMode = mode, scale = 1f, offsetX = 0f, offsetY = 0f))
        }
    }

    fun setCanvasFillMode(mode: CanvasFillMode) {
        _uiState.update {
            it.copy(crop = it.crop.copy(fillMode = mode, scale = 1f, offsetX = 0f, offsetY = 0f))
        }
    }

    fun rotate90() {
        _uiState.update {
            val next = (it.crop.rotationDegrees + 90) % 360
            it.copy(crop = it.crop.copy(rotationDegrees = next, scale = 1f, offsetX = 0f, offsetY = 0f))
        }
    }

    fun toggleFlipHorizontal() {
        _uiState.update {
            it.copy(crop = it.crop.copy(flipHorizontal = !it.crop.flipHorizontal))
        }
    }

    /**
     * Geometrically clamped pan & zoom so CROP_FILL never reveals black edges.
     */
    fun updateCropGesture(
        scaleDelta: Float,
        panXNorm: Float,
        panYNorm: Float,
        canvasAspectRatio: Float
    ) {
        _uiState.update { state ->
            val bmp = state.activeBitmap ?: return@update state
            val orientedW = if (state.crop.rotationDegrees % 180 == 0) bmp.width.toFloat() else bmp.height.toFloat()
            val orientedH = if (state.crop.rotationDegrees % 180 == 0) bmp.height.toFloat() else bmp.width.toFloat()
            val imgAspect = if (orientedH > 0f) orientedW / orientedH else canvasAspectRatio

            val minScale = if (state.crop.fillMode == CanvasFillMode.CROP_FILL) 1f else 0.5f
            val newScale = (state.crop.scale * scaleDelta).coerceIn(minScale, 5f)

            val (maxOffX, maxOffY) = if (state.crop.fillMode == CanvasFillMode.CROP_FILL) {
                // Compute rendered normalized width/height relative to canvas (1.0 x 1.0)
                val renderedWNorm = if (imgAspect >= canvasAspectRatio) {
                    (imgAspect / canvasAspectRatio) * newScale
                } else {
                    newScale
                }
                val renderedHNorm = if (imgAspect >= canvasAspectRatio) {
                    newScale
                } else {
                    (canvasAspectRatio / imgAspect) * newScale
                }
                max(0f, (renderedWNorm - 1f) / 2f) to max(0f, (renderedHNorm - 1f) / 2f)
            } else {
                // In blur/gradient extend mode, allow gentle positioning inside the frame
                val limit = max(0.45f, (newScale - 1f) * 0.6f + 0.45f)
                limit to limit
            }

            val newX = (state.crop.offsetX + panXNorm).coerceIn(-maxOffX, maxOffX)
            val newY = (state.crop.offsetY + panYNorm).coerceIn(-maxOffY, maxOffY)
            state.copy(
                crop = state.crop.copy(scale = newScale, offsetX = newX, offsetY = newY)
            )
        }
    }

    fun resetCropPosition() {
        _uiState.update {
            it.copy(
                crop = it.crop.copy(scale = 1f, offsetX = 0f, offsetY = 0f),
                snackbarMessage = "已居中复位"
            )
        }
    }

    fun resetCrop() {
        _uiState.update { it.copy(crop = CropParams()) }
    }

    fun resetAll() {
        _uiState.update {
            it.copy(
                adjustments = AdjustmentParams(),
                crop = CropParams(),
                activePresetId = "builtin_original",
                snackbarMessage = "已重置全部调整项"
            )
        }
    }

    fun selectUpscaleFamily(family: UpscaleModelFamily) {
        _uiState.update { it.copy(selectedUpscaleFamily = family) }
    }

    fun selectUpscaleScale(scale: UpscaleScale) {
        _uiState.update { it.copy(selectedUpscaleScale = scale) }
    }

    fun setUseVulkanGpu(enabled: Boolean) {
        _uiState.update { it.copy(useVulkanGpu = enabled) }
    }

    fun setTilePreset(preset: UpscaleTilePreset) {
        _uiState.update { it.copy(tilePreset = preset) }
    }

    fun setMaxOutputCap(cap: UpscaleMaxCap) {
        _uiState.update { it.copy(maxOutputCap = cap) }
    }

    fun saveUpscaledRawToGallery() {
        val upscaled = _uiState.value.upscaledBitmap ?: return
        if (_uiState.value.isExporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val res = ImageIO.saveToGallery(getApplication(), upscaled, ExportFormat.JPEG)
            res.fold(
                onSuccess = { path ->
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            snackbarMessage = "已保存超分原画 (${upscaled.width}×${upscaled.height})：$path"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            snackbarMessage = "保存失败：${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun runUpscale() {
        val state = _uiState.value
        val source = state.originalBitmap ?: return
        if (state.isUpscaling) return

        val family = state.selectedUpscaleFamily
        val scale = state.selectedUpscaleScale
        val preferVulkan = state.useVulkanGpu
        val tileSizeOverride = state.tilePreset.tileSize
        val maxOutputSide = state.maxOutputCap.maxSide
        upscaleCancelFlag = java.util.concurrent.atomic.AtomicBoolean(false)
        val currentFlag = upscaleCancelFlag

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isUpscaling = true,
                    upscaleProgress = 0.02f,
                    snackbarMessage = null
                )
            }
            val result = AnimeUpscaler.upscale(
                context = getApplication(),
                source = source,
                family = family,
                scale = scale,
                preferVulkan = preferVulkan,
                tileSizeOverride = tileSizeOverride,
                maxOutputSide = maxOutputSide,
                cancelFlag = currentFlag,
                onProgress = { p ->
                    _uiState.update { it.copy(upscaleProgress = p) }
                }
            )
            result.fold(
                onSuccess = { res ->
                    val accel = if (res.usedVulkan) "Vulkan GPU" else "CPU 多核"
                    val sec = String.format(java.util.Locale.US, "%.1fs", res.elapsedMs / 1000f)
                    val telemetry = "$accel · $sec"
                    _uiState.update { old ->
                        old.upscaledBitmap?.recycle()
                        old.copy(
                            upscaledBitmap = res.bitmap,
                            activeUpscaleLabel = "${family.shortName} ${scale.label}",
                            isUpscaling = false,
                            upscaleProgress = 1f,
                            upscaleTelemetry = telemetry,
                            showUpscaleCompare = true,
                            snackbarMessage = "超分完成：${res.bitmap.width}×${res.bitmap.height} ($telemetry)"
                        )
                    }
                },
                onFailure = { err ->
                    val isCancelled = err is kotlinx.coroutines.CancellationException
                    _uiState.update {
                        it.copy(
                            isUpscaling = false,
                            upscaleProgress = 0f,
                            snackbarMessage = if (isCancelled) "已取消超分" else (err.message ?: "超分失败")
                        )
                    }
                }
            )
        }
    }

    fun cancelUpscale() {
        upscaleCancelFlag.set(true)
    }

    fun clearUpscaled() {
        _uiState.update { old ->
            old.upscaledBitmap?.recycle()
            old.copy(
                upscaledBitmap = null,
                activeUpscaleLabel = null,
                upscaleTelemetry = null,
                showUpscaleCompare = false,
                snackbarMessage = "已恢复原始分辨率"
            )
        }
    }

    fun toggleUpscaleCompare() {
        _uiState.update {
            if (it.upscaledBitmap == null) it else it.copy(showUpscaleCompare = !it.showUpscaleCompare)
        }
    }

    fun saveWallpaperToGallery(format: ExportFormat, deviceWidth: Int, deviceHeight: Int) {
        val state = _uiState.value
        val source = state.activeBitmap ?: return
        if (state.isExporting) return

        persistCurrentHistory()

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val rendered = runCatching {
                ImageProcessor.renderFinalWallpaper(
                    source = source,
                    adjustments = state.adjustments,
                    crop = state.crop,
                    deviceWidth = deviceWidth,
                    deviceHeight = deviceHeight
                )
            }
            rendered.fold(
                onSuccess = { outBitmap ->
                    try {
                        val saveRes = ImageIO.saveToGallery(getApplication(), outBitmap, format)
                        saveRes.fold(
                            onSuccess = { path ->
                                _uiState.update {
                                    it.copy(
                                        isExporting = false,
                                        snackbarMessage = "已保存到相册：$path"
                                    )
                                }
                            },
                            onFailure = { err ->
                                _uiState.update {
                                    it.copy(
                                        isExporting = false,
                                        snackbarMessage = "保存失败：${err.message}"
                                    )
                                }
                            }
                        )
                    } finally {
                        outBitmap.recycle()
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            snackbarMessage = "渲染失败：${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun prepareSystemWallpaperIntent(
        deviceWidth: Int,
        deviceHeight: Int,
        onIntentReady: (android.content.Intent) -> Unit
    ) {
        val state = _uiState.value
        val source = state.activeBitmap ?: return
        if (state.isExporting) return

        persistCurrentHistory()

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val rendered = runCatching {
                ImageProcessor.renderFinalWallpaper(
                    source = source,
                    adjustments = state.adjustments,
                    crop = state.crop,
                    deviceWidth = deviceWidth,
                    deviceHeight = deviceHeight
                )
            }
            rendered.fold(
                onSuccess = { outBitmap ->
                    try {
                        val intentRes = ImageIO.createSystemWallpaperIntent(getApplication(), outBitmap)
                        intentRes.fold(
                            onSuccess = { intent ->
                                _uiState.update { it.copy(isExporting = false) }
                                onIntentReady(intent)
                            },
                            onFailure = { err ->
                                _uiState.update {
                                    it.copy(
                                        isExporting = false,
                                        snackbarMessage = "唤起系统壁纸页失败：${err.message}"
                                    )
                                }
                            }
                        )
                    } finally {
                        outBitmap.recycle()
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            snackbarMessage = "渲染失败：${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun applyAsWallpaper(target: WallpaperTarget, deviceWidth: Int, deviceHeight: Int) {
        val state = _uiState.value
        val source = state.activeBitmap ?: return
        if (state.isExporting) return

        persistCurrentHistory()

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val rendered = runCatching {
                ImageProcessor.renderFinalWallpaper(
                    source = source,
                    adjustments = state.adjustments,
                    crop = state.crop,
                    deviceWidth = deviceWidth,
                    deviceHeight = deviceHeight
                )
            }
            rendered.fold(
                onSuccess = { outBitmap ->
                    try {
                        val applyRes = ImageIO.applyWallpaper(getApplication(), outBitmap, target)
                        applyRes.fold(
                            onSuccess = {
                                _uiState.update {
                                    it.copy(
                                        isExporting = false,
                                        snackbarMessage = "已成功设为${target.label}！"
                                    )
                                }
                            },
                            onFailure = { err ->
                                _uiState.update {
                                    it.copy(
                                        isExporting = false,
                                        snackbarMessage = "设置壁纸失败：${err.message}"
                                    )
                                }
                            }
                        )
                    } finally {
                        outBitmap.recycle()
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            snackbarMessage = "渲染失败：${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun closeEditor() {
        upscaleCancelFlag.set(true)
        val old = _uiState.value
        val toRecycle = listOfNotNull(old.upscaledBitmap, old.originalBitmap).distinct()
        persistCurrentHistory(bitmapSnapshot = old.activeBitmap, recycleAfter = toRecycle)
        _uiState.value = EditorUiState()
    }

    override fun onCleared() {
        super.onCleared()
        _uiState.value.upscaledBitmap?.recycle()
        _uiState.value.originalBitmap?.recycle()
    }
}
