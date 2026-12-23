package com.bgstudio.app.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bgstudio.app.domain.AdjustmentParams
import com.bgstudio.app.domain.CropParams
import com.bgstudio.app.domain.ImageProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private val Context.historyDataStore by preferencesDataStore(name = "bgstudio_history")

@Serializable
data class HistoryEntry(
    val id: String,
    val name: String = "",
    val isPinned: Boolean = false,
    val imagePath: String,
    val thumbPath: String,
    val width: Int,
    val height: Int,
    val updatedAt: Long,
    val adjustments: AdjustmentParams,
    val crop: CropParams,
    val activePresetId: String? = null,
    val styleLabel: String = "原图",
    val upscaledImagePath: String? = null,
    val upscaleLabel: String? = null,
    val upscaledWidth: Int = 0,
    val upscaledHeight: Int = 0
) {
    val isUpscaled: Boolean
        get() = !upscaledImagePath.isNullOrBlank()

    val displayName: String
        get() = name.ifBlank {
            "壁纸项目 ${formatTimestamp(updatedAt)}"
        }

    companion object {
        private val DISPLAY_TIME_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("MM/dd HH:mm")

        fun formatTimestamp(epochMillis: Long): String =
            Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .format(DISPLAY_TIME_FORMATTER)
    }
}

data class ImportedHistoryProject(
    val id: String,
    val bitmap: Bitmap
)

class HistoryRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val historyKey = stringPreferencesKey("recent_history_json")
    private val entryMutationMutex = Mutex()

    private val historyDir: File
        get() = File(context.filesDir, "history").apply { if (!exists()) mkdirs() }

    val historyEntries: Flow<List<HistoryEntry>> = context.historyDataStore.data
        .map { prefs ->
            val raw = prefs[historyKey]
            if (raw.isNullOrBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<HistoryEntry>>(raw) }
                    .getOrDefault(emptyList())
                    .filter { File(it.imagePath).exists() }
                    .map { entry ->
                        val upPath = entry.upscaledImagePath
                        if (!upPath.isNullOrBlank() && !File(upPath).exists()) {
                            entry.copy(
                                upscaledImagePath = null,
                                upscaleLabel = null,
                                upscaledWidth = 0,
                                upscaledHeight = 0
                            )
                        } else {
                            entry
                        }
                    }
                    .sortedWith(
                        compareByDescending<HistoryEntry> { it.isPinned }
                            .thenByDescending { it.updatedAt }
                    )
            }
        }
        .flowOn(Dispatchers.IO)

    private suspend fun mutateEntries(
        transform: (List<HistoryEntry>) -> List<HistoryEntry>
    ) {
        context.historyDataStore.edit { prefs ->
            val existing = prefs[historyKey]?.let {
                runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[historyKey] = json.encodeToString(transform(existing))
        }
    }

    /**
     * Single-pass import: copies the URI stream once directly to history/{id}.orig,
     * decodes the bitmap from that file, generates the styled thumbnail, and persists the entry.
     * Avoids reading one-shot / MIUI content URIs twice.
     */
    suspend fun importFromUri(
        uri: Uri,
        adjustments: AdjustmentParams,
        crop: CropParams,
        activePresetId: String?,
        styleLabel: String
    ): Result<ImportedHistoryProject> = withContext(Dispatchers.IO) {
        runCatching {
            val id = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val defaultName = "壁纸项目 ${HistoryEntry.formatTimestamp(now)}"
            val origFile = File(historyDir, "${id}.orig")
            val thumbFile = File(historyDir, "${id}_thumb.jpg")

            try {
                ImageIO.copyUriToFile(context, uri, origFile).getOrThrow()
                val bitmap = ImageIO.loadBitmapFromFile(origFile).getOrThrow()

                val thumb = ImageProcessor.renderStyledThumbnail(
                    source = bitmap,
                    adjustments = adjustments,
                    crop = crop
                )
                try {
                    val ok = FileOutputStream(thumbFile).use { out ->
                        thumb.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    }
                    if (!ok) thumbFile.delete()
                } finally {
                    thumb.recycle()
                }

                val entry = HistoryEntry(
                    id = id,
                    name = defaultName,
                    isPinned = false,
                    imagePath = origFile.absolutePath,
                    thumbPath = thumbFile.absolutePath,
                    width = bitmap.width,
                    height = bitmap.height,
                    updatedAt = now,
                    adjustments = adjustments,
                    crop = crop,
                    activePresetId = activePresetId,
                    styleLabel = styleLabel
                )
                entryMutationMutex.withLock {
                    mutateEntries { existing -> listOf(entry) + existing }
                }
                ImportedHistoryProject(id = id, bitmap = bitmap)
            } catch (t: Throwable) {
                origFile.delete()
                thumbFile.delete()
                throw t
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }
    }

    /**
     * Update parameters and styled thumbnail of an existing wallpaper project.
     */
    suspend fun updateEntry(
        id: String,
        sourceBitmap: Bitmap?,
        adjustments: AdjustmentParams,
        crop: CropParams,
        activePresetId: String?,
        styleLabel: String
    ) = withContext(Dispatchers.IO) {
        entryMutationMutex.withLock {
            var updated = false
            mutateEntries { existing ->
                existing.map { entry ->
                    if (entry.id == id) {
                        updated = true
                        entry.copy(
                            updatedAt = System.currentTimeMillis(),
                            adjustments = adjustments,
                            crop = crop,
                            activePresetId = activePresetId,
                            styleLabel = styleLabel
                        )
                    } else {
                        entry
                    }
                }
            }
            if (!updated) return@withLock

            val thumbFile = File(historyDir, "${id}_thumb.jpg")
            if (sourceBitmap != null && !sourceBitmap.isRecycled) {
                runCatching {
                    val styledThumb = ImageProcessor.renderStyledThumbnail(
                        source = sourceBitmap,
                        adjustments = adjustments,
                        crop = crop
                    )
                    try {
                        val ok = FileOutputStream(thumbFile).use { out ->
                            styledThumb.compress(Bitmap.CompressFormat.JPEG, 88, out)
                        }
                        if (!ok) thumbFile.delete()
                    } finally {
                        styledThumb.recycle()
                    }
                }
            }
        }
    }

    suspend fun findEntryById(id: String): HistoryEntry? = withContext(Dispatchers.IO) {
        historyEntries.first().firstOrNull { it.id == id }
    }

    suspend fun renameEntry(id: String, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@withContext
        entryMutationMutex.withLock {
            mutateEntries { existing ->
                existing.map { entry ->
                    if (entry.id == id) entry.copy(name = trimmed) else entry
                }
            }
        }
    }

    suspend fun togglePinEntry(id: String) = withContext(Dispatchers.IO) {
        entryMutationMutex.withLock {
            mutateEntries { existing ->
                existing.map { entry ->
                    if (entry.id == id) entry.copy(isPinned = !entry.isPinned) else entry
                }
            }
        }
    }

    suspend fun saveUpscaledResult(
        id: String,
        bitmap: Bitmap,
        label: String
    ) = withContext(Dispatchers.IO) {
        entryMutationMutex.withLock {
            if (bitmap.isRecycled) return@withLock
            val tmpFile = File(historyDir, "${id}_upscaled.jpg.tmp")
            val targetFile = File(historyDir, "${id}_upscaled.jpg")
            var exists = false
            mutateEntries { existing ->
                exists = existing.any { it.id == id }
                existing
            }
            if (!exists) return@withLock

            val saved = runCatching {
                val ok = FileOutputStream(tmpFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 98, out)
                }
                if (!ok) {
                    tmpFile.delete()
                    false
                } else {
                    tmpFile.renameTo(targetFile) || (targetFile.delete() && tmpFile.renameTo(targetFile))
                }
            }.getOrDefault(false)
            if (!saved) {
                tmpFile.delete()
                return@withLock
            }

            mutateEntries { existing ->
                existing.map { entry ->
                    if (entry.id == id) {
                        entry.copy(
                            updatedAt = System.currentTimeMillis(),
                            upscaledImagePath = targetFile.absolutePath,
                            upscaleLabel = label,
                            upscaledWidth = bitmap.width,
                            upscaledHeight = bitmap.height
                        )
                    } else {
                        entry
                    }
                }
            }
        }
    }

    suspend fun clearUpscaledResult(id: String) = withContext(Dispatchers.IO) {
        entryMutationMutex.withLock {
            var oldPath: String? = null
            mutateEntries { existing ->
                existing.map { entry ->
                    if (entry.id == id) {
                        oldPath = entry.upscaledImagePath
                        entry.copy(
                            upscaledImagePath = null,
                            upscaleLabel = null,
                            upscaledWidth = 0,
                            upscaledHeight = 0
                        )
                    } else {
                        entry
                    }
                }
            }
            oldPath?.let { File(it).delete() }
            File(historyDir, "${id}_upscaled.jpg").delete()
        }
    }

    suspend fun duplicateEntry(entry: HistoryEntry) = withContext(Dispatchers.IO) {
        entryMutationMutex.withLock {
            val srcImage = File(entry.imagePath)
            if (!srcImage.exists()) return@withLock

            val newId = UUID.randomUUID().toString()
            val ext = srcImage.extension.ifBlank { "png" }
            val dstImage = File(historyDir, "${newId}.$ext")
            val dstThumb = File(historyDir, "${newId}_thumb.jpg")
            var dstUpFile: File? = null
            try {
                srcImage.copyTo(dstImage, overwrite = true)

                val srcThumb = File(entry.thumbPath)
                if (srcThumb.exists()) {
                    srcThumb.copyTo(dstThumb, overwrite = true)
                }

                var dstUpscaledPath: String? = null
                val srcUpscaled = entry.upscaledImagePath?.let { File(it) }
                if (srcUpscaled != null && srcUpscaled.exists()) {
                    val dstUp = File(historyDir, "${newId}_upscaled.jpg")
                    dstUpFile = dstUp
                    srcUpscaled.copyTo(dstUp, overwrite = true)
                    dstUpscaledPath = dstUp.absolutePath
                }

                val copy = entry.copy(
                    id = newId,
                    name = "${entry.displayName} (副本)",
                    isPinned = false,
                    imagePath = dstImage.absolutePath,
                    thumbPath = dstThumb.absolutePath,
                    upscaledImagePath = dstUpscaledPath,
                    upscaleLabel = if (dstUpscaledPath != null) entry.upscaleLabel else null,
                    upscaledWidth = if (dstUpscaledPath != null) entry.upscaledWidth else 0,
                    upscaledHeight = if (dstUpscaledPath != null) entry.upscaledHeight else 0,
                    updatedAt = System.currentTimeMillis()
                )

                mutateEntries { existing -> listOf(copy) + existing }
            } catch (t: Throwable) {
                dstImage.delete()
                dstThumb.delete()
                dstUpFile?.delete()
                throw t
            }
        }
    }

    suspend fun deleteEntry(id: String) = withContext(Dispatchers.IO) {
        entryMutationMutex.withLock {
            var removed: HistoryEntry? = null
            mutateEntries { existing ->
                removed = existing.find { it.id == id }
                existing.filterNot { it.id == id }
            }
            // Delete files only after DataStore transaction succeeds
            removed?.let { target ->
                File(target.imagePath).delete()
                File(target.thumbPath).delete()
                target.upscaledImagePath?.let { File(it).delete() }
            }
        }
    }

    suspend fun loadEntryBitmap(entry: HistoryEntry): Result<Bitmap> =
        ImageIO.loadBitmapFromFile(File(entry.imagePath))

    suspend fun loadEntryUpscaledBitmap(entry: HistoryEntry): Result<Bitmap>? {
        val path = entry.upscaledImagePath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        // Preserve full upscaled resolution without 3840px downsampling
        return ImageIO.loadBitmapFromFile(file, maxDimension = 16384)
    }
}
