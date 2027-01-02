package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

data class PracticeSession(
    val sessionId: String,
    val startTimestamp: Long,
    val elapsedTime: Long, // cumulative seconds
    val questionIdsOrder: List<String>,
    val currentQuestionIndex: Int,
    val userAnswers: Map<String, String>,
    val markedForReviewIds: Set<String>,
    val completedTimestamp: Long = 0L,
    val isCompleted: Boolean = false,
    val appId: String = "",
    val practiceType: String = "",
    val firebaseProjectId: String = "",
    val firebaseAuthTenantId: String = "",
    val userId: String = ""
)

data class PracticeSessionProgress(
    val status: String, // Completed, In Progress, Not Started
    val attemptedCount: Int,
    val totalQuestions: Int,
    val progressFraction: Float
)

object PracticeSessionManager {
    private const val TAG = "PracticeSessionManager"
    private const val PREFS_NAME = "practice_sessions_prefs"
    private const val KEY_SESSIONS_PREFIX = "session_"
    private val gson = Gson()
    private val sessionCache = java.util.concurrent.ConcurrentHashMap<String, PracticeSession>()
    private val missingSessionIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val pendingSessionLoads =
        java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<PracticeSession?>>()
    private val sessionLoadGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private val ioScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
    )

    private data class PracticeScope(
        val appId: String,
        val firebaseProjectId: String,
        val firebaseAuthTenantId: String,
        val userId: String
    ) {
        val prefix: String
            get() = "$KEY_SESSIONS_PREFIX${firebaseProjectId}|${firebaseAuthTenantId}|${appId}|${userId}|"

        fun key(sessionId: String): String = "$prefix$sessionId"
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun resolveScope(
        context: Context,
        rawAppId: String,
        uidOverride: String? = null
    ): PracticeScope {
        val appCtx = context.applicationContext ?: context
        val binding = TenantAuthManager.resolveActiveTenantBinding(
            appIdOverride = rawAppId.takeIf { it.isNotBlank() },
            context = appCtx
        )
        val projectId = binding.firebaseProjectId.ifBlank { "unassigned-project" }
        val tenantId = binding.firebaseAuthTenantId.ifBlank { "unassigned-tenant" }
        val userId = TenantAuthManager.resolveScopedUserId(
            appIdOverride = binding.internalAppTenantId,
            context = appCtx,
            uidOverride = uidOverride
        )
        return PracticeScope(
            appId = binding.internalAppTenantId,
            firebaseProjectId = projectId,
            firebaseAuthTenantId = tenantId,
            userId = userId
        )
    }

    private fun PracticeSession.matchesScope(scope: PracticeScope): Boolean {
        val normalizedSessionApp = TenantAuthManager.normalizeInternalAppId(appId)
        val projectMatches = firebaseProjectId.isBlank() || firebaseProjectId == scope.firebaseProjectId
        val tenantMatches = firebaseAuthTenantId.isBlank() || firebaseAuthTenantId == scope.firebaseAuthTenantId
        val userMatches = userId.isBlank() || userId == scope.userId
        return normalizedSessionApp == scope.appId && projectMatches && tenantMatches && userMatches
    }

    fun clearInMemoryCaches() {
        sessionLoadGeneration.incrementAndGet()
        pendingSessionLoads.values.forEach { it.cancel() }
        pendingSessionLoads.clear()
        sessionCache.clear()
        missingSessionIds.clear()
    }

    fun saveSession(context: Context, session: PracticeSession) {
        val scope = resolveScope(
            context = context,
            rawAppId = session.appId,
            uidOverride = session.userId.takeIf { it.isNotBlank() }
        )
        val scopedSession = session.copy(
            appId = scope.appId,
            firebaseProjectId = scope.firebaseProjectId,
            firebaseAuthTenantId = scope.firebaseAuthTenantId,
            userId = scope.userId
        )
        val key = scope.key(scopedSession.sessionId)
        sessionCache[key] = scopedSession
        missingSessionIds.remove(key)
        val appCtx = context.applicationContext ?: context
        ioScope.launch {
            try {
                val prefs = getPrefs(appCtx)
                val json = gson.toJson(scopedSession)
                prefs.edit().putString(key, json).apply()
            } catch (_: Exception) {}
        }
    }

    fun clearSessionsForApp(context: Context, appId: String, practiceType: String? = null) {
        require(appId.isNotBlank()) { "An app ID is required to clear practice sessions." }
        val scope = resolveScope(context = context, rawAppId = appId)
        val appKeyPrefix = scope.prefix
        val prefs = getPrefs(context)
        val persistedKeys = prefs.all.mapNotNull { (key, value) ->
            if (!key.startsWith(appKeyPrefix) || value !is String) return@mapNotNull null
            val session = runCatching { gson.fromJson(value, PracticeSession::class.java) }.getOrNull()
            key.takeIf {
                session != null &&
                    session.matchesScope(scope) &&
                    (practiceType == null || session.practiceType == practiceType)
            }
        }
        val cachedKeys = sessionCache.entries.mapNotNull { (key, session) ->
            key.takeIf {
                key.startsWith(appKeyPrefix) &&
                    session.matchesScope(scope) &&
                    (practiceType == null || session.practiceType == practiceType)
            }
        }
        val keysToRemove = (persistedKeys + cachedKeys).distinct()
        if (keysToRemove.isEmpty()) return

        keysToRemove.forEach { key ->
            sessionCache.remove(key)
            missingSessionIds.remove(key)
            pendingSessionLoads.remove(key)?.cancel()
        }
        prefs.edit().also { editor ->
            keysToRemove.forEach(editor::remove)
        }.apply()
    }

    fun clearAllSessions(context: Context) {
        clearInMemoryCaches()
        val appCtx = context.applicationContext ?: context
        ioScope.launch {
            try {
                getPrefs(appCtx).edit().clear().apply()
            } catch (_: Exception) {}
        }
    }

    fun getSession(context: Context, sessionId: String, appId: String = ""): PracticeSession? {
        val scope = resolveScope(context = context, rawAppId = appId)
        val key = scope.key(sessionId)
        sessionCache[key]?.let { return it }
        if (missingSessionIds.contains(key)) return null

        val prefs = getPrefs(context)
        val json = prefs.getString(key, null)
        if (json == null) {
            missingSessionIds.add(key)
            return null
        }
        return try {
            val parsed = gson.fromJson(json, PracticeSession::class.java)
            if (parsed != null && parsed.matchesScope(scope)) {
                sessionCache[key] = parsed
                parsed
            } else {
                missingSessionIds.add(key)
                null
            }
        } catch (e: Exception) {
            missingSessionIds.add(key)
            null
        }
    }

    suspend fun getSessionAsync(context: Context, sessionId: String, appId: String = ""): PracticeSession? {
        val scope = resolveScope(context = context, rawAppId = appId)
        val key = scope.key(sessionId)
        sessionCache[key]?.let { return it }
        if (missingSessionIds.contains(key)) return null

        val appContext = context.applicationContext ?: context
        val generation = sessionLoadGeneration.get()
        val load = pendingSessionLoads.computeIfAbsent(key) { id ->
            ioScope.async {
                val json = try {
                    getPrefs(appContext).getString(id, null)
                } catch (e: Exception) {
                    android.util.Log.e(TAG, "Failed to read practice session $id", e)
                    return@async null
                }

                if (generation != sessionLoadGeneration.get()) return@async null
                if (json == null) {
                    if (sessionCache[id] == null) missingSessionIds.add(id)
                    return@async null
                }

                val parsed = try {
                    gson.fromJson(json, PracticeSession::class.java)
                } catch (e: Exception) {
                    android.util.Log.e(TAG, "Failed to parse practice session $id", e)
                    missingSessionIds.add(id)
                    return@async null
                }
                if (parsed == null || !parsed.matchesScope(scope)) {
                    missingSessionIds.add(id)
                    return@async null
                }
                if (generation != sessionLoadGeneration.get()) return@async null

                val existing = sessionCache.putIfAbsent(id, parsed)
                missingSessionIds.remove(id)
                sessionCache[id] ?: existing ?: parsed
            }
        }

        load.invokeOnCompletion { pendingSessionLoads.remove(key, load) }
        return load.await()
    }

    fun deleteSession(context: Context, sessionId: String, appId: String = "") {
        val scope = resolveScope(context = context, rawAppId = appId)
        val key = scope.key(sessionId)
        sessionCache.remove(key)
        missingSessionIds.add(key)
        val prefs = getPrefs(context)
        prefs.edit().remove(key).apply()
    }

    fun getSessionStatus(context: Context, sessionId: String, hasDbCompleted: Boolean, appId: String = ""): String {
        return when (getSessionProgress(context, sessionId, 0, hasDbCompleted, appId).status) {
            "Completed" -> "Completed"
            "In Progress" -> "Attempting"
            else -> "Not Attempted"
        }
    }

    fun getSessionProgress(
        context: Context,
        sessionId: String,
        totalQuestions: Int,
        hasDbCompleted: Boolean = false,
        appId: String = ""
    ): PracticeSessionProgress {
        val session = getSession(context, sessionId, appId)
        val safeTotal = totalQuestions.coerceAtLeast(0)
        val attempted = (session?.userAnswers?.size ?: 0).coerceAtMost(if (safeTotal > 0) safeTotal else Int.MAX_VALUE)
        val isCompleted = hasDbCompleted || (session?.isCompleted == true)
        val hasProgress = attempted > 0 || (session?.elapsedTime ?: 0L) > 0L || (session?.currentQuestionIndex ?: 0) > 0
        val status = when {
            isCompleted -> "Completed"
            hasProgress -> "In Progress"
            else -> "Not Started"
        }
        val fraction = when {
            isCompleted && safeTotal > 0 -> 1f
            safeTotal > 0 -> (attempted.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
        val normalizedAttempted = if (isCompleted && safeTotal > 0 && attempted < safeTotal) safeTotal else attempted
        return PracticeSessionProgress(
            status = status,
            attemptedCount = normalizedAttempted,
            totalQuestions = safeTotal,
            progressFraction = fraction
        )
    }
}
