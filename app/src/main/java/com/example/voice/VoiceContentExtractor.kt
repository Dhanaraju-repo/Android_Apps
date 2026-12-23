package com.example.voice

import android.net.Uri
import android.text.Html
import android.util.Log
import com.example.data.SampleData
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.model.WebUrlContentModel
import com.example.model.normalizeTranslationLanguageCode
import com.example.util.CdnConfigManager
import com.example.voice.model.BilingualSequenceMode
import com.example.voice.model.VoiceContentSourceType
import com.example.voice.model.VoiceLanguageMode
import com.example.voice.model.VoiceQueueItem
import com.example.voice.model.VoiceSegmentKind
import com.example.voice.model.VoiceSpeechSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * Intelligent educational content extractor & bilingual speech segment builder.
 *
 * Strictly extracts meaningful educational content (headings, subheadings, paragraphs,
 * key learning points, MCQ stems/options/explanations) while filtering out raw URLs,
 * navigation bars, breadcrumbs, footers, login/share buttons, ads, cookie notices,
 * HTML/CSS/JS noise, and duplicate entries.
 */
object VoiceContentExtractor {

    private const val TAG = "VoiceContentExtractor"
    private const val MAX_HTML_BYTES = 1_500_000

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val URL_REGEX = Regex(
        """(?i)\b((?:https?|ftp)://\S+|www\.\S+|[a-z0-9-]+(?:\.[a-z0-9-]+)+\.(?:com|in|org|net|edu|gov|io|co|dev|app|info|pdf|html?)(?:/\S*)?)"""
    )
    private val EMAIL_REGEX = Regex("""(?i)\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b""")
    private val MARKDOWN_IMAGE_REGEX = Regex("""!\[[^\]]*]\([^)]*\)""")
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)]\(([^)]+)\)""")
    private val HTML_NOISE_BLOCK_REGEX = Regex(
        """(?is)<(script|style|nav|header|footer|aside|form|noscript|svg|iframe|button|select|option|canvas|menu|dialog)[^>]*>.*?</\1>"""
    )
    private val HTML_COMMENT_REGEX = Regex("""(?s)<!--.*?-->""")
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val HTML_MAIN_CONTAINER_REGEX = Regex(
        """(?is)<(?:article|main)\b[^>]*>(.*?)</(?:article|main)>"""
    )
    private val HTML_ROLE_MAIN_REGEX = Regex(
        """(?is)<div[^>]+(?:role\s*=\s*["']main["']|id\s*=\s*["'](?:content|main-content|article|article-body|lesson-content)["']|class\s*=\s*["'][^"']*(?:article-body|lesson-content|post-content|entry-content|study-content|main-content)[^"']*["'])[^>]*>(.*?)</div>"""
    )
    private val HTML_HEADING_OR_BLOCK_REGEX = Regex(
        """(?is)<(h1|h2|h3|h4|h5|p|li|blockquote)\b[^>]*>(.*?)</\1>"""
    )
    private val FILE_DOWNLOAD_REGEX = Regex(
        """(?i)\b(?:download\s+(?:pdf|file|app|now|notes)|click\s+here|tap\s+here|read\s+more|view\s+all|back\s+to\s+top|share\s+on\s+\w+|follow\s+us\s+on\s+\w+)\b"""
    )

    private val NAV_STOP_PHRASES = setOf(
        "home", "subjects", "units", "topics", "contact", "contact us", "about", "about us",
        "privacy policy", "terms", "terms of service", "terms and conditions", "refund policy",
        "cookie policy", "accept cookies", "accept all", "reject all", "manage cookies",
        "login", "log in", "sign in", "sign up", "signup", "register", "logout", "log out",
        "share", "tweet", "facebook", "instagram", "youtube", "telegram", "whatsapp", "twitter",
        "linkedin", "subscribe", "advertisement", "sponsored", "menu", "search", "skip to content",
        "home | subjects | contact | privacy policy", "copyright", "all rights reserved",
        "download pdf", "download app", "next", "previous", "back", "close", "submit", "cancel"
    )

    private val NAV_PIPE_KEYWORDS = setOf(
        "home", "subjects", "contact", "privacy", "policy", "terms", "about",
        "login", "register", "menu", "faq", "help", "support", "share", "blog"
    )

    // Trusted Learning Academy domains — never fetch arbitrary unauthorized domains.
    private val TRUSTED_HOST_SUFFIXES = listOf(
        ".r2.dev",
        ".workers.dev",
        ".firebaseapp.com",
        ".web.app",
        ".run.app",
        ".learningacademy.in",
        ".learningacademy.app",
        ".cloudfront.net"
    )

    /**
     * Verifies whether a URL belongs to an authorized Learning Academy / configured domain
     * or is explicitly registered in the app's own published WebUrlContents.
     */
    fun isTrustedUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        if (clean.isBlank()) return false
        val uri = try {
            Uri.parse(clean)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "https" && scheme != "http") return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false

        if (TRUSTED_HOST_SUFFIXES.any { host.endsWith(it) || host == it.removePrefix(".") }) {
            return true
        }
        val configuredCdnHost = try {
            Uri.parse(CdnConfigManager.getActiveCdnBaseUrl()).host?.lowercase(Locale.ROOT)
        } catch (_: Exception) {
            null
        }
        if (!configuredCdnHost.isNullOrBlank() && host == configuredCdnHost) {
            return true
        }
        return SampleData.webUrlContentsState.any { item ->
            val registeredHost = item.sourceHost.trim().lowercase(Locale.ROOT)
                .ifBlank {
                    try { Uri.parse(item.url).host?.lowercase(Locale.ROOT).orEmpty() } catch (_: Exception) { "" }
                }
            registeredHost.isNotBlank() && host == registeredHost
        }
    }

    /**
     * Fetches and semantically extracts educational segments from a trusted URL.
     */
    suspend fun fetchAndExtractFromUrl(
        rawUrl: String,
        languageCode: String = "en"
    ): Result<List<VoiceSpeechSegment>> = withContext(Dispatchers.IO) {
        if (!isTrustedUrl(rawUrl)) {
            return@withContext Result.failure(
                SecurityException("URL domain is outside trusted Learning Academy sources.")
            )
        }
        try {
            val request = Request.Builder()
                .url(rawUrl.trim())
                .header("User-Agent", "LearningAcademyVoiceStudio/1.0")
                .header("Accept", "text/html,application/xhtml+xml,text/plain")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Could not load lesson page (HTTP ${response.code}).")
                    )
                }
                val bytes = response.body?.byteStream()?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (total < MAX_HTML_BYTES) {
                        val read = input.read(buf, 0, minOf(buf.size, MAX_HTML_BYTES - total))
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        total += read
                    }
                    out.toByteArray()
                } ?: return@withContext Result.failure(IllegalStateException("Empty response body."))
                val html = String(bytes, Charsets.UTF_8)
                val segments = extractEducationalSegmentsFromHtml(html, languageCode)
                Result.success(segments)
            }
        } catch (e: Exception) {
            Log.w(TAG, "URL extraction failed for $rawUrl: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Semantically parses HTML, strips nav/footer/header/script/style/ads/cookie blocks,
     * preserves headings, subheadings, paragraphs and list points, and deduplicates content.
     */
    fun extractEducationalSegmentsFromHtml(
        rawHtml: String,
        languageCode: String = "en",
        idPrefix: String = "seg"
    ): List<VoiceSpeechSegment> {
        if (rawHtml.isBlank()) return emptyList()

        // Step 1: Strip comments & non-educational structural blocks
        var working = HTML_COMMENT_REGEX.replace(rawHtml, " ")
        working = HTML_NOISE_BLOCK_REGEX.replace(working, " ")

        // Step 2: Prefer <article> or <main> container if present
        val articleMatch = HTML_MAIN_CONTAINER_REGEX.findAll(working)
            .map { it.groupValues[1] }
            .maxByOrNull { it.length }
        val focusedHtml = when {
            !articleMatch.isNullOrBlank() && articleMatch.length > 120 -> articleMatch
            else -> {
                val roleMatch = HTML_ROLE_MAIN_REGEX.findAll(working)
                    .map { it.groupValues[1] }
                    .maxByOrNull { it.length }
                if (!roleMatch.isNullOrBlank() && roleMatch.length > 120) roleMatch else working
            }
        }

        // Step 3: Walk semantic block tags in exact reading order
        val segments = mutableListOf<VoiceSpeechSegment>()
        val seenNormalized = mutableSetOf<String>()
        var paragraphGroup = 0

        val matches = HTML_HEADING_OR_BLOCK_REGEX.findAll(focusedHtml).toList()
        if (matches.isNotEmpty()) {
            matches.forEachIndexed { idx, m ->
                val tag = m.groupValues[1].lowercase(Locale.ROOT)
                val innerRaw = m.groupValues[2]
                val decoded = decodeHtmlEntities(HTML_TAG_REGEX.replace(innerRaw, " "))
                val cleaned = cleanEducationalLine(decoded) ?: return@forEachIndexed
                val dedupeKey = cleaned.lowercase(Locale.ROOT).replace(Regex("""\W+"""), " ").trim()
                if (dedupeKey.length < 2 || !seenNormalized.add(dedupeKey)) return@forEachIndexed

                val kind = when (tag) {
                    "h1" -> VoiceSegmentKind.MAIN_HEADING
                    "h2" -> VoiceSegmentKind.SECTION_HEADING
                    "h3", "h4", "h5" -> VoiceSegmentKind.SUBHEADING
                    "li" -> VoiceSegmentKind.KEY_POINT
                    else -> VoiceSegmentKind.PARAGRAPH
                }
                if (kind == VoiceSegmentKind.PARAGRAPH || kind == VoiceSegmentKind.KEY_POINT) {
                    paragraphGroup++
                }
                segments.add(
                    VoiceSpeechSegment(
                        id = "${idPrefix}_${languageCode}_$idx",
                        kind = kind,
                        languageCode = languageCode,
                        text = cleaned,
                        paragraphGroupIndex = paragraphGroup
                    )
                )
            }
        } else {
            // Plain text or markdown fallback
            segments.addAll(extractEducationalSegmentsFromText(focusedHtml, languageCode, idPrefix))
        }

        return segments
    }

    /**
     * Extracts clean educational segments from plain text or Markdown content.
     */
    fun extractEducationalSegmentsFromText(
        rawText: String,
        languageCode: String = "en",
        idPrefix: String = "txt"
    ): List<VoiceSpeechSegment> {
        if (rawText.isBlank()) return emptyList()

        // If rawText looks like HTML, delegate to semantic HTML extractor
        if (rawText.contains("<p", ignoreCase = true) ||
            rawText.contains("<h1", ignoreCase = true) ||
            rawText.contains("<h2", ignoreCase = true) ||
            rawText.contains("<div", ignoreCase = true) ||
            rawText.contains("<article", ignoreCase = true)
        ) {
            return extractEducationalSegmentsFromHtml(rawText, languageCode, idPrefix)
        }

        val segments = mutableListOf<VoiceSpeechSegment>()
        val seenNormalized = mutableSetOf<String>()
        var paragraphGroup = 0
        var counter = 0

        rawText.replace("\r\n", "\n")
            .split(Regex("""\n+"""))
            .forEach { rawLine ->
                val trimmed = rawLine.trim()
                if (trimmed.isBlank()) return@forEach

                val kind = when {
                    trimmed.startsWith("### ") || trimmed.startsWith("#### ") -> VoiceSegmentKind.SUBHEADING
                    trimmed.startsWith("## ") -> VoiceSegmentKind.SECTION_HEADING
                    trimmed.startsWith("# ") -> VoiceSegmentKind.MAIN_HEADING
                    trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") ->
                        VoiceSegmentKind.KEY_POINT
                    else -> VoiceSegmentKind.PARAGRAPH
                }

                val strippedMd = trimmed
                    .removePrefix("#### ")
                    .removePrefix("### ")
                    .removePrefix("## ")
                    .removePrefix("# ")
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("• ")
                    .replace(Regex("""[*_`]{1,3}"""), "")

                val cleaned = cleanEducationalLine(strippedMd) ?: return@forEach
                val dedupeKey = cleaned.lowercase(Locale.ROOT).replace(Regex("""\W+"""), " ").trim()
                if (dedupeKey.length < 2 || !seenNormalized.add(dedupeKey)) return@forEach

                if (kind == VoiceSegmentKind.PARAGRAPH || kind == VoiceSegmentKind.KEY_POINT) {
                    paragraphGroup++
                }
                segments.add(
                    VoiceSpeechSegment(
                        id = "${idPrefix}_${languageCode}_${counter++}",
                        kind = kind,
                        languageCode = languageCode,
                        text = cleaned,
                        paragraphGroupIndex = paragraphGroup
                    )
                )
            }

        return segments
    }

    /**
     * Cleans a single line of text for natural TTS output.
     * Returns null if the line is navigation chrome, URL-only, ad copy, or boilerplate.
     */
    fun cleanEducationalLine(raw: String): String? {
        if (raw.isBlank()) return null
        var text = MARKDOWN_IMAGE_REGEX.replace(raw, " ")
        text = MARKDOWN_LINK_REGEX.replace(text) { m ->
            val label = m.groupValues[1].trim()
            if (isNavigationPhrase(label)) " " else " $label "
        }
        text = URL_REGEX.replace(text, " ")
        text = EMAIL_REGEX.replace(text, " ")
        text = text.replace(Regex("""\s+"""), " ").trim()

        if (text.isBlank()) return null
        if (isNavigationPhrase(text)) return null
        if (isPipeNavigationBar(text)) return null
        if (isCodeOrCssNoise(text)) return null
        if (FILE_DOWNLOAD_REGEX.containsMatchIn(text) && text.split(" ").size <= 5) return null

        // Drop purely symbolic lines or bare numbers
        if (text.none { it.isLetterOrDigit() }) return null
        if (text.length < 2) return null

        // Strip common noisy label prefixes like "Subject:", "Unit:", "Topic:", "Breadcrumb:"
        text = text
            .replace(Regex("""(?i)^(?:website\s+navigation|breadcrumb|navigation)\s*:.*$"""), "")
            .replace(Regex("""(?i)^(?:cookie\s+(?:notice|policy|settings)|advertisement|sponsored\s+content).*$"""), "")
            .replace(Regex("""(?i)^(?:subject|unit|topic|chapter)\s*:\s*"""), "")
            .trim()

        return text.takeIf { it.isNotBlank() && it.length >= 2 }
    }

    /**
     * Normalizes educational text and math symbols for natural Indian TTS reading.
     */
    fun normalizeForNaturalSpeech(text: String): String {
        if (text.isBlank()) return ""
        return text
            .replace(URL_REGEX, "")
            .replace(EMAIL_REGEX, "")
            .replace("₹", " rupees ")
            .replace("%", " percent")
            .replace("≥", " greater than or equal to ")
            .replace("≤", " less than or equal to ")
            .replace("≠", " not equal to ")
            .replace("×", " multiplied by ")
            .replace("÷", " divided by ")
            .replace("±", " plus or minus ")
            .replace("→", ", then ")
            .replace("°", " degrees")
            .replace("²", " squared")
            .replace("³", " cubed")
            .replace("½", " one half ")
            .replace("¼", " one quarter ")
            .replace("¾", " three quarters ")
            .replace(" & ", " and ")
            .replace("+", " plus ")
            .replace("=", " equals ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun cleanTextForSpeech(rawText: String, languageCode: String = "en"): String {
        val segs = extractEducationalSegmentsFromText(rawText, languageCode)
        return segs.joinToString(". ") { normalizeForNaturalSpeech(it.text).trimEnd('.') }
    }

    private fun isNavigationPhrase(text: String): Boolean {
        val norm = text.lowercase(Locale.ROOT)
            .replace(Regex("""[|>•·»›/\\]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (norm in NAV_STOP_PHRASES) return true
        if (norm.startsWith("©") || norm.startsWith("copyright ")) return true
        if (norm.startsWith("all rights reserved")) return true
        if (norm.startsWith("follow us on")) return true
        if (norm.startsWith("share this")) return true
        return false
    }

    private fun isPipeNavigationBar(text: String): Boolean {
        if (!text.contains("|") && !text.contains("›") && !text.contains("»")) return false
        val parts = text.split(Regex("""[|›»]""")).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }
        if (parts.size < 3) return false
        val navHits = parts.count { part ->
            part in NAV_STOP_PHRASES || NAV_PIPE_KEYWORDS.any { kw -> part == kw || part.startsWith("$kw ") }
        }
        return navHits >= 2
    }

    private fun isCodeOrCssNoise(text: String): Boolean {
        val codeIndicators = listOf("function(", "var ", "const ", "document.", "window.", "margin:", "padding:", "display:", "font-size:", "rgba(", "background-color:")
        return codeIndicators.count { text.contains(it, ignoreCase = true) } >= 1 &&
            (text.contains("{") || text.contains("}") || text.contains(";"))
    }

    private fun decodeHtmlEntities(input: String): String {
        return try {
            Html.fromHtml(input, Html.FROM_HTML_MODE_LEGACY).toString()
        } catch (_: Exception) {
            input
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")
        }
    }

    // =========================================================================
    // HIERARCHY QUEUE BUILDERS (Subjects, Units, Topics, URLs & Bilingual MCQs)
    // =========================================================================

    fun buildSubjectQueue(
        subject: Subject,
        appId: String,
        secondaryLangCode: String
    ): List<VoiceQueueItem> {
        val items = mutableListOf<VoiceQueueItem>()
        val normSec = normalizeTranslationLanguageCode(secondaryLangCode)

        val enSegments = mutableListOf<VoiceSpeechSegment>()
        val trSegments = mutableListOf<VoiceSpeechSegment>()

        enSegments.add(VoiceSpeechSegment("sub_${subject.id}_h1", VoiceSegmentKind.MAIN_HEADING, "en", subject.name))
        val trSubjName = subject.resolveLocalizedName(normSec, enforceApproval = true)
            .takeIf { normSec != "en" && subject.isTranslationApproved(normSec) && !it.equals(subject.name, ignoreCase = true) }
            .orEmpty()
        if (trSubjName.isNotBlank()) {
            trSegments.add(VoiceSpeechSegment("sub_${subject.id}_tr_h1", VoiceSegmentKind.MAIN_HEADING, normSec, trSubjName, isTranslatedPass = true))
        }

        cleanEducationalLine(subject.heroQuote.replace("\n", ". "))?.let {
            enSegments.add(VoiceSpeechSegment("sub_${subject.id}_q", VoiceSegmentKind.KEY_POINT, "en", it, paragraphGroupIndex = 1))
        }
        val trQuote = subject.localizedQuotes[normSec]?.takeIf { subject.isTranslationApproved(normSec) }
        trQuote?.let { cleanEducationalLine(it.replace("\n", ". ")) }?.let {
            trSegments.add(VoiceSpeechSegment("sub_${subject.id}_tr_q", VoiceSegmentKind.KEY_POINT, normSec, it, isTranslatedPass = true, paragraphGroupIndex = 1))
        }

        if (subject.theoryContent.isNotBlank()) {
            enSegments.addAll(extractEducationalSegmentsFromText(subject.theoryContent, "en", "sub_th_${subject.id}"))
        }
        val trTheory = subject.theoryLocalizedContents[normSec]?.takeIf { it.isNotBlank() && subject.isTranslationApproved(normSec) }
        if (!trTheory.isNullOrBlank()) {
            trSegments.addAll(extractEducationalSegmentsFromText(trTheory, normSec, "sub_thtr_${subject.id}").map { it.copy(isTranslatedPass = true) })
        }

        val sortedUnits = subject.units.sortedBy { it.displayOrder }
        if (sortedUnits.isNotEmpty()) {
            enSegments.add(VoiceSpeechSegment("sub_${subject.id}_uh", VoiceSegmentKind.SECTION_HEADING, "en", "Units in ${subject.name}"))
            if (trSubjName.isNotBlank()) {
                trSegments.add(VoiceSpeechSegment("sub_${subject.id}_tr_uh", VoiceSegmentKind.SECTION_HEADING, normSec, trSubjName, isTranslatedPass = true))
            }
            sortedUnits.forEachIndexed { idx, unit ->
                enSegments.add(VoiceSpeechSegment("sub_${subject.id}_u_$idx", VoiceSegmentKind.KEY_POINT, "en", unit.name, paragraphGroupIndex = 2 + idx))
                val trUnit = unit.resolveLocalizedName(normSec, enforceApproval = true)
                    .takeIf { normSec != "en" && unit.isTranslationApproved(normSec) && !it.equals(unit.name, ignoreCase = true) }
                if (!trUnit.isNullOrBlank()) {
                    trSegments.add(VoiceSpeechSegment("sub_${subject.id}_tr_u_$idx", VoiceSegmentKind.KEY_POINT, normSec, trUnit, isTranslatedPass = true, paragraphGroupIndex = 2 + idx))
                }
            }
        }

        items.add(
            VoiceQueueItem(
                id = "subject_${subject.id}",
                title = subject.name,
                subtitle = "${sortedUnits.size} Units • Subject Overview",
                textToSpeech = enSegments.joinToString(". ") { it.text },
                sourceType = VoiceContentSourceType.SUBJECT,
                subjectName = subject.name,
                sourceUrl = subject.theoryUrl,
                translatedTitle = trSubjName,
                englishSegments = enSegments,
                translatedSegments = trSegments,
                isTranslationVerified = trSegments.isNotEmpty(),
                secondaryLanguageCode = normSec
            )
        )

        // Include linked educational URL articles for this subject
        SampleData.getUrlsForSubject(appId, subject.id).forEach { doc ->
            items.add(buildWebUrlQueueItem(doc, subject.name, "", "", normSec))
        }

        // Add each unit overview for continuous subject listening
        sortedUnits.forEach { unit ->
            items.add(buildUnitOverviewItem(subject, unit, normSec))
        }
        return items
    }

    fun buildUnitQueue(
        subject: Subject,
        unit: UnitModel,
        appId: String,
        secondaryLangCode: String
    ): List<VoiceQueueItem> {
        val normSec = normalizeTranslationLanguageCode(secondaryLangCode)
        val items = mutableListOf<VoiceQueueItem>()
        items.add(buildUnitOverviewItem(subject, unit, normSec))

        SampleData.getUrlsForUnit(appId, subject.id, unit.id).forEach { doc ->
            items.add(buildWebUrlQueueItem(doc, subject.name, unit.name, "", normSec))
        }

        unit.topics.sortedBy { it.displayOrder }.forEach { topic ->
            items.add(buildTopicOverviewItem(subject, unit, topic, normSec))
        }
        return items
    }

    fun buildTopicQueue(
        subject: Subject,
        unit: UnitModel?,
        topic: TopicModel,
        appId: String,
        secondaryLangCode: String,
        questions: List<Question>
    ): List<VoiceQueueItem> {
        val normSec = normalizeTranslationLanguageCode(secondaryLangCode)
        val items = mutableListOf<VoiceQueueItem>()
        items.add(buildTopicOverviewItem(subject, unit, topic, normSec))

        if (unit != null) {
            SampleData.getUrlsForTopic(appId, subject.id, unit.id, topic.id).forEach { doc ->
                items.add(buildWebUrlQueueItem(doc, subject.name, unit.name, topic.name, normSec))
            }
        }

        questions.take(40).forEachIndexed { idx, q ->
            items.add(buildMcqQueueItem(q, idx + 1, subject.name, unit?.name.orEmpty(), topic.name, normSec))
        }
        return items
    }

    private fun buildUnitOverviewItem(subject: Subject, unit: UnitModel, normSec: String): VoiceQueueItem {
        val enSegments = mutableListOf<VoiceSpeechSegment>()
        val trSegments = mutableListOf<VoiceSpeechSegment>()

        enSegments.add(VoiceSpeechSegment("u_${unit.id}_s", VoiceSegmentKind.MAIN_HEADING, "en", subject.name))
        enSegments.add(VoiceSpeechSegment("u_${unit.id}_h", VoiceSegmentKind.SECTION_HEADING, "en", unit.name))
        val trSubj = subject.resolveLocalizedName(normSec, true).takeIf { normSec != "en" && subject.isTranslationApproved(normSec) && !it.equals(subject.name, true) }.orEmpty()
        val trUnit = unit.resolveLocalizedName(normSec, true).takeIf { normSec != "en" && unit.isTranslationApproved(normSec) && !it.equals(unit.name, true) }.orEmpty()
        if (trSubj.isNotBlank()) trSegments.add(VoiceSpeechSegment("u_${unit.id}_tr_s", VoiceSegmentKind.MAIN_HEADING, normSec, trSubj, isTranslatedPass = true))
        if (trUnit.isNotBlank()) trSegments.add(VoiceSpeechSegment("u_${unit.id}_tr_h", VoiceSegmentKind.SECTION_HEADING, normSec, trUnit, isTranslatedPass = true))

        val desc = unit.description?.takeIf { it.isNotBlank() } ?: unit.subtitle.orEmpty()
        if (desc.isNotBlank()) {
            enSegments.addAll(extractEducationalSegmentsFromText(desc, "en", "u_desc_${unit.id}"))
        }
        val trDesc = unit.localizedDescriptions[normSec]?.takeIf { it.isNotBlank() && unit.isTranslationApproved(normSec) }
            ?: unit.localizedSubtitles[normSec]?.takeIf { it.isNotBlank() && unit.isTranslationApproved(normSec) }
        if (!trDesc.isNullOrBlank()) {
            trSegments.addAll(extractEducationalSegmentsFromText(trDesc, normSec, "u_td_${unit.id}").map { it.copy(isTranslatedPass = true) })
        }

        if (unit.theoryContent.isNotBlank()) {
            enSegments.addAll(extractEducationalSegmentsFromText(unit.theoryContent, "en", "u_th_${unit.id}"))
        }
        val trTheory = unit.theoryLocalizedContents[normSec]?.takeIf { it.isNotBlank() && unit.isTranslationApproved(normSec) }
        if (!trTheory.isNullOrBlank()) {
            trSegments.addAll(extractEducationalSegmentsFromText(trTheory, normSec, "u_thtr_${unit.id}").map { it.copy(isTranslatedPass = true) })
        }

        unit.topics.sortedBy { it.displayOrder }.forEachIndexed { idx, t ->
            enSegments.add(VoiceSpeechSegment("u_${unit.id}_t_$idx", VoiceSegmentKind.KEY_POINT, "en", t.name, paragraphGroupIndex = idx + 1))
            val trT = t.resolveLocalizedName(normSec, true).takeIf { normSec != "en" && t.isTranslationApproved(normSec) && !it.equals(t.name, true) }
            if (!trT.isNullOrBlank()) {
                trSegments.add(VoiceSpeechSegment("u_${unit.id}_tr_t_$idx", VoiceSegmentKind.KEY_POINT, normSec, trT, isTranslatedPass = true, paragraphGroupIndex = idx + 1))
            }
        }

        return VoiceQueueItem(
            id = "unit_${unit.id}",
            title = unit.name,
            subtitle = "${subject.name} • ${unit.topics.size} Topics",
            textToSpeech = enSegments.joinToString(". ") { it.text },
            sourceType = VoiceContentSourceType.UNIT,
            subjectName = subject.name,
            unitName = unit.name,
            sourceUrl = unit.theoryUrl,
            translatedTitle = trUnit,
            englishSegments = enSegments,
            translatedSegments = trSegments,
            isTranslationVerified = trSegments.isNotEmpty(),
            secondaryLanguageCode = normSec
        )
    }

    private fun buildTopicOverviewItem(
        subject: Subject,
        unit: UnitModel?,
        topic: TopicModel,
        normSec: String
    ): VoiceQueueItem {
        val enSegments = mutableListOf<VoiceSpeechSegment>()
        val trSegments = mutableListOf<VoiceSpeechSegment>()

        enSegments.add(VoiceSpeechSegment("t_${topic.id}_s", VoiceSegmentKind.MAIN_HEADING, "en", subject.name))
        if (unit != null) {
            enSegments.add(VoiceSpeechSegment("t_${topic.id}_u", VoiceSegmentKind.SECTION_HEADING, "en", unit.name))
        }
        enSegments.add(VoiceSpeechSegment("t_${topic.id}_h", VoiceSegmentKind.SUBHEADING, "en", topic.name))

        val trSubj = subject.resolveLocalizedName(normSec, true).takeIf { normSec != "en" && subject.isTranslationApproved(normSec) && !it.equals(subject.name, true) }.orEmpty()
        val trUnit = unit?.resolveLocalizedName(normSec, true)?.takeIf { normSec != "en" && unit.isTranslationApproved(normSec) && !it.equals(unit.name, true) }.orEmpty()
        val trTopic = topic.resolveLocalizedName(normSec, true).takeIf { normSec != "en" && topic.isTranslationApproved(normSec) && !it.equals(topic.name, true) }.orEmpty()
        if (trSubj.isNotBlank()) trSegments.add(VoiceSpeechSegment("t_${topic.id}_tr_s", VoiceSegmentKind.MAIN_HEADING, normSec, trSubj, isTranslatedPass = true))
        if (trUnit.isNotBlank()) trSegments.add(VoiceSpeechSegment("t_${topic.id}_tr_u", VoiceSegmentKind.SECTION_HEADING, normSec, trUnit, isTranslatedPass = true))
        if (trTopic.isNotBlank()) trSegments.add(VoiceSpeechSegment("t_${topic.id}_tr_h", VoiceSegmentKind.SUBHEADING, normSec, trTopic, isTranslatedPass = true))

        val bodyText = buildString {
            if (!topic.description.isNullOrBlank()) appendLine(topic.description)
            if (topic.theoryContent.isNotBlank()) appendLine(topic.theoryContent)
            if (!topic.notesContent.isNullOrBlank()) appendLine(topic.notesContent)
            topic.subtopics.filter { it.isNotBlank() }.forEach { appendLine("- $it") }
        }
        if (bodyText.isNotBlank()) {
            enSegments.addAll(extractEducationalSegmentsFromText(bodyText, "en", "t_body_${topic.id}"))
        }

        val trBody = buildString {
            topic.localizedDescriptions[normSec]?.takeIf { it.isNotBlank() && topic.isTranslationApproved(normSec) }?.let { appendLine(it) }
            topic.theoryLocalizedContents[normSec]?.takeIf { it.isNotBlank() && topic.isTranslationApproved(normSec) }?.let { appendLine(it) }
        }
        if (trBody.isNotBlank()) {
            trSegments.addAll(extractEducationalSegmentsFromText(trBody, normSec, "t_tbody_${topic.id}").map { it.copy(isTranslatedPass = true) })
        }

        return VoiceQueueItem(
            id = "topic_${topic.id}",
            title = topic.name,
            subtitle = listOfNotNull(subject.name, unit?.name).joinToString(" • "),
            textToSpeech = enSegments.joinToString(". ") { it.text },
            sourceType = VoiceContentSourceType.TOPIC,
            subjectName = subject.name,
            unitName = unit?.name.orEmpty(),
            topicName = topic.name,
            sourceUrl = topic.theoryUrl,
            translatedTitle = trTopic,
            englishSegments = enSegments,
            translatedSegments = trSegments,
            isTranslationVerified = trSegments.isNotEmpty(),
            secondaryLanguageCode = normSec
        )
    }

    fun buildWebUrlQueueItem(
        doc: WebUrlContentModel,
        subjectName: String,
        unitName: String,
        topicName: String,
        secondaryLangCode: String
    ): VoiceQueueItem {
        val normSec = normalizeTranslationLanguageCode(secondaryLangCode)
        val enSegments = mutableListOf<VoiceSpeechSegment>()
        val trSegments = mutableListOf<VoiceSpeechSegment>()

        val enTitle = cleanEducationalLine(doc.title) ?: doc.title
        enSegments.add(VoiceSpeechSegment("url_${doc.id}_h", VoiceSegmentKind.MAIN_HEADING, "en", enTitle))
        if (doc.summary.isNotBlank()) {
            enSegments.addAll(extractEducationalSegmentsFromText(doc.summary, "en", "url_sum_${doc.id}"))
        }
        if (doc.content.isNotBlank()) {
            enSegments.addAll(extractEducationalSegmentsFromText(doc.content, "en", "url_cnt_${doc.id}"))
        }

        val approved = doc.approvedLanguages[normSec] == true
        val trTitle = if (approved && normSec != "en") doc.localizedTitles[normSec]?.let { cleanEducationalLine(it) }.orEmpty() else ""
        if (trTitle.isNotBlank()) {
            trSegments.add(VoiceSpeechSegment("url_${doc.id}_tr_h", VoiceSegmentKind.MAIN_HEADING, normSec, trTitle, isTranslatedPass = true))
        }
        if (approved && normSec != "en") {
            doc.localizedSummaries[normSec]?.takeIf { it.isNotBlank() }?.let {
                trSegments.addAll(extractEducationalSegmentsFromText(it, normSec, "url_tsum_${doc.id}").map { s -> s.copy(isTranslatedPass = true) })
            }
            doc.localizedContents[normSec]?.takeIf { it.isNotBlank() }?.let {
                trSegments.addAll(extractEducationalSegmentsFromText(it, normSec, "url_tcnt_${doc.id}").map { s -> s.copy(isTranslatedPass = true) })
            }
        }

        return VoiceQueueItem(
            id = "url_${doc.id}",
            title = enTitle,
            subtitle = listOf(subjectName, unitName, topicName).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Educational Article" },
            textToSpeech = enSegments.joinToString(". ") { it.text },
            sourceType = VoiceContentSourceType.URL_ARTICLE,
            subjectName = subjectName,
            unitName = unitName,
            topicName = topicName,
            sourceUrl = doc.url,
            translatedTitle = trTitle,
            englishSegments = enSegments,
            translatedSegments = trSegments,
            isTranslationVerified = trSegments.isNotEmpty(),
            secondaryLanguageCode = normSec
        )
    }

    fun buildMcqQueueItem(
        q: Question,
        questionNumber: Int,
        subjectName: String,
        unitName: String,
        topicName: String,
        secondaryLangCode: String
    ): VoiceQueueItem {
        val normSec = normalizeTranslationLanguageCode(secondaryLangCode)
        val enContent = q.languages["en"]
        val enQuestion = (enContent?.question?.takeIf { it.isNotBlank() } ?: q.questionText).trim()
        val enOptMap = if (enContent != null && enContent.options.isNotEmpty()) enContent.options else q.options
        val keys = listOf("A", "B", "C", "D").filter { enOptMap.containsKey(it) }
        val enOptions = keys.map { enOptMap[it].orEmpty().trim() }
        val correctKey = q.correctOption.trim().uppercase(Locale.ROOT)
        val enCorrectText = enOptMap[correctKey]?.trim().orEmpty().ifBlank { correctKey }
        val enExplanation = (enContent?.explanation?.takeIf { it.isNotBlank() } ?: q.explanation.orEmpty()).trim()

        // Strict bilingual alignment: only use secondary language when verified & populated
        val trContent = if (normSec != "en") q.languages[normSec] else null
        val hasValidTr = trContent != null && trContent.question.isNotBlank() &&
            trContent.options.isNotEmpty() && trContent.isVerified
        val trQuestion = if (hasValidTr) trContent!!.question.trim() else ""
        val trOptions = if (hasValidTr) keys.map { trContent!!.options[it].orEmpty().trim() } else emptyList()
        val trCorrectText = if (hasValidTr) trContent!!.options[correctKey]?.trim().orEmpty() else ""
        val trExplanation = if (hasValidTr) trContent!!.explanation.trim() else ""

        val enSegments = buildMcqSegments(
            idPrefix = "q_${q.id}_$questionNumber",
            lang = "en",
            questionNumber = questionNumber,
            questionText = enQuestion,
            options = enOptions,
            correctText = enCorrectText,
            explanation = enExplanation,
            isTranslatedPass = false
        )
        val trSegments = if (hasValidTr) {
            buildMcqSegments(
                idPrefix = "qtr_${q.id}_$questionNumber",
                lang = normSec,
                questionNumber = questionNumber,
                questionText = trQuestion,
                options = trOptions,
                correctText = trCorrectText,
                explanation = trExplanation,
                isTranslatedPass = true
            )
        } else emptyList()

        return VoiceQueueItem(
            id = "mcq_${q.id.ifBlank { questionNumber.toString() }}",
            title = "Question $questionNumber",
            subtitle = listOf(subjectName, unitName, topicName).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "MCQ Practice" },
            textToSpeech = enSegments.joinToString(". ") { it.text },
            questionText = enQuestion,
            options = enOptions,
            correctAnswer = enCorrectText,
            explanation = enExplanation,
            sourceType = VoiceContentSourceType.MCQ_SET,
            subjectName = subjectName,
            unitName = unitName,
            topicName = topicName,
            translatedTitle = if (hasValidTr) "Question $questionNumber" else "",
            englishSegments = enSegments,
            translatedSegments = trSegments,
            translatedQuestionText = trQuestion,
            translatedOptions = trOptions,
            translatedCorrectAnswer = trCorrectText,
            translatedExplanation = trExplanation,
            isTranslationVerified = hasValidTr,
            secondaryLanguageCode = normSec
        )
    }

    private fun buildMcqSegments(
        idPrefix: String,
        lang: String,
        questionNumber: Int,
        questionText: String,
        options: List<String>,
        correctText: String,
        explanation: String,
        isTranslatedPass: Boolean
    ): List<VoiceSpeechSegment> {
        val segs = mutableListOf<VoiceSpeechSegment>()
        val optKinds = listOf(
            VoiceSegmentKind.OPTION_A,
            VoiceSegmentKind.OPTION_B,
            VoiceSegmentKind.OPTION_C,
            VoiceSegmentKind.OPTION_D
        )
        val optPrefixes = listOf("Option A", "Option B", "Option C", "Option D")
        segs.add(
            VoiceSpeechSegment(
                id = "${idPrefix}_q",
                kind = VoiceSegmentKind.QUESTION,
                languageCode = lang,
                text = normalizeForNaturalSpeech(questionText),
                isTranslatedPass = isTranslatedPass,
                paragraphGroupIndex = 0
            )
        )
        options.forEachIndexed { idx, opt ->
            if (opt.isNotBlank()) {
                val prefix = if (lang == "en") "${optPrefixes.getOrElse(idx) { "Option ${idx + 1}" }}. " else ""
                segs.add(
                    VoiceSpeechSegment(
                        id = "${idPrefix}_opt_$idx",
                        kind = optKinds.getOrElse(idx) { VoiceSegmentKind.KEY_POINT },
                        languageCode = lang,
                        text = "$prefix${normalizeForNaturalSpeech(opt)}",
                        isTranslatedPass = isTranslatedPass,
                        paragraphGroupIndex = 1
                    )
                )
            }
        }
        // IMPORTANT: Never read the heading "Answer" aloud as a label; speak the actual answer naturally.
        if (correctText.isNotBlank()) {
            segs.add(
                VoiceSpeechSegment(
                    id = "${idPrefix}_correct",
                    kind = VoiceSegmentKind.CORRECT_ANSWER,
                    languageCode = lang,
                    text = normalizeForNaturalSpeech(correctText),
                    isTranslatedPass = isTranslatedPass,
                    paragraphGroupIndex = 2
                )
            )
        }
        if (explanation.isNotBlank()) {
            segs.add(
                VoiceSpeechSegment(
                    id = "${idPrefix}_exp",
                    kind = VoiceSegmentKind.EXPLANATION,
                    languageCode = lang,
                    text = normalizeForNaturalSpeech(explanation),
                    isTranslatedPass = isTranslatedPass,
                    paragraphGroupIndex = 3
                )
            )
        }
        return segs
    }

    /**
     * Builds the final ordered list of spoken segments for an item according to the user's
     * selected language mode and bilingual sequence mode (Mode A vs Mode B).
     */
    fun buildPlaybackSegments(
        item: VoiceQueueItem,
        languageMode: VoiceLanguageMode,
        sequenceMode: BilingualSequenceMode
    ): List<VoiceSpeechSegment> {
        val enList = if (item.englishSegments.isNotEmpty()) {
            item.englishSegments
        } else {
            extractEducationalSegmentsFromText(item.textToSpeech, "en", "fallback_${item.id}")
        }
        val trList = item.translatedSegments.filter { it.text.isNotBlank() }

        return when (languageMode) {
            VoiceLanguageMode.ENGLISH_ONLY -> enList
            VoiceLanguageMode.SECOND_LANGUAGE_ONLY -> {
                // Never mix English unintentionally into second-language-only mode
                if (trList.isNotEmpty()) trList else emptyList()
            }
            VoiceLanguageMode.BILINGUAL -> {
                if (trList.isEmpty()) {
                    enList
                } else if (sequenceMode == BilingualSequenceMode.COMPLETE_THEN_TRANSLATED) {
                    // Mode A: Complete English -> Complete Translation
                    enList + trList
                } else {
                    // Mode B: Sentence-by-sentence / segment-by-segment bilingual pairing
                    val paired = mutableListOf<VoiceSpeechSegment>()
                    val maxLen = maxOf(enList.size, trList.size)
                    for (i in 0 until maxLen) {
                        val enSeg = enList.getOrNull(i)
                        val trSeg = trList.getOrNull(i)
                        if (enSeg != null && trSeg != null && enSeg.kind == VoiceSegmentKind.PARAGRAPH && trSeg.kind == VoiceSegmentKind.PARAGRAPH) {
                            val enSents = splitSentences(enSeg.text)
                            val trSents = splitSentences(trSeg.text)
                            val sMax = maxOf(enSents.size, trSents.size)
                            for (s in 0 until sMax) {
                                enSents.getOrNull(s)?.let {
                                    paired.add(enSeg.copy(id = "${enSeg.id}_s$s", text = it, pairedTranslatedText = trSents.getOrNull(s).orEmpty()))
                                }
                                trSents.getOrNull(s)?.let {
                                    paired.add(trSeg.copy(id = "${trSeg.id}_s$s", text = it, pairedEnglishText = enSents.getOrNull(s).orEmpty(), isTranslatedPass = true))
                                }
                            }
                        } else {
                            if (enSeg != null) paired.add(enSeg.copy(pairedTranslatedText = trSeg?.text.orEmpty()))
                            if (trSeg != null) paired.add(trSeg.copy(pairedEnglishText = enSeg?.text.orEmpty(), isTranslatedPass = true))
                        }
                    }
                    paired
                }
            }
        }
    }

    fun splitSentences(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val pattern = Pattern.compile("(?<=[.!?।|])\\s+")
        return pattern.split(text.trim())
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .ifEmpty { listOf(text.trim()) }
    }
}
