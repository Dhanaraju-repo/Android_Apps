package com.example.model

/**
 * Models supporting the upgraded Current Affairs User Experience and
 * Advanced Current Affairs Management Department in the Admin Panel.
 *
 * Poster Magazine and Monthly PDF are strictly modeled as independent
 * content structures so their files, metadata, and navigation never collide.
 */

data class MonthlyPosterItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val imageUrl: String = "",
    val storagePath: String = "",
    val title: String = "",
    val caption: String = "",
    val month: String = "",
    val year: String = "2026",
    val displayOrder: Int = 0,
    val status: String = "PUBLISHED", // "PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED"
    val scheduledDate: String = "",
    val scheduledTime: String = "00:00",
    val themeColorHex: String = "#059669",
    val navigationDestination: String = "POSTER_MAGAZINE",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class MonthlyMagazineSection(
    val id: String = java.util.UUID.randomUUID().toString(),
    val heading: String = "",
    val body: String = "",
    val imageUrl: String = "",
    val displayOrder: Int = 0
)

data class MonthlyMagazineContent(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String = "",
    val subtitle: String = "",
    val coverImageUrl: String = "",
    val magazinePdfUrl: String = "",
    val magazineStoragePath: String = "",
    val magazineFileSizeBytes: Long = 0L,
    val editorialSummary: String = "",
    val sections: List<MonthlyMagazineSection> = emptyList(),
    val status: String = "DRAFT", // "PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED"
    val scheduledDate: String = "",
    val scheduledTime: String = "00:00",
    val publishedDate: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun hasContent(): Boolean =
        magazinePdfUrl.isNotBlank() ||
            editorialSummary.isNotBlank() ||
            sections.any { it.heading.isNotBlank() || it.body.isNotBlank() || it.imageUrl.isNotBlank() }
}

data class ImportantFactItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String = "",
    val text: String = "",
    val details: String = "",
    val category: String = "National",
    val isHighlighted: Boolean = false,
    val source: String = "",
    val month: String = "",
    val year: String = "2026",
    val displayOrder: Int = 0,
    val status: String = "PUBLISHED", // "PUBLISHED", "DRAFT", "SCHEDULED", "ARCHIVED"
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ArticleAttachment(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "",
    val url: String = "",
    val storagePath: String = "",
    val mimeType: String = "application/pdf",
    val sizeBytes: Long = 0L
)

data class ArticleImageItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val url: String = "",
    val storagePath: String = "",
    val caption: String = "",
    val altText: String = "",
    val dimensions: String = "",
    val format: String = "JPEG", // JPEG, PNG, WEBP
    val sizeBytes: Long = 0L,
    val displayOrder: Int = 0,
    val localizedCaptions: Map<String, String> = emptyMap()
)

data class ArticleVersionSnapshot(
    val versionNumber: Int = 1,
    val title: String = "",
    val summary: String = "",
    val content: String = "",
    val category: String = "",
    val keyPoints: List<String> = emptyList(),
    val savedAt: Long = System.currentTimeMillis(),
    val savedBy: String = "Admin"
)

data class CurrentAffairsAuditLog(
    val id: String = java.util.UUID.randomUUID().toString(),
    val appId: String = "",
    val action: String = "", // e.g., "PUBLISH_ARTICLE", "UPLOAD_MONTHLY_PDF", "RESTORE_VERSION"
    val targetType: String = "", // "POSTER", "MAGAZINE", "ARTICLE", "FACT", "MCQ", "MONTHLY_PDF", "QUICK_STUDY", "CONFIG"
    val targetId: String = "",
    val targetTitle: String = "",
    val actorEmail: String = "Admin",
    val timestamp: Long = System.currentTimeMillis(),
    val details: String = ""
)

data class CurrentAffairsDepartmentConfig(
    val appId: String = "",
    val latestArticlesLimit: Int = 20,
    val featuredArticleIds: List<String> = emptyList(),
    val hiddenArticleIds: List<String> = emptyList(),
    val customArticleOrder: List<String> = emptyList(),
    val categories: List<String> = DEFAULT_CA_CATEGORIES,
    val accentColorHex: String = "#059669",
    val iconStyle: String = "ROUNDED", // "ROUNDED", "FILLED", "OUTLINED"
    val showPosterSection: Boolean = true,
    val showArticlesCard: Boolean = true,
    val showImportantFactsCard: Boolean = true,
    val showPracticeMcqsCard: Boolean = true,
    val showMonthlyPdfCard: Boolean = true,
    val showLatestArticlesSection: Boolean = true,
    val showQuickStudySection: Boolean = true,
    val sectionNavigationTargets: Map<String, String> = mapOf(
        "POSTER" to "POSTER_MAGAZINE",
        "ARTICLES" to "ARTICLES_LIST",
        "FACTS" to "FACTS_LIST",
        "MCQS" to "PRACTICE_MCQS",
        "MONTHLY_PDF" to "PDF_VIEWER",
        "QUICK_STUDY" to "QUICK_STUDY"
    ),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        val DEFAULT_CA_CATEGORIES = listOf(
            "AP Current Affairs",
            "National",
            "International",
            "Economy",
            "Polity",
            "Science & Technology",
            "Environment",
            "Sports",
            "Schemes",
            "Defence",
            "Reports & Indexes",
            "Awards & Honours"
        )
    }
}
