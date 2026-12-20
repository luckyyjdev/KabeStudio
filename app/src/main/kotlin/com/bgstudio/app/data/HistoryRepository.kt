package com.bgstudio.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bgstudio.app.domain.AdjustmentParams
import com.bgstudio.app.domain.CropParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private val Context.historyDataStore by preferencesDataStore(name = "bgstudio_history")

@Serializable
data class HistoryEntry(
    val id: String,
    val imagePath: String,
    val thumbPath: String,
    val width: Int,
    val height: Int,
    val updatedAt: Long,
    val adjustments: AdjustmentParams,
    val crop: CropParams,
    val activePresetId: String? = null,
    val styleLabel: String = "原图"
)

class HistoryRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val historyKey = stringPreferencesKey("recent_history_json")
    private val maxEntries = 20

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
                .sortedByDescending { it.updatedAt }
        }
    }

    /**
     * Save a newly imported bitmap into local history storage and return its HistoryEntry ID.
     */
    suspend fun createEntry(
        bitmap: Bitmap,
        adjustments: AdjustmentParams,
        crop: CropParams,
        activePresetId: String?,
        styleLabel: String
    ): String = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val imageFile = File(historyDir, "${id}.jpg")
        val thumbFile = File(historyDir, "${id}_thumb.jpg")

        FileOutputStream(imageFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
        }

        // Render styled thumbnail reflecting current adjustments & crop
        val thumb = com.bgstudio.app.domain.ImageProcessor.renderStyledThumbnail(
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
            imagePath = imageFile.absolutePath,
            thumbPath = thumbFile.absolutePath,
            width = bitmap.width,
            height = bitmap.height,
            updatedAt = System.currentTimeMillis(),
            adjustments = adjustments,
            crop = crop,
            activePresetId = activePresetId,
            styleLabel = styleLabel
        )

        context.historyDataStore.edit { prefs ->
            val existing = prefs[historyKey]?.let {
                runCatching { json.decodeFromString<List<HistoryEntry>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()

            val updated = (listOf(entry) + existing).take(maxEntries)
            val removed = (listOf(entry) + existing).drop(maxEntries)
            removed.forEach { old ->
                File(old.imagePath).delete()
                File(old.thumbPath).delete()
            }
            prefs[historyKey] = json.encodeToString(updated)
        }

        id
    }

    /**
     * Update parameters and styled thumbnail of an existing history entry.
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
                val styledThumb = com.bgstudio.app.domain.ImageProcessor.renderStyledThumbnail(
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
            }.sortedByDescending { it.updatedAt }

            prefs[historyKey] = json.encodeToString(updated)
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
            BitmapFactory.decodeFile(entry.imagePath, opts) ?: error("历史图片文件已丢失")
        }
    }
}
