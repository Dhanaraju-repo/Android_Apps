package com.example.util

import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import com.example.model.parseHexColor
import com.google.firebase.firestore.SetOptions
import com.google.gson.Gson
import kotlinx.coroutines.tasks.await

data class ContentDesignTheme(
    val themeName: String = "Elegant Lavender",
    val screenBackgroundHex: String = "#FFF8F0",
    val titleBackgroundHex: String = "#E8E4F8",
    val sectionBackgroundHex: String = "#E2F2E8",
    val subheadingBackgroundHex: String = "#FCE8D8",
    val contentBackgroundHex: String = "#FFF1D6",
    val importantBackgroundHex: String = "#E1F0FA",
    val definitionBackgroundHex: String = "#EDE9F8",
    val exampleBackgroundHex: String = "#FCE8D8",
    val takeawayBackgroundHex: String = "#E2F2E8",
    val borderHex: String = "#C9C1DF",
    val primaryTextHex: String = "#344054",
    val secondaryTextHex: String = "#667085",
    val titleTextHex: String = "#344054",
    val sectionTextHex: String = "#344054",
    val subheadingTextHex: String = "#344054",
    val contentTextHex: String = "#344054",
    val fontFamily: String = "Inter",
    val titleFontFamily: String = "Inter",
    val sectionFontFamily: String = "Inter",
    val subheadingFontFamily: String = "Inter",
    val bodyFontFamily: String = "Inter",
    val titleFontSizeSp: Float = 22f,
    val titleFontWeight: Int = 700,
    val sectionFontSizeSp: Float = 18f,
    val sectionFontWeight: Int = 700,
    val subheadingFontSizeSp: Float = 16f,
    val subheadingFontWeight: Int = 600,
    val bodyFontSizeSp: Float = 15f,
    val bodyFontWeight: Int = 400,
    val lineHeightMultiplier: Float = 1.65f,
    val titleLineHeightMultiplier: Float = 1.3f,
    val sectionLineHeightMultiplier: Float = 1.35f,
    val subheadingLineHeightMultiplier: Float = 1.4f,
    val bodyLineHeightMultiplier: Float = 1.65f,
    val letterSpacingSp: Float = 0f,
    val titleLetterSpacingSp: Float = 0f,
    val sectionLetterSpacingSp: Float = 0f,
    val subheadingLetterSpacingSp: Float = 0f,
    val bodyLetterSpacingSp: Float = 0f,
    val paragraphSpacingDp: Float = 12f,
    val headingAlignment: String = "START",
    val textAlignment: String = "START",
    val contentWidthDp: Float = 920f,
    val cardPaddingDp: Float = 16f,
    val cardMarginDp: Float = 8f,
    val borderRadiusDp: Float = 16f,
    val borderThicknessDp: Float = 1f,
    val shadowIntensity: Float = 1f
) {
    fun color(hex: String, fallback: androidx.compose.ui.graphics.Color) =
        parseHexColor(hex, fallback)
}

private val CONTENT_DESIGN_MODULES = listOf("SUBJECTS", "UNITS", "TOPICS")
private fun defaultContentDesignTheme() = ContentDesignTheme()

data class ContentDesignStudioState(
    val published: Map<String, ContentDesignTheme> = emptyMap(),
    val drafts: Map<String, ContentDesignTheme> = emptyMap(),
    val previous: Map<String, ContentDesignTheme> = emptyMap(),
    val active: Map<String, Boolean> = emptyMap(),
    val namedThemes: Map<String, Map<String, ContentDesignTheme>> = emptyMap(),
    val updatedAt: Long = 0L
) {
    companion object {
        fun defaults() = ContentDesignStudioState(
            published = CONTENT_DESIGN_MODULES.associateWith { defaultContentDesignTheme() },
            drafts = CONTENT_DESIGN_MODULES.associateWith { defaultContentDesignTheme() },
            active = CONTENT_DESIGN_MODULES.associateWith { true }
        )
    }
}

object ContentDesignStudioManager {
    private const val TAG = "ContentDesignStudio"
    private const val CONFIG_FIELD = "contentDesignStudio"
    private val gson = Gson()
    private val configs = mutableStateMapOf<String, ContentDesignStudioState>()

    val modules = CONTENT_DESIGN_MODULES

    data class PremiumCardGradientPreset(
        val name: String,
        val startHex: String,
        val endHex: String,
        val borderHex: String
    )

    // Ten authoritative premium gradients for Subjects, Units & Topics cards
    val premiumGradients = listOf(
        PremiumCardGradientPreset("Royal Blue", "#1D4ED8", "#3B82F6", "#93C5FD"),
        PremiumCardGradientPreset("Royal Purple", "#6D28D9", "#9333EA", "#C4B5FD"),
        PremiumCardGradientPreset("Teal Green", "#0F766E", "#14B8A6", "#5EEAD4"),
        PremiumCardGradientPreset("Rose Pink", "#BE185D", "#EC4899", "#F9A8D4"),
        PremiumCardGradientPreset("Nature Green", "#15803D", "#22C55E", "#86EFAC"),
        PremiumCardGradientPreset("Sky Blue", "#0284C7", "#38BDF8", "#7DD3FC"),
        PremiumCardGradientPreset("Indigo", "#3730A3", "#6366F1", "#A5B4FC"),
        PremiumCardGradientPreset("Premium Orange", "#C2410C", "#F97316", "#FDBA74"),
        PremiumCardGradientPreset("Golden Yellow", "#B45309", "#F59E0B", "#FCD34D"),
        PremiumCardGradientPreset("Crimson Red", "#B91C1C", "#EF4444", "#FCA5A5")
    )

