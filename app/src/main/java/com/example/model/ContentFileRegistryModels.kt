package com.example.model

enum class ManagedContentAssetType(
    val code: String,
    val label: String
) {
    JSON_PACKAGE("JSON_PACKAGE", "MCQ JSON"),
    PDF_DOCUMENT("PDF_DOCUMENT", "PDF"),
    SYLLABUS_URL("SYLLABUS_URL", "Syllabus URL"),
    CA_ARTICLE("CA_ARTICLE", "Current Affairs"),
    CA_MCQ_COMPILATION("CA_MCQ_COMPILATION", "CA Practice MCQs"),
    CA_EXTERNAL_URL("CA_EXTERNAL_URL", "CA URL"),
    CA_PDF_DOCUMENT("CA_PDF_DOCUMENT", "CA PDF"),
    POSTER("POSTER", "Poster"),
    WALLPAPER("WALLPAPER", "Wallpaper"),
    CARD_IMAGE("CARD_IMAGE", "Card Image"),
    APP_ICON("APP_ICON", "App Icon"),
    MEDIA_ASSET("MEDIA_ASSET", "Media Asset")
}

enum class ContentFileCategoryTab(
    val code: String,
    val label: String
) {
    ALL("ALL", "All Files"),
    ORIGINAL_FILES("ORIGINAL_FILES", "Original Files"),
    TRANSLATED_FILES("TRANSLATED_FILES", "Translated Files"),
    APPROVED("APPROVED", "Approved"),
    REJECTED("REJECTED", "Rejected"),
    FAILED("FAILED", "Failed")
}

enum class ContentSubscriptionAccess(
    val code: String,
    val label: String
) {
    INHERIT_SUBJECT("INHERIT_SUBJECT", "Inherit Subject"),
    FREE("FREE", "Free"),
    SUBSCRIPTION_REQUIRED("SUBSCRIPTION_REQUIRED", "Pro Subscription");

    companion object {
        fun fromCode(raw: String?): ContentSubscriptionAccess =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: INHERIT_SUBJECT
    }
}

enum class SynchronizedDeletionMode {
    CASCADE_DELETE_FINAL,
    DETACH_SHARED_REFERENCE
}

data class FileHierarchyCategory(
    val isCurrentAffairs: Boolean = false,
    val appId: String = "",
    val appName: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val unitId: String = "",
    val unitName: String = "",
    val topicId: String = "",
    val topicName: String = "",
    val caYear: String = "",
    val caMonth: String = ""
) {
    val folderPath: String
        get() = if (isCurrentAffairs) {
            listOf(
                appName.ifBlank { appId.ifBlank { "All Exam Apps" } },
                "Current Affairs",
                caYear.ifBlank { "General Year" },
                caMonth.ifBlank { "All Months" }
            ).filter { it.isNotBlank() }.joinToString(" / ")
        } else {
            listOfNotNull(
                appName.ifBlank { appId },
                subjectName.takeIf { it.isNotBlank() },
                unitName.takeIf { it.isNotBlank() },
                topicName.takeIf { it.isNotBlank() }
            ).filter { it.isNotBlank() }.joinToString(" / ")
        }

    val originalFolderPath: String
        get() = if (folderPath.isBlank()) "Original Files" else "$folderPath / Original Files"

    fun translatedFolderPath(languageCode: String): String {
        val langName = SupportedLanguageCatalog.findByCode(languageCode).englishName
        return if (folderPath.isBlank()) {
            "Translated Files ($langName)"
        } else {
            "$folderPath / Translated Files ($langName)"
        }
    }
}

data class TranslatedDerivativeRecord(
    val translatedFileId: String,
    val parentOriginalFileId: String,
    val languageCode: String,
    val languageLabel: String,
    val status: String, // APPROVED, PENDING, FAILED, REJECTED
    val totalUnits: Int = 1,
    val translatedUnits: Int = 0,
    val approvedUnits: Int = 0,
    val failedUnits: Int = 0,
    val rejectedUnits: Int = 0,
    val pendingUnits: Int = 0,
    val storageRefOrCacheKey: String = "",
    val folderPath: String = "",
    val sourceContentHash: String = "",
    val updatedAt: Long = 0L
)

/**
 * Stored translated derivative artifact metadata anchored to its structured folder path.
 */
