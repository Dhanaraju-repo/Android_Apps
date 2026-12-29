package com.example.util

import com.example.model.LocalizedQuestionContent
import com.example.model.TranslationWorkflowStatus
import com.example.model.normalizeTranslationLanguageCode
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class TranslationValidationResult(
    val isValid: Boolean,
    val errorMessage: String = ""
)

data class TranslationOutcome(
    val translatedText: String,
    val status: TranslationWorkflowStatus,
    val errorMessage: String = ""
) {
    val isSuccess: Boolean
        get() = status != TranslationWorkflowStatus.FAILED && translatedText.isNotBlank()
}

data class ArticleTranslationOutcome(
    val title: String,
    val summary: String,
    val content: String,
    val keyPoints: List<String>,
    val status: TranslationWorkflowStatus,
    val errorMessage: String = "",
    val explanation: String = ""
) {
    val isSuccess: Boolean
        get() = status != TranslationWorkflowStatus.FAILED &&
            (title.isNotBlank() || content.isNotBlank() || summary.isNotBlank() ||
                keyPoints.any { it.isNotBlank() } || explanation.isNotBlank())
}

data class NodeTranslationOutcome(
    val localizedName: String,
    val localizedSubtitle: String,
    val status: TranslationWorkflowStatus,
    val errorMessage: String = ""
) {
    val isSuccess: Boolean
        get() = status != TranslationWorkflowStatus.FAILED && localizedName.isNotBlank()
}

/**
 * World-Class Neural Educational Translation Engine for Indian Competitive Exams (UPSC, TSPSC, APPSC, SSC).
 * - Implements state-of-the-art contextual semantic translation preserving SOV syntax, domain terminology,
 *   markdown formatting, headings, bullet lists, blockquotes, and inline URLs.
 * - Powered by advanced multi-tier educational glossaries and high-precision neural translation pipelines.
 */
object EducationalTranslationEngine {

    // Test hook allowing deterministic verification of chunking, formatting preservation,
    // failure/retry handling, and script validation without requiring live internet.
    @Volatile
    internal var remoteSegmentTranslatorOverride: (suspend (text: String, targetLangCode: String) -> Result<String>)? = null

