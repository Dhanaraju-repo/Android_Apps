package com.example.util

import android.content.Context
import android.util.Log
import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SampleData
import com.example.ui.theme.LuxuryFontConfig
import com.example.ui.theme.LuxuryFontStudioManager
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FontCustomizationCategory(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val defaultFontFamily: String,
    val defaultFontSizeSp: Float,
    val defaultFontWeight: String,
    val defaultItalic: Boolean = false,
    val defaultLetterSpacingSp: Float = 0.0f,
    val samplePreview: String
) {
    SUBJECTS(
        id = "subjects",
        displayName = "Subjects Names",
        shortLabel = "Subjects",
        defaultFontFamily = "Poppins",
        defaultFontSizeSp = 20.5f,
        defaultFontWeight = "Bold",
        defaultLetterSpacingSp = 0.2f,
        samplePreview = "Indian Polity & Constitution"
    ),
    UNITS(
        id = "units",
        displayName = "Units Names",
        shortLabel = "Units",
        defaultFontFamily = "Montserrat",
        defaultFontSizeSp = 19.2f,
        defaultFontWeight = "Bold",
        defaultLetterSpacingSp = 0.1f,
        samplePreview = "Unit 01 • Constitutional Framework"
    ),
    TOPICS(
        id = "topics",
        displayName = "Topics Names",
        shortLabel = "Topics",
        defaultFontFamily = "Inter",
        defaultFontSizeSp = 18.0f,
        defaultFontWeight = "SemiBold",
        samplePreview = "Fundamental Rights & Duties"
    ),
    SETS(
        id = "sets",
        displayName = "Sets Names",
        shortLabel = "Sets",
        defaultFontFamily = "Poppins",
        defaultFontSizeSp = 15f,
        defaultFontWeight = "Bold",
        defaultLetterSpacingSp = 0.1f,
        samplePreview = "Set 01 • Practice Series"
    ),
    SUBTOPICS(
        id = "subtopics",
        displayName = "Subtopics Names",
        shortLabel = "Subtopics",
        defaultFontFamily = "Nunito",
        defaultFontSizeSp = 14f,
        defaultFontWeight = "SemiBold",
        samplePreview = "Article 14 – Right to Equality"
    ),
    QUESTIONS(
        id = "questions",
        displayName = "Questions",
        shortLabel = "Questions",
        defaultFontFamily = "Inter",
        defaultFontSizeSp = 18f,
        defaultFontWeight = "SemiBold",
        samplePreview = "Which Article of the Constitution guarantees Equality before Law?"
    ),
    OPTIONS(
        id = "options",
        displayName = "Options",
        shortLabel = "Options",
        defaultFontFamily = "Open Sans",
        defaultFontSizeSp = 16f,
        defaultFontWeight = "Medium",
        samplePreview = "B. Article 14 of the Indian Constitution"
    ),
    EXPLANATIONS(
        id = "explanations",
        displayName = "Explanations",
        shortLabel = "Explanations",
        defaultFontFamily = "Lato",
        defaultFontSizeSp = 15f,
        defaultFontWeight = "Regular",
        samplePreview = "Article 14 declares that the State shall not deny to any person equality before the law."
    );

    fun defaultStyle(): CategoryTypographyStyle = CategoryTypographyStyle(
        fontFamily = defaultFontFamily,
        fontSizeSp = defaultFontSizeSp,
        fontWeight = defaultFontWeight,
        isItalic = defaultItalic,
        letterSpacingSp = defaultLetterSpacingSp,
        isCustomized = false
    )
}

data class CategoryTypographyStyle(
    val fontFamily: String = "Inter",
    val fontSizeSp: Float = 16f,
    val fontWeight: String = "Regular", // Light, Regular, Medium, SemiBold, Bold
    val isItalic: Boolean = false,
    val letterSpacingSp: Float = 0.0f,
    val isCustomized: Boolean = false
)

data class TypographyStudioConfig(
    val fontFamily: String = "Inter",
    val headingFontFamily: String = "Poppins",
    val languageFonts: Map<String, String> = mapOf(
        "English" to "Inter",
        "Telugu" to "Noto Sans Telugu",
        "Hindi" to "Noto Sans Devanagari",
        "Tamil" to "Noto Sans Tamil",
        "Kannada" to "Noto Sans Kannada",
        "Malayalam" to "Noto Sans Malayalam"
    ),
    val activePreviewLanguage: String = "English",
    val titleFontSize: Float = 22f,
    val headingFontSize: Float = 20f,
    val questionFontSize: Float = 18f,
    val optionFontSize: Float = 16f,
    val explanationFontSize: Float = 16f,
    val bodyFontSize: Float = 16f,
    val secondaryLabelFontSize: Float = 13f,
    val fontWeight: String = "Regular", // Light, Regular, Medium, SemiBold, Bold
    val headingFontWeight: String = "Bold",
    val textColor: String = "#45216B",
    val letterSpacing: Float = 0.0f,
    val lineHeightMultiplier: Float = 1.35f,
    val fontScaling: Float = 1.0f,
    val presetMode: String = "PREMIUM_TYPOGRAPHY", // STANDARD, PREMIUM_TYPOGRAPHY, READING_COMFORT
    val applyToAllScreens: Boolean = true,
    val isCustomizationEnabled: Boolean = true,
    val isGlobalCustomized: Boolean = false,
    val categoryStyles: Map<String, CategoryTypographyStyle> = emptyMap()
)

