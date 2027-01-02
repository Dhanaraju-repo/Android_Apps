package com.example.model

/**
 * Platform Multi-App Tenant Model
 * Single codebase powers multiple applications (e.g. APPSC Group 1, Group 2, SSC, Banking, etc.)
 */
data class AppTenantModel(
    val id: String, // immutable appId: app_001, app_002...
    val name: String,
    val shortName: String,
    val description: String = "",
    val category: String, // Competitive Exams, Teaching, etc.
    val examName: String, // APPSC Group 2, UPSC, etc.
    val orgName: String = "",
    val logoUrl: String = "",
    val iconUrl: String = "",
    val splashLogoUrl: String = "",
    val primaryLanguage: String = "English",
    val allowedLanguages: List<String> = listOf("English"),
    val country: String = "India",
    val region: String = "", // State/Region
    val contactEmail: String = "sobhadhanaraju1@gmail.com",
    val supportPhone: String = "+91 94935 12768",
    val supportEmail: String = "sobhadhanaraju1@gmail.com",
    val whatsappNumber: String = "+91 94935 12768",
    val whatsappLink: String = "https://wa.me/919493512768",
    val telegramId: String = "@DHANARAJU0",
    val telegramLink: String = "https://t.me/DHANARAJU0",
    val isWhatsAppEnabled: Boolean = true,
    val isTelegramEnabled: Boolean = true,
    val isEmailSupportEnabled: Boolean = true,
    val websiteUrl: String = "",
    val playStoreUrl: String = "",
    val packageName: String = "",
    val versionName: String = "1.0.0",
    val versionCode: Int = 1,
    val status: AppStatus = AppStatus.DRAFT,
    val primaryColorHex: Long = 0xFF2563EB,
    val secondaryColorHex: Long = 0xFF1E40AF,
    val accentColorHex: Long = 0xFFF59E0B,
    val backgroundColorHex: Long = 0xFFF8FAFC,
    val surfaceColorHex: Long = 0xFFFFFFFF,
    val textColorHex: Long = 0xFF0F172A,
    val buttonColorHex: Long = 0xFF2563EB,
    val errorColorHex: Long = 0xFFDC2626,
    val successColorHex: Long = 0xFF10B981,
    val fontFamily: String = "Roboto",
    val currencyCode: String = "INR",
    val currencySymbol: String = "₹",
    val featuresEnabled: List<String> = listOf("MCQs", "Current Affairs", "Monthly PDFs", "Posters", "Subscriptions", "Daily Quiz", "Mock Tests"),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val activeUsers: Int = 0,
    val subscriptionUsers: Int = 0,
    val contentCount: Int = 0,
    val medium: String = "English",
    val languageCode: String = "en",
    val supportedLanguages: List<String> = emptyList(),
    val legacyAppIds: List<String> = emptyList(),
    val isPrelimsCardEnabled: Boolean = true,
    val isMainsCardEnabled: Boolean = true,
    val isAllCardEnabled: Boolean = true,
    val isGeneralCardEnabled: Boolean = true,
    val firebaseAuthTenantId: String = "",
    val firebaseProjectId: String = "",
    val firebaseProjectNumber: String = "",
    val defaultProfileImageUrl: String = "",
    val contentSourceModel: String = "JSON"
) {
    val code: String get() = id.replace("app_", "").uppercase()
    val examCategory: String get() = examName
    val isActive: Boolean get() = status == AppStatus.ACTIVE
    val resolvedContentSourceModel: ExamContentSourceModel
        get() = ExamContentSourceModel.fromString(contentSourceModel)
}

data class Subject(
    val id: String,
    val appId: String = "appsc-group2",
    val name: String,
    val category: String = "prelims", // "prelims", "mains", "general", "both", or comma-separated
    val categories: List<String> = emptyList(), // Multi-category assignment: ["prelims", "mains", "general"]
    val icon: String = "BookOpen",
    val imageUrl: String = "",
    val imageRes: Int? = null,
    val heroQuote: String = "Explore the Past\nBuild a Better Future",
    val color: String = "from-amber-600 to-orange-700",
    val units: List<UnitModel> = emptyList(),
    val displayOrder: Int = 0,
    val localizedNames: Map<String, String> = emptyMap(),
    val localizedQuotes: Map<String, String> = emptyMap(),
    val approvedLanguages: Map<String, Boolean> = mapOf("en" to true),
    val translationStatuses: Map<String, String> = emptyMap(),
    val translationErrors: Map<String, String> = emptyMap(),
    val translationRejectionNotes: Map<String, String> = emptyMap(),
    // Independent Multi-Format Content Visibility, Publishing & Theory Controls
    val showMcq: Boolean = true,
    val showTheory: Boolean = true,
    val showPdf: Boolean = true,
    val mcqPublished: Boolean = true,
    val theoryPublished: Boolean = true,
    val pdfPublished: Boolean = true,
    val theoryTitle: String = "",
    val theoryUrl: String = "",
    val theoryContent: String = "",
    val theoryLocalizedContents: Map<String, String> = emptyMap(),
    val showNameOnHomeCard: Boolean = true,
    val cardThemeName: String = "",
    val nameFontSizeSp: Float = 0f
) {
    /**
     * Resolves all normalized categories assigned to this subject (prelims, mains, general).
     */
    fun getAssignedCategories(): List<String> {
        val result = linkedSetOf<String>()
        if (categories.isNotEmpty()) {
            categories.forEach { c ->
                val norm = c.trim().lowercase()
                if (norm == "both") {
                    result.add("prelims")
                    result.add("mains")
                } else if (norm.isNotBlank()) {
                    result.add(norm)
                }
            }
        }
        if (category.isNotBlank()) {
            category.split(",", "/", "&", "+", "|").forEach { part ->
                val norm = part.trim().lowercase()
                if (norm == "both") {
                    result.add("prelims")
                    result.add("mains")
                } else if (norm.isNotBlank()) {
                    result.add(norm)
                }
            }
        }
        if (result.isEmpty()) {
            result.add("prelims")
        }
        return result.toList()
    }

    /**
     * Checks whether this subject belongs to the requested category filter.
     * Supported filters: "ALL", "PRELIMS", "MAINS", "GENERAL".
     */
    fun matchesCategoryFilter(filter: String): Boolean {
        if (filter.equals("ALL", ignoreCase = true) || filter.isBlank()) return true
        val target = filter.trim().lowercase()
        val assigned = getAssignedCategories()
        return assigned.contains(target)
    }

    val displayCategoryLabel: String
        get() {
            val assigned = getAssignedCategories()
            return when {
                assigned.contains("prelims") && assigned.contains("mains") && assigned.contains("general") -> "PRELIMS • MAINS • GENERAL"
                assigned.contains("prelims") && assigned.contains("mains") -> "PRELIMS & MAINS"
                assigned.contains("prelims") && assigned.contains("general") -> "PRELIMS & GENERAL"
                assigned.contains("mains") && assigned.contains("general") -> "MAINS & GENERAL"
                assigned.contains("prelims") -> "PRELIMS"
                assigned.contains("mains") -> "MAINS"
                assigned.contains("general") -> "GENERAL"
                else -> category.uppercase()
            }
        }

    fun resolvedTranslationStatus(languageCode: String): TranslationWorkflowStatus {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm == "en") return TranslationWorkflowStatus.APPROVED
        val names = localizedNames as Map<String, String>?
        val approvals = approvedLanguages as Map<String, Boolean>?
        val statuses = translationStatuses as Map<String, String>?
        val hasName = !names?.get(norm).isNullOrBlank()
        val raw = statuses?.get(norm)
        if (!raw.isNullOrBlank()) {
            val parsed = TranslationWorkflowStatus.fromString(raw, approvals?.get(norm) == true)
            if (parsed == TranslationWorkflowStatus.APPROVED && (!hasName || approvals?.get(norm) != true)) {
                return TranslationWorkflowStatus.PENDING_VERIFICATION
            }
            return parsed
        }
        return when {
            approvals?.get(norm) == true && hasName -> TranslationWorkflowStatus.APPROVED
            !(translationErrors as Map<String, String>?)?.get(norm).isNullOrBlank() -> TranslationWorkflowStatus.FAILED
            !(translationRejectionNotes as Map<String, String>?)?.get(norm).isNullOrBlank() -> TranslationWorkflowStatus.REJECTED
            hasName -> TranslationWorkflowStatus.PENDING_VERIFICATION
            else -> TranslationWorkflowStatus.PENDING_TRANSLATION
        }
    }

    fun isTranslationApproved(languageCode: String): Boolean {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm == "en") return true
        val approvals = approvedLanguages as Map<String, Boolean>?
        val names = localizedNames as Map<String, String>?
        return approvals?.get(norm) == true &&
            !names?.get(norm).isNullOrBlank() &&
            resolvedTranslationStatus(norm) == TranslationWorkflowStatus.APPROVED
    }

    fun resolveLocalizedName(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normalizeTranslationLanguageCode(languageCode)
        val names = localizedNames as Map<String, String>?
        if (norm == "en") return names?.get("en")?.takeIf { it.isNotBlank() } ?: name
        if (enforceApproval && !isTranslationApproved(norm)) {
            return names?.get("en")?.takeIf { it.isNotBlank() } ?: name
        }
        return names?.get(norm)?.takeIf { it.isNotBlank() }
            ?: names?.get("en")?.takeIf { it.isNotBlank() }
            ?: name
    }
}

