package com.example.util

import android.content.Context
import com.example.data.SampleData
import com.example.model.ArticleVersionSnapshot
import com.example.model.CurrentAffair
import com.example.model.CurrentAffairsAuditLog
import com.example.model.CurrentAffairsDepartmentConfig
import com.example.model.ImportantFactItem
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMagazineContent
import com.example.model.MonthlyPosterItem
import com.example.model.PromotionStatus
import com.example.model.Question
import com.example.model.TranslationWorkflowStatus
import com.example.model.normalizeTranslationLanguageCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Pure domain logic and cloud-confirmed persistence coordinator for the
 * Current Affairs User Screens and Advanced Admin Management Department.
 *
 * Guarantees:
 * - Never reports success before cloud persistence confirms (Result.isSuccess).
 * - Supports automatic retry & failure recovery.
 * - Strictly isolates Monthly Poster Magazine from Monthly PDF.
 * - Filters out drafts, archived items, and future scheduled items on user screens.
 */
object CurrentAffairsDepartmentEngine {

    private const val PREFS_AUTOSAVE = "ca_department_autosave_v1"

    val MONTHS_LIST = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    data class ValidationResult(
        val isValid: Boolean,
        val errors: List<String> = emptyList(),
        val warnings: List<String> = emptyList()
    )

    data class DuplicateReport(
        val hasDuplicates: Boolean,
        val matchingIds: List<String> = emptyList(),
        val message: String = ""
    )

    fun currentDateStr(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun currentTimeStr(): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date())

    fun normalizeText(input: String): String =
        input.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun monthSortKey(month: String, year: String): Int {
        val y = year.trim().toIntOrNull() ?: 2026
        val mIdx = MONTHS_LIST.indexOfFirst { it.equals(month.trim(), ignoreCase = true) }
            .takeIf { it >= 0 } ?: 0
        return y * 100 + (mIdx + 1)
    }

    /**
     * Sorts monthly editions strictly newest-first (descending year/month) so the latest
     * available month always appears first on the left and previous months follow chronologically.
     */
    fun sortEditionsNewestFirst(editions: List<MonthlyCurrentAffairsModel>): List<MonthlyCurrentAffairsModel> =
        editions.sortedWith(
            compareByDescending<MonthlyCurrentAffairsModel> { monthSortKey(it.month, it.year) }
                .thenBy { it.displayOrder }
                .thenByDescending { it.updatedAt }
        )

    /**
     * Sorts articles strictly latest-published-first (descending publication date, then updatedAt).
     */
    fun sortArticlesLatestFirst(articles: List<CurrentAffair>): List<CurrentAffair> =
        articles.sortedWith(
            compareByDescending<CurrentAffair> { it.publishedDate.trim() }
                .thenByDescending { it.updatedAt }
                .thenBy { it.displayOrder }
        )

    /**
     * Builds the ordered list of category filter pills for the Articles screen.
     * Always starts with "All" as default, followed by core exam categories and any
     * additional Admin-configured or article-present categories.
     */
    fun resolveAvailableCategories(
        articles: List<CurrentAffair>,
        config: CurrentAffairsDepartmentConfig = CurrentAffairsDepartmentConfig()
    ): List<String> {
        val coreOrder = listOf(
            "AP Current Affairs",
            "National",
            "Economy",
            "Science & Technology",
            "Environment"
        )
        val ordered = LinkedHashSet<String>()
        ordered.add("All")
        coreOrder.forEach { ordered.add(it) }
        config.categories.map { it.trim() }.filter { it.isNotBlank() }.forEach { ordered.add(it) }
        articles.map { it.category.trim() }.filter { it.isNotBlank() }.forEach { ordered.add(it) }
        return ordered.toList()
    }

    // =========================================================================
    // 1. USER VISIBILITY & SCHEDULING RESOLVERS
    // =========================================================================

    fun isStatusLiveForUsers(
        status: String,
        isArchived: Boolean = false,
        scheduledDate: String = "",
        scheduledTime: String = "00:00",
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): Boolean {
        if (isArchived) return false
        val normalized = status.trim().uppercase(Locale.US)
        if (normalized == "DRAFT" || normalized == "ARCHIVED" || normalized == "UNPUBLISHED") {
            return false
        }
        if (normalized == "SCHEDULED") {
            if (scheduledDate.isBlank()) return false
            return nowDate > scheduledDate || (nowDate == scheduledDate && nowTime >= scheduledTime.ifBlank { "00:00" })
        }
        return normalized == "PUBLISHED" || normalized.isBlank()
    }

    fun isEditionVisibleToUsers(
        edition: MonthlyCurrentAffairsModel,
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): Boolean {
        if (!edition.isActive || edition.isArchived) return false
        return edition.getStatus(nowDate, nowTime) == PromotionStatus.ACTIVE
    }

    fun isArticleVisibleToUsers(
        article: CurrentAffair,
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): Boolean = isStatusLiveForUsers(
        status = article.status,
        isArchived = article.isArchived,
        scheduledDate = article.scheduledDate,
        scheduledTime = article.scheduledTime,
        nowDate = nowDate,
        nowTime = nowTime
    )

    fun isMonthlyPdfVisibleToUsers(
        edition: MonthlyCurrentAffairsModel,
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): Boolean {
        if (!isEditionVisibleToUsers(edition, nowDate, nowTime)) return false
        if (edition.pdfUrl.isBlank()) return false
        return isStatusLiveForUsers(edition.pdfStatus, isArchived = edition.isArchived, nowDate = nowDate, nowTime = nowTime)
    }

