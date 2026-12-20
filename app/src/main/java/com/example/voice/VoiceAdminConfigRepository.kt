package com.example.voice

import android.content.Context
import android.util.Log
import com.example.util.FirebaseSyncManager
import com.example.util.TenantAuthManager
import com.example.voice.model.VoiceAppAdminConfig
import com.google.firebase.firestore.SetOptions
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Loads and persists per-app Admin Voice Learning Configuration (/apps/{appId}/configs/voice_learning)
 * with instant local caching. Enforces strict two-language policy and never stores API keys.
 */
class VoiceAdminConfigRepository(
    context: Context
) {
    companion object {
        private const val TAG = "VoiceAdminConfigRepo"
        private const val PREFS_NAME = "voice_admin_config_cache"
    }

    private val appContext = context.applicationContext
    private val gson = Gson()
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configsByApp = MutableStateFlow<Map<String, VoiceAppAdminConfig>>(emptyMap())
    val configsByApp: StateFlow<Map<String, VoiceAppAdminConfig>> = _configsByApp.asStateFlow()

    fun getConfigForApp(appId: String): VoiceAppAdminConfig {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val inMemory = _configsByApp.value[cleanAppId]
        if (inMemory != null) return sanitizeConfig(inMemory)

        val cachedJson = prefs.getString("cfg_$cleanAppId", null)
        if (!cachedJson.isNullOrBlank()) {
            val parsed = runCatching { gson.fromJson(cachedJson, VoiceAppAdminConfig::class.java) }.getOrNull()
            if (parsed != null) {
                val safe = sanitizeConfig(parsed)
                _configsByApp.value = _configsByApp.value + (cleanAppId to safe)
                return safe
            }
        }
        return defaultConfigForApp(cleanAppId)
    }

    suspend fun fetchConfigFromFirestore(appId: String): VoiceAppAdminConfig = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val result = runCatching {
            val snap = FirebaseSyncManager.firestore
                .collection("apps").document(cleanAppId)
                .collection("configs").document("voice_learning")
                .get()
                .await()
            if (!snap.exists()) {
                return@runCatching defaultConfigForApp(cleanAppId)
            }
            val data = snap.data.orEmpty()
            val cfg = VoiceAppAdminConfig(
                appId = cleanAppId,
                voiceEnabled = data["voiceEnabled"] as? Boolean ?: true,
                primaryLanguageCode = "en",
                secondaryLanguageCode = VoiceLanguageManager.getSecondaryLanguageForApp(cleanAppId).code,
                defaultSpeechSpeed = (data["defaultSpeechSpeed"] as? Number)?.toFloat() ?: 1.0f,
                aiTutorEnabled = data["aiTutorEnabled"] as? Boolean ?: true,
                audioLessonsEnabled = data["audioLessonsEnabled"] as? Boolean ?: true,
                voiceMcqEnabled = data["voiceMcqEnabled"] as? Boolean ?: true,
                audioCurrentAffairsEnabled = data["audioCurrentAffairsEnabled"] as? Boolean ?: true,
                smartRevisionEnabled = data["smartRevisionEnabled"] as? Boolean ?: true,
                pronunciationEnabled = data["pronunciationEnabled"] as? Boolean ?: true,
                voiceNotesEnabled = data["voiceNotesEnabled"] as? Boolean ?: true,
                r2AudioCacheEnabled = data["r2AudioCacheEnabled"] as? Boolean ?: true,
                cacheRetentionDays = (data["cacheRetentionDays"] as? Number)?.toInt() ?: 30,
                dailyAiTutorQueriesFree = (data["dailyAiTutorQueriesFree"] as? Number)?.toInt() ?: 5,
                dailyAiTutorQueriesPro = (data["dailyAiTutorQueriesPro"] as? Number)?.toInt() ?: 60,
                dailyMinutesCapFree = (data["dailyMinutesCapFree"] as? Number)?.toInt() ?: 20,
                dailyMinutesCapPro = (data["dailyMinutesCapPro"] as? Number)?.toInt() ?: 300,
                requireSubscriptionForPremiumSubjects = data["requireSubscriptionForPremiumSubjects"] as? Boolean ?: true,
                requireApprovedTranslationsOnly = data["requireApprovedTranslationsOnly"] as? Boolean ?: true,
                voiceServiceMode = (data["voiceServiceMode"] as? String)?.takeIf { it.isNotBlank() }
                    ?: "NATIVE_TTS_WITH_R2_CACHE",
                updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                updatedBy = (data["updatedBy"] as? String).orEmpty()
            )
            sanitizeConfig(cfg)
        }.onFailure { err ->
            Log.d(TAG, "Using cached/default voice config for $cleanAppId: ${err.message}")
        }.getOrElse {
            getConfigForApp(cleanAppId)
        }

        cacheLocally(result)
        result
    }

    suspend fun saveAdminConfig(config: VoiceAppAdminConfig): Result<VoiceAppAdminConfig> = withContext(Dispatchers.IO) {
        val safe = sanitizeConfig(config.copy(updatedAtMs = System.currentTimeMillis()))
        cacheLocally(safe)
        runCatching {
            val payload = hashMapOf<String, Any>(
                "appId" to safe.appId,
                "voiceEnabled" to safe.voiceEnabled,
                "primaryLanguageCode" to safe.primaryLanguageCode,
                "secondaryLanguageCode" to safe.secondaryLanguageCode,
                "defaultSpeechSpeed" to safe.defaultSpeechSpeed,
                "aiTutorEnabled" to safe.aiTutorEnabled,
                "audioLessonsEnabled" to safe.audioLessonsEnabled,
                "voiceMcqEnabled" to safe.voiceMcqEnabled,
                "audioCurrentAffairsEnabled" to safe.audioCurrentAffairsEnabled,
                "smartRevisionEnabled" to safe.smartRevisionEnabled,
                "pronunciationEnabled" to safe.pronunciationEnabled,
                "voiceNotesEnabled" to safe.voiceNotesEnabled,
                "r2AudioCacheEnabled" to safe.r2AudioCacheEnabled,
                "cacheRetentionDays" to safe.cacheRetentionDays,
                "dailyAiTutorQueriesFree" to safe.dailyAiTutorQueriesFree,
                "dailyAiTutorQueriesPro" to safe.dailyAiTutorQueriesPro,
                "dailyMinutesCapFree" to safe.dailyMinutesCapFree,
                "dailyMinutesCapPro" to safe.dailyMinutesCapPro,
                "requireSubscriptionForPremiumSubjects" to safe.requireSubscriptionForPremiumSubjects,
                "requireApprovedTranslationsOnly" to safe.requireApprovedTranslationsOnly,
                "voiceServiceMode" to safe.voiceServiceMode,
                "updatedAtMs" to safe.updatedAtMs,
                "updatedBy" to safe.updatedBy
            )
            FirebaseSyncManager.firestore
                .collection("apps").document(safe.appId)
                .collection("configs").document("voice_learning")
                .set(payload, SetOptions.merge())
                .await()
            safe
        }
    }

    private fun sanitizeConfig(raw: VoiceAppAdminConfig): VoiceAppAdminConfig {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(raw.appId)
        val secondary = VoiceLanguageManager.getSecondaryLanguageForApp(cleanAppId).code
        return raw.copy(
            appId = cleanAppId,
            primaryLanguageCode = "en",
            secondaryLanguageCode = secondary,
            defaultSpeechSpeed = raw.defaultSpeechSpeed.coerceIn(0.75f, 2.0f),
            cacheRetentionDays = raw.cacheRetentionDays.coerceIn(1, 365),
            dailyAiTutorQueriesFree = raw.dailyAiTutorQueriesFree.coerceIn(1, 50),
            dailyAiTutorQueriesPro = raw.dailyAiTutorQueriesPro.coerceIn(5, 500),
            dailyMinutesCapFree = raw.dailyMinutesCapFree.coerceIn(5, 180),
            dailyMinutesCapPro = raw.dailyMinutesCapPro.coerceIn(30, 1440)
        )
    }

    private fun cacheLocally(config: VoiceAppAdminConfig) {
        _configsByApp.value = _configsByApp.value + (config.appId to config)
        prefs.edit().putString("cfg_${config.appId}", gson.toJson(config)).apply()
    }

    fun defaultConfigForApp(appId: String): VoiceAppAdminConfig {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        return VoiceAppAdminConfig(
            appId = cleanAppId,
            primaryLanguageCode = "en",
            secondaryLanguageCode = VoiceLanguageManager.getSecondaryLanguageForApp(cleanAppId).code
        )
    }
}