data class AppFontItem(
    val id: String,
    val displayName: String,
    val category: String, // Modern, Premium, Indian Languages
    val language: String? = null,
    val resId: Int? = null
)

object TypographyStudioManager {
    private const val PERSONAL_PREFS = "user_font_studio_v1"
    private const val TAG = "TypographyStudio"
    private val gson = Gson()

    // Strictly the 14 integrated bundled font families
    val availableFonts = listOf(
        // Modern (4)
        AppFontItem("roboto", "Roboto", "Modern", "English", R.font.roboto),
        AppFontItem("inter", "Inter", "Modern", "English", R.font.inter),
        AppFontItem("lato", "Lato", "Modern", "English", R.font.lato),
        AppFontItem("open_sans", "Open Sans", "Modern", "English", R.font.open_sans),

        // Premium (4)
        AppFontItem("poppins", "Poppins", "Premium", "English", R.font.poppins),
        AppFontItem("montserrat", "Montserrat", "Premium", "English", R.font.montserrat),
        AppFontItem("nunito", "Nunito", "Premium", "English", R.font.nunito),
        AppFontItem("playfair_display", "Playfair Display", "Premium", "English", R.font.playfair_display),

        // Indian Languages (6)
        AppFontItem("noto_sans_telugu", "Noto Sans Telugu", "Telugu", "Telugu", R.font.noto_sans_telugu),
        AppFontItem("noto_serif_telugu", "Noto Serif Telugu", "Telugu", "Telugu", R.font.noto_serif_telugu),
        AppFontItem("noto_sans_devanagari", "Noto Sans Devanagari", "Hindi", "Hindi", R.font.noto_sans_devanagari),
        AppFontItem("noto_sans_tamil", "Noto Sans Tamil", "Tamil", "Tamil", R.font.noto_sans_tamil),
        AppFontItem("noto_sans_kannada", "Noto Sans Kannada", "Kannada", "Kannada", R.font.noto_sans_kannada),
        AppFontItem("noto_sans_malayalam", "Noto Sans Malayalam", "Malayalam", "Malayalam", R.font.noto_sans_malayalam)
    )

    private val fontCache = mutableMapOf<String, FontFamily>()

    private var adminBaseConfig = TypographyStudioConfig()
    private var personalOverrideConfig: TypographyStudioConfig? = null
    private var activePersonalFontListenerKey: String? = null
    private var activePersonalFontListener: com.google.firebase.firestore.ListenerRegistration? = null

    private val _config = MutableStateFlow(TypographyStudioConfig())
    val config: StateFlow<TypographyStudioConfig> = _config.asStateFlow()

    private fun personalIdentity(): Pair<String, String> {
        val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
        val tenantId = TenantAuthManager.resolveBindingForAppId(appId).firebaseAuthTenantId
        val uid = try {
            FirebaseSyncManager.auth.currentUser?.uid?.trim().orEmpty()
        } catch (_: Throwable) {
            ""
        }
        return Pair("$appId|$tenantId|${uid.ifBlank { "local-user" }}", uid)
    }

    /**
     * Merges Admin default typography with granular User overrides:
     * - Categories NOT customized by the user immediately inherit Admin defaults.
     * - Categories with `isCustomized == true` in personalOverrideConfig are protected from Admin updates.
     * - Global base typography only overrides Admin if `isGlobalCustomized == true`.
     */
    fun mergeAdminAndPersonalConfig(
        admin: TypographyStudioConfig,
        personal: TypographyStudioConfig?
    ): TypographyStudioConfig {
        if (personal == null) return admin
        val base = if (personal.isGlobalCustomized) {
            personal
        } else {
            admin.copy(activePreviewLanguage = personal.activePreviewLanguage)
        }
        val mergedCategories = admin.categoryStyles.toMutableMap()
        personal.categoryStyles.forEach { (categoryId, style) ->
            if (style.isCustomized) {
                mergedCategories[categoryId] = style
            }
        }
        return base.copy(categoryStyles = mergedCategories)
    }

    private fun recomputeEffectiveConfig() {
        _config.value = mergeAdminAndPersonalConfig(adminBaseConfig, personalOverrideConfig)
    }

    fun getCategoryOverrideState(category: FontCustomizationCategory): PreferenceOverrideState {
        val customStyle = personalOverrideConfig?.categoryStyles?.get(category.id)
        return if (customStyle?.isCustomized == true) {
            PreferenceOverrideState.USER_CUSTOM
        } else {
            PreferenceOverrideState.ADMIN_DEFAULT
        }
    }