    fun isMagazineVisibleToUsers(
        edition: MonthlyCurrentAffairsModel,
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): Boolean {
        if (!isEditionVisibleToUsers(edition, nowDate, nowTime)) return false
        val mag = edition.magazine ?: return false
        if (!mag.hasContent()) return false
        return isStatusLiveForUsers(
            status = mag.status,
            scheduledDate = mag.scheduledDate,
            scheduledTime = mag.scheduledTime,
            nowDate = nowDate,
            nowTime = nowTime
        )
    }

    fun isQuickStudyVisibleToUsers(
        edition: MonthlyCurrentAffairsModel,
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): Boolean {
        if (!isEditionVisibleToUsers(edition, nowDate, nowTime)) return false
        if (edition.quickStudySummary.isBlank() && edition.quickStudyNotes.isEmpty()) return false
        return isStatusLiveForUsers(edition.quickStudyStatus, isArchived = edition.isArchived, nowDate = nowDate, nowTime = nowTime)
    }

    fun resolveVisiblePostersForEdition(
        edition: MonthlyCurrentAffairsModel,
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): List<MonthlyPosterItem> {
        if (!isEditionVisibleToUsers(edition, nowDate, nowTime)) return emptyList()
        val explicit = edition.posters
            .filter { p ->
                isStatusLiveForUsers(
                    status = p.status,
                    scheduledDate = p.scheduledDate,
                    scheduledTime = p.scheduledTime,
                    nowDate = nowDate,
                    nowTime = nowTime
                )
            }
            .sortedWith(compareBy<MonthlyPosterItem> { it.displayOrder }.thenByDescending { it.updatedAt })
        if (explicit.isNotEmpty()) return explicit

        // Backward-compatible fallback if an edition has a legacy poster banner/cardImageUrl
        if (edition.cardImageUrl.isNotBlank() || edition.posterBannerText.isNotBlank() || isMagazineVisibleToUsers(edition, nowDate, nowTime)) {
            return listOf(
                MonthlyPosterItem(
                    id = "legacy-poster-${edition.id}",
                    imageUrl = edition.cardImageUrl,
                    title = edition.title.ifBlank { "${edition.month} ${edition.year}" },
                    caption = edition.posterBannerText,
                    month = edition.month,
                    year = edition.year,
                    status = "PUBLISHED",
                    themeColorHex = edition.posterThemeColorHex.ifBlank { "#059669" }
                )
            )
        }
        return emptyList()
    }

    /**
     * Resolves structured Important Facts for an edition, upgrading legacy string-list facts seamlessly.
     */
    fun resolveFactsForEdition(
        edition: MonthlyCurrentAffairsModel,
        onlyPublishedForUsers: Boolean = true,
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): List<ImportantFactItem> {
        val base = if (edition.factItems.isNotEmpty()) {
            edition.factItems
        } else {
            edition.importantFacts.mapIndexed { idx, text ->
                ImportantFactItem(
                    id = "legacy-fact-${edition.id}-$idx",
                    title = "",
                    text = text,
                    details = "",
                    category = "General",
                    month = edition.month,
                    year = edition.year,
                    displayOrder = idx,
                    status = "PUBLISHED"
                )
            }
        }
        val filtered = if (onlyPublishedForUsers) {
            base.filter { isStatusLiveForUsers(it.status, nowDate = nowDate, nowTime = nowTime) }
        } else {
            base
        }
        return filtered.sortedWith(
            compareByDescending<ImportantFactItem> { it.isHighlighted }
                .thenBy { it.displayOrder }
                .thenByDescending { it.updatedAt }
        )
    }

    private fun isHiddenExternalOrLinkedArticle(article: CurrentAffair): Boolean =
        article.isExternalArticle ||
            article.articleType.equals(ExternalArticleUtils.ARTICLE_TYPE_EXTERNAL, ignoreCase = true) ||
            article.navigationTarget.equals("EXTERNAL_READER", ignoreCase = true) ||
            article.id.startsWith("linked_article_", ignoreCase = true)

    fun filterStandaloneArticlesForStudents(articles: List<CurrentAffair>): List<CurrentAffair> =
        articles.filter { !isHiddenExternalOrLinkedArticle(it) }

    /**
     * Combines standalone articles + embedded edition articles, deduplicating by ID,
     * filtering to published live articles, honoring Admin featured/hidden/custom-order config,
     * and returning up to [limit] (default 20) for the Current Affairs Home "Latest Articles" feed.
     */
    fun resolvePublishedArticlesForUsers(
        standaloneArticles: List<CurrentAffair>,
        editions: List<MonthlyCurrentAffairsModel>,
        config: CurrentAffairsDepartmentConfig = CurrentAffairsDepartmentConfig(),
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): List<CurrentAffair> {
        val byId = LinkedHashMap<String, CurrentAffair>()
        standaloneArticles.forEach { art ->
            if (isArticleVisibleToUsers(art, nowDate, nowTime) &&
                !isHiddenExternalOrLinkedArticle(art)
            ) {
                byId[art.id] = art
            }
        }
        editions.forEach { edition ->
            if (isEditionVisibleToUsers(edition, nowDate, nowTime)) {
                edition.articles.forEach { art ->
                    if (!byId.containsKey(art.id) &&
                        isArticleVisibleToUsers(art, nowDate, nowTime) &&
                        !isHiddenExternalOrLinkedArticle(art)
                    ) {
                        byId[art.id] = art
                    }
                }
            }
        }

        val featuredSet = config.featuredArticleIds.toSet()
        val orderMap = config.customArticleOrder.withIndex().associate { it.value to it.index }

        return byId.values.sortedWith(
            compareByDescending<CurrentAffair> { it.isFeatured || featuredSet.contains(it.id) }
                .thenBy { orderMap[it.id] ?: Int.MAX_VALUE }
                .thenByDescending { it.publishedDate }
                .thenByDescending { it.updatedAt }
                .thenBy { it.displayOrder }
        )
    }

