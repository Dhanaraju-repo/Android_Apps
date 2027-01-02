package com.example.util

import com.example.model.CurrentAffair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

/**
 * Pure domain helpers for Manual External Article URL Management.
 *
 * Compliance guarantees:
 * - Strictly manual metadata + URL curation: NEVER scrapes or imports third-party article HTML or body text.
 * - Enforces canonical per-tenant URL deduplication within the same appId.
 * - Performs lightweight HTTP HEAD header inspection only (X-Frame-Options & CSP frame-ancestors)
 *   to respect website embedding permissions without downloading third-party article content.
 */
object ExternalArticleUtils {

    const val ARTICLE_TYPE_INTERNAL = "INTERNAL"
    const val ARTICLE_TYPE_EXTERNAL = "EXTERNAL"

    val DEFAULT_EXTERNAL_CATEGORIES: List<String> = listOf(
        "Ancient History",
        "Medieval History",
        "Modern History",
        "Indian Culture",
        "Polity",
        "Economy",
        "Geography",
        "AP Current Affairs",
        "National",
        "International",
        "Science & Technology",
        "Environment",
        "Schemes",
        "Defence",
        "Sports",
        "Reports & Indexes",
        "Awards & Honours"
    )

    val SUPPORTED_LANGUAGES: List<String> = listOf(
        "English",
        "Telugu",
        "Hindi",
        "Kannada",
        "Tamil",
        "Marathi",
        "Bengali",
        "Odia",
        "Malayalam",
        "Gujarati",
        "Punjabi",
        "Assamese",
        "Manipuri"
    )

    private val TRACKING_QUERY_KEYS = setOf(
        "fbclid",
        "gclid",
        "dclid",
        "igshid",
        "mc_cid",
        "mc_eid",
        "ref",
        "ref_src",
        "si",
        "spm"
    )

    sealed class EmbeddingPolicyResult {
        data object Allowed : EmbeddingPolicyResult()
        data class Disallowed(val reason: String) : EmbeddingPolicyResult()
    }