data class UnitModel(
    val id: String,
    val appId: String = "appsc-group2",
    val name: String,
    val unitNumber: Int = 1,
    val subtitle: String? = null,
    val tagline: String? = null,
    val quote: String? = null,
    val slogan: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val imageRes: Int? = null,
    val estimatedMcqs: String? = null,
    val completionPercentage: Int? = null,
    val topics: List<TopicModel> = emptyList(),
    val displayOrder: Int = 0,
    val localizedNames: Map<String, String> = emptyMap(),
    val localizedSubtitles: Map<String, String> = emptyMap(),
    val localizedDescriptions: Map<String, String> = emptyMap(),
    val approvedLanguages: Map<String, Boolean> = mapOf("en" to true),
    val translationStatuses: Map<String, String> = emptyMap(),
    val translationErrors: Map<String, String> = emptyMap(),
    val translationRejectionNotes: Map<String, String> = emptyMap(),
    // Independent Multi-Format Content Visibility, Publishing & Theory Controls
    val showMcq: Boolean = true,
    val showTheory: Boolean = true,
    val showPdf: Boolean = true,
    val mcqPublished: Boolean = true,
    val theoryPublished: Boolean = true,
    val pdfPublished: Boolean = true,
    val theoryTitle: String = "",
    val theoryContent: String = "",
    val theoryUrl: String = "",
    val theoryLocalizedContents: Map<String, String> = emptyMap(),
    val showNameOnHomeCard: Boolean = true,
    val cardThemeName: String = "",
    val nameFontSizeSp: Float = 0f
) {
    fun resolvedTranslationStatus(languageCode: String): TranslationWorkflowStatus {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm == "en") return TranslationWorkflowStatus.APPROVED
        val names = localizedNames as Map<String, String>?
        val approvals = approvedLanguages as Map<String, Boolean>?
        val statuses = translationStatuses as Map<String, String>?
        val hasName = !names?.get(norm).isNullOrBlank()
        val raw = statuses?.get(norm)
        if (!raw.isNullOrBlank()) {
            val parsed = TranslationWorkflowStatus.fromString(raw, approvals?.get(norm) == true)
            if (parsed == TranslationWorkflowStatus.APPROVED && (!hasName || approvals?.get(norm) != true)) {
                return TranslationWorkflowStatus.PENDING_VERIFICATION
            }
            return parsed
        }
        return when {
            approvals?.get(norm) == true && hasName -> TranslationWorkflowStatus.APPROVED
            !(translationErrors as Map<String, String>?)?.get(norm).isNullOrBlank() -> TranslationWorkflowStatus.FAILED
            !(translationRejectionNotes as Map<String, String>?)?.get(norm).isNullOrBlank() -> TranslationWorkflowStatus.REJECTED
            hasName -> TranslationWorkflowStatus.PENDING_VERIFICATION
            else -> TranslationWorkflowStatus.PENDING_TRANSLATION
        }
    }

    fun isTranslationApproved(languageCode: String): Boolean {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm == "en") return true
        val approvals = approvedLanguages as Map<String, Boolean>?
        val names = localizedNames as Map<String, String>?
        return approvals?.get(norm) == true &&
            !names?.get(norm).isNullOrBlank() &&
            resolvedTranslationStatus(norm) == TranslationWorkflowStatus.APPROVED
    }

    fun resolveLocalizedName(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normalizeTranslationLanguageCode(languageCode)
        val names = localizedNames as Map<String, String>?
        if (norm == "en") return names?.get("en")?.takeIf { it.isNotBlank() } ?: name
        if (enforceApproval && !isTranslationApproved(norm)) {
            return names?.get("en")?.takeIf { it.isNotBlank() } ?: name
        }
        return names?.get(norm)?.takeIf { it.isNotBlank() }
            ?: names?.get("en")?.takeIf { it.isNotBlank() }
            ?: name
    }

    fun resolveLocalizedSubtitle(languageCode: String, enforceApproval: Boolean = true): String? {
        val norm = normalizeTranslationLanguageCode(languageCode)
        val subs = localizedSubtitles as Map<String, String>?
        if (norm == "en") return subs?.get("en")?.takeIf { it.isNotBlank() } ?: subtitle
        if (enforceApproval && !isTranslationApproved(norm)) {
            return subs?.get("en")?.takeIf { it.isNotBlank() } ?: subtitle
        }
        return subs?.get(norm)?.takeIf { it.isNotBlank() } ?: subtitle
    }
}

data class TopicModel(
    val id: String,
    val appId: String = "appsc-group2",
    val name: String,
    val subtitle: String? = null,
    val tagBadge: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val imageRes: Int? = null,
    val estimatedMcqs: String? = null,
    val practiceSetsCount: Int = 3,
    val difficulty: String = "Medium",
    val completionPercentage: Int = 0,
    val notesContent: String? = null,
    val subtopics: List<String> = emptyList(),
    val displayOrder: Int = 0,
    val localizedNames: Map<String, String> = emptyMap(),
    val localizedSubtitles: Map<String, String> = emptyMap(),
    val localizedDescriptions: Map<String, String> = emptyMap(),
    val approvedLanguages: Map<String, Boolean> = mapOf("en" to true),
    val translationStatuses: Map<String, String> = emptyMap(),
    val translationErrors: Map<String, String> = emptyMap(),
    val translationRejectionNotes: Map<String, String> = emptyMap(),
    // Three Independent Content Formats, Publishing & Visibility Controls
    val showMcq: Boolean = true,
    val showTheory: Boolean = true,
    val showPdf: Boolean = true,
    val mcqPublished: Boolean = true,
    val theoryPublished: Boolean = true,
    val pdfPublished: Boolean = true,
    val theoryContent: String = "",
    val theoryUrl: String = "",
    val theoryTitle: String = "",
    val theoryLocalizedContents: Map<String, String> = emptyMap(),
    val pdfDocuments: List<PdfDocumentModel> = emptyList(),
    val showNameOnHomeCard: Boolean = true,
    val cardThemeName: String = "",
    val nameFontSizeSp: Float = 0f
) {
    fun resolvedTranslationStatus(languageCode: String): TranslationWorkflowStatus {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm == "en") return TranslationWorkflowStatus.APPROVED
        val names = localizedNames as Map<String, String>?
        val approvals = approvedLanguages as Map<String, Boolean>?
        val statuses = translationStatuses as Map<String, String>?
        val hasName = !names?.get(norm).isNullOrBlank()
        val raw = statuses?.get(norm)
        if (!raw.isNullOrBlank()) {
            val parsed = TranslationWorkflowStatus.fromString(raw, approvals?.get(norm) == true)
            if (parsed == TranslationWorkflowStatus.APPROVED && (!hasName || approvals?.get(norm) != true)) {
                return TranslationWorkflowStatus.PENDING_VERIFICATION
            }
            return parsed
        }
        return when {
            approvals?.get(norm) == true && hasName -> TranslationWorkflowStatus.APPROVED
            !(translationErrors as Map<String, String>?)?.get(norm).isNullOrBlank() -> TranslationWorkflowStatus.FAILED
            !(translationRejectionNotes as Map<String, String>?)?.get(norm).isNullOrBlank() -> TranslationWorkflowStatus.REJECTED
            hasName -> TranslationWorkflowStatus.PENDING_VERIFICATION
            else -> TranslationWorkflowStatus.PENDING_TRANSLATION
        }
    }

    fun isTranslationApproved(languageCode: String): Boolean {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm == "en") return true
        val approvals = approvedLanguages as Map<String, Boolean>?
        val names = localizedNames as Map<String, String>?
        return approvals?.get(norm) == true &&
            !names?.get(norm).isNullOrBlank() &&
            resolvedTranslationStatus(norm) == TranslationWorkflowStatus.APPROVED
    }

    fun resolveLocalizedName(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normalizeTranslationLanguageCode(languageCode)
        val names = localizedNames as Map<String, String>?
        if (norm == "en") return names?.get("en")?.takeIf { it.isNotBlank() } ?: name
        if (enforceApproval && !isTranslationApproved(norm)) {
            return names?.get("en")?.takeIf { it.isNotBlank() } ?: name
        }
        return names?.get(norm)?.takeIf { it.isNotBlank() }
            ?: names?.get("en")?.takeIf { it.isNotBlank() }
            ?: name
    }

    fun resolveLocalizedSubtitle(languageCode: String, enforceApproval: Boolean = true): String? {
        val norm = normalizeTranslationLanguageCode(languageCode)
        val subs = localizedSubtitles as Map<String, String>?
        if (norm == "en") return subs?.get("en")?.takeIf { it.isNotBlank() } ?: subtitle
        if (enforceApproval && !isTranslationApproved(norm)) {
            return subs?.get("en")?.takeIf { it.isNotBlank() } ?: subtitle
        }
        return subs?.get(norm)?.takeIf { it.isNotBlank() } ?: subtitle
    }
}

data class PdfDocumentModel(
    val id: String = "",
    val appId: String = "appsc-group2",
    val subjectId: String = "",
    val unitId: String = "", // Empty if uploaded at Subject level
    val topicId: String = "", // Empty if uploaded at Subject or Unit level
    val title: String = "",
    val fileName: String = "",
    val pdfUrl: String = "",
    val fileSizeBytes: Long = 0L,
    val isPublished: Boolean = true,
    val uploadedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val tenantId: String = "",
    val storagePath: String = "",
    val publicationStatus: String = if (isPublished) "PUBLISHED" else "DRAFT",
    val expiryDate: String = "", // yyyy-MM-dd format
    val expiryTime: String = "", // HH:mm format
    val approvedLanguages: Map<String, Boolean> = emptyMap()
) {
    val isSubjectLevel: Boolean get() = unitId.isBlank() && topicId.isBlank()
    val isUnitLevel: Boolean get() = unitId.isNotBlank() && topicId.isBlank()
    val isTopicLevel: Boolean get() = topicId.isNotBlank()
    val formattedFileSize: String
        get() {
            val kb = fileSizeBytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> "%.2f GB".format(gb)
                mb >= 1.0 -> "%.1f MB".format(mb)
                kb >= 1.0 -> "%.0f KB".format(kb)
                fileSizeBytes > 0 -> "$fileSizeBytes B"
                else -> "PDF Document"
            }
        }
}