    fun resolvePublishedArticlesForMonth(
        standaloneArticles: List<CurrentAffair>,
        editions: List<MonthlyCurrentAffairsModel>,
        month: String,
        year: String,
        config: CurrentAffairsDepartmentConfig = CurrentAffairsDepartmentConfig(),
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr()
    ): List<CurrentAffair> {
        val allPublished = resolvePublishedArticlesForUsers(
            standaloneArticles = standaloneArticles,
            editions = editions,
            config = config,
            nowDate = nowDate,
            nowTime = nowTime
        )
        return sortArticlesLatestFirst(
            allPublished.filter {
                it.month.trim().equals(month.trim(), ignoreCase = true) &&
                    it.year.trim() == year.trim()
            }
        )
    }

    fun resolveLatestArticlesForHome(
        standaloneArticles: List<CurrentAffair>,
        editions: List<MonthlyCurrentAffairsModel>,
        config: CurrentAffairsDepartmentConfig = CurrentAffairsDepartmentConfig(),
        nowDate: String = currentDateStr(),
        nowTime: String = currentTimeStr(),
        selectedMonth: String? = null,
        selectedYear: String? = null
    ): List<CurrentAffair> {
        val hiddenSet = config.hiddenArticleIds.toSet()
        val limit = config.latestArticlesLimit.coerceIn(1, 50)
        val base = if (!selectedMonth.isNullOrBlank() && !selectedYear.isNullOrBlank()) {
            resolvePublishedArticlesForMonth(
                standaloneArticles = standaloneArticles,
                editions = editions,
                month = selectedMonth,
                year = selectedYear,
                config = config,
                nowDate = nowDate,
                nowTime = nowTime
            )
        } else {
            sortArticlesLatestFirst(
                resolvePublishedArticlesForUsers(
                    standaloneArticles = standaloneArticles,
                    editions = editions,
                    config = config,
                    nowDate = nowDate,
                    nowTime = nowTime
                )
            )
        }
        return base
            .filterNot { hiddenSet.contains(it.id) }
            .take(limit)
    }

    // =========================================================================
    // 2. VALIDATION, DUPLICATE DETECTION, VERSIONING & BULK IMPORT
    // =========================================================================

