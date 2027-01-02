package com.example.util

import android.content.Context
import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.DiscoveredSubLink
import com.example.model.TranslationContentType
import com.example.model.TranslationWorkflowStatus
import com.example.model.WebUrlContentModel
import com.example.model.normalizeTranslationLanguageCode
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class ExtractedUrlArticleSnapshot(
    val normalizedUrl: String,
    val sourceUrl: String,
    val title: String,
    val summary: String,
    val markdownContent: String,
    val imageUrls: List<String>,
    val authorName: String = "",
    val sourceWebsiteName: String = "",
    val publishedDate: String = "",
    val contentHash: String = "",
    val fetchedAt: Long = System.currentTimeMillis(),
    val isPartialExtraction: Boolean = false,
    val extractionWarning: String = "",
    val internalSubLinks: List<DiscoveredSubLink> = emptyList()
)

data class CachedTranslatedArticleSegment(
    val cacheKey: String,
    val languageCode: String,
    val title: String,
    val summary: String,
    val content: String,
    val statusCode: String,
    val errorMessage: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

data class UrlArticlePrepareResult(
    val preparedLanguages: List<String>,
    val failedLanguages: Map<String, String>,
    val reusedFromCacheCount: Int,
    val fetchError: String? = null,
    val isPartialExtraction: Boolean = false,
    val extractionWarning: String = "",
    val persistenceError: String? = null
)

/**
 * Fetches, cleans, extracts, caches, translates, verifies, approves, and controls
 * student visibility for both Subject/Unit/Topic URL articles and Current Affairs URL articles.
 */
object UrlArticleContentEngine {

    private const val PREFS_NAME = "url_article_translation_cache_v1"
    private const val KEY_FETCH_PREFIX = "fetch_"
    private const val KEY_TRANS_PREFIX = "trans_"
    private const val MAX_HTML_BYTES = 1_500_000
    private val gson = Gson()

    private val memoryFetchCache = ConcurrentHashMap<String, ExtractedUrlArticleSnapshot>()
    private val memoryTranslationCache = ConcurrentHashMap<String, CachedTranslatedArticleSegment>()
    private val workerSubLinksCache = ConcurrentHashMap<String, List<DiscoveredSubLink>>()

    /**
     * Test hook for deterministic Robolectric HTML fetch tests without live network calls.
     */
    @Volatile
    internal var htmlFetcherOverride: (suspend (String) -> Result<String>)? = null

    fun clearCachesForTesting(context: Context? = null) {
        memoryFetchCache.clear()
        memoryTranslationCache.clear()
        workerSubLinksCache.clear()
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }

    /**
     * Clears only cached extracted HTML and cached translations belonging to a single URL/hash.
     * Preserves all other cached articles and translations.
     */
    fun clearCachedArticleAndTranslations(
        context: Context?,
        rawUrl: String,
        contentHash: String = ""
    ): Int {
        val normUrl = ExternalArticleUtils.normalizeExternalArticleUrl(rawUrl)
            .ifBlank { rawUrl.trim().lowercase(Locale.US) }
        var removedCount = 0

        if (normUrl.isNotBlank() && memoryFetchCache.remove(normUrl) != null) {
            removedCount++
        }

        val matchingPrefixes = buildList {
            if (contentHash.isNotBlank()) add("${contentHash.trim()}_")
            if (normUrl.isNotBlank()) add("${normUrl}_")
        }
        if (matchingPrefixes.isNotEmpty()) {
            val keysToDrop = memoryTranslationCache.keys.filter { key ->
                matchingPrefixes.any { prefix -> key.startsWith(prefix) }
            }
            keysToDrop.forEach { key ->
                if (memoryTranslationCache.remove(key) != null) removedCount++
            }
        }

        val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs != null) {
            val editor = prefs.edit()
            var dirty = false
            if (normUrl.isNotBlank()) {
                val fetchPrefKey = "$KEY_FETCH_PREFIX$normUrl"
                if (prefs.contains(fetchPrefKey)) {
                    editor.remove(fetchPrefKey)
                    dirty = true
                    removedCount++
                }
            }
            if (matchingPrefixes.isNotEmpty()) {
                prefs.all.keys.forEach { prefKey ->
                    if (prefKey.startsWith(KEY_TRANS_PREFIX)) {
                        val suffix = prefKey.removePrefix(KEY_TRANS_PREFIX)
                        if (matchingPrefixes.any { prefix -> suffix.startsWith(prefix) }) {
                            editor.remove(prefKey)
                            dirty = true
                            removedCount++
                        }
                    }
                }
            }
            if (dirty) editor.apply()
        }
        return removedCount
    }

    fun computeContentHash(title: String, summary: String, content: String): String {
        val raw = "${title.trim()}\n${summary.trim()}\n${content.trim()}"
        if (raw.isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun sha256First16(value: String): String {
        if (value.isBlank()) return ""
        return MessageDigest.getInstance("SHA-256")
            .digest(value.trim().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
    }

    fun generateSeoSlug(title: String): String {
        val base = title.trim()
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s-]"), "")
            .replace(Regex("\\s+"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
        return base.take(96)
    }

    /**
     * Validates that a URL uses http/https, has no embedded credentials, and does not target
     * localhost, private RFC1918 networks, link-local / cloud metadata IPs, or internal domains.
     */
    fun isSafePublicArticleUrl(rawUrl: String): Pair<Boolean, String> {
        val trimmed = rawUrl.trim()
        if (!ExternalArticleUtils.isValidHttpUrl(trimmed)) {
            return false to "Please enter a valid http:// or https:// article URL."
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return false to "Malformed article URL."
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return false to "Only http:// and https:// URLs are permitted."
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return false to "URLs containing embedded credentials are blocked."
        }
        val host = uri.host?.lowercase(Locale.US)?.trim('[', ']').orEmpty()
        if (host.isBlank() || !host.contains(".")) {
            return false to "A valid public website domain is required."
        }
        if (host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host.endsWith(".home.arpa") ||
            host == "metadata.google.internal" ||
            host == "metadata"
        ) {
            return false to "Private or internal hostnames are blocked for security."
        }
        val ipv4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(host)
        if (ipv4 != null) {
            val a = ipv4.groupValues[1].toIntOrNull() ?: 0
            val b = ipv4.groupValues[2].toIntOrNull() ?: 0
            val blocked = a == 0 || a == 10 || a == 127 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 100 && b in 64..127) ||
                a >= 224
            if (blocked) {
                return false to "Private, loopback, or cloud metadata IP addresses are blocked."
            }
        }
        if (host.contains(":")) {
            val blockedV6 = host == "::1" || host == "::" ||
                host.startsWith("fc") || host.startsWith("fd") ||
                host.startsWith("fe80") ||
                host.startsWith("::ffff:127.") ||
                host.startsWith("::ffff:10.") ||
                host.startsWith("::ffff:192.168.") ||
                host.startsWith("::ffff:169.254.")
            if (blockedV6) {
                return false to "Private or loopback IPv6 addresses are blocked."
            }
        }
        return true to ""
    }

    /**
     * Strips dangerous executable tags, event handlers, and javascript: links from fetched HTML or rich text.
     */
    fun sanitizeRichArticleHtml(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("<script\\b[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<iframe\\b[^>]*>[\\s\\S]*?</iframe>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<object\\b[^>]*>[\\s\\S]*?</object>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<embed\\b[^>]*/?>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<form\\b[^>]*>[\\s\\S]*?</form>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<(?:nav|header|footer|aside)[\\s\\S]*?</(?:nav|header|footer|aside)>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<(?:div|section)[^>]*(?:advert|advertisement|cookie|popup|subscribe|social|share|recommend)[^>]*>[\\s\\S]*?</(?:div|section)>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<img\\b[^>]*/?>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\son[a-z]+\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s>]+)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("javascript\\s*:", RegexOption.IGNORE_CASE), "")
    }

    private suspend fun fetchViaBackendWorker(
        rawUrl: String,
        timeoutMs: Int
    ): Result<String>? {
        val currentUser = FirebaseSyncManager.auth.currentUser
            ?: runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser }.getOrNull()
        val idToken = runCatching {
            currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull().orEmpty()
        if (idToken.isBlank()) return null

        return withContext(Dispatchers.IO) {
            val baseUrls = listOf(
                CloudflareR2Client.WORKER_BASE_URL,
                CloudflareR2Client.WORKER_FALLBACK_BASE_URL
            )
            for ((index, baseUrl) in baseUrls.withIndex()) {
                var conn: HttpURLConnection? = null
                try {
                    val endpoint = URL("${baseUrl.trimEnd('/')}/api/articles/fetch")
                    conn = (endpoint.openConnection() as? HttpURLConnection) ?: return@withContext null
                    conn.requestMethod = "POST"
                    conn.connectTimeout = timeoutMs
                    conn.readTimeout = timeoutMs + 3000
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.setRequestProperty("Authorization", "Bearer $idToken")
                    val payload = gson.toJson(mapOf("url" to rawUrl))
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

                    val code = conn.responseCode
                    if (index == 0 && code in 502..504) continue
                    val bodyStream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val bodyText = bodyStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    val parsed = runCatching { JsonParser.parseString(bodyText).asJsonObject }.getOrNull()

                    when {
                        code in 200..299 -> {
                            val html = parsed?.get("sanitizedHtml")?.asString.orEmpty()
                            val rawLinks = parsed?.getAsJsonArray("internalLinks")
                            if (rawLinks != null && rawLinks.size() > 0) {
                                val parsedLinks = mutableListOf<DiscoveredSubLink>()
                                for (el in rawLinks) {
                                    val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                                    val linkUrl = obj.get("url")?.asString?.trim().orEmpty()
                                    if (linkUrl.isBlank()) continue
                                    val normLink = obj.get("normalizedUrl")?.asString?.trim()
                                        ?.ifBlank { ExternalArticleUtils.normalizeExternalArticleUrl(linkUrl) }
                                        ?: ExternalArticleUtils.normalizeExternalArticleUrl(linkUrl)
                                    val title = obj.get("title")?.asString?.trim().orEmpty()
                                    val anchor = obj.get("anchorText")?.asString?.trim().orEmpty()
                                    val path = obj.get("path")?.asString?.trim().orEmpty()
                                    parsedLinks.add(
                                        DiscoveredSubLink(
                                            url = linkUrl,
                                            normalizedUrl = normLink,
                                            title = title.ifBlank { anchor.ifBlank { path } },
                                            anchorText = anchor,
                                            path = path,
                                            isSelected = true,
                                            extractionStatus = "DISCOVERED"
                                        )
                                    )
                                }
                                if (parsedLinks.isNotEmpty()) {
                                    val cacheKey = ExternalArticleUtils.normalizeExternalArticleUrl(rawUrl)
                                        .ifBlank { rawUrl.trim().lowercase(Locale.US) }
                                    workerSubLinksCache[cacheKey] = parsedLinks
                                }
                            }
                            return@withContext if (html.isNotBlank()) {
                                Result.success(html)
                            } else {
                                null
                            }
                        }
                        code == 400 || code == 422 -> {
                            val msg = parsed?.get("message")?.asString
                                ?: "Unable to fetch external article (HTTP $code)."
                            return@withContext Result.failure(IllegalStateException(msg))
                        }
                        else -> return@withContext null
                    }
                } catch (error: IOException) {
                    val retryable = error is java.net.UnknownHostException ||
                        error is java.net.ConnectException ||
                        error is javax.net.ssl.SSLHandshakeException
                    if (index == 0 && retryable) continue
                    return@withContext null
                } finally {
                    try {
                        conn?.disconnect()
                    } catch (_: Exception) {
                    }
                }
            }
            null
        }
    }

    suspend fun fetchHtmlSafely(
        rawUrl: String,
        timeoutMs: Int = 9000
    ): Result<String> {
        val trimmed = rawUrl.trim()
        val (safe, reason) = isSafePublicArticleUrl(trimmed)
        if (!safe) {
            return Result.failure(IllegalArgumentException(reason.ifBlank { "Invalid article URL: $trimmed" }))
        }
        val override = htmlFetcherOverride
        if (override != null) {
            return runCatching { sanitizeRichArticleHtml(override.invoke(trimmed).getOrThrow()) }
        }
        val workerAttempt = fetchViaBackendWorker(trimmed, timeoutMs)
        if (workerAttempt != null) {
            return workerAttempt.map { sanitizeRichArticleHtml(it) }
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                var currentUrl = trimmed
                var redirects = 0
                var conn: HttpURLConnection? = null
                try {
                    while (redirects <= 4) {
                        val (hopSafe, hopReason) = isSafePublicArticleUrl(currentUrl)
                        if (!hopSafe) {
                            error(hopReason.ifBlank { "Blocked redirect destination" })
                        }
                        val connection = (URL(currentUrl).openConnection() as? HttpURLConnection)
                            ?: error("Unable to open HTTP connection.")
                        conn = connection
                        connection.instanceFollowRedirects = false
                        connection.requestMethod = "GET"
                        connection.connectTimeout = timeoutMs
                        connection.readTimeout = timeoutMs
                        connection.setRequestProperty(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"
                        )
                        connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.8")
                        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                        val status = connection.responseCode
                        if (status in 300..399) {
                            val location = connection.getHeaderField("Location")?.trim().orEmpty()
                            connection.disconnect()
                            if (location.isBlank()) error("Empty redirect location")
                            currentUrl = URI(currentUrl).resolve(location).toString()
                            val (nextSafe, nextReason) = isSafePublicArticleUrl(currentUrl)
                            if (!nextSafe) {
                                error(nextReason.ifBlank { "Redirected to unsafe or non-HTTP URL" })
                            }
                            redirects++
                            continue
                        }
                        if (status == 401 || status == 402 || status == 403) {
                            error("Website restricts automated access or requires subscription/login (HTTP $status). Please enter content manually.")
                        }
                        if (status !in 200..299) {
                            error("HTTP $status while loading article")
                        }
                        val contentType = connection.contentType.orEmpty().lowercase(Locale.US)
                        if (contentType.isNotBlank() &&
                            !contentType.contains("html") &&
                            !contentType.contains("text/") &&
                            !contentType.contains("xml")
                        ) {
                            error("URL points to non-article content ($contentType)")
                        }
                        val charsetName = Regex("charset=([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE)
                            .find(contentType)?.groupValues?.getOrNull(1)
                        val charset = runCatching {
                            if (!charsetName.isNullOrBlank()) Charset.forName(charsetName) else Charsets.UTF_8
                        }.getOrDefault(Charsets.UTF_8)

                        val out = ByteArrayOutputStream()
                        BufferedInputStream(connection.inputStream).use { input ->
                            val buffer = ByteArray(16 * 1024)
                            var total = 0
                            while (total < MAX_HTML_BYTES) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                val allowed = minOf(read, MAX_HTML_BYTES - total)
                                out.write(buffer, 0, allowed)
                                total += allowed
                            }
                        }
                        return@runCatching sanitizeRichArticleHtml(out.toString(charset.name()))
                    }
                    error("Too many redirects while loading article")
                } finally {
                    try {
                        conn?.disconnect()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    /**
     * Extracts clean title, summary, formatted Markdown body (headings, paragraphs, quotes,
     * lists, inline bold, inline images), image gallery URLs, and author/site metadata from HTML.
     */
    fun extractArticleFromHtml(rawHtml: String, sourceUrl: String): ExtractedUrlArticleSnapshot {
        val normUrl = ExternalArticleUtils.normalizeExternalArticleUrl(sourceUrl)
            .ifBlank { sourceUrl.trim().lowercase(Locale.US) }
        val host = ExternalArticleUtils.extractDisplayHost(sourceUrl)

        val jsonLd = extractJsonLdMetadata(rawHtml)

        val ogTitle = extractMetaContent(rawHtml, "og:title")
        val docTitle = Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE)
            .find(rawHtml)?.groupValues?.getOrNull(1)?.let { cleanInlineText(it) }.orEmpty()
        val firstH1 = Regex("<h1[^>]*>([\\s\\S]*?)</h1>", RegexOption.IGNORE_CASE)
            .find(rawHtml)?.groupValues?.getOrNull(1)?.let { cleanInlineText(it) }.orEmpty()
        val resolvedTitle = listOf(ogTitle, jsonLd.headline, firstH1, docTitle)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
            .take(240)

        val summary = listOf(
            extractMetaContent(rawHtml, "og:description"),
            extractMetaContent(rawHtml, "description"),
            jsonLd.description
        ).firstOrNull { it.isNotBlank() }.orEmpty().take(500)

        val author = listOf(
            extractMetaContent(rawHtml, "author"),
            extractMetaContent(rawHtml, "article:author"),
            jsonLd.author
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val siteName = extractMetaContent(rawHtml, "og:site_name")
            .ifBlank { jsonLd.publisher }
            .ifBlank { host }
        val canonicalUrl = Regex(
            "<link\\b[^>]*rel=[\"']canonical[\"'][^>]*href=[\"']([^\"']+)[\"'][^>]*>|<link\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*rel=[\"']canonical[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        ).find(rawHtml)?.let { m ->
            resolveHttpUrl(sourceUrl, m.groupValues[1].ifBlank { m.groupValues[2] })
        }.orEmpty().ifBlank { sourceUrl.trim() }

        val publishedDate = listOf(
            extractMetaContent(rawHtml, "article:published_time"),
            extractMetaContent(rawHtml, "pubdate"),
            jsonLd.datePublished,
            Regex("<time\\b[^>]*datetime=[\"']([^\"']+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
                .find(rawHtml)?.groupValues?.getOrNull(1).orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty().take(10)

        val collectedImages = linkedSetOf<String>()
        listOf(
            extractMetaContent(rawHtml, "og:image"),
            extractMetaContent(rawHtml, "twitter:image"),
            jsonLd.image
        ).forEach { candidate ->
            val resolved = resolveHttpUrl(sourceUrl, candidate)
            if (resolved.isNotBlank() && !isClutterImageUrl(resolved)) {
                collectedImages.add(resolved)
            }
        }

        val cleanedWithoutChrome = rawHtml
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<noscript[\\s\\S]*?</noscript>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<svg[\\s\\S]*?</svg>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<nav[\\s\\S]*?</nav>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<footer[\\s\\S]*?</footer>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<aside[\\s\\S]*?</aside>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<form[\\s\\S]*?</form>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<!--[\\s\\S]*?-->"), " ")
            .replace(
                Regex(
                    "<(?:div|section|ul|ol)\\b[^>]*(?:class|id)=[\"'][^\"']*\\b(?:ad|ads|advert|advertisement|sponsor|sponsored|promo|promotion|promotional|banner|sidebar|widget|related|recommended|recommendation|recommendations|comment|comments|social|share|sharing|newsletter|subscribe|cookie|popup|modal|menu|navbar|breadcrumb|pagination|pager|helpline|toll-?free|customer-?care|contact-?info|footer-?links|trending|popular-?posts|more-?stories|also-?read)\\b[^\"']*[\"'][^>]*>[\\s\\S]*?</(?:div|section|ul|ol)>",
                    RegexOption.IGNORE_CASE
                ),
                " "
            )

        val articleOrMainScope = Regex("<article[^>]*>([\\s\\S]*?)</article>", RegexOption.IGNORE_CASE)
            .find(cleanedWithoutChrome)?.groupValues?.getOrNull(1)
            ?: Regex("<main[^>]*>([\\s\\S]*?)</main>", RegexOption.IGNORE_CASE)
                .find(cleanedWithoutChrome)?.groupValues?.getOrNull(1)

        val scopeRaw = articleOrMainScope
            ?: (Regex("<body[^>]*>([\\s\\S]*?)</body>", RegexOption.IGNORE_CASE)
                .find(cleanedWithoutChrome)?.groupValues?.getOrNull(1)
                ?: cleanedWithoutChrome)
                .replace(Regex("<header[\\s\\S]*?</header>", RegexOption.IGNORE_CASE), " ")

        Regex("<img\\b[^>]*src=[\"']([^\"']+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
            .findAll(scopeRaw)
            .forEach { imgMatch ->
                val resolved = resolveHttpUrl(sourceUrl, imgMatch.groupValues[1])
                if (resolved.isNotBlank() && !isClutterImageUrl(resolved)) {
                    collectedImages.add(resolved)
                }
            }

        // Tag <ol> list items with explicit ordinal indices so ordered lists retain numbering
        val scopeHtml = Regex("<ol\\b[^>]*>([\\s\\S]*?)</ol>", RegexOption.IGNORE_CASE)
            .replace(scopeRaw) { olMatch ->
                var itemIdx = 0
                Regex("<li\\b([^>]*)>([\\s\\S]*?)</li>", RegexOption.IGNORE_CASE)
                    .replace(olMatch.groupValues[1]) { liMatch ->
                        itemIdx++
                        "<li data-ol-index=\"$itemIdx\"${liMatch.groupValues[1]}>${liMatch.groupValues[2]}</li>"
                    }
            }

        val markdownLines = mutableListOf<String>()
        val blockPattern = Regex(
            "<(h[1-4]|p|li|blockquote|figcaption|table)([^>]*)>([\\s\\S]*?)</\\1>",
            RegexOption.IGNORE_CASE
        )
        blockPattern.findAll(scopeHtml).forEach { match ->
            val tag = match.groupValues[1].lowercase(Locale.US)
            if (tag == "table") {
                val mdTable = extractTableAsMarkdown(match.groupValues[3], sourceUrl)
                if (mdTable.isNotBlank()) {
                    markdownLines.add(mdTable)
                }
            } else {
                val attrs = match.groupValues[2]
                val innerRaw = match.groupValues[3]
                // Original image tags are removed; custom R2/CDN images are added separately by the Admin.
                val textWithFormatting = cleanInlineTextPreservingFormatting(innerRaw, sourceUrl)
                val isBoilerplateClutter = isArticleClutterLine(textWithFormatting)
                if (textWithFormatting.length >= 2 && !isBoilerplateClutter) {
                    val formatted = when (tag) {
                        "h1" -> if (textWithFormatting.equals(resolvedTitle, ignoreCase = true) && markdownLines.isEmpty()) "" else "# $textWithFormatting"
                        "h2" -> if (textWithFormatting.equals(resolvedTitle, ignoreCase = true) && markdownLines.isEmpty()) "" else "## $textWithFormatting"
                        "h3" -> "### $textWithFormatting"
                        "h4" -> "#### $textWithFormatting"
                        "blockquote" -> "> $textWithFormatting"
                        "figcaption" -> "_${textWithFormatting}_"
                        "li" -> {
                            val ord = Regex("data-ol-index=\"(\\d+)\"").find(attrs)?.groupValues?.getOrNull(1)?.toIntOrNull()
                            if (ord != null) "$ord. $textWithFormatting" else "• $textWithFormatting"
                        }
                        else -> textWithFormatting
                    }
                    if (formatted.isNotBlank() && !isClutterArticleLine(textWithFormatting)) {
                        markdownLines.add(formatted)
                    }
                }
            }
        }

        val textLineCount = markdownLines.count { !it.startsWith("![") }
        val jsonLdBody = formatPlainBodyToMarkdown(jsonLd.articleBody)
        var usedSummaryOnlyFallback = false
        val finalMarkdown = if (textLineCount >= 2) {
            markdownLines.joinToString("\n").trim()
        } else {
            val inlineFallback = markdownLines.joinToString("\n").trim()
                .takeIf { it.isNotBlank() && jsonLdBody.length <= it.length }
                ?: jsonLdBody.ifBlank {
                    cleanInlineTextPreservingFormatting(scopeHtml, sourceUrl)
                        .split(Regex("(?<=\\.)\\s{2,}|\\n+"))
                        .filter { it.trim().length > 12 }
                        .joinToString("\n")
                }
            if (inlineFallback.isBlank() && summary.isNotBlank()) {
                usedSummaryOnlyFallback = true
                summary
            } else {
                inlineFallback
            }
        }

        val lowerHtml = rawHtml.lowercase(Locale.US)
        val looksLikeSpaShell = (lowerHtml.contains("id=\"root\"") ||
            lowerHtml.contains("id='root'") ||
            lowerHtml.contains("id=\"__next\"") ||
            lowerHtml.contains("<app-root") ||
            lowerHtml.contains("enable javascript")) &&
            finalMarkdown.length < 180
        val looksBlocked = lowerHtml.contains("cf-browser-verification") ||
            lowerHtml.contains("just a moment") ||
            lowerHtml.contains("access denied") ||
            lowerHtml.contains("subscribe to continue reading")
        val extractionWarning = when {
            finalMarkdown.isBlank() ->
                "Unable to extract readable article body from URL (page may be empty or inaccessible)."
            looksBlocked && finalMarkdown.length < 300 ->
                "Source page appears protected by a paywall or bot check; only limited preview was extracted."
            looksLikeSpaShell ->
                "Source page appears to be a client-rendered JavaScript app (SPA); full body text was not available in static HTML."
            usedSummaryOnlyFallback || (textLineCount < 2 && finalMarkdown.length < 140) ->
                "Partial extraction: only a short summary snippet was extracted from the URL rather than a complete article."
            else -> ""
        }
        val isPartial = extractionWarning.isNotBlank()

        val finalSummary = summary.ifBlank {
            finalMarkdown.lines()
                .firstOrNull { line ->
                    val t = line.trim()
                    t.length > 20 && !t.startsWith("#") && !t.startsWith("![") && !t.startsWith("|")
                }?.take(280).orEmpty()
        }

        val discoveredFromHtml = extractInternalSubLinks(scopeHtml, canonicalUrl)
        val discoveredFromWorker = workerSubLinksCache[normUrl].orEmpty()
        val mergedSubLinks = LinkedHashMap<String, DiscoveredSubLink>()
        (discoveredFromWorker + discoveredFromHtml).forEach { link ->
            val key = link.normalizedUrl.ifBlank { ExternalArticleUtils.normalizeExternalArticleUrl(link.url) }
                .lowercase(Locale.US)
            if (key.isNotBlank() && !mergedSubLinks.containsKey(key)) {
                mergedSubLinks[key] = link
            }
        }

        val hash = computeContentHash(resolvedTitle, finalSummary, finalMarkdown)
        return ExtractedUrlArticleSnapshot(
            normalizedUrl = normUrl,
            sourceUrl = canonicalUrl,
            title = resolvedTitle,
            summary = finalSummary,
            markdownContent = finalMarkdown,
            imageUrls = collectedImages.toList().take(12),
            authorName = author,
            sourceWebsiteName = siteName,
            publishedDate = publishedDate,
            contentHash = hash,
            fetchedAt = System.currentTimeMillis(),
            isPartialExtraction = isPartial,
            extractionWarning = extractionWarning,
            internalSubLinks = mergedSubLinks.values.toList()
        )
    }

    private val SUBLINK_SKIP_PATH_REGEX = Regex(
        """/(?:login|signin|sign-in|register|signup|sign-up|logout|privacy|terms|contact|about|cookie|cookies|advertise|advert|ads|ad|sponsor|sponsored|promo|promotion|promotions|affiliate|partner|partners|banner|newsletter|subscribe|subscription|membership|pricing|price|course|courses|store|shop|buy|checkout|cart|account|profile|search|feed|tag|tags|category|categories|author|archive|archives|careers|jobs-at|disclaimer|sitemap|rss|wp-admin|wp-login|comment|comments|reply|share|social|telegram|whatsapp|youtube|facebook|instagram|twitter|linkedin|app-download|download-app|page/\d+)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SUBLINK_SKIP_EXT_REGEX = Regex(
        """\.(?:pdf|jpg|jpeg|png|webp|gif|svg|ico|zip|rar|7z|mp3|mp4|wav|avi|mov|css|js|json|xml|rss|woff|woff2|ttf|eot)(?:$|\?)""",
        RegexOption.IGNORE_CASE
    )
    private val SUBLINK_SKIP_ANCHOR_REGEX = Regex(
        """^(?:click\s+here|read\s+more|learn\s+more|view\s+more|see\s+more|subscribe(?:\s+now)?|join\s+(?:telegram|whatsapp|now|us)|download\s+(?:app|now|pdf)|buy\s+now|enroll\s+now|register\s+now|sign\s+up|log\s+in|sponsored|advertisement|ad|promoted|follow\s+us|share(?:\s+on\s+\w+)?|previous|next|back|home|menu|privacy\s+policy|terms(?:\s+&\s+conditions)?|contact\s+us|about\s+us|cookie\s+policy|disclaimer)$""",
        RegexOption.IGNORE_CASE
    )
    private val SUBLINK_SKIP_CONTAINER_ATTR_REGEX = Regex(
        """(?:class|id)=["'][^"']*\b(?:ad|ads|advert|advertisement|sponsor|sponsored|promo|promotion|promotional|banner|sidebar|widget|related|recommended|recommendation|recommendations|comment|comments|social|share|sharing|newsletter|subscribe|cookie|popup|modal|menu|navbar|breadcrumb|pagination|pager|footer|header|brand|affiliate)\b[^"']*["']""",
        RegexOption.IGNORE_CASE
    )

    private fun normalizeSubLinkHost(host: String): String =
        host.trim().lowercase(Locale.US).removePrefix("www.")

    private fun normalizeSubLinkUrlStrict(rawUrl: String): String {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return ""
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return ""
        if (scheme != "http" && scheme != "https") return ""
        val host = normalizeSubLinkHost(uri.host.orEmpty())
        if (host.isBlank()) return ""
        val path = uri.path.orEmpty().trimEnd('/').ifBlank { "/" }
        val filteredQuery = uri.rawQuery.orEmpty()
            .split("&")
            .filter { part ->
                val key = part.substringBefore("=").lowercase(Locale.US)
                part.isNotBlank() &&
                    !key.startsWith("utm_") &&
                    key != "fbclid" &&
                    key != "gclid" &&
                    !key.startsWith("mc_") &&
                    key != "ref" &&
                    key != "source"
            }
            .sorted()
            .joinToString("&")
        val rebuilt = buildString {
            append(scheme).append("://").append(host)
            if (uri.port != -1 && uri.port != 80 && uri.port != 443) append(':').append(uri.port)
            append(path)
            if (filteredQuery.isNotBlank()) append('?').append(filteredQuery)
        }
        return rebuilt
    }

    /**
     * Discovers safe, deduplicated, same-website internal article links from HTML,
     * excluding self-links, utility/login/archive paths, binary files, external sites,
     * and blocked SSRF hosts.
     */
    fun extractInternalSubLinks(
        rawHtml: String,
        mainUrl: String,
        maxLinks: Int = 25
    ): List<DiscoveredSubLink> {
        val parentUri = runCatching { URI(mainUrl.trim()) }.getOrNull() ?: return emptyList()
        val parentHost = normalizeSubLinkHost(parentUri.host.orEmpty())
        if (parentHost.isBlank()) return emptyList()
        val parentNormalized = normalizeSubLinkUrlStrict(mainUrl)
        val seen = linkedSetOf<String>()
        if (parentNormalized.isNotBlank()) seen.add(parentNormalized.lowercase(Locale.US))

        val strippedHtml = rawHtml
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<nav[\\s\\S]*?</nav>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<header[\\s\\S]*?</header>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<footer[\\s\\S]*?</footer>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<aside[\\s\\S]*?</aside>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<!--[\\s\\S]*?-->"), " ")
            .replace(
                Regex("<(?:div|section|aside|ul|ol|figure)\\b[^>]*${SUBLINK_SKIP_CONTAINER_ATTR_REGEX.pattern}[^>]*>[\\s\\S]*?</(?:div|section|aside|ul|ol|figure)>", RegexOption.IGNORE_CASE),
                " "
            )
        // Prefer <article> or <main> content block so sidebar/brand/footer recommendations are excluded
        val scopedMainHtml = Regex("<article\\b[^>]*>([\\s\\S]*?)</article>", RegexOption.IGNORE_CASE).find(strippedHtml)?.groupValues?.getOrNull(1)
            ?: Regex("<main\\b[^>]*>([\\s\\S]*?)</main>", RegexOption.IGNORE_CASE).find(strippedHtml)?.groupValues?.getOrNull(1)
            ?: strippedHtml

        val results = mutableListOf<DiscoveredSubLink>()
        val linkRegex = Regex(
            "<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>([\\s\\S]*?)</a>",
            RegexOption.IGNORE_CASE
        )
        for (match in linkRegex.findAll(scopedMainHtml)) {
            if (results.size >= maxLinks) break
            val rawHref = match.groupValues[1].trim()
            if (rawHref.isBlank() ||
                rawHref.startsWith("#") ||
                rawHref.startsWith("javascript:", true) ||
                rawHref.startsWith("mailto:", true) ||
                rawHref.startsWith("tel:", true) ||
                rawHref.startsWith("data:", true)
            ) {
                continue
            }
            val resolved = resolveHttpUrl(mainUrl, rawHref)
            if (resolved.isBlank()) continue
            val (safe, _) = isSafePublicArticleUrl(resolved)
            if (!safe) continue
            val candUri = runCatching { URI(resolved) }.getOrNull() ?: continue
            if (normalizeSubLinkHost(candUri.host.orEmpty()) != parentHost) continue
            val path = candUri.path.orEmpty()
            if (path.isBlank() || path == "/" || path.length < 3) continue
            if (SUBLINK_SKIP_EXT_REGEX.containsMatchIn(path + (candUri.rawQuery?.let { "?$it" }.orEmpty()))) continue
            if (SUBLINK_SKIP_PATH_REGEX.containsMatchIn(path)) continue

            val normLink = normalizeSubLinkUrlStrict(resolved)
            if (normLink.isBlank()) continue
            val dedupKey = normLink.lowercase(Locale.US)

            val anchorText = cleanInlineText(match.groupValues[2]).take(180)
            if (anchorText.length < 3) continue
            if (SUBLINK_SKIP_ANCHOR_REGEX.matches(anchorText.trim())) continue
            if (!seen.add(dedupKey)) continue

            results.add(
                DiscoveredSubLink(
                    url = resolved,
                    normalizedUrl = normLink,
                    title = anchorText,
                    anchorText = anchorText,
                    path = path,
                    isSelected = true,
                    extractionStatus = "DISCOVERED"
                )
            )
        }
        return results
    }

    /**
     * Structured result for recursive Theory URL crawling (Subjects, Units, and Topics ONLY).
     * Never discards already-fetched content when an individual sub-link fails or is inaccessible.
     */
    data class TheoryCrawlReport(
        val mainSnapshot: ExtractedUrlArticleSnapshot,
        val discoveredLinks: List<DiscoveredSubLink>,
        val extractedSnapshotsByNormUrl: Map<String, ExtractedUrlArticleSnapshot>,
        val failedLinkErrors: Map<String, String>,
        val warnings: List<String>
    )

    /**
     * Exclusively for Syllabus Theory URLs (Subjects, Units, and Topics).
     * Fetches the Main URL, direct internal sub-links (depth 1), and nested/inherited sub-links
     * discovered inside fetched depth-1 pages (up to [maxDepth]), enforcing same-host ownership,
     * SSRF safety, cycle-safe deduplication, and per-link error isolation.
     *
     * Does NOT alter Current Affairs URL fetching, translation, or publishing.
     */
    suspend fun extractTheoryUrlWithInheritedSubLinks(
        context: Context,
        mainUrl: String,
        existingSeedSubLinks: List<DiscoveredSubLink> = emptyList(),
        maxDepth: Int = 2,
        maxTotalLinks: Int = 40,
        maxDepth1Fetches: Int = 12,
        maxDepth2Fetches: Int = 12,
        onProgress: ((String) -> Unit)? = null
    ): Result<TheoryCrawlReport> {
        val (safe, reason) = isSafePublicArticleUrl(mainUrl)
        if (!safe) return Result.failure(IllegalArgumentException(reason))

        onProgress?.invoke("Fetching main theory URL...")
        val mainRes = fetchOriginalArticleIfNeeded(
            context = context,
            rawUrl = mainUrl,
            forceRefresh = true
        )
        if (mainRes.isFailure) {
            return Result.failure(mainRes.exceptionOrNull() ?: IllegalStateException("Unable to fetch main theory URL."))
        }
        val mainSnap = mainRes.getOrThrow()
        val mainHost = runCatching { normalizeSubLinkHost(URI(mainSnap.sourceUrl.trim()).host.orEmpty()) }.getOrDefault("")
        val mainNorm = mainSnap.normalizedUrl.ifBlank { normalizeSubLinkUrlStrict(mainSnap.sourceUrl) }
            .lowercase(Locale.US)

        val visitedUrls = linkedSetOf<String>()
        if (mainNorm.isNotBlank()) visitedUrls.add(mainNorm)

        val discoveredMap = LinkedHashMap<String, DiscoveredSubLink>()
        val extractedMap = LinkedHashMap<String, ExtractedUrlArticleSnapshot>()
        val failedErrors = LinkedHashMap<String, String>()
        val warnings = mutableListOf<String>()
        if (mainSnap.isPartialExtraction && mainSnap.extractionWarning.isNotBlank()) {
            warnings.add("Main URL: ${mainSnap.extractionWarning}")
        }

        // Seed depth-1 links from Main URL extraction plus any existing discovered seed links
        val initialSeeds = (mainSnap.internalSubLinks + existingSeedSubLinks)
        for (link in initialSeeds) {
            if (discoveredMap.size >= maxTotalLinks) break
            val norm = link.normalizedUrl.ifBlank { normalizeSubLinkUrlStrict(link.url) }.lowercase(Locale.US)
            if (norm.isBlank() || norm == mainNorm || discoveredMap.containsKey(norm)) continue
            val host = runCatching { normalizeSubLinkHost(URI(link.url.trim()).host.orEmpty()) }.getOrDefault("")
            if (mainHost.isNotBlank() && host != mainHost) continue
            discoveredMap[norm] = link.copy(
                normalizedUrl = link.normalizedUrl.ifBlank { normalizeSubLinkUrlStrict(link.url) },
                depth = link.depth.coerceAtLeast(1),
                discoveredFromUrl = link.discoveredFromUrl.ifBlank { mainSnap.sourceUrl },
                discoveredFromTitle = link.discoveredFromTitle.ifBlank { mainSnap.title }
            )
        }

        // Crawl depth-1 links
        val depth1Targets = discoveredMap.values
            .filter { it.depth == 1 && it.isSelected }
            .take(maxDepth1Fetches)
        var fetchedCount = 0
        val depth2Candidates = mutableListOf<DiscoveredSubLink>()

        for ((idx, link) in depth1Targets.withIndex()) {
            val normKey = link.normalizedUrl.ifBlank { normalizeSubLinkUrlStrict(link.url) }.lowercase(Locale.US)
            if (!visitedUrls.add(normKey)) continue
            onProgress?.invoke("Fetching sub-link ${idx + 1}/${depth1Targets.size}: ${link.title.ifBlank { link.path }}")
            val subRes = extractSingleSubLink(context = context, parentUrl = mainSnap.sourceUrl, subLink = link)
            if (subRes.isSuccess) {
                val snap = subRes.getOrThrow()
                extractedMap[normKey] = snap
                fetchedCount++
                discoveredMap[normKey] = link.copy(
                    title = snap.title.ifBlank { link.title },
                    extractionStatus = "EXTRACTED",
                    errorMessage = if (snap.isPartialExtraction) snap.extractionWarning else ""
                )
                if (snap.isPartialExtraction && snap.extractionWarning.isNotBlank()) {
                    warnings.add("${snap.title.ifBlank { link.path }}: ${snap.extractionWarning}")
                }
                if (maxDepth >= 2) {
                    snap.internalSubLinks.forEach { nested ->
                        val nestedNorm = nested.normalizedUrl.ifBlank { normalizeSubLinkUrlStrict(nested.url) }
                            .lowercase(Locale.US)
                        if (nestedNorm.isBlank() || nestedNorm == mainNorm || nestedNorm == normKey) return@forEach
                        if (discoveredMap.containsKey(nestedNorm) || discoveredMap.size >= maxTotalLinks) return@forEach
                        val nestedHost = runCatching { normalizeSubLinkHost(URI(nested.url.trim()).host.orEmpty()) }.getOrDefault("")
                        if (mainHost.isNotBlank() && nestedHost != mainHost) return@forEach
                        val decorated = nested.copy(
                            normalizedUrl = nested.normalizedUrl.ifBlank { normalizeSubLinkUrlStrict(nested.url) },
                            depth = 2,
                            discoveredFromUrl = snap.sourceUrl,
                            discoveredFromTitle = snap.title.ifBlank { link.title },
                            extractionStatus = "DISCOVERED"
                        )
                        discoveredMap[nestedNorm] = decorated
                        depth2Candidates.add(decorated)
                    }
                }
            } else {
                val errMsg = subRes.exceptionOrNull()?.message ?: "Unable to fetch sub-link."
                failedErrors[normKey] = errMsg
                discoveredMap[normKey] = link.copy(
                    extractionStatus = "FAILED",
                    errorMessage = errMsg
                )
            }
        }

        // Crawl depth-2 (nested / inherited) sub-links
        if (maxDepth >= 2 && depth2Candidates.isNotEmpty()) {
            val d2Targets = depth2Candidates.take(maxDepth2Fetches)
            for ((idx, link) in d2Targets.withIndex()) {
                val normKey = link.normalizedUrl.ifBlank { normalizeSubLinkUrlStrict(link.url) }.lowercase(Locale.US)
                if (!visitedUrls.add(normKey)) continue
                onProgress?.invoke("Fetching nested sub-link ${idx + 1}/${d2Targets.size}: ${link.title.ifBlank { link.path }}")
                val subRes = extractSingleSubLink(context = context, parentUrl = mainSnap.sourceUrl, subLink = link)
                if (subRes.isSuccess) {
                    val snap = subRes.getOrThrow()
                    extractedMap[normKey] = snap
                    fetchedCount++
                    discoveredMap[normKey] = link.copy(
                        title = snap.title.ifBlank { link.title },
                        extractionStatus = "EXTRACTED",
                        errorMessage = if (snap.isPartialExtraction) snap.extractionWarning else ""
                    )
                    if (snap.isPartialExtraction && snap.extractionWarning.isNotBlank()) {
                        warnings.add("${snap.title.ifBlank { link.path }}: ${snap.extractionWarning}")
                    }
                } else {
                    val errMsg = subRes.exceptionOrNull()?.message ?: "Unable to fetch nested sub-link."
                    failedErrors[normKey] = errMsg
                    discoveredMap[normKey] = link.copy(
                        extractionStatus = "FAILED",
                        errorMessage = errMsg
                    )
                }
            }
        }

        return Result.success(
            TheoryCrawlReport(
                mainSnapshot = mainSnap.copy(internalSubLinks = discoveredMap.values.toList()),
                discoveredLinks = discoveredMap.values.toList(),
                extractedSnapshotsByNormUrl = extractedMap,
                failedLinkErrors = failedErrors,
                warnings = warnings
            )
        )
    }

    /**
     * Safely fetches and extracts a single discovered internal sub-link belonging to [parentUrl].
     * Enforces same-host ownership and SSRF safety. Never invents missing content.
     */
    suspend fun extractSingleSubLink(
        context: Context,
        parentUrl: String,
        subLink: DiscoveredSubLink
    ): Result<ExtractedUrlArticleSnapshot> {
        val parentHost = runCatching { normalizeSubLinkHost(URI(parentUrl.trim()).host.orEmpty()) }.getOrDefault("")
        val subHost = runCatching { normalizeSubLinkHost(URI(subLink.url.trim()).host.orEmpty()) }.getOrDefault("")
        if (parentHost.isBlank() || subHost.isBlank() || parentHost != subHost) {
            return Result.failure(IllegalArgumentException("Sub-link host does not match the parent website."))
        }
        val (safe, reason) = isSafePublicArticleUrl(subLink.url)
        if (!safe) {
            return Result.failure(IllegalArgumentException(reason))
        }
        return fetchOriginalArticleIfNeeded(
            context = context,
            rawUrl = subLink.url,
            existingTitle = subLink.title,
            forceRefresh = true
        )
    }

    private val ARTICLE_CLUTTER_LINE_REGEX = Regex(
        """^(?:advertisement|sponsored(?:\s+content)?|promoted|helpline(?:\s+number|\s+no\.?)?\s*[:\-]|toll[\s-]*free(?:\s+number|\s+no\.?)?\s*[:\-]|customer\s+care\s*[:\-]|call\s+us\s*[:\-]|read\s+also\s*[:\-]|also\s+read\s*[:\-]|recommended\s+(?:articles|posts|stories|reads)\b|related\s+(?:articles|posts|stories|news)\b|trending\s+(?:now|articles|news)\b|follow\s+us\s+on\b|join\s+(?:our\s+)?(?:telegram|whatsapp|channel|community)\b|subscribe\s+(?:to\s+)?(?:our\s+)?newsletter\b|download\s+(?:our\s+)?app\b|copyright\s*©|©\s*\d{4}|all\s+rights\s+reserved\b|terms\s+(?:of\s+use|&\s+conditions)\b|privacy\s+policy\b|cookie\s+policy\b|back\s+to\s+top\b|share\s+(?:this\s+article|on\s+(?:facebook|twitter|whatsapp|linkedin|telegram))\b)""",
        RegexOption.IGNORE_CASE
    )

    private fun isArticleClutterLine(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return true
        return ARTICLE_CLUTTER_LINE_REGEX.containsMatchIn(trimmed)
    }

    private fun extractTableAsMarkdown(tableHtml: String, baseUrl: String): String {
        val rowRegex = Regex("<tr\\b[^>]*>([\\s\\S]*?)</tr>", RegexOption.IGNORE_CASE)
        val cellRegex = Regex("<(th|td)\\b[^>]*>([\\s\\S]*?)</\\1>", RegexOption.IGNORE_CASE)
        val rows = rowRegex.findAll(tableHtml).mapNotNull { rowMatch ->
            val cells = cellRegex.findAll(rowMatch.groupValues[1]).map { cellMatch ->
                cleanInlineTextPreservingFormatting(cellMatch.groupValues[2], baseUrl)
                    .replace("|", "\\|")
                    .ifBlank { "-" }
            }.toList()
            cells.takeIf { it.isNotEmpty() }
        }.toList()
        if (rows.isEmpty()) return ""
        val colCount = rows.maxOf { it.size }.coerceAtLeast(1)
        val normalizedRows = rows.map { row ->
            if (row.size == colCount) row else row + List(colCount - row.size) { "-" }
        }
        val header = "| ${normalizedRows.first().joinToString(" | ")} |"
        val separator = "| ${List(colCount) { "---" }.joinToString(" | ")} |"
        val body = normalizedRows.drop(1).joinToString("\n") { "| ${it.joinToString(" | ")} |" }
        return if (body.isBlank()) "$header\n$separator" else "$header\n$separator\n$body"
    }

    private data class JsonLdArticleMetadata(
        val headline: String = "",
        val description: String = "",
        val articleBody: String = "",
        val author: String = "",
        val publisher: String = "",
        val datePublished: String = "",
        val image: String = ""
    )

    private fun extractJsonLdMetadata(html: String): JsonLdArticleMetadata {
        val scriptRegex = Regex(
            "<script\\b[^>]*type=[\"']application/ld\\+json[\"'][^>]*>([\\s\\S]*?)</script>",
            RegexOption.IGNORE_CASE
        )
        var headline = ""
        var description = ""
        var articleBody = ""
        var author = ""
        var publisher = ""
        var datePublished = ""
        var image = ""

        fun inspectElement(elem: com.google.gson.JsonElement?) {
            if (elem == null || elem.isJsonNull) return
            if (elem.isJsonArray) {
                elem.asJsonArray.forEach { inspectElement(it) }
                return
            }
            if (!elem.isJsonObject) return
            val obj = elem.asJsonObject
            if (obj.has("@graph")) {
                inspectElement(obj.get("@graph"))
            }
            if (headline.isBlank()) {
                headline = obj.get("headline")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
                    .ifBlank { obj.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty() }
            }
            if (description.isBlank()) {
                description = obj.get("description")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            }
            if (articleBody.isBlank()) {
                articleBody = obj.get("articleBody")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            }
            if (datePublished.isBlank()) {
                datePublished = obj.get("datePublished")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            }
            if (author.isBlank()) {
                val authorEl = obj.get("author")
                author = when {
                    authorEl == null || authorEl.isJsonNull -> ""
                    authorEl.isJsonPrimitive -> authorEl.asString.trim()
                    authorEl.isJsonObject -> authorEl.asJsonObject.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
                    authorEl.isJsonArray -> authorEl.asJsonArray.firstOrNull()?.let { first ->
                        if (first.isJsonObject) first.asJsonObject.get("name")?.asString?.trim().orEmpty()
                        else if (first.isJsonPrimitive) first.asString.trim() else ""
                    }.orEmpty()
                    else -> ""
                }
            }
            if (publisher.isBlank()) {
                val pubEl = obj.get("publisher")
                if (pubEl != null && pubEl.isJsonObject) {
                    publisher = pubEl.asJsonObject.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
                }
            }
            if (image.isBlank()) {
                val imgEl = obj.get("image")
                image = when {
                    imgEl == null || imgEl.isJsonNull -> ""
                    imgEl.isJsonPrimitive -> imgEl.asString.trim()
                    imgEl.isJsonObject -> imgEl.asJsonObject.get("url")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
                    imgEl.isJsonArray -> imgEl.asJsonArray.firstOrNull()?.let { first ->
                        if (first.isJsonPrimitive) first.asString.trim()
                        else if (first.isJsonObject) first.asJsonObject.get("url")?.asString?.trim().orEmpty() else ""
                    }.orEmpty()
                    else -> ""
                }
            }
        }

        scriptRegex.findAll(html).forEach { match ->
            val jsonRaw = match.groupValues[1].trim()
            if (jsonRaw.isNotBlank()) {
                runCatching {
                    com.google.gson.JsonParser.parseString(jsonRaw)
                }.getOrNull()?.let { inspectElement(it) }
            }
        }

        return JsonLdArticleMetadata(
            headline = decodeHtmlEntities(headline),
            description = decodeHtmlEntities(description),
            articleBody = decodeHtmlEntities(articleBody),
            author = decodeHtmlEntities(author),
            publisher = decodeHtmlEntities(publisher),
            datePublished = datePublished,
            image = image
        )
    }

    private fun formatPlainBodyToMarkdown(rawBody: String): String {
        val cleaned = rawBody.replace("\r\n", "\n").trim()
        if (cleaned.isBlank()) return ""
        val paragraphs = cleaned.split(Regex("\\n+"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotBlank() }
        if (paragraphs.size >= 2) {
            return paragraphs.joinToString("\n")
        }
        return cleaned.split(Regex("(?<=[.!?])\\s+(?=[A-Z0-9])"))
            .chunked(2)
            .joinToString("\n") { it.joinToString(" ").trim() }
            .trim()
    }

    private fun extractMetaContent(html: String, nameOrProp: String): String {
        val pattern = Regex(
            "<meta\\b[^>]*(?:property|name)=[\"']${Regex.escape(nameOrProp)}[\"'][^>]*content=[\"']([^\"']*)[\"'][^>]*>|" +
                "<meta\\b[^>]*content=[\"']([^\"']*)[\"'][^>]*(?:property|name)=[\"']${Regex.escape(nameOrProp)}[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        )
        val m = pattern.find(html) ?: return ""
        val raw = m.groupValues[1].ifBlank { m.groupValues[2] }
        return decodeHtmlEntities(raw).trim()
    }

    private fun cleanInlineTextPreservingFormatting(raw: String, baseUrl: String): String {
        // Preserve visible link text from the main article body without following the URL.
        val withLinks = Regex("<a\\b[^>]*href=[\"']([^\"']*)[\"'][^>]*>([\\s\\S]*?)</a>", RegexOption.IGNORE_CASE)
            .replace(raw) { m ->
                val label = cleanInlineText(m.groupValues[2])
                label
            }
        val boldNormalized = withLinks
            .replace(Regex("<(?:strong|b)[^>]*>([\\s\\S]*?)</(?:strong|b)>", RegexOption.IGNORE_CASE), "**$1**")
        return cleanInlineText(boldNormalized)
    }

    private fun cleanInlineText(raw: String): String {
        val noTags = raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
        return decodeHtmlEntities(noTags)
            .replace(Regex("[ \\t\\r\\n]+"), " ")
            .trim()
    }

    private fun decodeHtmlEntities(input: String): String {
        var out = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&ndash;", "-")
            .replace("&mdash;", "—")
            .replace("&lsquo;", "'")
            .replace("&rsquo;", "'")
            .replace("&ldquo;", "\"")
            .replace("&rdquo;", "\"")
        out = Regex("&#(\\d+);").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..65535) code.toChar().toString() else ""
        }
        out = Regex("&#x([0-9A-Fa-f]+);").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 32..65535) code.toChar().toString() else ""
        }
        return out
    }

    private fun resolveHttpUrl(baseUrl: String, candidate: String): String {
        val trimmed = candidate.trim()
        if (trimmed.isBlank() || trimmed.startsWith("data:", ignoreCase = true)) return ""
        val resolved = runCatching {
            if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                trimmed
            } else {
                URI(baseUrl.trim()).resolve(trimmed).toString()
            }
        }.getOrDefault("")
        return if (ExternalArticleUtils.isValidHttpUrl(resolved)) resolved else ""
    }

    private fun isNoiseImageUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("favicon") ||
            lower.contains("pixel") ||
            lower.contains("1x1") ||
            lower.contains("doubleclick") ||
            lower.contains("gravatar.com/avatar")
    }

    // =========================================================================
    // PERSISTENT URL FETCH & TRANSLATION CACHE
    // =========================================================================

    fun getCachedFetchedArticle(context: Context?, url: String): ExtractedUrlArticleSnapshot? {
        val key = ExternalArticleUtils.normalizeExternalArticleUrl(url)
            .ifBlank { url.trim().lowercase(Locale.US) }
        if (key.isBlank()) return null
        memoryFetchCache[key]?.let { return it }
        val json = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.getString("$KEY_FETCH_PREFIX$key", null)
            ?: return null
        return runCatching {
            gson.fromJson(json, ExtractedUrlArticleSnapshot::class.java)?.also {
                memoryFetchCache[key] = it
            }
        }.getOrNull()
    }

    private fun cacheFetchedArticle(context: Context?, snapshot: ExtractedUrlArticleSnapshot) {
        if (snapshot.normalizedUrl.isBlank()) return
        memoryFetchCache[snapshot.normalizedUrl] = snapshot
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString("$KEY_FETCH_PREFIX${snapshot.normalizedUrl}", gson.toJson(snapshot))
            ?.apply()
    }

    private fun buildTranslationCacheKey(contentHash: String, normalizedUrl: String, langCode: String): String {
        val basis = contentHash.ifBlank { normalizedUrl }
        return "${basis}_${normalizeTranslationLanguageCode(langCode)}"
    }

    private fun getCachedTranslation(
        context: Context?,
        contentHash: String,
        normalizedUrl: String,
        langCode: String
    ): CachedTranslatedArticleSegment? {
        val key = buildTranslationCacheKey(contentHash, normalizedUrl, langCode)
        memoryTranslationCache[key]?.let { return it }
        val json = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.getString("$KEY_TRANS_PREFIX$key", null)
            ?: return null
        return runCatching {
            gson.fromJson(json, CachedTranslatedArticleSegment::class.java)?.also {
                memoryTranslationCache[key] = it
            }
        }.getOrNull()
    }

    private fun putCachedTranslation(
        context: Context?,
        segment: CachedTranslatedArticleSegment
    ) {
        if (segment.cacheKey.isBlank()) return
        memoryTranslationCache[segment.cacheKey] = segment
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString("$KEY_TRANS_PREFIX${segment.cacheKey}", gson.toJson(segment))
            ?.apply()
    }

    suspend fun fetchOriginalArticleIfNeeded(
        context: Context?,
        rawUrl: String,
        existingContent: String = "",
        existingTitle: String = "",
        existingSummary: String = "",
        existingImages: List<String> = emptyList(),
        existingHash: String = "",
        forceRefresh: Boolean = false
    ): Result<ExtractedUrlArticleSnapshot> {
        val normUrl = ExternalArticleUtils.normalizeExternalArticleUrl(rawUrl)
        if (!forceRefresh && existingContent.isNotBlank()) {
            val hash = existingHash.ifBlank { computeContentHash(existingTitle, existingSummary, existingContent) }
            val snap = ExtractedUrlArticleSnapshot(
                normalizedUrl = normUrl.ifBlank { rawUrl.trim() },
                sourceUrl = rawUrl.trim(),
                title = existingTitle,
                summary = existingSummary,
                markdownContent = existingContent,
                imageUrls = existingImages,
                contentHash = hash
            )
            return Result.success(snap)
        }
        if (!forceRefresh) {
            getCachedFetchedArticle(context, rawUrl)?.let { cached ->
                if (cached.markdownContent.isNotBlank()) {
                    return Result.success(cached)
                }
            }
        }
        val htmlRes = fetchHtmlSafely(rawUrl)
        if (htmlRes.isFailure) {
            return Result.failure(htmlRes.exceptionOrNull() ?: IllegalStateException("Failed to load URL"))
        }
        val extracted = extractArticleFromHtml(htmlRes.getOrThrow(), rawUrl)
        cacheFetchedArticle(context, extracted)
        return Result.success(extracted)
    }

    // =========================================================================
    // 2-LANGUAGE FETCH + AUTO-PREPARE PIPELINE (CURRENT AFFAIRS & SYLLABUS URLS)
    // =========================================================================

    suspend fun fetchAndPrepareTranslationsForCurrentAffair(
        context: Context?,
        article: CurrentAffair,
        targetLanguageCodes: List<String>,
        forceRefresh: Boolean = false,
        persistToStore: Boolean = true
    ): Pair<CurrentAffair, UrlArticlePrepareResult> {
        val rawUrl = article.externalUrl.ifBlank { article.sourceUrl.orEmpty() }
        var fetchErr: String? = null
        val snap = if ((article.isExternalArticle || article.content.isBlank()) && ExternalArticleUtils.isValidHttpUrl(rawUrl)) {
            val res = fetchOriginalArticleIfNeeded(
                context = context,
                rawUrl = rawUrl,
                existingContent = article.content,
                existingTitle = article.title,
                existingSummary = article.summary,
                existingImages = (article.articleImages as List<String>?).orEmpty(),
                existingHash = (article.sourceContentHash as String?).orEmpty(),
                forceRefresh = forceRefresh
            )
            if (res.isFailure) {
                fetchErr = res.exceptionOrNull()?.message
                null
            } else {
                res.getOrNull()
            }
        } else {
            null
        }

        val effectiveTitle = article.title.ifBlank { snap?.title.orEmpty() }
        val effectiveSummary = article.summary.ifBlank { snap?.summary.orEmpty() }
        val effectiveContent = when {
            snap != null && (forceRefresh || article.content.isBlank()) && snap.markdownContent.isNotBlank() -> snap.markdownContent
            article.content.isNotBlank() -> article.content
            else -> snap?.markdownContent.orEmpty()
        }
        val hashContent = listOf(
            effectiveContent,
            article.keyPoints.filter { it.isNotBlank() }.joinToString("\n"),
            article.explanation.orEmpty()
        ).filter { it.isNotBlank() }.joinToString("\n")
        val newHash = computeContentHash(effectiveTitle, effectiveSummary, hashContent)
        val sourceChanged = !article.sourceContentHash.isNullOrBlank() &&
            newHash.isNotBlank() &&
            article.sourceContentHash != newHash

        val titles = (article.localizedTitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val subtitles = (article.localizedSubtitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val summaries = (article.localizedSummaries as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val contents = (article.localizedContents as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val localizedPoints = (article.localizedKeyPoints as Map<String, List<String>>?)?.toMutableMap() ?: mutableMapOf()
        val localizedExplanations = (article.localizedExplanations as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val approvals = (article.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (article.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (article.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val rejections = (article.translationRejectionNotes as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val updatedImageItems = article.resolveImageItems().toMutableList()

        titles["en"] = effectiveTitle
        if (article.subtitle.isNotBlank()) subtitles["en"] = article.subtitle
        if (effectiveSummary.isNotBlank()) summaries["en"] = effectiveSummary
        if (effectiveContent.isNotBlank()) contents["en"] = effectiveContent
        if (article.keyPoints.isNotEmpty()) localizedPoints["en"] = article.keyPoints
        article.explanation?.takeIf { it.isNotBlank() }?.let { localizedExplanations["en"] = it }
        approvals["en"] = true
        statuses["en"] = TranslationWorkflowStatus.APPROVED.code

        val normUrl = ExternalArticleUtils.normalizeExternalArticleUrl(rawUrl)
        val nonEnglishTargets = targetLanguageCodes
            .filterNot { LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .map { normalizeTranslationLanguageCode(it) }
            .filter { it.isNotBlank() && it != "en" }
            .distinct()

        val prepared = mutableListOf<String>()
        val failed = mutableMapOf<String, String>()
        var cacheHits = 0

        for (lang in nonEnglishTargets) {
            val alreadyValidSameHash = !forceRefresh && !sourceChanged &&
                article.hasLocalizedText(lang) &&
                (effectiveTitle.isBlank() || !titles[lang].isNullOrBlank()) &&
                (effectiveContent.isBlank() || !contents[lang].isNullOrBlank()) &&
                article.resolvedTranslationStatus(lang) != TranslationWorkflowStatus.FAILED
            if (alreadyValidSameHash) {
                prepared.add(lang)
                cacheHits++
                continue
            }

            val canUseLegacyCache = article.keyPoints.none { it.isNotBlank() } &&
                article.explanation.isNullOrBlank() &&
                article.subtitle.isBlank() &&
                updatedImageItems.none { it.caption.isNotBlank() }
            val cachedSeg = if (!forceRefresh && canUseLegacyCache) getCachedTranslation(context, newHash, normUrl, lang) else null
            if (cachedSeg != null && cachedSeg.statusCode != TranslationWorkflowStatus.FAILED.code &&
                (effectiveContent.isBlank() || cachedSeg.content.isNotBlank())
            ) {
                if (cachedSeg.title.isNotBlank()) titles[lang] = cachedSeg.title
                if (cachedSeg.summary.isNotBlank()) summaries[lang] = cachedSeg.summary
                if (cachedSeg.content.isNotBlank()) contents[lang] = cachedSeg.content
                statuses[lang] = TranslationWorkflowStatus.PENDING.code
                approvals[lang] = false
                errors.remove(lang)
                prepared.add(lang)
                cacheHits++
                continue
            }

            val outcome = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
                title = effectiveTitle,
                summary = effectiveSummary,
                content = effectiveContent,
                keyPoints = article.keyPoints,
                targetLanguageCode = lang,
                explanation = article.explanation.orEmpty()
            )
            if (outcome.title.isNotBlank()) titles[lang] = outcome.title
            if (outcome.summary.isNotBlank()) summaries[lang] = outcome.summary
            if (outcome.content.isNotBlank()) contents[lang] = outcome.content
            if (outcome.keyPoints.isNotEmpty()) localizedPoints[lang] = outcome.keyPoints
            if (outcome.explanation.isNotBlank()) localizedExplanations[lang] = outcome.explanation

            // Translate subtitle & inline image captions without ever altering image URLs or storage paths
            if (article.subtitle.isNotBlank()) {
                val subRes = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
                    title = article.subtitle,
                    summary = "",
                    content = "",
                    targetLanguageCode = lang
                )
                if (subRes.title.isNotBlank()) {
                    subtitles[lang] = subRes.title
                }
            }
            for (idx in updatedImageItems.indices) {
                val img = updatedImageItems[idx]
                if (img.caption.isNotBlank()) {
                    val capRes = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
                        title = img.caption,
                        summary = "",
                        content = "",
                        targetLanguageCode = lang
                    )
                    if (capRes.title.isNotBlank()) {
                        val nextCaptions = img.localizedCaptions.toMutableMap().apply {
                            put("en", img.caption)
                            put(lang, capRes.title)
                        }
                        updatedImageItems[idx] = img.copy(localizedCaptions = nextCaptions)
                    }
                }
            }

            if (outcome.isSuccess) {
                statuses[lang] = TranslationWorkflowStatus.PENDING.code
                approvals[lang] = false
                errors.remove(lang)
                rejections.remove(lang)
                prepared.add(lang)
                putCachedTranslation(
                    context,
                    CachedTranslatedArticleSegment(
                        cacheKey = buildTranslationCacheKey(newHash, normUrl, lang),
                        languageCode = lang,
                        title = outcome.title,
                        summary = outcome.summary,
                        content = outcome.content,
                        statusCode = TranslationWorkflowStatus.PENDING.code
                    )
                )
            } else {
                val msg = outcome.errorMessage.ifBlank { "Translation failed for $lang" }
                statuses[lang] = TranslationWorkflowStatus.FAILED.code
                approvals[lang] = false
                errors[lang] = msg
                failed[lang] = msg
            }
        }

        val mergedImages = ((article.articleImages as List<String>?).orEmpty() + snap?.imageUrls.orEmpty())
            .filter { ExternalArticleUtils.isValidHttpUrl(it) }
            .distinct()
        val effectiveWarning = when {
            snap?.extractionWarning?.isNotBlank() == true -> snap.extractionWarning
            !fetchErr.isNullOrBlank() && effectiveContent.isBlank() -> fetchErr
            else -> article.extractionWarning
        }.orEmpty()
        val effectivePartial = (snap?.isPartialExtraction == true) ||
            (!fetchErr.isNullOrBlank() && effectiveContent.isBlank()) ||
            article.isPartialExtraction

        val updated = article.copy(
            title = effectiveTitle,
            summary = effectiveSummary,
            content = effectiveContent,
            imageUrl = article.imageUrl?.takeIf { it.isNotBlank() } ?: mergedImages.firstOrNull(),
            articleImages = mergedImages,
            articleImageItems = updatedImageItems,
            localizedTitles = titles,
            localizedSubtitles = subtitles,
            localizedSummaries = summaries,
            localizedContents = contents,
            localizedKeyPoints = localizedPoints,
            localizedExplanations = localizedExplanations,
            approvedLanguages = approvals,
            translationStatuses = statuses,
            translationErrors = errors,
            translationRejectionNotes = rejections,
            sourceContentHash = newHash,
            fetchedAt = snap?.fetchedAt ?: article.fetchedAt,
            updatedAt = System.currentTimeMillis(),
            isPartialExtraction = effectivePartial,
            extractionWarning = effectiveWarning
        )
        val persistenceError = if (persistToStore) {
            val saved = FirebaseSyncManager.syncCurrentAffairsArticleToFirestoreAndAwait(updated)
            if (saved.isSuccess) {
                SampleData.upsertCurrentAffairLocalOnly(updated)
                null
            } else {
                saved.exceptionOrNull()?.message ?: "Unable to save the translated article."
            }
        } else null
        return updated to UrlArticlePrepareResult(
            preparedLanguages = prepared,
            failedLanguages = failed,
            reusedFromCacheCount = cacheHits,
            fetchError = fetchErr,
            isPartialExtraction = effectivePartial,
            extractionWarning = effectiveWarning,
            persistenceError = persistenceError
        )
    }

    suspend fun fetchAndPrepareTranslationsForWebUrl(
        context: Context?,
        urlModel: WebUrlContentModel,
        targetLanguageCodes: List<String>,
        isUniversalCa: Boolean = false,
        forceRefresh: Boolean = false,
        persistToStore: Boolean = true
    ): Pair<WebUrlContentModel, UrlArticlePrepareResult> {
        val rawUrl = urlModel.normalizedUrl.ifBlank { urlModel.url }
        var fetchErr: String? = null
        val snapRes = fetchOriginalArticleIfNeeded(
            context = context,
            rawUrl = rawUrl,
            existingContent = (urlModel.content as String?).orEmpty(),
            existingTitle = urlModel.title,
            existingSummary = (urlModel.summary as String?).orEmpty(),
            existingImages = (urlModel.articleImages as List<String>?).orEmpty(),
            existingHash = (urlModel.sourceContentHash as String?).orEmpty(),
            forceRefresh = forceRefresh
        )
        val snap = if (snapRes.isSuccess) snapRes.getOrNull() else {
            fetchErr = snapRes.exceptionOrNull()?.message
            null
        }

        val effectiveTitle = urlModel.title.ifBlank { snap?.title.orEmpty() }
        val effectiveSummary = (urlModel.summary as String?).orEmpty().ifBlank { snap?.summary.orEmpty() }
        val baseContent = (urlModel.content as String?).orEmpty()
        val effectiveContent = when {
            snap != null && (forceRefresh || baseContent.isBlank()) && snap.markdownContent.isNotBlank() -> snap.markdownContent
            baseContent.isNotBlank() -> baseContent
            else -> snap?.markdownContent.orEmpty()
        }
        val newHash = computeContentHash(effectiveTitle, effectiveSummary, effectiveContent)
        val oldHash = (urlModel.sourceContentHash as String?).orEmpty()
        val sourceChanged = oldHash.isNotBlank() && newHash.isNotBlank() && oldHash != newHash

        val titles = (urlModel.localizedTitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val summaries = (urlModel.localizedSummaries as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val contents = (urlModel.localizedContents as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val approvals = (urlModel.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (urlModel.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (urlModel.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val rejections = (urlModel.translationRejectionNotes as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()

        titles["en"] = effectiveTitle
        if (effectiveSummary.isNotBlank()) summaries["en"] = effectiveSummary
        if (effectiveContent.isNotBlank()) contents["en"] = effectiveContent
        approvals["en"] = true
        statuses["en"] = TranslationWorkflowStatus.APPROVED.code

        val normUrl = ExternalArticleUtils.normalizeExternalArticleUrl(rawUrl)
        val nonEnglishTargets = targetLanguageCodes
            .filterNot { LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .map { normalizeTranslationLanguageCode(it) }
            .filter { it.isNotBlank() && it != "en" }
            .distinct()

        val prepared = mutableListOf<String>()
        val failed = mutableMapOf<String, String>()
        var cacheHits = 0

        for (lang in nonEnglishTargets) {
            val alreadyValidSameHash = !forceRefresh && !sourceChanged &&
                urlModel.hasLocalizedText(lang) &&
                (effectiveTitle.isBlank() || !titles[lang].isNullOrBlank()) &&
                (effectiveContent.isBlank() || !contents[lang].isNullOrBlank()) &&
                urlModel.resolvedTranslationStatus(lang) != TranslationWorkflowStatus.FAILED
            if (alreadyValidSameHash) {
                prepared.add(lang)
                cacheHits++
                continue
            }

            val cachedSeg = if (!forceRefresh) getCachedTranslation(context, newHash, normUrl, lang) else null
            if (cachedSeg != null && cachedSeg.statusCode != TranslationWorkflowStatus.FAILED.code &&
                (effectiveContent.isBlank() || cachedSeg.content.isNotBlank())
            ) {
                if (cachedSeg.title.isNotBlank()) titles[lang] = cachedSeg.title
                if (cachedSeg.summary.isNotBlank()) summaries[lang] = cachedSeg.summary
                if (cachedSeg.content.isNotBlank()) contents[lang] = cachedSeg.content
                statuses[lang] = TranslationWorkflowStatus.PENDING.code
                approvals[lang] = false
                errors.remove(lang)
                prepared.add(lang)
                cacheHits++
                continue
            }

            val outcome = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
                title = effectiveTitle,
                summary = effectiveSummary,
                content = effectiveContent,
                targetLanguageCode = lang
            )
            if (outcome.isSuccess) {
                if (outcome.title.isNotBlank()) titles[lang] = outcome.title
                if (outcome.summary.isNotBlank()) summaries[lang] = outcome.summary
                if (outcome.content.isNotBlank()) contents[lang] = outcome.content
                statuses[lang] = TranslationWorkflowStatus.PENDING.code
                approvals[lang] = false
                errors.remove(lang)
                rejections.remove(lang)
                prepared.add(lang)
                putCachedTranslation(
                    context,
                    CachedTranslatedArticleSegment(
                        cacheKey = buildTranslationCacheKey(newHash, normUrl, lang),
                        languageCode = lang,
                        title = outcome.title,
                        summary = outcome.summary,
                        content = outcome.content,
                        statusCode = TranslationWorkflowStatus.PENDING.code
                    )
                )
            } else {
                val msg = outcome.errorMessage.ifBlank { "Translation failed for $lang" }
                statuses[lang] = TranslationWorkflowStatus.FAILED.code
                approvals[lang] = false
                errors[lang] = msg
                failed[lang] = msg
            }
        }

        val mergedImages = ((urlModel.articleImages as List<String>?).orEmpty() + snap?.imageUrls.orEmpty())
            .filter { ExternalArticleUtils.isValidHttpUrl(it) }
            .distinct()
        val effectiveWarning = when {
            snap?.extractionWarning?.isNotBlank() == true -> snap.extractionWarning
            !fetchErr.isNullOrBlank() && effectiveContent.isBlank() -> fetchErr
            else -> urlModel.extractionWarning
        }.orEmpty()
        val effectivePartial = (snap?.isPartialExtraction == true) ||
            (!fetchErr.isNullOrBlank() && effectiveContent.isBlank()) ||
            urlModel.isPartialExtraction

        val updated = urlModel.copy(
            title = effectiveTitle,
            summary = effectiveSummary,
            content = effectiveContent,
            articleImages = mergedImages,
            authorName = urlModel.authorName.ifBlank { snap?.authorName.orEmpty() },
            publishedDate = urlModel.publishedDate.ifBlank { snap?.publishedDate.orEmpty() },
            sourceWebsiteName = urlModel.sourceWebsiteName.ifBlank { snap?.sourceWebsiteName ?: urlModel.sourceHost },
            localizedTitles = titles,
            localizedSummaries = summaries,
            localizedContents = contents,
            approvedLanguages = approvals,
            translationStatuses = statuses,
            translationErrors = errors,
            translationRejectionNotes = rejections,
            sourceContentHash = newHash,
            fetchedAt = snap?.fetchedAt ?: urlModel.fetchedAt,
            updatedAt = System.currentTimeMillis(),
            isPartialExtraction = effectivePartial,
            extractionWarning = effectiveWarning
        )
        val persistenceError = if (persistToStore && !urlModel.id.startsWith("linked_article_")) {
            val saved = if (isUniversalCa) {
                FirebaseSyncManager.syncUniversalCaWebUrlAndAwait(updated)
            } else {
                FirebaseSyncManager.syncWebUrlContentToFirestoreAndAwait(updated)
            }
            if (saved.isSuccess) {
                if (isUniversalCa) {
                    UniversalCurrentAffairsManager.upsertCurrentAffairsWebsiteUrl(context, updated, syncToCloud = false)
                } else {
                    SampleData.updateWebUrlContentInPlace(updated, syncToCloud = false)
                }
                null
            } else {
                saved.exceptionOrNull()?.message ?: "Unable to save the translated article."
            }
        } else null
        return updated to UrlArticlePrepareResult(
            preparedLanguages = prepared,
            failedLanguages = failed,
            reusedFromCacheCount = cacheHits,
            fetchError = fetchErr,
            isPartialExtraction = effectivePartial,
            extractionWarning = effectiveWarning,
            persistenceError = persistenceError
        )
    }

    // =========================================================================
    // ADMIN VERIFY / EDIT / APPROVE / REJECT / VISIBILITY CONTROLS
    // =========================================================================

    fun saveManualTranslationEditForCurrentAffair(
        article: CurrentAffair,
        languageCode: String,
        title: String,
        summary: String,
        content: String,
        subtitle: String? = null,
        imageCaptionsById: Map<String, String>? = null
    ): CurrentAffair {
        // Verify admin session before allowing translation edits
        val ctx = SampleData.getAppContext()
        if (ctx != null && !AdminSessionManager.isSingleAdminSession(ctx)) {
            return article
        }
        val norm = normalizeTranslationLanguageCode(languageCode)
        val titles = (article.localizedTitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val subtitles = (article.localizedSubtitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val summaries = (article.localizedSummaries as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val contents = (article.localizedContents as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val approvals = (article.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (article.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (article.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val rejections = (article.translationRejectionNotes as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()

        titles[norm] = title.trim()
        if (subtitle != null) {
            subtitles[norm] = subtitle.trim()
        }
        summaries[norm] = summary.trim()
        contents[norm] = content.trim()
        val updatedImageItems = if (imageCaptionsById != null) {
            article.resolveImageItems().map { img ->
                val cap = imageCaptionsById[img.id]
                if (cap != null) {
                    val nextMap = img.localizedCaptions.toMutableMap().apply {
                        put(norm, cap.trim())
                    }
                    img.copy(
                        caption = if (norm == "en") cap.trim() else img.caption,
                        localizedCaptions = nextMap
                    )
                } else {
                    img
                }
            }
        } else {
            article.articleImageItems
        }

        if (norm == "en") {
            approvals["en"] = true
            statuses["en"] = TranslationWorkflowStatus.APPROVED.code
        } else {
            // Edited non-English translations require explicit Admin approval before publishing to students.
            approvals[norm] = false
            statuses[norm] = TranslationWorkflowStatus.PENDING.code
            errors.remove(norm)
            rejections.remove(norm)
        }
        val updated = article.copy(
            title = if (norm == "en" && title.isNotBlank()) title.trim() else article.title,
            subtitle = if (norm == "en" && subtitle != null) subtitle.trim() else article.subtitle,
            summary = if (norm == "en") summary.trim() else article.summary,
            content = if (norm == "en") content.trim() else article.content,
            articleImageItems = updatedImageItems,
            localizedTitles = titles,
            localizedSubtitles = subtitles,
            localizedSummaries = summaries,
            localizedContents = contents,
            approvedLanguages = approvals,
            translationStatuses = statuses,
            translationErrors = errors,
            translationRejectionNotes = rejections,
            updatedAt = System.currentTimeMillis()
        )
        persistCurrentAffair(updated)
        if (norm != "en") {
            TranslationHistoryManager.recordVersion(
                contentId = updated.id,
                contentType = TranslationContentType.CA_ARTICLE,
                examAppId = updated.appId,
                targetLang = norm,
                titleOrQuestion = title.trim(),
                explanationOrSummary = summary.trim(),
                bodyContent = content.trim(),
                translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION,
                approvalStatus = "PENDING",
                verifiedBy = "Admin",
                changeSummary = "Manual CA article translation edit saved"
            )
        }
        return updated
    }

    suspend fun verifyAndApproveCurrentAffairTranslation(
        article: CurrentAffair,
        languageCode: String,
        editedTitle: String? = null,
        editedSummary: String? = null,
        editedContent: String? = null,
        cloudWriter: suspend (CurrentAffair) -> Result<Unit> = {
            FirebaseSyncManager.syncCurrentAffairsArticleToFirestoreAndAwait(it)
        }
    ): Pair<CurrentAffair, TranslationValidationResult> {
        // Verify admin authorization before performing any Firestore write
        val ctx = SampleData.getAppContext()
            ?: return article to TranslationValidationResult(false, "Application context unavailable for admin authorization.")
        val authResult = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
            context = ctx,
            appId = article.appId.ifBlank { SampleData.currentActiveAppId.value }
        )
        if (authResult.isFailure) {
            return article to TranslationValidationResult(
                false,
                authResult.exceptionOrNull()?.message ?: "Admin authorization required to approve translations."
            )
        }

        val norm = normalizeTranslationLanguageCode(languageCode)
        val titles = (article.localizedTitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val summaries = (article.localizedSummaries as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val contents = (article.localizedContents as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val approvals = (article.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (article.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (article.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val rejections = (article.translationRejectionNotes as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val publishedMap = (article.publishedTranslationsAt as Map<String, Long>?)?.toMutableMap() ?: mutableMapOf()

        val finalTitle = (editedTitle ?: if (norm == "en") article.resolveLocalizedTitle("en") else titles[norm].orEmpty()).trim()
        val finalSummary = (editedSummary ?: if (norm == "en") article.resolveLocalizedSummary("en") else summaries[norm].orEmpty()).trim()
        val finalContent = (editedContent ?: if (norm == "en") article.resolveLocalizedContent("en") else contents[norm].orEmpty()).trim()

        val sourceUrl = article.externalUrl.ifBlank { article.sourceUrl.orEmpty() }
        if (article.isExternalArticle && !ExternalArticleUtils.isValidHttpUrl(sourceUrl)) {
            return article to TranslationValidationResult(false, "A valid source URL is required before publishing this article.")
        }
        val validationArticle = article.copy(
            localizedTitles = titles.toMutableMap().apply { put(norm, finalTitle) },
            localizedSummaries = summaries.toMutableMap().apply { put(norm, finalSummary) },
            localizedContents = contents.toMutableMap().apply { put(norm, finalContent) }
        )
        val check = validateCurrentAffairTranslationAccuracy(validationArticle, norm)
        if (!check.isValid) {
            return article to check
        }

        titles[norm] = finalTitle
        summaries[norm] = finalSummary
        contents[norm] = finalContent
        approvals[norm] = true
        statuses[norm] = TranslationWorkflowStatus.APPROVED.code
        errors.remove(norm)
        rejections.remove(norm)
        publishedMap[norm] = System.currentTimeMillis()

        val updated = article.copy(
            title = if (norm == "en" && finalTitle.isNotBlank()) finalTitle else article.title,
            summary = if (norm == "en") finalSummary else article.summary,
            content = if (norm == "en") finalContent else article.content,
            localizedTitles = titles,
            localizedSummaries = summaries,
            localizedContents = contents,
            approvedLanguages = approvals,
            translationStatuses = statuses,
            translationErrors = errors,
            translationRejectionNotes = rejections,
            publishedTranslationsAt = publishedMap,
            updatedAt = System.currentTimeMillis()
        )
        val saveResult = try {
            cloudWriter(updated)
        } catch (error: Exception) {
            Result.failure(error)
        }
        if (saveResult.isFailure) {
            return article to TranslationValidationResult(
                false,
                "The approved translation could not be saved to the server: ${saveResult.exceptionOrNull()?.message ?: "Please retry."}"
            )
        }
        SampleData.upsertCurrentAffairLocalOnly(updated)
        if (norm != "en") {
            TranslationMemoryAndGlossaryManager.recordMemory(
                article.resolveLocalizedTitle("en"),
                finalTitle,
                norm,
                "${article.appId}:${article.category}",
                isAdminApproved = true
            )
            TranslationHistoryManager.recordVersion(
                contentId = updated.id,
                contentType = TranslationContentType.CA_ARTICLE,
                examAppId = updated.appId,
                targetLang = norm,
                titleOrQuestion = finalTitle,
                explanationOrSummary = finalSummary,
                bodyContent = finalContent,
                translationStatus = TranslationWorkflowStatus.APPROVED,
                approvalStatus = "APPROVED",
                verifiedBy = "Admin",
                changeSummary = "Approved CA article translation"
            )
        }
        return updated to TranslationValidationResult(true)
    }

    fun rejectCurrentAffairTranslation(
        article: CurrentAffair,
        languageCode: String,
        rejectionNote: String
    ): CurrentAffair {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm == "en") return article
        val approvals = (article.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (article.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val rejections = (article.translationRejectionNotes as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (article.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()

        approvals[norm] = false
        statuses[norm] = TranslationWorkflowStatus.REJECTED.code
        rejections[norm] = rejectionNote.trim().ifBlank { "Rejected during Admin review" }
        errors.remove(norm)
        val updated = article.copy(
            approvedLanguages = approvals,
            translationStatuses = statuses,
            translationRejectionNotes = rejections,
            translationErrors = errors,
            updatedAt = System.currentTimeMillis()
        )
        persistCurrentAffair(updated)
        TranslationHistoryManager.recordVersion(
            contentId = updated.id,
            contentType = TranslationContentType.CA_ARTICLE,
            examAppId = updated.appId,
            targetLang = norm,
            titleOrQuestion = updated.resolveLocalizedTitle(norm, enforceApproval = false),
            explanationOrSummary = updated.resolveLocalizedSummary(norm, enforceApproval = false),
            bodyContent = updated.resolveLocalizedContent(norm, enforceApproval = false),
            translationStatus = TranslationWorkflowStatus.REJECTED,
            approvalStatus = "REJECTED",
            verifiedBy = "Admin",
            changeSummary = rejections[norm].orEmpty()
        )
        return updated
    }

    fun setCurrentAffairTranslationVisibility(
        article: CurrentAffair,
        translationHidden: Boolean,
        hiddenAppIds: List<String> = (article.hiddenAppIdsForTranslation as List<String>?).orEmpty()
    ): CurrentAffair {
        val updated = article.copy(
            translationHidden = translationHidden,
            hiddenAppIdsForTranslation = hiddenAppIds.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.distinct(),
            updatedAt = System.currentTimeMillis()
        )
        persistCurrentAffair(updated)
        return updated
    }

    fun saveManualTranslationEditForWebUrl(
        context: Context?,
        urlModel: WebUrlContentModel,
        languageCode: String,
        title: String,
        summary: String,
        content: String,
        isUniversalCa: Boolean = false
    ): WebUrlContentModel {
        // Verify admin session before allowing translation edits
        val ctx = context ?: SampleData.getAppContext()
        if (ctx != null && !AdminSessionManager.isSingleAdminSession(ctx)) {
            return urlModel
        }
        val norm = normalizeTranslationLanguageCode(languageCode)
        val titles = (urlModel.localizedTitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val summaries = (urlModel.localizedSummaries as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val contents = (urlModel.localizedContents as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val approvals = (urlModel.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (urlModel.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (urlModel.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val rejections = (urlModel.translationRejectionNotes as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()

        titles[norm] = title.trim()
        summaries[norm] = summary.trim()
        contents[norm] = content.trim()
        if (norm == "en") {
            approvals["en"] = true
            statuses["en"] = TranslationWorkflowStatus.APPROVED.code
        } else {
            approvals[norm] = false
            statuses[norm] = TranslationWorkflowStatus.PENDING.code
            errors.remove(norm)
            rejections.remove(norm)
        }
        val updated = urlModel.copy(
            title = if (norm == "en" && title.isNotBlank()) title.trim() else urlModel.title,
            summary = if (norm == "en") summary.trim() else urlModel.summary,
            content = if (norm == "en") content.trim() else urlModel.content,
            localizedTitles = titles,
            localizedSummaries = summaries,
            localizedContents = contents,
            approvedLanguages = approvals,
            translationStatuses = statuses,
            translationErrors = errors,
            translationRejectionNotes = rejections,
            updatedAt = System.currentTimeMillis()
        )
        val savedManual = persistWebUrl(context, updated, isUniversalCa)
        ContentFileRegistryEngine.registryRevision.intValue += 1
        if (norm != "en") {
            TranslationHistoryManager.recordVersion(
                contentId = savedManual.id,
                contentType = TranslationContentType.URL_ARTICLE,
                examAppId = savedManual.appId,
                targetLang = norm,
                titleOrQuestion = title.trim(),
                explanationOrSummary = summary.trim(),
                bodyContent = content.trim(),
                translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION,
                approvalStatus = "PENDING",
                verifiedBy = "Admin",
                changeSummary = "Manual URL article edit saved"
            )
        }
        return savedManual
    }

    suspend fun verifyAndApproveWebUrlTranslation(
        context: Context?,
        urlModel: WebUrlContentModel,
        languageCode: String,
        editedTitle: String? = null,
        editedSummary: String? = null,
        editedContent: String? = null,
        isUniversalCa: Boolean = false,
        cloudWriter: suspend (WebUrlContentModel, Boolean) -> Result<Unit> = { model, universal ->
            if (universal) {
                FirebaseSyncManager.syncUniversalCaWebUrlAndAwait(model)
            } else {
                FirebaseSyncManager.syncWebUrlContentToFirestoreAndAwait(model)
            }
        }
    ): Pair<WebUrlContentModel, TranslationValidationResult> {
        // Verify admin authorization before performing any Firestore write
        val ctx = context ?: SampleData.getAppContext()
            ?: return urlModel to TranslationValidationResult(false, "Application context unavailable for admin authorization.")
        val authResult = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
            context = ctx,
            appId = urlModel.appId.ifBlank { SampleData.currentActiveAppId.value }
        )
        if (authResult.isFailure) {
            return urlModel to TranslationValidationResult(
                false,
                authResult.exceptionOrNull()?.message ?: "Admin authorization required to approve translations."
            )
        }

        val norm = normalizeTranslationLanguageCode(languageCode)
        val titles = (urlModel.localizedTitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val summaries = (urlModel.localizedSummaries as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val contents = (urlModel.localizedContents as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val approvals = (urlModel.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (urlModel.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (urlModel.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val rejections = (urlModel.translationRejectionNotes as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val publishedMap = (urlModel.publishedTranslationsAt as Map<String, Long>?)?.toMutableMap() ?: mutableMapOf()

        val finalTitle = (editedTitle ?: if (norm == "en") urlModel.resolveLocalizedTitle("en") else titles[norm].orEmpty()).trim()
        val finalSummary = (editedSummary ?: if (norm == "en") urlModel.resolveLocalizedSummary("en") else summaries[norm].orEmpty()).trim()
        val finalContent = (editedContent ?: if (norm == "en") urlModel.resolveLocalizedContent("en") else contents[norm].orEmpty()).trim()

        val sourceUrl = urlModel.normalizedUrl.ifBlank { urlModel.url }
        if (!ExternalArticleUtils.isValidHttpUrl(sourceUrl)) {
            return urlModel to TranslationValidationResult(false, "A valid source URL is required before publishing this article.")
        }
        val check = validateArticleTranslationAccuracy(
            targetLanguageCode = norm,
            translatedTitle = finalTitle,
            translatedSummary = finalSummary,
            translatedContent = finalContent,
            englishTitle = urlModel.resolveLocalizedTitle("en"),
            englishSummary = urlModel.resolveLocalizedSummary("en"),
            englishContent = urlModel.resolveLocalizedContent("en")
        )
        if (!check.isValid) {
            return urlModel to check
        }

        titles[norm] = finalTitle
        summaries[norm] = finalSummary
        contents[norm] = finalContent
        approvals[norm] = true
        statuses[norm] = TranslationWorkflowStatus.APPROVED.code
        errors.remove(norm)
        rejections.remove(norm)
        publishedMap[norm] = System.currentTimeMillis()

        val updated = urlModel.copy(
                title = if (norm == "en" && finalTitle.isNotBlank()) finalTitle else urlModel.title,
                summary = if (norm == "en") finalSummary else urlModel.summary,
                content = if (norm == "en") finalContent else urlModel.content,
                localizedTitles = titles,
                localizedSummaries = summaries,
                localizedContents = contents,
                approvedLanguages = approvals,
                translationStatuses = statuses,
                translationErrors = errors,
                translationRejectionNotes = rejections,
                publishedTranslationsAt = publishedMap,
                isPublished = true,
                publicationStatus = "PUBLISHED",
                reviewStatus = "APPROVED",
                updatedAt = System.currentTimeMillis()
            )
        val saveResult = try {
            cloudWriter(updated, isUniversalCa)
        } catch (error: Exception) {
            Result.failure(error)
        }
        if (saveResult.isFailure) {
            return urlModel to TranslationValidationResult(
                false,
                "The approved translation could not be saved to the server: ${saveResult.exceptionOrNull()?.message ?: "Please retry."}"
            )
        }
        val saved = if (isUniversalCa) {
            UniversalCurrentAffairsManager.upsertCurrentAffairsWebsiteUrl(context, updated, syncToCloud = false)
        } else {
            SampleData.updateWebUrlContentInPlace(updated, syncToCloud = false)
        }
        ContentFileRegistryEngine.registryRevision.intValue += 1
        if (norm != "en") {
            TranslationMemoryAndGlossaryManager.recordMemory(
                urlModel.resolveLocalizedTitle("en"),
                finalTitle,
                norm,
                urlModel.appId,
                isAdminApproved = true
            )
            TranslationHistoryManager.recordVersion(
                contentId = saved.id,
                contentType = TranslationContentType.URL_ARTICLE,
                examAppId = saved.appId,
                targetLang = norm,
                titleOrQuestion = finalTitle,
                explanationOrSummary = finalSummary,
                bodyContent = finalContent,
                translationStatus = TranslationWorkflowStatus.APPROVED,
                approvalStatus = "APPROVED",
                verifiedBy = "Admin",
                changeSummary = "Approved URL article translation"
            )
        }
        return saved to TranslationValidationResult(true)
    }

    fun rejectWebUrlTranslation(
        context: Context?,
        urlModel: WebUrlContentModel,
        languageCode: String,
        rejectionNote: String,
        isUniversalCa: Boolean = false
    ): WebUrlContentModel {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm == "en") return urlModel
        val approvals = (urlModel.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (urlModel.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val rejections = (urlModel.translationRejectionNotes as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (urlModel.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        approvals[norm] = false
        statuses[norm] = TranslationWorkflowStatus.REJECTED.code
        rejections[norm] = rejectionNote.trim().ifBlank { "Rejected during Admin review" }
        errors.remove(norm)
        val saved = persistWebUrl(
            context,
            urlModel.copy(
                approvedLanguages = approvals,
                translationStatuses = statuses,
                translationRejectionNotes = rejections,
                translationErrors = errors,
                updatedAt = System.currentTimeMillis()
            ),
            isUniversalCa
        )
        TranslationHistoryManager.recordVersion(
            contentId = saved.id,
            contentType = TranslationContentType.URL_ARTICLE,
            examAppId = saved.appId,
            targetLang = norm,
            titleOrQuestion = saved.resolveLocalizedTitle(norm, enforceApproval = false),
            explanationOrSummary = saved.resolveLocalizedSummary(norm, enforceApproval = false),
            bodyContent = saved.resolveLocalizedContent(norm, enforceApproval = false),
            translationStatus = TranslationWorkflowStatus.REJECTED,
            approvalStatus = "REJECTED",
            verifiedBy = "Admin",
            changeSummary = rejections[norm].orEmpty()
        )
        return saved
    }

    fun setWebUrlTranslationVisibility(
        context: Context?,
        urlModel: WebUrlContentModel,
        translationHidden: Boolean,
        hiddenAppIds: List<String> = (urlModel.hiddenAppIdsForTranslation as List<String>?).orEmpty(),
        isUniversalCa: Boolean = false
    ): WebUrlContentModel {
        return persistWebUrl(
            context,
            urlModel.copy(
                translationHidden = translationHidden,
                hiddenAppIdsForTranslation = hiddenAppIds.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.distinct(),
                updatedAt = System.currentTimeMillis()
            ),
            isUniversalCa
        )
    }

    fun validateArticleTranslationAccuracy(
        targetLanguageCode: String,
        translatedTitle: String,
        translatedSummary: String,
        translatedContent: String,
        englishTitle: String,
        englishSummary: String,
        englishContent: String
    ): TranslationValidationResult {
        val norm = normalizeTranslationLanguageCode(targetLanguageCode)
        if (englishTitle.isBlank()) return TranslationValidationResult(false, "The source article title is missing.")
        if (translatedTitle.isBlank()) return TranslationValidationResult(false, "The translated article title is missing.")
        if (englishContent.isBlank()) return TranslationValidationResult(false, "The source article body could not be fetched. Check that the URL is accessible, then retry.")
        if (translatedContent.isBlank()) return TranslationValidationResult(false, "The translated article body is missing.")
        if (englishSummary.isNotBlank() && translatedSummary.isBlank()) {
            return TranslationValidationResult(false, "The translated article summary is missing.")
        }
        if (norm == "en") return validateArticleFormattingPreserved(englishContent, translatedContent)
        if (translatedTitle.isNotBlank()) {
            val titleCheck = EducationalTranslationEngine.validateTranslationOutput(
                targetLanguageCode = norm,
                translatedText = translatedTitle,
                sourceText = englishTitle
            )
            if (!titleCheck.isValid) {
                return TranslationValidationResult(false, "Title: ${titleCheck.errorMessage}")
            }
        }
        if (translatedSummary.isNotBlank()) {
            val sumCheck = EducationalTranslationEngine.validateTranslationOutput(
                targetLanguageCode = norm,
                translatedText = translatedSummary,
                sourceText = englishSummary
            )
            if (!sumCheck.isValid) {
                return TranslationValidationResult(false, "Summary: ${sumCheck.errorMessage}")
            }
        }
        if (translatedContent.isNotBlank()) {
            val mdLinkRegex = Regex("\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)")
            val cleanBody = translatedContent.lines()
                .filterNot { it.trim().startsWith("![") }
                .joinToString("\n") { line -> mdLinkRegex.replace(line, "$1") }
                .trim()
            val cleanSource = englishContent.lines()
                .filterNot { it.trim().startsWith("![") }
                .joinToString("\n") { line -> mdLinkRegex.replace(line, "$1") }
                .trim()
            if (cleanBody.isNotBlank()) {
                val bodyCheck = EducationalTranslationEngine.validateTranslationOutput(
                    targetLanguageCode = norm,
                    translatedText = cleanBody,
                    sourceText = cleanSource
                )
                if (!bodyCheck.isValid) {
                    return TranslationValidationResult(false, "Body: ${bodyCheck.errorMessage}")
                }
            }
        }
        return validateArticleFormattingPreserved(englishContent, translatedContent)
    }

    fun validateCurrentAffairTranslationAccuracy(
        article: CurrentAffair,
        targetLanguageCode: String
    ): TranslationValidationResult {
        val norm = normalizeTranslationLanguageCode(targetLanguageCode)
        if (norm == "en") return TranslationValidationResult(true)
        if (article.title.isBlank() && article.summary.isBlank() && article.content.isBlank() &&
            article.keyPoints.none { it.isNotBlank() } && article.explanation.isNullOrBlank()
        ) {
            return TranslationValidationResult(false, "Article source content is empty.")
        }

        val missing = article.missingLocalizedFields(norm)
        if (missing.isNotEmpty()) {
            return TranslationValidationResult(
                false,
                "Translation incomplete. Missing translated ${missing.joinToString(", ")}."
            )
        }

        val translatedTitle = (article.localizedTitles as Map<String, String>?)?.get(norm).orEmpty()
        val translatedSummary = (article.localizedSummaries as Map<String, String>?)?.get(norm).orEmpty()
        val translatedContent = (article.localizedContents as Map<String, String>?)?.get(norm).orEmpty()
        if (article.isExternalArticle || (article.title.isNotBlank() && article.content.isNotBlank())) {
            val articleCheck = validateArticleTranslationAccuracy(
                targetLanguageCode = norm,
                translatedTitle = translatedTitle,
                translatedSummary = translatedSummary,
                translatedContent = translatedContent,
                englishTitle = article.title,
                englishSummary = article.summary,
                englishContent = article.content
            )
            if (!articleCheck.isValid) return articleCheck
        } else {
            listOf(
                "Title" to (article.title to translatedTitle),
                "Summary" to (article.summary to translatedSummary),
                "Body" to (article.content to translatedContent)
            ).forEach { (label, pair) ->
                if (pair.first.isNotBlank()) {
                    val check = EducationalTranslationEngine.validateTranslationOutput(
                        targetLanguageCode = norm,
                        translatedText = pair.second,
                        sourceText = pair.first
                    )
                    if (!check.isValid) return TranslationValidationResult(false, "$label: ${check.errorMessage}")
                }
            }
            if (article.content.isNotBlank()) {
                val formatCheck = validateArticleFormattingPreserved(article.content, translatedContent)
                if (!formatCheck.isValid) return formatCheck
            }
        }

        val translatedPoints = (article.localizedKeyPoints as Map<String, List<String>>?)?.get(norm).orEmpty()
        article.keyPoints.filter { it.isNotBlank() }
            .zip(translatedPoints)
            .forEachIndexed { index, (source, translated) ->
                val check = EducationalTranslationEngine.validateTranslationOutput(
                    targetLanguageCode = norm,
                    translatedText = translated,
                    sourceText = source
                )
                if (!check.isValid) {
                    return TranslationValidationResult(false, "Key point ${index + 1}: ${check.errorMessage}")
                }
            }

        if (!article.explanation.isNullOrBlank()) {
            val check = EducationalTranslationEngine.validateTranslationOutput(
                targetLanguageCode = norm,
                translatedText = (article.localizedExplanations as Map<String, String>?)?.get(norm).orEmpty(),
                sourceText = article.explanation
            )
            if (!check.isValid) return TranslationValidationResult(false, "Exam relevance: ${check.errorMessage}")
        }
        return TranslationValidationResult(true)
    }

    private fun validateArticleFormattingPreserved(source: String, translated: String): TranslationValidationResult {
        fun count(pattern: Regex, text: String): Int = pattern.findAll(text).count()
        val structureChecks = listOf(
            Regex("(?m)^\\s*#{1,6}\\s+") to "heading",
            Regex("(?m)^\\s*(?:[-*+]\\s+|\\d+[.)]\\s+)") to "list item",
            Regex("(?m)^\\s*>\\s+") to "quote",
            Regex("(?m)^\\s*\\|.*\\|\\s*$") to "table row"
        )
        structureChecks.forEach { (pattern, label) ->
            if (count(pattern, source) != count(pattern, translated)) {
                return TranslationValidationResult(false, "The translated article is missing or changes a source $label.")
            }
        }
        val sourceUrls = Regex("https?://[^\\s)\\]>]+", RegexOption.IGNORE_CASE)
            .findAll(source).map { it.value.trimEnd('.', ',', ';') }.toSet()
        if (sourceUrls.any { it !in translated }) {
            return TranslationValidationResult(false, "The translated article is missing a source link or image URL.")
        }
        val sourceParagraphs = source.split(Regex("\\n\\s*\\n+")).count { it.isNotBlank() }
        val translatedParagraphs = translated.split(Regex("\\n\\s*\\n+")).count { it.isNotBlank() }
        if (sourceParagraphs != translatedParagraphs) {
            return TranslationValidationResult(false, "The translated article does not preserve the source paragraph structure.")
        }
        return TranslationValidationResult(true)
    }

    private fun isClutterImageUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("logo") ||
            lower.contains("favicon") ||
            lower.contains("avatar") ||
            lower.contains("icon") ||
            lower.contains("badge") ||
            lower.contains("banner-ad") ||
            lower.contains("ads/")
    }

    private fun isClutterArticleLine(line: String): Boolean {
        val lower = line.trim().lowercase(Locale.US)
        if (lower.isBlank()) return true
        if (Regex("^(?:related articles?|recommended articles?|also read|read more|must read|trending now|popular posts|advertisement|sponsored|helpline|toll[-\\s]?free|customer care|follow us|subscribe to|join our telegram|join whatsapp)\\b").containsMatchIn(lower)) {
            return true
        }
        if (lower.contains("helpline") && Regex("\\b\\d{3,5}[-\\s]?\\d{3,8}\\b").containsMatchIn(lower)) {
            return true
        }
        return false
    }

    /**
     * Translates an External URL CurrentAffair into a single target medium (`te`, `hi`, etc.)
     * while keeping the English source untouched and optionally preserving any existing manual edits.
     * Newly generated translations are stored as `PENDING` and never auto-published.
     */
    suspend fun translateCurrentAffairIntoMedium(
        article: CurrentAffair,
        targetLanguageCode: String,
        preserveManualEdits: Boolean = true,
        translator: suspend (String, String, String, String) -> ArticleTranslationOutcome = { title, summary, content, lang ->
            EducationalTranslationEngine.translateArticleIntoLanguageAsync(
                title = title,
                summary = summary,
                content = content,
                targetLanguageCode = lang
            )
        }
    ): Result<CurrentAffair> {
        val norm = normalizeTranslationLanguageCode(targetLanguageCode)
        if (norm.isBlank() || norm == "en") {
            return Result.failure(IllegalArgumentException("Select a non-English target language."))
        }
        val enTitle = article.resolveLocalizedTitle("en", enforceApproval = false).ifBlank { article.title }.trim()
        val enSummary = article.resolveLocalizedSummary("en", enforceApproval = false).ifBlank { article.summary }.trim()
        val enContent = article.resolveLocalizedContent("en", enforceApproval = false).ifBlank { article.content }.trim()
        if (enTitle.isBlank() || enContent.isBlank()) {
            return Result.failure(IllegalArgumentException("English source title and article body are required before translating."))
        }

        val isManual = article.manuallyEditedLanguages[norm] == true
        if (preserveManualEdits && isManual && !(article.localizedContents as Map<String, String>?)?.get(norm).isNullOrBlank()) {
            return Result.success(article)
        }

        val outcome = runCatching { translator(enTitle, enSummary, enContent, norm) }
            .getOrElse { err ->
                ArticleTranslationOutcome(
                    title = "",
                    summary = "",
                    content = "",
                    keyPoints = emptyList(),
                    status = TranslationWorkflowStatus.FAILED,
                    errorMessage = err.message ?: "Translation failed."
                )
            }

        val titles = (article.localizedTitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val summaries = (article.localizedSummaries as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val contents = (article.localizedContents as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val approvals = (article.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (article.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (article.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()

        titles["en"] = enTitle
        if (enSummary.isNotBlank()) summaries["en"] = enSummary
        contents["en"] = enContent
        approvals["en"] = true

        if (!outcome.isSuccess) {
            statuses[norm] = TranslationWorkflowStatus.FAILED.code
            approvals[norm] = false
            errors[norm] = outcome.errorMessage.ifBlank { "Translation failed for $norm" }
            val failedUpdated = article.copy(
                localizedTitles = titles,
                localizedSummaries = summaries,
                localizedContents = contents,
                approvedLanguages = approvals,
                translationStatuses = statuses,
                translationErrors = errors,
                updatedAt = System.currentTimeMillis()
            )
            persistCurrentAffair(failedUpdated)
            return Result.failure(IllegalStateException(errors[norm]))
        }

        titles[norm] = outcome.title.ifBlank { titles[norm].orEmpty() }
        if (outcome.summary.isNotBlank()) summaries[norm] = outcome.summary
        contents[norm] = outcome.content.ifBlank { contents[norm].orEmpty() }
        approvals[norm] = false
        statuses[norm] = TranslationWorkflowStatus.PENDING.code
        errors.remove(norm)

        val updated = article.copy(
            localizedTitles = titles,
            localizedSummaries = summaries,
            localizedContents = contents,
            approvedLanguages = approvals,
            translationStatuses = statuses,
            translationErrors = errors,
            updatedAt = System.currentTimeMillis()
        )
        persistCurrentAffair(updated)
        return Result.success(updated)
    }

    /**
     * Saves Admin's manual edits for a single language version independently, preserving the
     * English master and marking `manuallyEditedLanguages[languageCode] = true` so subsequent
     * regenerations never overwrite manual corrections.
     */
    fun saveManualCurrentAffairTranslation(
        article: CurrentAffair,
        languageCode: String,
        editedTitle: String,
        editedSummary: String,
        editedContent: String
    ): Result<CurrentAffair> {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm.isBlank() || norm == "en") {
            return Result.failure(IllegalArgumentException("Use the English editor to modify the English master."))
        }
        val cleanTitle = editedTitle.trim()
        val cleanSummary = editedSummary.trim()
        val cleanContent = editedContent.trim()
        if (cleanTitle.isBlank() || cleanContent.isBlank()) {
            return Result.failure(IllegalArgumentException("Translated title and article content cannot be blank."))
        }

        val titles = (article.localizedTitles as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val summaries = (article.localizedSummaries as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val contents = (article.localizedContents as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val statuses = (article.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val errors = (article.translationErrors as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val manualFlags = article.manuallyEditedLanguages.toMutableMap()

        titles["en"] = article.resolveLocalizedTitle("en", enforceApproval = false).ifBlank { article.title }
        contents["en"] = article.resolveLocalizedContent("en", enforceApproval = false).ifBlank { article.content }
        titles[norm] = cleanTitle
        if (cleanSummary.isNotBlank()) summaries[norm] = cleanSummary else summaries.remove(norm)
        contents[norm] = cleanContent
        statuses[norm] = TranslationWorkflowStatus.PENDING.code
        errors.remove(norm)
        manualFlags[norm] = true

        val updated = article.copy(
            localizedTitles = titles,
            localizedSummaries = summaries,
            localizedContents = contents,
            translationStatuses = statuses,
            translationErrors = errors,
            manuallyEditedLanguages = manualFlags,
            updatedAt = System.currentTimeMillis()
        )
        persistCurrentAffair(updated)
        return Result.success(updated)
    }

    /**
     * Publishes a completed medium translation of an External URL CurrentAffair strictly to
     * explicitly selected, language-compatible apps without overwriting any other language versions.
     */
    fun publishCurrentAffairMediumToSelectedApps(
        article: CurrentAffair,
        languageCode: String,
        selectedAppIds: Collection<String>
    ): Result<CurrentAffair> {
        val norm = normalizeTranslationLanguageCode(languageCode)
        if (norm.isBlank() || norm == "en") {
            return Result.failure(IllegalArgumentException("Select a non-English language to publish."))
        }
        val check = validateCurrentAffairTranslationAccuracy(article, norm)
        if (!check.isValid) {
            return Result.failure(IllegalStateException(check.errorMessage))
        }
        val compatibleAppIds = CurrentAffairsTranslationManager.filterExplicitlyCompatibleAppIds(selectedAppIds, norm)
        if (compatibleAppIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one app configured for language '$norm'."))
        }

        val approvals = (article.approvedLanguages as Map<String, Boolean>?)?.toMutableMap() ?: mutableMapOf("en" to true)
        val statuses = (article.translationStatuses as Map<String, String>?)?.toMutableMap() ?: mutableMapOf()
        val publishedMap = (article.publishedTranslationsAt as Map<String, Long>?)?.toMutableMap() ?: mutableMapOf()
        val appTargetsByLang = article.publishedAppIdsByLanguage.toMutableMap()

        approvals["en"] = true
        approvals[norm] = true
        statuses[norm] = TranslationWorkflowStatus.APPROVED.code
        publishedMap[norm] = System.currentTimeMillis()
        val mergedForLang = (appTargetsByLang[norm].orEmpty() + compatibleAppIds).distinct()
        appTargetsByLang[norm] = mergedForLang

        val allMappedApps = (article.mappedAppIds + mergedForLang)
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
            .distinct()
            .ifEmpty { mergedForLang }

        val updated = article.copy(
            status = "PUBLISHED",
            isArchived = false,
            mappedAppIds = allMappedApps,
            approvedLanguages = approvals,
            translationStatuses = statuses,
            publishedTranslationsAt = publishedMap,
            publishedAppIdsByLanguage = appTargetsByLang,
            updatedAt = System.currentTimeMillis()
        )
        persistCurrentAffair(updated)
        ContentFileRegistryEngine.notifyRegistryChanged()
        return Result.success(updated)
    }

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun persistCurrentAffair(updated: CurrentAffair) {
        SampleData.upsertCurrentAffairLocalOnly(updated)
        syncScope.launch {
            runCatching {
                FirebaseSyncManager.syncCurrentAffairsArticleToFirestoreAndAwait(updated)
            }
        }
    }

    private fun persistWebUrl(
        context: Context?,
        updated: WebUrlContentModel,
        isUniversalCa: Boolean
    ): WebUrlContentModel {
        return if (isUniversalCa) {
            UniversalCurrentAffairsManager.upsertCurrentAffairsWebsiteUrl(context, updated, syncToCloud = true)
        } else {
            SampleData.updateWebUrlContentInPlace(updated, syncToCloud = true)
        }
    }
}
