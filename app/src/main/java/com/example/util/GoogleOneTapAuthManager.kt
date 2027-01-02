package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.example.model.GoogleOneTapConfig
import com.google.firebase.firestore.ListenerRegistration
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Centralized Authentication Feature Switch Manager for Google One Tap.
 * Enforces global disable/enable behavior across registered app tenants,
 * strict verified Single-Admin authorization, and real-time remote configuration sync.
 *
 * Remote parameter: "google_one_tap_enabled"
 * Default: true (the authorized Single Admin can disable globally for all apps).
 */
object GoogleOneTapAuthManager {
    private const val TAG = "GoogleOneTapAuthManager"
    private const val PREFS_NAME = "google_one_tap_config_prefs"

    private const val KEY_GLOBALLY_ENABLED = "key_one_tap_globally_enabled"
    private const val KEY_TARGET_SCOPE = "key_one_tap_target_scope"
    private const val KEY_APP_OVERRIDES_JSON = "key_one_tap_app_overrides_json"
    private const val KEY_LAST_UPDATED = "key_one_tap_last_updated"
    private const val KEY_UPDATED_BY = "key_one_tap_updated_by"
    private const val KEY_UPDATED_ROLE = "key_one_tap_updated_role"

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _configFlow = MutableStateFlow(GoogleOneTapConfig.defaultEnabled())
    val configFlow: StateFlow<GoogleOneTapConfig> = _configFlow.asStateFlow()

    private val _configState = mutableStateOf(GoogleOneTapConfig.defaultEnabled())
    val configState: State<GoogleOneTapConfig> = _configState

    @Volatile
    private var isInitialized = false
    private var remoteConfigListener: ListenerRegistration? = null

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Initializes the manager from local SharedPreferences and establishes
     * Firestore real-time listener for remote config synchronization.
     */
    fun initialize(context: Context) {
        val appContext = context.applicationContext
        synchronized(this) {
            if (!isInitialized) {
                val cachedConfig = loadFromPrefs(appContext)
                _configFlow.value = cachedConfig
                _configState.value = cachedConfig
                isInitialized = true
            }
            if (remoteConfigListener == null) {
                remoteConfigListener = setupRemoteConfigListener(appContext)
            }
        }
    }

    private fun loadFromPrefs(context: Context): GoogleOneTapConfig {
        return try {
            val prefs = getPrefs(context)
            val isEnabled = prefs.getBoolean(KEY_GLOBALLY_ENABLED, true)
            val scope = prefs.getString(KEY_TARGET_SCOPE, GoogleOneTapConfig.SCOPE_ALL)
                ?: GoogleOneTapConfig.SCOPE_ALL
            val overridesJson = prefs.getString(KEY_APP_OVERRIDES_JSON, null)
            val lastUpdated = prefs.getLong(KEY_LAST_UPDATED, System.currentTimeMillis())
            val updatedBy = prefs.getString(KEY_UPDATED_BY, "") ?: ""
            val updatedRole = prefs.getString(KEY_UPDATED_ROLE, "ADMIN") ?: "ADMIN"

            val overrides: Map<String, Boolean> = if (!overridesJson.isNullOrBlank()) {
                val type = object : TypeToken<Map<String, Boolean>>() {}.type
                gson.fromJson(overridesJson, type) ?: emptyMap()
            } else {
                emptyMap()
            }

            GoogleOneTapConfig(
                isGloballyEnabled = isEnabled,
                targetScope = scope,
                appOverrides = overrides,
                lastUpdatedTimestamp = lastUpdated,
                lastUpdatedByEmail = updatedBy,
                lastUpdatedRole = updatedRole
            )
        } catch (e: Exception) {
            Log.w(TAG, "Error loading cached Google One Tap config: ${e.message}")
            GoogleOneTapConfig.defaultEnabled()
        }
    }

