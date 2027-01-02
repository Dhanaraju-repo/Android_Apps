package com.example.util

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Granular pipeline stages for Admin Panel authentication, claim verification,
 * Firestore auth-state persistence, restoration, and logout.
 */
enum class AdminAuthStage(val label: String) {
    INPUT_VALIDATION("Input Validation"),
    TENANT_CONFIG_RESOLVE("Tenant Config Resolution"),
    FIRESTORE_TENANT_SYNC("Firestore Tenant Config Sync"),
    FIREBASE_PROJECT_CHECK("Firebase Project Match Check"),
    FIREBASE_TENANT_BIND("Firebase Auth Tenant Binding"),
    GOOGLE_CREDENTIAL_MANAGER("Google Credential Manager"),
    FIREBASE_AUTH_SIGN_IN("Firebase Auth Sign-In"),
    ID_TOKEN_CLAIM_FETCH("ID Token & Claims Fetch"),
    ROLE_CLAIM_EVALUATION("Single-Admin Authorization Check"),
    LOCAL_SESSION_PERSIST("Local Session Persistence"),
    FIRESTORE_AUTH_STATE_PERSIST("Firestore Auth State Persistence"),
    PASSWORD_RESET("Admin Password Reset"),
    SESSION_RESTORE("Session Restore & Validation"),
    SESSION_LOGOUT("Admin Session Logout")
}

enum class AdminAuthStepStatus {
    STARTED,
    SUCCESS,
    WARNING,
    FAILURE
}

data class AdminAuthDebugEntry(
    val id: String = UUID.randomUUID().toString().take(8),
    val attemptId: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val elapsedMs: Long = 0L,
    val stage: AdminAuthStage,
    val status: AdminAuthStepStatus,
    val summary: String,
    val errorCode: String? = null,
    val details: Map<String, String> = emptyMap()
)

/**
 * Structured, credential-safe debug logger for the Admin Panel authentication flow.
 * Captures every stage in-memory (StateFlow), emits structured Logcat records under [TAG],
 * and persists the last failure snapshot so the exact failure point can be pinpointed
 * both in Logcat and in the in-app Auth Diagnostics panel.
 */
object AdminAuthDebugLogger {
    private const val TAG = "AdminAuthDebug"
    private const val MAX_ENTRIES = 60
    private const val PREFS_NAME = "appsc_admin_auth_debug_prefs"
    private const val KEY_LAST_FAILURE_STAGE = "last_failure_stage"
    private const val KEY_LAST_FAILURE_CODE = "last_failure_code"
    private const val KEY_LAST_FAILURE_SUMMARY = "last_failure_summary"
    private const val KEY_LAST_FAILURE_TIMESTAMP = "last_failure_timestamp"
    private const val KEY_LAST_ATTEMPT_ID = "last_attempt_id"

    private val REDACTED_KEY_TOKENS = setOf(
        "password", "pass", "pwd", "token", "idtoken", "secret", "apikey", "key", "credential", "jwt"
    )

    private val lock = Any()
    private var attemptStartedAtMs: Long = System.currentTimeMillis()

    private val _activeAttemptId = MutableStateFlow("")
    val activeAttemptId: StateFlow<String> = _activeAttemptId.asStateFlow()

    private val _entries = MutableStateFlow<List<AdminAuthDebugEntry>>(emptyList())
    val entries: StateFlow<List<AdminAuthDebugEntry>> = _entries.asStateFlow()

    private val _lastFailure = MutableStateFlow<AdminAuthDebugEntry?>(null)
    val lastFailure: StateFlow<AdminAuthDebugEntry?> = _lastFailure.asStateFlow()

    fun maskEmail(email: String?): String {
        val clean = email?.trim().orEmpty()
        if (clean.isBlank()) return "(empty)"
        val atIdx = clean.indexOf('@')
        if (atIdx <= 1) return "***${clean.substring(atIdx.coerceAtLeast(0))}"
        val local = clean.substring(0, atIdx)
        val domain = clean.substring(atIdx)
        val prefix = local.take(2)
        val suffix = if (local.length > 3) local.takeLast(1) else ""
        return "$prefix***$suffix$domain"
    }

