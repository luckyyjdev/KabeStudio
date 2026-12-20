package com.bgstudio.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bgstudio.app.domain.AdjustmentParams
import com.bgstudio.app.domain.BuiltInPresets
import com.bgstudio.app.domain.WallpaperPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "bgstudio_prefs")

class PresetRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val customPresetsKey = stringPreferencesKey("custom_presets_json")

    val allPresets: Flow<List<WallpaperPreset>> = context.dataStore.data.map { prefs ->
        val raw = prefs[customPresetsKey]
        val custom = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<WallpaperPreset>>(raw) }.getOrDefault(emptyList())
        }
        BuiltInPresets.all + custom
    }

    suspend fun saveCustomPreset(name: String, adjustments: AdjustmentParams) {
        val trimmed = name.trim().ifEmpty { "自定义预设" }
        val preset = WallpaperPreset(
            id = "custom_${UUID.randomUUID()}",
            name = trimmed,
            description = "自定义方案",
            isBuiltIn = false,
            adjustments = adjustments
        )
        context.dataStore.edit { prefs ->
            val current = prefs[customPresetsKey]?.let {
                runCatching { json.decodeFromString<List<WallpaperPreset>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[customPresetsKey] = json.encodeToString(current + preset)
        }
    }

    suspend fun deleteCustomPreset(id: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[customPresetsKey]?.let {
                runCatching { json.decodeFromString<List<WallpaperPreset>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[customPresetsKey] = json.encodeToString(current.filterNot { it.id == id })
        }
    }
}