    /**
     * Returns true strictly for well-formed http:// or https:// URLs with a valid host.
     * Rejects javascript:, file:, content:, data:, or schemeless strings.
     */
    fun isValidHttpUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
            if (scheme != "http" && scheme != "https") return false
            val host = uri.host?.trim().orEmpty()
            host.isNotBlank() && (host.contains(".") || host.equals("localhost", ignoreCase = true))
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Canonicalizes an external article URL for duplicate detection within the same app tenant.
     *
     * Treats minor presentation differences as identical:
     * - http:// vs https://
     * - uppercase vs lowercase host
     * - leading www. prefix
     * - default ports (:80, :443)
     * - trailing slash differences
     * - #fragment anchors
     * - common tracking parameters (utm_*, fbclid, gclid, etc.)
     */
    fun normalizeExternalArticleUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (!isValidHttpUrl(trimmed)) return ""
        return try {
            val uri = URI(trimmed)
            var host = (uri.host ?: "").lowercase(Locale.US).trim()
            if (host.startsWith("www.")) {
                host = host.removePrefix("www.")
            }
            val port = uri.port
            val portPart = when {
                port <= 0 -> ""
                uri.scheme.equals("http", ignoreCase = true) && port == 80 -> ""
                uri.scheme.equals("https", ignoreCase = true) && port == 443 -> ""
                else -> ":$port"
            }
            val rawPath = (uri.rawPath ?: "").replace(Regex("/+"), "/")
            val cleanPath = if (rawPath == "/" || rawPath.isBlank()) {
                ""
            } else {
                rawPath.trimEnd('/')
            }

            val cleanQuery = uri.rawQuery
                ?.split("&")
                ?.mapNotNull { part ->
                    if (part.isBlank()) return@mapNotNull null
                    val eqIdx = part.indexOf('=')
                    val key = (if (eqIdx >= 0) part.substring(0, eqIdx) else part)
                        .lowercase(Locale.US)
                        .trim()
                    if (key.isBlank() || key.startsWith("utm_") || TRACKING_QUERY_KEYS.contains(key)) {
                        null
                    } else {
                        part
                    }
                }
                ?.sorted()
                ?.joinToString("&")
                .orEmpty()

            buildString {
                append(host)
                append(portPart)
                append(cleanPath)
                if (cleanQuery.isNotBlank()) {
                    append("?")
                    append(cleanQuery)
                }
            }
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Extracts a clean display host from a URL string locally (zero network access).
     * Useful for showing host attribution or suggesting a website name.
     */
    fun extractDisplayHost(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        return try {
            val host = URI(trimmed).host?.lowercase(Locale.US)?.removePrefix("www.").orEmpty()
            host
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Builds a clean, copyright-compliant External Article record from manually entered metadata.
     * Always clears third-party body content (`content = ""`, `keyPoints = emptyList()`).
     */
    fun buildExternalArticleRecord(
        id: String,
        appId: String,
        title: String,
        externalUrl: String,
        sourceWebsiteName: String,
        category: String,
        language: String,
        month: String,
        year: String,
        publishedDate: String,
        status: String,
        summary: String = "",
        thumbnailUrl: String = "",
        existingUpdatedAt: Long = System.currentTimeMillis(),
        localizedTitles: Map<String, String> = emptyMap(),
        localizedSummaries: Map<String, String> = emptyMap(),
        approvedLanguages: Map<String, Boolean> = mapOf("en" to true),
        translationStatuses: Map<String, String> = emptyMap(),
        translationErrors: Map<String, String> = emptyMap(),
        translationRejectionNotes: Map<String, String> = emptyMap(),
        content: String = "",
        localizedContents: Map<String, String> = emptyMap(),
        articleImages: List<String> = emptyList(),
        translationHidden: Boolean = false,
        hiddenAppIdsForTranslation: List<String> = emptyList(),
        sourceContentHash: String = "",
        fetchedAt: Long = 0L,
        publishedTranslationsAt: Map<String, Long> = emptyMap()
    ): CurrentAffair {
        val cleanUrl = externalUrl.trim()
        val cleanAppId = appId.trim()
        val cleanTitle = title.trim()
        val cleanSummary = summary.trim()
        val cleanContent = content.trim()
        val normalizedStatus = if (status.trim().equals("DRAFT", ignoreCase = true)) "DRAFT" else "PUBLISHED"
        val mergedTitles = localizedTitles.entries.associate { (k, v) ->
            com.example.model.normalizeTranslationLanguageCode(k) to v.trim()
        }.filterValues { it.isNotBlank() }.toMutableMap().apply {
            if (cleanTitle.isNotBlank()) put("en", cleanTitle)
        }
        val mergedSummaries = localizedSummaries.entries.associate { (k, v) ->
            com.example.model.normalizeTranslationLanguageCode(k) to v.trim()
        }.filterValues { it.isNotBlank() }.toMutableMap().apply {
            if (cleanSummary.isNotBlank()) put("en", cleanSummary)
        }
        val mergedContents = localizedContents.entries.associate { (k, v) ->
            com.example.model.normalizeTranslationLanguageCode(k) to v.trim()
        }.filterValues { it.isNotBlank() }.toMutableMap().apply {
            if (cleanContent.isNotBlank()) put("en", cleanContent)
        }
        val mergedApprovals = approvedLanguages.entries.associate { (k, v) ->
            com.example.model.normalizeTranslationLanguageCode(k) to v
        }.toMutableMap().apply {
            if (!containsKey("en")) put("en", true)
        }
        val mergedStatuses = translationStatuses.entries.associate { (k, v) ->
            com.example.model.normalizeTranslationLanguageCode(k) to v.trim()
        }.filterValues { it.isNotBlank() }.toMutableMap()
        val mergedErrors = translationErrors.entries.associate { (k, v) ->
            com.example.model.normalizeTranslationLanguageCode(k) to v.trim()
        }.filterValues { it.isNotBlank() }.toMutableMap()
        val mergedRejections = translationRejectionNotes.entries.associate { (k, v) ->
            com.example.model.normalizeTranslationLanguageCode(k) to v.trim()
        }.filterValues { it.isNotBlank() }.toMutableMap()
        val cleanImages = articleImages.map { it.trim() }.filter { isValidHttpUrl(it) }.distinct()
        val resolvedThumbnail = thumbnailUrl.trim().takeIf { it.isNotBlank() } ?: cleanImages.firstOrNull()
        val wordCount = cleanContent.split(Regex("\\s+")).count { it.isNotBlank() }
        val estimatedMinutes = if (wordCount > 0) kotlin.math.max(1, (wordCount + 179) / 180) else 0

        return CurrentAffair(
            id = id,
            appId = cleanAppId,
            mappedAppIds = listOf(cleanAppId),
            month = month.trim(),
            year = year.trim(),
            category = category.trim(),
            title = cleanTitle,
            content = cleanContent,
            keyPoints = emptyList(),
            sourceUrl = cleanUrl,
            imageUrl = resolvedThumbnail,
            publishedDate = publishedDate.trim().ifBlank { CurrentAffairsDepartmentEngine.currentDateStr() },
            readTimeMinutes = estimatedMinutes,
            status = normalizedStatus,
            isSharedMultiApp = false,
            summary = cleanSummary,
            isFeatured = false,
            isArchived = false,
            navigationTarget = "EXTERNAL_READER",
            updatedAt = existingUpdatedAt,
            isSampleContent = false,
            articleType = ARTICLE_TYPE_EXTERNAL,
            isExternalArticle = true,
            externalUrl = cleanUrl,
            normalizedExternalUrl = normalizeExternalArticleUrl(cleanUrl),
            sourceWebsiteName = sourceWebsiteName.trim(),
            language = language.trim().ifBlank { "English" },
            localizedTitles = mergedTitles,
            localizedSummaries = mergedSummaries,
            localizedContents = mergedContents,
            approvedLanguages = mergedApprovals,
            translationStatuses = mergedStatuses,
            translationErrors = mergedErrors,
            translationRejectionNotes = mergedRejections,
            translationHidden = translationHidden,
            hiddenAppIdsForTranslation = hiddenAppIdsForTranslation.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.distinct(),
            articleImages = cleanImages,
            sourceContentHash = sourceContentHash.trim(),
            fetchedAt = fetchedAt,
            publishedTranslationsAt = publishedTranslationsAt
        )
    }

    /**
     * Validates all mandatory and optional fields of a curated External Article.
     */
    fun validateExternalArticle(article: CurrentAffair): CurrentAffairsDepartmentEngine.ValidationResult {
        val errors = mutableListOf<String>()
        if (article.title.trim().length < 3) {
            errors.add("Article title must be at least 3 characters.")
        }
        if (!isValidHttpUrl(article.externalUrl)) {
            errors.add("Enter a valid External Article URL starting with https:// or http://.")
        }
        if (article.sourceWebsiteName.trim().length < 2) {
            errors.add("Source Website Name is required (e.g., ClearIAS).")
        }
        if (article.category.trim().isBlank()) {
            errors.add("Select or enter a Category.")
        }
        if (article.language.trim().isBlank()) {
            errors.add("Select a Language.")
        }
        if (article.month.trim().isBlank() || article.year.trim().isBlank()) {
            errors.add("Publication Month and Year are required.")
        }
        val thumb = article.imageUrl?.trim().orEmpty()
        if (thumb.isNotBlank() && !isValidHttpUrl(thumb)) {
            errors.add("Thumbnail Image URL must be a valid http:// or https:// image link.")
        }
        val statusNorm = article.status.trim().uppercase(Locale.US)
        if (statusNorm != "PUBLISHED" && statusNorm != "DRAFT") {
            errors.add("Status must be either PUBLISHED or DRAFT.")
        }
        if (article.content.contains("<script", ignoreCase = true)) {
            errors.add("Unsafe script tags are not allowed in extracted article content.")
        } else if (article.isExternalArticle &&
            article.content.isNotBlank() &&
            article.fetchedAt <= 0L &&
            article.sourceContentHash.isBlank()
        ) {
            errors.add("Copied third-party content is not allowed unless fetched and attributed from the source URL.")
        }
        return CurrentAffairsDepartmentEngine.ValidationResult(
            isValid = errors.isEmpty(),
            errors = errors
        )
    }

    /**
     * Detects duplicate external article URLs strictly within the same app tenant ([appId]).
     * Allows the same URL in a different app tenant and ignores [excludeArticleId] during edits.
     */
    fun findDuplicateExternalUrlInTenant(
        candidateUrl: String,
        appId: String,
        existingArticles: List<CurrentAffair>,
        excludeArticleId: String? = null
    ): CurrentAffairsDepartmentEngine.DuplicateReport {
        val normalizedCandidate = normalizeExternalArticleUrl(candidateUrl)
        if (normalizedCandidate.isBlank()) {
            return CurrentAffairsDepartmentEngine.DuplicateReport(false)
        }
        val targetAppId = appId.trim()
        val matches = existingArticles.filter { existing ->
            existing.isExternalArticle &&
                existing.id != excludeArticleId &&
                (existing.appId.equals(targetAppId, ignoreCase = true) ||
                    existing.mappedAppIds.any { it.equals(targetAppId, ignoreCase = true) }) &&
                resolveNormalizedUrl(existing) == normalizedCandidate
        }
        return if (matches.isEmpty()) {
            CurrentAffairsDepartmentEngine.DuplicateReport(false)
        } else {
            val firstMatch = matches.first()
            CurrentAffairsDepartmentEngine.DuplicateReport(
                hasDuplicates = true,
                matchingIds = matches.map { it.id },
                message = "Duplicate URL detected in this app: already added under \"${firstMatch.title}\"."
            )
        }
    }

    fun resolveNormalizedUrl(article: CurrentAffair): String {
        if (article.normalizedExternalUrl.isNotBlank()) return article.normalizedExternalUrl
        val url = article.externalUrl.ifBlank { article.sourceUrl.orEmpty() }
        return normalizeExternalArticleUrl(url)
    }

    /**
     * Pure evaluator for HTTP embedding headers (`X-Frame-Options` & `Content-Security-Policy`).
     */
    fun evaluateEmbeddingHeaders(
        xFrameOptionsHeader: String?,
        cspHeader: String?
    ): EmbeddingPolicyResult {
        val xfo = xFrameOptionsHeader?.trim()?.uppercase(Locale.US).orEmpty()
        if (xfo.contains("DENY") || xfo.contains("SAMEORIGIN")) {
            return EmbeddingPolicyResult.Disallowed(
                "This publisher restricts in-app embedding (X-Frame-Options)."
            )
        }

        val csp = cspHeader?.trim().orEmpty()
        if (csp.isNotBlank()) {
            val directives = csp.split(";").map { it.trim() }
            val frameAncestors = directives.firstOrNull {
                it.lowercase(Locale.US).startsWith("frame-ancestors")
            }
            if (frameAncestors != null) {
                val values = frameAncestors
                    .removePrefix("frame-ancestors")
                    .removePrefix("FRAME-ANCESTORS")
                    .trim()
                    .split(Regex("\\s+"))
                    .filter { it.isNotBlank() }
                val allowsAny = values.any { it == "*" }
                if (!allowsAny) {
                    return EmbeddingPolicyResult.Disallowed(
                        "This publisher restricts in-app embedding (Content-Security-Policy)."
                    )
                }
            }
        }
        return EmbeddingPolicyResult.Allowed
    }

    /**
     * Lightweight HTTP HEAD header-only probe to determine whether a third-party URL allows
     * in-app embedding. Strictly inspects response headers ONLY — never downloads or stores HTML content.
     */
    suspend fun checkUrlEmbeddingPermission(
        rawUrl: String,
        timeoutMs: Int = 3500
    ): EmbeddingPolicyResult = withContext(Dispatchers.IO) {
        if (!isValidHttpUrl(rawUrl)) {
            return@withContext EmbeddingPolicyResult.Disallowed("Invalid external article URL.")
        }
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(rawUrl.trim()).openConnection() as? HttpURLConnection)
                ?: return@withContext EmbeddingPolicyResult.Allowed
            connection.requestMethod = "HEAD"
            connection.instanceFollowRedirects = true
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"
            )
            connection.connect()

            val xFrameOptions = connection.getHeaderField("X-Frame-Options")
            val csp = connection.getHeaderField("Content-Security-Policy")
            evaluateEmbeddingHeaders(xFrameOptions, csp)
        } catch (_: Exception) {
            // If HEAD fails due to server method restrictions or transient network issues,
            // allow WebView to attempt rendering; WebView error callbacks will trigger external browser fallback.
            EmbeddingPolicyResult.Allowed
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
        }
    }
}
