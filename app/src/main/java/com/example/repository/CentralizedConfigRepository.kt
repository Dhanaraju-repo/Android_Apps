package com.example.repository

import android.content.Context
import com.example.data.SampleData
import com.example.model.AppServiceConfigMetadata
import com.example.model.CentralizedConfigSecurityGuard
import com.example.model.ConfigAuditLogEntry
import com.example.model.ConfigEnvironment
import com.example.model.ServiceConfigCategory
import com.example.model.UpsertCentralizedConfigRequest
import com.example.util.AdminFirebaseAuthManager
import com.example.util.AdminSessionManager
import com.example.util.FirebaseSyncManager
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Mediates all centralized credential & configuration management through authenticated Super Admin
 * Cloud Functions (`functions/centralizedConfigs.js`).
 *
 * Security invariants:
 * - Never persists plaintext secrets to Room, DataStore, or SharedPreferences.
 * - StateFlows hold strictly non-secret metadata + masked previews.
 * - Plaintext reveal is returned only for ephemeral authorized display and audited server-side.
 */
object CentralizedConfigRepository {

    private const val FUNCTIONS_REGION = "us-central1"

    private val _configsFlow = MutableStateFlow<List<AppServiceConfigMetadata>>(emptyList())
    val configsFlow: StateFlow<List<AppServiceConfigMetadata>> = _configsFlow.asStateFlow()

    private val _auditLogsFlow = MutableStateFlow<List<ConfigAuditLogEntry>>(emptyList())
    val auditLogsFlow: StateFlow<List<ConfigAuditLogEntry>> = _auditLogsFlow.asStateFlow()

    private val _isLoadingFlow = MutableStateFlow(false)
    val isLoadingFlow: StateFlow<Boolean> = _isLoadingFlow.asStateFlow()

    private val _lastErrorFlow = MutableStateFlow<String?>(null)
    val lastErrorFlow: StateFlow<String?> = _lastErrorFlow.asStateFlow()

    /**
     * Test hook for deterministic Robolectric testing without live Cloud Functions network calls.
     */
    @Volatile
    internal var callableInvokerOverride: (suspend (functionName: String, payload: Map<String, Any?>) -> Map<String, Any?>)? = null

    fun clearSessionState() {
        _configsFlow.value = emptyList()
        _auditLogsFlow.value = emptyList()
        _lastErrorFlow.value = null
    }

    private suspend fun verifySuperAdminSession(context: Context?, appId: String): Result<Unit> {
        val ctx = context ?: SampleData.getAppContext()
            ?: return Result.failure(IllegalStateException("Application context unavailable."))
        if (!AdminSessionManager.isSingleAdminSession(ctx)) {
            return Result.failure(SecurityException("Super Admin privileges are required for Centralized Config & Keys."))
        }
        val overrideActive = callableInvokerOverride != null
        if (overrideActive) return Result.success(Unit)
        return AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
            context = ctx,
            appId = appId.ifBlank { SampleData.currentActiveAppId.value }
        ).map { Unit }
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun invokeCallable(
        functionName: String,
        payload: Map<String, Any?>
    ): Map<String, Any?> {
        val override = callableInvokerOverride
        if (override != null) {
            return override.invoke(functionName, payload)
        }
        return withContext(Dispatchers.IO) {
            val functions = FirebaseFunctions.getInstance(FirebaseSyncManager.auth.app, FUNCTIONS_REGION)
            val result = functions.getHttpsCallable(functionName).call(payload).await()
            (result.getData() as? Map<String, Any?>) ?: emptyMap()
        }
    }

    suspend fun refreshConfigs(
        context: Context?,
        appId: String = "ALL",
        category: ServiceConfigCategory? = null,
        environment: ConfigEnvironment? = null,
        includeInactive: Boolean = true
    ): Result<List<AppServiceConfigMetadata>> {
        _isLoadingFlow.value = true
        _lastErrorFlow.value = null
        return runCatching {
            verifySuperAdminSession(context, appId).getOrThrow()
            val payload = hashMapOf<String, Any?>(
                "appId" to appId.ifBlank { "ALL" },
                "serviceCategory" to (category?.code ?: "ALL"),
                "environment" to (environment?.code ?: "ALL"),
                "includeInactive" to includeInactive
            )
            val data = invokeCallable("listCentralizedConfigs", payload)
            val rawList = (data["configs"] as? List<*>) ?: emptyList<Any?>()
            val parsed = rawList.mapNotNull { item ->
                (item as? Map<*, *>)?.let { parseConfigMetadata(it) }
            }
            _configsFlow.value = parsed
            parsed
        }.onFailure { err ->
            _lastErrorFlow.value = err.message ?: "Failed to load centralized configs."
        }.also {
            _isLoadingFlow.value = false
        }
    }

