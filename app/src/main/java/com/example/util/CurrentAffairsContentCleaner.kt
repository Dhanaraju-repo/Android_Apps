package com.example.util

/**
 * Non-destructive, intelligent content-cleaning pipeline for English Current Affairs
 * MCQs and URL-linked articles prior to centralized 264-app publishing & translation.
 *
 * Design guarantees:
 * - Always preserves the original English source untouched in [CleanedContentResult.originalText].
 * - Removes personal phone numbers, personal emails, author bylines, social handles, and
 *   unwanted promotional CTA phrases.
 * - Preserves official examination names, government ministries/departments, official
 *   organisations (RBI, ISRO, DRDO, PIB, WHO, UN, SEBI, etc.), and official source URLs.
 */
data class CleanedContentResult(
    val originalText: String,
    val cleanedText: String,
    val removedItems: List<String>,
    val requiresReview: Boolean
)

object CurrentAffairsContentCleaner {
    private val PRESERVED_URL_PATTERN = Regex(
        """https?://[^\s<>"]*(?:\.gov\.in|\.nic\.in|\.org|\.edu|\.ac\.in|\.int)[^\s<>"]*""",
        RegexOption.IGNORE_CASE
    )
    private val INDIAN_PHONE_PATTERN = Regex(
        """(?<!\d)(?:\+91[\s-]?)?[6-9]\d{4}[\s-]?\d{5}(?!\d)"""
    )
    private val PERSONAL_EMAIL_PATTERN = Regex(
        """\b[A-Za-z0-9._%+-]+@(?!gov\.in\b|nic\.in\b)[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""",
        RegexOption.IGNORE_CASE
    )
    private val AUTHOR_BYLINE_PATTERN = Regex(
        """(?im)^\s*(?:written\s+by|authored\s+by|author\s*:|by\s+(?=[A-Z][a-z]+\s+[A-Z][a-z]+))[^\n]*$"""
    )
    private val COURTESY_HANDLE_PATTERN = Regex(
        """(?im)^\s*(?:courtesy|source)\s*:\s*@[A-Za-z0-9_.-]+[^\n]*$"""
    )
    private val PROMO_LINE_PATTERN = Regex(
        """(?im)^[^\n]*(?:download\s+our\s+app|join\s+(?:our\s+)?telegram|follow\s+us\s+on|subscribe\s+(?:now|to\s+our\s+channel)|whatsapp\s+(?:us|now)|use\s+code\s+[A-Z0-9_-]+|click\s+here\s+to\s+join|buy\s+course\s+now)[^\n]*$"""
    )
    private val SOCIAL_MENTION_PATTERN = Regex(
        """(?<![A-Za-z0-9])(?:t\.me|wa\.me|bit\.ly)/[A-Za-z0-9_/-]+""",
        RegexOption.IGNORE_CASE
    )

    fun cleanEnglishContent(originalText: String): CleanedContentResult {
        if (originalText.isBlank()) {
            return CleanedContentResult(
                originalText = originalText,
                cleanedText = originalText,
                removedItems = emptyList(),
                requiresReview = false
            )
        }

        val removed = mutableListOf<String>()
        var working = originalText

        // Protect official URLs from accidental alteration by using placeholders
        val preservedUrls = linkedMapOf<String, String>()
        working = PRESERVED_URL_PATTERN.replace(working) { match ->
            val token = "__OFFICIAL_URL_${preservedUrls.size}__"
            preservedUrls[token] = match.value
            token
        }

        fun stripPattern(pattern: Regex, label: String) {
            working = pattern.replace(working) { match ->
                val snippet = match.value.trim().take(60)
                if (snippet.isNotBlank()) removed.add("$label: $snippet")
                ""
            }
        }

        stripPattern(PROMO_LINE_PATTERN, "Promotional CTA")
        stripPattern(AUTHOR_BYLINE_PATTERN, "Author byline")
        stripPattern(COURTESY_HANDLE_PATTERN, "Social attribution")
        stripPattern(SOCIAL_MENTION_PATTERN, "Short/social link")
        stripPattern(INDIAN_PHONE_PATTERN, "Phone number")
        stripPattern(PERSONAL_EMAIL_PATTERN, "Personal email")

        // Restore protected official URLs untouched
        preservedUrls.forEach { (token, url) ->
            working = working.replace(token, url)
        }

        // Normalize blank lines & stray trailing spaces without altering factual wording
        val normalized = working
            .lines()
            .map { it.trimEnd() }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()

        return CleanedContentResult(
            originalText = originalText,
            cleanedText = normalized,
            removedItems = removed,
            requiresReview = removed.isNotEmpty()
        )
    }
}
