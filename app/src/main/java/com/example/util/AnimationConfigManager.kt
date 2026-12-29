package com.example.util

import android.content.Context
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.example.data.SampleData
import com.example.model.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * Centralized Runtime Animation Configuration Manager.
 *
 * Implements the 5-tier configuration resolution hierarchy:
 * 1. Component override
 * 2. Screen override
 * 3. App-specific preset
 * 4. Global default preset
 * 5. Safe built-in fallback
 *
 * Supports real-time updates across the entire running app without restarting,
 * strict per-app tenant isolation, SharedPreferences offline persistence,
 * JSON import/export, per-app version rollback, live publish status tracking,
 * and Cloud Firestore synchronization via FirebaseSyncManager.
 */
object AnimationConfigManager {
    private const val TAG = "AnimationConfigManager"
    private const val PREFS_NAME = "appsc_premium_animation_engine_prefs"
    private const val KEY_GLOBAL_CONFIG_JSON = "global_animation_config_json"
    private const val KEY_DRAFT_CONFIG_JSON = "draft_animation_config_json"
    private const val KEY_APP_CONFIG_PREFIX = "app_animation_config_"
    private const val KEY_HISTORY_JSON_LIST = "published_history_json_list"
    private const val KEY_APP_HISTORY_PREFIX = "app_history_json_list_"
    private const val KEY_SYNC_STATE_PREFIX = "app_sync_state_"

    // 1. Reactive Global Default Configuration (updated ONLY for scope == "ALL" or global resets)
    val globalConfigState = mutableStateOf(AnimationEngineConfig())

    // 2. Reactive Per-App Configurations (appId -> AnimationEngineConfig)
    val appConfigsState = mutableStateMapOf<String, AnimationEngineConfig>()

    // 3. Admin Draft / Local Preview Configuration
    val draftConfigState = mutableStateOf<AnimationEngineConfig?>(null)
    val isPreviewModeActive = mutableStateOf(false)

    // 4. Sandbox Slow-Motion Multiplier (1.0f = normal, 0.5f = half speed, 0.25f = quarter speed)
    val sandboxSlowMoFactor = mutableStateOf(1.0f)

    // 5. Monotonically increasing counters for triggering live replays & config invalidations
    val replayTriggerCounter = mutableIntStateOf(0)
    val configRevisionCounter = mutableIntStateOf(0)

    // 6. Version History for 1-Click Rollback (global + per-app)
    val versionHistoryState = mutableStateListOf<AnimationEngineConfig>()
    val appVersionHistoryMap = mutableStateMapOf<String, MutableList<AnimationEngineConfig>>()

    // 7. Live Sync & Publish Lifecycle States (appId -> AnimationPublishState)
    val appPublishStates = mutableStateMapOf<String, AnimationPublishState>()

    // Cached system animator duration scale
    private var systemAnimatorScale: Float = 1.0f
    private var isInitialized: Boolean = false

    /**
     * Initializes local cache and reads Android system animator scale.
     */
    fun initialize(context: Context) {
        try {
            refreshSystemAnimatorScale(context)
            if (!isInitialized) {
                loadFromLocalPreferences(context)
                isInitialized = true
            } else {
                ensureAppConfigLoaded(context, SampleData.currentActiveAppId.value)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to initialize AnimationConfigManager, using safe defaults: ${e.message}")
        }
    }

    /**
     * Ensures that persisted config & history for [appId] are loaded when switching tenants.
     */
    fun ensureAppConfigLoaded(context: Context?, appId: String) {
        if (context == null || appId.isBlank()) return
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val appJson = prefs.getString(KEY_APP_CONFIG_PREFIX + appId, null)
            if (!appJson.isNullOrBlank()) {
                val parsed = parseConfigFromJson(appJson)
                if (parsed != null) {
                    val existing = appConfigsState[appId]
                    if (existing == null || parsed.updatedAt > existing.updatedAt) {
                        appConfigsState[appId] = parsed
                    }
                }
            }
            if (appVersionHistoryMap[appId] == null) {
                val histRaw = prefs.getString(KEY_APP_HISTORY_PREFIX + appId, null)
                if (!histRaw.isNullOrBlank()) {
                    val arr = JSONArray(histRaw)
                    val list = mutableListOf<AnimationEngineConfig>()
                    for (i in 0 until arr.length()) {
                        parseConfigFromJson(arr.optString(i))?.let { list.add(it) }
                    }
                    if (list.isNotEmpty()) {
                        appVersionHistoryMap[appId] = list
                    }
                }
            }
            if (appPublishStates[appId] == null) {
                loadSyncStateForApp(prefs, appId)?.let { state ->
                    appPublishStates[appId] = state
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to ensure app animation config for $appId: ${e.message}")
        }
    }

    fun refreshSystemAnimatorScale(context: Context) {
        systemAnimatorScale = try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            ).coerceIn(0f, 5f)
        } catch (e: Exception) {
            1.0f
        }
    }