    private fun saveToPrefs(context: Context, config: GoogleOneTapConfig) {
        try {
            val prefs = getPrefs(context)
            val overridesJson = gson.toJson(config.appOverrides)
            prefs.edit()
                .putBoolean(KEY_GLOBALLY_ENABLED, config.isGloballyEnabled)
                .putString(KEY_TARGET_SCOPE, config.targetScope)
                .putString(KEY_APP_OVERRIDES_JSON, overridesJson)
                .putLong(KEY_LAST_UPDATED, config.lastUpdatedTimestamp)
                .putString(KEY_UPDATED_BY, config.lastUpdatedByEmail)
                .putString(KEY_UPDATED_ROLE, config.lastUpdatedRole)
                .apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist Google One Tap config to SharedPreferences", e)
        }
    }

    fun isGoogleOneTapEnabled(appId: String): Boolean {
        return _configFlow.value.isOneTapEnabledForApp(appId)
    }

    fun getCurrentConfig(): GoogleOneTapConfig = _configFlow.value

    /**
     * Checks whether the current session is the Firebase-verified Single Admin.
     * Never authorizes based on email allowlists alone.
     */
    fun isAuthorizedAdmin(context: Context): Boolean {
        return AdminAuthorizationManager.isAuthorizedAdminSession(context)
    }

    /**
     * Centralized update method with strict verified Single-Admin authorization enforcement.
     */
    fun updateConfig(
        context: Context,
        newConfig: GoogleOneTapConfig,
        onRemoteSyncComplete: ((Result<Unit>) -> Unit)? = null
    ): Result<Unit> {
        val appContext = context.applicationContext
        if (!isAuthorizedAdmin(appContext)) {
            val email = AdminSessionManager.getAdminEmail(appContext).ifBlank { "anonymous" }
            Log.w(TAG, "Unauthorized attempt to modify Google One Tap setting by $email")
            return Result.failure(
                SecurityException("Unauthorized: Only the verified Administrator can modify authentication settings.")
            )
        }

        val enrichedConfig = newConfig.copy(
            targetScope = newConfig.targetScope.ifBlank { GoogleOneTapConfig.SCOPE_ALL },
            appOverrides = newConfig.appOverrides,
            lastUpdatedTimestamp = System.currentTimeMillis(),
            lastUpdatedByEmail = AdminSessionManager.getAdminEmail(appContext),
            lastUpdatedRole = AdminRole.ADMIN.name
        )

        _configFlow.value = enrichedConfig
        _configState.value = enrichedConfig
        saveToPrefs(appContext, enrichedConfig)
        syncConfigToRemote(enrichedConfig, onRemoteSyncComplete)

        Log.i(TAG, "Google One Tap config updated: globallyEnabled=${enrichedConfig.isGloballyEnabled}, scope=${enrichedConfig.targetScope}")
        return Result.success(Unit)
    }

    fun setGloballyEnabled(context: Context, enabled: Boolean): Result<Unit> {
        val current = _configFlow.value
        val updated = current.copy(
            isGloballyEnabled = enabled,
            targetScope = GoogleOneTapConfig.SCOPE_ALL,
            appOverrides = emptyMap()
        )
        return updateConfig(context, updated)
    }

    fun applyToAllApps(context: Context, enabled: Boolean): Result<Unit> {
        val current = _configFlow.value
        val updated = current.copy(
            isGloballyEnabled = enabled,
            targetScope = GoogleOneTapConfig.SCOPE_ALL,
            appOverrides = emptyMap()
        )
        return updateConfig(context, updated)
    }

    fun resetToDefaults(context: Context): Result<Unit> {
        return updateConfig(context, GoogleOneTapConfig.defaultEnabled())
    }

