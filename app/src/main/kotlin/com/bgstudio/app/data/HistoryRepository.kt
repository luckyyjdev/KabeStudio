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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    val styleLabel: String = "原图"
) {
    val displayName: String
        get() = name.ifBlank {
            val dateStr = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(updatedAt))
            "壁纸项目 $dateStr"
        }
}

data class ImportedHistoryProject(
    val id: String,
    val bitmap: Bitmap
)

class HistoryRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val historyKey = stringPreferencesKey("recent_history_json")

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
            val defaultName = "壁纸项目 ${SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(now))}"
            val origFile = File(historyDir, "${id}.orig")
            val thumbFile = File(historyDir, "${id}_thumb.jpg")

            ImageIO.copyUriToFile(context, uri, origFile).getOrThrow()
            val bitmap = ImageIO.loadBitmapFromFile(origFile).getOrElse { err ->
                origFile.delete()
                throw err
            }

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
            mutateEntries { existing -> listOf(entry) + existing }
            ImportedHistoryProject(id = id, bitmap = bitmap)
        }
    }

    /**
     * Save a newly imported image as a permanent lossless wallpaper project.
     */
    suspend fun createEntry(
        bitmap: Bitmap,
        adjustments: AdjustmentParams,
        crop: CropParams,
        activePresetId: String?,
        styleLabel: String,
        sourceUri: Uri? = null
    ): String = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val defaultName = "壁纸项目 ${SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(now))}"

        // Prefer copying original raw bytes losslessly; fall back to lossless PNG encoding
        val copiedOrig = sourceUri?.let { uri ->
            val origFile = File(historyDir, "${id}.orig")
            ImageIO.copyUriToFile(context, uri, origFile).getOrNull()
        }
        val imageFile = copiedOrig ?: File(historyDir, "${id}.png").also { pngFile ->
            val ok = FileOutputStream(pngFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (!ok) {
                pngFile.delete()
                error("无法保存项目原图")
            }
        }

        val thumbFile = File(historyDir, "${id}_thumb.jpg")
        val thumb = ImageProcessor.renderStyledThumbnail(
            source = bitmap,
            adjustments = adjustments,
            crop = crop
        )
        try {
            val ok = FileOutputStream(thumbFile).use { out ->
                thumb.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            if (!ok) {
                thumbFile.delete()
            }
        } finally {
            thumb.recycle()
        }

        val entry = HistoryEntry(
            id = id,
            name = defaultName,
            isPinned = false,
            imagePath = imageFile.absolutePath,
            thumbPath = thumbFile.absolutePath,
            width = bitmap.width,
            height = bitmap.height,
            updatedAt = now,
            adjustments = adjustments,
            crop = crop,
            activePresetId = activePresetId,
            styleLabel = styleLabel
        )

        mutateEntries { existing -> listOf(entry) + existing }
        id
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

        mutateEntries { existing ->
            existing.map { entry ->
                if (entry.id == id) {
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
    }

    suspend fun renameEntry(id: String, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@withContext
        mutateEntries { existing ->
            existing.map { entry ->
                if (entry.id == id) entry.copy(name = trimmed) else entry
            }
        }
    }

    suspend fun togglePinEntry(id: String) = withContext(Dispatchers.IO) {
        mutateEntries { existing ->
            existing.map { entry ->
                if (entry.id == id) entry.copy(isPinned = !entry.isPinned) else entry
            }
        }
    }

    suspend fun duplicateEntry(entry: HistoryEntry) = withContext(Dispatchers.IO) {
        val srcImage = File(entry.imagePath)
        if (!srcImage.exists()) return@withContext

        val newId = UUID.randomUUID().toString()
        val ext = srcImage.extension.ifBlank { "png" }
        val dstImage = File(historyDir, "${newId}.$ext")
        val dstThumb = File(historyDir, "${newId}_thumb.jpg")
        srcImage.copyTo(dstImage, overwrite = true)

        val srcThumb = File(entry.thumbPath)
        if (srcThumb.exists()) {
            srcThumb.copyTo(dstThumb, overwrite = true)
        }

        val copy = entry.copy(
            id = newId,
            name = "${entry.displayName} (副本)",
            isPinned = false,
            imagePath = dstImage.absolutePath,
            thumbPath = dstThumb.absolutePath,
            updatedAt = System.currentTimeMillis()
        )

        mutateEntries { existing -> listOf(copy) + existing }
    }

    suspend fun deleteEntry(id: String) = withContext(Dispatchers.IO) {
        var removed: HistoryEntry? = null
        mutateEntries { existing ->
            removed = existing.find { it.id == id }
            existing.filterNot { it.id == id }
        }
        // Delete files only after DataStore transaction succeeds
        removed?.let { target ->
            File(target.imagePath).delete()
            File(target.thumbPath).delete()
        }
    }

    suspend fun loadEntryBitmap(entry: HistoryEntry): Result<Bitmap> =
        ImageIO.loadBitmapFromFile(File(entry.imagePath))
}
