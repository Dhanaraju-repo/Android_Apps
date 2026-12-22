package com.example.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserProgressEntity::class,
        TestResultEntity::class,
        BookmarkEntity::class,
        UserStreakEntity::class,
        QuestionEntity::class,
        GeneratedMockTestEntity::class,
        UserEntitlementEntity::class,
        LegalDocumentEntity::class,
        SupportFaqEntity::class,
        OfflineContentPackEntity::class,
        MockTestConfigEntity::class,
        StudyMaterialEntity::class,
        CurrentAffairsEntity::class,
        ExamAppConfigEntity::class,
        UserRoleEntity::class,
        SubjectEntity::class,
        LeaderboardEntryEntity::class,
        XPTransactionEntity::class,
        UserAchievementEntity::class,
        LeaderboardHistoryEntity::class,
        LeaderboardConfigEntity::class,
        CulturalCarouselEntity::class,
        DownloadedMaterialEntity::class,
        VoiceProgressEntity::class,
        VoiceNoteEntity::class,
        VoiceSessionHistoryEntity::class,
        VoiceErrorLogEntity::class
    ],
    version = 24,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun userProgressDao(): UserProgressDao
    abstract fun testResultDao(): TestResultDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun userStreakDao(): UserStreakDao
    abstract fun questionDao(): QuestionDao
    abstract fun generatedMockTestDao(): GeneratedMockTestDao
    abstract fun userEntitlementDao(): UserEntitlementDao
    abstract fun legalSupportDao(): LegalSupportDao
    abstract fun offlineContentPackDao(): OfflineContentPackDao
    abstract fun mockTestConfigDao(): MockTestConfigDao
    abstract fun studyMaterialDao(): StudyMaterialDao
    abstract fun currentAffairsDao(): CurrentAffairsDao
    abstract fun examAppConfigDao(): ExamAppConfigDao
    abstract fun subjectDao(): SubjectDao
    abstract fun leaderboardDao(): LeaderboardDao
    abstract fun xpTransactionDao(): XPTransactionDao
    abstract fun userAchievementDao(): UserAchievementDao
    abstract fun leaderboardHistoryDao(): LeaderboardHistoryDao
    abstract fun leaderboardConfigDao(): LeaderboardConfigDao
    abstract fun culturalCarouselDao(): CulturalCarouselDao
    abstract fun downloadedMaterialDao(): DownloadedMaterialDao
    abstract fun voiceLearningDao(): VoiceLearningDao

    companion object {
        private const val DATABASE_NAME = "appsc_prep_room.db"
        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE generated_mock_tests ADD COLUMN customSections TEXT NOT NULL DEFAULT '[]'"
                )
                db.execSQL(
                    "ALTER TABLE generated_mock_tests ADD COLUMN sectionQuestionIds TEXT NOT NULL DEFAULT '{}'"
                )
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Question bank multilingual & status columns
                db.execSQL("ALTER TABLE question_bank ADD COLUMN languages TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE question_bank ADD COLUMN isVerified INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE question_bank ADD COLUMN status TEXT NOT NULL DEFAULT 'published'")
                db.execSQL("ALTER TABLE question_bank ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")

                // Current affairs external URL, localized translations, and verification status columns
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN year TEXT NOT NULL DEFAULT '2026'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN summary TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN keyPoints TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN articleType TEXT NOT NULL DEFAULT 'INTERNAL'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN externalUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN normalizedExternalUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN sourceWebsiteName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN language TEXT NOT NULL DEFAULT 'English'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN localizedTitles TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN localizedSummaries TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN localizedContents TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN localizedKeyPoints TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN approvedLanguages TEXT NOT NULL DEFAULT '{\"en\":true}'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN translationStatuses TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN translationErrors TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN translationRejectionNotes TEXT NOT NULL DEFAULT '{}'")
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN translationHidden INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN hiddenAppIdsForTranslation TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN articleImages TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN sourceContentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN fetchedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN publishedTranslationsAt TEXT NOT NULL DEFAULT '{}'")
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS voice_playback_progress (
                        progressKey TEXT NOT NULL PRIMARY KEY,
                        appId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        tenantId TEXT NOT NULL,
                        contentType TEXT NOT NULL,
                        contentId TEXT NOT NULL,
                        subjectId TEXT NOT NULL DEFAULT '',
                        unitId TEXT NOT NULL DEFAULT '',
                        topicId TEXT NOT NULL DEFAULT '',
                        title TEXT NOT NULL DEFAULT '',
                        lastItemIndex INTEGER NOT NULL DEFAULT 0,
                        lastChunkIndex INTEGER NOT NULL DEFAULT 0,
                        totalItems INTEGER NOT NULL DEFAULT 0,
                        speechSpeed REAL NOT NULL DEFAULT 1.0,
                        languageCode TEXT NOT NULL DEFAULT 'en',
                        listeningSeconds INTEGER NOT NULL DEFAULT 0,
                        isCompleted INTEGER NOT NULL DEFAULT 0,
                        pendingCloudSync INTEGER NOT NULL DEFAULT 1,
                        updatedAtMs INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_voice_playback_progress_appId_userId ON voice_playback_progress (appId, userId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_voice_playback_progress_contentId ON voice_playback_progress (contentId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS voice_personal_notes (
                        id TEXT NOT NULL PRIMARY KEY,
                        appId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        tenantId TEXT NOT NULL,
                        subjectId TEXT NOT NULL DEFAULT '',
                        unitId TEXT NOT NULL DEFAULT '',
                        topicId TEXT NOT NULL DEFAULT '',
                        questionId TEXT NOT NULL DEFAULT '',
                        title TEXT NOT NULL,
                        transcript TEXT NOT NULL DEFAULT '',
                        localAudioFilePath TEXT NOT NULL,
                        durationMs INTEGER NOT NULL DEFAULT 0,
                        languageCode TEXT NOT NULL DEFAULT 'en',
                        createdAtMs INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_voice_personal_notes_appId_userId ON voice_personal_notes (appId, userId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_voice_personal_notes_questionId ON voice_personal_notes (questionId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS voice_session_history (
                        id TEXT NOT NULL PRIMARY KEY,
                        appId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        tenantId TEXT NOT NULL,
                        moduleId TEXT NOT NULL,
                        languageCode TEXT NOT NULL DEFAULT 'en',
                        itemsCompleted INTEGER NOT NULL DEFAULT 0,
                        correctVoiceAnswers INTEGER NOT NULL DEFAULT 0,
                        aiQueriesAsked INTEGER NOT NULL DEFAULT 0,
                        durationSeconds INTEGER NOT NULL DEFAULT 0,
                        pendingCloudSync INTEGER NOT NULL DEFAULT 1,
                        startedAtMs INTEGER NOT NULL DEFAULT 0,
                        updatedAtMs INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_voice_session_history_appId_userId ON voice_session_history (appId, userId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS voice_error_logs (
                        id TEXT NOT NULL PRIMARY KEY,
                        appId TEXT NOT NULL,
                        userId TEXT NOT NULL DEFAULT '',
                        module TEXT NOT NULL,
                        errorType TEXT NOT NULL,
                        errorMessage TEXT NOT NULL,
                        languageCode TEXT NOT NULL DEFAULT 'en',
                        isOffline INTEGER NOT NULL DEFAULT 0,
                        pendingCloudSync INTEGER NOT NULL DEFAULT 1,
                        timestampMs INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_voice_error_logs_appId ON voice_error_logs (appId)")
            }
        }

        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE current_affairs ADD COLUMN localizedExplanations TEXT NOT NULL DEFAULT '{}'")
            }
        }

        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE question_bank ADD COLUMN isActive INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE question_bank ADD COLUMN importBatchId TEXT")
                db.execSQL("ALTER TABLE question_bank ADD COLUMN source TEXT")
                db.execSQL("ALTER TABLE question_bank ADD COLUMN contentHash TEXT")
            }
        }

        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subjects ADD COLUMN showMcq INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE subjects ADD COLUMN showTheory INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE subjects ADD COLUMN showPdf INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE subjects ADD COLUMN mcqPublished INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE subjects ADD COLUMN theoryPublished INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE subjects ADD COLUMN pdfPublished INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE subjects ADD COLUMN theoryTitle TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE subjects ADD COLUMN theoryUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE subjects ADD COLUMN theoryContent TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE subjects ADD COLUMN theoryLocalizedContents TEXT NOT NULL DEFAULT '{}'")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase = getDatabase(context)

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(
                        MIGRATION_17_18,
                        MIGRATION_18_19,
                        MIGRATION_19_20,
                        MIGRATION_20_21,
                        MIGRATION_21_22,
                        MIGRATION_22_23,
                        MIGRATION_23_24
                    )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