data class PracticeSetModel(
    val id: String,
    val setNumber: Int = 1,
    val title: String = "Set 1",
    val subtitle: String = "10 Qs • Q1 – Q10",
    val questionsCount: Int = 10,
    val startQuestionNumber: Int = 1,
    val endQuestionNumber: Int = 10,
    val status: String = "Not Started", // "Completed", "In Progress", "Not Started"
    val isCompleted: Boolean = false,
    val durationMinutes: Int = 10,
    val totalMarks: Int = 10,
    val negativeMarks: Double = 0.33,
    val difficulty: String = "Medium",
    val badge: String = "High Yield",
    val bestScore: Int? = null,
    val questions: List<Question> = emptyList()
)

enum class ContentLevel(val value: String) {
    SUBJECT("SUBJECT"),
    UNIT("UNIT"),
    TOPIC("TOPIC")
}

data class Question(
    val id: String = "",
    val appId: String = "appsc-group2", // Exam ID
    val subjectId: String = "",
    val unitId: String = "",
    val topicId: String = "",
    val contentLevel: String = "TOPIC", // "SUBJECT", "UNIT", "TOPIC"
    val subtopic: String = "",
    val questionText: String = "",
    val options: Map<String, String> = emptyMap(), // "A" -> text, "B" -> text, etc.
    val correctOption: String = "A", // "A", "B", "C", "D"
    val explanation: String? = null,
    val setName: String = "",
    val difficulty: String = "Medium",
    val questionType: String = "SINGLE_CHOICE",
    val source: String? = null,
    val tags: List<String> = emptyList(),
    val language: String = "English / Telugu",
    val imageUrl: String? = null,
    val imageRes: Int? = null,
    val year: String? = null,
    val exam: String? = null,
    val marks: Double = 1.0,
    val negativeMarks: Double = 0.33,
    val customFields: Map<String, String> = emptyMap(),
    val contentHash: String? = null,
    val importBatchId: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val questionHighlights: List<HighlightRange> = emptyList(),
    val explanationHighlights: List<HighlightRange> = emptyList(),
    val languages: Map<String, LocalizedQuestionContent> = emptyMap(),
    val isVerified: Boolean = true,
    val status: String = "published", // "published", "draft", "archived"
    @get:com.google.firebase.firestore.PropertyName("isFree")
    @field:com.google.firebase.firestore.PropertyName("isFree")
    val isFree: Boolean = false // Option 1 server-side Freemium flag for first academic Subject
) {
    fun shuffledOptions(): Question {
        val keys = listOf("A", "B", "C", "D").filter { options.containsKey(it) }
        if (keys.size <= 1) return this
        val shuffledIndexOrder = keys.indices.toMutableList().apply { shuffle(kotlin.random.Random) }
        val newOptions = mutableMapOf<String, String>()
        var newCorrectOption = correctOption
        keys.forEachIndexed { newPosition, targetKey ->
            val sourceKey = keys[shuffledIndexOrder[newPosition]]
            newOptions[targetKey] = options[sourceKey] ?: ""
            if (sourceKey.equals(correctOption, ignoreCase = true)) {
                newCorrectOption = targetKey
            }
        }
        val remappedLanguages = if (languages.isEmpty()) {
            languages
        } else {
            languages.mapValues { (_, localized) ->
                val remappedLocOptions = mutableMapOf<String, String>()
                keys.forEachIndexed { newPosition, targetKey ->
                    val sourceKey = keys[shuffledIndexOrder[newPosition]]
                    localized.options[sourceKey]?.let { remappedLocOptions[targetKey] = it }
                }
                localized.copy(
                    options = if (remappedLocOptions.isNotEmpty()) remappedLocOptions else localized.options
                )
            }
        }
        return this.copy(
            options = newOptions,
            correctOption = newCorrectOption,
            languages = remappedLanguages
        )
    }

    fun getLocalizedContent(languageCode: String): LocalizedQuestionContent? {
        return languages[languageCode.trim().lowercase()]
    }

    fun hasCompleteLanguage(languageCode: String): Boolean {
        val content = getLocalizedContent(languageCode) ?: return false
        return content.isComplete
    }
}