    suspend fun upsertConfig(
        context: Context?,
        request: UpsertCentralizedConfigRequest
    ): Result<AppServiceConfigMetadata> {
        CentralizedConfigSecurityGuard.validateRequest(request).onFailure { err ->
            _lastErrorFlow.value = err.message
            return Result.failure(err)
        }
        _isLoadingFlow.value = true
        _lastErrorFlow.value = null
        return runCatching {
            verifySuperAdminSession(context, request.appId).getOrThrow()
            val payload = hashMapOf<String, Any?>(
                "configId" to request.configId,
                "appId" to request.appId.trim(),
                "appDisplayName" to request.appDisplayName.trim(),
                "serviceCategory" to request.serviceCategory.code,
                "environment" to request.environment.code,
                "providerName" to request.providerName.trim(),
                "keyIdentifier" to request.keyIdentifier.trim(),
                "endpointUrl" to request.endpointUrl.trim(),
                "configSettings" to request.configSettings,
                "secretValue" to request.secretValue.trim(),
                "isActive" to request.isActive
            )
            val data = invokeCallable("upsertCentralizedConfig", payload)
            val rawCfg = (data["config"] as? Map<*, *>)
                ?: error("Server did not return configuration metadata.")
            val saved = parseConfigMetadata(rawCfg)
            _configsFlow.value = (_configsFlow.value.filterNot { it.configId == saved.configId } + saved)
                .sortedByDescending { it.updatedAtMs }
            saved
        }.onFailure { err ->
            _lastErrorFlow.value = err.message ?: "Failed to save configuration."
        }.also {
            _isLoadingFlow.value = false
        }
    }