    fun validateArticle(article: CurrentAffair): ValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        if (article.title.trim().length < 5) {
            errors.add("Article title must be at least 5 characters.")
        }
        if (article.content.trim().length < 20) {
            errors.add("Article body must be at least 20 characters.")
        }
        if (article.month.isBlank() || article.year.isBlank()) {
            errors.add("Month and year are required.")
        }
        if (article.status.equals("SCHEDULED", ignoreCase = true) && article.scheduledDate.isBlank()) {
            errors.add("Scheduled articles must include a scheduled publish date (YYYY-MM-DD).")
        }
        if (article.summary.isBlank()) {
            warnings.add("SEO summary is blank — adding a concise 1–2 line summary improves readability.")
        }
        return ValidationResult(errors.isEmpty(), errors, warnings)
    }

    fun validatePoster(poster: MonthlyPosterItem): ValidationResult {
        val errors = mutableListOf<String>()
        if (poster.title.isBlank() && poster.imageUrl.isBlank()) {
            errors.add("Provide at least a poster title or upload a poster image.")
        }
        if (poster.status.equals("SCHEDULED", ignoreCase = true) && poster.scheduledDate.isBlank()) {
            errors.add("Scheduled poster requires a publish date.")
        }
        return ValidationResult(errors.isEmpty(), errors)
    }

    fun validateMagazine(magazine: MonthlyMagazineContent): ValidationResult {
        val errors = mutableListOf<String>()
        if (magazine.title.isBlank()) {
            errors.add("Magazine title is required.")
        }
        if (!magazine.hasContent()) {
            errors.add("Upload a separate Magazine PDF or add editorial summary/sections.")
        }
        return ValidationResult(errors.isEmpty(), errors)
    }

    fun validateFact(fact: ImportantFactItem): ValidationResult {
        val errors = mutableListOf<String>()
        if (fact.text.trim().length < 6) {
            errors.add("Important fact text must be at least 6 characters.")
        }
        return ValidationResult(errors.isEmpty(), errors)
    }

    fun findDuplicateArticles(
        candidate: CurrentAffair,
        existing: List<CurrentAffair>
    ): DuplicateReport {
        val normTitle = normalizeText(candidate.title)
        if (normTitle.isBlank()) return DuplicateReport(false)
        val matches = existing.filter {
            it.id != candidate.id &&
                !it.isArchived &&
                normalizeText(it.title) == normTitle
        }
        return if (matches.isEmpty()) {
            DuplicateReport(false)
        } else {
            DuplicateReport(
                hasDuplicates = true,
                matchingIds = matches.map { it.id },
                message = "Duplicate article title detected (${matches.size} existing match${if (matches.size > 1) "es" else ""})."
            )
        }
    }

    fun findDuplicateFacts(
        candidateText: String,
        existingFacts: List<ImportantFactItem>,
        excludeId: String = ""
    ): DuplicateReport {
        val norm = normalizeText(candidateText)
        if (norm.isBlank()) return DuplicateReport(false)
        val matches = existingFacts.filter {
            it.id != excludeId && normalizeText(it.text) == norm
        }
        return if (matches.isEmpty()) {
            DuplicateReport(false)
        } else {
            DuplicateReport(
                hasDuplicates = true,
                matchingIds = matches.map { it.id },
                message = "Duplicate fact already exists in this month."
            )
        }
    }

    fun findDuplicateMcqQuestions(questions: List<Question>): DuplicateReport {
        val seen = mutableMapOf<String, String>()
        val dupIds = mutableListOf<String>()
        questions.forEach { q ->
            val norm = normalizeText(q.questionText)
            if (norm.isNotBlank()) {
                if (seen.containsKey(norm)) {
                    dupIds.add(q.id)
                } else {
                    seen[norm] = q.id
                }
            }
        }
        return if (dupIds.isEmpty()) {
            DuplicateReport(false)
        } else {
            DuplicateReport(
                hasDuplicates = true,
                matchingIds = dupIds,
                message = "${dupIds.size} duplicate question stem(s) found."
            )
        }
    }

    fun appendArticleVersion(
        existing: CurrentAffair?,
        updated: CurrentAffair,
        savedBy: String = "Admin"
    ): CurrentAffair {
        val history = existing?.versionHistory?.toMutableList() ?: updated.versionHistory.toMutableList()
        if (existing != null && (existing.title != updated.title || existing.content != updated.content || existing.summary != updated.summary)) {
            val nextVer = (history.maxOfOrNull { it.versionNumber } ?: 0) + 1
            history.add(
                0,
                ArticleVersionSnapshot(
                    versionNumber = nextVer,
                    title = existing.title,
                    summary = existing.summary,
                    content = existing.content,
                    category = existing.category,
                    keyPoints = existing.keyPoints,
                    savedAt = System.currentTimeMillis(),
                    savedBy = savedBy
                )
            )
        }
        return updated.copy(
            versionHistory = history.take(15),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun restoreArticleVersion(
        current: CurrentAffair,
        snapshot: ArticleVersionSnapshot,
        restoredBy: String = "Admin"
    ): CurrentAffair {
        val archivedCurrent = appendArticleVersion(current, current.copy(title = snapshot.title), savedBy = restoredBy)
        return archivedCurrent.copy(
            title = snapshot.title,
            summary = snapshot.summary,
            content = snapshot.content,
            category = snapshot.category.ifBlank { current.category },
            keyPoints = snapshot.keyPoints,
            updatedAt = System.currentTimeMillis()
        )
    }

    /**
     * Parses bulk facts from either a JSON array of objects/strings or newline-delimited lines.
     * Automatically skips duplicate entries relative to [existingFacts].
     */
    fun parseBulkFacts(
        rawInput: String,
        month: String,
        year: String,
        defaultCategory: String,
        existingFacts: List<ImportantFactItem>
    ): Pair<List<ImportantFactItem>, Int> {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return emptyList<ImportantFactItem>() to 0
        val parsed = mutableListOf<ImportantFactItem>()
        var skippedDuplicates = 0
        val seenNorms = existingFacts.map { normalizeText(it.text) }.toMutableSet()
        var orderCursor = (existingFacts.maxOfOrNull { it.displayOrder } ?: -1) + 1

        fun acceptItem(title: String, text: String, details: String, category: String, highlighted: Boolean, source: String) {
            val cleanText = text.trim()
            if (cleanText.length < 4) return
            val norm = normalizeText(cleanText)
            if (seenNorms.contains(norm)) {
                skippedDuplicates++
                return
            }
            seenNorms.add(norm)
            parsed.add(
                ImportantFactItem(
                    id = "fact-${UUID.randomUUID().toString().take(10)}",
                    title = title.trim(),
                    text = cleanText,
                    details = details.trim(),
                    category = category.trim().ifBlank { defaultCategory },
                    isHighlighted = highlighted,
                    source = source.trim(),
                    month = month,
                    year = year,
                    displayOrder = orderCursor++,
                    status = "PUBLISHED"
                )
            )
        }

        if (trimmed.startsWith("[")) {
            try {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val elem = arr.get(i)
                    if (elem is String) {
                        acceptItem("", elem, "", defaultCategory, false, "")
                    } else if (elem is org.json.JSONObject) {
                        acceptItem(
                            title = elem.optString("title", ""),
                            text = elem.optString("text", elem.optString("fact", "")),
                            details = elem.optString("details", elem.optString("explanation", "")),
                            category = elem.optString("category", defaultCategory),
                            highlighted = elem.optBoolean("isHighlighted", elem.optBoolean("highlight", false)),
                            source = elem.optString("source", "")
                        )
                    }
                }
                return parsed to skippedDuplicates
            } catch (_: Exception) {
                // Fall back to line-based parsing
            }
        }

        trimmed.lines()
            .map { it.trim().removePrefix("•").removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotBlank() }
            .forEach { line ->
                val parts = line.split("|").map { it.trim() }
                when {
                    parts.size >= 3 -> acceptItem(parts[0], parts[1], parts.getOrElse(2) { "" }, parts.getOrElse(3) { defaultCategory }, false, "")
                    parts.size == 2 -> acceptItem(parts[0], parts[1], "", defaultCategory, false, "")
                    else -> acceptItem("", line, "", defaultCategory, false, "")
                }
            }
        return parsed to skippedDuplicates
    }

    // =========================================================================
    // 3. AUTOSAVE DRAFTS (PER-TENANT LOCAL RECOVERY)
    // =========================================================================

    fun saveArticleAutosaveDraft(
        context: Context,
        appId: String,
        title: String,
        summary: String,
        content: String,
        category: String,
        tagsCsv: String,
        keyPointsRaw: String
    ) {
        val prefs = context.getSharedPreferences(PREFS_AUTOSAVE, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("${appId}_article_title", title)
            .putString("${appId}_article_summary", summary)
            .putString("${appId}_article_content", content)
            .putString("${appId}_article_category", category)
            .putString("${appId}_article_tags", tagsCsv)
            .putString("${appId}_article_keypoints", keyPointsRaw)
            .putLong("${appId}_article_saved_at", System.currentTimeMillis())
            .apply()
    }

    data class ArticleAutosaveDraft(
        val title: String,
        val summary: String,
        val content: String,
        val category: String,
        val tagsCsv: String,
        val keyPointsRaw: String,
        val savedAt: Long
    )

    fun loadArticleAutosaveDraft(context: Context, appId: String): ArticleAutosaveDraft? {
        val prefs = context.getSharedPreferences(PREFS_AUTOSAVE, Context.MODE_PRIVATE)
        val savedAt = prefs.getLong("${appId}_article_saved_at", 0L)
        if (savedAt <= 0L) return null
        val title = prefs.getString("${appId}_article_title", "").orEmpty()
        val content = prefs.getString("${appId}_article_content", "").orEmpty()
        if (title.isBlank() && content.isBlank()) return null
        return ArticleAutosaveDraft(
            title = title,
            summary = prefs.getString("${appId}_article_summary", "").orEmpty(),
            content = content,
            category = prefs.getString("${appId}_article_category", "AP Current Affairs").orEmpty(),
            tagsCsv = prefs.getString("${appId}_article_tags", "").orEmpty(),
            keyPointsRaw = prefs.getString("${appId}_article_keypoints", "").orEmpty(),
            savedAt = savedAt
        )
    }

    fun clearArticleAutosaveDraft(context: Context, appId: String) {
        val prefs = context.getSharedPreferences(PREFS_AUTOSAVE, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("${appId}_article_title")
            .remove("${appId}_article_summary")
            .remove("${appId}_article_content")
            .remove("${appId}_article_category")
            .remove("${appId}_article_tags")
            .remove("${appId}_article_keypoints")
            .remove("${appId}_article_saved_at")
            .apply()
    }

    // =========================================================================
    // 4. CLOUD-CONFIRMED PERSISTENCE WITH RETRY & AUDIT LOGGING
    // =========================================================================

    /**
     * Executes [cloudOperation] up to [maxRetries] times with short exponential backoff.
     * ONLY invokes [onLocalCommit] after cloud persistence confirms `Result.isSuccess`.
     * Never reports success before cloud confirmation.
     */
    suspend fun <T> executeCloudConfirmed(
        maxRetries: Int = 2,
        cloudOperation: suspend () -> Result<T>,
        onLocalCommit: (T) -> Unit
    ): Result<T> {
        var lastFailure: Throwable? = null
        val attempts = maxRetries.coerceAtLeast(1)
        for (attempt in 1..attempts) {
            val result = try {
                cloudOperation()
            } catch (e: Exception) {
                Result.failure(e)
            }
            if (result.isSuccess) {
                val value = result.getOrThrow()
                onLocalCommit(value)
                return result
            }
            lastFailure = result.exceptionOrNull()
            if (attempt < attempts) {
                delay(350L * attempt)
            }
        }
        return Result.failure(lastFailure ?: Exception("Cloud persistence failed. Please retry."))
    }

    suspend fun saveMonthlyEditionConfirmed(
        edition: MonthlyCurrentAffairsModel,
        auditAction: String,
        targetType: String,
        details: String = "",
        cloudWriter: suspend (MonthlyCurrentAffairsModel) -> Result<Unit> = {
            FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestoreAndAwait(it)
        }
    ): Result<Unit> {
        val stamped = edition.copy(
            importantFacts = if (edition.factItems.isNotEmpty()) {
                edition.factItems.filter { it.status.equals("PUBLISHED", ignoreCase = true) }.map { it.text }
            } else {
                edition.importantFacts
            },
            updatedAt = System.currentTimeMillis()
        )
        return executeCloudConfirmed(
            cloudOperation = { cloudWriter(stamped) },
            onLocalCommit = {
                SampleData.upsertMonthlyCurrentAffairsLocalOnly(stamped)
                recordLocalAndCloudAudit(
                    appId = stamped.appId,
                    action = auditAction,
                    targetType = targetType,
                    targetId = stamped.id,
                    targetTitle = stamped.title.ifBlank { "${stamped.month} ${stamped.year}" },
                    details = details
                )
            }
        )
    }

    suspend fun deleteMonthlyEditionConfirmed(
        edition: MonthlyCurrentAffairsModel,
        cloudDeleter: suspend (String, String) -> Result<Unit> = { id, appId ->
            FirebaseSyncManager.deleteMonthlyCurrentAffairsFromFirestoreAndAwait(id, appId)
        }
    ): Result<Unit> {
        return executeCloudConfirmed(
            cloudOperation = { cloudDeleter(edition.id, edition.appId) },
            onLocalCommit = {
                SampleData.deleteMonthlyCurrentAffairsLocalOnly(edition.id)
                recordLocalAndCloudAudit(
                    appId = edition.appId,
                    action = "DELETE_EDITION",
                    targetType = "EDITION",
                    targetId = edition.id,
                    targetTitle = edition.title.ifBlank { "${edition.month} ${edition.year}" },
                    details = "Deleted monthly edition ${edition.month} ${edition.year}"
                )
            }
        )
    }

    suspend fun saveArticleConfirmed(
        article: CurrentAffair,
        auditAction: String = "UPSERT_ARTICLE",
        details: String = "",
        cloudWriter: suspend (CurrentAffair) -> Result<Unit> = {
            FirebaseSyncManager.syncCurrentAffairsArticleToFirestoreAndAwait(it)
        }
    ): Result<Unit> {
        val validatedArticle = markIncompleteApprovedTranslations(article)
        val existing = SampleData.currentAffairsState.find { it.id == validatedArticle.id }
        val versioned = appendArticleVersion(existing, validatedArticle)
        return executeCloudConfirmed(
            cloudOperation = { cloudWriter(versioned) },
            onLocalCommit = {
                SampleData.upsertCurrentAffairLocalOnly(versioned)
                recordLocalAndCloudAudit(
                    appId = versioned.appId,
                    action = auditAction,
                    targetType = "ARTICLE",
                    targetId = versioned.id,
                    targetTitle = versioned.title,
                    details = details.ifBlank { "Status: ${versioned.status} • ${versioned.month} ${versioned.year}" }
                )
            }
        )
    }

    private fun markIncompleteApprovedTranslations(article: CurrentAffair): CurrentAffair {
        val approvals = (article.approvedLanguages as Map<String, Boolean>?)?.toMutableMap()
            ?: mutableMapOf("en" to true)
        val statuses = (article.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (article.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        var changed = false
        approvals.filter { (language, approved) ->
            approved &&
                normalizeTranslationLanguageCode(language) != "en" &&
                !LanguagePolicyEngine.isRemovedLegacyLanguage(language)
        }.keys.forEach { language ->
            val check = UrlArticleContentEngine.validateCurrentAffairTranslationAccuracy(article, language)
            if (!check.isValid) {
                approvals[language] = false
                statuses[language] = TranslationWorkflowStatus.INCOMPLETE.code
                errors[language] = check.errorMessage.ifBlank { "Translation is incomplete." }
                changed = true
            }
        }
        return if (changed) {
            article.copy(
                approvedLanguages = approvals,
                translationStatuses = statuses,
                translationErrors = errors
            )
        } else article
    }

    suspend fun deleteArticleConfirmed(
        article: CurrentAffair,
        cloudDeleter: suspend (String, String) -> Result<Unit> = { id, appId ->
            FirebaseSyncManager.deleteCurrentAffairsArticleFromFirestoreAndAwait(id, appId)
        }
    ): Result<Unit> {
        return executeCloudConfirmed(
            cloudOperation = { cloudDeleter(article.id, article.appId) },
            onLocalCommit = {
                SampleData.deleteCurrentAffairLocalOnly(article.id)
                recordLocalAndCloudAudit(
                    appId = article.appId,
                    action = "DELETE_ARTICLE",
                    targetType = "ARTICLE",
                    targetId = article.id,
                    targetTitle = article.title,
                    details = "Permanently removed article"
                )
            }
        )
    }

    /**
     * Cloud-confirmed save for a manually curated External Article URL.
     * Strictly enforces:
     * 1. Valid manual metadata & http/https URL (zero scraping, empty body content).
     * 2. Per-tenant canonical URL deduplication (local + live Firestore check).
     * 3. Audit trail logging after cloud confirmation.
     */
    suspend fun saveExternalArticleConfirmed(
        article: CurrentAffair,
        auditAction: String = "UPSERT_EXTERNAL_ARTICLE",
        details: String = "",
        duplicateChecker: suspend (appId: String, normalizedUrl: String, excludeId: String?) -> Boolean = { appId, normUrl, excludeId ->
            FirebaseSyncManager.hasDuplicateExternalArticleUrlInFirestore(appId, normUrl, excludeId)
        },
        cloudWriter: suspend (CurrentAffair) -> Result<Unit> = {
            FirebaseSyncManager.syncCurrentAffairsArticleToFirestoreAndAwait(it)
        }
    ): Result<Unit> {
        val requestedAppId = article.appId.trim()
        val isAllAppsTarget = requestedAppId.equals("ALL", ignoreCase = true) ||
            article.mappedAppIds.any { it.equals("ALL", ignoreCase = true) }
        val targetAppId = if (isAllAppsTarget) {
            SampleData.currentActiveAppId.value.ifBlank { "andhra-pradesh-appsc-group-2" }
        } else {
            requestedAppId.ifBlank { SampleData.currentActiveAppId.value }
        }
        val effectiveContentHash = (article.sourceContentHash as String?).orEmpty().ifBlank {
            if (article.content.isNotBlank() && ExternalArticleUtils.isValidHttpUrl(article.externalUrl)) {
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest("${article.externalUrl.trim()}|${article.content.trim()}".toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                    .take(32)
            } else ""
        }
        val effectiveFetchedAt = if (article.fetchedAt > 0L) {
            article.fetchedAt
        } else if (article.content.isNotBlank() && ExternalArticleUtils.isValidHttpUrl(article.externalUrl)) {
            System.currentTimeMillis()
        } else 0L
        val sanitized = ExternalArticleUtils.buildExternalArticleRecord(
            id = article.id,
            appId = targetAppId,
            title = article.title,
            externalUrl = article.externalUrl,
            sourceWebsiteName = article.sourceWebsiteName,
            category = article.category,
            language = article.language,
            month = article.month,
            year = article.year,
            publishedDate = article.publishedDate,
            status = article.status,
            summary = article.summary,
            thumbnailUrl = article.imageUrl.orEmpty(),
            existingUpdatedAt = System.currentTimeMillis(),
            localizedTitles = article.localizedTitles as Map<String, String>? ?: emptyMap(),
            localizedSummaries = article.localizedSummaries as Map<String, String>? ?: emptyMap(),
            approvedLanguages = article.approvedLanguages as Map<String, Boolean>? ?: mapOf("en" to true),
            translationStatuses = article.translationStatuses as Map<String, String>? ?: emptyMap(),
            translationErrors = article.translationErrors as Map<String, String>? ?: emptyMap(),
            translationRejectionNotes = article.translationRejectionNotes as Map<String, String>? ?: emptyMap(),
            content = article.content,
            localizedContents = article.localizedContents as Map<String, String>? ?: emptyMap(),
            articleImages = (article.articleImages as List<String>?).orEmpty(),
            translationHidden = article.translationHidden,
            hiddenAppIdsForTranslation = (article.hiddenAppIdsForTranslation as List<String>?).orEmpty(),
            sourceContentHash = effectiveContentHash,
            fetchedAt = effectiveFetchedAt,
            publishedTranslationsAt = (article.publishedTranslationsAt as Map<String, Long>?).orEmpty()
        ).copy(
            authorName = article.authorName,
            articleImageItems = article.articleImageItems,
            discoveredSubLinks = article.discoveredSubLinks,
            isPartialExtraction = article.isPartialExtraction,
            extractionWarning = article.extractionWarning,
            appId = if (isAllAppsTarget) "ALL" else targetAppId,
            mappedAppIds = if (isAllAppsTarget) listOf("ALL") else article.mappedAppIds.ifEmpty { listOf(targetAppId) }
        )

        val validation = ExternalArticleUtils.validateExternalArticle(sanitized)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.errors.joinToString("\n")))
        }

        val localDuplicate = ExternalArticleUtils.findDuplicateExternalUrlInTenant(
            candidateUrl = sanitized.externalUrl,
            appId = targetAppId,
            existingArticles = SampleData.currentAffairsState,
            excludeArticleId = sanitized.id
        )
        if (localDuplicate.hasDuplicates) {
            return Result.failure(IllegalArgumentException(localDuplicate.message))
        }

        val remoteDuplicate = duplicateChecker(targetAppId, sanitized.normalizedExternalUrl, sanitized.id)
        if (remoteDuplicate) {
            return Result.failure(
                IllegalArgumentException("An external article with this URL already exists in this app.")
            )
        }

        return executeCloudConfirmed(
            cloudOperation = { cloudWriter(sanitized) },
            onLocalCommit = {
                SampleData.upsertCurrentAffairLocalOnly(sanitized)
                recordLocalAndCloudAudit(
                    appId = sanitized.appId,
                    action = auditAction,
                    targetType = "EXTERNAL_ARTICLE",
                    targetId = sanitized.id,
                    targetTitle = sanitized.title,
                    details = details.ifBlank {
                        "Source: ${sanitized.sourceWebsiteName} • ${sanitized.status} • ${sanitized.month} ${sanitized.year}"
                    }
                )
            }
        )
    }

    suspend fun deleteExternalArticleConfirmed(
        article: CurrentAffair,
        cloudDeleter: suspend (String, String) -> Result<Unit> = { id, appId ->
            FirebaseSyncManager.deleteCurrentAffairsArticleFromFirestoreAndAwait(id, appId)
        }
    ): Result<Unit> {
        return executeCloudConfirmed(
            cloudOperation = { cloudDeleter(article.id, article.appId) },
            onLocalCommit = {
                UrlArticleContentEngine.clearCachedArticleAndTranslations(
                    context = SampleData.getAppContext(),
                    rawUrl = article.externalUrl.ifBlank { article.sourceUrl.orEmpty() },
                    contentHash = (article.sourceContentHash as String?).orEmpty()
                )
                SampleData.deleteCurrentAffairLocalOnly(article.id)
                ContentFileRegistryEngine.registryRevision.intValue += 1
                recordLocalAndCloudAudit(
                    appId = article.appId,
                    action = "DELETE_EXTERNAL_ARTICLE",
                    targetType = "EXTERNAL_ARTICLE",
                    targetId = article.id,
                    targetTitle = article.title,
                    details = "Removed external article (${article.sourceWebsiteName}) & associated cached translations"
                )
            }
        )
    }

    suspend fun saveDepartmentConfigConfirmed(
        config: CurrentAffairsDepartmentConfig,
        cloudWriter: suspend (String, CurrentAffairsDepartmentConfig) -> Result<Unit> = { appId, cfg ->
            FirebaseSyncManager.syncCurrentAffairsDepartmentConfigAndAwait(appId, cfg)
        }
    ): Result<Unit> {
        val targetAppId = config.appId.ifBlank { SampleData.currentActiveAppId.value }
        val stamped = config.copy(appId = targetAppId, updatedAt = System.currentTimeMillis())
        return executeCloudConfirmed(
            cloudOperation = { cloudWriter(targetAppId, stamped) },
            onLocalCommit = {
                SampleData.upsertCurrentAffairsDepartmentConfigLocal(stamped)
                recordLocalAndCloudAudit(
                    appId = targetAppId,
                    action = "UPDATE_CONFIG",
                    targetType = "CONFIG",
                    targetId = "current_affairs_department",
                    targetTitle = "Current Affairs Settings",
                    details = "Latest limit=${stamped.latestArticlesLimit}, Featured=${stamped.featuredArticleIds.size}"
                )
            }
        )
    }

    /**
     * Seeds realistic APPSC Group-2 sample content (editions, posters, magazines, articles,
     * facts, 10-question MCQ sets, quick study notes, and monthly PDFs) strictly in
     * UNPUBLISHED / DRAFT state (`isSampleContent = true`, `isActive = false`, `status = "DRAFT"`).
     * Never becomes visible to users until an Admin explicitly verifies and publishes it.
     */
    suspend fun seedUnpublishedSamplePackConfirmed(
        appId: String,
        editionWriter: suspend (MonthlyCurrentAffairsModel) -> Result<Unit> = {
            FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestoreAndAwait(it)
        },
        articleWriter: suspend (CurrentAffair) -> Result<Unit> = {
            FirebaseSyncManager.syncCurrentAffairsArticleToFirestoreAndAwait(it)
        }
    ): Result<Pair<Int, Int>> {
        val bundle = CurrentAffairsSampleContentFactory.buildUnpublishedAppscGroup2SamplePack(appId)
        var syncedEditions = 0
        var syncedArticles = 0
        var lastError: Throwable? = null

        bundle.editions.forEach { edition ->
            val res = saveMonthlyEditionConfirmed(
                edition = edition,
                auditAction = "SEED_SAMPLE_EDITION",
                targetType = "EDITION",
                details = "Loaded unpublished APPSC Group-2 sample edition (${edition.month} ${edition.year})",
                cloudWriter = editionWriter
            )
            if (res.isSuccess) syncedEditions++ else lastError = res.exceptionOrNull()
        }

        bundle.articles.forEach { article ->
            val res = saveArticleConfirmed(
                article = article,
                auditAction = "SEED_SAMPLE_ARTICLE",
                details = "Loaded unpublished sample article (${article.category})",
                cloudWriter = articleWriter
            )
            if (res.isSuccess) syncedArticles++ else lastError = res.exceptionOrNull()
        }

        return if (syncedEditions == bundle.editions.size && syncedArticles == bundle.articles.size) {
            Result.success(syncedEditions to syncedArticles)
        } else {
            Result.failure(
                lastError ?: IllegalStateException(
                    "Partially synced sample pack ($syncedEditions/${bundle.editions.size} editions, $syncedArticles/${bundle.articles.size} articles)."
                )
            )
        }
    }

    /**
     * Publishes, unpublishes, or archives a monthly edition along with its nested posters,
     * magazine, facts, PDF, Quick Study, and associated month articles after cloud confirmation.
     */
    suspend fun updateMonthlyEditionBundleLifecycleConfirmed(
        edition: MonthlyCurrentAffairsModel,
        monthArticles: List<CurrentAffair>,
        publish: Boolean,
        archive: Boolean = false,
        editionWriter: suspend (MonthlyCurrentAffairsModel) -> Result<Unit> = {
            FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestoreAndAwait(it)
        },
        articleWriter: suspend (CurrentAffair) -> Result<Unit> = {
            FirebaseSyncManager.syncCurrentAffairsArticleToFirestoreAndAwait(it)
        }
    ): Result<Unit> {
        val updatedEdition = CurrentAffairsSampleContentFactory.applyEditionLifecycle(
            edition = edition,
            publish = publish,
            archive = archive
        )
        val actionName = when {
            archive -> "ARCHIVE_EDITION"
            publish -> "PUBLISH_EDITION"
            else -> "UNPUBLISH_EDITION"
        }
        val editionRes = saveMonthlyEditionConfirmed(
            edition = updatedEdition,
            auditAction = actionName,
            targetType = "EDITION",
            details = "${edition.month} ${edition.year} -> $actionName",
            cloudWriter = editionWriter
        )
        if (editionRes.isFailure) return editionRes

        val targetArticleStatus = when {
            archive -> "ARCHIVED"
            publish -> "PUBLISHED"
            else -> "DRAFT"
        }
        monthArticles.forEach { art ->
            saveArticleConfirmed(
                article = art.copy(
                    status = targetArticleStatus,
                    isArchived = archive,
                    updatedAt = System.currentTimeMillis()
                ),
                auditAction = actionName,
                details = "Synced with ${edition.month} ${edition.year} lifecycle ($targetArticleStatus)",
                cloudWriter = articleWriter
            )
        }
        return Result.success(Unit)
    }

    private fun recordLocalAndCloudAudit(
        appId: String,
        action: String,
        targetType: String,
        targetId: String,
        targetTitle: String,
        details: String
    ) {
        val actor = try {
            FirebaseSyncManager.auth.currentUser?.email ?: "Admin"
        } catch (_: Exception) {
            "Admin"
        }
        val entry = CurrentAffairsAuditLog(
            id = "audit-${UUID.randomUUID().toString().take(12)}",
            appId = appId.ifBlank { SampleData.currentActiveAppId.value },
            action = action,
            targetType = targetType,
            targetId = targetId,
            targetTitle = targetTitle,
            actorEmail = actor,
            timestamp = System.currentTimeMillis(),
            details = details
        )
        SampleData.appendCurrentAffairsAuditLogLocal(entry)
        try {
            FirebaseSyncManager.masterSyncScope.launch {
                FirebaseSyncManager.logCurrentAffairsAuditAndAwait(entry.appId, entry)
            }
        } catch (_: Exception) {
            // Non-blocking audit telemetry
        }
    }
}