data class CurrentAffair(
    val id: String = "",
    val appId: String = "appsc-group2",
    val mappedAppIds: List<String> = listOf("appsc-group2"),
    val month: String = "",
    val year: String = "2026",
    val category: String = "AP Current Affairs", // "AP Current Affairs", "National", "International", "Economy", "Polity", "Science & Technology", "Environment", "Sports", "Schemes", "Defence", "Reports & Indexes"
    val title: String = "",
    val subtitle: String = "",
    val content: String = "",
    val keyPoints: List<String> = emptyList(),
    val sourceUrl: String? = null,
    val imageUrl: String? = null,
    val explanation: String? = null,
    val publishedDate: String = "",
    val readTimeMinutes: Int = 3,
    val status: String = "PUBLISHED", // "PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED"
    val isExternalArticle: Boolean = false,
    val isSharedMultiApp: Boolean = false,
    val attachedMcqs: List<Question> = emptyList(),
    val displayOrder: Int = 0,
    val summary: String = "",
    val tags: List<String> = emptyList(),
    val attachments: List<ArticleAttachment> = emptyList(),
    val isFeatured: Boolean = false,
    val isArchived: Boolean = false,
    val scheduledDate: String = "",
    val scheduledTime: String = "00:00",
    val authorName: String = "",
    val accentColorHex: String = "",
    val iconName: String = "",
    val navigationTarget: String = "ARTICLE_DETAIL",
    val versionHistory: List<ArticleVersionSnapshot> = emptyList(),
    val updatedAt: Long = 0L,
    val isSampleContent: Boolean = false,
    val articleType: String = "INTERNAL", // "INTERNAL" or "EXTERNAL"
    val externalUrl: String = "",
    val normalizedExternalUrl: String = "",
    val sourceWebsiteName: String = "",
    val language: String = "English",
    val seoTitle: String = "",
    val seoDescription: String = "",
    val slug: String = "",
    val localizedTitles: Map<String, String> = emptyMap(),
    val localizedSubtitles: Map<String, String> = emptyMap(),
    val localizedSummaries: Map<String, String> = emptyMap(),
    val localizedContents: Map<String, String> = emptyMap(),
    val localizedKeyPoints: Map<String, List<String>> = emptyMap(),
    val approvedLanguages: Map<String, Boolean> = mapOf("en" to true),
    val translationStatuses: Map<String, String> = emptyMap(), // langCode -> "PENDING" | "APPROVED" | "REJECTED" | "FAILED"
    val translationErrors: Map<String, String> = emptyMap(), // langCode -> failure message
    val translationRejectionNotes: Map<String, String> = emptyMap(), // langCode -> rejection note
    val translationHidden: Boolean = false,
    val hiddenAppIdsForTranslation: List<String> = emptyList(),
    val articleImages: List<String> = emptyList(),
    val articleImageItems: List<ArticleImageItem> = emptyList(),
    val sourceContentHash: String = "",
    val fetchedAt: Long = 0L,
    val publishedTranslationsAt: Map<String, Long> = emptyMap(),
    val isPartialExtraction: Boolean = false,
    val extractionWarning: String = "",
    val localizedExplanations: Map<String, String> = emptyMap(),
    val manuallyEditedLanguages: Map<String, Boolean> = emptyMap(),
    val publishedAppIdsByLanguage: Map<String, List<String>> = emptyMap(),
    val parentArticleId: String = "",
    val parentUrl: String = "",
    val discoveredSubLinks: List<DiscoveredSubLink> = emptyList(),
) {
    private fun normLang(languageCode: String): String =
        normalizeTranslationLanguageCode(languageCode)

    fun resolveLocalizedSubtitle(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normLang(languageCode)
        val subs = localizedSubtitles as Map<String, String>?
        if (norm == "en") return subs?.get("en")?.takeIf { it.isNotBlank() } ?: subtitle
        if (enforceApproval && !isTranslationApproved(norm)) {
            return subs?.get("en")?.takeIf { it.isNotBlank() } ?: subtitle
        }
        return subs?.get(norm)?.takeIf { it.isNotBlank() }
            ?: subs?.get("en")?.takeIf { it.isNotBlank() }
            ?: subtitle
    }

    fun resolveImageItems(): List<ArticleImageItem> {
        if (articleImageItems.isNotEmpty()) return articleImageItems.sortedBy { it.displayOrder }
        return articleImages.mapIndexed { idx, url ->
            ArticleImageItem(
                id = "legacy_img_${id}_$idx",
                url = url,
                displayOrder = idx
            )
        }
    }

    fun resolveLocalizedCaption(item: ArticleImageItem, languageCode: String): String {
        val norm = normLang(languageCode)
        return item.localizedCaptions[norm]?.takeIf { it.isNotBlank() }
            ?: item.localizedCaptions["en"]?.takeIf { it.isNotBlank() }
            ?: item.caption
    }

    fun isTranslationVisibleToStudent(appIdOverride: String = appId): Boolean {
        if (translationHidden) return false
        val hiddenApps = (hiddenAppIdsForTranslation as List<String>?)
            ?.map { it.trim().lowercase(java.util.Locale.ROOT) }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        if (hiddenApps.isEmpty()) return true
        val targetApp = appIdOverride.trim().lowercase(java.util.Locale.ROOT)
        return "*" !in hiddenApps && (targetApp.isBlank() || targetApp !in hiddenApps)
    }

    fun resolvedTranslationError(languageCode: String): String {
        val norm = normLang(languageCode)
        val errors = translationErrors as Map<String, String>?
        return errors?.get(norm)?.trim().orEmpty()
    }

    fun resolvedRejectionNote(languageCode: String): String {
        val norm = normLang(languageCode)
        val notes = translationRejectionNotes as Map<String, String>?
        return notes?.get(norm)?.trim().orEmpty()
    }

    fun resolvedTranslationStatus(languageCode: String): TranslationWorkflowStatus {
        val norm = normLang(languageCode)
        if (norm == "en") {
            return if ((approvedLanguages as Map<String, Boolean>?)?.get("en") == false) {
                TranslationWorkflowStatus.PENDING_VERIFICATION
            } else {
                TranslationWorkflowStatus.APPROVED
            }
        }
        val statuses = translationStatuses as Map<String, String>?
        val approvals = approvedLanguages as Map<String, Boolean>?
        val raw = statuses?.get(norm)?.trim()?.uppercase(java.util.Locale.ROOT)
        val hasTranslationAttempt = raw == TranslationWorkflowStatus.APPROVED.code ||
            raw == TranslationWorkflowStatus.TRANSLATION_COMPLETED.code ||
            raw == TranslationWorkflowStatus.PENDING_VERIFICATION.code ||
            raw == TranslationWorkflowStatus.INCOMPLETE.code ||
            approvals?.get(norm) == true ||
            hasAnyLocalizedText(norm)
        if (raw != TranslationWorkflowStatus.FAILED.code &&
            raw != TranslationWorkflowStatus.REJECTED.code &&
            raw != TranslationWorkflowStatus.TRANSLATION_PROCESSING.code &&
            hasTranslationAttempt &&
            missingLocalizedFields(norm).isNotEmpty()
        ) {
            return TranslationWorkflowStatus.INCOMPLETE
        }
        return when (raw) {
            TranslationWorkflowStatus.FAILED.code, "ERROR" -> TranslationWorkflowStatus.FAILED
            TranslationWorkflowStatus.REJECTED.code -> TranslationWorkflowStatus.REJECTED
            TranslationWorkflowStatus.INCOMPLETE.code -> TranslationWorkflowStatus.INCOMPLETE
            TranslationWorkflowStatus.TRANSLATION_PROCESSING.code -> TranslationWorkflowStatus.TRANSLATION_PROCESSING
            TranslationWorkflowStatus.PENDING_TRANSLATION.code ->
                if (hasLocalizedText(norm)) TranslationWorkflowStatus.PENDING_VERIFICATION
                else TranslationWorkflowStatus.PENDING_TRANSLATION
            TranslationWorkflowStatus.TRANSLATION_COMPLETED.code ->
                if (approvals?.get(norm) == true && hasLocalizedText(norm)) TranslationWorkflowStatus.APPROVED
                else TranslationWorkflowStatus.TRANSLATION_COMPLETED
            TranslationWorkflowStatus.APPROVED.code, "VERIFIED" -> {
                if (approvals?.get(norm) == true && hasLocalizedText(norm)) {
                    TranslationWorkflowStatus.APPROVED
                } else {
                    TranslationWorkflowStatus.PENDING_VERIFICATION
                }
            }
            TranslationWorkflowStatus.PENDING_VERIFICATION.code, "PENDING", "DRAFT" -> {
                if (approvals?.get(norm) == true && hasLocalizedText(norm)) {
                    TranslationWorkflowStatus.APPROVED
                } else {
                    TranslationWorkflowStatus.PENDING_VERIFICATION
                }
            }
            else -> when {
                approvals?.get(norm) == true && hasLocalizedText(norm) ->
                    TranslationWorkflowStatus.APPROVED
                resolvedTranslationError(norm).isNotBlank() ->
                    TranslationWorkflowStatus.FAILED
                resolvedRejectionNote(norm).isNotBlank() ->
                    TranslationWorkflowStatus.REJECTED
                hasLocalizedText(norm) ->
                    TranslationWorkflowStatus.PENDING_VERIFICATION
                else -> TranslationWorkflowStatus.PENDING_TRANSLATION
            }
        }
    }

    fun isTranslationApproved(languageCode: String): Boolean {
        val norm = normLang(languageCode)
        val approvals = approvedLanguages as Map<String, Boolean>?
        if (norm == "en") {
            return approvals?.get("en") ?: true
        }
        return resolvedTranslationStatus(norm) == TranslationWorkflowStatus.APPROVED &&
            approvals?.get(norm) == true &&
            hasLocalizedText(norm)
    }

    fun hasLocalizedText(languageCode: String): Boolean {
        val norm = normLang(languageCode)
        if (norm == "en") return title.isNotBlank() || summary.isNotBlank() || content.isNotBlank()
        val sourceHasContent = title.isNotBlank() || summary.isNotBlank() || content.isNotBlank() ||
            keyPoints.isNotEmpty() || !explanation.isNullOrBlank()
        return sourceHasContent && missingLocalizedFields(norm).isEmpty()
    }

    fun hasAnyLocalizedText(languageCode: String): Boolean {
        val norm = normLang(languageCode)
        if (norm == "en") return title.isNotBlank() || summary.isNotBlank() || content.isNotBlank()
        val titles = localizedTitles as Map<String, String>?
        val summaries = localizedSummaries as Map<String, String>?
        val contents = localizedContents as Map<String, String>?
        val points = localizedKeyPoints as Map<String, List<String>>?
        val explanations = localizedExplanations as Map<String, String>?
        return titles?.get(norm).orEmpty().isNotBlank() ||
            summaries?.get(norm).orEmpty().isNotBlank() ||
            contents?.get(norm).orEmpty().isNotBlank() ||
            points?.get(norm).orEmpty().any { it.isNotBlank() } ||
            explanations?.get(norm).orEmpty().isNotBlank()
    }

    fun missingLocalizedFields(languageCode: String): List<String> {
        val norm = normLang(languageCode)
        if (norm == "en") return emptyList()

        val titles = localizedTitles as Map<String, String>?
        val summaries = localizedSummaries as Map<String, String>?
        val contents = localizedContents as Map<String, String>?
        val points = localizedKeyPoints as Map<String, List<String>>?
        val explanations = localizedExplanations as Map<String, String>?
        val missing = mutableListOf<String>()
        if ((title.isNotBlank() || isExternalArticle) && titles?.get(norm).orEmpty().isBlank()) {
            missing += "title"
        }
        if (summary.isNotBlank() && summaries?.get(norm).orEmpty().isBlank()) {
            missing += "summary"
        }
        if ((content.isNotBlank() || isExternalArticle) && contents?.get(norm).orEmpty().isBlank()) {
            missing += "body"
        }
        if (keyPoints.isNotEmpty()) {
            val translatedPoints = points?.get(norm).orEmpty()
            val sourcePointCount = keyPoints.count { it.isNotBlank() }
            if (translatedPoints.size != sourcePointCount || translatedPoints.any { it.isBlank() }) {
                missing += "key points"
            }
        }
        if (!explanation.isNullOrBlank() && explanations?.get(norm).orEmpty().isBlank()) {
            missing += "exam relevance"
        }
        return missing
    }

    fun resolveStudentLanguageCode(
        requestedLanguageCode: String,
        appIdOverride: String = appId,
        enforceVisibility: Boolean = true
    ): String {
        val norm = normLang(requestedLanguageCode)
        if (norm == "en") return "en"
        if (enforceVisibility && (
                !isTranslationVisibleToStudent(appIdOverride) ||
                    !com.example.util.MultilingualExamManager.isLanguageVisibleForStudent(appIdOverride, norm)
                )
        ) {
            return "en"
        }
        return if (isTranslationApproved(norm) && hasLocalizedText(norm)) norm else "en"
    }

    fun resolveApprovedVisibleLanguages(
        candidateLanguageCodes: List<String>,
        appIdOverride: String = appId,
        enforceVisibility: Boolean = true
    ): List<String> {
        val result = mutableListOf("en")
        if (enforceVisibility && !isTranslationVisibleToStudent(appIdOverride)) {
            return result
        }
        candidateLanguageCodes
            .map { normLang(it) }
            .filter { it.isNotBlank() && it != "en" }
            .distinct()
            .forEach { code ->
                val visOk = !enforceVisibility ||
                    com.example.util.MultilingualExamManager.isLanguageVisibleForStudent(appIdOverride, code)
                if (visOk && isTranslationApproved(code) && hasLocalizedText(code)) {
                    result.add(code)
                }
            }
        return result
    }

    fun resolveLocalizedTitle(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normLang(languageCode)
        val titles = localizedTitles as Map<String, String>?
        if (norm == "en") return titles?.get("en")?.takeIf { it.isNotBlank() } ?: title
        if (enforceApproval && !isTranslationApproved(norm)) {
            return titles?.get("en")?.takeIf { it.isNotBlank() } ?: title
        }
        return titles?.get(norm)?.takeIf { it.isNotBlank() }
            ?: titles?.get("en")?.takeIf { it.isNotBlank() }
            ?: title
    }

    fun resolveLocalizedSummary(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normLang(languageCode)
        val summaries = localizedSummaries as Map<String, String>?
        if (norm == "en") return summaries?.get("en")?.takeIf { it.isNotBlank() } ?: summary
        if (enforceApproval && !isTranslationApproved(norm)) {
            return summaries?.get("en")?.takeIf { it.isNotBlank() } ?: summary
        }
        return summaries?.get(norm)?.takeIf { it.isNotBlank() }
            ?: summaries?.get("en")?.takeIf { it.isNotBlank() }
            ?: summary
    }

    fun resolveLocalizedContent(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normLang(languageCode)
        val contents = localizedContents as Map<String, String>?
        if (norm == "en") return contents?.get("en")?.takeIf { it.isNotBlank() } ?: content
        if (enforceApproval && !isTranslationApproved(norm)) {
            return contents?.get("en")?.takeIf { it.isNotBlank() } ?: content
        }
        return contents?.get(norm)?.takeIf { it.isNotBlank() }
            ?: contents?.get("en")?.takeIf { it.isNotBlank() }
            ?: content
    }

    fun resolveLocalizedKeyPoints(languageCode: String, enforceApproval: Boolean = true): List<String> {
        val norm = normLang(languageCode)
        val points = localizedKeyPoints as Map<String, List<String>>?
        if (norm == "en") return points?.get("en")?.takeIf { it.isNotEmpty() } ?: keyPoints
        if (enforceApproval && !isTranslationApproved(norm)) {
            return points?.get("en")?.takeIf { it.isNotEmpty() } ?: keyPoints
        }
        return points?.get(norm)?.takeIf { it.isNotEmpty() }
            ?: points?.get("en")?.takeIf { it.isNotEmpty() }
            ?: keyPoints
    }

    fun resolveLocalizedExplanation(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normLang(languageCode)
        if (norm == "en") return explanation.orEmpty()
        if (enforceApproval && !isTranslationApproved(norm)) return explanation.orEmpty()
        val explanations = localizedExplanations as Map<String, String>?
        return explanations?.get(norm)?.takeIf { it.isNotBlank() } ?: explanation.orEmpty()
    }
}