    private fun syncConfigToRemote(
        config: GoogleOneTapConfig,
        onComplete: ((Result<Unit>) -> Unit)? = null
    ) {
        scope.launch {
            val result = try {
                FirebaseSyncManager.firestore
                    .collection("app_configurations")
                    .document("google_one_tap_auth_settings")
                    .set(
                        hashMapOf(
                            "google_one_tap_enabled" to config.isGloballyEnabled,
                            "target_scope" to config.targetScope,
                            "app_overrides" to config.appOverrides,
                            "updated_at" to config.lastUpdatedTimestamp,
                            "updated_by" to config.lastUpdatedByEmail,
                            "updated_role" to config.lastUpdatedRole,
                            "parameter_name" to config.parameterName
                        ),
                        com.google.firebase.firestore.SetOptions.merge()
                    )
                    .awaitTask()
                Log.d(TAG, "Synced Google One Tap config to Firestore successfully.")
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to sync Google One Tap config to Firestore.", e)
                Result.failure(e)
            }
            withContext(Dispatchers.Main) {
                onComplete?.invoke(result)
            }
        }
    }

    private fun setupRemoteConfigListener(context: Context): ListenerRegistration? {
        try {
            val firestore = FirebaseSyncManager.firestore
            return firestore.collection("app_configurations").document("google_one_tap_auth_settings")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.d(TAG, "Remote config listener error (operating with local cache): ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null && snapshot.exists()) {
                        try {
                            val isEnabled = snapshot.getBoolean("google_one_tap_enabled") ?: true
                            val lastUpdated = snapshot.getLong("updated_at") ?: System.currentTimeMillis()
                            val updatedBy = snapshot.getString("updated_by") ?: ""
                            val updatedRole = snapshot.getString("updated_role") ?: AdminRole.ADMIN.name

                            val remoteConfig = GoogleOneTapConfig(
                                isGloballyEnabled = isEnabled,
                                targetScope = GoogleOneTapConfig.SCOPE_ALL,
                                appOverrides = emptyMap(),
                                lastUpdatedTimestamp = lastUpdated,
                                lastUpdatedByEmail = updatedBy,
                                lastUpdatedRole = updatedRole
                            )

                            _configFlow.value = remoteConfig
                            _configState.value = remoteConfig
                            saveToPrefs(context, remoteConfig)
                            Log.d(TAG, "Received remote Google One Tap config update: $remoteConfig")
                        } catch (parseEx: Exception) {
                            Log.w(TAG, "Error parsing remote Google One Tap config: ${parseEx.message}")
                        }
                    }
                }
        } catch (e: Exception) {
            Log.d(TAG, "Remote config listener initialization skipped: ${e.message}")
            return null
        }
    }

    fun fetchRemoteConfig(
        context: Context,
        onComplete: ((Result<GoogleOneTapConfig>) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                val snapshot = FirebaseSyncManager.firestore
                    .collection("app_configurations")
                    .document("google_one_tap_auth_settings")
                    .get()
                    .awaitTask()

                val resolved = if (snapshot.exists()) {
                    val isEnabled = snapshot.getBoolean("google_one_tap_enabled") ?: true
                    val lastUpdated = snapshot.getLong("updated_at") ?: System.currentTimeMillis()
                    val updatedBy = snapshot.getString("updated_by") ?: ""
                    val updatedRole = snapshot.getString("updated_role") ?: AdminRole.ADMIN.name

                    val remoteConfig = GoogleOneTapConfig(
                        isGloballyEnabled = isEnabled,
                        targetScope = GoogleOneTapConfig.SCOPE_ALL,
                        appOverrides = emptyMap(),
                        lastUpdatedTimestamp = lastUpdated,
                        lastUpdatedByEmail = updatedBy,
                        lastUpdatedRole = updatedRole
                    )

                    _configFlow.value = remoteConfig
                    _configState.value = remoteConfig
                    saveToPrefs(appContext, remoteConfig)
                    remoteConfig
                } else {
                    _configFlow.value
                }
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(Result.success(resolved))
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e(TAG, "Manual remote config fetch failed.", e)
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(Result.failure(e))
                }
            }
        }
    }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitTask(): T {
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            addOnSuccessListener { cont.resumeWith(Result.success(it)) }
            addOnFailureListener { cont.resumeWith(Result.failure(it)) }
        }
    }
}