    fun getGlobalPresetOverrideState(): PreferenceOverrideState {
        return if (personalOverrideConfig?.isGlobalCustomized == true) {
            PreferenceOverrideState.USER_CUSTOM
        } else {
            PreferenceOverrideState.ADMIN_DEFAULT
        }
    }

    fun customizedSyllabusCategoryCount(): Int {
        val syllabusIds = setOf(
            FontCustomizationCategory.SUBJECTS.id,
            FontCustomizationCategory.UNITS.id,
            FontCustomizationCategory.TOPICS.id,
            FontCustomizationCategory.SETS.id,
            FontCustomizationCategory.SUBTOPICS.id
        )
        return personalOverrideConfig?.categoryStyles?.count { (id, style) ->
            id in syllabusIds && style.isCustomized
        } ?: 0
    }

    fun getOverallOverrideState(): PreferenceOverrideState {
        val personal = personalOverrideConfig ?: return PreferenceOverrideState.ADMIN_DEFAULT
        val hasCustomCategory = personal.categoryStyles.values.any { it.isCustomized }
        return if (personal.isGlobalCustomized || hasCustomCategory) {
            PreferenceOverrideState.USER_CUSTOM
        } else {
            PreferenceOverrideState.ADMIN_DEFAULT
        }
    }

    private fun loadLocalPersonalConfig(context: Context): TypographyStudioConfig? {
        val (scopeKey, _) = personalIdentity()
        val json = context.getSharedPreferences(PERSONAL_PREFS, Context.MODE_PRIVATE)
            .getString("$scopeKey|config", null)
        return try {
            if (json.isNullOrBlank()) null
            else gson.fromJson(json, TypographyStudioConfig::class.java)
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing local personal font config.", e)
            null
        }
    }

    private fun saveLocalPersonalConfig(context: Context, value: TypographyStudioConfig?) {
        val (scopeKey, _) = personalIdentity()
        val editor = context.getSharedPreferences(PERSONAL_PREFS, Context.MODE_PRIVATE).edit()
        if (value == null) {
            editor.remove("$scopeKey|config")
            editor.remove("$scopeKey|updated_at")
        } else {
            editor.putString("$scopeKey|config", gson.toJson(value))
            editor.putLong("$scopeKey|updated_at", System.currentTimeMillis())
        }
        editor.apply()
    }

