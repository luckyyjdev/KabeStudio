package com.bgstudio.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bgstudio.app.domain.AdjustmentParams
import com.bgstudio.app.domain.UpscaleMaxCap
import com.bgstudio.app.domain.UpscaleModelFamily
import com.bgstudio.app.domain.UpscaleScale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.userPrefsDataStore by preferencesDataStore(name = "bgstudio_user_prefs")

data class UpscalePreferences(
    val family: UpscaleModelFamily = UpscaleModelFamily.REAL_ESRGAN,
    val scale: UpscaleScale = UpscaleScale.X2,
    val useVulkanGpu: Boolean = true,
    val maxOutputCap: UpscaleMaxCap = UpscaleMaxCap.UNLIMITED
)

class UserPreferencesRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private val keyFamily = stringPreferencesKey("upscale_family")
    private val keyScale = stringPreferencesKey("upscale_scale")
    private val keyVulkan = booleanPreferencesKey("upscale_use_vulkan")
    private val keyMaxCap = stringPreferencesKey("upscale_max_cap")
    private val keyLastExportFormat = stringPreferencesKey("last_export_format")
    private val keyLastAdjustments = stringPreferencesKey("last_used_adjustments_json")

    val upscalePreferences: Flow<UpscalePreferences> = context.userPrefsDataStore.data.map { prefs ->
        UpscalePreferences(
            family = prefs[keyFamily]?.let { name ->
                UpscaleModelFamily.entries.firstOrNull { it.name == name }
            } ?: UpscaleModelFamily.REAL_ESRGAN,
            scale = prefs[keyScale]?.let { name ->
                UpscaleScale.entries.firstOrNull { it.name == name }
            } ?: UpscaleScale.X2,
            useVulkanGpu = prefs[keyVulkan] ?: true,
            maxOutputCap = prefs[keyMaxCap]?.let { name ->
                UpscaleMaxCap.entries.firstOrNull { it.name == name }
            } ?: UpscaleMaxCap.UNLIMITED
        )
    }

    val lastExportFormat: Flow<ExportFormat> = context.userPrefsDataStore.data.map { prefs ->
        prefs[keyLastExportFormat]?.let { name ->
            ExportFormat.entries.firstOrNull { it.name == name }
        } ?: ExportFormat.JPEG
    }

    val lastUsedAdjustments: Flow<AdjustmentParams?> = context.userPrefsDataStore.data.map { prefs ->
        val raw = prefs[keyLastAdjustments] ?: return@map null
        runCatching { json.decodeFromString<AdjustmentParams>(raw) }
            .getOrNull()
            ?.takeUnless { it.isDefault }
    }

    suspend fun setFamily(family: UpscaleModelFamily) {
        context.userPrefsDataStore.edit { it[keyFamily] = family.name }
    }

    suspend fun setScale(scale: UpscaleScale) {
        context.userPrefsDataStore.edit { it[keyScale] = scale.name }
    }

    suspend fun setUseVulkanGpu(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[keyVulkan] = enabled }
    }

    suspend fun setMaxOutputCap(cap: UpscaleMaxCap) {
        context.userPrefsDataStore.edit { it[keyMaxCap] = cap.name }
    }

    suspend fun setLastExportFormat(format: ExportFormat) {
        context.userPrefsDataStore.edit { it[keyLastExportFormat] = format.name }
    }

    suspend fun setLastUsedAdjustments(adjustments: AdjustmentParams) {
        if (adjustments.isDefault) return
        context.userPrefsDataStore.edit {
            it[keyLastAdjustments] = json.encodeToString(adjustments)
        }
    }
}