    fun normalizeAppId(appId: String): String {
        val trimmed = appId.trim()
        if (trimmed.isBlank()) return TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)
        return TenantAuthManager.normalizeInternalAppId(trimmed).ifBlank { trimmed }
    }

    /**
     * Builds a lossless Firestore document payload that preserves nested componentSpecs,
     * screenOverrides, and all enum values via serialized JSON alongside queryable metadata.
     */
    fun buildFirestorePayload(config: AnimationEngineConfig): Map<String, Any> = mapOf(
        "configJson" to serializeConfigToJson(config, pretty = false),
        "versionNumber" to config.versionNumber,
        "targetScope" to config.targetScope,
        "selectedAppIds" to config.selectedAppIds.map { normalizeAppId(it) }.distinct(),
        "updatedAt" to config.updatedAt,
        "updatedBy" to config.updatedBy,
        "notes" to config.notes,
        "masterEnabled" to config.masterConfig.masterEnabled,
        "activePresetId" to config.masterConfig.activePresetId.name,
        "screenTransitionType" to config.masterConfig.screenTransitionType.name
    )

    /**
     * Parses a Firestore document map back into an [AnimationEngineConfig], preferring the
     * lossless `configJson` field and returning null if not present (caller can fall back to `toObject`).
     */
    fun parseFromFirestoreMap(data: Map<String, Any?>?): AnimationEngineConfig? {
        if (data == null) return null
        val json = data["configJson"] as? String
        if (!json.isNullOrBlank()) {
            return parseConfigFromJson(json)
        }
        return null
    }

    /**
     * Resolves the active [AnimationEngineConfig] for the given [appId].
     */
    fun getActiveEngineConfig(appId: String = SampleData.currentActiveAppId.value): AnimationEngineConfig {
        if (isPreviewModeActive.value) {
            draftConfigState.value?.let { return it }
        }
        val cleanId = normalizeAppId(appId)
        return appConfigsState[cleanId] ?: appConfigsState[appId] ?: globalConfigState.value
    }

    /**
     * Returns true when an app has its own dedicated per-app override rather than inheriting the global config.
     */
    fun hasAppSpecificConfig(appId: String): Boolean {
        val cleanId = normalizeAppId(appId)
        return appConfigsState.containsKey(cleanId) || appConfigsState.containsKey(appId)
    }

    /**
     * Returns the current [AnimationPublishState] (Active / Applied / Pending Sync / Failed) for [appId].
     */
    fun getPublishState(appId: String = SampleData.currentActiveAppId.value): AnimationPublishState {
        val cleanId = normalizeAppId(appId)
        val activeConfig = appConfigsState[cleanId] ?: appConfigsState[appId] ?: globalConfigState.value
        return appPublishStates[cleanId] ?: appPublishStates[appId] ?: AnimationPublishState(
            appId = cleanId,
            syncStatus = AnimationSyncStatus.ACTIVE,
            isActiveInApp = true,
            statusMessage = "Active • v${activeConfig.versionNumber} (${activeConfig.masterConfig.activePresetId.displayName})",
            lastPublishedAt = activeConfig.updatedAt,
            versionNumber = activeConfig.versionNumber,
            targetScope = if (appConfigsState.containsKey(cleanId)) activeConfig.targetScope else "ALL"
        )
    }

    /**
     * Returns version history snapshots for [appId], falling back to global history if no per-app history exists.
     */
    fun getVersionHistoryForApp(appId: String = SampleData.currentActiveAppId.value): List<AnimationEngineConfig> {
        val cleanId = normalizeAppId(appId)
        val appSpecific = appVersionHistoryMap[cleanId] ?: appVersionHistoryMap[appId]
        return if (!appSpecific.isNullOrEmpty()) appSpecific else versionHistoryState
    }

    /**
     * Resolves the effective [ComponentAnimationSpec] for a specific [target] and optional [screenKey]
     * following the strict 5-tier priority hierarchy:
     * 1. Component override (in active config / draft preview)
     * 2. Screen override (screenOverrides[screenKey][target.name])
     * 3. App-specific preset (appConfigsState[appId])
     * 4. Global default preset (globalConfigState)
     * 5. Safe built-in fallback (AnimationPresets.getDefaultSpecForTarget(target))
     */
    fun resolveSpec(
        target: AnimatableTarget,
        screenKey: String? = null,
        appId: String = SampleData.currentActiveAppId.value
    ): ComponentAnimationSpec {
        val fallback = AnimationPresets.getDefaultSpecForTarget(target)
        val activeConfig = getActiveEngineConfig(appId)
        val isAdminPublishedConfig = activeConfig.updatedAt > 0L
        val master = if (isPreviewModeActive.value || isAdminPublishedConfig) {
            activeConfig.masterConfig
        } else {
            UserPersonalSettingsManager.getPersonalMasterConfig() ?: activeConfig.masterConfig
        }

        // Check if master animations or system animator scale disables animations
        if (!master.masterEnabled ||
            master.activePresetId == AnimationPresetId.NO_ANIMATION_INSTANT ||
            (master.respectSystemAnimatorScale && systemAnimatorScale <= 0.01f)
        ) {
            return fallback.copy(
                enabled = false,
                entranceType = EntranceAnimationType.NONE,
                exitType = ExitAnimationType.NONE,
                interactionType = CardInteractionAnimationType.NONE,
                polishEffectType = VisualPolishEffectType.NONE,
                durationMs = 0,
                exitDurationMs = 0,
                staggerDelayMs = 0
            )
        }

        val cleanAppId = normalizeAppId(appId)
        val rawSpec = (if (!screenKey.isNullOrBlank()) {
            activeConfig.screenOverrides[screenKey]?.get(target.name)
        } else null)
            ?: activeConfig.componentSpecs[target.name]
            ?: appConfigsState[cleanAppId]?.componentSpecs?.get(target.name)
            ?: globalConfigState.value.componentSpecs[target.name]
            ?: fallback
        val effectiveBaseSpec = if (isPreviewModeActive.value || isAdminPublishedConfig) {
            rawSpec
        } else {
            UserPersonalSettingsManager.getPersonalComponentSpec(target.name) ?: rawSpec
        }
        val personalEntranceName = if (!isPreviewModeActive.value && !isAdminPublishedConfig && !screenKey.isNullOrBlank()) {
            UserPersonalSettingsManager.animationOverridesCache[
                "${UserPersonalSettingsManager.currentScopeKey()}|animation|$screenKey|${target.name}"
            ]
        } else null
        val resolvedSpec = if (!personalEntranceName.isNullOrBlank()) {
            try {
                effectiveBaseSpec.copy(entranceType = EntranceAnimationType.valueOf(personalEntranceName))
            } catch (_: Throwable) {
                effectiveBaseSpec
            }
        } else effectiveBaseSpec

        if (!resolvedSpec.enabled) {
            return resolvedSpec.copy(
                entranceType = EntranceAnimationType.NONE,
                exitType = ExitAnimationType.NONE,
                interactionType = CardInteractionAnimationType.NONE,
                polishEffectType = VisualPolishEffectType.NONE,
                durationMs = 0,
                exitDurationMs = 0,
                staggerDelayMs = 0
            )
        }

        // Apply Reduced Motion override if explicitly enabled in Admin Studio
        if (master.reducedMotionMode) {
            return resolvedSpec.copy(
                entranceType = if (resolvedSpec.entranceType == EntranceAnimationType.NONE) EntranceAnimationType.NONE else EntranceAnimationType.FADE_IN,
                exitType = ExitAnimationType.FADE_OUT,
                interactionType = CardInteractionAnimationType.PRESS_SCALE,
                polishEffectType = VisualPolishEffectType.NONE,
                durationMs = 150,
                exitDurationMs = 120,
                staggerDelayMs = 15,
                maxStaggerItems = 4,
                translationDistanceDp = 0f,
                exitTranslationDistanceDp = 0f,
                rotationDegrees = 0f,
                initialScale = 1f,
                pressScale = 0.98f,
                continuousEffectEnabled = false
            )
        }

        val speedFactor = master.speedMultiplier.coerceIn(0.25f, 3.0f)
        val sysScale = if (master.respectSystemAnimatorScale) systemAnimatorScale.coerceIn(0.25f, 3.0f) else 1.0f
        val effectiveDurationScale = (sysScale / speedFactor).coerceIn(0.2f, 4.0f)

        val intensity = master.intensityLevel
        val scaledDuration = (resolvedSpec.durationMs * effectiveDurationScale).toInt().coerceIn(50, 2500)
        val scaledExitDuration = (resolvedSpec.exitDurationMs * effectiveDurationScale).toInt().coerceIn(45, 1800)
        val scaledStagger = (resolvedSpec.staggerDelayMs * effectiveDurationScale).toInt().coerceIn(0, 400)
        val scaledStartDelay = (resolvedSpec.startDelayMs * effectiveDurationScale).toInt().coerceIn(0, 1500)
        val effectiveStiffness = (resolvedSpec.stiffness * speedFactor).coerceIn(50f, 3000f)

        val scaledDistance = (resolvedSpec.translationDistanceDp * intensity.distanceMultiplier).coerceIn(0f, 120f)
        val scaleDelta = (1f - resolvedSpec.initialScale) * intensity.scaleDeltaMultiplier
        val scaledInitialScale = (1f - scaleDelta).coerceIn(0.55f, 1.35f)

        return if (master.lowEndPerformanceMode) {
            resolvedSpec.copy(
                durationMs = (scaledDuration * 0.75f).toInt().coerceAtLeast(60),
                exitDurationMs = (scaledExitDuration * 0.75f).toInt().coerceAtLeast(50),
                staggerDelayMs = (scaledStagger * 0.65f).toInt(),
                maxStaggerItems = resolvedSpec.maxStaggerItems.coerceAtMost(5),
                stiffness = effectiveStiffness,
                startDelayMs = (scaledStartDelay * 0.5f).toInt(),
                translationDistanceDp = scaledDistance * 0.75f,
                initialScale = scaledInitialScale.coerceAtLeast(0.92f),
                polishEffectType = VisualPolishEffectType.NONE,
                continuousEffectEnabled = false
            )
        } else {
            resolvedSpec.copy(
                durationMs = scaledDuration,
                exitDurationMs = scaledExitDuration,
                staggerDelayMs = scaledStagger,
                maxStaggerItems = resolvedSpec.maxStaggerItems.coerceIn(1, 24),
                stiffness = effectiveStiffness,
                startDelayMs = scaledStartDelay,
                translationDistanceDp = scaledDistance,
                initialScale = scaledInitialScale
            )
        }
    }

    /**
     * Applies a Ready-Made Preset to the given config and returns the updated config.
     */
    fun applyPreset(
        current: AnimationEngineConfig,
        preset: AnimationPresetId
    ): AnimationEngineConfig {
        return current.copy(
            masterConfig = AnimationPresets.buildMasterConfigForPreset(preset),
            componentSpecs = AnimationPresets.buildPresetSpecs(preset),
            updatedAt = System.currentTimeMillis(),
            notes = "Preset: ${preset.displayName}"
        )
    }

    /**
     * Saves a draft configuration locally without publishing to live Firestore users.
     */
    fun saveDraft(context: Context, draft: AnimationEngineConfig) {
        draftConfigState.value = draft
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_DRAFT_CONFIG_JSON, serializeConfigToJson(draft)).apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed saving draft config: ${e.message}")
        }
    }

    /**
     * Publishes configuration to Current App, Selected Apps, or All Apps,
     * records per-app/global version history for rollback, persists strictly without cross-app leakage,
     * exposes Pending Sync -> Applied / Failed + Active status, and syncs to Firestore.
     */
    fun publishConfig(
        context: Context?,
        config: AnimationEngineConfig,
        scope: String = config.targetScope, // "CURRENT", "SELECTED", "ALL"
        selectedAppIds: List<String> = config.selectedAppIds,
        targetAppId: String = SampleData.currentActiveAppId.value,
        syncToCloud: Boolean = true,
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        val now = System.currentTimeMillis()
        val normalizedScope = when (scope.uppercase()) {
            "ALL", "SELECTED", "CURRENT" -> scope.uppercase()
            else -> "CURRENT"
        }

        val resolvedTargetAppId = normalizeAppId(targetAppId.ifBlank { SampleData.currentActiveAppId.value })
        val targetIdsForScope = when (normalizedScope) {
            "ALL" -> SampleData.appsListState.map { normalizeAppId(it.id) }.ifEmpty { listOf(resolvedTargetAppId) }.distinct()
            "SELECTED" -> selectedAppIds.map { normalizeAppId(it) }.filter { it.isNotBlank() }.ifEmpty { listOf(resolvedTargetAppId) }.distinct()
            else -> listOf(resolvedTargetAppId)
        }

        // Snapshot previous state for version rollback BEFORE mutating
        val previousSnapshot = getActiveEngineConfig(resolvedTargetAppId)
        recordVersionSnapshot(
            snapshot = previousSnapshot,
            scope = normalizedScope,
            targetIds = targetIdsForScope
        )

        val highestPreviousVersion = when (normalizedScope) {
            "ALL" -> maxOf(globalConfigState.value.versionNumber, previousSnapshot.versionNumber)
            "SELECTED" -> targetIdsForScope.maxOfOrNull { id ->
                appConfigsState[id]?.versionNumber ?: globalConfigState.value.versionNumber
            } ?: previousSnapshot.versionNumber
            else -> (appConfigsState[resolvedTargetAppId] ?: globalConfigState.value).versionNumber
        }
        val nextVersion = (highestPreviousVersion + 1).coerceAtLeast(1)

        val published = config.copy(
            targetScope = normalizedScope,
            selectedAppIds = if (normalizedScope == "SELECTED") targetIdsForScope else emptyList(),
            versionNumber = nextVersion,
            updatedAt = now
        )

        draftConfigState.value = published

        // Strictly isolated state updates per scope
        when (normalizedScope) {
            "ALL" -> {
                globalConfigState.value = published
                // Clear per-app overrides so ALL apps adopt the published global config consistently
                appConfigsState.clear()
                SampleData.appsListState.forEach { app ->
                    appConfigsState[normalizeAppId(app.id)] = published
                }
                if (resolvedTargetAppId.isNotBlank()) {
                    appConfigsState[resolvedTargetAppId] = published
                }
            }
            "SELECTED" -> {
                targetIdsForScope.forEach { id ->
                    appConfigsState[id] = published
                }
                // IMPORTANT: Do NOT mutate globalConfigState for SELECTED scope!
            }
            else -> { // "CURRENT"
                appConfigsState[resolvedTargetAppId] = published
                // IMPORTANT: Do NOT mutate globalConfigState for CURRENT scope!
            }
        }

        // Mark immediate Pending Sync + Active locally so UI reacts instantaneously
        targetIdsForScope.forEach { id ->
            appPublishStates[id] = AnimationPublishState(
                appId = id,
                syncStatus = if (syncToCloud) AnimationSyncStatus.PENDING_SYNC else AnimationSyncStatus.APPLIED,
                isActiveInApp = true,
                statusMessage = if (syncToCloud) {
                    "Applying v$nextVersion ($normalizedScope) • Syncing to cloud..."
                } else {
                    "Applied v$nextVersion ($normalizedScope) locally"
                },
                lastPublishedAt = now,
                versionNumber = nextVersion,
                targetScope = normalizedScope
            )
        }
        if (normalizedScope == "ALL") {
            appPublishStates["global"] = AnimationPublishState(
                appId = "global",
                syncStatus = if (syncToCloud) AnimationSyncStatus.PENDING_SYNC else AnimationSyncStatus.APPLIED,
                isActiveInApp = true,
                statusMessage = if (syncToCloud) {
                    "Broadcasting v$nextVersion to all apps..."
                } else {
                    "Applied v$nextVersion globally"
                },
                lastPublishedAt = now,
                versionNumber = nextVersion,
                targetScope = "ALL"
            )
        }

        if (context != null) {
            saveToLocalPreferences(context, published, normalizedScope, targetIdsForScope)
        }

        // Force all Compose consumers to re-evaluate & replay with the newly published config
        configRevisionCounter.intValue++
        replayTriggerCounter.intValue++

        if (!syncToCloud) {
            onComplete?.invoke(true, "Applied Animation Studio v$nextVersion ($normalizedScope)!")
            return
        }

        // Sync to Cloud Firestore via FirebaseSyncManager
        FirebaseSyncManager.syncAnimationEngineConfigToFirestore(
            appId = resolvedTargetAppId,
            config = published,
            onSuccess = {
                targetIdsForScope.forEach { id ->
                    val state = AnimationPublishState(
                        appId = id,
                        syncStatus = AnimationSyncStatus.APPLIED,
                        isActiveInApp = true,
                        statusMessage = "Applied & Active • v$nextVersion ($normalizedScope) synced live",
                        lastPublishedAt = now,
                        versionNumber = nextVersion,
                        targetScope = normalizedScope
                    )
                    appPublishStates[id] = state
                }
                if (normalizedScope == "ALL") {
                    appPublishStates["global"] = AnimationPublishState(
                        appId = "global",
                        syncStatus = AnimationSyncStatus.APPLIED,
                        isActiveInApp = true,
                        statusMessage = "Applied & Active • v$nextVersion synced to all apps",
                        lastPublishedAt = now,
                        versionNumber = nextVersion,
                        targetScope = "ALL"
                    )
                }
                if (context != null) {
                    saveSyncStatesToLocalPreferences(context, targetIdsForScope, normalizedScope)
                }
                onComplete?.invoke(true, "Published Animation Studio v$nextVersion ($normalizedScope) & synced live!")
            },
            onFailure = { e ->
                Log.w(TAG, "Firestore sync failed (active locally): ${e.message}")
                val reason = e.message?.take(80) ?: "Cloud unreachable"
                targetIdsForScope.forEach { id ->
                    appPublishStates[id] = AnimationPublishState(
                        appId = id,
                        syncStatus = AnimationSyncStatus.FAILED,
                        isActiveInApp = true,
                        statusMessage = "Cloud sync failed ($reason) • v$nextVersion active locally",
                        lastPublishedAt = now,
                        versionNumber = nextVersion,
                        targetScope = normalizedScope,
                        errorMessage = reason
                    )
                }
                if (normalizedScope == "ALL") {
                    appPublishStates["global"] = AnimationPublishState(
                        appId = "global",
                        syncStatus = AnimationSyncStatus.FAILED,
                        isActiveInApp = true,
                        statusMessage = "Cloud sync failed ($reason) • v$nextVersion active locally",
                        lastPublishedAt = now,
                        versionNumber = nextVersion,
                        targetScope = "ALL",
                        errorMessage = reason
                    )
                }
                if (context != null) {
                    saveSyncStatesToLocalPreferences(context, targetIdsForScope, normalizedScope)
                }
                onComplete?.invoke(false, "Cloud sync failed ($reason) — v$nextVersion applied locally")
            }
        )
    }

    /**
     * Applies a config received from Firestore real-time observer, guarding against older snapshots
     * overwriting newer local edits and preserving strict tenant isolation.
     */
    fun applyRemoteSyncedConfig(
        appId: String,
        remoteConfig: AnimationEngineConfig,
        isFromGlobalDoc: Boolean = false,
        context: Context? = null
    ) {
        val cleanAppId = normalizeAppId(appId)
        val currentLocal = appConfigsState[cleanAppId]
        val existingCompareTime = when {
            isFromGlobalDoc -> maxOf(globalConfigState.value.updatedAt, currentLocal?.updatedAt ?: 0L)
            else -> currentLocal?.updatedAt ?: 0L
        }
        if (remoteConfig.updatedAt < existingCompareTime) {
            return
        }

        if (isFromGlobalDoc) {
            globalConfigState.value = remoteConfig
            if (currentLocal == null || remoteConfig.updatedAt >= currentLocal.updatedAt) {
                appConfigsState[cleanAppId] = remoteConfig
            }
        } else {
            appConfigsState[cleanAppId] = remoteConfig
        }

        appPublishStates[cleanAppId] = AnimationPublishState(
            appId = cleanAppId,
            syncStatus = AnimationSyncStatus.ACTIVE,
            isActiveInApp = true,
            statusMessage = "Active • v${remoteConfig.versionNumber} (${remoteConfig.masterConfig.activePresetId.displayName})",
            lastPublishedAt = remoteConfig.updatedAt,
            versionNumber = remoteConfig.versionNumber,
            targetScope = remoteConfig.targetScope
        )

        if (context != null) {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val editor = prefs.edit()
                val json = serializeConfigToJson(remoteConfig)
                if (isFromGlobalDoc) {
                    editor.putString(KEY_GLOBAL_CONFIG_JSON, json)
                }
                editor.putString(KEY_APP_CONFIG_PREFIX + cleanAppId, json)
                editor.apply()
            } catch (e: Exception) {
                Log.w(TAG, "Failed persisting remote animation config for $cleanAppId: ${e.message}")
            }
        }

        configRevisionCounter.intValue++
        replayTriggerCounter.intValue++
    }

    private fun recordVersionSnapshot(
        snapshot: AnimationEngineConfig,
        scope: String,
        targetIds: List<String>
    ) {
        if (scope == "ALL") {
            if (versionHistoryState.isEmpty() || versionHistoryState.first().updatedAt != snapshot.updatedAt) {
                versionHistoryState.add(0, snapshot)
                while (versionHistoryState.size > 10) {
                    versionHistoryState.removeAt(versionHistoryState.lastIndex)
                }
            }
        }
        targetIds.forEach { id ->
            val list = appVersionHistoryMap.getOrPut(id) { mutableListOf() }
            if (list.isEmpty() || list.first().updatedAt != snapshot.updatedAt) {
                list.add(0, snapshot)
                while (list.size > 10) {
                    list.removeAt(list.lastIndex)
                }
                // Force Compose SnapshotStateMap invalidation
                appVersionHistoryMap[id] = list.toMutableList()
            }
        }
    }

    /**
     * Rolls back to the most recent version for [appId] (or a specific index in its version history).
     */
    fun rollbackToPreviousVersion(
        context: Context?,
        appId: String = SampleData.currentActiveAppId.value,
        historyIndex: Int = 0,
        onComplete: ((Boolean, String) -> Unit)? = null
    ): AnimationEngineConfig? {
        val cleanAppId = normalizeAppId(appId)
        val appHistory = appVersionHistoryMap[cleanAppId] ?: appVersionHistoryMap[appId]
        val restored = when {
            !appHistory.isNullOrEmpty() && historyIndex in appHistory.indices -> {
                val target = appHistory.removeAt(historyIndex)
                appVersionHistoryMap[cleanAppId] = appHistory.toMutableList()
                target
            }
            historyIndex in versionHistoryState.indices -> {
                versionHistoryState.removeAt(historyIndex)
            }
            else -> return null
        }

        val rollbackScope = restored.targetScope.ifBlank { "CURRENT" }
        val normalizedSelectedTargets = restored.selectedAppIds.map { normalizeAppId(it) }.distinct()
        val rolledBackConfig = restored.copy(
            selectedAppIds = normalizedSelectedTargets,
            updatedAt = System.currentTimeMillis(),
            notes = "Rollback to v${restored.versionNumber} (${restored.masterConfig.activePresetId.displayName})"
        )

        draftConfigState.value = rolledBackConfig
        when (rollbackScope) {
            "ALL" -> {
                globalConfigState.value = rolledBackConfig
                appConfigsState.clear()
                SampleData.appsListState.forEach { app ->
                    appConfigsState[normalizeAppId(app.id)] = rolledBackConfig
                }
                appConfigsState[cleanAppId] = rolledBackConfig
            }
            "SELECTED" -> {
                val targets = normalizedSelectedTargets.ifEmpty { listOf(cleanAppId) }
                targets.forEach { id -> appConfigsState[id] = rolledBackConfig }
            }
            else -> {
                appConfigsState[cleanAppId] = rolledBackConfig
            }
        }

        appPublishStates[cleanAppId] = AnimationPublishState(
            appId = cleanAppId,
            syncStatus = AnimationSyncStatus.PENDING_SYNC,
            isActiveInApp = true,
            statusMessage = "Rolled back to v${rolledBackConfig.versionNumber} • Syncing...",
            lastPublishedAt = rolledBackConfig.updatedAt,
            versionNumber = rolledBackConfig.versionNumber,
            targetScope = rollbackScope
        )

        if (context != null) {
            saveToLocalPreferences(
                context,
                rolledBackConfig,
                rollbackScope,
                if (rollbackScope == "SELECTED") normalizedSelectedTargets.ifEmpty { listOf(cleanAppId) } else listOf(cleanAppId)
            )
        }

        FirebaseSyncManager.syncAnimationEngineConfigToFirestore(
            appId = cleanAppId,
            config = rolledBackConfig,
            onSuccess = {
                appPublishStates[cleanAppId] = AnimationPublishState(
                    appId = cleanAppId,
                    syncStatus = AnimationSyncStatus.APPLIED,
                    isActiveInApp = true,
                    statusMessage = "Rolled back & synced v${rolledBackConfig.versionNumber}",
                    lastPublishedAt = rolledBackConfig.updatedAt,
                    versionNumber = rolledBackConfig.versionNumber,
                    targetScope = rollbackScope
                )
                onComplete?.invoke(true, "Rolled back to v${rolledBackConfig.versionNumber} & synced live")
            },
            onFailure = { e ->
                appPublishStates[cleanAppId] = AnimationPublishState(
                    appId = cleanAppId,
                    syncStatus = AnimationSyncStatus.FAILED,
                    isActiveInApp = true,
                    statusMessage = "Rolled back locally (cloud sync failed)",
                    lastPublishedAt = rolledBackConfig.updatedAt,
                    versionNumber = rolledBackConfig.versionNumber,
                    targetScope = rollbackScope,
                    errorMessage = e.message
                )
                onComplete?.invoke(false, "Rolled back locally (cloud sync failed)")
            }
        )

        configRevisionCounter.intValue++
        replayTriggerCounter.intValue++
        return rolledBackConfig
    }

    /**
     * Resets a single component target to its built-in default specification.
     */
    fun resetComponentToDefault(
        config: AnimationEngineConfig,
        target: AnimatableTarget
    ): AnimationEngineConfig {
        val updatedSpecs = config.componentSpecs.toMutableMap()
        updatedSpecs[target.name] = AnimationPresets.getDefaultSpecForTarget(target)
        return config.copy(
            componentSpecs = updatedSpecs,
            updatedAt = System.currentTimeMillis()
        )
    }

    /**
     * Resets a single app's animation configuration to default without wiping other apps.
     */
    fun resetAppToDefault(context: Context?, appId: String): AnimationEngineConfig {
        val targetAppId = normalizeAppId(appId)
        val currentVersion = appConfigsState[targetAppId]?.versionNumber ?: globalConfigState.value.versionNumber
        val defaultConfig = AnimationEngineConfig(
            masterConfig = AnimationPresets.buildMasterConfigForPreset(AnimationPresetId.CASCADE_ACCORDION_PRO),
            componentSpecs = AnimationPresets.buildPresetSpecs(AnimationPresetId.CASCADE_ACCORDION_PRO),
            targetScope = "CURRENT",
            versionNumber = currentVersion + 1,
            updatedAt = System.currentTimeMillis(),
            notes = "Reset $targetAppId to Default Cascade Accordion Pro"
        )
        appConfigsState[targetAppId] = defaultConfig
        draftConfigState.value = defaultConfig
        appPublishStates[targetAppId] = AnimationPublishState(
            appId = targetAppId,
            syncStatus = AnimationSyncStatus.ACTIVE,
            isActiveInApp = true,
            statusMessage = "Reset $targetAppId to default v${defaultConfig.versionNumber}",
            lastPublishedAt = defaultConfig.updatedAt,
            versionNumber = defaultConfig.versionNumber,
            targetScope = "CURRENT"
        )
        if (context != null) {
            saveToLocalPreferences(context, defaultConfig, "CURRENT", listOf(targetAppId))
        }
        FirebaseSyncManager.syncAnimationEngineConfigToFirestore(
            appId = targetAppId,
            config = defaultConfig
        )
        configRevisionCounter.intValue++
        replayTriggerCounter.intValue++
        return defaultConfig
    }

    /**
     * Resets the entire animation configuration to the default Cascade Accordion Pro preset.
     */
    fun resetAllToDefault(context: Context?): AnimationEngineConfig {
        val currentAppId = normalizeAppId(SampleData.currentActiveAppId.value)
        val currentVersion = maxOf(
            globalConfigState.value.versionNumber,
            appConfigsState[currentAppId]?.versionNumber ?: 1
        )
        val defaultConfig = AnimationEngineConfig(
            masterConfig = AnimationPresets.buildMasterConfigForPreset(AnimationPresetId.CASCADE_ACCORDION_PRO),
            componentSpecs = AnimationPresets.buildPresetSpecs(AnimationPresetId.CASCADE_ACCORDION_PRO),
            targetScope = "ALL",
            versionNumber = currentVersion + 1,
            updatedAt = System.currentTimeMillis(),
            notes = "Reset to Default Cascade Accordion Pro"
        )
        globalConfigState.value = defaultConfig
        appConfigsState.clear()
        draftConfigState.value = defaultConfig
        appPublishStates[currentAppId] = AnimationPublishState(
            appId = currentAppId,
            syncStatus = AnimationSyncStatus.ACTIVE,
            isActiveInApp = true,
            statusMessage = "Reset to default v${defaultConfig.versionNumber}",
            lastPublishedAt = defaultConfig.updatedAt,
            versionNumber = defaultConfig.versionNumber,
            targetScope = "ALL"
        )
        if (context != null) {
            saveToLocalPreferences(context, defaultConfig, "ALL", emptyList())
        }
        FirebaseSyncManager.syncAnimationEngineConfigToFirestore(
            appId = currentAppId,
            config = defaultConfig
        )
        configRevisionCounter.intValue++
        replayTriggerCounter.intValue++
        return defaultConfig
    }

    fun triggerReplay() {
        replayTriggerCounter.intValue++
    }

    /**
     * Clears only in-memory caches (preserving SharedPreferences) so unit/Robolectric tests
     * can simulate a fresh cold app restart cleanly.
     */
    fun resetInMemoryForRestartSimulation() {
        isInitialized = false
        globalConfigState.value = AnimationEngineConfig()
        appConfigsState.clear()
        draftConfigState.value = null
        isPreviewModeActive.value = false
        sandboxSlowMoFactor.value = 1.0f
        versionHistoryState.clear()
        appVersionHistoryMap.clear()
        appPublishStates.clear()
        replayTriggerCounter.intValue = 0
        configRevisionCounter.intValue = 0
    }

    private fun saveToLocalPreferences(
        context: Context,
        config: AnimationEngineConfig,
        scope: String,
        targetAppIds: List<String>
    ) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val json = serializeConfigToJson(config)
            val editor = prefs.edit()
            editor.putString(KEY_DRAFT_CONFIG_JSON, json)

            when (scope) {
                "ALL" -> {
                    editor.putString(KEY_GLOBAL_CONFIG_JSON, json)
                    // Remove stale per-app overrides so restarted apps inherit the new global config
                    prefs.all.keys
                        .filter { it.startsWith(KEY_APP_CONFIG_PREFIX) }
                        .forEach { editor.remove(it) }
                }
                "SELECTED" -> {
                    targetAppIds.map { normalizeAppId(it) }.distinct().forEach { id ->
                        editor.putString(KEY_APP_CONFIG_PREFIX + id, json)
                        saveHistoryForAppToEditor(editor, id)
                    }
                }
                else -> { // "CURRENT"
                    val primaryId = normalizeAppId(targetAppIds.firstOrNull() ?: SampleData.currentActiveAppId.value)
                    editor.putString(KEY_APP_CONFIG_PREFIX + primaryId, json)
                    saveHistoryForAppToEditor(editor, primaryId)
                }
            }

            val historyArray = JSONArray()
            versionHistoryState.take(8).forEach { item ->
                historyArray.put(serializeConfigToJson(item))
            }
            editor.putString(KEY_HISTORY_JSON_LIST, historyArray.toString())
            editor.apply()

            saveSyncStatesToLocalPreferences(context, targetAppIds, scope)
        } catch (e: Exception) {
            Log.w(TAG, "Error saving animation config to SharedPreferences: ${e.message}")
        }
    }

    private fun saveHistoryForAppToEditor(editor: android.content.SharedPreferences.Editor, appId: String) {
        val list = appVersionHistoryMap[appId] ?: return
        val arr = JSONArray()
        list.take(8).forEach { arr.put(serializeConfigToJson(it)) }
        editor.putString(KEY_APP_HISTORY_PREFIX + appId, arr.toString())
    }

    private fun saveSyncStatesToLocalPreferences(
        context: Context,
        targetAppIds: List<String>,
        scope: String
    ) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            val idsToPersist = if (scope == "ALL") (targetAppIds + "global").distinct() else targetAppIds
            idsToPersist.forEach { id ->
                appPublishStates[id]?.let { state ->
                    val obj = JSONObject().apply {
                        put("appId", state.appId)
                        put("syncStatus", state.syncStatus.name)
                        put("isActiveInApp", state.isActiveInApp)
                        put("statusMessage", state.statusMessage)
                        put("lastPublishedAt", state.lastPublishedAt)
                        put("versionNumber", state.versionNumber)
                        put("targetScope", state.targetScope)
                        if (state.errorMessage != null) put("errorMessage", state.errorMessage)
                    }
                    editor.putString(KEY_SYNC_STATE_PREFIX + id, obj.toString())
                }
            }
            editor.apply()
        } catch (e: Exception) {
            Log.w(TAG, "Error saving sync state: ${e.message}")
        }
    }

    private fun loadSyncStateForApp(prefs: android.content.SharedPreferences, appId: String): AnimationPublishState? {
        val raw = prefs.getString(KEY_SYNC_STATE_PREFIX + appId, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            AnimationPublishState(
                appId = obj.optString("appId", appId),
                syncStatus = safeEnum(obj.optString("syncStatus"), AnimationSyncStatus.ACTIVE),
                isActiveInApp = obj.optBoolean("isActiveInApp", true),
                statusMessage = obj.optString("statusMessage", ""),
                lastPublishedAt = obj.optLong("lastPublishedAt", 0L),
                versionNumber = obj.optInt("versionNumber", 1),
                targetScope = obj.optString("targetScope", "CURRENT"),
                errorMessage = obj.optString("errorMessage").takeIf { it.isNotBlank() }
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun loadFromLocalPreferences(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val globalJson = prefs.getString(KEY_GLOBAL_CONFIG_JSON, null)
            if (!globalJson.isNullOrBlank()) {
                parseConfigFromJson(globalJson)?.let { parsed ->
                    globalConfigState.value = parsed
                }
            }
            val draftJson = prefs.getString(KEY_DRAFT_CONFIG_JSON, null)
            if (!draftJson.isNullOrBlank()) {
                parseConfigFromJson(draftJson)?.let { parsed ->
                    draftConfigState.value = parsed
                }
            }
            // Load ALL persisted per-app configs cleanly (preventing partial loading bugs)
            prefs.all.forEach { (key, value) ->
                if (key.startsWith(KEY_APP_CONFIG_PREFIX) && value is String && value.isNotBlank()) {
                    val appId = key.removePrefix(KEY_APP_CONFIG_PREFIX)
                    parseConfigFromJson(value)?.let { parsed ->
                        appConfigsState[appId] = parsed
                    }
                } else if (key.startsWith(KEY_APP_HISTORY_PREFIX) && value is String && value.isNotBlank()) {
                    val appId = key.removePrefix(KEY_APP_HISTORY_PREFIX)
                    try {
                        val arr = JSONArray(value)
                        val list = mutableListOf<AnimationEngineConfig>()
                        for (i in 0 until arr.length()) {
                            parseConfigFromJson(arr.optString(i))?.let { list.add(it) }
                        }
                        if (list.isNotEmpty()) {
                            appVersionHistoryMap[appId] = list
                        }
                    } catch (_: Exception) {}
                } else if (key.startsWith(KEY_SYNC_STATE_PREFIX) && value is String && value.isNotBlank()) {
                    val appId = key.removePrefix(KEY_SYNC_STATE_PREFIX)
                    loadSyncStateForApp(prefs, appId)?.let { appPublishStates[appId] = it }
                }
            }

            val historyRaw = prefs.getString(KEY_HISTORY_JSON_LIST, null)
            if (!historyRaw.isNullOrBlank()) {
                val arr = JSONArray(historyRaw)
                versionHistoryState.clear()
                for (i in 0 until arr.length()) {
                    parseConfigFromJson(arr.optString(i))?.let { versionHistoryState.add(it) }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error loading animation config from SharedPreferences, using default: ${e.message}")
        }
    }

    /**
     * Exports [config] to a formatted JSON string for Admin backup/sharing.
     */
    fun serializeConfigToJson(config: AnimationEngineConfig, pretty: Boolean = false): String {
        return try {
            val root = JSONObject()
            root.put("versionNumber", config.versionNumber)
            root.put("targetScope", config.targetScope)
            root.put("updatedAt", config.updatedAt)
            root.put("updatedBy", config.updatedBy)
            root.put("notes", config.notes)

            val appsArray = JSONArray()
            config.selectedAppIds.forEach { appsArray.put(it) }
            root.put("selectedAppIds", appsArray)

            // Master config
            val m = config.masterConfig
            val masterObj = JSONObject().apply {
                put("masterEnabled", m.masterEnabled)
                put("reducedMotionMode", m.reducedMotionMode)
                put("lowEndPerformanceMode", m.lowEndPerformanceMode)
                put("respectSystemAnimatorScale", m.respectSystemAnimatorScale)
                put("speedMultiplier", m.speedMultiplier.toDouble())
                put("intensityLevel", m.intensityLevel.name)
                put("activePresetId", m.activePresetId.name)
                put("screenTransitionType", m.screenTransitionType.name)
                put("screenTransitionDurationMs", m.screenTransitionDurationMs)
            }
            root.put("masterConfig", masterObj)

            // Component specs
            val specsObj = JSONObject()
            config.componentSpecs.forEach { (key, spec) ->
                specsObj.put(key, serializeSpecToJson(spec))
            }
            root.put("componentSpecs", specsObj)

            // Screen overrides
            val screensObj = JSONObject()
            config.screenOverrides.forEach { (screenName, map) ->
                val sObj = JSONObject()
                map.forEach { (k, spec) ->
                    sObj.put(k, serializeSpecToJson(spec))
                }
                screensObj.put(screenName, sObj)
            }
            root.put("screenOverrides", screensObj)

            if (pretty) root.toString(2) else root.toString()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to serialize AnimationEngineConfig: ${e.message}")
            "{}"
        }
    }

    private fun serializeSpecToJson(spec: ComponentAnimationSpec): JSONObject {
        return JSONObject().apply {
            put("target", spec.target.name)
            put("enabled", spec.enabled)
            put("entranceType", spec.entranceType.name)
            put("exitType", spec.exitType.name)
            put("interactionType", spec.interactionType.name)
            put("hierarchyType", spec.hierarchyType.name)
            put("listScrollType", spec.listScrollType.name)
            put("microInteractionType", spec.microInteractionType.name)
            put("quizAnimationType", spec.quizAnimationType.name)
            put("loadingAnimationType", spec.loadingAnimationType.name)
            put("polishEffectType", spec.polishEffectType.name)
            put("direction", spec.direction.name)
            put("durationMs", spec.durationMs)
            put("exitDurationMs", spec.exitDurationMs)
            put("startDelayMs", spec.startDelayMs)
            put("staggerDelayMs", spec.staggerDelayMs)
            put("maxStaggerItems", spec.maxStaggerItems)
            put("dampingRatio", spec.dampingRatio.toDouble())
            put("stiffness", spec.stiffness.toDouble())
            put("initialScale", spec.initialScale.toDouble())
            put("pressScale", spec.pressScale.toDouble())
            put("translationDistanceDp", spec.translationDistanceDp.toDouble())
            put("exitTranslationDistanceDp", spec.exitTranslationDistanceDp.toDouble())
            put("rotationDegrees", spec.rotationDegrees.toDouble())
            put("cameraDistance", spec.cameraDistance.toDouble())
            put("initialAlpha", spec.initialAlpha.toDouble())
            put("easingCurve", spec.easingCurve.name)
            put("singleOpenAccordion", spec.singleOpenAccordion)
            put("continuousEffectEnabled", spec.continuousEffectEnabled)
        }
    }

    /**
     * Safely parses [json] into an [AnimationEngineConfig].
     * Never throws; falls back to safe defaults for any missing or invalid enum/field.
     */
    fun parseConfigFromJson(json: String): AnimationEngineConfig? {
        if (json.isBlank()) return null
        return try {
            val root = JSONObject(json)
            val mObj = root.optJSONObject("masterConfig")
            val presetId = safeEnum(mObj?.optString("activePresetId"), AnimationPresetId.CASCADE_ACCORDION_PRO)
            val masterConfig = if (mObj != null) {
                GlobalAnimationMasterConfig(
                    masterEnabled = mObj.optBoolean("masterEnabled", true),
                    reducedMotionMode = mObj.optBoolean("reducedMotionMode", false),
                    lowEndPerformanceMode = mObj.optBoolean("lowEndPerformanceMode", false),
                    respectSystemAnimatorScale = mObj.optBoolean("respectSystemAnimatorScale", true),
                    speedMultiplier = mObj.optDouble("speedMultiplier", 1.0).toFloat().coerceIn(0.25f, 3.0f),
                    intensityLevel = safeEnum(mObj.optString("intensityLevel"), AnimationIntensityLevel.BALANCED),
                    activePresetId = presetId,
                    screenTransitionType = safeEnum(mObj.optString("screenTransitionType"), ScreenTransitionAnimationType.SHARED_AXIS_X),
                    screenTransitionDurationMs = mObj.optInt("screenTransitionDurationMs", 280).coerceIn(0, 2000)
                )
            } else {
                GlobalAnimationMasterConfig()
            }

            val defaultSpecs = AnimationPresets.buildPresetSpecs(presetId).toMutableMap()
            val specsObj = root.optJSONObject("componentSpecs")
            if (specsObj != null) {
                val keys = specsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val target = safeEnum<AnimatableTarget>(key, null)
                    val sObj = specsObj.optJSONObject(key)
                    if (target != null && sObj != null) {
                        defaultSpecs[key] = parseSpecFromJson(target, sObj)
                    }
                }
            }

            val screenOverrides = mutableMapOf<String, Map<String, ComponentAnimationSpec>>()
            val screensObj = root.optJSONObject("screenOverrides")
            if (screensObj != null) {
                val sKeys = screensObj.keys()
                while (sKeys.hasNext()) {
                    val screenName = sKeys.next()
                    val innerObj = screensObj.optJSONObject(screenName)
                    if (innerObj != null) {
                        val innerMap = mutableMapOf<String, ComponentAnimationSpec>()
                        val tKeys = innerObj.keys()
                        while (tKeys.hasNext()) {
                            val tKey = tKeys.next()
                            val target = safeEnum<AnimatableTarget>(tKey, null)
                            val specJson = innerObj.optJSONObject(tKey)
                            if (target != null && specJson != null) {
                                innerMap[tKey] = parseSpecFromJson(target, specJson)
                            }
                        }
                        screenOverrides[screenName] = innerMap
                    }
                }
            }

            val selectedIds = mutableListOf<String>()
            val appsArr = root.optJSONArray("selectedAppIds")
            if (appsArr != null) {
                for (i in 0 until appsArr.length()) {
                    val id = appsArr.optString(i)
                    if (id.isNotBlank()) selectedIds.add(id)
                }
            }

            AnimationEngineConfig(
                masterConfig = masterConfig,
                componentSpecs = defaultSpecs,
                screenOverrides = screenOverrides,
                targetScope = root.optString("targetScope", "ALL"),
                selectedAppIds = selectedIds,
                versionNumber = root.optInt("versionNumber", 1),
                updatedAt = root.optLong("updatedAt", System.currentTimeMillis()),
                updatedBy = root.optString("updatedBy", "sobhadhanaraju1@gmail.com"),
                notes = root.optString("notes", "")
            )
        } catch (e: Exception) {
            Log.w(TAG, "Invalid JSON in parseConfigFromJson: ${e.message}")
            null
        }
    }

    private fun parseSpecFromJson(target: AnimatableTarget, obj: JSONObject): ComponentAnimationSpec {
        val def = AnimationPresets.getDefaultSpecForTarget(target)
        return ComponentAnimationSpec(
            target = target,
            enabled = obj.optBoolean("enabled", def.enabled),
            entranceType = safeEnum(obj.optString("entranceType"), def.entranceType),
            exitType = safeEnum(obj.optString("exitType"), def.exitType),
            interactionType = safeEnum(obj.optString("interactionType"), def.interactionType),
            hierarchyType = safeEnum(obj.optString("hierarchyType"), def.hierarchyType),
            listScrollType = safeEnum(obj.optString("listScrollType"), def.listScrollType),
            microInteractionType = safeEnum(obj.optString("microInteractionType"), def.microInteractionType),
            quizAnimationType = safeEnum(obj.optString("quizAnimationType"), def.quizAnimationType),
            loadingAnimationType = safeEnum(obj.optString("loadingAnimationType"), def.loadingAnimationType),
            polishEffectType = safeEnum(obj.optString("polishEffectType"), def.polishEffectType),
            direction = safeEnum(obj.optString("direction"), def.direction),
            durationMs = obj.optInt("durationMs", def.durationMs).coerceIn(0, 2500),
            exitDurationMs = obj.optInt("exitDurationMs", def.exitDurationMs).coerceIn(0, 2000),
            startDelayMs = obj.optInt("startDelayMs", def.startDelayMs).coerceIn(0, 2000),
            staggerDelayMs = obj.optInt("staggerDelayMs", def.staggerDelayMs).coerceIn(0, 500),
            maxStaggerItems = obj.optInt("maxStaggerItems", def.maxStaggerItems).coerceIn(1, 24),
            dampingRatio = obj.optDouble("dampingRatio", def.dampingRatio.toDouble()).toFloat().coerceIn(0.2f, 1.0f),
            stiffness = obj.optDouble("stiffness", def.stiffness.toDouble()).toFloat().coerceIn(50f, 3000f),
            initialScale = obj.optDouble("initialScale", def.initialScale.toDouble()).toFloat().coerceIn(0.5f, 1.5f),
            pressScale = obj.optDouble("pressScale", def.pressScale.toDouble()).toFloat().coerceIn(0.8f, 1.15f),
            translationDistanceDp = obj.optDouble("translationDistanceDp", def.translationDistanceDp.toDouble()).toFloat().coerceIn(0f, 120f),
            exitTranslationDistanceDp = obj.optDouble("exitTranslationDistanceDp", def.exitTranslationDistanceDp.toDouble()).toFloat().coerceIn(0f, 120f),
            rotationDegrees = obj.optDouble("rotationDegrees", def.rotationDegrees.toDouble()).toFloat().coerceIn(0f, 180f),
            cameraDistance = obj.optDouble("cameraDistance", def.cameraDistance.toDouble()).toFloat().coerceIn(4f, 48f),
            initialAlpha = obj.optDouble("initialAlpha", def.initialAlpha.toDouble()).toFloat().coerceIn(0f, 1f),
            easingCurve = safeEnum(obj.optString("easingCurve"), def.easingCurve),
            singleOpenAccordion = obj.optBoolean("singleOpenAccordion", def.singleOpenAccordion),
            continuousEffectEnabled = obj.optBoolean("continuousEffectEnabled", def.continuousEffectEnabled)
        )
    }

    private inline fun <reified T : Enum<T>> safeEnum(value: String?, fallback: T): T {
        if (value.isNullOrBlank()) return fallback
        return try {
            enumValueOf<T>(value)
        } catch (_: Exception) {
            fallback
        }
    }

    @JvmName("safeEnumNullable")
    private inline fun <reified T : Enum<T>> safeEnum(value: String?, fallback: T?): T? {
        if (value.isNullOrBlank()) return fallback
        return try {
            enumValueOf<T>(value)
        } catch (_: Exception) {
            fallback
        }
    }
}