data class SetAppearanceConfig(
    val backgroundColor: String? = null,
    val gradientColors: List<String>? = null,
    val accentColor: String? = null,
    val textColor: String? = null,
    val iconColor: String? = null,
    val iconBackgroundColor: String? = null,
    val borderColor: String? = null,
    val cornerRadiusDp: Int = 16,
    val shadowElevationDp: Int = 2,
    val iconName: String? = null,
    val backgroundPattern: String? = null
)

data class MonthlyMcqSetModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String, // e.g., "Set 1", "Set 2"
    val month: String,
    val year: String,
    val questions: List<Question> = emptyList(),
    val appearanceConfig: SetAppearanceConfig? = null
)

data class CaMediumVersionState(
    val languageCode: String = "",
    val isReady: Boolean = false,
    val isManuallyEdited: Boolean = false,
    val isPublished: Boolean = false,
    val publishedAppIds: List<String> = emptyList(),
    val updatedAt: Long = 0L
)

data class MonthlyCurrentAffairsModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val appId: String = "appsc-group2",
    val mappedAppIds: List<String> = listOf("appsc-group2"),
    val month: String,
    val year: String = "2026",
    val title: String, // e.g., "September 2026 Current Affairs"
    val sets: List<MonthlyMcqSetModel> = emptyList(),
    val questions: List<Question> = emptyList(),
    val importantFacts: List<String> = emptyList(),
    val factItems: List<ImportantFactItem> = emptyList(),
    val quickStudyNotes: List<String> = emptyList(),
    val quickStudySummary: String = "",
    val quickStudyStatus: String = "PUBLISHED", // "PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED"
    val posterBannerText: String = "",
    val posterThemeColorHex: String = "",
    val posters: List<MonthlyPosterItem> = emptyList(),
    val magazine: MonthlyMagazineContent? = null,
    val articles: List<CurrentAffair> = emptyList(),
    val publishedDate: String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date()),
    val isActive: Boolean = true,
    val isArchived: Boolean = false,
    val startDate: String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date()),
    val startTime: String = "00:00",
    val endDate: String = "9999-12-31",
    val endTime: String = "23:59",
    val cardImageUrl: String = "",
    val pdfUrl: String = "",
    val pdfStoragePath: String = "",
    val pdfTitle: String = "",
    val pdfFileSizeBytes: Long = 0L,
    val pdfStatus: String = "PUBLISHED", // "PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED"
    val pdfPublishedDate: String = "",
    val iconName: String = "",
    val navigationTarget: String = "",
    val tenantId: String = "",
    val displayOrder: Int = 0,
    val updatedAt: Long = 0L,
    val isSampleContent: Boolean = false,
    val languageVersions: Map<String, CaMediumVersionState> = emptyMap()
) {
    fun getStatus(
        currentDateStr: String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date()),
        currentTimeStr: String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
    ): PromotionStatus {
        if (!isActive || isArchived) return PromotionStatus.INACTIVE
        val cleanStartDate = startDate.trim()
        if (cleanStartDate.isNotBlank() &&
            (currentDateStr < cleanStartDate || (currentDateStr == cleanStartDate && currentTimeStr < startTime))
        ) {
            return PromotionStatus.SCHEDULED
        }
        // Admin-uploaded content never expires automatically; it stays ACTIVE until an admin disables, archives, edits, or deletes it.
        return PromotionStatus.ACTIVE
    }
}

data class SubscriptionPackage(
    val id: String,
    val appId: String = "appsc-group2",
    val name: String,
    val price: Double,
    val currencySymbol: String = "₹",
    val billingCycle: String = "Monthly",
    val features: List<String> = emptyList(),
    val isPopular: Boolean = false
)

data class TestAttemptHistory(
    val id: String,
    val title: String,
    val scoreText: String,
    val accuracy: String,
    val date: String
)

data class TestResult(
    val id: String,
    val testName: String,
    val totalQuestions: Int,
    val score: Int,
    val percentage: Int,
    val accuracy: String,
    val date: String,
    val appId: String = "",
    val testType: String = ""
)

data class MockTestModel(
    val id: String,
    val appId: String = "appsc-group2",
    val title: String,
    val paperType: String, // "Paper I - GS", "Paper II - AP History & Polity", etc.
    val durationMinutes: Int,
    val totalQuestions: Int,
    val totalMarks: Int,
    val difficulty: String, // "Easy", "Medium", "Hard", "Exam Standard"
    val description: String,
    val isFree: Boolean = true
)

data class StudyNoteModel(
    val id: String,
    val appId: String = "appsc-group2",
    val subjectId: String,
    val title: String,
    val category: String, // "AP Schemes", "History Table", "Act Summary", "Econ Data"
    val readTime: String,
    val content: String,
    val highlights: List<String> = emptyList()
)

enum class UserRole {
    USER, ADMIN
}

data class UserProfileModel(
    val name: String,
    val email: String,
    val phone: String,
    val district: String = "Visakhapatnam",
    val targetExam: String,
    val targetAppId: String = "appsc-group2",
    val preferredLanguage: String,
    val dailyGoalQuestions: Int,
    val streakDays: Int,
    val isProSubscribed: Boolean,
    val proPlanName: String,
    val activatedAt: Long = 0L,
    val expiresAt: Long = 0L,
    val subscriptionSource: String = "DIRECT_PURCHASE",
    val isLoggedIn: Boolean = false,
    val profileImageUrl: String? = null,
    val customProfileImageUrl: String? = null,
    val hasResetToAdminDefault: Boolean = false,
    val activeSessionId: String? = null,
    val isSubscriptionCancelled: Boolean = false,
    val cancellationReason: String? = null,
    val cancellationDetails: String? = null,
    val isPhoneVerified: Boolean = true,
    val isEmailVerified: Boolean = true,
    val role: UserRole = UserRole.USER,
    val firebaseUid: String = "",
    val firebaseAuthTenantId: String = "",
    val firebaseProjectId: String = ""
) {
    /**
     * Resolves the effective profile picture URL following strict priority:
     * 1. User's explicit custom profile picture (never overwritten by Admin default).
     * 2. App's Admin-configured default profile picture.
     * 3. Legacy profileImageUrl (e.g., Google photo) only when the user has not reset to Admin default.
     */
    fun resolveEffectiveProfileImageUrl(adminDefaultUrl: String?): String? {
        val custom = customProfileImageUrl?.trim()?.takeIf { it.isNotBlank() }
        if (custom != null) return custom
        val adminDefault = adminDefaultUrl?.trim()?.takeIf { it.isNotBlank() }
        if (adminDefault != null) return adminDefault
        if (hasResetToAdminDefault) return null
        return profileImageUrl?.trim()?.takeIf { it.isNotBlank() }
    }
}

enum class PromotionStatus {
    ACTIVE, SCHEDULED, EXPIRED, INACTIVE
}

data class PosterBottomHeadlineModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String = "",
    val iconName: String = "TrendingUp",
    val textColorHex: String = "#0F172A",
    val iconColorHex: String = "#D97706",
    val destination: String = "current_affairs",
    val separatorText: String = "•",
    val order: Int = 1,
    val isEnabled: Boolean = true
)

