package com.example.ui.theme

import android.content.Context
import com.example.util.FirebaseAdminSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class LuxuryFontConfig(
    val fontFamily: String = "Poppins",
    val fontSizeSp: Float = 18f,
    val fontWeight: String = "Regular",
    val fontStyle: String = "Normal",
    val textColor: String = "#292524",
    val backgroundColor: String = "#FFF1E6",
    val letterSpacing: Float = 0.5f,
    val lineSpacing: Float = 1.2f,
    val applyScope: String = "Whole App"
)

object LuxuryFontStudioManager {
    private const val SETTING_ID = "luxury_font_studio"
    private val _fontConfig = MutableStateFlow(LuxuryFontConfig())
    val fontConfig: StateFlow<LuxuryFontConfig> = _fontConfig

    @Suppress("UNUSED_PARAMETER")
    fun init(context: Context) {
        val appId = FirebaseAdminSettingsStore.appId()
        FirebaseAdminSettingsStore.observe(
            settingId = SETTING_ID,
            type = LuxuryFontConfig::class.java
        ) { value ->
            if (FirebaseAdminSettingsStore.appId() == appId && value is LuxuryFontConfig) {
                _fontConfig.value = value
            }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun updateConfig(context: Context, newConfig: LuxuryFontConfig) {
        val appId = FirebaseAdminSettingsStore.appId()
        FirebaseAdminSettingsStore.save(SETTING_ID, newConfig) {
            if (FirebaseAdminSettingsStore.appId() == appId) _fontConfig.value = newConfig
        }
    }

    fun resetConfig(context: Context) {
        updateConfig(context, LuxuryFontConfig())
    }
}
