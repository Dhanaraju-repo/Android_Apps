package com.example.util

import android.content.Context
import com.example.data.SampleData
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class UnicodeFontStudioConfig(
    val selectedStyleName: String = UnicodeFontConverter.FontStyle.NORMAL.name,
    val applyScope: String = "Whole App (Supported English UI)",
    val customSampleText: String = "APPSC Group-2 Success Portal"
)

object UnicodeFontStudioManager {
    private const val SETTING_ID = "unicode_font_studio"
    private const val PREFS_NAME = "user_font_studio_preferences"
    private val gson = Gson()
    private val _config = MutableStateFlow(UnicodeFontStudioConfig())
    val config: StateFlow<UnicodeFontStudioConfig> = _config
    private var adminDefault = UnicodeFontStudioConfig()

    private fun preferenceKey(): String {
        val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
        val tenantId = TenantAuthManager.resolveBindingForAppId(appId).firebaseAuthTenantId
        val uid = FirebaseSyncManager.auth.currentUser?.uid?.trim().orEmpty().ifBlank { "local-user" }
        return "$appId|$tenantId|$uid"
    }

    private fun loadPersonalConfig(context: Context): UnicodeFontStudioConfig? {
        val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(preferenceKey(), null)
        return try {
            if (json.isNullOrBlank()) null else gson.fromJson(json, UnicodeFontStudioConfig::class.java)
        } catch (_: Exception) {
            null
        }
    }

    fun init(context: Context) {
        val appId = FirebaseAdminSettingsStore.appId()
        _config.value = loadPersonalConfig(context) ?: adminDefault
        FirebaseAdminSettingsStore.observe(
            settingId = SETTING_ID,
            type = UnicodeFontStudioConfig::class.java
        ) { value ->
            if (FirebaseAdminSettingsStore.appId() == appId && value is UnicodeFontStudioConfig) {
                adminDefault = value
                _config.value = loadPersonalConfig(context) ?: value
            }
        }
    }

    fun updateConfig(context: Context, newConfig: UnicodeFontStudioConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(preferenceKey(), gson.toJson(newConfig))
            .apply()
        _config.value = newConfig
    }

    fun resetToDefault(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(preferenceKey())
            .apply()
        _config.value = adminDefault
    }

    fun convertIfAllowed(text: String, currentConfig: UnicodeFontStudioConfig): String {
        if (text.isBlank()) return text
        if (currentConfig.selectedStyleName == UnicodeFontConverter.FontStyle.NORMAL.name) return text
        if (!UnicodeFontConverter.shouldApplyDecorativeFont(text)) return text

        val style = try {
            UnicodeFontConverter.FontStyle.valueOf(currentConfig.selectedStyleName)
        } catch (_: IllegalArgumentException) {
            UnicodeFontConverter.FontStyle.NORMAL
        }
        return UnicodeFontConverter.convert(text, style)
    }
}
