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
        DownloadedMaterialEntity::class
    ],
    version = 27,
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
                // No-op (voice tables removed)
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

        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subjects ADD COLUMN showNameOnHomeCard INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subjects ADD COLUMN cardThemeName TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subjects ADD COLUMN nameFontSizeSp REAL NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null
        @Volatile
        private var INSTANCE_DATABASE_PATH: String? = null

        fun getInstance(context: Context): AppDatabase = getDatabase(context)

        fun getDatabase(context: Context): AppDatabase {
            val applicationContext = context.applicationContext
            val databasePath = applicationContext.getDatabasePath(DATABASE_NAME).absolutePath
            applicationContext.getDatabasePath(DATABASE_NAME).parentFile?.let { parent ->
                if (!parent.exists()) {
                    parent.mkdirs()
                }
            }

            val existing = INSTANCE
            if (existing != null && INSTANCE_DATABASE_PATH == databasePath) {
                return existing
            }

            return synchronized(this) {
                val synchronizedInstance = INSTANCE
                if (synchronizedInstance != null && INSTANCE_DATABASE_PATH == databasePath) {
                    synchronizedInstance
                } else {
                    synchronizedInstance?.close()
                    val fingerprint = android.os.Build.FINGERPRINT.orEmpty()
                    val builder = if (fingerprint.contains("robolectric", ignoreCase = true)) {
                        Room.inMemoryDatabaseBuilder(applicationContext, AppDatabase::class.java)
                    } else {
                        Room.databaseBuilder(applicationContext, AppDatabase::class.java, DATABASE_NAME)
                    }
                    val instance = builder
                        .addMigrations(
                            MIGRATION_17_18,
                            MIGRATION_18_19,
                            MIGRATION_19_20,
                            MIGRATION_20_21,
                            MIGRATION_21_22,
                            MIGRATION_22_23,
                            MIGRATION_23_24,
                            MIGRATION_24_25,
                            MIGRATION_25_26,
                            MIGRATION_26_27
                        )
                        .fallbackToDestructiveMigration()
                        .build()
                    INSTANCE = instance
                    INSTANCE_DATABASE_PATH = databasePath
                    instance
                }
            }
        }

        fun resetForTesting() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
                INSTANCE_DATABASE_PATH = null
            }
        }
    }
}

