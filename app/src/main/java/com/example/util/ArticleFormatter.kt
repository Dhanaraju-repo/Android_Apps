package com.example.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Conservative formatting helpers for imported educational text.
 * The original text is retained separately; formatting never adds facts or translates content.
 */
object ArticleFormatter {

    data class StructuredArticle(
        val originalContent: String,
        val headline: String,
        val introduction: String?,
        val backgroundContext: String?,
        val keyDevelopments: String?,
        val importantFacts: String?,
        val governmentInitiatives: String?,
        val impactSignificance: String?,
        val challengesConcerns: String?,
        val importantOutcomes: String?,
        val conclusion: String?,
        val keyTakeaways: String?,
        val sections: List<String>,
        val paragraphCount: Int,
        val formattedContent: String
    )

    data class FormattedArticle(
        val formattedContent: String,
        val fontSizeSp: Float,
        val lineHeight: Float,
        val margins: Pair<Dp, Dp>,
        val accentColor: Color
    )

    /**
     * Removes externally sourced media and links from student-facing imported text.
     * Link labels and surrounding factual text are retained.
     */
    fun sanitizeForStudent(content: String): String {
        if (content.isBlank()) return ""

        val decoded = decodeHtmlEntities(content)
        val referenceDefinitionRegex = Regex("(?m)^[ \\t]{0,3}\\[([^\\]]+)]:\\s*(?:<[^>]+>|\\S+)[^\\n]*")
        val referenceLabels = referenceDefinitionRegex
            .findAll(decoded)
            .map { it.groupValues[1].trim().lowercase() }
            .toSet()
        val withoutHiddenContent = decoded
            .replace(Regex("<!--[\\s\\S]*?-->"), "\n")
            .replace(
                Regex(
                    "<([a-z][\\w:-]*)\\b(?=[^>]*(?:\\shidden(?:\\s|=|/?>)|\\baria-hidden\\s*=\\s*['\"]?true|\\bstyle\\s*=\\s*['\"][^'\"]*(?:display\\s*:\\s*none|visibility\\s*:\\s*hidden)))[^>]*>[\\s\\S]*?</\\1\\s*>",
                    RegexOption.IGNORE_CASE
                ),
                "\n"
            )
            .replace(
                Regex(
                    "<([a-z][\\w:-]*)\\b(?=[^>]*\\brole\\s*=\\s*['\"]?navigation\\b)[^>]*>[\\s\\S]*?</\\1\\s*>",
                    RegexOption.IGNORE_CASE
                ),
                "\n"
            )
            .replace(
                Regex(
                    "<(script|style|noscript|template|head|nav|aside|footer|form|button|select|textarea|iframe|object|embed|video|audio|canvas)\\b[^>]*>[\\s\\S]*?</\\1\\s*>",
                    RegexOption.IGNORE_CASE
                ),
                "\n"
            )
            .replace(referenceDefinitionRegex, "")
        val withoutMedia = withoutHiddenContent
            .replace(Regex("<figure\\b[^>]*>[\\s\\S]*?</figure>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(
                Regex("(?m)^\\s*!\\[[^\\]]*]\\([^)]*\\)\\s*\\n\\s*_[^\\n]+_"),
                ""
            )
            .replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), "")
            .replace(Regex("<(?:source|track|input|meta|link|br|hr|wbr)\\b[^>]*>", RegexOption.IGNORE_CASE), "\n")

        val withoutLinks = withoutMedia
            .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
            .replace(Regex("<a\\b[^>]*>([\\s\\S]*?)</a>", RegexOption.IGNORE_CASE), "$1")
            .replace(Regex("""\[([^\]]+)](?:\[([^\]]*)])?""")) { match ->
                val label = match.groupValues[1]
                val reference = match.groupValues[2].ifBlank { label }.trim().lowercase()
                if (reference in referenceLabels) label else match.value
            }
            .replace(Regex("<h([1-6])\\b[^>]*>", RegexOption.IGNORE_CASE)) { match ->
                "\n" + "#".repeat(match.groupValues[1].toInt()) + " "
            }
            .replace(Regex("</h[1-6]\\s*>", RegexOption.IGNORE_CASE), "\n")
            .replace(
                Regex("</?(?:p|div|section|article|main|ul|ol|li|blockquote|table|thead|tbody|tr|td|th)\\b[^>]*>", RegexOption.IGNORE_CASE),
                "\n"
            )
            .replace(Regex("<[^>]+>"), " ")
            .replace(
                Regex("(?im)^[ \\t]*[*_]?\\s*(?:source|publisher|website|source website|published by|courtesy|via)\\s*[:\\-–][^\\n]*"),
                ""
            )
            .replace(
                Regex("\\b(?:https?|ftp|file|mailto|tel|javascript):[^\\s<>\\])}]+|\\bwww\\.[^\\s<>\\])}]+", RegexOption.IGNORE_CASE),
                ""
            )
            .replace(
                Regex("(?<![@\\p{L}\\p{N}_])(?:[\\p{L}\\p{N}-]+\\.)+[\\p{L}]{2,}(?::\\d+)?(?:/[^\\s<>\\])}]+)?", RegexOption.IGNORE_CASE),
                ""
            )