    suspend fun revealSecret(
        context: Context?,
        config: AppServiceConfigMetadata,
        reason: String
    ): Result<String> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 4) {
            return Result.failure(IllegalArgumentException("Please enter a short audit reason (>= 4 chars) to view this secret."))
        }
        return runCatching {
            verifySuperAdminSession(context, config.appId).getOrThrow()
            val data = invokeCallable(
                "revealCentralizedConfigSecret",
                mapOf(
                    "configId" to config.configId,
                    "reason" to cleanReason
                )
            )
            (data["secretValue"] as? String)?.takeIf { it.isNotEmpty() }
                ?: error("No secret value returned for this configuration.")
        }.onFailure { err ->
            _lastErrorFlow.value = err.message ?: "Unable to reveal secret."
        }
    }

    suspend fun validateConfig(
        context: Context?,
        config: AppServiceConfigMetadata
    ): Result<AppServiceConfigMetadata> {
        return runCatching {
            verifySuperAdminSession(context, config.appId).getOrThrow()
            val data = invokeCallable(
                "validateCentralizedConfig",
                mapOf("configId" to config.configId)
            )
            val updated = config.copy(
                validationStatus = (data["validationStatus"] as? String) ?: config.validationStatus,
                validationMessage = (data["validationMessage"] as? String) ?: config.validationMessage,
                lastValidatedAtMs = (data["lastValidatedAtMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
            _configsFlow.value = _configsFlow.value.map {
                if (it.configId == updated.configId) updated else it
            }
            updated
        }.onFailure { err ->
            _lastErrorFlow.value = err.message ?: "Validation failed."
        }
    }

    suspend fun setConfigStatus(
        context: Context?,
        config: AppServiceConfigMetadata,
        isActive: Boolean
    ): Result<AppServiceConfigMetadata> {
        return runCatching {
            verifySuperAdminSession(context, config.appId).getOrThrow()
            val data = invokeCallable(
                "setCentralizedConfigStatus",
                mapOf(
                    "configId" to config.configId,
                    "isActive" to isActive
                )
            )
            val updated = config.copy(
                isActive = (data["isActive"] as? Boolean) ?: isActive,
                updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
            _configsFlow.value = _configsFlow.value.map {
                if (it.configId == updated.configId) updated else it
            }
            updated
        }.onFailure { err ->
            _lastErrorFlow.value = err.message ?: "Unable to update status."
        }
    }

    suspend fun deleteConfig(
        context: Context?,
        config: AppServiceConfigMetadata
    ): Result<Unit> {
        return runCatching {
            verifySuperAdminSession(context, config.appId).getOrThrow()
            invokeCallable(
                "deleteCentralizedConfig",
                mapOf("configId" to config.configId)
            )
            _configsFlow.value = _configsFlow.value.filterNot { it.configId == config.configId }
            Unit
        }.onFailure { err ->
            _lastErrorFlow.value = err.message ?: "Unable to delete configuration."
        }
    }

    suspend fun refreshAuditLogs(
        context: Context?,
        appId: String = "ALL",
        configId: String = "",
        limit: Int = 40
    ): Result<List<ConfigAuditLogEntry>> {
        return runCatching {
            verifySuperAdminSession(context, appId).getOrThrow()
            val data = invokeCallable(
                "getConfigAuditLogs",
                mapOf(
                    "appId" to appId,
                    "configId" to configId,
                    "limit" to limit
                )
            )
            val rawLogs = (data["logs"] as? List<*>) ?: emptyList<Any?>()
            val parsed = rawLogs.mapNotNull { item ->
                (item as? Map<*, *>)?.let { parseAuditEntry(it) }
            }
            _auditLogsFlow.value = parsed
            parsed
        }
    }

    private fun parseConfigMetadata(map: Map<*, *>): AppServiceConfigMetadata {
        val rawSettings = (map["configSettings"] as? Map<*, *>)
            ?.entries
            ?.mapNotNull { (k, v) ->
                val key = k?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                key to (v?.toString().orEmpty())
            }
            ?.toMap()
            ?: emptyMap()
        return AppServiceConfigMetadata(
            configId = map["configId"]?.toString().orEmpty(),
            appId = map["appId"]?.toString().orEmpty(),
            appDisplayName = map["appDisplayName"]?.toString().orEmpty(),
            serviceCategory = ServiceConfigCategory.fromCode(map["serviceCategory"]?.toString()),
            environment = ConfigEnvironment.fromCode(map["environment"]?.toString()),
            providerName = map["providerName"]?.toString().orEmpty(),
            keyIdentifier = map["keyIdentifier"]?.toString().orEmpty(),
            endpointUrl = map["endpointUrl"]?.toString().orEmpty(),
            configSettings = rawSettings,
            maskedValue = map["maskedValue"]?.toString().orEmpty(),
            hasSecret = map["hasSecret"] == true,
            isActive = map["isActive"] != false,
            validationStatus = map["validationStatus"]?.toString().orEmpty().ifBlank { "PENDING" },
            validationMessage = map["validationMessage"]?.toString().orEmpty(),
            lastValidatedAtMs = (map["lastValidatedAtMs"] as? Number)?.toLong() ?: 0L,
            usageCount = (map["usageCount"] as? Number)?.toLong() ?: 0L,
            lastUsedAtMs = (map["lastUsedAtMs"] as? Number)?.toLong() ?: 0L,
            createdAtMs = (map["createdAtMs"] as? Number)?.toLong() ?: 0L,
            updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L,
            updatedByUid = map["updatedByUid"]?.toString().orEmpty(),
            updatedByEmail = map["updatedByEmail"]?.toString().orEmpty()
        )
    }

    private fun parseAuditEntry(map: Map<*, *>): ConfigAuditLogEntry {
        return ConfigAuditLogEntry(
            logId = map["logId"]?.toString().orEmpty(),
            configId = map["configId"]?.toString().orEmpty(),
            appId = map["appId"]?.toString().orEmpty(),
            serviceCategory = map["serviceCategory"]?.toString().orEmpty(),
            environment = map["environment"]?.toString().orEmpty(),
            action = map["action"]?.toString().orEmpty(),
            summary = map["summary"]?.toString().orEmpty(),
            adminUid = map["adminUid"]?.toString().orEmpty(),
            adminEmail = map["adminEmail"]?.toString().orEmpty(),
            tenantId = map["tenantId"]?.toString().orEmpty(),
            timestampMs = (map["timestampMs"] as? Number)?.toLong() ?: 0L,
            timestampIso = map["timestampIso"]?.toString().orEmpty()
        )
    }
}