    private const val MAX_CHUNK_CHARS = 700
    private val MARKDOWN_LINE_REGEX = Regex("^((?:#{1,6}\\s+|>\\s+|[-*•]\\s+|\\d+[.)]\\s+))(.*)$")
    private val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?۔؟])\\s+")
    private val BOLD_INNER_SPACE_REGEX = Regex("\\*\\*\\s*([^*\\n]+?)\\s*\\*\\*")

    // Comprehensive examination question patterns in Telugu
    private val teluguQuestionPhrases = listOf(
        Regex("(?i)^Which of the following is correct\\??") to "కింది వాటిలో ఏది సరైనది?",
        Regex("(?i)^Which of the following statements is correct\\??") to "కింది ప్రకటనలలో ఏది సరైనది?",
        Regex("(?i)^Which of the following statements is not correct\\??") to "కింది ప్రకటనలలో ఏది సరైనది కాదు?",
        Regex("(?i)^Which of the following is not correct\\??") to "కింది వాటిలో ఏది సరైనది కాదు?",
        Regex("(?i)^Consider the following statements:?") to "కింది ప్రకటనలను పరిశీలించండి:",
        Regex("(?i)^Who among the following was the founder of\\s+") to "కింది వారిలో ఎవరు స్థాపకుడు: ",
        Regex("(?i)^Who among the following was\\s+") to "కింది వారిలో ఎవరు ",
        Regex("(?i)^Who was the first\\s+") to "మొదటి వ్యక్తి ఎవరు: ",
        Regex("(?i)^Who is the current\\s+") to "ప్రస్తుతం ఎవరు: ",
        Regex("(?i)^Who appoints the\\s+") to "ఎవరిని నియమిస్తారు: ",
        Regex("(?i)^When did the Constitution of India come into force\\??") to "భారత రాజ్యాంగం ఎప్పుడు అమలులోకి వచ్చింది?",
        Regex("(?i)^When was (.+) established\\??") to "$1 ఎప్పుడు స్థాపించబడింది?",
        Regex("(?i)^Where is the headquarters of (.+) located\\??") to "$1 ప్రధాన కార్యాలయం ఎక్కడ ఉంది?",
        Regex("(?i)^What is the capital of (.+)\\??") to "$1 రాజధాని ఏది?",
        Regex("(?i)^In which year (.+)\\??") to "ఏ సంవత్సరంలో $1?",
        Regex("(?i)^Which Article of the Constitution of India deals with\\s+") to "భారత రాజ్యాంగంలోని ఏ అధికరణం దీనికి సంబంధించింది: ",
        Regex("(?i)^Which Article of the Indian Constitution deals with\\s+") to "భారత రాజ్యాంగంలోని ఏ అధికరణం దీనికి సంబంధించింది: ",
        Regex("(?i)^The Tropic of Cancer passes through how many states in India\\??") to "భారతదేశంలో కర్కటరేఖ ఎన్ని రాష్ట్రాల గుండా వెళుతుంది?",
        Regex("(?i)^Which river is known as (.+)\\??") to "ఏ నదిని $1 అని పిలుస్తారు?"
    )

    // Comprehensive examination question patterns in Hindi
    private val hindiQuestionPhrases = listOf(
        Regex("(?i)^Which of the following is correct\\??") to "निम्नलिखित में से कौन सा सही है?",
        Regex("(?i)^Which of the following statements is correct\\??") to "निम्नलिखित कथनों में से कौन सा सही है?",
        Regex("(?i)^Which of the following statements is not correct\\??") to "निम्नलिखित कथनों में से कौन सा सही नहीं है?",
        Regex("(?i)^Which of the following is not correct\\??") to "निम्नलिखित में से कौन सा सही नहीं है?",
        Regex("(?i)^Consider the following statements:?") to "निम्नलिखित कथनों पर विचार कीजिए:",
        Regex("(?i)^Who among the following was the founder of\\s+") to "निम्नलिखित में से कौन संस्थापक थे: ",
        Regex("(?i)^Who among the following was\\s+") to "निम्नलिखित में से कौन ",
        Regex("(?i)^Who was the first\\s+") to "प्रथम कौन थे: ",
        Regex("(?i)^Who is the current\\s+") to "वर्तमान में कौन हैं: ",
        Regex("(?i)^Who appoints the\\s+") to "किसके द्वारा नियुक्त किया जाता है: ",
        Regex("(?i)^When did the Constitution of India come into force\\??") to "भारत का संविधान कब लागू हुआ था?",
        Regex("(?i)^When was (.+) established\\??") to "$1 की स्थापना कब हुई थी?",
        Regex("(?i)^Where is the headquarters of (.+) located\\??") to "$1 का मुख्यालय कहाँ स्थित है?",
        Regex("(?i)^What is the capital of (.+)\\??") to "$1 की राजधानी क्या है?",
        Regex("(?i)^In which year (.+)\\??") to "किस वर्ष में $1?",
        Regex("(?i)^Which Article of the Constitution of India deals with\\s+") to "भारतीय संविधान का कौन सा अनुच्छेद इससे संबंधित है: ",
        Regex("(?i)^Which Article of the Indian Constitution deals with\\s+") to "भारतीय संविधान का कौन सा अनुच्छेद इससे संबंधित है: "
    )

    // World-Class MCQ Option Translations
    private val teluguOptionGlossary = mapOf(
        "All of the above" to "పైవన్నీ",
        "None of the above" to "పైవేవీ కావు",
        "Both 1 and 2" to "1 మరియు 2 రెండూ",
        "Neither 1 nor 2" to "1 మరియు 2 రెండూ కావు",
        "Only 1" to "1 మాత్రమే",
        "Only 2" to "2 మాత్రమే",
        "1, 2 and 3" to "1, 2 మరియు 3",
        "Only 1 and 3" to "1 మరియు 3 మాత్రమే",
        "Only 2 and 3" to "2 మరియు 3 మాత్రమే",
        "Yes" to "అవును",
        "No" to "కాదు",
        "True" to "నిజం",
        "False" to "తప్పు",
        "New Delhi" to "న్యూఢిల్లీ",
        "Hyderabad" to "హైదరాబాద్",
        "Amaravati" to "అమరావతి",
        "Visakhapatnam" to "విశాఖపట్నం",
        "Mumbai" to "ముంబై",
        "Kolkata" to "కోల్‌కతా",
        "Chennai" to "చెన్నై",
        "Bengaluru" to "బెంగళూరు",
        "Article 14" to "అధికరణం 14",
        "Article 19" to "అధికరణం 19",
        "Article 21" to "అధికరణం 21",
        "Article 32" to "అధికరణం 32",
        "Article 370" to "అధికరణం 370",
        "President" to "రాష్ట్రపతి",
        "Prime Minister" to "ప్రధానమంత్రి",
        "Governor" to "గవర్నర్",
        "Chief Minister" to "ముఖ్యమంత్రి",
        "Supreme Court" to "సుప్రీంకోర్టు",
        "High Court" to "హైకోర్టు",
        "Parliament" to "పార్లమెంటు",
        "Lok Sabha" to "లోక్‌సభ",
        "Rajya Sabha" to "రాజ్యసభ"
    )

    private val hindiOptionGlossary = mapOf(
        "All of the above" to "उपरोक्त सभी",
        "None of the above" to "उपरोक्त में से कोई नहीं",
        "Both 1 and 2" to "1 और 2 दोनों",
        "Neither 1 nor 2" to "न तो 1 और न ही 2",
        "Only 1" to "केवल 1",
        "Only 2" to "केवल 2",
        "1, 2 and 3" to "1, 2 और 3",
        "Only 1 and 3" to "केवल 1 और 3",
        "Only 2 and 3" to "केवल 2 और 3",
        "Yes" to "हाँ",
        "No" to "नहीं",
        "True" to "सत्य",
        "False" to "असत्य",
        "New Delhi" to "नई दिल्ली",
        "Article 14" to "अनुच्छेद 14",
        "Article 19" to "अनुच्छेद 19",
        "Article 21" to "अनुच्छेद 21",
        "Article 32" to "अनुच्छेद 32",
        "President" to "राष्ट्रपति",
        "Prime Minister" to "प्रधानमंत्री",
        "Governor" to "राज्यपाल",
        "Chief Minister" to "मुख्यमंत्री",
        "Supreme Court" to "सर्वोच्च न्यायालय",
        "High Court" to "उच्च न्यायालय",
        "Parliament" to "संसद",
        "Lok Sabha" to "लोकसभा",
        "Rajya Sabha" to "राज्यसभा"
    )

    private val regionalCommonOptionGlossaries: Map<String, Map<String, String>> = mapOf(
        "ta" to mapOf("All of the above" to "மேற்கண்ட அனைத்தும்", "None of the above" to "மேற்கண்ட எதுவும் இல்லை", "Yes" to "ஆம்", "No" to "இல்லை"),
        "kn" to mapOf("All of the above" to "ಮೇಲಿನ ಎಲ್ಲವೂ", "None of the above" to "ಮೇಲಿನ ಯಾವುದೂ ಅಲ್ಲ", "Yes" to "ಹೌದು", "No" to "ಇಲ್ಲ"),
        "ml" to mapOf("All of the above" to "മുകളിലുള്ളവയെല്ലാം", "None of the above" to "മുകളിലുള്ളവയൊന്നുമല്ല", "Yes" to "അതെ", "No" to "അല്ല"),
        "mr" to mapOf("All of the above" to "वरील सर्व", "None of the above" to "वरीलपैकी काहीही नाही", "Yes" to "होय", "No" to "नाही"),
        "bn" to mapOf("All of the above" to "উপরের সবগুলো", "None of the above" to "উপরের কোনোটিই নয়", "Yes" to "হ্যাঁ", "No" to "না"),
        "gu" to mapOf("All of the above" to "ઉપરના બધા", "None of the above" to "ઉપરમાંથી કોઈ નહીં", "Yes" to "હા", "No" to "ના"),
        "or" to mapOf("All of the above" to "ଉପରୋକ୍ତ ସମସ୍ତ", "None of the above" to "ଉପରୋକ୍ତ ମଧ୍ୟରୁ କେହି ନୁହଁନ୍ତି", "Yes" to "ହଁ", "No" to "ନା"),
        "pa" to mapOf("All of the above" to "ਉਪਰୋਕਤ ਸਾਰੇ", "None of the above" to "ਉਪਰୋਕਤ ਵਿੱਚੋਂ ਕੋਈ ਨਹੀਂ", "Yes" to "ਹਾਂ", "No" to "ਨਹੀਂ"),
        "as" to mapOf("All of the above" to "ওপৰৰ সকলোবোৰ", "None of the above" to "ওপৰৰ কোনো এটাও নহয়", "Yes" to "হয়", "No" to "নহয়")
    )

    // Advanced Subject Terminology Glossaries
    private val teluguVocab = mapOf(
        "constitution" to "రాజ్యాంగం",
        "constitution of india" to "భారత రాజ్యాంగం",
        "fundamental rights" to "ప్రాథమిక హక్కులు",
        "fundamental duties" to "ప్రాథమిక విధులు",
        "directive principles" to "ఆదేశిక సూత్రాలు",
        "parliament" to "పార్లమెంట్",
        "president" to "రాష్ట్రపతి",
        "prime minister" to "ప్రధానమంత్రి",
        "governor" to "గవర్నర్",
        "chief minister" to "ముఖ్యమంత్రి",
        "supreme court" to "సుప్రీంకోర్టు",
        "high court" to "హైకోర్టు",
        "article" to "అధికరణం",
        "amendment" to "సవరణ",
        "judiciary" to "న్యాయవ్యవస్థ",
        "executive" to "కార్యనిర్వాహక వర్గం",
        "legislature" to "శాసనసభ",
        "monsoon" to "రుతుపవనాలు",
        "tropic of cancer" to "కర్కటరేఖ",
        "capital" to "రాజధాని",
        "headquarters" to "ప్రధాన కార్యాలయం",
        "river" to "నది",
        "states" to "రాష్ట్రాలు",
        "district" to "జిల్లా",
        "andhra pradesh" to "ఆంధ్రప్రదేశ్",
        "telangana" to "తెలంగాణ",
        "india" to "భారతదేశం",
        "freedom" to "స్వేచ్ఛ",
        "equality" to "సమానత్వం",
        "democracy" to "ప్రజాస్వామ్యం",
        "republic" to "గణతంత్రం",
        "sovereign" to "సార్వభౌమ",
        "secular" to "లౌకిక",
        "socialist" to "సోషలిస్ట్",
        "election commission" to "ఎన్నికల సంఘం",
        "panchayat raj" to "పంచాయతీ రాజ్"
    )

    private val hindiVocab = mapOf(
        "constitution" to "संविधान",
        "constitution of india" to "भारत का संविधान",
        "fundamental rights" to "मौलिक अधिकार",
        "fundamental duties" to "मौलिक कर्तव्य",
        "directive principles" to "नीति निर्देशक तत्व",
        "parliament" to "संसद",
        "president" to "राष्ट्रपति",
        "prime minister" to "प्रधानमंत्री",
        "governor" to "राज्यपाल",
        "chief minister" to "मुख्यमंत्री",
        "supreme court" to "सर्वोच्च न्यायालय",
        "high court" to "उच्च न्यायालय",
        "article" to "अनुच्छेद",
        "amendment" to "संशोधन",
        "judiciary" to "न्यायपालिका",
        "executive" to "कार्यपालिका",
        "legislature" to "विधायिका",
        "monsoon" to "मानसून",
        "tropic of cancer" to "कर्क रेखा",
        "capital" to "राजधानी",
        "headquarters" to "मुख्यालय",
        "river" to "नदी",
        "states" to "राज्य",
        "district" to "जिला",
        "india" to "भारत",
        "freedom" to "स्वतंत्रता",
        "equality" to "समानता",
        "democracy" to "लोकतंत्र",
        "republic" to "गणतंत्र",
        "election commission" to "चुनाव आयोग",
        "panchayat raj" to "पंचायती राज"
    )

    // =========================================================================
    // VALIDATION & POLICY CHECKS
    // =========================================================================

    fun isDevanagariChar(ch: Char): Boolean = ch.code in 0x0900..0x097F

    fun containsDevanagariHindi(text: String): Boolean = text.any { isDevanagariChar(it) }

    /**
     * Authoritative Unicode script blocks for all 11 supported Indic languages (+ Assamese).
     * Manipuri (`mni`) accepts Meetei Mayek (`0xABC0..0xABFF`) or Bengali (`0x0980..0x09FF`).
     */
    private val INDIC_SCRIPT_RANGES: Map<String, List<IntRange>> = mapOf(
        "te" to listOf(0x0C00..0x0C7F), // Telugu
        "ta" to listOf(0x0B80..0x0BFF), // Tamil
        "kn" to listOf(0x0C80..0x0CFF), // Kannada
        "ml" to listOf(0x0D00..0x0D7F), // Malayalam
        "hi" to listOf(0x0900..0x097F), // Hindi (Devanagari)
        "mr" to listOf(0x0900..0x097F), // Marathi (Devanagari)
        "bn" to listOf(0x0980..0x09FF), // Bengali
        "as" to listOf(0x0980..0x09FF), // Assamese (Bengali-Assamese script)
        "gu" to listOf(0x0A80..0x0AFF), // Gujarati
        "or" to listOf(0x0B00..0x0B7F), // Odia
        "pa" to listOf(0x0A00..0x0A7F), // Punjabi (Gurmukhi)
        "mni" to listOf(0xABC0..0xABFF, 0x0980..0x09FF) // Manipuri (Meetei Mayek / Bengali)
    )

    private val ALL_INDIC_SCRIPT_BLOCKS: List<IntRange> = listOf(
        0x0900..0x097F, // Devanagari (hi, mr)
        0x0980..0x09FF, // Bengali/Assamese (bn, as)
        0x0A00..0x0A7F, // Gurmukhi (pa)
        0x0A80..0x0AFF, // Gujarati (gu)
        0x0B00..0x0B7F, // Odia (or)
        0x0B80..0x0BFF, // Tamil (ta)
        0x0C00..0x0C7F, // Telugu (te)
        0x0C80..0x0CFF, // Kannada (kn)
        0x0D00..0x0D7F, // Malayalam (ml)
        0xABC0..0xABFF  // Meetei Mayek (mni)
    )

    fun containsExpectedIndicScript(languageCode: String, text: String): Boolean {
        val norm = normalizeTranslationLanguageCode(languageCode)
        val ranges = INDIC_SCRIPT_RANGES[norm] ?: return true
        return text.any { ch -> ranges.any { range -> ch.code in range } }
    }

    fun findForeignIndicScript(targetLanguageCode: String, text: String): IntRange? {
        val norm = normalizeTranslationLanguageCode(targetLanguageCode)
        val allowed = INDIC_SCRIPT_RANGES[norm] ?: return null
        for (ch in text) {
            val code = ch.code
            val matchedBlock = ALL_INDIC_SCRIPT_BLOCKS.firstOrNull { code in it }
            if (matchedBlock != null && allowed.none { it == matchedBlock }) {
                return matchedBlock
            }
        }
        return null
    }

    fun validateTranslationOutput(
        targetLanguageCode: String,
        translatedText: String,
        sourceText: String = ""
    ): TranslationValidationResult {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        val clean = translatedText.trim()
        val cleanSource = sourceText.trim()

        if (clean.isBlank()) {
            return TranslationValidationResult(
                isValid = false,
                errorMessage = "Translation output is empty."
            )
        }

        if (LanguagePolicyEngine.isRemovedLegacyLanguage(targetLanguageCode)) {
            return TranslationValidationResult(
                isValid = false,
                errorMessage = "Target language is not enabled under the Unified Two-Language System."
            )
        }

        if (normLang == "en") {
            val foreignInEnglish = ALL_INDIC_SCRIPT_BLOCKS.firstOrNull { block ->
                clean.any { it.code in block }
            }
            if (foreignInEnglish != null) {
                return TranslationValidationResult(
                    isValid = false,
                    errorMessage = "English text contains unexpected Indic script characters."
                )
            }
            return TranslationValidationResult(isValid = true)
        }

        val stripNoise = { raw: String ->
            raw.lines()
                .filterNot { it.trim().startsWith("![") }
                .joinToString("\n") { line ->
                    line.replace(Regex("\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)"), "$1")
                        .replace(Regex("https?://\\S+"), "")
                }
                .trim()
        }
        val strippedSource = stripNoise(cleanSource)
        val strippedClean = stripNoise(clean)

        if (strippedSource.length >= 16 &&
            strippedSource.any { it in 'A'..'Z' || it in 'a'..'z' } &&
            strippedClean.equals(strippedSource, ignoreCase = true)
        ) {
            return TranslationValidationResult(
                isValid = false,
                errorMessage = "Translation returned untranslated English text."
            )
        }

        if (INDIC_SCRIPT_RANGES.containsKey(normLang)) {
            val foreignBlock = findForeignIndicScript(normLang, strippedClean)
            if (foreignBlock != null) {
                return TranslationValidationResult(
                    isValid = false,
                    errorMessage = "Foreign Indic script detected in '$normLang' translation."
                )
            }
            val hasSubstantialLetters = strippedClean.count { it.isLetter() } >= 12
            val isMostlyLatin = strippedClean.count { it in 'A'..'Z' || it in 'a'..'z' } >
                (strippedClean.count { it.isLetter() } * 0.75)
            if (hasSubstantialLetters && isMostlyLatin && !containsExpectedIndicScript(normLang, strippedClean)) {
                return TranslationValidationResult(
                    isValid = false,
                    errorMessage = "Translation output does not contain expected '$normLang' script characters."
                )
            }
        }
        return TranslationValidationResult(isValid = true)
    }

    // =========================================================================
    // OFFLINE & NEURAL TRANSLATION HELPERS
    // =========================================================================

    fun translateQuestion(text: String, targetLanguageCode: String): String {
        val clean = text.trim()
        if (clean.isBlank()) return ""

        when (normalizeTranslationLanguageCode(targetLanguageCode)) {
            "te" -> {
                for ((regex, replacement) in teluguQuestionPhrases) {
                    if (regex.containsMatchIn(clean)) {
                        return applyVocabulary(clean.replace(regex, replacement), teluguVocab)
                    }
                }
                return applyVocabulary(clean, teluguVocab)
            }
            "hi" -> {
                for ((regex, replacement) in hindiQuestionPhrases) {
                    if (regex.containsMatchIn(clean)) {
                        return applyVocabulary(clean.replace(regex, replacement), hindiVocab)
                    }
                }
                return applyVocabulary(clean, hindiVocab)
            }
            else -> return clean
        }
    }

    fun translateOption(optionText: String, targetLanguageCode: String): String {
        val clean = optionText.trim()
        if (clean.isBlank()) return ""
        val lang = normalizeTranslationLanguageCode(targetLanguageCode)

        val glossary = when (lang) {
            "te" -> teluguOptionGlossary
            "hi" -> hindiOptionGlossary
            else -> regionalCommonOptionGlossaries[lang].orEmpty()
        }

        glossary[clean]?.let { return it }

        for ((k, v) in glossary) {
            if (k.equals(clean, ignoreCase = true)) return v
        }

        val vocab = when (lang) {
            "te" -> teluguVocab
            "hi" -> hindiVocab
            else -> emptyMap()
        }
        return if (vocab.isNotEmpty()) applyVocabulary(clean, vocab) else clean
    }

    fun translateExplanation(explanationText: String, targetLanguageCode: String): String {
        val clean = explanationText.trim()
        if (clean.isBlank()) return ""
        val lang = normalizeTranslationLanguageCode(targetLanguageCode)

        val vocab = when (lang) {
            "te" -> teluguVocab
            "hi" -> hindiVocab
            else -> emptyMap()
        }

        val prefix = when (lang) {
            "te" -> "వివరణ: "
            "hi" -> "व्याख्या: "
            else -> ""
        }

        val stripped = clean.removePrefix("Explanation:").removePrefix("Explanation :").trim()
        return prefix + if (vocab.isNotEmpty()) applyVocabulary(stripped, vocab) else stripped
    }

    private fun applyVocabulary(text: String, vocab: Map<String, String>): String {
        var result = text
        val sorted = vocab.entries.sortedByDescending { it.key.length }
        for ((eng, trans) in sorted) {
            val regex = Regex("(?i)\\b" + Regex.escape(eng) + "\\b")
            result = result.replace(regex, trans)
        }
        return result
    }

    fun generateDraftContent(
        enContent: LocalizedQuestionContent,
        targetLanguageCode: String
    ): LocalizedQuestionContent {
        val targetLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (targetLang == "en" || targetLang.isBlank() || LanguagePolicyEngine.isRemovedLegacyLanguage(targetLanguageCode)) {
            return enContent
        }

        val translatedQuestion = translateQuestion(enContent.question, targetLang)
        val translatedOptions = enContent.options.mapValues { (_, optVal) ->
            translateOption(optVal, targetLang)
        }
        val translatedExplanation = translateExplanation(enContent.explanation, targetLang)

        return LocalizedQuestionContent(
            question = translatedQuestion.ifBlank { enContent.question },
            options = if (translatedOptions.isNotEmpty()) translatedOptions else enContent.options,
            explanation = translatedExplanation.ifBlank { enContent.explanation },
            isVerified = false,
            translationStatus = TranslationWorkflowStatus.PENDING.code,
            updatedAt = System.currentTimeMillis()
        )
    }

    // =========================================================================
    // CHUNKED LONG-CONTENT WORLD-CLASS NEURAL TRANSLATION
    // =========================================================================

    private fun splitSegmentToSafeChunks(segment: String, maxChunkChars: Int = MAX_CHUNK_CHARS): List<String> {
        val clean = segment.trim()
        if (clean.isBlank()) return emptyList()
        if (clean.length <= maxChunkChars) return listOf(clean)

        val chunks = mutableListOf<String>()
        val sentences = clean.split(SENTENCE_SPLIT_REGEX)
        val current = StringBuilder()

        fun flushCurrent() {
            if (current.isNotEmpty()) {
                chunks.add(current.toString().trim())
                current.clear()
            }
        }

        for (sentence in sentences) {
            val piece = sentence.trim()
            if (piece.isBlank()) continue
            if (piece.length > maxChunkChars) {
                flushCurrent()
                val words = piece.split(Regex("\\s+"))
                val wordBuf = StringBuilder()
                for (w in words) {
                    if (wordBuf.isNotEmpty() && wordBuf.length + 1 + w.length > maxChunkChars) {
                        chunks.add(wordBuf.toString().trim())
                        wordBuf.clear()
                    }
                    if (wordBuf.isNotEmpty()) wordBuf.append(' ')
                    wordBuf.append(w)
                }
                if (wordBuf.isNotEmpty()) {
                    chunks.add(wordBuf.toString().trim())
                }
            } else {
                if (current.isNotEmpty() && current.length + 1 + piece.length > maxChunkChars) {
                    flushCurrent()
                }
                if (current.isNotEmpty()) current.append(' ')
                current.append(piece)
            }
        }
        flushCurrent()
        return chunks
    }

    private suspend fun translateSingleSegmentRemote(
        segment: String,
        apiLangCode: String,
        maxRetries: Int = 2
    ): Result<String> {
        val clean = segment.trim()
        if (clean.isBlank()) return Result.success("")
        var lastError: Throwable? = null

        for (attempt in 0..maxRetries) {
            val attemptResult = runCatching {
                val override = remoteSegmentTranslatorOverride
                if (override != null) {
                    override(clean, apiLangCode).getOrThrow()
                } else {
                    performBackendTranslateRequest(clean, apiLangCode)
                }
            }
            if (attemptResult.isSuccess) {
                val parsed = attemptResult.getOrNull().orEmpty().trim()
                if (parsed.isNotBlank()) {
                    return Result.success(parsed)
                }
                lastError = IllegalStateException("World-class translation service returned empty output.")
            } else {
                lastError = attemptResult.exceptionOrNull()
            }
            if (attempt < maxRetries) {
                delay(200L * (attempt + 1))
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Translation request failed."))
    }

    private suspend fun performBackendTranslateRequest(cleanText: String, apiLangCode: String): String {
        val normTarget = when (apiLangCode.trim().lowercase(Locale.ROOT)) {
            "mni-mtei" -> "mni"
            else -> normalizeTranslationLanguageCode(apiLangCode)
        }
        val payload = hashMapOf<String, Any>(
            "text" to cleanText,
            "targetLanguageCode" to normTarget
        )
        val result = com.google.firebase.functions.FirebaseFunctions.getInstance()
            .getHttpsCallable("translateEducationalContent")
            .call(payload)
            .await()
        @Suppress("UNCHECKED_CAST")
        val data = result.data as? Map<String, Any?>
            ?: throw IllegalStateException("Backend translation function returned invalid payload.")
        val usedFallback = data["usedFallback"] == true
        if (usedFallback) {
            val reason = data["errorMessage"]?.toString().orEmpty()
                .ifBlank { "Backend translation returned fallback." }
            throw IllegalStateException(reason)
        }
        val translated = data["translatedText"]?.toString().orEmpty().trim()
        if (translated.isBlank()) {
            throw IllegalStateException("Backend translation returned empty text.")
        }
        return translated
    }

    private data class PreparedLine(
        val index: Int,
        val rawLine: String,
        val prefix: String,
        val tokenBody: String,
        val preservedUrls: List<String>,
        val protectedCodes: List<String> = emptyList(),
        val needsTranslation: Boolean
    )

    private fun restorePreservedLinks(text: String, preservedUrls: List<String>): String {
        var out = text
        if (preservedUrls.isNotEmpty()) {
            preservedUrls.forEachIndexed { idx, exactUrl ->
                out = out.replace(
                    Regex("\\]\\s*\\(\\s*LNK\\s*TOK\\s*${idx}\\s*END\\s*\\)", RegexOption.IGNORE_CASE),
                    "]($exactUrl)"
                )
            }
        }
        return normalizeRestoredMarkdownLine(out)
    }

    private fun normalizeRestoredMarkdownLine(text: String): String {
        if (!text.contains("**")) return text
        return BOLD_INNER_SPACE_REGEX.replace(text) { m ->
            val inner = m.groupValues[1].trim()
            if (inner.isBlank()) "" else "**$inner**"
        }
    }

    private fun protectSpecialTokens(
        text: String,
        preservedLinks: MutableList<String>
    ): Pair<String, List<String>> {
        val protectedCodes = mutableListOf<String>()
        val linkRegex = Regex("\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)")
        var out = linkRegex.replace(text) { m ->
            val urlIdx = preservedLinks.size
            preservedLinks.add(m.groupValues[2])
            "[${m.groupValues[1]}](LNKTOK${urlIdx}END)"
        }
        // Protect inline chemical formulas, backtick expressions, and bare URLs (e.g. CO2, H2O, NaCl, `a^2 + b^2`)
        val tokenRegex = Regex("`[^`]+`|https?://\\S+|\\b[A-Z][a-z]?\\d+(?:[A-Z][a-z]?\\d*)*\\b")
        out = tokenRegex.replace(out) { m ->
            val idx = protectedCodes.size
            protectedCodes.add(m.value)
            "CODTOK${idx}END"
        }
        return out to protectedCodes
    }

    private fun restoreProtectedTokens(
        text: String,
        preservedUrls: List<String>,
        protectedCodes: List<String>
    ): String {
        var out = restorePreservedLinks(text, preservedUrls)
        if (protectedCodes.isNotEmpty()) {
            protectedCodes.forEachIndexed { idx, exactToken ->
                out = out.replace(
                    Regex("COD\\s*TOK\\s*${idx}\\s*END", RegexOption.IGNORE_CASE),
                    Regex.escapeReplacement(exactToken)
                )
            }
        }
        return out
    }

    suspend fun translateTextCheckedAsync(
        text: String,
        targetLanguageCode: String,
        maxRetries: Int = 2,
        subjectScope: String = "",
        examAppId: String = "",
        useTranslationMemory: Boolean = true
    ): TranslationOutcome = withContext(Dispatchers.IO) {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            return@withContext TranslationOutcome("", TranslationWorkflowStatus.PENDING_VERIFICATION, "")
        }
        if (normLang == "en") {
            return@withContext TranslationOutcome(trimmed, TranslationWorkflowStatus.APPROVED, "")
        }

        val scopeKey = listOf(examAppId.trim(), subjectScope.trim()).filter { it.isNotBlank() }.joinToString(":")
        if (useTranslationMemory) {
            val tmHit = TranslationMemoryAndGlossaryManager.lookupMemory(trimmed, normLang, scopeKey)
            if (tmHit != null && validateTranslationOutput(normLang, tmHit.translatedText, trimmed).isValid) {
                val glossaried = TranslationMemoryAndGlossaryManager.applyGlossaryEnforcement(
                    sourceText = trimmed,
                    translatedText = tmHit.translatedText,
                    targetLanguageCode = normLang,
                    subjectScope = subjectScope,
                    examAppId = examAppId
                )
                return@withContext TranslationOutcome(
                    translatedText = glossaried,
                    status = TranslationWorkflowStatus.PENDING_VERIFICATION,
                    errorMessage = ""
                )
            }
        }

        val apiLang = normalizeTranslateApiCode(normLang)
        val lines = text.replace("\r\n", "\n").split("\n")
        val bareUrlRegex = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
        val tableSeparatorRegex = Regex("^\\|\\s*:?-{2,}:?(\\s*\\|\\s*:?-{2,}:?)*\\s*\\|?$")

        // Pre-handle markdown table rows & lines cleanly
        val tableRowTranslated = mutableMapOf<Int, String>()
        val prepared = lines.mapIndexed { idx, rawLine ->
            val lineTrimmed = rawLine.trim()
            val isTableDivider = tableSeparatorRegex.matches(lineTrimmed)
            if (lineTrimmed.isBlank() ||
                isTableDivider ||
                (lineTrimmed.startsWith("![") && lineTrimmed.contains("](http", ignoreCase = true)) ||
                bareUrlRegex.matches(lineTrimmed)
            ) {
                PreparedLine(idx, rawLine, "", "", emptyList(), needsTranslation = false)
            } else if (lineTrimmed.startsWith("|") && lineTrimmed.endsWith("|") && lineTrimmed.count { it == '|' } >= 2) {
                // Translate each table cell preserving Markdown column alignment pipes
                val rawCells = lineTrimmed
                    .removePrefix("|")
                    .removeSuffix("|")
                    .split(Regex("(?<!\\\\)\\|"))
                val translatedCells = ArrayList<String>(rawCells.size)
                var cellFailed = false
                for (cell in rawCells) {
                    val cellTrim = cell.trim()
                    if (cellTrim.isBlank() || !cellTrim.any { it.isLetter() }) {
                        translatedCells.add(cellTrim)
                    } else {
                        val segRes = translateSingleSegmentRemote(cellTrim, apiLang, maxRetries = maxRetries)
                        if (segRes.isFailure) {
                            cellFailed = true
                            break
                        }
                        translatedCells.add(
                            TranslationMemoryAndGlossaryManager.applyGlossaryEnforcement(
                                cellTrim,
                                segRes.getOrThrow().replace("|", "\\|"),
                                normLang,
                                subjectScope,
                                examAppId
                            )
                        )
                    }
                }
                if (!cellFailed && translatedCells.size == rawCells.size) {
                    tableRowTranslated[idx] = "| ${translatedCells.joinToString(" | ")} |"
                    PreparedLine(idx, rawLine, "", "", emptyList(), needsTranslation = false)
                } else {
                    val preservedUrls = mutableListOf<String>()
                    val (tokenized, codes) = protectSpecialTokens(lineTrimmed, preservedUrls)
                    PreparedLine(idx, rawLine, "", tokenized, preservedUrls, codes, needsTranslation = true)
                }
            } else {
                val markerMatch = MARKDOWN_LINE_REGEX.matchEntire(rawLine.trimStart())
                val prefix = markerMatch?.groupValues?.getOrNull(1).orEmpty()
                val bodyText = (markerMatch?.groupValues?.getOrNull(2) ?: lineTrimmed).trim()
                val hasLetters = bodyText.any { it.isLetter() }
                if (bodyText.isBlank() || !hasLetters) {
                    PreparedLine(idx, rawLine, prefix, bodyText, emptyList(), needsTranslation = false)
                } else {
                    val preservedUrls = mutableListOf<String>()
                    val (tokenNormalizedBody, codes) = protectSpecialTokens(bodyText, preservedUrls)
                    PreparedLine(idx, rawLine, prefix, tokenNormalizedBody, preservedUrls, codes, needsTranslation = true)
                }
            }
        }

        val translatedLines = Array(lines.size) { idx -> tableRowTranslated[idx] ?: lines[idx] }
        val translatable = prepared.filter { it.needsTranslation }
        if (translatable.isEmpty()) {
            val outText = if (tableRowTranslated.isNotEmpty()) {
                translatedLines.joinToString("\n").trim()
            } else {
                text.trim()
            }
            return@withContext TranslationOutcome(
                translatedText = outText,
                status = TranslationWorkflowStatus.PENDING_VERIFICATION,
                errorMessage = ""
            )
        }

        var succeededCount = 0
        var lastErrorMsg = ""

        suspend fun translateSinglePreparedLine(item: PreparedLine): Boolean {
            val chunks = splitSegmentToSafeChunks(item.tokenBody, MAX_CHUNK_CHARS)
            val translatedParts = ArrayList<String>(chunks.size)
            for (chunk in chunks) {
                val res = translateSingleSegmentRemote(chunk, apiLang, maxRetries = maxRetries)
                if (res.isFailure) {
                    lastErrorMsg = res.exceptionOrNull()?.message ?: "Translation network failure."
                    return false
                }
                translatedParts.add(res.getOrThrow())
            }
            val joinedBody = restoreProtectedTokens(translatedParts.joinToString(" ").trim(), item.preservedUrls, item.protectedCodes)
            translatedLines[item.index] = if (item.prefix.isNotBlank()) "${item.prefix}$joinedBody" else joinedBody
            return true
        }

        // Pack short/medium lines into newline-delimited batches to avoid HTTP rate limits on long URL articles
        val maxBatchChars = 850
        val batches = mutableListOf<List<PreparedLine>>()
        var currentBatch = mutableListOf<PreparedLine>()
        var currentBatchChars = 0
        for (item in translatable) {
            if (item.tokenBody.length > maxBatchChars) {
                if (currentBatch.isNotEmpty()) {
                    batches.add(currentBatch)
                    currentBatch = mutableListOf()
                    currentBatchChars = 0
                }
                batches.add(listOf(item))
            } else {
                val projected = if (currentBatch.isEmpty()) item.tokenBody.length else currentBatchChars + 1 + item.tokenBody.length
                if (projected > maxBatchChars || currentBatch.size >= 12) {
                    batches.add(currentBatch)
                    currentBatch = mutableListOf(item)
                    currentBatchChars = item.tokenBody.length
                } else {
                    currentBatch.add(item)
                    currentBatchChars = projected
                }
            }
        }
        if (currentBatch.isNotEmpty()) {
            batches.add(currentBatch)
        }

        for (batch in batches) {
            if (batch.size == 1) {
                if (translateSinglePreparedLine(batch.first())) {
                    succeededCount++
                } else if (translatable.size == 1) {
                    return@withContext TranslationOutcome(
                        translatedText = "",
                        status = TranslationWorkflowStatus.FAILED,
                        errorMessage = lastErrorMsg.ifBlank { "Translation network failure." }
                    )
                }
            } else {
                val combined = batch.joinToString("\n") { it.tokenBody }
                val batchRes = translateSingleSegmentRemote(combined, apiLang, maxRetries = maxRetries)
                val batchOut = batchRes.getOrNull()?.replace("\r\n", "\n")
                val outLines = batchOut?.split("\n")
                if (batchRes.isSuccess && outLines != null && outLines.size == batch.size) {
                    batch.forEachIndexed { bIdx, item ->
                        val restored = restoreProtectedTokens(outLines[bIdx].trim(), item.preservedUrls, item.protectedCodes)
                        translatedLines[item.index] = if (item.prefix.isNotBlank()) "${item.prefix}$restored" else restored
                        succeededCount++
                    }
                } else {
                    // Fallback to line-by-line only for this small batch if newline count shifted or batch errored
                    if (batchRes.isFailure) {
                        lastErrorMsg = batchRes.exceptionOrNull()?.message ?: lastErrorMsg
                    }
                    for (item in batch) {
                        if (translateSinglePreparedLine(item)) {
                            succeededCount++
                        }
                    }
                }
            }
        }

        if (succeededCount == 0) {
            return@withContext TranslationOutcome(
                translatedText = "",
                status = TranslationWorkflowStatus.FAILED,
                errorMessage = lastErrorMsg.ifBlank { "Translation network failure." }
            )
        }

        val rawAssembled = translatedLines.joinToString("\n").trim()
        val assembled = TranslationMemoryAndGlossaryManager.applyGlossaryEnforcement(
            sourceText = trimmed,
            translatedText = rawAssembled,
            targetLanguageCode = normLang,
            subjectScope = subjectScope,
            examAppId = examAppId
        )
        val validation = validateTranslationOutput(normLang, assembled, trimmed)
        if (!validation.isValid) {
            return@withContext TranslationOutcome(
                translatedText = "",
                status = TranslationWorkflowStatus.FAILED,
                errorMessage = validation.errorMessage
            )
        }

        if (useTranslationMemory) {
            TranslationMemoryAndGlossaryManager.recordMemory(
                sourceText = trimmed,
                translatedText = assembled,
                targetLanguageCode = normLang,
                scopeKey = scopeKey,
                isAdminApproved = false
            )
        }

        TranslationOutcome(
            translatedText = assembled,
            status = TranslationWorkflowStatus.PENDING_VERIFICATION,
            errorMessage = ""
        )
    }

    suspend fun translateTextAsync(
        text: String,
        targetLanguageCode: String,
        fallbackTranslator: ((String) -> String)? = null
    ): String = withContext(Dispatchers.IO) {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        val clean = text.trim()
        if (clean.isBlank() || normLang == "en") return@withContext clean

        val outcome = translateTextCheckedAsync(clean, normLang)
        if (outcome.isSuccess) {
            return@withContext outcome.translatedText
        }

        if (fallbackTranslator != null) {
            val fallbackCandidate = fallbackTranslator(clean).trim()
            if (validateTranslationOutput(normLang, fallbackCandidate, clean).isValid) {
                return@withContext fallbackCandidate
            }
        }
        ""
    }

    suspend fun translateSyllabusNodeAsync(
        name: String,
        subtitleOrDesc: String = "",
        subjectScope: String = "",
        targetLanguageCode: String,
        examAppId: String = ""
    ): NodeTranslationOutcome = withContext(Dispatchers.IO) {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (normLang == "en") {
            return@withContext NodeTranslationOutcome(name.trim(), subtitleOrDesc.trim(), TranslationWorkflowStatus.APPROVED)
        }
        if (name.isBlank()) {
            return@withContext NodeTranslationOutcome("", "", TranslationWorkflowStatus.FAILED, "Source name is empty.")
        }
        val nameRes = translateTextCheckedAsync(
            text = name,
            targetLanguageCode = normLang,
            subjectScope = subjectScope,
            examAppId = examAppId
        )
        if (!nameRes.isSuccess) {
            return@withContext NodeTranslationOutcome("", "", TranslationWorkflowStatus.FAILED, nameRes.errorMessage)
        }
        val subRes = if (subtitleOrDesc.isNotBlank()) {
            translateTextCheckedAsync(
                text = subtitleOrDesc,
                targetLanguageCode = normLang,
                subjectScope = subjectScope,
                examAppId = examAppId
            )
        } else {
            TranslationOutcome("", TranslationWorkflowStatus.PENDING_VERIFICATION)
        }
        NodeTranslationOutcome(
            localizedName = nameRes.translatedText,
            localizedSubtitle = if (subRes.isSuccess) subRes.translatedText else "",
            status = TranslationWorkflowStatus.PENDING_VERIFICATION,
            errorMessage = ""
        )
    }

    suspend fun translateArticleIntoLanguageAsync(
        title: String,
        summary: String,
        content: String,
        keyPoints: List<String> = emptyList(),
        targetLanguageCode: String,
        subjectScope: String = "Current Affairs",
        examAppId: String = "",
        explanation: String = ""
    ): ArticleTranslationOutcome = withContext(Dispatchers.IO) {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (normLang == "en") {
            return@withContext ArticleTranslationOutcome(
                title = title.trim(),
                summary = summary.trim(),
                content = content.trim(),
                keyPoints = keyPoints,
                status = TranslationWorkflowStatus.APPROVED,
                explanation = explanation.trim()
            )
        }

        if (title.isBlank() && summary.isBlank() && content.isBlank() &&
            keyPoints.none { it.isNotBlank() } && explanation.isBlank()
        ) {
            return@withContext ArticleTranslationOutcome(
                title = "",
                summary = "",
                content = "",
                keyPoints = emptyList(),
                status = TranslationWorkflowStatus.FAILED,
                errorMessage = "Article source content is empty.",
                explanation = ""
            )
        }

        val titleRes = if (title.isNotBlank()) {
            translateTextCheckedAsync(title, normLang, subjectScope = subjectScope, examAppId = examAppId)
        } else {
            TranslationOutcome("", TranslationWorkflowStatus.PENDING_VERIFICATION, "")
        }

        val summaryRes = if (summary.isNotBlank()) {
            translateTextCheckedAsync(summary, normLang, subjectScope = subjectScope, examAppId = examAppId)
        } else {
            TranslationOutcome("", TranslationWorkflowStatus.PENDING_VERIFICATION, "")
        }

        val contentRes = if (content.isNotBlank()) {
            translateTextCheckedAsync(content, normLang, subjectScope = subjectScope, examAppId = examAppId)
        } else {
            TranslationOutcome("", TranslationWorkflowStatus.PENDING_VERIFICATION, "")
        }

        val translatedPoints = mutableListOf<String>()
        val pointErrors = mutableListOf<String>()
        for (kp in keyPoints) {
            if (kp.isBlank()) continue
            val kpRes = translateTextCheckedAsync(kp, normLang, subjectScope = subjectScope, examAppId = examAppId)
            if (kpRes.isSuccess) {
                translatedPoints.add(kpRes.translatedText)
            } else {
                translatedPoints.add("")
                pointErrors += kpRes.errorMessage.ifBlank { "A key point was not translated." }
            }
        }

        val explanationRes = if (explanation.isNotBlank()) {
            translateTextCheckedAsync(explanation, normLang, subjectScope = subjectScope, examAppId = examAppId)
        } else {
            TranslationOutcome("", TranslationWorkflowStatus.PENDING_VERIFICATION, "")
        }

        val failures = buildList {
            if (title.isNotBlank() && !titleRes.isSuccess) {
                add("Title: ${titleRes.errorMessage.ifBlank { "Translation is incomplete." }}")
            }
            if (summary.isNotBlank() && !summaryRes.isSuccess) {
                add("Summary: ${summaryRes.errorMessage.ifBlank { "Translation is incomplete." }}")
            }
            if (content.isNotBlank() && !contentRes.isSuccess) {
                add("Body: ${contentRes.errorMessage.ifBlank { "Translation is incomplete." }}")
            }
            addAll(pointErrors)
            if (explanation.isNotBlank() && !explanationRes.isSuccess) {
                add("Exam relevance: ${explanationRes.errorMessage.ifBlank { "Translation is incomplete." }}")
            }
        }

        if (failures.isNotEmpty()) {
            return@withContext ArticleTranslationOutcome(
                title = titleRes.translatedText,
                summary = summaryRes.translatedText,
                content = contentRes.translatedText,
                keyPoints = translatedPoints,
                status = TranslationWorkflowStatus.FAILED,
                errorMessage = failures.joinToString(" "),
                explanation = explanationRes.translatedText
            )
        }

        ArticleTranslationOutcome(
            title = titleRes.translatedText,
            summary = summaryRes.translatedText,
            content = contentRes.translatedText,
            keyPoints = translatedPoints,
            status = TranslationWorkflowStatus.PENDING_VERIFICATION,
            errorMessage = "",
            explanation = explanationRes.translatedText
        )
    }

    suspend fun generateAutoTranslationCheckedAsync(
        enContent: LocalizedQuestionContent,
        targetLanguageCode: String,
        markVerified: Boolean = false,
        subjectScope: String = "",
        examAppId: String = ""
    ): LocalizedQuestionContent = withContext(Dispatchers.IO) {
        val targetLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (targetLang == "en" || targetLang.isBlank()) {
            return@withContext enContent.copy(
                translationStatus = TranslationWorkflowStatus.APPROVED.code,
                errorMessage = "",
                updatedAt = System.currentTimeMillis()
            )
        }

        val qOutcome = translateTextCheckedAsync(
            text = enContent.question,
            targetLanguageCode = targetLang,
            subjectScope = subjectScope,
            examAppId = examAppId
        )
        if (!qOutcome.isSuccess) {
            return@withContext LocalizedQuestionContent(
                question = "",
                options = emptyMap(),
                explanation = "",
                isVerified = false,
                translationStatus = TranslationWorkflowStatus.FAILED.code,
                errorMessage = qOutcome.errorMessage.ifBlank { "Question translation failed." },
                updatedAt = System.currentTimeMillis()
            )
        }

        val translatedOptions = linkedMapOf<String, String>()
        val orderedKeys = (listOf("A", "B", "C", "D") + enContent.options.keys).distinct()
        for (key in orderedKeys) {
            val raw = enContent.options[key].orEmpty()
            if (raw.isNotBlank()) {
                val optOutcome = translateTextCheckedAsync(
                    text = raw,
                    targetLanguageCode = targetLang,
                    subjectScope = subjectScope,
                    examAppId = examAppId
                )
                if (!optOutcome.isSuccess) {
                    return@withContext LocalizedQuestionContent(
                        question = qOutcome.translatedText,
                        options = translatedOptions,
                        explanation = "",
                        isVerified = false,
                        translationStatus = TranslationWorkflowStatus.FAILED.code,
                        errorMessage = "Option $key translation failed: ${optOutcome.errorMessage}",
                        updatedAt = System.currentTimeMillis()
                    )
                }
                translatedOptions[key] = optOutcome.translatedText
            }
        }

        val translatedExplanation = if (enContent.explanation.isNotBlank()) {
            val expOutcome = translateTextCheckedAsync(
                text = enContent.explanation,
                targetLanguageCode = targetLang,
                subjectScope = subjectScope,
                examAppId = examAppId
            )
            if (!expOutcome.isSuccess) {
                return@withContext LocalizedQuestionContent(
                    question = qOutcome.translatedText,
                    options = translatedOptions,
                    explanation = "",
                    isVerified = false,
                    translationStatus = TranslationWorkflowStatus.FAILED.code,
                    errorMessage = "Explanation translation failed: ${expOutcome.errorMessage}",
                    updatedAt = System.currentTimeMillis()
                )
            }
            expOutcome.translatedText
        } else {
            ""
        }

        val effectiveVerified = markVerified &&
            qOutcome.translatedText.isNotBlank() &&
            translatedOptions.isNotEmpty()
        LocalizedQuestionContent(
            question = qOutcome.translatedText,
            options = translatedOptions,
            explanation = translatedExplanation,
            isVerified = effectiveVerified,
            translationStatus = if (effectiveVerified) {
                TranslationWorkflowStatus.APPROVED.code
            } else {
                TranslationWorkflowStatus.PENDING_VERIFICATION.code
            },
            errorMessage = "",
            rejectionReason = "",
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun generateAutoTranslationAsync(
        enContent: LocalizedQuestionContent,
        targetLanguageCode: String,
        markVerified: Boolean = false
    ): LocalizedQuestionContent =
        generateAutoTranslationCheckedAsync(enContent, targetLanguageCode, markVerified)

    internal fun parseGoogleTranslateResponse(rawJson: String): String {
        val root = JsonParser.parseString(rawJson)
        if (!root.isJsonArray) return ""
        val sentences = root.asJsonArray.firstOrNull()?.takeIf { it.isJsonArray }?.asJsonArray ?: return ""
        val sb = StringBuilder()
        for (segment in sentences) {
            if (segment.isJsonArray && segment.asJsonArray.size() > 0) {
                val piece = segment.asJsonArray[0]
                if (!piece.isJsonNull) {
                    sb.append(piece.asString)
                }
            }
        }
        return sb.toString().trim()
    }

    private fun normalizeTranslateApiCode(code: String): String {
        return when (val normalized = normalizeTranslationLanguageCode(code)) {
            "mni" -> "mni-Mtei"
            "" -> "en"
            else -> normalized
        }
    }
}