    private fun syncPersonalConfigRemote(uid: String, value: TypographyStudioConfig?) {
        if (uid.isBlank()) return
        try {
            val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
            val tenantId = TenantAuthManager.resolveBindingForAppId(appId).firebaseAuthTenantId
            val docRef = FirebaseSyncManager.firestore.collection("apps").document(appId)
                .collection("users").document(uid)
                .collection("personal_settings").document("font_studio")
            if (value == null) {
                docRef.delete().addOnFailureListener {
                    Log.w(TAG, "Failed clearing remote personal font config.", it)
                }
            } else {
                docRef.set(
                    mapOf(
                        "appId" to appId,
                        "tenantId" to tenantId,
                        "userId" to uid,
                        "configJson" to gson.toJson(value),
                        "updatedAt" to System.currentTimeMillis()
                    )
                ).addOnFailureListener {
                    Log.w(TAG, "Failed syncing personal font config.", it)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Skipping remote personal font sync.", t)
        }
    }

    fun init(context: Context) {
        val appContext = context.applicationContext ?: context
        val localPersonal = loadLocalPersonalConfig(appContext)
        personalOverrideConfig = localPersonal
        recomputeEffectiveConfig()

        val appId = FirebaseAdminSettingsStore.appId()
        FirebaseAdminSettingsStore.observe(
            settingId = "typography_studio",
            type = TypographyStudioConfig::class.java
        ) { value ->
            if (FirebaseAdminSettingsStore.appId() == appId && value is TypographyStudioConfig) {
                adminBaseConfig = value
                recomputeEffectiveConfig()
            }
        }

        val (scopeKey, uid) = personalIdentity()
        if (uid.isNotBlank()) {
            if (activePersonalFontListenerKey != scopeKey || activePersonalFontListener == null) {
                try {
                    activePersonalFontListener?.remove()
                } catch (_: Throwable) {
                }
                activePersonalFontListenerKey = scopeKey
                try {
                    val normalizedAppId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
                    activePersonalFontListener = FirebaseSyncManager.firestore.collection("apps")
                        .document(normalizedAppId)
                        .collection("users").document(uid)
                        .collection("personal_settings").document("font_studio")
                        .addSnapshotListener { snapshot, error ->
                            if (error != null) {
                                Log.w(TAG, "Personal font listener notice: ${error.message}")
                                return@addSnapshotListener
                            }
                            if (snapshot == null || !snapshot.exists()) {
                                // Only revert if doc was explicitly deleted on server (not initial missing cache)
                                if (snapshot != null && !snapshot.metadata.isFromCache && personalOverrideConfig != null) {
                                    val localUpdatedAt = appContext.getSharedPreferences(PERSONAL_PREFS, Context.MODE_PRIVATE)
                                        .getLong("$scopeKey|updated_at", 0L)
                                    if (localUpdatedAt == 0L) {
                                        personalOverrideConfig = null
                                        saveLocalPersonalConfig(appContext, null)
                                        recomputeEffectiveConfig()
                                    }
                                }
                                return@addSnapshotListener
                            }
                            val remoteUpdatedAt = snapshot.getLong("updatedAt") ?: 0L
                            val localUpdatedAt = appContext.getSharedPreferences(PERSONAL_PREFS, Context.MODE_PRIVATE)
                                .getLong("$scopeKey|updated_at", 0L)
                            val json = snapshot.getString("configJson")
                            val remote = try {
                                if (json.isNullOrBlank()) null
                                else gson.fromJson(json, TypographyStudioConfig::class.java)
                            } catch (_: Exception) {
                                null
                            }
                            if (remote != null && (personalOverrideConfig == null || remoteUpdatedAt >= localUpdatedAt)) {
                                personalOverrideConfig = remote
                                appContext.getSharedPreferences(PERSONAL_PREFS, Context.MODE_PRIVATE)
                                    .edit()
                                    .putString("$scopeKey|config", gson.toJson(remote))
                                    .putLong("$scopeKey|updated_at", maxOf(localUpdatedAt, remoteUpdatedAt))
                                    .apply()
                                recomputeEffectiveConfig()
                            }
                        }
                } catch (_: Throwable) {
                    // Keep local state if Firebase is unavailable in tests/offline mode.
                }
            }
        }
    }

    /**
     * Saves user-personal Font Studio configuration in complete isolation from Admin defaults,
     * Theme & Appearance, Animation Studio, and Card Customization settings.
     */
    fun savePersonalConfig(
        context: Context,
        newConfig: TypographyStudioConfig
    ) {
        val cleanedCategoryOverrides = newConfig.categoryStyles.filterValues { it.isCustomized }
        val normalizedPersonal = if (!newConfig.isGlobalCustomized && cleanedCategoryOverrides.isEmpty()) {
            null
        } else {
            newConfig.copy(categoryStyles = cleanedCategoryOverrides)
        }
        personalOverrideConfig = normalizedPersonal
        recomputeEffectiveConfig()
        saveLocalPersonalConfig(context, normalizedPersonal)
        val (_, uid) = personalIdentity()
        syncPersonalConfigRemote(uid, normalizedPersonal)
    }

    /**
     * Updates preview language without marking global typography as USER_CUSTOM.
     */
    fun updatePreviewLanguage(context: Context, language: String) {
        val existing = personalOverrideConfig
        if (existing != null) {
            val updated = existing.copy(activePreviewLanguage = language)
            personalOverrideConfig = updated
            saveLocalPersonalConfig(context, updated)
            recomputeEffectiveConfig()
        } else {
            _config.value = _config.value.copy(activePreviewLanguage = language)
        }
    }

    /**
     * Pure helper for updating a single category's typography style without touching any other category.
     */
    fun withUpdatedCategoryStyle(
        current: TypographyStudioConfig,
        category: FontCustomizationCategory,
        transform: (CategoryTypographyStyle) -> CategoryTypographyStyle
    ): TypographyStudioConfig {
        val existing = effectiveCategoryStyle(current, category)
        val updatedStyle = transform(existing).copy(isCustomized = true)
        val updatedMap = current.categoryStyles.toMutableMap()
        updatedMap[category.id] = updatedStyle
        return current.copy(categoryStyles = updatedMap)
    }

    /**
     * Pure helper for resetting a single category back to default while preserving the other categories.
     */
    fun withResetCategoryStyle(
        current: TypographyStudioConfig,
        category: FontCustomizationCategory
    ): TypographyStudioConfig {
        val updatedMap = current.categoryStyles.toMutableMap()
        updatedMap.remove(category.id)
        return current.copy(categoryStyles = updatedMap)
    }

    fun updateCategoryStyle(
        context: Context,
        category: FontCustomizationCategory,
        transform: (CategoryTypographyStyle) -> CategoryTypographyStyle
    ) {
        val basePersonal = personalOverrideConfig ?: TypographyStudioConfig(
            activePreviewLanguage = _config.value.activePreviewLanguage,
            isGlobalCustomized = false,
            categoryStyles = emptyMap()
        )
        val existingEffective = effectiveCategoryStyle(_config.value, category)
        val updatedStyle = transform(existingEffective).copy(isCustomized = true)
        val updatedMap = basePersonal.categoryStyles.toMutableMap()
        updatedMap[category.id] = updatedStyle
        savePersonalConfig(context, basePersonal.copy(categoryStyles = updatedMap))
    }

    fun resetCategoryStyle(
        context: Context,
        category: FontCustomizationCategory
    ) {
        val basePersonal = personalOverrideConfig
        if (basePersonal != null) {
            val updatedMap = basePersonal.categoryStyles.toMutableMap()
            updatedMap.remove(category.id)
            savePersonalConfig(context, basePersonal.copy(categoryStyles = updatedMap))
        }
        refreshAdminTypographyDefaults()
    }

    fun applyPersonalPreset(context: Context, mode: String) {
        val base = personalOverrideConfig ?: _config.value
        val updated = buildPresetConfig(base, mode).copy(
            isGlobalCustomized = true,
            categoryStyles = personalOverrideConfig?.categoryStyles ?: emptyMap()
        )
        savePersonalConfig(context, updated)
    }

    fun resetGlobalPresetToAdminDefault(context: Context) {
        val existing = personalOverrideConfig
        if (existing != null) {
            savePersonalConfig(
                context,
                existing.copy(isGlobalCustomized = false)
            )
        }
        refreshAdminTypographyDefaults()
    }

    fun resetPersonalConfig(context: Context) {
        personalOverrideConfig = null
        saveLocalPersonalConfig(context, null)
        val (_, uid) = personalIdentity()
        syncPersonalConfigRemote(uid, null)
        recomputeEffectiveConfig()
        refreshAdminTypographyDefaults()
    }

    private fun refreshAdminTypographyDefaults() {
        val currentAppId = FirebaseAdminSettingsStore.appId()
        FirebaseAdminSettingsStore.refreshOnce(
            settingId = "typography_studio",
            type = TypographyStudioConfig::class.java
        ) { value ->
            if (FirebaseAdminSettingsStore.appId() == currentAppId && value is TypographyStudioConfig) {
                adminBaseConfig = value
                recomputeEffectiveConfig()
            }
        }
    }

    /**
     * Returns the effective style for a category (independent of all other categories).
     */
    fun effectiveCategoryStyle(
        config: TypographyStudioConfig,
        category: FontCustomizationCategory
    ): CategoryTypographyStyle {
        return config.categoryStyles[category.id]
            ?: adminBaseConfig.categoryStyles[category.id]
            ?: category.defaultStyle()
    }

    /**
     * Returns the user-customized style for a category, or null if untouched (so existing Theme &
     * Card Appearance settings remain conflict-free).
     */
    fun customizedCategoryStyleOrNull(
        config: TypographyStudioConfig,
        category: FontCustomizationCategory
    ): CategoryTypographyStyle? {
        return config.categoryStyles[category.id]?.takeIf { it.isCustomized }
    }

    fun getFontPreviewSample(fontItem: AppFontItem): String = when (fontItem.language) {
        "Telugu" -> "అ ఆ ఇ • Aa 123"
        "Hindi" -> "अ आ इ • Aa 123"
        "Tamil" -> "அ ஆ இ • Aa 123"
        "Kannada" -> "ಅ ಆ ಇ • Aa 123"
        "Malayalam" -> "അ ആ ഇ • Aa 123"
        else -> "Aa Bb Cc 123"
    }

    // Preserved for Admin Panel default typography publishing
    fun saveConfig(
        context: Context,
        newConfig: TypographyStudioConfig,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        val appId = FirebaseAdminSettingsStore.appId()
        FirebaseAdminSettingsStore.save(
            settingId = "typography_studio",
            value = newConfig,
            onSuccess = {
                if (FirebaseAdminSettingsStore.appId() == appId) {
                    adminBaseConfig = newConfig
                    recomputeEffectiveConfig()
                }
                if (FirebaseAdminSettingsStore.appId() == appId && newConfig.applyToAllScreens) {
                    val adv = FontSettingsManager.getSettings(context).copy(
                        fontFamily = newConfig.fontFamily,
                        headingFontFamily = newConfig.headingFontFamily,
                        bodyFontFamily = newConfig.fontFamily,
                        titleFontSize = newConfig.titleFontSize,
                        headingFontSize = newConfig.headingFontSize,
                        bodyFontSize = newConfig.bodyFontSize,
                        questionFontSize = newConfig.questionFontSize,
                        optionFontSize = newConfig.optionFontSize,
                        explanationFontSize = newConfig.explanationFontSize,
                        fontWeight = newConfig.fontWeight,
                        headingFontWeight = newConfig.headingFontWeight,
                        bodyFontWeight = newConfig.fontWeight,
                        typographyScale = newConfig.fontScaling,
                        letterSpacingScale = newConfig.letterSpacing
                    )
                    FontSettingsManager.saveSettings(context, adv)
                    LuxuryFontStudioManager.updateConfig(
                        context,
                        LuxuryFontConfig(
                            fontFamily = newConfig.fontFamily,
                            fontSizeSp = newConfig.bodyFontSize,
                            fontWeight = newConfig.fontWeight,
                            textColor = newConfig.textColor,
                            letterSpacing = newConfig.letterSpacing,
                            lineSpacing = newConfig.lineHeightMultiplier,
                            applyScope = "Whole App"
                        )
                    )
                }
                onSuccess()
            },
            onFailure = { error ->
                android.widget.Toast.makeText(
                    context,
                    "Typography settings were not saved to Firebase.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
                onFailure(error)
            }
        )
    }

    private fun buildPresetConfig(current: TypographyStudioConfig, mode: String): TypographyStudioConfig {
        return when (mode) {
            "STANDARD" -> current.copy(
                presetMode = "STANDARD",
                fontFamily = "Inter",
                headingFontFamily = "Roboto",
                titleFontSize = 22f,
                headingFontSize = 20f,
                questionFontSize = 18f,
                optionFontSize = 16f,
                explanationFontSize = 16f,
                bodyFontSize = 16f,
                secondaryLabelFontSize = 13f,
                fontWeight = "Regular",
                headingFontWeight = "Bold",
                letterSpacing = 0.0f,
                lineHeightMultiplier = 1.35f,
                fontScaling = 1.0f
            )
            "PREMIUM_TYPOGRAPHY" -> current.copy(
                presetMode = "PREMIUM_TYPOGRAPHY",
                fontFamily = "Poppins",
                headingFontFamily = "Playfair Display",
                titleFontSize = 24f,
                headingFontSize = 21f,
                questionFontSize = 18f,
                optionFontSize = 16f,
                explanationFontSize = 16f,
                bodyFontSize = 16f,
                secondaryLabelFontSize = 13f,
                fontWeight = "Medium",
                headingFontWeight = "Bold",
                letterSpacing = 0.25f,
                lineHeightMultiplier = 1.45f,
                fontScaling = 1.0f
            )
            "READING_COMFORT" -> current.copy(
                presetMode = "READING_COMFORT",
                fontFamily = "Nunito",
                headingFontFamily = "Lato",
                titleFontSize = 24f,
                headingFontSize = 22f,
                questionFontSize = 20f,
                optionFontSize = 18f,
                explanationFontSize = 18f,
                bodyFontSize = 18f,
                secondaryLabelFontSize = 14f,
                fontWeight = "Regular",
                headingFontWeight = "SemiBold",
                letterSpacing = 0.2f,
                lineHeightMultiplier = 1.6f,
                fontScaling = 1.05f
            )
            else -> current
        }
    }

    fun applyPreset(context: Context, mode: String) {
        saveConfig(context, buildPresetConfig(_config.value, mode))
    }

    fun resetToDefault(context: Context) {
        saveConfig(context, TypographyStudioConfig())
    }

    fun resolveFontFamily(fontName: String?): FontFamily {
        if (fontName.isNullOrBlank()) return FontFamily.Default
        val clean = fontName.trim()
        val cached = fontCache[clean.lowercase()]
        if (cached != null) return cached

        val fontItem = availableFonts.firstOrNull {
            it.displayName.equals(clean, ignoreCase = true) ||
                it.id.equals(clean, ignoreCase = true) ||
                it.id.replace("_", "").equals(clean.replace(" ", "").replace("-", ""), ignoreCase = true)
        }

        val resolved = if (fontItem?.resId != null) {
            try {
                FontFamily(Font(fontItem.resId))
            } catch (_: Exception) {
                fallbackFontFamily(clean)
            }
        } else {
            fallbackFontFamily(clean)
        }

        fontCache[clean.lowercase()] = resolved
        return resolved
    }

    private fun fallbackFontFamily(name: String): FontFamily {
        return when (name.lowercase()) {
            "poppins", "inter", "roboto", "lato", "open sans", "nunito", "sans-serif" -> FontFamily.SansSerif
            "serif", "playfair display", "merriweather", "cinzel" -> FontFamily.Serif
            "monospace", "roboto mono" -> FontFamily.Monospace
            else -> FontFamily.Default
        }
    }

    fun resolveFontWeight(weightName: String?): FontWeight {
        return when (weightName?.lowercase()) {
            "light" -> FontWeight.Light
            "medium" -> FontWeight.Medium
            "semibold", "semi-bold", "semi bold" -> FontWeight.SemiBold
            "bold" -> FontWeight.Bold
            "extrabold", "extra-bold" -> FontWeight.ExtraBold
            else -> FontWeight.Normal
        }
    }

    fun resolveFontStyle(isItalic: Boolean): FontStyle =
        if (isItalic) FontStyle.Italic else FontStyle.Normal

    fun getDynamicTypography(config: TypographyStudioConfig): Typography {
        val bodyFamily = resolveFontFamily(config.fontFamily)
        val headingFamily = resolveFontFamily(config.headingFontFamily)
        val bodyWeight = resolveFontWeight(config.fontWeight)
        val headingWeight = resolveFontWeight(config.headingFontWeight)
        val scale = config.fontScaling.coerceIn(0.8f, 1.4f)
        val letterSpacingSp = config.letterSpacing.sp
        val lineMult = config.lineHeightMultiplier.coerceIn(1.1f, 2.0f)
        val platformStyle = PlatformTextStyle(includeFontPadding = true)

        return Typography(
            titleLarge = TextStyle(
                fontFamily = headingFamily,
                fontWeight = headingWeight,
                fontSize = (config.titleFontSize * scale).sp,
                lineHeight = (config.titleFontSize * scale * lineMult).sp,
                letterSpacing = letterSpacingSp,
                platformStyle = platformStyle
            ),
            titleMedium = TextStyle(
                fontFamily = headingFamily,
                fontWeight = headingWeight,
                fontSize = (config.headingFontSize * scale).sp,
                lineHeight = (config.headingFontSize * scale * lineMult).sp,
                letterSpacing = letterSpacingSp,
                platformStyle = platformStyle
            ),
            titleSmall = TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = ((config.headingFontSize - 2f) * scale).sp,
                lineHeight = ((config.headingFontSize - 2f) * scale * lineMult).sp,
                letterSpacing = letterSpacingSp,
                platformStyle = platformStyle
            ),
            bodyLarge = TextStyle(
                fontFamily = bodyFamily,
                fontWeight = bodyWeight,
                fontSize = (config.bodyFontSize * scale).sp,
                lineHeight = (config.bodyFontSize * scale * lineMult).sp,
                letterSpacing = letterSpacingSp,
                platformStyle = platformStyle
            ),
            bodyMedium = TextStyle(
                fontFamily = bodyFamily,
                fontWeight = bodyWeight,
                fontSize = (config.optionFontSize * scale).sp,
                lineHeight = (config.optionFontSize * scale * lineMult).sp,
                letterSpacing = letterSpacingSp,
                platformStyle = platformStyle
            ),
            bodySmall = TextStyle(
                fontFamily = bodyFamily,
                fontWeight = bodyWeight,
                fontSize = (config.secondaryLabelFontSize * scale).sp,
                lineHeight = (config.secondaryLabelFontSize * scale * lineMult).sp,
                letterSpacing = letterSpacingSp,
                platformStyle = platformStyle
            ),
            labelLarge = TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (config.optionFontSize * scale).sp,
                lineHeight = (config.optionFontSize * scale * lineMult).sp,
                letterSpacing = letterSpacingSp,
                platformStyle = platformStyle
            ),
            labelMedium = TextStyle(
                fontFamily = bodyFamily,
                fontWeight = FontWeight.Medium,
                fontSize = (config.secondaryLabelFontSize * scale).sp,
                lineHeight = (config.secondaryLabelFontSize * scale * lineMult).sp,
                letterSpacing = letterSpacingSp,
                platformStyle = platformStyle
            ),
            labelSmall = TextStyle(
                fontFamily = bodyFamily,
                fontWeight = FontWeight.Normal,
                fontSize = (11f * scale).sp,
                lineHeight = (15f * scale).sp,
                letterSpacing = letterSpacingSp,
                platformStyle = platformStyle
            )
        )
    }

    // Multilingual Sample Content for Live Preview
    fun getSampleContent(language: String): MultilingualSampleContent {
        return when (language.lowercase()) {
            "telugu", "te" -> MultilingualSampleContent(
                languageName = "Telugu (తెలుగు)",
                heading = "భారత రాజ్యాంగం మరియు రాజకీయ వ్యవస్థ",
                paragraph = "భారత రాజ్యాంగం భారతదేశపు అత్యున్నత చట్టం. ఇది ప్రాథమిక రాజకీయ సూత్రాలు, హక్కులు మరియు విధులను సమగ్రంగా నిర్దేశిస్తుంది.",
                mcqQuestion = "భారత రాజ్యాంగంలోని ఏ అధికరణం చట్టం ముందు అందరూ సమానులే అనే ప్రాథమిక హక్కును కల్పిస్తుంది?",
                optionA = "A. అధికరణం 12",
                optionB = "B. అధికరణం 14",
                optionC = "C. అధికరణం 19",
                optionD = "D. అధికరణం 21",
                explanation = "అధికరణం 14 ప్రకారం భారతదేశ భూభాగంలో ఏ వ్యక్తికైనా చట్టం ముందు సమానత్వాన్ని లేదా సమాన చట్టపరమైన రక్షణను ప్రభుత్వం నిరాకరించకూడదు."
            )
            "hindi", "hi" -> MultilingualSampleContent(
                languageName = "Hindi (हिन्दी)",
                heading = "भारतीय संविधान एवं राज्यव्यवस्था",
                paragraph = "भारत का संविधान भारत का सर्वोच्च विधान है, जो मौलिक राजनीतिक सिद्धांतों, अधिकारों और कर्तव्यों को निर्धारित करता है।",
                mcqQuestion = "भारतीय संविधान का कौन सा अनुच्छेद विधि के समक्ष समता की गारंटी देता है?",
                optionA = "A. अनुच्छेद 12",
                optionB = "B. अनुच्छेद 14",
                optionC = "C. अनुच्छेद 19",
                optionD = "D. अनुच्छेद 21",
                explanation = "अनुच्छेद 14 के अनुसार राज्य भारत के राज्यक्षेत्र में किसी व्यक्ति को विधि के समक्ष समता से या विधियों के समान संरक्षण से वंचित नहीं करेगा।"
            )
            "tamil", "ta" -> MultilingualSampleContent(
                languageName = "Tamil (தமிழ்)",
                heading = "இந்திய அரசியலமைப்பு மற்றும் ஆட்சிமுறை",
                paragraph = "இந்திய அரசியலமைப்பு இந்தியாவின் மிக உயர்ந்த சட்டமாகும். இது அடிப்படை உரிமைகளையும் குடிமக்கள் கடமைகளையும் வரையறுக்கிறது.",
                mcqQuestion = "சட்டத்தின் முன் அனைவரும் சமம் என்பதை உத்தரவாதம் செய்யும் இந்திய அரசியலமைப்பு பிரிவு எது?",
                optionA = "A. பிரிவு 12",
                optionB = "B. பிரிவு 14",
                optionC = "C. பிரிவு 19",
                optionD = "D. பிரிவு 21",
                explanation = "பிரிவு 14 இந்திய எல்லைக்குள் எவருக்கும் சட்டத்தின் முன் சமத்துவத்தையோ அல்லது சமமான சட்டப் பாதுகாப்பையோ அரசு மறுக்கக்கூடாது எனக் கூறுகிறது."
            )
            "kannada", "kn" -> MultilingualSampleContent(
                languageName = "Kannada (ಕನ್ನಡ)",
                heading = "ಭಾರತೀಯ ಸಂವಿಧಾನ ಮತ್ತು ರಾಜಕೀಯ ವ್ಯವಸ್ಥೆ",
                paragraph = "ಭಾರತದ ಸಂವಿಧಾನವು ಭಾರತದ ಪರಮೋಚ್ಚ ಕಾನೂನಾಗಿದ್ದು, ಮೂಲಭೂತ ಹಕ್ಕುಗಳು ಮತ್ತು ನಾಗರಿಕರ ಕರ್ತವ್ಯಗಳನ್ನು ನಿಗದಿಪಡಿಸುತ್ತದೆ.",
                mcqQuestion = "ಕಾನೂನಿನ ಮುಂದೆ ಸಮಾನತೆಯನ್ನು ಖಾತರಿಪಡಿಸುವ ಭಾರತೀಯ ಸಂವಿಧಾನದ ವಿಧಿ ಯಾವುದು?",
                optionA = "A. ವಿಧಿ 12",
                optionB = "B. ವಿಧಿ 14",
                optionC = "C. ವಿಧಿ 19",
                optionD = "D. ವಿಧಿ 21",
                explanation = "ವಿಧಿ 14 ರ ಪ್ರಕಾರ ಭಾರತದ ಭೂಪ್ರದೇಶದಲ್ಲಿ ಯಾವುದೇ ವ್ಯಕ್ತಿಗೆ ಕಾನೂನಿನ ಮುಂದೆ ಸಮಾನತೆಯನ್ನು ಅಥವಾ ಸಮಾನ ರಕ್ಷಣೆಯನ್ನು ನಿರಾಕರಿಸುವಂತಿಲ್ಲ."
            )
            "malayalam", "ml" -> MultilingualSampleContent(
                languageName = "Malayalam (മലയാളം)",
                heading = "ഇന്ത്യൻ ഭരണഘടനയും രാഷ്ട്രീയവും",
                paragraph = "ഇന്ത്യയുടെ പരമോന്നത നിയമമാണ് ഇന്ത്യൻ ഭരണഘടന. ഇത് മൗലികാവകാശങ്ങളും പൗരൻമാരുടെ ചുമതലകളും നിർവചിക്കുന്നു.",
                mcqQuestion = "നിയമത്തിന് മുന്നിൽ തുല്യത ഉറപ്പുനൽകുന്ന ഇന്ത്യൻ ഭരണഘടനാ വകുപ്പ് ഏതാണ്?",
                optionA = "A. വകുപ്പ് 12",
                optionB = "B. വകുപ്പ് 14",
                optionC = "C. വകുപ്പ് 19",
                optionD = "D. വകുപ്പ് 21",
                explanation = "വകുപ്പ് 14 അനുസരിച്ച് ഇന്ത്യയുടെ പ്രദേശത്ത് ഏതൊരു വ്യക്തിക്കും നിയമത്തിന് മുന്നിൽ തുല്യതയോ തുല്യമായ നിയമ പരിരക്ഷയോ നിഷേധിക്കാൻ പാടില്ല."
            )
            else -> MultilingualSampleContent(
                languageName = "English",
                heading = "Indian Constitution & Polity",
                paragraph = "The Constitution of India is the supreme law of India, framing fundamental political principles, procedures, practices, rights, and duties.",
                mcqQuestion = "Which Article of the Constitution of India guarantees the Right to Equality before Law?",
                optionA = "A. Article 12",
                optionB = "B. Article 14",
                optionC = "C. Article 19",
                optionD = "D. Article 21",
                explanation = "Article 14 declares that the State shall not deny to any person equality before the law or the equal protection of the laws within the territory of India."
            )
        }
    }
}

data class MultilingualSampleContent(
    val languageName: String,
    val heading: String,
    val paragraph: String,
    val mcqQuestion: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val explanation: String
)