    internal fun sanitizeDetails(raw: Map<String, String>): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        val sanitized = LinkedHashMap<String, String>(raw.size)
        for ((k, v) in raw) {
            val lowerKey = k.lowercase(Locale.ROOT)
            val isSensitive = REDACTED_KEY_TOKENS.any { token -> lowerKey.contains(token) }
            sanitized[k] = if (isSensitive) "[REDACTED]" else v.take(240)
        }
        return sanitized
    }

    fun startAttempt(
        flowName: String,
        appId: String,
        expectedTenantId: String = "",
        email: String? = null,
        context: Context? = null
    ): String {
        val newAttemptId = "auth-${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        synchronized(lock) {
            attemptStartedAtMs = now
            _activeAttemptId.value = newAttemptId
            _lastFailure.value = null
        }
        logStep(
            stage = AdminAuthStage.INPUT_VALIDATION,
            status = AdminAuthStepStatus.STARTED,
            summary = "Starting $flowName flow",
            details = buildMap {
                put("flow", flowName)
                put("appId", appId.ifBlank { "(blank)" })
                if (expectedTenantId.isNotBlank()) put("expectedTenantId", expectedTenantId)
                if (!email.isNullOrBlank()) put("email", maskEmail(email))
                put("firestoreDb", FirebaseSyncManager.FIRESTORE_DATABASE_ID)
            },
            attemptIdOverride = newAttemptId,
            context = context
        )
        return newAttemptId
    }

    fun logStep(
        stage: AdminAuthStage,
        status: AdminAuthStepStatus,
        summary: String,
        errorCode: String? = null,
        details: Map<String, String> = emptyMap(),
        attemptIdOverride: String? = null,
        context: Context? = null
    ): AdminAuthDebugEntry {
        val now = System.currentTimeMillis()
        val safeDetails = sanitizeDetails(details)
        val entry = synchronized(lock) {
            val currentAttempt = attemptIdOverride?.takeIf { it.isNotBlank() }
                ?: _activeAttemptId.value.ifBlank {
                    val generated = "auth-${UUID.randomUUID().toString().take(8)}"
                    _activeAttemptId.value = generated
                    attemptStartedAtMs = now
                    generated
                }
            val elapsed = (now - attemptStartedAtMs).coerceAtLeast(0L)
            val created = AdminAuthDebugEntry(
                attemptId = currentAttempt,
                timestampMs = now,
                elapsedMs = elapsed,
                stage = stage,
                status = status,
                summary = summary,
                errorCode = errorCode?.trim()?.takeIf { it.isNotBlank() },
                details = safeDetails
            )
            val updated = (_entries.value + created).takeLast(MAX_ENTRIES)
            _entries.value = updated
            if (status == AdminAuthStepStatus.FAILURE) {
                _lastFailure.value = created
            }
            created
        }

        emitToLogcat(entry)

        if (status == AdminAuthStepStatus.FAILURE && context != null) {
            persistLastFailureSummary(context, entry)
        }
        return entry
    }

    private fun emitToLogcat(entry: AdminAuthDebugEntry) {
        val detailsPart = if (entry.details.isEmpty()) {
            ""
        } else {
            entry.details.entries.joinToString(prefix = " | ", separator = ", ") { "${it.key}=${it.value}" }
        }
        val codePart = entry.errorCode?.let { " [code=$it]" }.orEmpty()
        val line = "[${entry.attemptId} +${entry.elapsedMs}ms] [${entry.stage.name}] [${entry.status.name}]$codePart ${entry.summary}$detailsPart"
        try {
            when (entry.status) {
                AdminAuthStepStatus.FAILURE -> Log.e(TAG, line)
                AdminAuthStepStatus.WARNING -> Log.w(TAG, line)
                AdminAuthStepStatus.STARTED, AdminAuthStepStatus.SUCCESS -> Log.i(TAG, line)
            }
        } catch (_: Throwable) {
            // Safe no-op in pure JVM unit tests without android.util.Log mocked
        }
    }

    private fun persistLastFailureSummary(context: Context, entry: AdminAuthDebugEntry) {
        try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_FAILURE_STAGE, entry.stage.name)
                .putString(KEY_LAST_FAILURE_CODE, entry.errorCode.orEmpty())
                .putString(KEY_LAST_FAILURE_SUMMARY, entry.summary)
                .putLong(KEY_LAST_FAILURE_TIMESTAMP, entry.timestampMs)
                .putString(KEY_LAST_ATTEMPT_ID, entry.attemptId)
                .apply()
        } catch (_: Throwable) {
            // Best-effort persistence only
        }
    }

    fun getPersistedLastFailureSummary(context: Context): String? {
        return try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val stage = prefs.getString(KEY_LAST_FAILURE_STAGE, "").orEmpty()
            if (stage.isBlank()) return null
            val code = prefs.getString(KEY_LAST_FAILURE_CODE, "").orEmpty()
            val summary = prefs.getString(KEY_LAST_FAILURE_SUMMARY, "").orEmpty()
            val codeSuffix = if (code.isNotBlank()) " ($code)" else ""
            "$stage$codeSuffix: $summary"
        } catch (_: Throwable) {
            null
        }
    }

    fun getCurrentAttemptEntries(): List<AdminAuthDebugEntry> {
        val currentId = _activeAttemptId.value
        val snapshot = _entries.value
        return if (currentId.isBlank()) snapshot else snapshot.filter { it.attemptId == currentId }
    }

    fun exportDiagnosticReport(): String {
        val snapshot = _entries.value
        val failure = _lastFailure.value
        val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return buildString {
            appendLine("=== Admin Auth Diagnostic Report ===")
            appendLine("Attempt ID: ${_activeAttemptId.value.ifBlank { "none" }}")
            appendLine("Firestore DB: ${FirebaseSyncManager.FIRESTORE_DATABASE_ID}")
            if (failure != null) {
                appendLine("Exact Failure Point: ${failure.stage.name} (${failure.stage.label})")
                appendLine("Error Code: ${failure.errorCode ?: "N/A"}")
                appendLine("Failure Summary: ${failure.summary}")
            } else {
                appendLine("Exact Failure Point: None recorded")
            }
            appendLine("--- Step Timeline (${snapshot.size} entries) ---")
            snapshot.forEach { entry ->
                val ts = timeFmt.format(Date(entry.timestampMs))
                val codePart = entry.errorCode?.let { " [$it]" }.orEmpty()
                val detailPart = if (entry.details.isNotEmpty()) {
                    " | " + entry.details.entries.joinToString(", ") { "${it.key}=${it.value}" }
                } else ""
                appendLine("$ts (+${entry.elapsedMs}ms) [${entry.status}] ${entry.stage.name}$codePart: ${entry.summary}$detailPart")
            }
        }
    }

    fun clear(context: Context? = null) {
        synchronized(lock) {
            _entries.value = emptyList()
            _lastFailure.value = null
            _activeAttemptId.value = ""
        }
        if (context != null) {
            try {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .apply()
            } catch (_: Throwable) {}
        }
    }
}
