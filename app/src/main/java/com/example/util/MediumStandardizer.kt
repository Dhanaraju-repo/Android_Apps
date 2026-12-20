package com.example.util

/**
 * Centralized utility for Medium Name Standardization across the entire multi-app platform.
 *
 * Rules:
 * - Remove the word "Medium" from all language/medium names throughout the system.
 * - Always use only the language name alone:
 *     • English Medium → English
 *     • Telugu Medium → Telugu
 *     • Hindi Medium → Hindi
 *     • Kannada Medium → Kannada
 *     • Tamil Medium → Tamil
 *     • Malayalam Medium → Malayalam
 *     • Marathi Medium → Marathi
 *     • Bengali Medium → Bengali
 * - Ensure no duplicate entries like "English" and "English Medium" exist simultaneously.
 */
object MediumStandardizer {

    val STANDARDIZED_LANGUAGES = listOf(
        "English",
        "Telugu",
        "Hindi",
        "Tamil",
        "Kannada",
        "Malayalam",
        "Marathi",
        "Gujarati",
        "Bengali",
        "Odia",
        "Punjabi",
        "Assamese",
        "Manipuri",
        "Mizo",
        "Nepali"
    )

    /**
     * Standardizes a language/medium string by removing "Medium" and extra spaces.
     * Examples:
     * - "English Medium" -> "English"
     * - "Telugu Medium" -> "Telugu"
     * - "Hindi Medium" -> "Hindi"
     * - "Telugu" -> "Telugu"
     */
    fun standardizeLanguageName(input: String?): String {
        if (input.isNullOrBlank()) return "English"
        return input
            .replace(Regex("(?i)\\s*-\\s*Medium\\b"), "")
            .replace(Regex("(?i)\\s*Medium\\b"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { "English" }
    }

    /**
     * Standardizes an app title or description by replacing any "(Language Medium)"
     * with "(Language)".
     *
     * Ensures every English Medium app displays the "(English)" suffix consistently,
     * without duplicating it if already present. Non-English medium names (Telugu, Hindi, etc.)
     * are preserved unchanged.
     *
     * Examples:
     * - "APPSC Group-2", medium="English" -> "APPSC Group-2 (English)"
     * - "APPSC Group 2", medium="English" -> "APPSC Group 2 (English)"
     * - "APPSC Group-2 (English)", medium="English" -> "APPSC Group-2 (English)"
     * - "APPSC Group-2 (Telugu)", medium="Telugu" -> "APPSC Group-2 (Telugu)"
     */
    fun standardizeAppName(name: String?, medium: String? = null, languageCode: String? = null): String {
        if (name.isNullOrBlank()) return ""
        val cleaned = name
            .replace(Regex("(?i)\\s*Medium\\)"), ")")
            .replace(Regex("(?i)\\s*Medium\\b"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        val cleanMedium = medium?.let { standardizeLanguageName(it) }
        val isEnglish = (cleanMedium != null && cleanMedium.equals("English", ignoreCase = true)) ||
                (languageCode != null && languageCode.equals("en", ignoreCase = true)) ||
                (medium == null && languageCode == null && !hasNonEnglishLanguageTag(cleaned))

        if (isEnglish) {
            if (!cleaned.endsWith("(English)", ignoreCase = true)) {
                return "$cleaned (English)"
            }
        }
        return cleaned
    }

    private fun hasNonEnglishLanguageTag(name: String): Boolean {
        val nonEnglishLanguages = listOf(
            "Telugu", "Hindi", "Tamil", "Kannada", "Malayalam",
            "Marathi", "Gujarati", "Bengali", "Odia", "Punjabi", "Assamese",
            "Manipuri", "Mizo", "Nepali"
        )
        return nonEnglishLanguages.any { lang -> name.contains("($lang)", ignoreCase = true) }
    }

    /**
     * Deduplicates and standardizes a list of language options to prevent dual entries
     * like ["English", "English Medium"] or duplicates.
     */
    fun standardizeLanguageList(languages: List<String>): List<String> {
        return languages
            .map { standardizeLanguageName(it) }
            .filter { it.isNotBlank() }
            .distinct()
    }
}