data class PromotionalPosterModel(
    val id: String,
    val appId: String = "appsc-group2",
    val mappedAppIds: List<String> = listOf("appsc-group2"),
    val posterType: String = "Home Screen Poster", // "Home Screen Poster", "Current Affairs Poster", "Subscription Poster", "Exam Update", "Festival Poster", "Announcement", "Promotional Banner", "Study Material Banner"
    val title: String,
    val imageUrl: String,
    val promotionalText: String,
    val ctaText: String = "Claim Offer",
    val offerDetails: String = "",
    val destinationPage: String = "subscription",
    val redirectEnabled: Boolean = true,
    val targetPages: List<String> = listOf("Home Screen", "Subscription Screen"),
    val targetPlans: List<String> = listOf("All Plans"),
    val targetUserTypes: List<String> = listOf("All Users"),
    val startDate: String = "",
    val startTime: String = "00:00",
    val endDate: String = "9999-12-31",
    val endTime: String = "23:59",
    val priorityOrder: Int = 1,
    val isActive: Boolean = true,
    val isSharedMultiApp: Boolean = false,
    val showFooter: Boolean = true,
    val footerBackgroundEnabled: Boolean = true,
    val footerBackgroundColorHex: String = "#0F172A",
    val footerBackgroundOpacity: Double = 1.0,
    val footerGradientEnabled: Boolean = true,
    val footerGradientEndColorHex: String = "#1E293B",
    val footerTextColorHex: String = "#FFFBEB",
    val footerAccentColorHex: String = "#F59E0B",
    val footerButtonTextColorHex: String = "#0F172A",
    val footerBorderColorHex: String = "#D4AF37",
    val footerBorderThicknessDp: Double = 0.0,
    val footerCornerRadiusDp: Double = 0.0,
    val footerPaddingDp: Double = 10.0,
    val showFooterLabel: Boolean = true,
    val showFooterTitle: Boolean = true,
    val showFooterDescription: Boolean = true,
    val showFooterButton: Boolean = true,
    val posterImageBackgroundColorHex: String = "#0F172A",
    val posterImageAspectRatio: String = "AUTO",
    val posterImageAlignment: String = "CENTER",
    val showBottomHeadlines: Boolean = false,
    val bottomHeadlines: List<PosterBottomHeadlineModel> = emptyList(),
    val headlineStripBackgroundColorHex: String = "#FFFDF5",
    val headlineStripBackgroundOpacity: Double = 1.0,
    val headlineSeparatorText: String = "•"
) {
    val hasRedirect: Boolean
        get() = redirectEnabled && !isNoPosterRedirectDestination(destinationPage)

    fun getStatus(
        currentDateStr: String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date()),
        currentTimeStr: String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
    ): PromotionStatus {
        if (!isActive) return PromotionStatus.INACTIVE
        val cleanStartDate = startDate.trim()
        if (cleanStartDate.isNotBlank() &&
            (currentDateStr < cleanStartDate || (currentDateStr == cleanStartDate && currentTimeStr < startTime))
        ) {
            return PromotionStatus.SCHEDULED
        }
        // Admin-uploaded posters and banners remain permanently ACTIVE until an admin explicitly disables, edits, or deletes them.
        return PromotionStatus.ACTIVE
    }
}

fun isNoPosterRedirectDestination(destination: String): Boolean {
    val normalized = destination.trim().lowercase().filter(Char::isLetterOrDigit)
    return normalized.isBlank() ||
        normalized.startsWith("none") ||
        normalized.contains("noredirect") ||
        normalized in setOf("notarget", "noaction", "displayonly")
}

data class SubscriptionPlanModel(
    val id: String,
    val appId: String = "appsc-group2",
    val name: String,
    val price: Double,
    val promotionalPrice: Double? = null,
    val currencySymbol: String = "₹",
    val duration: String = "Monthly",
    val durationDays: Int = 30,
    val features: List<String> = emptyList(),
    val benefits: String = "",
    val introductoryOfferText: String? = null,
    val isPopular: Boolean = false,
    val isActive: Boolean = true
)

data class LoginBgImageModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val url: String,
    val title: String = "",
    val subtitle: String = "",
    val targetScreen: String = "BOTH", // "LOGIN", "OTP", or "BOTH"
    val isEnabled: Boolean = true,
    val order: Int = 0
)

data class LoginQuotationModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val quoteText: String,
    val authorOrSource: String = "",
    val targetScreen: String = "BOTH", // "LOGIN", "OTP", or "BOTH"
    val themeColor: String = "GOLD", // "GOLD", "EMERALD", "SAPPHIRE", "AMBER", "SUNSET", "PURPLE", "LUXURY_CREAM", "SLATE", "CUSTOM_HEX"
    val customBgHex: String = "",
    val customTextHex: String = "",
    val isEnabled: Boolean = true,
    val order: Int = 0
)

data class AppWallpaperModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val url: String = "",
    val screenName: String = "Global Default", // e.g., "Home Screen", "Syllabus Explorer", "Mock Test Series", "Current Affairs", "Saved Questions", "Performance Board", "Topic Sets", "Global Default", "Login Screen", "OTP Screen", "Current Affairs Articles", "Important Facts", "Practice Month MCQs", "Mock Test Generator", "Available Mock Tests", "Legal Pages", "Bookmarked Questions"
    val isEnabled: Boolean = true,
    val order: Int = 0,
    val mappedAppIds: List<String> = emptyList(), // Empty list means "All Apps"
    val updatedAt: Long = 0L
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id,
        "url" to url,
        "screenName" to screenName,
        "isEnabled" to isEnabled,
        "enabled" to isEnabled,
        "order" to order,
        "mappedAppIds" to mappedAppIds.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
        "updatedAt" to if (updatedAt > 0L) updatedAt else System.currentTimeMillis()
    )

    companion object {
        fun fromFirestoreMap(docId: String, data: Map<String, Any?>?): AppWallpaperModel? {
            if (data == null) return null
            val url = (data["url"] as? String).orEmpty().trim()
            if (url.isBlank()) return null
            val enabledValue = when {
                data.containsKey("isEnabled") -> (data["isEnabled"] as? Boolean) ?: true
                data.containsKey("enabled") -> (data["enabled"] as? Boolean) ?: true
                else -> true
            }
            val mappedApps = (data["mappedAppIds"] as? List<*>)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotBlank() } }
                ?.distinct()
                ?: emptyList()
            val updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
            return AppWallpaperModel(
                id = docId.ifBlank { (data["id"] as? String).orEmpty().ifBlank { java.util.UUID.randomUUID().toString() } },
                url = url,
                screenName = (data["screenName"] as? String)?.trim().orEmpty().ifBlank { "Global Default" },
                isEnabled = enabledValue,
                order = (data["order"] as? Number)?.toInt() ?: 0,
                mappedAppIds = mappedApps,
                updatedAt = updatedAt
            )
        }
    }
}

data class LoginHeaderConfigModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    // App targeting
    val targetScope: String = "CURRENT", // "ALL", "SELECTED", "CURRENT"
    val selectedAppIds: List<String> = emptyList(),
    val isEnabled: Boolean = true,
    
    // Header Slogan
    val sloganText: String = "Knowledge is the Path to Success",
    val sloganColorHex: String = "#FFFFFF",
    val sloganFontSizeSp: Int = 15,
    val sloganFontWeight: String = "Bold",
    val sloganBgColorHex: String = "",
    val sloganAlignment: String = "END",
    
    // Header Card Title/Subtitle (empty defaults resolve dynamically from active tenant)
    val cardTitle: String = "",
    val cardSubtitle: String = "",
    val cardBgColorHex: String = "#4C0E4B",
    val cardTitleColorHex: String = "#FDE047",
    val cardSubtitleColorHex: String = "#FFFFFF",
    val cardBorderColorHex: String = "#D4AF37",
    val cardBorderThicknessDp: Int = 2,
    val cardCornerRadiusDp: Int = 24,
    
    // Logo / Kalash
    val logoImageUrl: String = "",
    val logoSizeDp: Int = 66,
    val isLogoEnabled: Boolean = true,
    val logoBgColorHex: String = "#FFFFFF",
    
    // Legacy badge fields retained disabled for schema compatibility
    val badgeText: String = "",
    val badgeBgColorHex: String = "#FFFDF8",
    val badgeTextColorHex: String = "#0F172A",
    val badgeStatusDotColorHex: String = "#16A34A",
    val badgeBorderColorHex: String = "#D4AF37",
    val isBadgeEnabled: Boolean = false,

    // Advanced Login Screen Customization Studio Fields (Backward-Compatible Defaults)
    val useCustomStyling: Boolean = false,
    val showSlogan: Boolean = true,
    val cardDescription: String = "",
    val showDescription: Boolean = false,
    val loginBadgeText: String = "CANDIDATE LOGIN",
    val googleButtonText: String = "Continue with Google",
    val googleOneTapButtonText: String = "Continue with Google (One Tap)",
    val emailButtonText: String = "Login with Email",
    val createAccountButtonText: String = "Create New Account (Sign Up)",
    val forgotPasswordText: String = "Forgot Password?",
    val helpButtonText: String = "Login & Account Help",

    // Typography & Alignment
    val fontFamily: String = "Serif",
    val titleFontSizeSp: Int = 21,
    val subtitleFontSizeSp: Int = 13,
    val descriptionFontSizeSp: Int = 12,
    val buttonFontSizeSp: Int = 15,
    val titleFontWeight: String = "ExtraBold",
    val subtitleFontWeight: String = "Bold",
    val isTitleItalic: Boolean = false,
    val isSloganItalic: Boolean = true,
    val contentAlignment: String = "CENTER", // LEFT, CENTER, RIGHT

    // Header & Login Card Surfaces, Borders & Text Highlights
    val headerInnerBgColorHex: String = "#FCF3E2",
    val headerTitleColorHex: String = "#520935",
    val headerSubtitleColorHex: String = "#520935",
    val descriptionColorHex: String = "#475569",
    val textHighlightBgColorHex: String = "",
    val textHighlightOpacity: Float = 0.0f,
    val loginCardBgColorHex: String = "#FBF3E4",
    val loginCardBorderColorHex: String = "#D4AF37",
    val loginCardCornerRadiusDp: Int = 26,
    val loginBadgeBgColorHex: String = "#FCE4EC",
    val loginBadgeTextColorHex: String = "#520935",

    // Button Styling
    val googleBtnBgColorHex: String = "#FFE8D6",
    val googleBtnTextColorHex: String = "#2B1A12",
    val googleBtnBorderColorHex: String = "#E6C687",
    val emailBtnBgColorHex: String = "#6B114D",
    val emailBtnTextColorHex: String = "#FFFFFF",
    val emailBtnBorderColorHex: String = "#470836",
    val createAccountBtnBgColorHex: String = "#FCE4EC",
    val createAccountBtnTextColorHex: String = "#520935",
    val createAccountBtnBorderColorHex: String = "#520935",
    val buttonBorderThicknessDp: Int = 2,
    val buttonCornerRadiusDp: Int = 26,

    // Screen Background (Solid / Gradient / Image)
    val screenBgType: String = "SOLID", // SOLID, GRADIENT, IMAGE
    val screenBgColorHex: String = "#F37000",
    val screenBgGradientEndHex: String = "#F59E0B",
    val screenBgImageUrl: String = "",
    val screenBgOverlayColorHex: String = "#000000",
    val screenBgOverlayOpacity: Float = 0.15f,

    // Spacing & Padding
    val sectionSpacingDp: Int = 10,
    val cardPaddingHorizontalDp: Int = 18,
    val cardPaddingVerticalDp: Int = 14,

    // Current Login Screen carousel
    val isCarouselEnabled: Boolean = true,
    val carouselHeightDp: Int = 216,
    val carouselAutoScrollMs: Long = 5000L
)

