package com.example.util

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import com.example.data.SampleData
import com.example.model.CardTypeAppearanceConfig
import com.example.model.ComponentAnimationSpec
import com.example.model.DynamicThemeColorField
import com.example.model.DynamicThemeConfigModel
import com.example.model.GlobalAnimationMasterConfig
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Explicit override source state tracked independently per customizable settings category.
 * - [ADMIN_DEFAULT]: Automatically follows live Admin configuration updates.
 * - [USER_CUSTOM]: Uses the user's independently saved override and is protected from Admin updates.
 */
enum class PreferenceOverrideState {
    ADMIN_DEFAULT,
    USER_CUSTOM;

    val isUserCustom: Boolean get() = this == USER_CUSTOM
    val isAdminDefault: Boolean get() = this == ADMIN_DEFAULT
    val badgeLabel: String get() = if (this == USER_CUSTOM) "My Custom Settings" else "Admin Default"
}

/**
 * UID + tenant + app isolated User Preference Override Manager.
 *
 * Separation guarantee:
 * - Admin defaults live in SampleData / AnimationConfigManager / TypographyStudioManager / PracticeAppearanceManager.
 * - This manager ONLY stores explicit per-category user overrides.
 * - Each category (subject, unit, topic, sets, subtopics cards; per-group theme colors;
 *   animation master vs per-component targets) tracks its override state independently.
 * - Admin updates never overwrite USER_CUSTOM categories, and Reset to Admin Default removes only
 *   the targeted category override and immediately hydrates the latest Admin default.
 */
object UserPersonalSettingsManager {
    private const val TAG = "UserPersonalSettings"
    private const val PREFS = "user_personal_settings_v1"
    private val gson = Gson()

    val animationOverridesCache = mutableStateMapOf<String, String>()
    val cardDesignCache = mutableStateMapOf<String, CardTypeAppearanceConfig>()
    val themeColorOverridesCache = mutableStateMapOf<String, String>()
    val themeRevision = mutableIntStateOf(0)
    val overrideRevision = mutableIntStateOf(0)

    private var activePersonalListenerKey: String? = null
    private var activePersonalListener: ListenerRegistration? = null

    private val userCustomizableCardCategories = listOf("sets", "subtopics")

    fun isUserCustomizableCardCategory(category: String): Boolean =
        category.trim().lowercase() in userCustomizableCardCategories

    fun isShadowFreeCardCategory(category: String): Boolean {
        val normalized = category.trim().lowercase()
        return normalized == "sets" || normalized == "subtopics"
    }

    private fun enforceShadowPolicy(
        category: String,
        config: CardTypeAppearanceConfig
    ): CardTypeAppearanceConfig {
        return if (isShadowFreeCardCategory(category)) {
            config.copy(shadowEnabled = false, titleBackgroundShadowEnabled = false)
        } else {
            config
        }
    }

    fun initialize(context: Context) {
        val (key, uid) = identity(context)
        val appContext = context.applicationContext ?: context
        getAnimationOverrides(appContext).forEach { (entryKey, value) ->
            animationOverridesCache["$key|animation|$entryKey"] = value
        }
        getPersonalThemeColorOverrides(appContext).forEach { (entryKey, value) ->
            themeColorOverridesCache["$key|theme|$entryKey"] = value
        }
        userCustomizableCardCategories.forEach { category ->
            getCardDesign(appContext, category)
        }
        overrideRevision.intValue++
        if (uid.isNotBlank()) {
            startPersonalSettingsRealtimeSync(appContext, key, uid)
        } else {
            detachPersonalRealtimeSync()
        }
    }

    fun detachPersonalRealtimeSync() {
        try {
            activePersonalListener?.remove()
        } catch (_: Throwable) {
        }
        activePersonalListener = null
        activePersonalListenerKey = null
    }

    fun clearInMemoryCaches() {
        detachPersonalRealtimeSync()
        animationOverridesCache.clear()
        cardDesignCache.clear()
        themeColorOverridesCache.clear()
        themeRevision.intValue++
        overrideRevision.intValue++
    }

