package com.bgstudio.app.ui.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bgstudio.app.data.ExportFormat
import com.bgstudio.app.data.ImageIO
import com.bgstudio.app.data.PresetRepository
import com.bgstudio.app.data.WallpaperTarget
import com.bgstudio.app.domain.AdjustmentParams
import com.bgstudio.app.domain.CanvasFillMode
import com.bgstudio.app.domain.CropAspectMode
import com.bgstudio.app.domain.CropParams
import com.bgstudio.app.domain.ImageProcessor
import com.bgstudio.app.domain.PreviewOverlayMode
import com.bgstudio.app.domain.UpscaleModel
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

enum class EditorTab(val label: String) {
    PRESETS("预设"),
    ADJUST("调色"),
    CROP("裁剪"),
    UPSCALE("超分")
}

data class EditorUiState(
    val isLoadingImage: Boolean = false,
    val originalBitmap: Bitmap? = null,
    val upscaledBitmap: Bitmap? = null,
    val activeUpscaleModel: UpscaleModel? = null,
    val edgeColors: Pair<Int, Int> = android.graphics.Color.BLACK to android.graphics.Color.BLACK,
    val selectedTab: EditorTab = EditorTab.ADJUST,
    val adjustments: AdjustmentParams = AdjustmentParams(),
    val crop: CropParams = CropParams(),
    val activePresetId: String? = null,
    val previewOverlay: PreviewOverlayMode = PreviewOverlayMode.NONE,
    val selectedUpscaleModel: UpscaleModel = UpscaleModel.REAL_ESRGAN_ANIME_2X,
    val isUpscaling: Boolean = false,
    val upscaleProgress: Float = 0f,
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

    val presets: StateFlow<List<WallpaperPreset>> = presetRepository.allPresets.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    fun loadImage(uri: Uri, initialPreset: WallpaperPreset? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImage = true, snackbarMessage = null) }
            val result = ImageIO.loadBitmapFromUri(getApplication(), uri)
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
                            originalBitmap = bitmap,
                            edgeColors = edgeColors,
                            selectedTab = if (initialPreset != null) EditorTab.PRESETS else EditorTab.ADJUST,
                            adjustments = initialPreset?.adjustments ?: AdjustmentParams(),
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

    fun setPreviewOverlay(mode: PreviewOverlayMode) {
        _uiState.update { it.copy(previewOverlay = mode) }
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
            it.copy(crop = it.crop.copy(rotationDegrees = next, offsetX = 0f, offsetY = 0f))
        }
    }

    fun toggleFlipHorizontal() {
        _uiState.update {
            it.copy(crop = it.crop.copy(flipHorizontal = !it.crop.flipHorizontal))
        }
    }

    fun updateCropGesture(scaleDelta: Float, panXNorm: Float, panYNorm: Float) {
        _uiState.update { state ->
            val newScale = (state.crop.scale * scaleDelta).coerceIn(0.6f, 5f)
            val limit = maxOf(0.5f, (newScale - 1f) * 0.75f + 0.35f)
            val newX = (state.crop.offsetX + panXNorm).coerceIn(-limit, limit)
            val newY = (state.crop.offsetY + panYNorm).coerceIn(-limit, limit)
            state.copy(
                crop = state.crop.copy(scale = newScale, offsetX = newX, offsetY = newY)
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

    fun selectUpscaleModel(model: UpscaleModel) {
        _uiState.update { it.copy(selectedUpscaleModel = model) }
    }

    fun runUpscale() {
        val state = _uiState.value
        val source = state.originalBitmap ?: return
        if (state.isUpscaling) return

        val model = state.selectedUpscaleModel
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
                model = model,
                onProgress = { p ->
                    _uiState.update { it.copy(upscaleProgress = p) }
                }
            )
            result.fold(
                onSuccess = { upscaled ->
                    _uiState.update { old ->
                        old.upscaledBitmap?.recycle()
                        old.copy(
                            upscaledBitmap = upscaled,
                            activeUpscaleModel = model,
                            isUpscaling = false,
                            upscaleProgress = 1f,
                            showUpscaleCompare = true,
                            snackbarMessage = "超分完成：${upscaled.width} × ${upscaled.height}"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isUpscaling = false,
                            upscaleProgress = 0f,
                            snackbarMessage = err.message ?: "超分失败"
                        )
                    }
                }
            )
        }
    }

    fun clearUpscaled() {
        _uiState.update { old ->
            old.upscaledBitmap?.recycle()
            old.copy(
                upscaledBitmap = null,
                activeUpscaleModel = null,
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

    fun applyAsWallpaper(target: WallpaperTarget, deviceWidth: Int, deviceHeight: Int) {
        val state = _uiState.value
        val source = state.activeBitmap ?: return
        if (state.isExporting) return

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
        _uiState.update { old ->
            old.upscaledBitmap?.recycle()
            old.originalBitmap?.recycle()
            EditorUiState()
        }
    }

    override fun onCleared() {
        super.onCleared()
        _uiState.value.upscaledBitmap?.recycle()
        _uiState.value.originalBitmap?.recycle()
    }
}