    fun findPremiumGradientPreset(name: String?): PremiumCardGradientPreset? {
        val clean = name?.trim().orEmpty()
        if (clean.isBlank()) return null
        return premiumGradients.firstOrNull { it.name.equals(clean, ignoreCase = true) }
    }

    /**
     * Resolves an entity's gradient theme preset:
     * 1. Admin-selected preset name (if valid)
     * 2. Deterministic default preset from the 10 authoritative premium gradients
     */
    fun resolvePremiumGradientPreset(
        selectedThemeName: String?,
        fallbackSeed: String = "",
        defaultIndex: Int = 0
    ): PremiumCardGradientPreset {
        findPremiumGradientPreset(selectedThemeName)?.let { return it }
        val index = if (defaultIndex >= 0) {
            defaultIndex % premiumGradients.size
        } else {
            Math.floorMod(fallbackSeed.hashCode(), premiumGradients.size)
        }
        return premiumGradients[index]
    }

    /**
     * Enforces card display priority: Uploaded image → Selected gradient → Default premium gradient.
     */
    fun resolveCardBackgroundPriority(
        imageUrl: String?,
        selectedGradientStartHex: String?,
        selectedGradientEndHex: String?,
        defaultIndex: Int = 0
    ): Pair<String, String> {
        val hasImage = !imageUrl.isNullOrBlank()
        if (hasImage) return "IMAGE" to imageUrl!!.trim()
        val hasSelected = !selectedGradientStartHex.isNullOrBlank() && !selectedGradientEndHex.isNullOrBlank()
        if (hasSelected) return "GRADIENT" to "${selectedGradientStartHex!!.trim()}|${selectedGradientEndHex!!.trim()}"
        val fallback = premiumGradients[Math.floorMod(defaultIndex, premiumGradients.size)]
        return "DEFAULT_GRADIENT" to "${fallback.startHex}|${fallback.endHex}"
    }

    /**
     * Enforces card display priority using named admin-selected theme presets:
     * Uploaded image → Admin-selected premium gradient → Default premium gradient.
     */
    fun resolveEntityCardDisplayPriority(
        imageUrl: String?,
        selectedThemeName: String?,
        defaultIndex: Int = 0
    ): Pair<String, String> {
        val cleanImage = imageUrl?.trim().orEmpty()
        if (cleanImage.isNotBlank()) return "IMAGE" to cleanImage
        val selectedPreset = findPremiumGradientPreset(selectedThemeName)
        if (selectedPreset != null) {
            return "GRADIENT" to "${selectedPreset.startHex}|${selectedPreset.endHex}"
        }
        val fallback = premiumGradients[Math.floorMod(defaultIndex, premiumGradients.size)]
        return "DEFAULT_GRADIENT" to "${fallback.startHex}|${fallback.endHex}"
    }

    val presetNames = listOf(
        "Elegant Lavender",
        "Soft Mint Professional",
        "Peach Editorial",
        "Sky Blue Premium",
        "Pastel Rose",
        "Champagne Editorial",
        "Premium Multi-Pastel"
    ) + premiumGradients.map { it.name }

    fun stateFor(appId: String): ContentDesignStudioState {
        val normalized = TenantAuthManager.normalizeInternalAppId(appId)
        return configs[normalized] ?: configs["global"] ?: ContentDesignStudioState.defaults()
    }

    fun resolveTheme(appId: String, module: String): ContentDesignTheme {
        val state = stateFor(appId)
        val key = normalizeModule(module)
        if (state.active[key] == false) return defaultContentDesignTheme()
        return state.published[key] ?: defaultContentDesignTheme()
    }

    /**
     * Resolves published Content Design Studio overrides for Subject, Unit, or Topic cards.
     * Returns null if no custom published theme is active for this app + module so defaults remain intact.
     */
    fun resolvePublishedModuleThemeOrNull(appId: String, module: String): ContentDesignTheme? {
        val normalized = TenantAuthManager.normalizeInternalAppId(appId)
        val state = configs[normalized] ?: configs["global"] ?: return null
        val key = normalizeModule(module)
        if (state.active[key] == false) return null
        return state.published[key]
    }

    fun defaultForModule(module: String): ContentDesignTheme = defaultContentDesignTheme()

