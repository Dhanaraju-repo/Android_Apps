package com.example.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.db.VoiceErrorLogEntity
import com.example.db.VoiceNoteEntity
import com.example.db.VoiceProgressEntity
import com.example.db.VoiceSessionHistoryEntity
import com.example.model.Question
import com.example.util.FirebaseSyncManager
import com.example.util.OfflineSyncManager
import com.example.util.TenantAuthManager
import com.example.voice.model.VoiceErrorLogEntry
import com.example.voice.model.VoiceLearningMode
import com.example.voice.model.VoicePersonalNote
import com.example.voice.model.VoiceRevisionItem
import com.example.voice.model.VoiceStudioProgress
import com.example.voice.model.VoiceUsageMetrics
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Handles Room + Firestore persistence for voice progress, session analytics, error logs,
 * Smart Revision queues, offline capability detection, and private local personal voice notes.
 * Strictly isolated by appId + firebaseAuthTenantId + uid.
 */
class VoiceProgressRepository(
    context: Context
) {
    companion object {
        private const val TAG = "VoiceProgressRepository"
        private const val PREFS_VOICE_STUDIO = "voice_studio_settings_v1"
    }

    private val appContext = context.applicationContext
    private val database = AppDatabase.getDatabase(appContext)
    private val dao = database.voiceLearningDao()

    fun isDeviceOnline(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(true)
    }

    fun isContentOfflineAvailable(
        appId: String,
        subjectId: String,
        unitId: String = "",
        topicId: String = ""
    ): Boolean {
        if (subjectId.isBlank()) return false
        return OfflineSyncManager.isSubjectDownloaded(subjectId) ||
            (unitId.isNotBlank() && OfflineSyncManager.isUnitDownloaded(subjectId, unitId)) ||
            (topicId.isNotBlank() && OfflineSyncManager.isTopicDownloaded(subjectId, unitId, topicId)) ||
            SampleData.questionsState.any { q ->
                (q.appId == appId || q.appId == "ALL") && q.subjectId == subjectId
            }
    }

    fun observeProgressForCurrentUser(appId: String, userId: String): Flow<List<VoiceProgressEntity>> {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        return dao.getProgressForUserFlow(cleanAppId, userId)
    }

    fun observeNotesForCurrentUser(appId: String, userId: String): Flow<List<VoicePersonalNote>> {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        return dao.getNotesForUserFlow(cleanAppId, userId).map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeSessionHistory(appId: String, userId: String): Flow<List<VoiceSessionHistoryEntity>> {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        return dao.getSessionHistoryFlow(cleanAppId, userId)
    }

    fun observeErrorLogs(appId: String): Flow<List<VoiceErrorLogEntry>> {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        return dao.getErrorLogsForAppFlow(cleanAppId).map { list ->
            list.map {
                VoiceErrorLogEntry(
                    id = it.id,
                    appId = it.appId,
                    userId = it.userId,
                    module = it.module,
                    errorType = it.errorType,
                    errorMessage = it.errorMessage,
                    languageCode = it.languageCode,
                    isOffline = it.isOffline,
                    timestampMs = it.timestampMs
                )
            }
        }
    }

    suspend fun getLatestResumeProgress(appId: String, userId: String): VoiceProgressEntity? = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        dao.getLatestProgress(cleanAppId, userId)
    }

    suspend fun getProgressForContent(
        appId: String,
        userId: String,
        contentType: String,
        contentId: String
    ): VoiceProgressEntity? = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val key = buildProgressKey(cleanAppId, userId, contentType, contentId)
        dao.getProgressByKey(key)
    }

    suspend fun savePlaybackProgress(
        appId: String,
        userId: String,
        tenantId: String,
        contentType: String,
        contentId: String,
        subjectId: String,
        unitId: String,
        topicId: String,
        title: String,
        itemIndex: Int,
        chunkIndex: Int,
        totalItems: Int,
        speechSpeed: Float,
        languageCode: String,
        listeningSecondsDelta: Int,
        isCompleted: Boolean
    ) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val key = buildProgressKey(cleanAppId, userId, contentType, contentId)
        val existing = dao.getProgressByKey(key)
        val entity = VoiceProgressEntity(
            progressKey = key,
            appId = cleanAppId,
            userId = userId,
            tenantId = tenantId,
            contentType = contentType,
            contentId = contentId,
            subjectId = subjectId,
            unitId = unitId,
            topicId = topicId,
            title = title,
            lastItemIndex = itemIndex,
            lastChunkIndex = chunkIndex,
            totalItems = totalItems,
            speechSpeed = speechSpeed,
            languageCode = languageCode,
            listeningSeconds = (existing?.listeningSeconds ?: 0) + listeningSecondsDelta.coerceAtLeast(0),
            isCompleted = isCompleted,
            pendingCloudSync = true,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertProgress(entity)
        if (isDeviceOnline()) {
            syncProgressRecordToFirestore(entity)
        }
    }

    suspend fun recordSessionStats(
        sessionId: String,
        appId: String,
        userId: String,
        tenantId: String,
        moduleId: String,
        languageCode: String,
        itemsCompleted: Int,
        correctVoiceAnswers: Int,
        aiQueriesAsked: Int,
        durationSeconds: Int
    ) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val entity = VoiceSessionHistoryEntity(
            id = sessionId,
            appId = cleanAppId,
            userId = userId,
            tenantId = tenantId,
            moduleId = moduleId,
            languageCode = languageCode,
            itemsCompleted = itemsCompleted,
            correctVoiceAnswers = correctVoiceAnswers,
            aiQueriesAsked = aiQueriesAsked,
            durationSeconds = durationSeconds,
            pendingCloudSync = true,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertSessionHistory(entity)
        if (isDeviceOnline()) {
            syncSessionToFirestore(entity)
        }
    }

    suspend fun logVoiceError(entry: VoiceErrorLogEntry) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(entry.appId)
        val entity = VoiceErrorLogEntity(
            id = entry.id,
            appId = cleanAppId,
            userId = entry.userId,
            module = entry.module,
            errorType = entry.errorType,
            errorMessage = entry.errorMessage,
            languageCode = entry.languageCode,
            isOffline = entry.isOffline,
            pendingCloudSync = true,
            timestampMs = entry.timestampMs
        )
        dao.insertErrorLog(entity)
        if (isDeviceOnline() && entry.userId.isNotBlank()) {
            syncErrorLogToFirestore(entity)
        }
    }

    suspend fun syncPendingVoiceData(appId: String, userId: String) = withContext(Dispatchers.IO) {
        if (!isDeviceOnline() || userId.isBlank() || userId == "guest") return@withContext
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)

        dao.getPendingProgressSync(cleanAppId, userId).forEach { entity ->
            syncProgressRecordToFirestore(entity)
        }
        dao.getPendingSessionsSync(cleanAppId, userId).forEach { session ->
            syncSessionToFirestore(session)
        }
        dao.getPendingErrorLogs().filter { it.appId == cleanAppId && it.userId == userId }.forEach { err ->
            syncErrorLogToFirestore(err)
        }
    }

    /**
     * Builds the personalized Smart Audio Revision queue from:
     * 1. Bookmarked MCQs (Room BookmarkDao + SampleData.bookmarksState)
     * 2. Previously incorrect MCQs from Mock Tests / Practice sets (TestResultDao + SampleData.testResultsState)
     * Enforcing current app access entitlement rules (first subject free or Pro).
     */
    suspend fun buildSmartRevisionQueue(appId: String): List<VoiceRevisionItem> = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val rawAppId = SampleData.currentActiveAppId.value
        val resultMap = LinkedHashMap<String, VoiceRevisionItem>()

        val allQuestionsById = SampleData.questionsState
            .filter {
                it.appId == "ALL" ||
                    TenantAuthManager.normalizeInternalAppId(it.appId) == cleanAppId
            }
            .associateBy { it.id }

        // 1. Bookmarked questions from Room BookmarkDao
        val bookmarkEntities = runCatching {
            val primary = database.bookmarkDao().getAllBookmarks(cleanAppId).first()
            if (primary.isNotEmpty() || rawAppId == cleanAppId) primary
            else database.bookmarkDao().getAllBookmarks(rawAppId).first()
        }.getOrDefault(emptyList())

        bookmarkEntities
            .filter { bm -> SampleData.hasAccessToSubject(bm.subjectId, cleanAppId) }
            .forEach { bm ->
                val resolvedQuestion = allQuestionsById[bm.id] ?: Question(
                    id = bm.id,
                    appId = cleanAppId,
                    subjectId = bm.subjectId,
                    unitId = bm.unitId,
                    topicId = bm.topicId,
                    subtopic = bm.subtopic,
                    questionText = bm.questionText,
                    options = mapOf(
                        "A" to bm.optionA,
                        "B" to bm.optionB,
                        "C" to bm.optionC,
                        "D" to bm.optionD
                    ),
                    correctOption = bm.correctOption,
                    explanation = bm.explanation
                )
                resultMap[bm.id] = VoiceRevisionItem(
                    question = resolvedQuestion,
                    sourceReason = "Bookmarked",
                    attemptCount = 1,
                    lastMissedAtMs = bm.bookmarkedAt
                )
            }

        // 2. Previously incorrect questions from TestResultEntity (Room)
        val dbResults = runCatching {
            val primary = database.testResultDao().getAllResultsDirect(cleanAppId)
            if (primary.isNotEmpty() || rawAppId == cleanAppId) primary
            else database.testResultDao().getAllResultsDirect(rawAppId)
        }.getOrDefault(emptyList())
        for (res in dbResults) {
            res.userAnswers.forEach { (qId, chosenOpt) ->
                val q: Question? = allQuestionsById[qId]
                if (q != null &&
                    !chosenOpt.equals(q.correctOption, ignoreCase = true) &&
                    SampleData.hasAccessToSubject(q.subjectId, cleanAppId)
                ) {
                    val existing = resultMap[q.id]
                    if (existing != null) {
                        resultMap[q.id] = existing.copy(
                            sourceReason = "Bookmarked & Incorrect",
                            attemptCount = existing.attemptCount + 1,
                            lastMissedAtMs = maxOf(existing.lastMissedAtMs, res.timestamp)
                        )
                    } else {
                        resultMap[q.id] = VoiceRevisionItem(
                            question = q,
                            sourceReason = "Incorrect Answer",
                            attemptCount = 1,
                            lastMissedAtMs = res.timestamp
                        )
                    }
                }
            }
        }

        // 3. Fallback: previously incorrect from in-memory GeneratedMockTests
        SampleData.generatedMockTestsState
            .filter { TenantAuthManager.normalizeInternalAppId(it.appId) == cleanAppId }
            .forEach { mockTest ->
                mockTest.userAnswers.forEach { (qId, chosenOpt) ->
                    val q = allQuestionsById[qId] ?: mockTest.questions.firstOrNull { it.id == qId }
                    if (q != null &&
                        !chosenOpt.equals(q.correctOption, ignoreCase = true) &&
                        !resultMap.containsKey(q.id) &&
                        SampleData.hasAccessToSubject(q.subjectId, cleanAppId)
                    ) {
                        resultMap[q.id] = VoiceRevisionItem(
                            question = q,
                            sourceReason = "Incorrect Answer",
                            attemptCount = 1,
                            lastMissedAtMs = mockTest.createdAt
                        )
                    }
                }
            }

        resultMap.values.sortedByDescending { it.lastMissedAtMs }
    }

    fun getVoiceNotesDirectory(appId: String, userId: String): File {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val safeUser = userId.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "guest" }
        val dir = File(appContext.filesDir, "voice_notes/$cleanAppId/$safeUser")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun savePersonalVoiceNote(note: VoicePersonalNote) = withContext(Dispatchers.IO) {
        dao.insertNote(note.toEntity())
    }

    suspend fun deletePersonalVoiceNote(note: VoicePersonalNote) = withContext(Dispatchers.IO) {
        dao.deleteNoteById(note.id, note.appId, note.userId)
        runCatching {
            val f = File(note.localAudioFilePath)
            if (f.exists()) f.delete()
        }
    }

    suspend fun getLocalUsageMetrics(appId: String, userId: String): VoiceUsageMetrics = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val sessions = dao.getPendingSessionsSync(cleanAppId, userId)
        // Also count synced sessions by collecting flow snapshot via direct helper
        val allErrors = dao.getPendingErrorLogs().count { it.appId == cleanAppId }
        val totalSecs = sessions.sumOf { it.durationSeconds }
        VoiceUsageMetrics(
            appId = cleanAppId,
            totalListeningMinutes = totalSecs / 60,
            totalSessionsCount = sessions.size,
            totalVoiceMcqsAnswered = sessions.sumOf { it.correctVoiceAnswers },
            totalAiTutorQueries = sessions.sumOf { it.aiQueriesAsked },
            totalRevisionSessions = sessions.count { it.moduleId == "smart_audio_revision" },
            totalRecognitionErrors = allErrors,
            lastSyncedAtMs = System.currentTimeMillis()
        )
    }

    private suspend fun syncProgressRecordToFirestore(entity: VoiceProgressEntity) {
        if (entity.userId.isBlank() || entity.userId == "guest") return
        val identity = TenantAuthManager.currentAccountIdentity(entity.appId, appContext)
        if (identity == null || identity.uid != entity.userId) return
        runCatching {
            val docRef = FirebaseSyncManager.firestore
                .collection("apps").document(entity.appId)
                .collection("users").document(entity.userId)
                .collection("voice_learning").document("progress_${entity.progressKey}")
            val payload = hashMapOf<String, Any>(
                "appId" to entity.appId,
                "userId" to entity.userId,
                "tenantId" to entity.tenantId,
                "contentType" to entity.contentType,
                "contentId" to entity.contentId,
                "subjectId" to entity.subjectId,
                "unitId" to entity.unitId,
                "topicId" to entity.topicId,
                "title" to entity.title,
                "lastItemIndex" to entity.lastItemIndex,
                "lastChunkIndex" to entity.lastChunkIndex,
                "totalItems" to entity.totalItems,
                "speechSpeed" to entity.speechSpeed,
                "languageCode" to entity.languageCode,
                "listeningSeconds" to entity.listeningSeconds,
                "isCompleted" to entity.isCompleted,
                "updatedAtMs" to entity.updatedAtMs
            )
            docRef.set(payload, SetOptions.merge()).await()
            dao.markProgressSynced(entity.progressKey)
        }.onFailure { err ->
            Log.d(TAG, "Deferred voice progress sync: ${err.message}")
        }
    }

    private suspend fun syncSessionToFirestore(session: VoiceSessionHistoryEntity) {
        if (session.userId.isBlank() || session.userId == "guest") return
        val identity = TenantAuthManager.currentAccountIdentity(session.appId, appContext)
        if (identity == null || identity.uid != session.userId) return
        runCatching {
            val docRef = FirebaseSyncManager.firestore
                .collection("apps").document(session.appId)
                .collection("users").document(session.userId)
                .collection("voice_learning").document("session_${session.id}")
            val payload = hashMapOf<String, Any>(
                "appId" to session.appId,
                "userId" to session.userId,
                "tenantId" to session.tenantId,
                "moduleId" to session.moduleId,
                "languageCode" to session.languageCode,
                "itemsCompleted" to session.itemsCompleted,
                "correctVoiceAnswers" to session.correctVoiceAnswers,
                "aiQueriesAsked" to session.aiQueriesAsked,
                "durationSeconds" to session.durationSeconds,
                "updatedAtMs" to session.updatedAtMs
            )
            docRef.set(payload, SetOptions.merge()).await()
            dao.markSessionSynced(session.id)
        }.onFailure { err ->
            Log.d(TAG, "Deferred voice session sync: ${err.message}")
        }
    }

    private suspend fun syncErrorLogToFirestore(entry: VoiceErrorLogEntity) {
        val identity = TenantAuthManager.currentAccountIdentity(entry.appId, appContext)
        if (identity == null || identity.uid != entry.userId) return
        runCatching {
            val docRef = FirebaseSyncManager.firestore
                .collection("apps").document(entry.appId)
                .collection("voice_logs").document(entry.id)
            val payload = hashMapOf<String, Any>(
                "id" to entry.id,
                "appId" to entry.appId,
                "userId" to entry.userId,
                "tenantId" to identity.firebaseAuthTenantId,
                "module" to entry.module,
                "errorType" to entry.errorType,
                "errorMessage" to entry.errorMessage,
                "languageCode" to entry.languageCode,
                "isOffline" to entry.isOffline,
                "timestampMs" to entry.timestampMs
            )
            docRef.set(payload, SetOptions.merge()).await()
            dao.markErrorLogSynced(entry.id)
        }.onFailure { err ->
            Log.d(TAG, "Deferred voice error log sync: ${err.message}")
        }
    }

    private fun buildProgressKey(appId: String, userId: String, contentType: String, contentId: String): String {
        return "${appId}_${userId}_${contentType}_${contentId}".ifBlank { UUID.randomUUID().toString() }
    }

    private fun VoiceNoteEntity.toDomain() = VoicePersonalNote(
        id = id,
        appId = appId,
        userId = userId,
        tenantId = tenantId,
        subjectId = subjectId,
        unitId = unitId,
        topicId = topicId,
        questionId = questionId,
        title = title,
        transcript = transcript,
        localAudioFilePath = localAudioFilePath,
        durationMs = durationMs,
        languageCode = languageCode,
        createdAtMs = createdAtMs
    )

    // ========================================================================================
    // VOICE STUDIO PERSISTENCE (SharedPreferences + Firestore)
    // ========================================================================================

    suspend fun saveVoiceStudioSettings(
        appId: String,
        userId: String,
        tenantId: String,
        settings: com.example.voice.model.VoiceStudioSettings
    ) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val prefs = appContext.getSharedPreferences(PREFS_VOICE_STUDIO, android.content.Context.MODE_PRIVATE)
        val key = "${cleanAppId}_${userId.ifBlank { "guest" }}"
        prefs.edit()
            .putString("${key}|settings", com.google.gson.Gson().toJson(settings))
            .putLong("${key}|updated_at", System.currentTimeMillis())
            .apply()
        if (isDeviceOnline() && userId.isNotBlank() && userId != "guest") {
            runCatching {
                com.example.util.FirebaseSyncManager.firestore
                    .collection("apps").document(cleanAppId)
                    .collection("users").document(userId)
                    .collection("voice_learning").document("studio_settings")
                    .set(mapOf(
                        "appId" to cleanAppId,
                        "userId" to userId,
                        "tenantId" to tenantId,
                        "languageCode" to settings.languageCode,
                        "voiceName" to settings.voiceName,
                        "voiceGender" to settings.voiceGender,
                        "speechSpeed" to settings.speechSpeed,
                        "speechPitch" to settings.speechPitch,
                        "volume" to settings.volume,
                        "highlightType" to settings.highlightType.id,
                        "highlightColorHex" to settings.highlightColorHex,
                        "highlightTextColorHex" to settings.highlightTextColorHex,
                        "wordHighlightEnabled" to settings.wordHighlightEnabled,
                        "questionHighlightColorHex" to settings.questionHighlightColorHex,
                        "optionHighlightColorHex" to settings.optionHighlightColorHex,
                        "explanationHighlightColorHex" to settings.explanationHighlightColorHex,
                        "highlightAnimation" to settings.highlightAnimation.name,
                        "successAnimationEnabled" to settings.successAnimationEnabled,
                        "autoAdvanceDelayMs" to settings.autoAdvanceDelayMs,
                        "learningMode" to settings.learningMode.id,
                        "updatedAtMs" to System.currentTimeMillis()
                    ), com.google.firebase.firestore.SetOptions.merge()).await()
            }.onFailure { err ->
                Log.d(TAG, "Deferred studio settings sync: ${err.message}")
            }
        }
    }

    suspend fun getVoiceStudioSettings(appId: String, userId: String): com.example.voice.model.VoiceStudioSettings? = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val prefs = appContext.getSharedPreferences(PREFS_VOICE_STUDIO, android.content.Context.MODE_PRIVATE)
        val key = "${cleanAppId}_${userId.ifBlank { "guest" }}"
        val json = prefs.getString("${key}|settings", null)
        if (json.isNullOrBlank()) return@withContext null
        try {
            val gson = com.google.gson.Gson()
            val settings = gson.fromJson(json, com.example.voice.model.VoiceStudioSettings::class.java)
            val jsonObject = gson.fromJson(json, com.google.gson.JsonObject::class.java)
            settings.copy(
                wordHighlightEnabled = jsonObject.takeIf { it.has("wordHighlightEnabled") }
                    ?.get("wordHighlightEnabled")?.asBoolean
                    ?: true,
                questionHighlightColorHex = jsonObject.takeIf { it.has("questionHighlightColorHex") }
                    ?.get("questionHighlightColorHex")?.asLong
                    ?: settings.highlightColorHex,
                optionHighlightColorHex = jsonObject.takeIf { it.has("optionHighlightColorHex") }
                    ?.get("optionHighlightColorHex")?.asLong
                    ?: settings.highlightColorHex,
                explanationHighlightColorHex = jsonObject.takeIf { it.has("explanationHighlightColorHex") }
                    ?.get("explanationHighlightColorHex")?.asLong
                    ?: settings.highlightColorHex
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveVoiceStudioProgress(
        appId: String,
        userId: String,
        tenantId: String,
        subjectId: String,
        topicId: String,
        questionIndex: Int,
        learningMode: com.example.voice.model.VoiceLearningMode,
        languageCode: String,
        speechSpeed: Float,
        speechPitch: Float,
        playbackChunkIndex: Int = 0,
        playbackWordIndex: Int = 0,
        isCompleted: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val prefs = appContext.getSharedPreferences(PREFS_VOICE_STUDIO, android.content.Context.MODE_PRIVATE)
        val key = "${cleanAppId}_${userId.ifBlank { "guest" }}"
        prefs.edit()
            .putString("${key}|progress_subject", subjectId)
            .putString("${key}|progress_topic", topicId)
            .putInt("${key}|progress_index", questionIndex)
            .putString("${key}|progress_mode", learningMode.id)
            .putString("${key}|progress_lang", languageCode)
            .putFloat("${key}|progress_speed", speechSpeed)
            .putFloat("${key}|progress_pitch", speechPitch)
            .putInt("${key}|progress_chunk", playbackChunkIndex.coerceAtLeast(0))
            .putInt("${key}|progress_word", playbackWordIndex.coerceAtLeast(0))
            .putBoolean("${key}|progress_completed", isCompleted)
            .putLong("${key}|progress_updated", System.currentTimeMillis())
            .apply()
    }

    suspend fun getVoiceStudioProgress(appId: String, userId: String): VoiceStudioProgress? =
        withContext(Dispatchers.IO) {
            val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val prefs = appContext.getSharedPreferences(PREFS_VOICE_STUDIO, android.content.Context.MODE_PRIVATE)
            val key = "${cleanAppId}_${userId.ifBlank { "guest" }}"
            val subjectId = prefs.getString("${key}|progress_subject", null)
                ?.takeIf { it.isNotBlank() }
                ?: return@withContext null
            val modeId = prefs.getString("${key}|progress_mode", VoiceLearningMode.CONTINUOUS.id)
            VoiceStudioProgress(
                appId = cleanAppId,
                subjectId = subjectId,
                topicId = prefs.getString("${key}|progress_topic", "").orEmpty(),
                questionIndex = prefs.getInt("${key}|progress_index", 0).coerceAtLeast(0),
                learningMode = VoiceLearningMode.values().firstOrNull { it.id == modeId }
                    ?: VoiceLearningMode.CONTINUOUS,
                languageCode = prefs.getString("${key}|progress_lang", "en").orEmpty(),
                speechSpeed = prefs.getFloat("${key}|progress_speed", 1.0f),
                speechPitch = prefs.getFloat("${key}|progress_pitch", 1.0f),
                playbackChunkIndex = prefs.getInt("${key}|progress_chunk", 0).coerceAtLeast(0),
                playbackWordIndex = prefs.getInt("${key}|progress_word", 0).coerceAtLeast(0),
                isCompleted = prefs.getBoolean("${key}|progress_completed", false),
                updatedAtMs = prefs.getLong("${key}|progress_updated", 0L)
            )
        }

    suspend fun clearVoiceStudioProgress(appId: String, userId: String) = withContext(Dispatchers.IO) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val prefs = appContext.getSharedPreferences(PREFS_VOICE_STUDIO, android.content.Context.MODE_PRIVATE)
        val key = "${cleanAppId}_${userId.ifBlank { "guest" }}"
        prefs.edit()
            .remove("${key}|progress_subject")
            .remove("${key}|progress_topic")
            .remove("${key}|progress_index")
            .remove("${key}|progress_mode")
            .remove("${key}|progress_lang")
            .remove("${key}|progress_speed")
            .remove("${key}|progress_pitch")
            .remove("${key}|progress_chunk")
            .remove("${key}|progress_word")
            .remove("${key}|progress_completed")
            .remove("${key}|progress_updated")
            .apply()
    }

    private fun VoicePersonalNote.toEntity() = VoiceNoteEntity(
        id = id,
        appId = appId,
        userId = userId,
        tenantId = tenantId,
        subjectId = subjectId,
        unitId = unitId,
        topicId = topicId,
        questionId = questionId,
        title = title,
        transcript = transcript,
        localAudioFilePath = localAudioFilePath,
        durationMs = durationMs,
        languageCode = languageCode,
        createdAtMs = createdAtMs
    )
}
