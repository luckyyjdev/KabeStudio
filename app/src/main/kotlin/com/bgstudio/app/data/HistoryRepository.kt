package com.bgstudio.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bgstudio.app.domain.AdjustmentParams
import com.bgstudio.app.domain.CropParams
import com.bgstudio.app.domain.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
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
            "壁纸工程 $dateStr"
        }
}

class HistoryRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val historyKey = stringPreferencesKey("recent_history_json")

    private val historyDir: File
        get() = File(context.filesDir, "history").apply { if (!exists()) mkdirs() }

    val historyEntries: Flow<List<HistoryEntry>> = context.historyDataStore.data.map { prefs ->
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

    /**
     * Save a newly imported bitmap as a permanent wallpaper project (no item cap).
     */
    suspend fun createEntry(
        bitmap: Bitmap,
        adjustments: AdjustmentParams,
        crop: CropParams,
        activePresetId: String?,
        styleLabel: String
    ): String = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val defaultName = "壁纸工程 ${SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(now))}"
        val imageFile = File(historyDir, "${id}.jpg")
        val thumbFile = File(historyDir, "${id}_thumb.jpg")

        FileOutputStream(imageFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
        }

        val thumb = ImageProcessor.renderStyledThumbnail(
            source = bitmap,
            adjustments = adjustments,
            crop = crop
        )
        try {
            FileOutputStream(thumbFile).use { out ->
                thumb.compress(Bitmap.CompressFormat.JPEG, 88, out)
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

        context.historyDataStore.edit { prefs ->
            val existing = prefs[historyKey]?.let {
                runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()

            prefs[historyKey] = json.encodeToString(listOf(entry) + existing)
        }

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
                    FileOutputStream(thumbFile).use { out ->
                        styledThumb.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    }
                } finally {
                    styledThumb.recycle()
                }
            }
        }

        context.historyDataStore.edit { prefs ->
            val existing = prefs[historyKey]?.let {
                runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrDefault(emptyList())
            } ?: return@edit

            val updated = existing.map { entry ->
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
            prefs[historyKey] = json.encodeToString(updated)
        }
    }

    suspend fun renameEntry(id: String, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@withContext
        context.historyDataStore.edit { prefs ->
            val existing = prefs[historyKey]?.let {
                runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrDefault(emptyList())
            } ?: return@edit
            val updated = existing.map { entry ->
                if (entry.id == id) entry.copy(name = trimmed) else entry
            }
            prefs[historyKey] = json.encodeToString(updated)
        }
    }

    suspend fun togglePinEntry(id: String) = withContext(Dispatchers.IO) {
        context.historyDataStore.edit { prefs ->
            val existing = prefs[historyKey]?.let {
                runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrDefault(emptyList())
            } ?: return@edit
            val updated = existing.map { entry ->
                if (entry.id == id) entry.copy(isPinned = !entry.isPinned) else entry
            }
            prefs[historyKey] = json.encodeToString(updated)
        }
    }

    suspend fun duplicateEntry(entry: HistoryEntry) = withContext(Dispatchers.IO) {
        val srcImage = File(entry.imagePath)
        if (!srcImage.exists()) return@withContext

        val newId = UUID.randomUUID().toString()
        val dstImage = File(historyDir, "${newId}.jpg")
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

        context.historyDataStore.edit { prefs ->
            val existing = prefs[historyKey]?.let {
                runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[historyKey] = json.encodeToString(listOf(copy) + existing)
        }
    }

    suspend fun deleteEntry(id: String) = withContext(Dispatchers.IO) {
        context.historyDataStore.edit { prefs ->
            val existing = prefs[historyKey]?.let {
                runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrDefault(emptyList())
            } ?: return@edit

            existing.find { it.id == id }?.let { target ->
                File(target.imagePath).delete()
                File(target.thumbPath).delete()
            }
            prefs[historyKey] = json.encodeToString(existing.filterNot { it.id == id })
        }
    }

    suspend fun loadEntryBitmap(entry: HistoryEntry): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            BitmapFactory.decodeFile(entry.imagePath, opts) ?: error("工程图片文件已丢失")
        }
    }
}
