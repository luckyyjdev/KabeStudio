package com.bgstudio.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bgstudio.app.domain.UpscaleMaxCap
import com.bgstudio.app.domain.UpscaleModelFamily
import com.bgstudio.app.domain.UpscaleScale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPrefsDataStore by preferencesDataStore(name = "bgstudio_user_prefs")

data class UpscalePreferences(
    val family: UpscaleModelFamily = UpscaleModelFamily.REAL_ESRGAN,
    val scale: UpscaleScale = UpscaleScale.X2,
    val useVulkanGpu: Boolean = true,
    val maxOutputCap: UpscaleMaxCap = UpscaleMaxCap.CAP_6K
)

class UserPreferencesRepository(private val context: Context) {
    private val keyFamily = stringPreferencesKey("upscale_family")
    private val keyScale = stringPreferencesKey("upscale_scale")
    private val keyVulkan = booleanPreferencesKey("upscale_use_vulkan")
    private val keyMaxCap = stringPreferencesKey("upscale_max_cap")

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
            } ?: UpscaleMaxCap.CAP_6K
        )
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
}
