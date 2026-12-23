package com.bgstudio.app.ui.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bgstudio.app.data.ExportFormat
import com.bgstudio.app.data.HistoryEntry
import com.bgstudio.app.data.HistoryRepository
import com.bgstudio.app.data.ImageIO
import com.bgstudio.app.data.PresetRepository
import com.bgstudio.app.data.UpscalePreferences
import com.bgstudio.app.data.UserPreferencesRepository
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class EditorTab(val label: String) {
    PRESETS("预设"),
    ADJUST("调色"),
    CROP("裁剪"),
    UPSCALE("超分")
}

data class EditorSnapshot(
    val adjustments: AdjustmentParams,
    val crop: CropParams,
    val activePresetId: String?
)

data class EditorUiState(
    val isLoadingImage: Boolean = false,
    val currentHistoryId: String? = null,
    val originalBitmap: Bitmap? = null,
    val originalPreviewBitmap: Bitmap? = null,
    val upscaledBitmap: Bitmap? = null,
    val upscaledPreviewBitmap: Bitmap? = null,
    val activeUpscaleLabel: String? = null,
    val edgeColorPalette: ImageProcessor.EdgeColorPalette = ImageProcessor.EdgeColorPalette(),
    val selectedTab: EditorTab = EditorTab.ADJUST,
    val adjustments: AdjustmentParams = AdjustmentParams(),
    val crop: CropParams = CropParams(),
    val activePresetId: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val previewOverlay: PreviewOverlayMode = PreviewOverlayMode.NONE,
    val selectedUpscaleFamily: UpscaleModelFamily = UpscaleModelFamily.REAL_ESRGAN,
    val selectedUpscaleScale: UpscaleScale = UpscaleScale.X2,
    val useVulkanGpu: Boolean = true,
    val isUpscaling: Boolean = false,
    val upscaleProgress: Float = 0f,
    val upscaleEtaText: String? = null,
    val upscaleTelemetry: String? = null,
    val showUpscaleCompare: Boolean = false,
    val isExporting: Boolean = false,
    val snackbarMessage: String? = null
) {
    val activeBitmap: Bitmap?
        get() = upscaledBitmap ?: originalBitmap

    val activePreviewBitmap: Bitmap?
        get() = upscaledPreviewBitmap ?: originalPreviewBitmap ?: activeBitmap

    val hasUpscaled: Boolean
        get() = upscaledBitmap != null
}

class EditorViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    private val presetRepository = PresetRepository(application)
    private val historyRepository = HistoryRepository(application)
    private val userPrefsRepository = UserPreferencesRepository(application)

    // Survives ViewModel onCleared() so final persistence on exit/background is never aborted mid-write.
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

    val preferredExportFormat: StateFlow<ExportFormat> = userPrefsRepository.lastExportFormat.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExportFormat.JPEG
    )

    val lastUsedAdjustments: StateFlow<AdjustmentParams?> = userPrefsRepository.lastUsedAdjustments.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private var savedUpscalePrefs = UpscalePreferences()
    private var upscaleCancelFlag = AtomicBoolean(false)
    private var upscaleJob: Job? = null
    private var upscalePersistJob: Job? = null
    private var loadJob: Job? = null
    private var autoSaveJob: Job? = null

    private val historyStack = EditorUndoStack<EditorSnapshot>(
        maxSteps = MAX_UNDO_STEPS,
        continuousCoalesceMs = CONTINUOUS_COALESCE_MS
    )
    private var lastPersistedSnapshot: EditorSnapshot? = null

    companion object {
        private const val MAX_UNDO_STEPS = 40
        private const val CONTINUOUS_COALESCE_MS = 450L
        private const val AUTO_SAVE_DEBOUNCE_MS = 1000L
        private const val KEY_OPEN_HISTORY_ID = "open_history_id"
    }

    init {
        viewModelScope.launch {
            val prefs = runCatching { userPrefsRepository.upscalePreferences.first() }
                .getOrDefault(UpscalePreferences())
            savedUpscalePrefs = prefs
            _uiState.update { state ->
                state.copy(
                    selectedUpscaleFamily = prefs.family,
                    selectedUpscaleScale = prefs.scale,
                    useVulkanGpu = prefs.useVulkanGpu
                )
            }

            // Restore previously open project if the process was killed in background while editing
            val savedHistoryId = savedStateHandle.get<String>(KEY_OPEN_HISTORY_ID)
            if (!savedHistoryId.isNullOrBlank() &&
                _uiState.value.originalBitmap == null &&
                !_uiState.value.isLoadingImage
            ) {
                val entry = runCatching { historyRepository.findEntryById(savedHistoryId) }.getOrNull()
                if (entry != null) {
                    loadFromHistory(entry)
                } else {
                    savedStateHandle.remove<String>(KEY_OPEN_HISTORY_ID)
                }
            }
        }
    }

    private fun cancelActiveUpscale() {
        upscaleCancelFlag.set(true)
        upscaleJob?.cancel()
        upscaleJob = null
        upscalePersistJob?.cancel()
        upscalePersistJob = null
    }

    private fun clearUndoHistory() {
        historyStack.clear()
    }

    private fun EditorUiState.toSnapshot(): EditorSnapshot =
        EditorSnapshot(adjustments = adjustments, crop = crop, activePresetId = activePresetId)

    private fun applyDiscreteEdit(transform: (EditorUiState) -> EditorUiState) {
        var changed = false
        _uiState.update { state ->
            val before = state.toSnapshot()
            val next = transform(state)
            if (historyStack.recordDiscrete(before, next.toSnapshot())) {
                changed = true
            }
            next.copy(canUndo = historyStack.canUndo, canRedo = historyStack.canRedo)
        }
        if (changed) scheduleAutoSave()
    }

    private fun applyContinuousEdit(
        source: ContinuousEditSource,
        transform: (EditorUiState) -> EditorUiState
    ) {
        val now = System.currentTimeMillis()
        var changed = false
        _uiState.update { state ->
            val before = state.toSnapshot()
            val next = transform(state)
            if (historyStack.recordContinuous(source, before, next.toSnapshot(), now)) {
                changed = true
            }
            next.copy(canUndo = historyStack.canUndo, canRedo = historyStack.canRedo)
        }
        if (changed) scheduleAutoSave()
    }

    fun undo() {
        if (!historyStack.canUndo) return
        _uiState.update { state ->
            val prev = historyStack.undo(state.toSnapshot()) ?: return@update state
            state.copy(
                adjustments = prev.adjustments,
                crop = prev.crop,
                activePresetId = prev.activePresetId,
                canUndo = historyStack.canUndo,
                canRedo = historyStack.canRedo
            )
        }
        scheduleAutoSave()
    }

    fun redo() {
        if (!historyStack.canRedo) return
        _uiState.update { state ->
            val next = historyStack.redo(state.toSnapshot()) ?: return@update state
            state.copy(
                adjustments = next.adjustments,
                crop = next.crop,
                activePresetId = next.activePresetId,
                canUndo = historyStack.canUndo,
                canRedo = historyStack.canRedo
            )
        }
        scheduleAutoSave()
    }

    private fun freshEditorStateWithPrefs(
        isLoadingImage: Boolean = false,
        currentHistoryId: String? = null,
        originalBitmap: Bitmap? = null,
        originalPreviewBitmap: Bitmap? = null,
        edgeColorPalette: ImageProcessor.EdgeColorPalette = ImageProcessor.EdgeColorPalette(),
        selectedTab: EditorTab = EditorTab.ADJUST,
        adjustments: AdjustmentParams = AdjustmentParams(),
        crop: CropParams = CropParams(),
        activePresetId: String? = null,
        previewOverlay: PreviewOverlayMode = PreviewOverlayMode.NONE
    ): EditorUiState = EditorUiState(
        isLoadingImage = isLoadingImage,
        currentHistoryId = currentHistoryId,
        originalBitmap = originalBitmap,
        originalPreviewBitmap = originalPreviewBitmap,
        edgeColorPalette = edgeColorPalette,
        selectedTab = selectedTab,
        adjustments = adjustments,
        crop = crop,
        activePresetId = activePresetId,
        previewOverlay = previewOverlay,
        selectedUpscaleFamily = savedUpscalePrefs.family,
        selectedUpscaleScale = savedUpscalePrefs.scale,
        useVulkanGpu = savedUpscalePrefs.useVulkanGpu
    )

    fun loadImage(uri: Uri, initialPreset: WallpaperPreset? = null) {
        cancelActiveUpscale()
        autoSaveJob?.cancel()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImage = true, isUpscaling = false, upscaleEtaText = null, snackbarMessage = null) }
            val adj = initialPreset?.adjustments ?: AdjustmentParams()
            val crop = CropParams()
            val styleLabel = initialPreset?.name ?: "原图"
            val result = historyRepository.importFromUri(
                uri = uri,
                adjustments = adj,
                crop = crop,
                activePresetId = initialPreset?.id,
                styleLabel = styleLabel
            )
            result.fold(
                onSuccess = { imported ->
                    val bitmap = imported.bitmap
                    val (edgePalette, previewBitmap) = withContext(Dispatchers.Default) {
                        ImageProcessor.extractEdgeColorPalette(bitmap) to ImageProcessor.createPreviewProxy(bitmap)
                    }
                    clearUndoHistory()
                    lastPersistedSnapshot = EditorSnapshot(adj, crop, initialPreset?.id)
                    savedStateHandle[KEY_OPEN_HISTORY_ID] = imported.id

                    _uiState.value = freshEditorStateWithPrefs(
                        isLoadingImage = false,
                        currentHistoryId = imported.id,
                        originalBitmap = bitmap,
                        originalPreviewBitmap = previewBitmap,
                        edgeColorPalette = edgePalette,
                        selectedTab = if (initialPreset != null) EditorTab.PRESETS else EditorTab.ADJUST,
                        adjustments = adj,
                        crop = crop,
                        activePresetId = initialPreset?.id,
                        previewOverlay = PreviewOverlayMode.HOME_LIGHT_TEXT
                    )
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
        cancelActiveUpscale()
        autoSaveJob?.cancel()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImage = true, isUpscaling = false, upscaleEtaText = null, snackbarMessage = null) }
            val result = historyRepository.loadEntryBitmap(entry)
            result.fold(
                onSuccess = { bitmap ->
                    val restoredUpscaled = historyRepository.loadEntryUpscaledBitmap(entry)?.getOrNull()
                    val (edgePalette, previewBitmap, upscaledPreview) = withContext(Dispatchers.Default) {
                        val edges = ImageProcessor.extractEdgeColorPalette(bitmap)
                        val origPrev = ImageProcessor.createPreviewProxy(bitmap)
                        val upPrev = restoredUpscaled?.let { ImageProcessor.createPreviewProxy(it) }
                        Triple(edges, origPrev, upPrev)
                    }
                    clearUndoHistory()
                    lastPersistedSnapshot = EditorSnapshot(entry.adjustments, entry.crop, entry.activePresetId)
                    savedStateHandle[KEY_OPEN_HISTORY_ID] = entry.id

                    _uiState.value = freshEditorStateWithPrefs(
                        isLoadingImage = false,
                        currentHistoryId = entry.id,
                        originalBitmap = bitmap,
                        originalPreviewBitmap = previewBitmap,
                        edgeColorPalette = edgePalette,
                        selectedTab = EditorTab.ADJUST,
                        adjustments = entry.adjustments,
                        crop = entry.crop,
                        activePresetId = entry.activePresetId,
                        previewOverlay = PreviewOverlayMode.HOME_LIGHT_TEXT
                    ).copy(
                        upscaledBitmap = restoredUpscaled,
                        upscaledPreviewBitmap = upscaledPreview,
                        activeUpscaleLabel = if (restoredUpscaled != null) (entry.upscaleLabel ?: "已超分") else null,
                        upscaleTelemetry = if (restoredUpscaled != null) "已恢复上次超分结果" else null
                    )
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

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DEBOUNCE_MS)
            persistCurrentHistory()
        }
    }

    fun flushAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = null
        persistCurrentHistory()
    }

    private fun persistCurrentHistory(bitmapSnapshot: Bitmap? = _uiState.value.originalBitmap) {
        val state = _uiState.value
        val id = state.currentHistoryId ?: return
        val currentSnapshot = state.toSnapshot()
        if (currentSnapshot == lastPersistedSnapshot) {
            return
        }
        lastPersistedSnapshot = currentSnapshot

        val styleLabel = presets.value.find { it.id == state.activePresetId }?.name
            ?: if (state.adjustments.isDefault) "原图" else "自定义调色"
        persistenceScope.launch {
            historyRepository.updateEntry(
                id = id,
                sourceBitmap = bitmapSnapshot,
                adjustments = state.adjustments,
                crop = state.crop,
                activePresetId = state.activePresetId,
                styleLabel = styleLabel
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

    fun updateAdjustments(transform: (AdjustmentParams) -> AdjustmentParams) {
        applyContinuousEdit(ContinuousEditSource.ADJUST) {
            it.copy(
                adjustments = transform(it.adjustments),
                activePresetId = null
            )
        }
    }

    fun applyPreset(preset: WallpaperPreset) {
        applyDiscreteEdit {
            it.copy(
                adjustments = preset.adjustments,
                activePresetId = preset.id
            )
        }
    }

    fun applyLastUsedAdjustments() {
        val last = lastUsedAdjustments.value ?: return
        applyDiscreteEdit {
            it.copy(
                adjustments = last,
                activePresetId = null,
                snackbarMessage = "已复用上次调色参数"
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
        applyDiscreteEdit {
            it.copy(crop = it.crop.copy(aspectMode = mode, scale = 1f, offsetX = 0f, offsetY = 0f))
        }
    }

    fun setCanvasFillMode(mode: CanvasFillMode) {
        applyDiscreteEdit {
            it.copy(crop = it.crop.copy(fillMode = mode, scale = 1f, offsetX = 0f, offsetY = 0f))
        }
    }

    fun rotate90() {
        applyDiscreteEdit {
            val next = (it.crop.rotationDegrees + 90) % 360
            it.copy(crop = it.crop.copy(rotationDegrees = next, scale = 1f, offsetX = 0f, offsetY = 0f))
        }
    }

    fun toggleFlipHorizontal() {
        applyDiscreteEdit {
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
        applyContinuousEdit(ContinuousEditSource.CROP_GESTURE) { state ->
            val bmp = state.activeBitmap ?: return@applyContinuousEdit state
            val updatedCrop = ImageProcessor.clampCropGesture(
                crop = state.crop,
                imageWidth = bmp.width,
                imageHeight = bmp.height,
                scaleDelta = scaleDelta,
                panXNorm = panXNorm,
                panYNorm = panYNorm,
                canvasAspectRatio = canvasAspectRatio
            )
            state.copy(crop = updatedCrop)
        }
    }

    fun resetCropPosition() {
        applyDiscreteEdit {
            it.copy(
                crop = it.crop.copy(scale = 1f, offsetX = 0f, offsetY = 0f),
                snackbarMessage = "已居中复位"
            )
        }
    }

    fun resetCrop() {
        applyDiscreteEdit { it.copy(crop = CropParams()) }
    }

    fun resetAll() {
        applyDiscreteEdit {
            it.copy(
                adjustments = AdjustmentParams(),
                crop = CropParams(),
                activePresetId = "builtin_original",
                snackbarMessage = "已重置全部调整项"
            )
        }
    }

    fun selectUpscaleFamily(family: UpscaleModelFamily) {
        savedUpscalePrefs = savedUpscalePrefs.copy(family = family)
        _uiState.update { it.copy(selectedUpscaleFamily = family) }
        viewModelScope.launch { userPrefsRepository.setFamily(family) }
    }

    fun selectUpscaleScale(scale: UpscaleScale) {
        savedUpscalePrefs = savedUpscalePrefs.copy(scale = scale)
        _uiState.update { it.copy(selectedUpscaleScale = scale) }
        viewModelScope.launch { userPrefsRepository.setScale(scale) }
    }

    fun setUseVulkanGpu(enabled: Boolean) {
        savedUpscalePrefs = savedUpscalePrefs.copy(useVulkanGpu = enabled)
        _uiState.update { it.copy(useVulkanGpu = enabled) }
        viewModelScope.launch { userPrefsRepository.setUseVulkanGpu(enabled) }
    }

    fun saveUpscaledRawToGallery() {
        val state = _uiState.value
        val upscaled = state.upscaledBitmap ?: return
        if (state.isExporting) return
        val expectedHistoryId = state.currentHistoryId
        val format = preferredExportFormat.value
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val res = ImageIO.saveToGallery(getApplication(), upscaled, format)
            res.fold(
                onSuccess = { path ->
                    _uiState.update { cur ->
                        if (cur.currentHistoryId != expectedHistoryId) {
                            cur.copy(isExporting = false)
                        } else {
                            cur.copy(
                                isExporting = false,
                                snackbarMessage = "已保存超分原画 (${upscaled.width}×${upscaled.height})：$path"
                            )
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update { cur ->
                        if (cur.currentHistoryId != expectedHistoryId) {
                            cur.copy(isExporting = false)
                        } else {
                            cur.copy(
                                isExporting = false,
                                snackbarMessage = "保存失败：${err.message}"
                            )
                        }
                    }
                }
            )
        }
    }

    fun runUpscale(maxOutputSideOverride: Int? = null) {
        val state = _uiState.value
        val source = state.originalBitmap ?: return
        if (state.isUpscaling) return

        val expectedHistoryId = state.currentHistoryId
        val family = state.selectedUpscaleFamily
        val scale = state.selectedUpscaleScale
        val preferVulkan = state.useVulkanGpu
        val maxOutputSide = maxOutputSideOverride
        val currentFlag = AtomicBoolean(false)
        upscaleCancelFlag = currentFlag

        upscalePersistJob?.cancel()
        upscalePersistJob = null
        upscaleJob?.cancel()
        upscaleJob = viewModelScope.launch {
            val progressEpochMs = AtomicLong(System.currentTimeMillis())
            _uiState.update {
                it.copy(
                    // Release previous upscaled bitmap reference before starting a new pass to avoid 3x memory peak
                    upscaledBitmap = null,
                    upscaledPreviewBitmap = null,
                    activeUpscaleLabel = null,
                    upscaleTelemetry = null,
                    showUpscaleCompare = false,
                    isUpscaling = true,
                    upscaleProgress = 0.02f,
                    upscaleEtaText = null,
                    snackbarMessage = null
                )
            }
            val result = AnimeUpscaler.upscale(
                context = getApplication(),
                source = source,
                family = family,
                scale = scale,
                preferVulkan = preferVulkan,
                tileSizeOverride = null,
                maxOutputSide = maxOutputSide,
                cancelFlag = currentFlag,
                onProgress = { p ->
                    val eta = ImageProcessor.formatUpscaleEta(p, System.currentTimeMillis() - progressEpochMs.get())
                    _uiState.update { cur ->
                        if (cur.originalBitmap === source && cur.currentHistoryId == expectedHistoryId && cur.isUpscaling) {
                            cur.copy(upscaleProgress = p, upscaleEtaText = eta)
                        } else {
                            cur
                        }
                    }
                },
                onProgressReset = {
                    progressEpochMs.set(System.currentTimeMillis())
                    _uiState.update { cur ->
                        if (cur.originalBitmap === source && cur.currentHistoryId == expectedHistoryId && cur.isUpscaling) {
                            cur.copy(upscaleProgress = 0.02f, upscaleEtaText = null)
                        } else {
                            cur
                        }
                    }
                }
            )
            result.fold(
                onSuccess = { res ->
                    val current = _uiState.value
                    if (currentFlag.get() ||
                        current.currentHistoryId != expectedHistoryId ||
                        current.originalBitmap !== source
                    ) {
                        // Editor switched images or closed while the last tile finished; discard orphaned bitmap
                        res.bitmap.recycle()
                        return@fold
                    }
                    val previewProxy = withContext(Dispatchers.Default) {
                        ImageProcessor.createPreviewProxy(res.bitmap)
                    }
                    val accel = when {
                        res.usedVulkan -> "Vulkan GPU"
                        preferVulkan -> "CPU 多核（Vulkan 自动回退）"
                        else -> "CPU 多核"
                    }
                    val sec = String.format(java.util.Locale.US, "%.1fs", res.elapsedMs / 1000f)
                    val telemetry = "$accel · $sec"
                    var applied = false
                    _uiState.update { old ->
                        if (currentFlag.get() ||
                            old.currentHistoryId != expectedHistoryId ||
                            old.originalBitmap !== source
                        ) {
                            old
                        } else {
                            applied = true
                            old.copy(
                                upscaledBitmap = res.bitmap,
                                upscaledPreviewBitmap = previewProxy,
                                activeUpscaleLabel = "${family.shortName} ${scale.label}",
                                isUpscaling = false,
                                upscaleProgress = 1f,
                                upscaleEtaText = null,
                                upscaleTelemetry = telemetry,
                                showUpscaleCompare = true,
                                snackbarMessage = "超分完成：${res.bitmap.width}×${res.bitmap.height} ($telemetry)"
                            )
                        }
                    }
                    if (!applied) {
                        if (previewProxy !== res.bitmap) {
                            previewProxy.recycle()
                        }
                        res.bitmap.recycle()
                    } else if (expectedHistoryId != null) {
                        val label = "${family.shortName} ${scale.label}"
                        upscalePersistJob?.cancel()
                        upscalePersistJob = persistenceScope.launch {
                            historyRepository.saveUpscaledResult(
                                id = expectedHistoryId,
                                bitmap = res.bitmap,
                                label = label
                            )
                        }
                    }
                },
                onFailure = { err ->
                    val isCancelled = err is kotlinx.coroutines.CancellationException
                    _uiState.update { cur ->
                        if (cur.currentHistoryId != expectedHistoryId || cur.originalBitmap !== source) {
                            cur
                        } else {
                            cur.copy(
                                isUpscaling = false,
                                upscaleProgress = 0f,
                                upscaleEtaText = null,
                                snackbarMessage = if (isCancelled) "已取消超分" else (err.message ?: "超分失败")
                            )
                        }
                    }
                }
            )
        }
    }

    fun cancelUpscale() {
        cancelActiveUpscale()
        _uiState.update {
            if (it.isUpscaling) {
                it.copy(isUpscaling = false, upscaleProgress = 0f, upscaleEtaText = null, snackbarMessage = "已取消超分")
            } else {
                it
            }
        }
    }

    fun clearUpscaled() {
        val historyId = _uiState.value.currentHistoryId
        val previousPersist = upscalePersistJob
        upscalePersistJob = null
        _uiState.update { old ->
            old.copy(
                upscaledBitmap = null,
                upscaledPreviewBitmap = null,
                activeUpscaleLabel = null,
                upscaleTelemetry = null,
                showUpscaleCompare = false,
                snackbarMessage = "已恢复原始分辨率"
            )
        }
        if (historyId != null) {
            persistenceScope.launch {
                // Cancel & await any in-flight save so a stale save can never resurrect a cleared upscale
                previousPersist?.cancel()
                previousPersist?.join()
                historyRepository.clearUpscaledResult(historyId)
            }
        }
    }

    fun toggleUpscaleCompare() {
        _uiState.update {
            if (it.upscaledBitmap == null) it else it.copy(showUpscaleCompare = !it.showUpscaleCompare)
        }
    }

    private fun <T> renderAndExport(
        deviceWidth: Int,
        deviceHeight: Int,
        exportAction: suspend (Bitmap) -> Result<T>,
        onSuccess: (T) -> Unit,
        failurePrefix: String
    ) {
        val state = _uiState.value
        val source = state.activeBitmap ?: return
        if (state.isExporting) return
        val expectedHistoryId = state.currentHistoryId

        persistCurrentHistory()
        if (!state.adjustments.isDefault) {
            persistenceScope.launch { userPrefsRepository.setLastUsedAdjustments(state.adjustments) }
        }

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
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
            }
            rendered.fold(
                onSuccess = { outBitmap ->
                    try {
                        exportAction(outBitmap).fold(
                            onSuccess = { value ->
                                val sameProject = _uiState.value.currentHistoryId == expectedHistoryId
                                _uiState.update { it.copy(isExporting = false) }
                                if (sameProject) {
                                    onSuccess(value)
                                }
                            },
                            onFailure = { err ->
                                _uiState.update { cur ->
                                    if (cur.currentHistoryId != expectedHistoryId) {
                                        cur.copy(isExporting = false)
                                    } else {
                                        cur.copy(
                                            isExporting = false,
                                            snackbarMessage = "$failurePrefix：${err.message}"
                                        )
                                    }
                                }
                            }
                        )
                    } finally {
                        outBitmap.recycle()
                    }
                },
                onFailure = { err ->
                    _uiState.update { cur ->
                        if (cur.currentHistoryId != expectedHistoryId) {
                            cur.copy(isExporting = false)
                        } else {
                            cur.copy(
                                isExporting = false,
                                snackbarMessage = "渲染失败：${err.message}"
                            )
                        }
                    }
                }
            )
        }
    }

    fun saveWallpaperToGallery(format: ExportFormat, deviceWidth: Int, deviceHeight: Int) {
        viewModelScope.launch { userPrefsRepository.setLastExportFormat(format) }
        renderAndExport(
            deviceWidth = deviceWidth,
            deviceHeight = deviceHeight,
            exportAction = { outBitmap -> ImageIO.saveToGallery(getApplication(), outBitmap, format) },
            onSuccess = { path ->
                _uiState.update { it.copy(snackbarMessage = "已保存到相册：$path") }
            },
            failurePrefix = "保存失败"
        )
    }

    fun prepareSystemWallpaperIntent(
        deviceWidth: Int,
        deviceHeight: Int,
        onIntentReady: (android.content.Intent) -> Unit
    ) {
        renderAndExport(
            deviceWidth = deviceWidth,
            deviceHeight = deviceHeight,
            exportAction = { outBitmap -> ImageIO.createSystemWallpaperIntent(getApplication(), outBitmap) },
            onSuccess = onIntentReady,
            failurePrefix = "唤起系统壁纸页失败"
        )
    }

    fun applyAsWallpaper(target: WallpaperTarget, deviceWidth: Int, deviceHeight: Int) {
        renderAndExport(
            deviceWidth = deviceWidth,
            deviceHeight = deviceHeight,
            exportAction = { outBitmap -> ImageIO.applyWallpaper(getApplication(), outBitmap, target) },
            onSuccess = {
                _uiState.update { it.copy(snackbarMessage = "已成功设为${target.label}！") }
            },
            failurePrefix = "设置壁纸失败"
        )
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun closeEditor() {
        upscaleCancelFlag.set(true)
        upscaleJob?.cancel()
        upscaleJob = null
        autoSaveJob?.cancel()
        autoSaveJob = null
        loadJob?.cancel()
        val old = _uiState.value
        persistCurrentHistory(bitmapSnapshot = old.originalBitmap)
        if (!old.adjustments.isDefault) {
            persistenceScope.launch { userPrefsRepository.setLastUsedAdjustments(old.adjustments) }
        }
        savedStateHandle.remove<String>(KEY_OPEN_HISTORY_ID)
        clearUndoHistory()
        lastPersistedSnapshot = null
        _uiState.value = freshEditorStateWithPrefs()
    }

    override fun onCleared() {
        super.onCleared()
        cancelActiveUpscale()
        autoSaveJob?.cancel()
        loadJob?.cancel()
    }
}
