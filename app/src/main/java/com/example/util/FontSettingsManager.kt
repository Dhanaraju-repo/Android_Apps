package com.example.util

import android.content.Context
import com.example.model.AdvancedFontSettings
import java.util.concurrent.ConcurrentHashMap

object FontSettingsManager {
    private const val SETTING_ID = "advanced_font_settings"
    private val settingsByApp = ConcurrentHashMap<String, AdvancedFontSettings>()

    fun getSettings(context: Context): AdvancedFontSettings {
        val appId = FirebaseAdminSettingsStore.appId()
        FirebaseAdminSettingsStore.observe(
            settingId = SETTING_ID,
            type = AdvancedFontSettings::class.java
        ) { value ->
            if (FirebaseAdminSettingsStore.appId() == appId && value is AdvancedFontSettings) {
                settingsByApp[appId] = value.copy(
                    practiceAppearance = PracticeAppearanceManager.getSettings(context)
                )
            }
        }

        return (settingsByApp[appId] ?: AdvancedFontSettings()).copy(
            practiceAppearance = PracticeAppearanceManager.getSettings(context)
        )
    }

    @Suppress("UNUSED_PARAMETER")
    fun saveSettings(context: Context, settings: AdvancedFontSettings) {
        val appId = FirebaseAdminSettingsStore.appId()
        FirebaseAdminSettingsStore.save(SETTING_ID, settings) {
            if (FirebaseAdminSettingsStore.appId() == appId) {
                settingsByApp[appId] = settings
            }
        }
    }

    fun resetGlobalSettings(context: Context) {
        saveSettings(
            context,
            AdvancedFontSettings(
                practiceAppearance = PracticeAppearanceManager.getSettings(context)
            )
        )
    }
}
