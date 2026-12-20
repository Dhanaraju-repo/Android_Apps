package com.example.util

import android.content.Context
import androidx.room.withTransaction
import com.example.db.AppDatabase
import com.example.model.TenantAccountIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest

object TenantLocalDataIsolation {
    private const val PREFS_NAME = "tenant_local_data_scope"
    private const val KEY_ACCOUNT_SCOPE = "account_scope"
    private val mutex = Mutex()

    fun isCurrentScope(
        context: Context,
        appId: String,
        identity: TenantAccountIdentity?
    ): Boolean {
        val expectedScope = scopeKey(appId, identity)
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACCOUNT_SCOPE, null) == expectedScope
    }

    suspend fun prepareForIdentity(
        context: Context,
        appId: String,
        identity: TenantAccountIdentity?,
        forceClear: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val nextScope = scopeKey(appId, identity)
        mutex.withLock {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val previousScope = prefs.getString(KEY_ACCOUNT_SCOPE, null)
            if (!forceClear && previousScope == nextScope) return@withLock

            val database = AppDatabase.getDatabase(appContext)
            clearUserScopedData(database)
            PracticeSessionManager.clearInMemoryCaches()
            UserPersonalSettingsManager.clearInMemoryCaches()
            UserPreferencesManager.resetForTenantSwitch(appContext)
            GamificationManager.resetForTenantSwitch()
            NavigationStateSaver.clearLastScreen(appContext)
            com.example.repository.LeaderboardRepository.resetInstanceStateIfInitialized()

            if (!prefs.edit().putString(KEY_ACCOUNT_SCOPE, nextScope).commit()) {
                throw IllegalStateException("Unable to persist the local account data scope.")
            }
        }
    }

    internal suspend fun clearUserScopedData(database: AppDatabase) {
        database.withTransaction {
            database.bookmarkDao().clearAll()
            database.userProgressDao().clearAll()
            database.testResultDao().clearAll()
            database.userStreakDao().clearAll()
            database.generatedMockTestDao().clearAll()
            database.mockTestConfigDao().clearAll()
            database.leaderboardDao().clearAll()
            database.xpTransactionDao().clearAll()
            database.userAchievementDao().clearAll()
            database.leaderboardHistoryDao().clearAll()
            database.voiceLearningDao().clearAllProgress()
            database.voiceLearningDao().clearAllNotes()
            database.voiceLearningDao().clearAllSessions()
        }
    }

    private fun scopeKey(appId: String, identity: TenantAccountIdentity?): String {
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        if (identity != null && identity.appId != normalizedAppId) {
            throw IllegalArgumentException("Account identity does not match the active app.")
        }
        val identityValue = identity?.let {
            "${it.firebaseProjectId}|${it.firebaseAuthTenantId}|${it.appId}|${it.uid}"
        } ?: "guest|$normalizedAppId"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(identityValue.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "$normalizedAppId:$digest"
    }
}