        return normalizeReadableText(withoutLinks, decodeEntities = false)
    }

    /** Prepares localized article fields for speech without exposing links or page navigation. */
    fun formatForSpeech(title: String, summary: String, content: String): String =
        listOf(title, summary, content)
            .filter { it.isNotBlank() }
            .joinToString("\n\n") { field ->
                sanitizeForStudent(field)
                    .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s*"), "")
                    .replace(Regex("(?m)^\\s*>\\s?"), "")
                    .replace(Regex("\\*\\*(.*?)\\*\\*|__(.*?)__")) { match ->
                        match.groupValues[1].ifBlank { match.groupValues[2] }
                    }
            }

    fun speechWordOffsetBeforeContent(title: String, summary: String): Int =
        speechWordCount(formatForSpeech(title, summary, content = ""))

    fun speechWordCount(text: String): Int =
        SPEECH_WORD_REGEX.findAll(text).count()

    fun findSpeechWordRange(visibleText: String, speechText: String, wordIndex: Int): IntRange? {
        if (visibleText.isBlank() || speechText.isBlank() || wordIndex < 0) return null
        val words = SPEECH_WORD_REGEX.findAll(speechText).toList()
        val activeWord = words.getOrNull(wordIndex) ?: return null
        var searchFrom = 0
        while (searchFrom < speechText.length) {
            val sourceStart = speechText.indexOf(visibleText, searchFrom, ignoreCase = true)
            if (sourceStart < 0) return null
            val sourceEnd = sourceStart + visibleText.length
            if (activeWord.range.first in sourceStart until sourceEnd) {
                val localStart = activeWord.range.first - sourceStart
                val localWord = SPEECH_WORD_REGEX.findAll(visibleText)
                    .firstOrNull { it.range.first == localStart }
                    ?: return null
                return localWord.range
            }
            searchFrom = sourceStart + 1
        }
        return null
    }

    private val SPEECH_WORD_REGEX = Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*")

    /**
     * Normalizes whitespace and removes exact consecutive duplicate paragraphs without changing
     * sentence content or creating unsupported educational headings.
     */
    fun formatEducationalContent(content: String): String {
        val clean = sanitizeForStudent(content)
        if (clean.isBlank()) return ""
        val paragraphs = clean
            .replace("\r\n", "\n")
            .split(Regex("\\n\\s*\\n+"))
            .map(::normalizeParagraph)
            .filter { it.isNotBlank() }
        return paragraphs.distinctBy { it.lowercase() }.joinToString("\n\n")
    }

    fun formatForArticleDisplay(content: String): String =
        if (HTML_ARTICLE_MARKUP_REGEX.containsMatchIn(content)) formatEducationalContent(content) else content

    fun structureArticle(content: String): StructuredArticle {
        val original = content
        val formatted = formatEducationalContent(content)
        val lines = formatted.lines()
        val headings = lines.indices.filter { lines[it].trim().startsWith("#") }
        val sectionNames = headings.map { lines[it].trim().trimStart('#', ' ').trim() }.filter { it.isNotBlank() }
        val headline = lines.firstOrNull { it.isNotBlank() }?.trim()?.removePrefix("#")?.trim().orEmpty()
        val firstParagraph = formatted.split(Regex("\\n\\s*\\n")).firstOrNull { it.isNotBlank() }
        val taggedSections = mutableMapOf<String, String>()

        var currentHeading = ""
        val sectionContent = mutableMapOf<String, MutableList<String>>()
        lines.forEach { line ->
            if (line.trim().startsWith("#")) {
                currentHeading = line.trim().trimStart('#', ' ').trim()
            } else if (currentHeading.isNotBlank() && line.isNotBlank()) {
                sectionContent.getOrPut(currentHeading) { mutableListOf() }.add(line.trim())
            }
        }
        sectionContent.forEach { (heading, body) ->
            val label = when {
                heading.containsAny("introduction", "overview") -> "Introduction/Overview"
                heading.containsAny("background", "context") -> "Background and Context"
                heading.containsAny("development", "concept", "topic") -> "Key Developments"
                heading.containsAny("fact", "definition", "principle") -> "Important Facts and Figures"
                heading.containsAny("government", "initiative", "policy") -> "Government Initiatives/Policies"
                heading.containsAny("impact", "importance", "significance") -> "Impact and Significance"
                heading.containsAny("challenge", "concern", "issue") -> "Challenges and Concerns"
                heading.containsAny("outcome", "result") -> "Important Outcomes"
                heading.containsAny("conclusion", "summary") -> "Conclusion"
                heading.containsAny("takeaway", "key point") -> "Key Takeaways"
                else -> null
            }
            if (label != null) taggedSections[label] = body.joinToString("\n")
        }

        return StructuredArticle(
            originalContent = original,
            headline = headline,
            introduction = taggedSections["Introduction/Overview"] ?: firstParagraph?.takeIf {
                !it.trim().removePrefix("#").trim().equals(headline, ignoreCase = true) &&
                    !it.trim().startsWith("#")
            },
            backgroundContext = taggedSections["Background and Context"],
            keyDevelopments = taggedSections["Key Developments"],
            importantFacts = taggedSections["Important Facts and Figures"],
            governmentInitiatives = taggedSections["Government Initiatives/Policies"],
            impactSignificance = taggedSections["Impact and Significance"],
            challengesConcerns = taggedSections["Challenges and Concerns"],
            importantOutcomes = taggedSections["Important Outcomes"],
            conclusion = taggedSections["Conclusion"],
            keyTakeaways = taggedSections["Key Takeaways"],
            sections = sectionNames,
            paragraphCount = formatted.split(Regex("\\n\\s*\\n")).count { it.isNotBlank() },
            formattedContent = formatted
        )
    }

    fun formatContent(content: String, detectedSections: List<String> = emptyList()): String =
        formatEducationalContent(content)

    fun processAdminArticle(content: String, language: String = "English"): StructuredArticle {
        require(content.isNotBlank()) { "Article content cannot be empty" }
        return structureArticle(content)
    }

    fun restoreOriginalContent(structured: StructuredArticle): String = structured.originalContent

    fun convertToBulletList(content: String): String? {
        val items = content.split(Regex("[\\n;]")).map { it.trim() }.filter { it.isNotBlank() }
        return items.takeIf { it.size in 2..8 }?.joinToString("\n") { "• $it" }
    }

    fun convertToNumberedList(content: String): String? {
        val lines = content.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size !in 2..8 || lines.any { it.matches(Regex("^\\d+[.)].*")) }) return null
        return lines.mapIndexed { index, line -> "${index + 1}. $line" }.joinToString("\n")
    }

    fun formatForLanguage(
        content: String,
        languageCode: String,
        detectedSections: List<String> = emptyList()
    ) = FormattedArticle(
        formattedContent = formatEducationalContent(content),
        fontSizeSp = getFontSizeSp(languageCode),
        lineHeight = getLineHeightMultiplier(languageCode),
        margins = getMargins(languageCode),
        accentColor = getAccentColor(languageCode)
    )

    fun getFontSizeSp(languageCode: String): Float = when (languageCode.lowercase()) {
        "te" -> 16f
        "hi" -> 17f
        "ta", "kn", "ml" -> 16.5f
        else -> 17.5f
    }

    fun getLineHeightMultiplier(languageCode: String): Float = when (languageCode.lowercase()) {
        "te" -> 1.8f
        "hi" -> 1.7f
        "ta", "kn", "ml" -> 1.75f
        else -> 1.6f
    }

    fun getMargins(languageCode: String): Pair<Dp, Dp> = when (languageCode.lowercase()) {
        "te" -> 18.dp to 18.dp
        "hi" -> 15.dp to 15.dp
        else -> 16.dp to 16.dp
    }

    fun getAccentColor(languageCode: String): Color = when (languageCode.lowercase()) {
        "te", "kn" -> Color(0xFF00A88F)
        "hi", "ml" -> Color(0xFFE58B78)
        "ta" -> Color(0xFF7C63C8)
        else -> Color(0xFF6C63B5)
    }

    fun validateContentIntegrity(original: String, formatted: String): Boolean {
        val sourceNumbers = Regex("\\b\\d+(?:\\.\\d+)?%?\\b").findAll(original).map { it.value }.toList()
        if (sourceNumbers.isEmpty()) return true
        return sourceNumbers.all { number -> formatted.contains(number) }
    }

    private fun normalizeParagraph(paragraph: String): String {
        val result = mutableListOf<String>()
        val prose = mutableListOf<String>()
        fun flushProse() {
            if (prose.isNotEmpty()) {
                result += prose.joinToString(" ")
                prose.clear()
            }
        }
        paragraph.lines()
            .map { it.trim().replace(Regex("[\\t ]+"), " ") }
            .filter { it.isNotBlank() }
            .forEach { line ->
                val structural = line.startsWith("#") || line.startsWith(">") || line.startsWith("|") ||
                    line.startsWith("• ") || line.startsWith("- ") || line.startsWith("* ") ||
                    line.matches(Regex("^\\d+[.)]\\s+.*"))
                if (structural) {
                    flushProse()
                    result += line
                } else {
                    prose += line
                }
            }
        flushProse()
        return result.joinToString("\n")
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace(Regex("&#(\\d+);")) { match ->
            match.groupValues[1].toIntOrNull()?.let { code ->
                if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else ""
            }.orEmpty()
        }
        .replace(Regex("&#x([A-Fa-f0-9]+);")) { match ->
            match.groupValues[1].toIntOrNull(16)?.let { code ->
                if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else ""
            }.orEmpty()
        }

    private fun normalizeReadableText(input: String, decodeEntities: Boolean = true): String =
        (if (decodeEntities) decodeHtmlEntities(input) else input)
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex(" *\\n *"), "\n")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()

    private val HTML_ARTICLE_MARKUP_REGEX =
        Regex("</?(?:a|p|h[1-6]|div|span|strong|em|b|i|ul|ol|li|blockquote|section|article|main|table|tr|td|th|br|figure|img|nav)\\b[^>]*>", RegexOption.IGNORE_CASE)

    /**
     * Align bilingual sentences between English and mother tongue.
     * Returns paired sentences for bilingual display.
     * Maintains exact sentence-to-sentence correspondence.
     */
    fun alignBilingualSentences(englishContent: String, motherTongueContent: String?): List<Pair<String, String>> {
        val englishSentences = englishContent.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (motherTongueContent.isNullOrBlank()) {
            return englishSentences.map { it to "" }
        }

        val motherTongueSentences = motherTongueContent.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val paired = mutableListOf<Pair<String, String>>()
        for (i in 0 until maxOf(englishSentences.size, motherTongueSentences.size)) {
            val eng = if (i < englishSentences.size) englishSentences[i] else ""
            val moth = if (i < motherTongueSentences.size) motherTongueSentences[i] else ""
            paired.add(eng to moth)
        }

        return paired
    }

    /**
     * Get bilingual formatted content for display.
     * Displays English and mother tongue sentences side-by-side.
     */
    fun getBilingualFormattedContent(
        englishContent: String,
        motherTongueContent: String?,
        languageCode: String
    ): String {
        val paired = alignBilingualSentences(englishContent, motherTongueContent)
        val result = StringBuilder()

        for ((eng, moth) in paired) {
            if (eng.isNotBlank()) {
                result.append("English: $eng\n")
            }
            if (moth.isNotBlank()) {
                val langName = when (languageCode.lowercase()) {
                    "te" -> "తెలుగు"
                    "hi" -> "हिंदी"
                    "ta" -> "தமிழ்"
                    "kn" -> "ಕನ್ನಡ"
                    "ml" -> "മലയാളം"
                    else -> languageCode.uppercase()
                }
                result.append("$langName: $moth\n\n")
            }
        }
        return result.toString()
    }

    private fun String.containsAny(vararg values: String): Boolean =
        values.any { contains(it, ignoreCase = true) }
}