data class StoredTranslatedArtifact(
    val translatedFileId: String,
    val parentOriginalFileId: String,
    val sharedContentId: String = "",
    val sourceContentHash: String = "",
    val appId: String = "",
    val folderPath: String = "",
    val storagePath: String = "",
    val languageCode: String = "hi",
    val languageLabel: String = "Hindi",
    val status: String = "PENDING",
    val totalUnits: Int = 0,
    val translatedUnits: Int = 0,
    val approvedUnits: Int = 0,
    val failedUnits: Int = 0,
    val rejectedUnits: Int = 0,
    val pendingUnits: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

data class SharedContentAppBinding(
    val appId: String,
    val appName: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val unitId: String = "",
    val unitName: String = "",
    val topicId: String = "",
    val topicName: String = "",
    val contentLevel: String = "TOPIC",
    val importBatchId: String = "",
    val isVisibleToStudents: Boolean = true,
    val isApprovedForApp: Boolean = true,
    val subscriptionAccess: ContentSubscriptionAccess = ContentSubscriptionAccess.INHERIT_SUBJECT,
    val attachedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class SharedContentAsset(
    val sharedContentId: String,
    val assetType: ManagedContentAssetType = ManagedContentAssetType.JSON_PACKAGE,
    val canonicalContentHash: String,
    val canonicalSyllabusTopicKey: String,
    val canonicalSubjectName: String = "",
    val canonicalUnitName: String = "",
    val canonicalTopicName: String = "",
    val contentLevel: String = "TOPIC",
    val originalFileName: String = "",
    val canonicalStoragePath: String = "",
    val sizeBytes: Long = 0L,
    val totalItems: Int = 0,
    val sourceJsonPayload: String = "",
    val translatedLanguagePaths: Map<String, String> = emptyMap(),
    val appBindings: List<SharedContentAppBinding> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ContentDuplicateDetectionResult(
    val contentHash: String = "",
    val canonicalTopicSignature: String = "",
    val sameAppExactDuplicate: ContentFileRecord? = null,
    val matchedSharedAsset: SharedContentAsset? = null,
    val crossAppSourceRecord: ContentFileRecord? = null,
    val filenameOnlyMatchIgnored: Boolean = false,
    val canReuseAsSharedReference: Boolean = false,
    val matchedAppIds: List<String> = emptyList(),
    val summaryMessage: String = ""
)

data class ContentAuditLogEntry(
    val id: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actionType: String,
    val appId: String,
    val fileId: String = "",
    val sharedContentId: String = "",
    val contentHash: String = "",
    val folderPath: String = "",
    val actorName: String = "Admin",
    val details: String = ""
)

/**
 * Strictly deduplicated translation metrics computed ONCE per unique file ID.
 */
data class FileTranslationStats(
    val successfullyTranslated: Int = 0,
    val failed: Int = 0,
    val rejected: Int = 0,
    val pending: Int = 0,
    val approvedMcqs: Int = 0,
    val totalItems: Int = 0
)

data class ContentFileRecord(
    val fileId: String,
    val assetType: ManagedContentAssetType,
    val category: FileHierarchyCategory,
    val title: String,
    val fileName: String,
    val sourceUrl: String = "",
    val storagePath: String = "",
    val contentHash: String = "",
    val sizeBytes: Long = 0L,
    val importBatchId: String = "",
    val linkedQuestionIds: List<String> = emptyList(),
    val linkedPdfId: String = "",
    val linkedUrlId: String = "",
    val linkedArticleId: String = "",
    val targetSecondaryLanguageCode: String = "hi",
    val targetSecondaryLanguageLabel: String = "Hindi",
    val translatedDerivatives: List<TranslatedDerivativeRecord> = emptyList(),
    val stats: FileTranslationStats = FileTranslationStats(),
    val publicationStatus: String = "PUBLISHED",
    val updatedAt: Long = 0L,
    val sharedContentId: String = "",
    val referencedAppIds: List<String> = emptyList(),
    val isSharedAcrossApps: Boolean = false,
    val isVisibleToStudents: Boolean = true,
    val isApprovedForApp: Boolean = true,
    val subscriptionAccess: ContentSubscriptionAccess = ContentSubscriptionAccess.INHERIT_SUBJECT,
    val originalFolderPath: String = "",
    val translatedFolderPaths: Map<String, String> = emptyMap()
)

data class SynchronizedDeletionPlan(
    val targetFile: ContentFileRecord,
    val associatedTranslatedFileIds: List<String>,
    val associatedQuestionIds: List<String>,
    val cacheKeysToClear: List<String>,
    val storagePathsToRemove: List<String>,
    val preservedAppsCount: Int,
    val summary: String,
    val deletionMode: SynchronizedDeletionMode = SynchronizedDeletionMode.CASCADE_DELETE_FINAL,
    val sharedContentId: String = "",
    val remainingReferencingAppIds: List<String> = emptyList()
)

data class SynchronizedDeletionResult(
    val deletedFileId: String,
    val removedTranslationCount: Int,
    val removedQuestionCount: Int,
    val clearedCacheEntries: Int,
    val syncToCloudSucceeded: Boolean,
    val summaryMessage: String,
    val deletionMode: SynchronizedDeletionMode = SynchronizedDeletionMode.CASCADE_DELETE_FINAL,
    val detachedReferenceOnly: Boolean = false,
    val remainingReferencingAppsCount: Int = 0,
    val deletedUnderlyingStorageFiles: Boolean = true
)