data class DynamicThemeConfigModel(
    val id: String = java.util.UUID.randomUUID().toString(),
    val appId: String = "appsc-group2",
    
    // Sets Cards
    val setsBgColorHex: String = "#FFC000",
    val setsBorderColorHex: String = "#D4AF37",
    val setsTextColorHex: String = "#0F172A",
    val setsBadgeBgColorHex: String = "#F59E0B",
    
    // Subtopics Cards (Synchronized with Sets Cards default colour scheme)
    val subtopicsBgColorHex: String = "#FFC000",
    val subtopicsBorderColorHex: String = "#D4AF37",
    val subtopicsTitleColorHex: String = "#0F172A",
    val subtopicsSubtitleColorHex: String = "#0F172A",
    val subtopicsProgressBarTrackColorHex: String = "#FFFDF5",
    val subtopicsProgressBarFillColorHex: String = "#2E7D32",
    val subtopicsStatusBadgeColorHex: String = "#F59E0B",
    val subtopicsButtonColorHex: String = "#FFFFFF",
    
    // Monthly Cards
    val monthlyCardBgColorHex: String = "#F3F4F6",
    val monthlyCardBorderColorHex: String = "#E5E7EB",
    val monthlyCardTitleColorHex: String = "#1F2937",
    val monthlyCardBadgeColorHex: String = "#6B7280",
    val monthlyCardIconColorHex: String = "#4B5563",
    
    // Login Screen
    val loginScreenBgColorHex: String = "#F37000",
    val loginHeaderBgColorHex: String = "#4C0E4B",
    val loginHeaderTitleColorHex: String = "#FDE047",
    val loginHeaderSubtitleColorHex: String = "#FFFFFF",
    val loginCardBgColorHex: String = "#FCF6E8",
    val loginGoogleButtonBgColorHex: String = "#FFFDF9",
    val loginEmailButtonBgColorHex: String = "#6E1E62",
    val loginCreateAccountButtonBgColorHex: String = "#FEF6F6",
    val loginFooterBgColorHex: String = "#FCF5E5",
    val loginBorderColorHex: String = "#D4AF37",
    
    // Admin Management
    val targetScope: String = "ALL", // "ALL", "SELECTED", "CURRENT"
    val selectedAppIds: List<String> = emptyList(),
    val isEnabled: Boolean = true
)

/**
 * Enforces one consistent content-source type across an Exam App's Subject -> Unit -> Topic hierarchy.
 */
enum class ExamContentSourceModel(
    val value: String,
    val displayName: String,
    val shortBadge: String,
    val description: String
) {
    JSON(
        value = "JSON",
        displayName = "Model A – Entirely JSON",
        shortBadge = "JSON",
        description = "Subjects, Units, and Topics use structured MCQ JSON files with Sets & Subtopics."
    ),
    PDF(
        value = "PDF",
        displayName = "Model B – Entirely PDF",
        shortBadge = "PDF",
        description = "Subjects, Units, and Topics use PDF learning materials that open directly on tap."
    ),
    URL(
        value = "URL",
        displayName = "Model C – Entirely Website URL",
        shortBadge = "URL",
        description = "Subjects, Units, and Topics use verified external Website URLs that open directly on tap."
    );

    companion object {
        fun fromString(raw: String?): ExamContentSourceModel {
            return when (raw?.trim()?.uppercase()) {
                "PDF" -> PDF
                "URL", "WEBSITE", "WEBSITE_URL", "WEB_URL" -> URL
                else -> JSON
            }
        }
    }
}

/** Saved linked-page snapshot used for admin version restore. */
data class LinkedPageVersion(
    val id: String = "",
    val savedAt: Long = 0L,
    val title: String = "",
    val summary: String = "",
    val content: String = "",
    val localizedTitles: Map<String, String> = emptyMap(),
    val localizedSummaries: Map<String, String> = emptyMap(),
    val localizedContents: Map<String, String> = emptyMap(),
    val articleImages: List<String> = emptyList(),
    val reviewStatus: String = "DRAFT",
    val isPublished: Boolean = false,
    val publicationStatus: String = "DRAFT"
)

data class DiscoveredSubLink(
    val url: String = "",
    val normalizedUrl: String = "",
    val title: String = "",
    val anchorText: String = "",
    val path: String = "",
    val isSelected: Boolean = true,
    val linkedArticleId: String = "",
    val extractionStatus: String = "DISCOVERED",
    val errorMessage: String = "",
    val depth: Int = 1,
    val discoveredFromUrl: String = "",
    val discoveredFromTitle: String = ""
)

/**
 * External Website URL content associated with a Subject, Unit, or Topic.
 * Linked pages use the same model with a linked_page_ ID and reviewStatus gate.
 */
