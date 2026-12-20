package com.example.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "voice_playback_progress",
    indices = [Index(value = ["appId", "userId"]), Index(value = ["contentId"])]
)
data class VoiceProgressEntity(
    @PrimaryKey val progressKey: String, // "${appId}_${userId}_${contentType}_${contentId}"
    val appId: String,
    val userId: String,
    val tenantId: String,
    val contentType: String, // "LESSON", "CA_ARTICLE", "MCQ_SET", "REVISION"
    val contentId: String,
    val subjectId: String = "",
    val unitId: String = "",
    val topicId: String = "",
    val title: String = "",
    val lastItemIndex: Int = 0,
    val lastChunkIndex: Int = 0,
    val totalItems: Int = 0,
    val speechSpeed: Float = 1.0f,
    val languageCode: String = "en",
    val listeningSeconds: Int = 0,
    val isCompleted: Boolean = false,
    val pendingCloudSync: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "voice_personal_notes",
    indices = [Index(value = ["appId", "userId"]), Index(value = ["questionId"])]
)
data class VoiceNoteEntity(
    @PrimaryKey val id: String,
    val appId: String,
    val userId: String,
    val tenantId: String,
    val subjectId: String = "",
    val unitId: String = "",
    val topicId: String = "",
    val questionId: String = "",
    val title: String,
    val transcript: String = "",
    val localAudioFilePath: String,
    val durationMs: Long = 0L,
    val languageCode: String = "en",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "voice_session_history",
    indices = [Index(value = ["appId", "userId"])]
)
data class VoiceSessionHistoryEntity(
    @PrimaryKey val id: String,
    val appId: String,
    val userId: String,
    val tenantId: String,
    val moduleId: String,
    val languageCode: String = "en",
    val itemsCompleted: Int = 0,
    val correctVoiceAnswers: Int = 0,
    val aiQueriesAsked: Int = 0,
    val durationSeconds: Int = 0,
    val pendingCloudSync: Boolean = true,
    val startedAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "voice_error_logs",
    indices = [Index(value = ["appId"])]
)
data class VoiceErrorLogEntity(
    @PrimaryKey val id: String,
    val appId: String,
    val userId: String = "",
    val module: String,
    val errorType: String,
    val errorMessage: String,
    val languageCode: String = "en",
    val isOffline: Boolean = false,
    val pendingCloudSync: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis()
)

@Dao
interface VoiceLearningDao {
    @Query("SELECT * FROM voice_playback_progress WHERE appId = :appId AND userId = :userId ORDER BY updatedAtMs DESC")
    fun getProgressForUserFlow(appId: String, userId: String): Flow<List<VoiceProgressEntity>>

    @Query("SELECT * FROM voice_playback_progress WHERE progressKey = :progressKey LIMIT 1")
    suspend fun getProgressByKey(progressKey: String): VoiceProgressEntity?

    @Query("SELECT * FROM voice_playback_progress WHERE appId = :appId AND userId = :userId ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getLatestProgress(appId: String, userId: String): VoiceProgressEntity?

    @Query("SELECT * FROM voice_playback_progress WHERE pendingCloudSync = 1 AND appId = :appId AND userId = :userId")
    suspend fun getPendingProgressSync(appId: String, userId: String): List<VoiceProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: VoiceProgressEntity)

    @Query("UPDATE voice_playback_progress SET pendingCloudSync = 0 WHERE progressKey = :progressKey")
    suspend fun markProgressSynced(progressKey: String)

    @Query("SELECT * FROM voice_personal_notes WHERE appId = :appId AND userId = :userId ORDER BY createdAtMs DESC")
    fun getNotesForUserFlow(appId: String, userId: String): Flow<List<VoiceNoteEntity>>

    @Query("SELECT * FROM voice_personal_notes WHERE appId = :appId AND userId = :userId ORDER BY createdAtMs DESC")
    suspend fun getNotesForUserDirect(appId: String, userId: String): List<VoiceNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: VoiceNoteEntity)

    @Query("DELETE FROM voice_personal_notes WHERE id = :noteId AND appId = :appId AND userId = :userId")
    suspend fun deleteNoteById(noteId: String, appId: String, userId: String)

    @Query("SELECT * FROM voice_session_history WHERE appId = :appId AND userId = :userId ORDER BY updatedAtMs DESC")
    fun getSessionHistoryFlow(appId: String, userId: String): Flow<List<VoiceSessionHistoryEntity>>

    @Query("SELECT * FROM voice_session_history WHERE pendingCloudSync = 1 AND appId = :appId AND userId = :userId")
    suspend fun getPendingSessionsSync(appId: String, userId: String): List<VoiceSessionHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessionHistory(session: VoiceSessionHistoryEntity)

    @Query("UPDATE voice_session_history SET pendingCloudSync = 0 WHERE id = :id")
    suspend fun markSessionSynced(id: String)

    @Query("SELECT * FROM voice_error_logs WHERE appId = :appId ORDER BY timestampMs DESC LIMIT :limit")
    fun getErrorLogsForAppFlow(appId: String, limit: Int = 100): Flow<List<VoiceErrorLogEntity>>

    @Query("SELECT * FROM voice_error_logs WHERE pendingCloudSync = 1")
    suspend fun getPendingErrorLogs(): List<VoiceErrorLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertErrorLog(entry: VoiceErrorLogEntity)

    @Query("UPDATE voice_error_logs SET pendingCloudSync = 0 WHERE id = :id")
    suspend fun markErrorLogSynced(id: String)

    @Query("DELETE FROM voice_playback_progress")
    suspend fun clearAllProgress()

    @Query("DELETE FROM voice_personal_notes")
    suspend fun clearAllNotes()

    @Query("DELETE FROM voice_session_history")
    suspend fun clearAllSessions()

    @Query("DELETE FROM voice_error_logs WHERE appId = :appId")
    suspend fun clearErrorLogsForApp(appId: String)
}