    private fun identity(context: Context?): Pair<String, String> {
        val binding = TenantAuthManager.resolveActiveTenantBinding(
            appIdOverride = SampleData.currentActiveAppId.value,
            context = context
        )
        val appId = binding.internalAppTenantId
        val projectId = binding.firebaseProjectId.ifBlank { "unassigned-project" }
        val tenantId = binding.firebaseAuthTenantId
        val verifiedIdentity = TenantAuthManager.currentAccountIdentity(
            appIdOverride = appId,
            context = context
        )
        val remoteUid = verifiedIdentity?.uid.orEmpty()
        val localUid = remoteUid.ifBlank {
            TenantAuthManager.resolveScopedUserId(appIdOverride = appId, context = context)
        }
        return Pair("$projectId|$appId|$tenantId|${localUid.ifBlank { "local-user" }}", remoteUid)
    }

    fun currentScopeKey(): String = identity(null).first

    private fun animationCacheKey(screenKey: String, targetName: String): String =
        "${currentScopeKey()}|animation|$screenKey|$targetName"

    private fun cardCacheKey(category: String): String =
        "${currentScopeKey()}|card|${category.trim().lowercase()}"

    private fun ensureUserDocumentAndRun(uid: String, action: () -> Unit) {
        if (uid.isBlank()) return
        try {
            val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
            val verifiedIdentity = TenantAuthManager.currentAccountIdentity(appIdOverride = appId)
            if (verifiedIdentity == null || verifiedIdentity.uid != uid) {
                Log.w(TAG, "Skipping remote personal settings sync: FirebaseAuth user does not match active tenant '$appId'.")
                return
            }
            val binding = TenantAuthManager.resolveBindingForAppId(appId)
            val tenantId = binding.firebaseAuthTenantId
            val userDoc = FirebaseSyncManager.firestore.collection("apps").document(appId)
                .collection("users").document(uid)
            userDoc.set(
                mapOf(
                    "appId" to appId,
                    "internalAppTenantId" to appId,
                    "firebaseAuthTenantId" to tenantId,
                    "firebaseProjectId" to binding.firebaseProjectId,
                    "uid" to uid,
                    "firebaseUid" to uid
                ),
                SetOptions.merge()
            ).addOnSuccessListener {
                action()
            }.addOnFailureListener { error ->
                // Even if merge fails (e.g. rules or offline), still try writing personal_settings doc
                Log.w(TAG, "User identity merge notice before personal_settings write: ${error.message}")
                action()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Skipping remote personal settings sync: ${t.message}")
        }
    }

    // =========================================================================
    // GRANULAR OVERRIDE STATE QUERIES (ADMIN_DEFAULT vs USER_CUSTOM)
    // =========================================================================

    fun getCardDesignOverrideState(context: Context?, category: String): PreferenceOverrideState {
        overrideRevision.intValue
        val normalized = category.trim().lowercase()
        if (!isUserCustomizableCardCategory(normalized)) return PreferenceOverrideState.ADMIN_DEFAULT
        val hasCardOverride = if (context != null) {
            getCardDesign(context, normalized) != null
        } else {
            cardDesignCache.containsKey(cardCacheKey(normalized))
        }
        if (hasCardOverride) return PreferenceOverrideState.USER_CUSTOM

        // For Sets and Subtopics, theme color overrides in their respective group also count as USER_CUSTOM
        val themeGroup = when (normalized) {
            "sets" -> "Sets Cards"
            "subtopics" -> "Subtopics Cards"
            else -> null
        }
        if (themeGroup != null && getThemeColorGroupOverrideState(context, themeGroup).isUserCustom) {
            return PreferenceOverrideState.USER_CUSTOM
        }
        return PreferenceOverrideState.ADMIN_DEFAULT
    }

    fun getThemeColorGroupOverrideState(context: Context?, group: String): PreferenceOverrideState {
        themeRevision.intValue
        overrideRevision.intValue
        val scopeKey = currentScopeKey()
        val fields = DynamicThemeColorField.entries.filter { it.group == group }
        if (fields.isEmpty()) return PreferenceOverrideState.ADMIN_DEFAULT
        val hasCacheOverride = fields.any { field ->
            !themeColorOverridesCache["$scopeKey|theme|${field.name}"].isNullOrBlank()
        }
        if (hasCacheOverride) return PreferenceOverrideState.USER_CUSTOM
        if (context != null) {
            val stored = getPersonalThemeColorOverrides(context)
            if (fields.any { field -> !stored[field.name].isNullOrBlank() }) {
                return PreferenceOverrideState.USER_CUSTOM
            }
        }
        return PreferenceOverrideState.ADMIN_DEFAULT
    }

    fun getThemeAppearanceOverrideState(context: Context?): PreferenceOverrideState {
        themeRevision.intValue
        overrideRevision.intValue
        val scopeKey = currentScopeKey()
        val prefix = "$scopeKey|theme|"
        if (themeColorOverridesCache.entries.any { it.key.startsWith(prefix) && it.value.isNotBlank() }) {
            return PreferenceOverrideState.USER_CUSTOM
        }
        if (context != null && getPersonalThemeColorOverrides(context).isNotEmpty()) {
            return PreferenceOverrideState.USER_CUSTOM
        }
        return PreferenceOverrideState.ADMIN_DEFAULT
    }

    fun getAnimationMasterOverrideState(): PreferenceOverrideState {
        overrideRevision.intValue
        val cacheKey = "${currentScopeKey()}|animation|master_config"
        return if (!animationOverridesCache[cacheKey].isNullOrBlank()) {
            PreferenceOverrideState.USER_CUSTOM
        } else {
            PreferenceOverrideState.ADMIN_DEFAULT
        }
    }

    fun getAnimationTargetOverrideState(
        targetName: String,
        screenKey: String? = null
    ): PreferenceOverrideState {
        overrideRevision.intValue
        val scopeKey = currentScopeKey()
        val hasSpec = !animationOverridesCache["$scopeKey|animation|component|$targetName"].isNullOrBlank()
        val hasScreenStyle = !screenKey.isNullOrBlank() &&
            !animationOverridesCache["$scopeKey|animation|$screenKey|$targetName"].isNullOrBlank()
        return if (hasSpec || hasScreenStyle) {
            PreferenceOverrideState.USER_CUSTOM
        } else {
            PreferenceOverrideState.ADMIN_DEFAULT
        }
    }

    fun customizedAnimationTargetCount(): Int {
        overrideRevision.intValue
        val prefix = "${currentScopeKey()}|animation|component|"
        return animationOverridesCache.keys.count { it.startsWith(prefix) }
    }

    fun getAnimationOverallOverrideState(): PreferenceOverrideState {
        overrideRevision.intValue
        val prefix = "${currentScopeKey()}|animation|"
        return if (animationOverridesCache.entries.any { it.key.startsWith(prefix) && it.value.isNotBlank() }) {
            PreferenceOverrideState.USER_CUSTOM
        } else {
            PreferenceOverrideState.ADMIN_DEFAULT
        }
    }

    fun getAnyCardDesignOverrideState(context: Context?): PreferenceOverrideState {
        overrideRevision.intValue
        return if (userCustomizableCardCategories.any { getCardDesignOverrideState(context, it).isUserCustom }) {
            PreferenceOverrideState.USER_CUSTOM
        } else {
            PreferenceOverrideState.ADMIN_DEFAULT
        }
    }

    fun customizedCardCategoryCount(context: Context?): Int {
        overrideRevision.intValue
        return userCustomizableCardCategories.count { getCardDesignOverrideState(context, it).isUserCustom }
    }

    // =========================================================================
    // THEME & APPEARANCE OVERRIDES (PER-FIELD & PER-GROUP)
    // =========================================================================

    fun getPersonalThemeColorOverrides(context: Context): Map<String, String> {
        val (key, _) = identity(context)
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("$key|theme_colors", null)
        return try {
            if (json.isNullOrBlank()) emptyMap()
            else gson.fromJson(json, object : TypeToken<Map<String, String>>() {}.type)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun applyPersonalThemeColorOverrides(
        config: DynamicThemeConfigModel,
        appId: String = SampleData.currentActiveAppId.value
    ): DynamicThemeConfigModel {
        if (appId != SampleData.currentActiveAppId.value) return config
        themeRevision.intValue
        val scopeKey = currentScopeKey()
        return DynamicThemeColorField.entries.fold(config) { current, field ->
            val override = themeColorOverridesCache["$scopeKey|theme|${field.name}"]
            if (override.isNullOrBlank()) current else field.write(current, override)
        }
    }

    fun setPersonalThemeColor(context: Context, field: DynamicThemeColorField, colorHex: String) {
        setPersonalThemeColors(context, mapOf(field to colorHex))
    }

    fun setPersonalThemeColors(context: Context, updates: Map<DynamicThemeColorField, String>) {
        if (updates.isEmpty()) return
        val (key, uid) = identity(context)
        val overrides = getPersonalThemeColorOverrides(context).toMutableMap()
        updates.forEach { (field, colorHex) -> overrides[field.name] = colorHex }
        savePersonalThemeColors(context, key, overrides)
        updates.forEach { (field, colorHex) ->
            themeColorOverridesCache["$key|theme|${field.name}"] = colorHex
        }
        themeRevision.intValue++
        overrideRevision.intValue++
        syncPersonalThemeColors(uid, overrides)
    }

    /**
     * Resets ONLY the theme color overrides belonging to [group] (e.g. "Sets Cards" or "Subtopics Cards"),
     * preserving overrides in all other groups, and immediately refreshes Admin defaults.
     */
    fun resetPersonalThemeColorsForGroup(context: Context, group: String) {
        val (key, uid) = identity(context)
        val groupFieldNames = DynamicThemeColorField.entries
            .filter { it.group == group }
            .map { it.name }
            .toSet()
        if (groupFieldNames.isEmpty()) return

        val overrides = getPersonalThemeColorOverrides(context).toMutableMap()
        groupFieldNames.forEach { fieldName ->
            overrides.remove(fieldName)
            themeColorOverridesCache.remove("$key|theme|$fieldName")
        }

        if (overrides.isEmpty()) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove("$key|theme_colors")
                .apply()
            deletePersonalThemeColorsRemote(uid)
        } else {
            savePersonalThemeColors(context, key, overrides)
            syncPersonalThemeColors(uid, overrides)
        }

        themeRevision.intValue++
        overrideRevision.intValue++
        FirebaseSyncManager.refreshAdminCardAndThemeDefaults(SampleData.currentActiveAppId.value)
    }

    fun resetPersonalThemeColors(context: Context) {
        val (key, uid) = identity(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove("$key|theme_colors")
            .apply()
        val prefix = "$key|theme|"
        themeColorOverridesCache.keys.filter { it.startsWith(prefix) }.forEach(themeColorOverridesCache::remove)
        themeRevision.intValue++
        overrideRevision.intValue++
        deletePersonalThemeColorsRemote(uid)
        FirebaseSyncManager.refreshAdminCardAndThemeDefaults(SampleData.currentActiveAppId.value)
    }

    private fun savePersonalThemeColors(context: Context, key: String, overrides: Map<String, String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("$key|theme_colors", gson.toJson(overrides))
            .putLong("$key|theme_colors_updated_at", System.currentTimeMillis())
            .apply()
    }

    private fun syncPersonalThemeColors(uid: String, overrides: Map<String, String>) {
        if (uid.isBlank()) return
        val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
        val tenantId = TenantAuthManager.resolveBindingForAppId(appId).firebaseAuthTenantId
        ensureUserDocumentAndRun(uid) {
            FirebaseSyncManager.firestore.collection("apps").document(appId)
                .collection("users").document(uid)
                .collection("personal_settings").document("theme_appearance")
                .set(
                    mapOf(
                        "appId" to appId,
                        "tenantId" to tenantId,
                        "userId" to uid,
                        "overrides" to overrides,
                        "updatedAt" to System.currentTimeMillis()
                    )
                )
                .addOnFailureListener { error ->
                    Log.e(TAG, "Failed syncing personal theme colors.", error)
                }
        }
    }

    private fun deletePersonalThemeColorsRemote(uid: String) {
        if (uid.isBlank()) return
        try {
            FirebaseSyncManager.firestore.collection("apps").document(
                TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
            ).collection("users").document(uid)
                .collection("personal_settings").document("theme_appearance")
                .delete()
                .addOnFailureListener { error ->
                    Log.w(TAG, "Failed resetting personal theme colors remotely: ${error.message}")
                }
        } catch (_: Throwable) {
        }
    }

    // =========================================================================
    // ANIMATION STUDIO OVERRIDES (INDEPENDENT MASTER + PER-COMPONENT TARGETS)
    // =========================================================================

    fun getAnimationOverrides(context: Context): Map<String, String> {
        val (key, _) = identity(context)
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("$key|animation", null)
        return try {
            if (json.isNullOrBlank()) emptyMap()
            else gson.fromJson(json, object : TypeToken<Map<String, String>>() {}.type)
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun setAnimationOverride(context: Context, screenKey: String, targetName: String, style: String) {
        val (key, uid) = identity(context)
        val overrides = getAnimationOverrides(context).toMutableMap()
        overrides["$screenKey|$targetName"] = style
        saveAnimationOverrides(context, key, overrides)
        animationOverridesCache[animationCacheKey(screenKey, targetName)] = style
        overrideRevision.intValue++
        AnimationConfigManager.configRevisionCounter.intValue++
        syncAnimationOverrides(uid, overrides)
    }

    fun getPersonalMasterConfig(): GlobalAnimationMasterConfig? {
        val cacheKey = "${currentScopeKey()}|animation|master_config"
        val json = animationOverridesCache[cacheKey] ?: return null
        return try {
            gson.fromJson(json, GlobalAnimationMasterConfig::class.java)
        } catch (_: Exception) {
            null
        }
    }

    fun setPersonalMasterConfig(context: Context, config: GlobalAnimationMasterConfig) {
        val (key, uid) = identity(context)
        val overrides = getAnimationOverrides(context).toMutableMap()
        val json = gson.toJson(config)
        overrides["master_config"] = json
        saveAnimationOverrides(context, key, overrides)
        animationOverridesCache["$key|animation|master_config"] = json
        overrideRevision.intValue++
        AnimationConfigManager.configRevisionCounter.intValue++
        syncAnimationOverrides(uid, overrides)
    }

    fun resetPersonalMasterConfig(context: Context) {
        val (key, uid) = identity(context)
        val overrides = getAnimationOverrides(context).toMutableMap()
        overrides.remove("master_config")
        saveAnimationOverrides(context, key, overrides)
        animationOverridesCache.remove("$key|animation|master_config")
        overrideRevision.intValue++
        AnimationConfigManager.configRevisionCounter.intValue++
        syncAnimationOverrides(uid, overrides)
        FirebaseSyncManager.refreshAdminAnimationDefaults(SampleData.currentActiveAppId.value)
    }

    fun resetPersonalAnimationSettings(context: Context) {
        val (key, uid) = identity(context)
        saveAnimationOverrides(context, key, emptyMap())
        val prefix = "$key|animation|"
        animationOverridesCache.keys.filter { it.startsWith(prefix) }.forEach(animationOverridesCache::remove)
        overrideRevision.intValue++
        AnimationConfigManager.configRevisionCounter.intValue++
        deleteAnimationOverridesRemote(uid)
        FirebaseSyncManager.refreshAdminAnimationDefaults(SampleData.currentActiveAppId.value)
    }

    fun resetAnimationOverride(context: Context, screenKey: String, targetName: String) {
        val (key, uid) = identity(context)
        val overrides = getAnimationOverrides(context).toMutableMap()
        overrides.remove("$screenKey|$targetName")
        saveAnimationOverrides(context, key, overrides)
        animationOverridesCache.remove(animationCacheKey(screenKey, targetName))
        overrideRevision.intValue++
        AnimationConfigManager.configRevisionCounter.intValue++
        if (overrides.isEmpty()) {
            deleteAnimationOverridesRemote(uid)
        } else {
            syncAnimationOverrides(uid, overrides)
        }
    }

    fun getPersonalComponentSpec(targetName: String): ComponentAnimationSpec? {
        val cacheKey = "${currentScopeKey()}|animation|component|$targetName"
        val json = animationOverridesCache[cacheKey] ?: return null
        return try {
            gson.fromJson(json, ComponentAnimationSpec::class.java)
        } catch (_: Exception) {
            null
        }
    }

    fun setPersonalComponentSpec(context: Context, targetName: String, spec: ComponentAnimationSpec) {
        setPersonalComponentSpecs(context, mapOf(targetName to spec))
    }

    fun setPersonalComponentSpecs(context: Context, specs: Map<String, ComponentAnimationSpec>) {
        if (specs.isEmpty()) return
        val (key, uid) = identity(context)
        val overrides = getAnimationOverrides(context).toMutableMap()
        specs.forEach { (targetName, spec) ->
            val entryKey = "component|$targetName"
            val json = gson.toJson(spec)
            overrides[entryKey] = json
            animationOverridesCache["$key|animation|$entryKey"] = json
        }
        saveAnimationOverrides(context, key, overrides)
        overrideRevision.intValue++
        AnimationConfigManager.configRevisionCounter.intValue++
        syncAnimationOverrides(uid, overrides)
    }

    fun resetPersonalComponentSpec(context: Context, targetName: String) {
        val (key, uid) = identity(context)
        val overrides = getAnimationOverrides(context).toMutableMap()
        val entryKey = "component|$targetName"
        overrides.remove(entryKey)
        saveAnimationOverrides(context, key, overrides)
        animationOverridesCache.remove("$key|animation|$entryKey")
        overrideRevision.intValue++
        AnimationConfigManager.configRevisionCounter.intValue++
        if (overrides.isEmpty()) {
            deleteAnimationOverridesRemote(uid)
        } else {
            syncAnimationOverrides(uid, overrides)
        }
        FirebaseSyncManager.refreshAdminAnimationDefaults(SampleData.currentActiveAppId.value)
    }

    private fun saveAnimationOverrides(context: Context, key: String, overrides: Map<String, String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("$key|animation", gson.toJson(overrides))
            .putLong("$key|animation_updated_at", System.currentTimeMillis())
            .apply()
    }

    private fun syncAnimationOverrides(uid: String, overrides: Map<String, String>) {
        if (uid.isBlank()) return
        val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
        val tenantId = TenantAuthManager.resolveBindingForAppId(appId).firebaseAuthTenantId
        ensureUserDocumentAndRun(uid) {
            FirebaseSyncManager.firestore.collection("apps").document(appId)
                .collection("users").document(uid)
                .collection("personal_settings").document("animation_overrides")
                .set(
                    mapOf(
                        "appId" to appId,
                        "tenantId" to tenantId,
                        "userId" to uid,
                        "overrides" to overrides,
                        "updatedAt" to System.currentTimeMillis()
                    )
                )
                .addOnFailureListener { error ->
                    Log.e(TAG, "Failed syncing animation overrides.", error)
                }
        }
    }

    private fun deleteAnimationOverridesRemote(uid: String) {
        if (uid.isBlank()) return
        try {
            val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
            FirebaseSyncManager.firestore.collection("apps").document(appId)
                .collection("users").document(uid)
                .collection("personal_settings").document("animation_overrides")
                .delete()
                .addOnFailureListener { error ->
                    Log.w(TAG, "Failed deleting remote animation overrides: ${error.message}")
                }
        } catch (_: Throwable) {
        }
    }

    fun getPersonalEntrance(context: Context, screenKey: String, targetName: String): String? {
        return animationOverridesCache[animationCacheKey(screenKey, targetName)]
            ?: getAnimationOverrides(context)["$screenKey|$targetName"]?.also {
                animationOverridesCache[animationCacheKey(screenKey, targetName)] = it
            }
    }

    // =========================================================================
    // CARD DESIGN OVERRIDES (SUBJECT, UNIT, TOPIC, SETS, SUBTOPICS)
    // =========================================================================

    fun getCardDesign(context: Context, category: String): CardTypeAppearanceConfig? {
        val normalized = category.trim().lowercase()
        if (!isUserCustomizableCardCategory(normalized)) return null
        val cacheKey = cardCacheKey(normalized)
        cardDesignCache[cacheKey]?.let { return enforceShadowPolicy(normalized, it) }
        val (key, _) = identity(context)
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("$key|card_$normalized", null)
        return try {
            if (json.isNullOrBlank()) null
            else gson.fromJson(json, CardTypeAppearanceConfig::class.java)
        } catch (_: Throwable) {
            null
        }?.let { enforceShadowPolicy(normalized, it) }
            ?.also { cardDesignCache[cacheKey] = it }
    }

    /**
     * Resolves the effective appearance for a card category:
     * - Subjects, Units, and Topics remain exclusively Admin-controlled.
     * - Sets & Subtopics use USER_CUSTOM override if customized, otherwise live [adminDefault].
     * Enforces strict shadow-free policy on Sets & Subtopics.
     */
    fun resolveCardAppearance(
        context: Context?,
        category: String,
        adminDefault: CardTypeAppearanceConfig
    ): CardTypeAppearanceConfig {
        overrideRevision.intValue
        val normalized = category.trim().lowercase()
        if (!isUserCustomizableCardCategory(normalized)) {
            return enforceShadowPolicy(normalized, adminDefault)
        }
        val resolved = context?.let { getCardDesign(it, normalized) }
            ?: cardDesignCache[cardCacheKey(normalized)]
            ?: adminDefault
        return enforceShadowPolicy(normalized, resolved)
    }

    fun saveCardDesign(context: Context, category: String, config: CardTypeAppearanceConfig) {
        val normalized = category.trim().lowercase()
        if (!isUserCustomizableCardCategory(normalized)) return
        val sanitized = enforceShadowPolicy(normalized, config)
        val (key, uid) = identity(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("$key|card_$normalized", gson.toJson(sanitized))
            .putLong("$key|card_${normalized}_updated_at", System.currentTimeMillis())
            .apply()
        cardDesignCache[cardCacheKey(normalized)] = sanitized
        overrideRevision.intValue++
        if (uid.isNotBlank()) {
            val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
            val tenantId = TenantAuthManager.resolveBindingForAppId(appId).firebaseAuthTenantId
            ensureUserDocumentAndRun(uid) {
                FirebaseSyncManager.firestore.collection("apps").document(appId)
                    .collection("users").document(uid)
                    .collection("personal_settings").document("card_$normalized")
                    .set(
                        mapOf(
                            "appId" to appId,
                            "tenantId" to tenantId,
                            "userId" to uid,
                            "design" to gson.toJson(sanitized),
                            "updatedAt" to System.currentTimeMillis()
                        )
                    )
                    .addOnFailureListener { error ->
                        Log.e(TAG, "Failed syncing $normalized card appearance.", error)
                    }
            }
        }
    }

    fun resetCardDesign(context: Context, category: String) {
        val normalized = category.trim().lowercase()
        val (key, uid) = identity(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove("$key|card_$normalized")
            .remove("$key|card_${normalized}_updated_at")
            .apply()
        cardDesignCache.remove(cardCacheKey(normalized))
        overrideRevision.intValue++
        if (uid.isNotBlank()) {
            try {
                val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
                FirebaseSyncManager.firestore.collection("apps").document(appId)
                    .collection("users").document(uid)
                    .collection("personal_settings").document("card_$normalized")
                    .delete()
                    .addOnFailureListener { error ->
                        Log.w(TAG, "Failed deleting $normalized card appearance remotely: ${error.message}")
                    }
            } catch (_: Throwable) {
            }
        }
        FirebaseSyncManager.refreshAdminCardAndThemeDefaults(SampleData.currentActiveAppId.value)
    }

    // =========================================================================
    // REAL-TIME PERSONAL OVERRIDES SYNC (CROSS-DEVICE PERSISTENCE)
    // =========================================================================

    private fun startPersonalSettingsRealtimeSync(context: Context, key: String, uid: String) {
        if (activePersonalListenerKey == key && activePersonalListener != null) return
        detachPersonalRealtimeSync()
        activePersonalListenerKey = key

        val appId = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
        try {
            activePersonalListener = FirebaseSyncManager.firestore
                .collection("apps").document(appId)
                .collection("users").document(uid)
                .collection("personal_settings")
                .addSnapshotListener { snapshots, error ->
                    if (error != null) {
                        Log.w(TAG, "Personal settings realtime listener notice: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshots == null) return@addSnapshotListener
                    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    var anyChanged = false

                    snapshots.documentChanges.forEach { change ->
                        val doc = change.document
                        val docId = doc.id
                        val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L

                        if (change.type == DocumentChange.Type.REMOVED) {
                            when {
                                docId == "animation_overrides" -> {
                                    prefs.edit().remove("$key|animation").apply()
                                    val prefix = "$key|animation|"
                                    animationOverridesCache.keys.filter { it.startsWith(prefix) }
                                        .forEach(animationOverridesCache::remove)
                                    AnimationConfigManager.configRevisionCounter.intValue++
                                    anyChanged = true
                                }
                                docId == "theme_appearance" -> {
                                    prefs.edit().remove("$key|theme_colors").apply()
                                    val prefix = "$key|theme|"
                                    themeColorOverridesCache.keys.filter { it.startsWith(prefix) }
                                        .forEach(themeColorOverridesCache::remove)
                                    themeRevision.intValue++
                                    anyChanged = true
                                }
                                docId.startsWith("card_") -> {
                                    val category = docId.removePrefix("card_").lowercase()
                                    prefs.edit().remove("$key|card_$category").apply()
                                    cardDesignCache.remove("$key|card|$category")
                                    anyChanged = true
                                }
                            }
                            return@forEach
                        }

                        // ADDED or MODIFIED
                        when {
                            docId == "animation_overrides" -> {
                                val localUpdatedAt = prefs.getLong("$key|animation_updated_at", 0L)
                                @Suppress("UNCHECKED_CAST")
                                val remote = doc.get("overrides") as? Map<String, String>
                                if (remote != null && (remoteUpdatedAt == 0L || remoteUpdatedAt >= localUpdatedAt)) {
                                    val prefix = "$key|animation|"
                                    animationOverridesCache.keys.filter { it.startsWith(prefix) }
                                        .forEach(animationOverridesCache::remove)
                                    remote.forEach { (entryKey, value) ->
                                        animationOverridesCache["$key|animation|$entryKey"] = value
                                    }
                                    prefs.edit()
                                        .putString("$key|animation", gson.toJson(remote))
                                        .putLong("$key|animation_updated_at", maxOf(localUpdatedAt, remoteUpdatedAt))
                                        .apply()
                                    AnimationConfigManager.configRevisionCounter.intValue++
                                    anyChanged = true
                                }
                            }
                            docId == "theme_appearance" -> {
                                val localUpdatedAt = prefs.getLong("$key|theme_colors_updated_at", 0L)
                                val remote = doc.get("overrides") as? Map<*, *>
                                if (remote != null && (remoteUpdatedAt == 0L || remoteUpdatedAt >= localUpdatedAt)) {
                                    val cleaned = mutableMapOf<String, String>()
                                    remote.forEach { (k, v) ->
                                        if (k is String && v is String) cleaned[k] = v
                                    }
                                    val prefix = "$key|theme|"
                                    themeColorOverridesCache.keys.filter { it.startsWith(prefix) }
                                        .forEach(themeColorOverridesCache::remove)
                                    cleaned.forEach { (entryKey, value) ->
                                        themeColorOverridesCache["$key|theme|$entryKey"] = value
                                    }
                                    prefs.edit()
                                        .putString("$key|theme_colors", gson.toJson(cleaned))
                                        .putLong("$key|theme_colors_updated_at", maxOf(localUpdatedAt, remoteUpdatedAt))
                                        .apply()
                                    themeRevision.intValue++
                                    anyChanged = true
                                }
                            }
                            docId.startsWith("card_") -> {
                                val category = docId.removePrefix("card_").lowercase()
                                if (category in userCustomizableCardCategories) {
                                    val localUpdatedAt = prefs.getLong("$key|card_${category}_updated_at", 0L)
                                    val json = doc.getString("design")
                                    val parsed = json?.let {
                                        try { gson.fromJson(it, CardTypeAppearanceConfig::class.java) } catch (_: Exception) { null }
                                    }
                                    if (parsed != null && (remoteUpdatedAt == 0L || remoteUpdatedAt >= localUpdatedAt)) {
                                        val sanitized = enforceShadowPolicy(category, parsed)
                                        prefs.edit()
                                            .putString("$key|card_$category", gson.toJson(sanitized))
                                            .putLong("$key|card_${category}_updated_at", maxOf(localUpdatedAt, remoteUpdatedAt))
                                            .apply()
                                        cardDesignCache["$key|card|$category"] = sanitized
                                        anyChanged = true
                                    }
                                }
                            }
                        }
                    }

                    if (anyChanged) {
                        overrideRevision.intValue++
                    }
                }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to attach personal settings realtime sync: ${t.message}")
        }
    }
}