    fun preset(name: String): ContentDesignTheme {
        val base = defaultContentDesignTheme()
        return when (name) {
            "Soft Mint Professional" -> base.copy(
                themeName = name,
                screenBackgroundHex = "#F3F8F1",
                titleBackgroundHex = "#DDEFE4",
                sectionBackgroundHex = "#DDF0E4",
                subheadingBackgroundHex = "#F2EAD7",
                contentBackgroundHex = "#F7F1DE",
                importantBackgroundHex = "#E3F0F7",
                borderHex = "#B8D5C2"
            )
            "Peach Editorial" -> base.copy(
                themeName = name,
                screenBackgroundHex = "#FFF5EC",
                titleBackgroundHex = "#F9E1D2",
                sectionBackgroundHex = "#E4F0E3",
                subheadingBackgroundHex = "#F8E2D5",
                contentBackgroundHex = "#FFF0DC",
                borderHex = "#E8C6B3"
            )
            "Sky Blue Premium" -> base.copy(
                themeName = name,
                screenBackgroundHex = "#F1F7FB",
                titleBackgroundHex = "#DBE9F7",
                sectionBackgroundHex = "#E0F0E7",
                subheadingBackgroundHex = "#F8E8D8",
                contentBackgroundHex = "#F7F0DF",
                importantBackgroundHex = "#DCECF8",
                borderHex = "#B9D2E5"
            )
            "Pastel Rose" -> base.copy(
                themeName = name,
                screenBackgroundHex = "#FFF4F5",
                titleBackgroundHex = "#F4E1EA",
                sectionBackgroundHex = "#E2F1E6",
                subheadingBackgroundHex = "#F9E4D9",
                contentBackgroundHex = "#FFF0DF",
                borderHex = "#E1C5D2"
            )
            "Champagne Editorial" -> base.copy(
                themeName = name,
                screenBackgroundHex = "#FBF6EA",
                titleBackgroundHex = "#EAE4D2",
                sectionBackgroundHex = "#E3EFE3",
                subheadingBackgroundHex = "#F6E5D2",
                contentBackgroundHex = "#F8EFD9",
                borderHex = "#D9CFB7"
            )
            "Premium Multi-Pastel" -> base.copy(
                themeName = name,
                screenBackgroundHex = "#FFF8F0",
                titleBackgroundHex = "#E8E4F8",
                sectionBackgroundHex = "#E2F2E8",
                subheadingBackgroundHex = "#FCE8D8",
                contentBackgroundHex = "#FFF1D6",
                importantBackgroundHex = "#E1F0FA",
                takeawayBackgroundHex = "#E2F2E8",
                borderHex = "#C9C1DF"
            )
            else -> {
                val matchedGradient = premiumGradients.firstOrNull { it.name.equals(name, ignoreCase = true) }
                if (matchedGradient != null) {
                    base.copy(
                        themeName = matchedGradient.name,
                        screenBackgroundHex = "#FDF2F8",
                        titleBackgroundHex = matchedGradient.startHex,
                        sectionBackgroundHex = matchedGradient.endHex,
                        borderHex = matchedGradient.borderHex,
                        titleTextHex = "#FFFFFF",
                        sectionTextHex = "#FFFFFF",
                        borderRadiusDp = 16f,
                        shadowIntensity = 1.5f
                    )
                } else {
                    base.copy(themeName = "Elegant Lavender")
                }
            }
        }
    }

    suspend fun refresh(appId: String) {
        val normalized = TenantAuthManager.normalizeInternalAppId(appId)
        try {
            val appSnapshot = FirebaseSyncManager.firestore
                .collection("card_border_configs").document(normalized).get().await()
            val appState = appSnapshot.getString(CONFIG_FIELD)?.let(::decode)
            if (appState != null) {
                configs[normalized] = appState
                return
            }

            val globalSnapshot = FirebaseSyncManager.firestore
                .collection("card_border_configs").document("global").get().await()
            val globalState = globalSnapshot.getString(CONFIG_FIELD)?.let(::decode)
            if (globalState != null) configs["global"] = globalState
        } catch (error: Exception) {
            Log.w(TAG, "Unable to load content design settings for $normalized", error)
        }
    }

    suspend fun save(appIds: List<String>, state: ContentDesignStudioState): Result<Unit> {
        val targets = appIds.map {
            if (it.equals("global", ignoreCase = true)) "global"
            else TenantAuthManager.normalizeInternalAppId(it)
        }.filter { it.isNotBlank() }.distinct()
        if (targets.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one app."))

        return runCatching {
            val payload = mapOf(
                CONFIG_FIELD to gson.toJson(state),
                "contentDesignUpdatedAt" to System.currentTimeMillis()
            )
            targets.forEach { id ->
                FirebaseSyncManager.firestore.collection("card_border_configs")
                    .document(id).set(payload, SetOptions.merge()).await()
            }
            targets.forEach { configs[it] = state }
            Unit
        }
    }

    private fun decode(json: String): ContentDesignStudioState? =
        runCatching { gson.fromJson(json, ContentDesignStudioState::class.java) }.getOrNull()

    private fun normalizeModule(module: String): String =
        module.uppercase().let { if (it in CONTENT_DESIGN_MODULES) it else "SUBJECTS" }
}
