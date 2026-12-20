package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.example.model.PracticeAppearanceSettings
import com.example.model.PracticeSectionAppearance
import com.example.model.PracticeSectionType
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

object PracticeAppearanceManager {
    private const val PREF_NAME = "practice_appearance_settings"
    private const val MOCK_TEST_PREF_NAME = "mock_test_appearance_settings"
    
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    private fun getMockTestPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(MOCK_TEST_PREF_NAME, Context.MODE_PRIVATE)
    }

    fun getMockTestDefaultSettings(): PracticeAppearanceSettings {
        return PracticeAppearanceSettings(
            presetName = "MockTestDefault",
            screenBackgroundColor = "#F8FAFC",
            questionCard = PracticeSectionAppearance(
                backgroundColor = "#FFFDF8",
                textColor = "#0F172A",
                fontFamily = "Poppins",
                fontSize = 16,
                borderColor = "#E2E8F0",
                borderWidth = 1,
                cornerRadius = 20
            ),
            options = PracticeSectionAppearance(
                backgroundColor = "#F0F9FF",
                textColor = "#1E293B",
                fontFamily = "Poppins",
                fontSize = 15,
                borderColor = "#BAE6FD",
                borderWidth = 1,
                cornerRadius = 16
            ),
            explanation = PracticeSectionAppearance(
                backgroundColor = "#F5F3FF",
                textColor = "#4C1D95",
                fontFamily = "Poppins",
                fontSize = 14,
                borderColor = "#EDE9FE",
                borderWidth = 1,
                cornerRadius = 16
            )
        )
    }

    fun hasCustomMockTestSettings(context: Context): Boolean {
        val prefs = getMockTestPrefs(context)
        return prefs.contains("has_custom_settings") && prefs.getBoolean("has_custom_settings", false)
    }

    fun getMockTestSettings(context: Context): PracticeAppearanceSettings {
        val prefs = getMockTestPrefs(context)
        val defaultSettings = getMockTestDefaultSettings()
        if (!hasCustomMockTestSettings(context)) {
            return defaultSettings
        }
        return PracticeAppearanceSettings(
            presetName = prefs.getString("preset_name", defaultSettings.presetName) ?: defaultSettings.presetName,
            screenBackgroundColor = prefs.getString("screen_bg_hex", defaultSettings.screenBackgroundColor) ?: defaultSettings.screenBackgroundColor,
            questionCard = PracticeSectionAppearance(
                backgroundColor = prefs.getString("q_bg_hex", defaultSettings.questionCard.backgroundColor) ?: defaultSettings.questionCard.backgroundColor,
                textColor = prefs.getString("q_text_hex", defaultSettings.questionCard.textColor) ?: defaultSettings.questionCard.textColor,
                fontFamily = prefs.getString("q_font", defaultSettings.questionCard.fontFamily) ?: defaultSettings.questionCard.fontFamily,
                fontSize = prefs.getInt("q_size", defaultSettings.questionCard.fontSize),
                borderColor = prefs.getString("q_border_hex", defaultSettings.questionCard.borderColor) ?: defaultSettings.questionCard.borderColor,
                borderWidth = prefs.getInt("q_border_width", defaultSettings.questionCard.borderWidth),
                cornerRadius = prefs.getInt("q_corner_radius", defaultSettings.questionCard.cornerRadius)
            ),
            options = PracticeSectionAppearance(
                backgroundColor = prefs.getString("o_bg_hex", defaultSettings.options.backgroundColor) ?: defaultSettings.options.backgroundColor,
                textColor = prefs.getString("o_text_hex", defaultSettings.options.textColor) ?: defaultSettings.options.textColor,
                fontFamily = prefs.getString("o_font", defaultSettings.options.fontFamily) ?: defaultSettings.options.fontFamily,
                fontSize = prefs.getInt("o_size", defaultSettings.options.fontSize),
                borderColor = prefs.getString("o_border_hex", defaultSettings.options.borderColor) ?: defaultSettings.options.borderColor,
                borderWidth = prefs.getInt("o_border_width", defaultSettings.options.borderWidth),
                cornerRadius = prefs.getInt("o_corner_radius", defaultSettings.options.cornerRadius)
            ),
            explanation = PracticeSectionAppearance(
                backgroundColor = prefs.getString("e_bg_hex", defaultSettings.explanation.backgroundColor) ?: defaultSettings.explanation.backgroundColor,
                textColor = prefs.getString("e_text_hex", defaultSettings.explanation.textColor) ?: defaultSettings.explanation.textColor,
                fontFamily = prefs.getString("e_font", defaultSettings.explanation.fontFamily) ?: defaultSettings.explanation.fontFamily,
                fontSize = prefs.getInt("e_size", defaultSettings.explanation.fontSize),
                borderColor = prefs.getString("e_border_hex", defaultSettings.explanation.borderColor) ?: defaultSettings.explanation.borderColor,
                borderWidth = prefs.getInt("e_border_width", defaultSettings.explanation.borderWidth),
                cornerRadius = prefs.getInt("e_corner_radius", defaultSettings.explanation.cornerRadius)
            ),
            lastUpdated = prefs.getLong("updated_at", System.currentTimeMillis())
        )
    }

    fun saveMockTestSettings(context: Context, settings: PracticeAppearanceSettings) {
        val prefs = getMockTestPrefs(context)
        prefs.edit().apply {
            putBoolean("has_custom_settings", true)
            putString("preset_name", settings.presetName)
            putString("screen_bg_hex", settings.screenBackgroundColor)
            putString("q_bg_hex", settings.questionCard.backgroundColor)
            putString("q_text_hex", settings.questionCard.textColor)
            putString("q_font", settings.questionCard.fontFamily)
            putInt("q_size", settings.questionCard.fontSize)
            putString("q_border_hex", settings.questionCard.borderColor)
            putInt("q_border_width", settings.questionCard.borderWidth)
            putInt("q_corner_radius", settings.questionCard.cornerRadius)
            
            putString("o_bg_hex", settings.options.backgroundColor)
            putString("o_text_hex", settings.options.textColor)
            putString("o_font", settings.options.fontFamily)
            putInt("o_size", settings.options.fontSize)
            putString("o_border_hex", settings.options.borderColor)
            putInt("o_border_width", settings.options.borderWidth)
            putInt("o_corner_radius", settings.options.cornerRadius)
            
            putString("e_bg_hex", settings.explanation.backgroundColor)
            putString("e_text_hex", settings.explanation.textColor)
            putString("e_font", settings.explanation.fontFamily)
            putInt("e_size", settings.explanation.fontSize)
            putString("e_border_hex", settings.explanation.borderColor)
            putInt("e_border_width", settings.explanation.borderWidth)
            putInt("e_corner_radius", settings.explanation.cornerRadius)
            
            putLong("updated_at", System.currentTimeMillis())
            apply()
        }
        sectionSettingsState[PracticeSectionType.MOCK_TESTS] = settings
        appearanceVersionState.intValue++
    }

    fun resetMockTestDefault(context: Context) {
        getMockTestPrefs(context).edit().clear().apply()
        sectionSettingsState.remove(PracticeSectionType.MOCK_TESTS)
        appearanceVersionState.intValue++
    }

    private fun getSectionPrefs(context: Context, section: PracticeSectionType): SharedPreferences {
        return context.getSharedPreferences("practice_appearance_${section.name.lowercase()}", Context.MODE_PRIVATE)
    }

    fun getDefaultSettingsForSection(section: PracticeSectionType): PracticeAppearanceSettings {
        return when (section) {
            PracticeSectionType.CURRENT_AFFAIRS -> PracticeAppearanceSettings(
                presetName = "Royal",
                screenBackgroundColor = "#F5F3FF",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#EDE9FE",
                    textColor = "#4C1D95",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#C4B5FD",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#FFFFFF",
                    textColor = "#0F172A",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#A78BFA",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#EEF2FF",
                    textColor = "#1E1B4B",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#C7D2FE",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                currentAffairsEffect = "Confetti Pop"
            )
            PracticeSectionType.MOCK_TESTS -> PracticeAppearanceSettings(
                presetName = "Ocean",
                screenBackgroundColor = "#F0F9FF",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#E0F2FE",
                    textColor = "#0C4A6E",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#7DD3FC",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#FFFFFF",
                    textColor = "#0F172A",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#BAE6FD",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#CCFBF1",
                    textColor = "#0F766E",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#5EEAD4",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                subtopicsEffect = "Confetti Pop"
            )
            PracticeSectionType.BOOKMARKS -> PracticeAppearanceSettings(
                presetName = "Forest",
                screenBackgroundColor = "#F0FDF4",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#DCFCE7",
                    textColor = "#14532D",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#86EFAC",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#FFFFFF",
                    textColor = "#0F172A",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#BBF7D0",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#CCFBF1",
                    textColor = "#0D9488",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#99F6E4",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                offlineEffect = "Confetti Pop"
            )
            PracticeSectionType.SETS_SUBTOPICS -> PracticeAppearanceSettings(
                presetName = "Classic",
                screenBackgroundColor = "#FFF7ED",
                questionCard = PracticeSectionAppearance(
                    backgroundColor = "#FDE68A",
                    textColor = "#0F172A",
                    fontFamily = "Poppins",
                    fontSize = 16,
                    borderColor = "#FDE68A",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                options = PracticeSectionAppearance(
                    backgroundColor = "#FFFFFF",
                    textColor = "#0F172A",
                    fontFamily = "Poppins",
                    fontSize = 15,
                    borderColor = "#E2E8F0",
                    borderWidth = 1,
                    cornerRadius = 14
                ),
                explanation = PracticeSectionAppearance(
                    backgroundColor = "#86EFAC",
                    textColor = "#15803D",
                    fontFamily = "Poppins",
                    fontSize = 14,
                    borderColor = "#BBF7D0",
                    borderWidth = 1,
                    cornerRadius = 16
                ),
                setsEffect = "Confetti Pop"
            )
        }
    }

    val sectionSettingsState = androidx.compose.runtime.mutableStateMapOf<PracticeSectionType, PracticeAppearanceSettings>()
    val adminSectionDefaultsState = androidx.compose.runtime.mutableStateMapOf<PracticeSectionType, PracticeAppearanceSettings>()
    val appearanceVersionState = androidx.compose.runtime.mutableIntStateOf(0)

    fun getSectionOverrideState(context: Context, section: PracticeSectionType): PreferenceOverrideState {
        appearanceVersionState.intValue
        val secPrefs = getSectionPrefs(context, section)
        val hasCustom = if (section == PracticeSectionType.MOCK_TESTS) {
            secPrefs.getBoolean("has_custom_settings", false) || hasCustomMockTestSettings(context)
        } else {
            secPrefs.getBoolean("has_custom_settings", false)
        }
        return if (hasCustom) PreferenceOverrideState.USER_CUSTOM else PreferenceOverrideState.ADMIN_DEFAULT
    }

    fun getOverallOverrideState(context: Context): PreferenceOverrideState {
        appearanceVersionState.intValue
        return if (PracticeSectionType.entries.any { getSectionOverrideState(context, it).isUserCustom }) {
            PreferenceOverrideState.USER_CUSTOM
        } else {
            PreferenceOverrideState.ADMIN_DEFAULT
        }
    }

    fun customizedSectionCount(context: Context): Int {
        appearanceVersionState.intValue
        return PracticeSectionType.entries.count { getSectionOverrideState(context, it).isUserCustom }
    }

    /**
     * Applies an Admin-published default for [section].
     * Automatically updates users on ADMIN_DEFAULT without touching USER_CUSTOM overrides.
     */
    fun applyRemoteAdminDefault(
        context: Context?,
        section: PracticeSectionType,
        adminSettings: PracticeAppearanceSettings
    ) {
        adminSectionDefaultsState[section] = adminSettings
        val isCustom = context?.let { getSectionOverrideState(it, section).isUserCustom } ?: false
        if (!isCustom) {
            sectionSettingsState[section] = adminSettings
            appearanceVersionState.intValue++
        }
    }

    fun parseSettingsFromFirestoreMap(
        section: PracticeSectionType,
        data: Map<String, Any?>
    ): PracticeAppearanceSettings {
        val base = getDefaultSettingsForSection(section)
        fun str(key: String, fallback: String) = (data[key] as? String)?.takeIf { it.isNotBlank() } ?: fallback
        fun intVal(key: String, fallback: Int) = (data[key] as? Number)?.toInt() ?: fallback
        fun boolVal(key: String, fallback: Boolean) = (data[key] as? Boolean) ?: fallback
        val effect = str("answer_effect", base.getEffectForSection(section))
        return base.copy(
            presetName = str("presetName", base.presetName),
            screenBackgroundColor = str("screenBackgroundColor", base.screenBackgroundColor),
            questionCard = PracticeSectionAppearance(
                backgroundColor = str("q_bg_hex", base.questionCard.backgroundColor),
                textColor = str("q_text_hex", base.questionCard.textColor),
                fontFamily = str("q_font", base.questionCard.fontFamily),
                fontSize = intVal("q_size", base.questionCard.fontSize),
                borderColor = str("q_border_hex", base.questionCard.borderColor),
                borderWidth = intVal("q_border_width", base.questionCard.borderWidth),
                cornerRadius = intVal("q_corner_radius", base.questionCard.cornerRadius)
            ),
            options = PracticeSectionAppearance(
                backgroundColor = str("o_bg_hex", base.options.backgroundColor),
                textColor = str("o_text_hex", base.options.textColor),
                fontFamily = str("o_font", base.options.fontFamily),
                fontSize = intVal("o_size", base.options.fontSize),
                borderColor = str("o_border_hex", base.options.borderColor),
                borderWidth = intVal("o_border_width", base.options.borderWidth),
                cornerRadius = intVal("o_corner_radius", base.options.cornerRadius)
            ),
            explanation = PracticeSectionAppearance(
                backgroundColor = str("e_bg_hex", base.explanation.backgroundColor),
                textColor = str("e_text_hex", base.explanation.textColor),
                fontFamily = str("e_font", base.explanation.fontFamily),
                fontSize = intVal("e_size", base.explanation.fontSize),
                borderColor = str("e_border_hex", base.explanation.borderColor),
                borderWidth = intVal("e_border_width", base.explanation.borderWidth),
                cornerRadius = intVal("e_corner_radius", base.explanation.cornerRadius)
            ),
            answerAnimationEffect = effect,
            animationIntensity = intVal("animation_intensity", base.animationIntensity).coerceIn(0, 100),
            soundEnabled = boolVal("sound_enabled", base.soundEnabled),
            soundVolume = intVal("sound_volume", base.soundVolume).coerceIn(0, 100),
            vibrationEnabled = boolVal("vibration_enabled", base.vibrationEnabled),
            vibrationIntensity = intVal("vibration_intensity", base.vibrationIntensity).coerceIn(0, 100),
            lastUpdated = (data["lastUpdated"] as? Number)?.toLong() ?: System.currentTimeMillis()
        ).withEffectForSection(section, effect)
    }

    fun getSettingsForSection(context: Context, section: PracticeSectionType): PracticeAppearanceSettings {
        // Trigger Compose dependency
        appearanceVersionState.intValue

        val secPrefs = getSectionPrefs(context, section)
        val hasCustom = secPrefs.getBoolean("has_custom_settings", false)
        val adminOrBuiltinDefault = (adminSectionDefaultsState[section] ?: getDefaultSettingsForSection(section)).copy(
            soundEnabled = McqAudioHapticsManager.isSoundEnabled(context),
            soundVolume = (McqAudioHapticsManager.getSoundVolume(context) * 100f).toInt().coerceIn(0, 100),
            vibrationEnabled = McqAudioHapticsManager.isVibrationEnabled(context),
            vibrationIntensity = McqAudioHapticsManager.getVibrationIntensityPercent(context).coerceIn(0, 100)
        )

        if (!hasCustom) {
            sectionSettingsState[section] = adminOrBuiltinDefault
            return adminOrBuiltinDefault
        }

        sectionSettingsState[section]?.let { return it }

        val defaultSettings = adminOrBuiltinDefault
        val loaded = PracticeAppearanceSettings(
            presetName = secPrefs.getString("preset_name", defaultSettings.presetName) ?: defaultSettings.presetName,
            screenBackgroundColor = secPrefs.getString("screen_bg_hex", defaultSettings.screenBackgroundColor) ?: defaultSettings.screenBackgroundColor,
            questionCard = PracticeSectionAppearance(
                backgroundColor = secPrefs.getString("q_bg_hex", defaultSettings.questionCard.backgroundColor) ?: defaultSettings.questionCard.backgroundColor,
                textColor = secPrefs.getString("q_text_hex", defaultSettings.questionCard.textColor) ?: defaultSettings.questionCard.textColor,
                fontFamily = secPrefs.getString("q_font", defaultSettings.questionCard.fontFamily) ?: defaultSettings.questionCard.fontFamily,
                fontSize = secPrefs.getInt("q_size", defaultSettings.questionCard.fontSize),
                borderColor = secPrefs.getString("q_border_hex", defaultSettings.questionCard.borderColor) ?: defaultSettings.questionCard.borderColor,
                borderWidth = secPrefs.getInt("q_border_width", defaultSettings.questionCard.borderWidth),
                cornerRadius = secPrefs.getInt("q_corner_radius", defaultSettings.questionCard.cornerRadius)
            ),
            options = PracticeSectionAppearance(
                backgroundColor = secPrefs.getString("o_bg_hex", defaultSettings.options.backgroundColor) ?: defaultSettings.options.backgroundColor,
                textColor = secPrefs.getString("o_text_hex", defaultSettings.options.textColor) ?: defaultSettings.options.textColor,
                fontFamily = secPrefs.getString("o_font", defaultSettings.options.fontFamily) ?: defaultSettings.options.fontFamily,
                fontSize = secPrefs.getInt("o_size", defaultSettings.options.fontSize),
                borderColor = secPrefs.getString("o_border_hex", defaultSettings.options.borderColor) ?: defaultSettings.options.borderColor,
                borderWidth = secPrefs.getInt("o_border_width", defaultSettings.options.borderWidth),
                cornerRadius = secPrefs.getInt("o_corner_radius", defaultSettings.options.cornerRadius)
            ),
            explanation = PracticeSectionAppearance(
                backgroundColor = secPrefs.getString("e_bg_hex", defaultSettings.explanation.backgroundColor) ?: defaultSettings.explanation.backgroundColor,
                textColor = secPrefs.getString("e_text_hex", defaultSettings.explanation.textColor) ?: defaultSettings.explanation.textColor,
                fontFamily = secPrefs.getString("e_font", defaultSettings.explanation.fontFamily) ?: defaultSettings.explanation.fontFamily,
                fontSize = secPrefs.getInt("e_size", defaultSettings.explanation.fontSize),
                borderColor = secPrefs.getString("e_border_hex", defaultSettings.explanation.borderColor) ?: defaultSettings.explanation.borderColor,
                borderWidth = secPrefs.getInt("e_border_width", defaultSettings.explanation.borderWidth),
                cornerRadius = secPrefs.getInt("e_corner_radius", defaultSettings.explanation.cornerRadius)
            ),
            answerAnimationEffect = secPrefs.getString("answer_animation_effect", defaultSettings.answerAnimationEffect) ?: defaultSettings.answerAnimationEffect,
            animationIntensity = secPrefs.getInt("animation_intensity", defaultSettings.animationIntensity).coerceIn(0, 100),
            soundEnabled = secPrefs.getBoolean("sound_enabled", defaultSettings.soundEnabled),
            soundVolume = secPrefs.getInt("sound_volume", defaultSettings.soundVolume).coerceIn(0, 100),
            vibrationEnabled = secPrefs.getBoolean("vibration_enabled", defaultSettings.vibrationEnabled),
            vibrationIntensity = secPrefs.getInt("vibration_intensity", defaultSettings.vibrationIntensity).coerceIn(0, 100),
            setsEffect = secPrefs.getString(PracticeSectionType.SETS_SUBTOPICS.prefKey, defaultSettings.setsEffect) ?: defaultSettings.setsEffect,
            subtopicsEffect = secPrefs.getString(PracticeSectionType.MOCK_TESTS.prefKey, defaultSettings.subtopicsEffect) ?: defaultSettings.subtopicsEffect,
            currentAffairsEffect = secPrefs.getString(PracticeSectionType.CURRENT_AFFAIRS.prefKey, defaultSettings.currentAffairsEffect) ?: defaultSettings.currentAffairsEffect,
            offlineEffect = secPrefs.getString(PracticeSectionType.BOOKMARKS.prefKey, defaultSettings.offlineEffect) ?: defaultSettings.offlineEffect,
            lastUpdated = secPrefs.getLong("updated_at", System.currentTimeMillis())
        )
        sectionSettingsState[section] = loaded
        return loaded
    }

    fun saveSettingsForSection(context: Context, section: PracticeSectionType, settings: PracticeAppearanceSettings) {
        val secPrefs = getSectionPrefs(context, section)
        val effectForSec = settings.getEffectForSection(section)
        secPrefs.edit().apply {
            putBoolean("has_custom_settings", true)
            putString("preset_name", settings.presetName)
            putString("screen_bg_hex", settings.screenBackgroundColor)
            putString("q_bg_hex", settings.questionCard.backgroundColor)
            putString("q_text_hex", settings.questionCard.textColor)
            putString("q_font", settings.questionCard.fontFamily)
            putInt("q_size", settings.questionCard.fontSize)
            putString("q_border_hex", settings.questionCard.borderColor)
            putInt("q_border_width", settings.questionCard.borderWidth)
            putInt("q_corner_radius", settings.questionCard.cornerRadius)
            
            putString("o_bg_hex", settings.options.backgroundColor)
            putString("o_text_hex", settings.options.textColor)
            putString("o_font", settings.options.fontFamily)
            putInt("o_size", settings.options.fontSize)
            putString("o_border_hex", settings.options.borderColor)
            putInt("o_border_width", settings.options.borderWidth)
            putInt("o_corner_radius", settings.options.cornerRadius)
            
            putString("e_bg_hex", settings.explanation.backgroundColor)
            putString("e_text_hex", settings.explanation.textColor)
            putString("e_font", settings.explanation.fontFamily)
            putInt("e_size", settings.explanation.fontSize)
            putString("e_border_hex", settings.explanation.borderColor)
            putInt("e_border_width", settings.explanation.borderWidth)
            putInt("e_corner_radius", settings.explanation.cornerRadius)
            
            putString("answer_animation_effect", effectForSec)
            putString(section.prefKey, effectForSec)
            putInt("animation_intensity", settings.animationIntensity.coerceIn(0, 100))
            putBoolean("sound_enabled", settings.soundEnabled)
            putInt("sound_volume", settings.soundVolume.coerceIn(0, 100))
            putBoolean("vibration_enabled", settings.vibrationEnabled)
            putInt("vibration_intensity", settings.vibrationIntensity.coerceIn(0, 100))
            putLong("updated_at", System.currentTimeMillis())
            apply()
        }

        // Sync audio and haptics preferences globally for MCQ practice
        McqAudioHapticsManager.setSoundEnabled(context, settings.soundEnabled)
        McqAudioHapticsManager.setSoundVolume(context, (settings.soundVolume.coerceIn(0, 100) / 100f))
        McqAudioHapticsManager.setVibrationEnabled(context, settings.vibrationEnabled)
        if (settings.vibrationEnabled) {
            McqAudioHapticsManager.setVibrationIntensityPercent(context, settings.vibrationIntensity.coerceIn(0, 100))
        }

        sectionSettingsState[section] = settings
        appearanceVersionState.intValue++
        UserPersonalSettingsManager.overrideRevision.intValue++

        if (section == PracticeSectionType.SETS_SUBTOPICS) {
            saveSettings(context, settings)
        }
        if (section == PracticeSectionType.MOCK_TESTS) {
            saveMockTestSettings(context, settings)
        }

        syncPersonalSectionAppearanceToFirestore(section, settings, deleteRemote = false)
    }

    fun resetSectionToDefault(context: Context, section: PracticeSectionType) {
        getSectionPrefs(context, section).edit().clear().apply()
        if (section == PracticeSectionType.SETS_SUBTOPICS) {
            getPrefs(context).edit().clear().apply()
        }
        if (section == PracticeSectionType.MOCK_TESTS) {
            resetMockTestDefault(context)
        }
        McqAudioHapticsManager.setSoundEnabled(context, true)
        McqAudioHapticsManager.setSoundVolume(context, 0.8f)
        McqAudioHapticsManager.setVibrationEnabled(context, true)
        McqAudioHapticsManager.setVibrationIntensityPercent(context, 70)

        val def = adminSectionDefaultsState[section] ?: getDefaultSettingsForSection(section)
        sectionSettingsState[section] = def
        appearanceVersionState.intValue++
        UserPersonalSettingsManager.overrideRevision.intValue++
        syncPersonalSectionAppearanceToFirestore(section, def, deleteRemote = true)
        FirebaseSyncManager.refreshAdminPracticeDefaults(
            com.example.data.SampleData.currentActiveAppId.value,
            section
        )
    }

    private fun syncPersonalSectionAppearanceToFirestore(
        section: PracticeSectionType,
        settings: PracticeAppearanceSettings,
        deleteRemote: Boolean
    ) {
        try {
            val uid = FirebaseSyncManager.auth.currentUser?.uid?.trim().orEmpty()
            if (uid.isBlank()) return
            val activeAppId = TenantAuthManager.normalizeInternalAppId(
                com.example.data.SampleData.currentActiveAppId.value
            )
            val tenantId = TenantAuthManager.resolveBindingForAppId(activeAppId).firebaseAuthTenantId
            val docRef = FirebaseSyncManager.firestore
                .collection("apps").document(activeAppId)
                .collection("users").document(uid)
                .collection("personal_settings").document("practice_appearance_${section.id}")
            if (deleteRemote) {
                docRef.delete()
                return
            }
            val data = mapOf(
                "appId" to activeAppId,
                "tenantId" to tenantId,
                "userId" to uid,
                "sectionId" to section.id,
                "presetName" to settings.presetName,
                "screenBackgroundColor" to settings.screenBackgroundColor,
                "q_bg_hex" to settings.questionCard.backgroundColor,
                "q_text_hex" to settings.questionCard.textColor,
                "q_font" to settings.questionCard.fontFamily,
                "q_size" to settings.questionCard.fontSize,
                "q_border_hex" to settings.questionCard.borderColor,
                "q_border_width" to settings.questionCard.borderWidth,
                "q_corner_radius" to settings.questionCard.cornerRadius,
                "o_bg_hex" to settings.options.backgroundColor,
                "o_text_hex" to settings.options.textColor,
                "o_font" to settings.options.fontFamily,
                "o_size" to settings.options.fontSize,
                "o_border_hex" to settings.options.borderColor,
                "o_border_width" to settings.options.borderWidth,
                "o_corner_radius" to settings.options.cornerRadius,
                "e_bg_hex" to settings.explanation.backgroundColor,
                "e_text_hex" to settings.explanation.textColor,
                "e_font" to settings.explanation.fontFamily,
                "e_size" to settings.explanation.fontSize,
                "e_border_hex" to settings.explanation.borderColor,
                "e_border_width" to settings.explanation.borderWidth,
                "e_corner_radius" to settings.explanation.cornerRadius,
                "answer_effect" to settings.getEffectForSection(section),
                "animation_intensity" to settings.animationIntensity,
                "sound_enabled" to settings.soundEnabled,
                "sound_volume" to settings.soundVolume,
                "vibration_enabled" to settings.vibrationEnabled,
                "vibration_intensity" to settings.vibrationIntensity,
                "lastUpdated" to System.currentTimeMillis()
            )
            docRef.set(data)
        } catch (_: Exception) {}
    }

    fun syncSectionAppearanceToFirestore(
        section: PracticeSectionType,
        settings: PracticeAppearanceSettings
    ) {
        try {
            if (!FirebaseSyncManager.isCurrentSessionSingleAdmin()) {
                syncPersonalSectionAppearanceToFirestore(section, settings, deleteRemote = false)
                return
            }
            val firestore = FirebaseSyncManager.firestore
            val activeAppId = TenantAuthManager.normalizeInternalAppId(
                com.example.data.SampleData.currentActiveAppId.value
            )
            val data = mapOf(
                "appId" to activeAppId,
                "sectionId" to section.id,
                "presetName" to settings.presetName,
                "screenBackgroundColor" to settings.screenBackgroundColor,
                "q_bg_hex" to settings.questionCard.backgroundColor,
                "q_text_hex" to settings.questionCard.textColor,
                "q_font" to settings.questionCard.fontFamily,
                "q_size" to settings.questionCard.fontSize,
                "q_border_hex" to settings.questionCard.borderColor,
                "q_border_width" to settings.questionCard.borderWidth,
                "q_corner_radius" to settings.questionCard.cornerRadius,
                "o_bg_hex" to settings.options.backgroundColor,
                "o_text_hex" to settings.options.textColor,
                "o_font" to settings.options.fontFamily,
                "o_size" to settings.options.fontSize,
                "o_border_hex" to settings.options.borderColor,
                "o_border_width" to settings.options.borderWidth,
                "o_corner_radius" to settings.options.cornerRadius,
                "e_bg_hex" to settings.explanation.backgroundColor,
                "e_text_hex" to settings.explanation.textColor,
                "e_font" to settings.explanation.fontFamily,
                "e_size" to settings.explanation.fontSize,
                "e_border_hex" to settings.explanation.borderColor,
                "e_border_width" to settings.explanation.borderWidth,
                "e_corner_radius" to settings.explanation.cornerRadius,
                "answer_effect" to settings.getEffectForSection(section),
                "animation_intensity" to settings.animationIntensity,
                "sound_enabled" to settings.soundEnabled,
                "sound_volume" to settings.soundVolume,
                "vibration_enabled" to settings.vibrationEnabled,
                "vibration_intensity" to settings.vibrationIntensity,
                "lastUpdated" to System.currentTimeMillis()
            )
            firestore.collection("apps").document(activeAppId)
                .collection("configs").document("appearance_${section.id}")
                .set(data)
            firestore.collection("practice_appearance_configs").document(section.id)
                .set(data)
        } catch (_: Exception) {}
    }

    fun getSettings(context: Context): PracticeAppearanceSettings {
        val prefs = getPrefs(context)
        val defaultSettings = PracticeAppearanceSettings()
        return PracticeAppearanceSettings(
            presetName = prefs.getString("preset_name", defaultSettings.presetName) ?: defaultSettings.presetName,
            screenBackgroundColor = prefs.getString("screen_bg_hex", defaultSettings.screenBackgroundColor) ?: defaultSettings.screenBackgroundColor,
            questionCard = PracticeSectionAppearance(
                backgroundColor = prefs.getString("q_bg_hex", defaultSettings.questionCard.backgroundColor) ?: defaultSettings.questionCard.backgroundColor,
                textColor = prefs.getString("q_text_hex", defaultSettings.questionCard.textColor) ?: defaultSettings.questionCard.textColor,
                fontFamily = prefs.getString("q_font", defaultSettings.questionCard.fontFamily) ?: defaultSettings.questionCard.fontFamily,
                fontSize = prefs.getInt("q_size", defaultSettings.questionCard.fontSize),
                borderColor = prefs.getString("q_border_hex", defaultSettings.questionCard.borderColor) ?: defaultSettings.questionCard.borderColor,
                borderWidth = prefs.getInt("q_border_width", defaultSettings.questionCard.borderWidth),
                cornerRadius = prefs.getInt("q_corner_radius", defaultSettings.questionCard.cornerRadius)
            ),
            options = PracticeSectionAppearance(
                backgroundColor = prefs.getString("o_bg_hex", defaultSettings.options.backgroundColor) ?: defaultSettings.options.backgroundColor,
                textColor = prefs.getString("o_text_hex", defaultSettings.options.textColor) ?: defaultSettings.options.textColor,
                fontFamily = prefs.getString("o_font", defaultSettings.options.fontFamily) ?: defaultSettings.options.fontFamily,
                fontSize = prefs.getInt("o_size", defaultSettings.options.fontSize),
                borderColor = prefs.getString("o_border_hex", defaultSettings.options.borderColor) ?: defaultSettings.options.borderColor,
                borderWidth = prefs.getInt("o_border_width", defaultSettings.options.borderWidth),
                cornerRadius = prefs.getInt("o_corner_radius", defaultSettings.options.cornerRadius)
            ),
            explanation = PracticeSectionAppearance(
                backgroundColor = prefs.getString("e_bg_hex", defaultSettings.explanation.backgroundColor) ?: defaultSettings.explanation.backgroundColor,
                textColor = prefs.getString("e_text_hex", defaultSettings.explanation.textColor) ?: defaultSettings.explanation.textColor,
                fontFamily = prefs.getString("e_font", defaultSettings.explanation.fontFamily) ?: defaultSettings.explanation.fontFamily,
                fontSize = prefs.getInt("e_size", defaultSettings.explanation.fontSize),
                borderColor = prefs.getString("e_border_hex", defaultSettings.explanation.borderColor) ?: defaultSettings.explanation.borderColor,
                borderWidth = prefs.getInt("e_border_width", defaultSettings.explanation.borderWidth),
                cornerRadius = prefs.getInt("e_corner_radius", defaultSettings.explanation.cornerRadius)
            ),
            answerAnimationEffect = prefs.getString("answer_animation_effect", defaultSettings.answerAnimationEffect) ?: defaultSettings.answerAnimationEffect,
            animationIntensity = prefs.getInt("animation_intensity", defaultSettings.animationIntensity).coerceIn(0, 100),
            soundEnabled = prefs.getBoolean("sound_enabled", defaultSettings.soundEnabled),
            soundVolume = prefs.getInt("sound_volume", defaultSettings.soundVolume).coerceIn(0, 100),
            vibrationEnabled = prefs.getBoolean("vibration_enabled", defaultSettings.vibrationEnabled),
            vibrationIntensity = prefs.getInt("vibration_intensity", defaultSettings.vibrationIntensity).coerceIn(0, 100),
            setsEffect = prefs.getString(PracticeSectionType.SETS_SUBTOPICS.prefKey, defaultSettings.setsEffect) ?: defaultSettings.setsEffect,
            subtopicsEffect = prefs.getString(PracticeSectionType.MOCK_TESTS.prefKey, defaultSettings.subtopicsEffect) ?: defaultSettings.subtopicsEffect,
            currentAffairsEffect = prefs.getString(PracticeSectionType.CURRENT_AFFAIRS.prefKey, defaultSettings.currentAffairsEffect) ?: defaultSettings.currentAffairsEffect,
            offlineEffect = prefs.getString(PracticeSectionType.BOOKMARKS.prefKey, defaultSettings.offlineEffect) ?: defaultSettings.offlineEffect,
            lastUpdated = prefs.getLong("updated_at", System.currentTimeMillis())
        )
    }

    fun saveSettings(context: Context, settings: PracticeAppearanceSettings) {
        val prefs = getPrefs(context)
        prefs.edit().apply {
            putString("preset_name", settings.presetName)
            putString("screen_bg_hex", settings.screenBackgroundColor)
            putString("q_bg_hex", settings.questionCard.backgroundColor)
            putString("q_text_hex", settings.questionCard.textColor)
            putString("q_font", settings.questionCard.fontFamily)
            putInt("q_size", settings.questionCard.fontSize)
            putString("q_border_hex", settings.questionCard.borderColor)
            putInt("q_border_width", settings.questionCard.borderWidth)
            putInt("q_corner_radius", settings.questionCard.cornerRadius)
            
            putString("o_bg_hex", settings.options.backgroundColor)
            putString("o_text_hex", settings.options.textColor)
            putString("o_font", settings.options.fontFamily)
            putInt("o_size", settings.options.fontSize)
            putString("o_border_hex", settings.options.borderColor)
            putInt("o_border_width", settings.options.borderWidth)
            putInt("o_corner_radius", settings.options.cornerRadius)
            
            putString("e_bg_hex", settings.explanation.backgroundColor)
            putString("e_text_hex", settings.explanation.textColor)
            putString("e_font", settings.explanation.fontFamily)
            putInt("e_size", settings.explanation.fontSize)
            putString("e_border_hex", settings.explanation.borderColor)
            putInt("e_border_width", settings.explanation.borderWidth)
            putInt("e_corner_radius", settings.explanation.cornerRadius)
            
            putString("answer_animation_effect", settings.answerAnimationEffect)
            putInt("animation_intensity", settings.animationIntensity.coerceIn(0, 100))
            putBoolean("sound_enabled", settings.soundEnabled)
            putInt("sound_volume", settings.soundVolume.coerceIn(0, 100))
            putBoolean("vibration_enabled", settings.vibrationEnabled)
            putInt("vibration_intensity", settings.vibrationIntensity.coerceIn(0, 100))
            putString(PracticeSectionType.SETS_SUBTOPICS.prefKey, settings.setsEffect)
            putString(PracticeSectionType.MOCK_TESTS.prefKey, settings.subtopicsEffect)
            putString(PracticeSectionType.CURRENT_AFFAIRS.prefKey, settings.currentAffairsEffect)
            putString(PracticeSectionType.BOOKMARKS.prefKey, settings.offlineEffect)
            putLong("updated_at", System.currentTimeMillis())
            apply()
        }
    }

    /**
     * Retrieves the persisted correct-answer burst effect for a specific practice section.
     * Defaults to "Confetti Pop" if not explicitly set.
     */
    fun getEffectForSection(context: Context, section: PracticeSectionType): String {
        appearanceVersionState.intValue
        sectionSettingsState[section]?.getEffectForSection(section)?.takeIf { it.isNotBlank() }?.let {
            return it
        }
        val secPrefs = getSectionPrefs(context, section)
        val fromSecPrefs = secPrefs.getString(section.prefKey, null)
            ?: secPrefs.getString("answer_animation_effect", null)
        if (!fromSecPrefs.isNullOrBlank()) {
            return fromSecPrefs
        }
        val prefs = getPrefs(context)
        return prefs.getString(section.prefKey, "Confetti Pop")
            ?.takeIf { it.isNotBlank() } ?: "Confetti Pop"
    }

    /**
     * Persistently saves the selected burst effect for a specific practice section.
     */
    fun saveEffectForSection(context: Context, section: PracticeSectionType, effectName: String) {
        val prefs = getPrefs(context)
        prefs.edit()
            .putString(section.prefKey, effectName)
            .putString("answer_animation_effect", effectName)
            .apply()

        val currentSectionSettings = getSettingsForSection(context, section)
        val updatedSettings = currentSectionSettings
            .withEffectForSection(section, effectName)
            .copy(answerAnimationEffect = effectName, lastUpdated = System.currentTimeMillis())

        saveSettingsForSection(context, section, updatedSettings)
    }

    /**
     * Returns a snapshot map of currently saved effects across all 4 practice sections.
     */
    fun getAllSectionEffects(context: Context): Map<PracticeSectionType, String> {
        return PracticeSectionType.entries.associateWith { getEffectForSection(context, it) }
    }

    /**
     * Resets all 4 practice sections to the default "Confetti Pop" effect.
     */
    fun resetEffectsToDefault(context: Context) {
        val prefs = getPrefs(context)
        prefs.edit().apply {
            PracticeSectionType.entries.forEach { section ->
                putString(section.prefKey, "Confetti Pop")
            }
            putString("answer_animation_effect", "Confetti Pop")
            apply()
        }
        PracticeSectionType.entries.forEach { section ->
            val current = getSettingsForSection(context, section)
            val reset = current
                .withEffectForSection(section, "Confetti Pop")
                .copy(answerAnimationEffect = "Confetti Pop", lastUpdated = System.currentTimeMillis())
            saveSettingsForSection(context, section, reset)
        }
    }

    fun resetToDefault(context: Context) {
        getPrefs(context).edit().clear().apply()
        resetEffectsToDefault(context)
        PracticeSectionType.entries.forEach { resetSectionToDefault(context, it) }
    }

    fun isTestModeEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences("practice_global_settings", Context.MODE_PRIVATE)
        return prefs.getBoolean("is_test_mode_enabled", false)
    }

    fun setTestModeEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("practice_global_settings", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("is_test_mode_enabled", enabled).apply()
        appearanceVersionState.intValue++
    }
}