data class WebUrlContentModel(
    val id: String = "",
    val appId: String = "appsc-group2",
    val subjectId: String = "",
    val unitId: String = "", // Empty if configured at Subject level
    val topicId: String = "", // Empty if configured at Subject or Unit level
    val title: String = "",
    val url: String = "",
    val normalizedUrl: String = "",
    val sourceHost: String = "",
    val isHttps: Boolean = true,
    val isPublished: Boolean = true,
    val uploadedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val tenantId: String = "",
    val validationStatus: String = "VALID",
    val publicationStatus: String = if (isPublished) "PUBLISHED" else "DRAFT",
    val summary: String = "",
    val content: String = "",
    val articleImages: List<String> = emptyList(),
    val authorName: String = "",
    val publishedDate: String = "",
    val sourceWebsiteName: String = "",
    val localizedTitles: Map<String, String> = emptyMap(),
    val localizedSummaries: Map<String, String> = emptyMap(),
    val localizedContents: Map<String, String> = emptyMap(),
    val approvedLanguages: Map<String, Boolean> = mapOf("en" to true),
    val translationStatuses: Map<String, String> = emptyMap(),
    val translationErrors: Map<String, String> = emptyMap(),
    val translationRejectionNotes: Map<String, String> = emptyMap(),
    val translationHidden: Boolean = false,
    val hiddenAppIdsForTranslation: List<String> = emptyList(),
    val sourceContentHash: String = "",
    val fetchedAt: Long = 0L,
    val hiddenFromAppIds: List<String> = emptyList(),
    val publishedTranslationsAt: Map<String, Long> = emptyMap(),
    val isPartialExtraction: Boolean = false,
    val extractionWarning: String = "",
    val reviewStatus: String = "APPROVED",
    val versionHistory: List<LinkedPageVersion> = emptyList(),
    val parentUrlId: String = "",
    val parentUrl: String = "",
    val discoveredSubLinks: List<DiscoveredSubLink> = emptyList(),
    val parentSubLinkDepth: Int = 0,
    val discoveredFromUrl: String = "",
    val discoveredFromTitle: String = ""
) {
    val isSubLink: Boolean get() = parentUrlId.isNotBlank()
    val isSubjectLevel: Boolean get() = unitId.isBlank() && topicId.isBlank()
    val isUnitLevel: Boolean get() = unitId.isNotBlank() && topicId.isBlank()
    val isTopicLevel: Boolean get() = topicId.isNotBlank()
    val contentLevel: ContentLevel
        get() = when {
            isTopicLevel -> ContentLevel.TOPIC
            isUnitLevel -> ContentLevel.UNIT
            else -> ContentLevel.SUBJECT
        }

    private fun normLang(languageCode: String): String =
        normalizeTranslationLanguageCode(languageCode)

    fun isVisibleInApp(targetAppId: String): Boolean {
        if (!isPublished) return false
        val cleanTarget = targetAppId.trim().lowercase(java.util.Locale.ROOT)
        val hidden = (hiddenFromAppIds as List<String>?)?.map { it.trim().lowercase(java.util.Locale.ROOT) }.orEmpty()
        return cleanTarget.isBlank() || cleanTarget !in hidden
    }

    fun isApprovedForStudent(): Boolean =
        reviewStatus.trim().equals("APPROVED", ignoreCase = true)

    fun createVersionSnapshot(): LinkedPageVersion = LinkedPageVersion(
        id = "linked_page_version_${System.currentTimeMillis()}",
        savedAt = System.currentTimeMillis(),
        title = title,
        summary = summary,
        content = content,
        localizedTitles = localizedTitles,
        localizedSummaries = localizedSummaries,
        localizedContents = localizedContents,
        articleImages = articleImages,
        reviewStatus = reviewStatus,
        isPublished = isPublished,
        publicationStatus = publicationStatus
    )

    fun isTranslationVisibleToStudent(appIdOverride: String = appId): Boolean {
        if (translationHidden) return false
        val hiddenApps = (hiddenAppIdsForTranslation as List<String>?)
            ?.map { it.trim().lowercase(java.util.Locale.ROOT) }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        if (hiddenApps.isEmpty()) return true
        val targetApp = appIdOverride.trim().lowercase(java.util.Locale.ROOT)
        return "*" !in hiddenApps && (targetApp.isBlank() || targetApp !in hiddenApps)
    }

    fun resolvedTranslationError(languageCode: String): String {
        val norm = normLang(languageCode)
        val errors = translationErrors as Map<String, String>?
        return errors?.get(norm)?.trim().orEmpty()
    }

    fun resolvedRejectionNote(languageCode: String): String {
        val norm = normLang(languageCode)
        val notes = translationRejectionNotes as Map<String, String>?
        return notes?.get(norm)?.trim().orEmpty()
    }

    fun resolvedTranslationStatus(languageCode: String): TranslationWorkflowStatus {
        val norm = normLang(languageCode)
        if (norm == "en") {
            return if ((approvedLanguages as Map<String, Boolean>?)?.get("en") == false) {
                TranslationWorkflowStatus.PENDING_VERIFICATION
            } else {
                TranslationWorkflowStatus.APPROVED
            }
        }
        val statuses = translationStatuses as Map<String, String>?
        val approvals = approvedLanguages as Map<String, Boolean>?
        val raw = statuses?.get(norm)?.trim()?.uppercase(java.util.Locale.ROOT)
        return when (raw) {
            TranslationWorkflowStatus.FAILED.code, "ERROR" -> TranslationWorkflowStatus.FAILED
            TranslationWorkflowStatus.REJECTED.code -> TranslationWorkflowStatus.REJECTED
            TranslationWorkflowStatus.TRANSLATION_PROCESSING.code -> TranslationWorkflowStatus.TRANSLATION_PROCESSING
            TranslationWorkflowStatus.PENDING_TRANSLATION.code ->
                if (hasLocalizedText(norm)) TranslationWorkflowStatus.PENDING_VERIFICATION
                else TranslationWorkflowStatus.PENDING_TRANSLATION
            TranslationWorkflowStatus.TRANSLATION_COMPLETED.code ->
                if (approvals?.get(norm) == true && hasLocalizedText(norm)) TranslationWorkflowStatus.APPROVED
                else TranslationWorkflowStatus.TRANSLATION_COMPLETED
            TranslationWorkflowStatus.APPROVED.code, "VERIFIED" -> {
                if (approvals?.get(norm) == true && hasLocalizedText(norm)) {
                    TranslationWorkflowStatus.APPROVED
                } else {
                    TranslationWorkflowStatus.PENDING_VERIFICATION
                }
            }
            TranslationWorkflowStatus.PENDING_VERIFICATION.code, "PENDING", "DRAFT" -> {
                if (approvals?.get(norm) == true && hasLocalizedText(norm)) {
                    TranslationWorkflowStatus.APPROVED
                } else {
                    TranslationWorkflowStatus.PENDING_VERIFICATION
                }
            }
            else -> when {
                approvals?.get(norm) == true && hasLocalizedText(norm) ->
                    TranslationWorkflowStatus.APPROVED
                resolvedTranslationError(norm).isNotBlank() ->
                    TranslationWorkflowStatus.FAILED
                resolvedRejectionNote(norm).isNotBlank() ->
                    TranslationWorkflowStatus.REJECTED
                hasLocalizedText(norm) ->
                    TranslationWorkflowStatus.PENDING_VERIFICATION
                else -> TranslationWorkflowStatus.PENDING_TRANSLATION
            }
        }
    }

    fun isTranslationApproved(languageCode: String): Boolean {
        val norm = normLang(languageCode)
        val approvals = approvedLanguages as Map<String, Boolean>?
        if (norm == "en") return approvals?.get("en") ?: true
        if (resolvedTranslationStatus(norm) == TranslationWorkflowStatus.REJECTED ||
            resolvedTranslationStatus(norm) == TranslationWorkflowStatus.FAILED
        ) {
            return false
        }
        return approvals?.get(norm) == true && hasLocalizedText(norm)
    }

    fun hasLocalizedText(languageCode: String): Boolean {
        val norm = normLang(languageCode)
        if (norm == "en") {
            return title.isNotBlank() || summary.orEmpty().isNotBlank() || content.orEmpty().isNotBlank()
        }
        val contents = localizedContents as Map<String, String>?
        return !contents?.get(norm).isNullOrBlank()
    }

    fun resolveStudentLanguageCode(
        requestedLanguageCode: String,
        appIdOverride: String = appId,
        enforceVisibility: Boolean = true
    ): String {
        val norm = normLang(requestedLanguageCode)
        if (norm == "en") return "en"
        if (enforceVisibility && (
                !isTranslationVisibleToStudent(appIdOverride) ||
                    !com.example.util.MultilingualExamManager.isLanguageVisibleForStudent(appIdOverride, norm)
                )
        ) {
            return "en"
        }
        return if (isTranslationApproved(norm) && hasLocalizedText(norm)) norm else "en"
    }

    fun resolveApprovedVisibleLanguages(
        candidateLanguageCodes: List<String>,
        appIdOverride: String = appId,
        enforceVisibility: Boolean = true
    ): List<String> {
        val result = mutableListOf("en")
        if (enforceVisibility && !isTranslationVisibleToStudent(appIdOverride)) {
            return result
        }
        candidateLanguageCodes
            .map { normLang(it) }
            .filter { it.isNotBlank() && it != "en" }
            .distinct()
            .forEach { code ->
                val visOk = !enforceVisibility ||
                    com.example.util.MultilingualExamManager.isLanguageVisibleForStudent(appIdOverride, code)
                if (visOk && isTranslationApproved(code) && hasLocalizedText(code)) {
                    result.add(code)
                }
            }
        return result
    }

    fun resolveLocalizedTitle(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normLang(languageCode)
        val titles = localizedTitles as Map<String, String>?
        if (norm == "en") return titles?.get("en")?.takeIf { it.isNotBlank() } ?: title
        if (enforceApproval && !isTranslationApproved(norm)) {
            return titles?.get("en")?.takeIf { it.isNotBlank() } ?: title
        }
        return titles?.get(norm)?.takeIf { it.isNotBlank() }
            ?: titles?.get("en")?.takeIf { it.isNotBlank() }
            ?: title
    }

    fun resolveLocalizedSummary(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normLang(languageCode)
        val baseSummary = (summary as String?).orEmpty()
        val summaries = localizedSummaries as Map<String, String>?
        if (norm == "en") return summaries?.get("en")?.takeIf { it.isNotBlank() } ?: baseSummary
        if (enforceApproval && !isTranslationApproved(norm)) {
            return summaries?.get("en")?.takeIf { it.isNotBlank() } ?: baseSummary
        }
        return summaries?.get(norm)?.takeIf { it.isNotBlank() }
            ?: summaries?.get("en")?.takeIf { it.isNotBlank() }
            ?: baseSummary
    }

    fun resolveLocalizedContent(languageCode: String, enforceApproval: Boolean = true): String {
        val norm = normLang(languageCode)
        val baseContent = (content as String?).orEmpty()
        val contents = localizedContents as Map<String, String>?
        if (norm == "en") return contents?.get("en")?.takeIf { it.isNotBlank() } ?: baseContent
        if (enforceApproval && !isTranslationApproved(norm)) {
            return contents?.get("en")?.takeIf { it.isNotBlank() } ?: baseContent
        }
        return contents?.get(norm)?.takeIf { it.isNotBlank() }
            ?: contents?.get("en")?.takeIf { it.isNotBlank() }
            ?: baseContent
    }
}

data class ContentSourceMigrationReport(
    val appId: String,
    val currentModel: ExamContentSourceModel,
    val targetModel: ExamContentSourceModel,
    val existingMcqsCount: Int = 0,
    val existingPdfsCount: Int = 0,
    val existingUrlsCount: Int = 0,
    val requiresConfirmation: Boolean = false,
    val migratedSuccess: Boolean = false,
    val message: String = ""
) {
    val hasExistingContent: Boolean
        get() = existingMcqsCount > 0 || existingPdfsCount > 0 || existingUrlsCount > 0
}



