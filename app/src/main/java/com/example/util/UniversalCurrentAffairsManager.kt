package com.example.util

import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.example.data.SampleData
import com.example.model.AppTenantModel
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMcqSetModel
import com.example.model.Question
import com.google.firebase.firestore.DocumentReference
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * UNIVERSAL COMMON MONTHLY CURRENT AFFAIRS SYSTEM – ALL APPS
 *
 * Centralizes multilingual Current Affairs management across all registered Android and Web apps:
 * - Maps existing Application Registry Medium Codes (TM -> te-IN, EM -> en-IN, HM -> hi-IN, etc.)
 * - Validates Universal Multilingual JSON (schema_version 2.0) before publishing
 * - Automatically resolves questions in each connected app's assigned Medium without manual switching
 * - Enforces strict Missing Translation Rules (never substitutes another language; marks unavailable & logs to Admin)
 * - Supports Partial Translation Updates, Version Backups, and 1-Click Rollback
 * - Synchronizes with Cloud Firestore collections:
 *   current_affairs_months, current_affairs_questions, current_affairs_translations,
 *   current_affairs_app_assignments, current_affairs_versions
 */
object UniversalCurrentAffairsManager {
    private const val TAG = "UniversalCAManager"

    // =========================================================================
    // 1. EXISTING APP MEDIUM MAPPING REGISTRY (Medium Code <-> BCP-47)
    // =========================================================================

    data class MediumMappingInfo(
        val mediumCode: String,       // e.g., "TM", "EM", "HM"
        val mediumName: String,       // e.g., "Telugu Medium", "English Medium", "Hindi Medium"
        val languageName: String,     // e.g., "Telugu", "English", "Hindi"
        val nativeName: String,       // e.g., "తెలుగు", "English", "हिन्दी"
        val shortLangCode: String,    // e.g., "te", "en", "hi"
        val bcp47Code: String         // e.g., "te-IN", "en-IN", "hi-IN"
    )

    val MEDIUM_REGISTRY: List<MediumMappingInfo> = listOf(
        MediumMappingInfo("TM", "Telugu Medium", "Telugu", "తెలుగు", "te", "te-IN"),
        MediumMappingInfo("EM", "English Medium", "English", "English", "en", "en-IN"),
        MediumMappingInfo("HM", "Hindi Medium", "Hindi", "हिन्दी", "hi", "hi-IN"),
        MediumMappingInfo("TAM", "Tamil Medium", "Tamil", "தமிழ்", "ta", "ta-IN"),
        MediumMappingInfo("KM", "Kannada Medium", "Kannada", "ಕನ್ನಡ", "kn", "kn-IN"),
        MediumMappingInfo("MM", "Malayalam Medium", "Malayalam", "മലയാളം", "ml", "ml-IN"),
        MediumMappingInfo("MRM", "Marathi Medium", "Marathi", "मराठी", "mr", "mr-IN"),
        MediumMappingInfo("GM", "Gujarati Medium", "Gujarati", "ગુજરાતી", "gu", "gu-IN"),
        MediumMappingInfo("BM", "Bengali Medium", "Bengali", "বাংলা", "bn", "bn-IN"),
        MediumMappingInfo("OM", "Odia Medium", "Odia", "ଓଡ଼ିଆ", "or", "or-IN"),
        MediumMappingInfo("PM", "Punjabi Medium", "Punjabi", "ਪੰਜਾਬੀ", "pa", "pa-IN"),
        MediumMappingInfo("ASM", "Assamese Medium", "Assamese", "অসমীয়া", "as", "as-IN"),
        MediumMappingInfo("MNIM", "Manipuri Medium", "Manipuri", "মৈতৈলোন্", "mni", "mni-IN"),
        MediumMappingInfo("MIZM", "Mizo Medium", "Mizo", "Mizo ṭawng", "lus", "lus-IN"),
        MediumMappingInfo("NM", "Nepali Medium", "Nepali", "नेपाली", "ne", "ne-IN")
    )

    /**
     * Resolves any Medium Code ("TM", "EM", "HM"), language name ("Telugu", "English", "Hindi"),
     * ISO code ("te", "en", "hi"), or BCP-47 tag ("te-IN", "en-IN", "hi-IN") to its canonical MediumMappingInfo.
     */
    fun resolveMediumMapping(rawInput: String?): MediumMappingInfo {
        val cleaned = rawInput?.trim() ?: ""
        if (cleaned.isEmpty()) return MEDIUM_REGISTRY[1] // Default EM -> en-IN

        // Direct match on mediumCode, bcp47Code, shortLangCode, or languageName
        MEDIUM_REGISTRY.firstOrNull {
            it.mediumCode.equals(cleaned, ignoreCase = true) ||
                it.bcp47Code.equals(cleaned, ignoreCase = true) ||
                it.shortLangCode.equals(cleaned, ignoreCase = true) ||
                it.languageName.equals(cleaned, ignoreCase = true) ||
                it.mediumName.equals(cleaned, ignoreCase = true)
        }?.let { return it }

        // Substring / prefix match for labels like "Telugu Medium (TM)", "APPSC-G2 (TE)", "te_IN"
        val normalized = cleaned.lowercase().replace("_", "-")
        return when {
            normalized.contains("telugu") || normalized == "tm" || normalized.startsWith("te-") -> MEDIUM_REGISTRY[0]
            normalized.contains("english") || normalized == "em" || normalized.startsWith("en-") -> MEDIUM_REGISTRY[1]
            normalized.contains("hindi") || normalized == "hm" || normalized.startsWith("hi-") -> MEDIUM_REGISTRY[2]
            normalized.contains("tamil") || normalized == "tam" || normalized.startsWith("ta-") -> MEDIUM_REGISTRY[3]
            normalized.contains("kannada") || normalized == "km" || normalized.startsWith("kn-") -> MEDIUM_REGISTRY[4]
            normalized.contains("malayalam") || normalized == "mm" || normalized.startsWith("ml-") -> MEDIUM_REGISTRY[5]
            normalized.contains("marathi") || normalized == "mrm" || normalized.startsWith("mr-") -> MEDIUM_REGISTRY[6]
            normalized.contains("gujarati") || normalized == "gm" || normalized.startsWith("gu-") -> MEDIUM_REGISTRY[7]
            normalized.contains("bengali") || normalized == "bm" || normalized.startsWith("bn-") -> MEDIUM_REGISTRY[8]
            normalized.contains("odia") || normalized == "om" || normalized.startsWith("or-") -> MEDIUM_REGISTRY[9]
            normalized.contains("punjabi") || normalized == "pm" || normalized.startsWith("pa-") -> MEDIUM_REGISTRY[10]
            normalized.contains("assamese") || normalized == "asm" || normalized.startsWith("as-") -> MEDIUM_REGISTRY[11]
            normalized.contains("manipuri") || normalized == "mnim" || normalized.startsWith("mni") -> MEDIUM_REGISTRY[12]
            normalized.contains("mizo") || normalized == "mizm" || normalized.startsWith("lus") -> MEDIUM_REGISTRY[13]
            normalized.contains("nepali") || normalized == "nm" || normalized.startsWith("ne-") -> MEDIUM_REGISTRY[14]
            else -> MEDIUM_REGISTRY[1]
        }
    }

    /**
     * Automatically detects the assigned Medium for a registered application in the App Registry.
     */
    fun detectAppMedium(app: AppTenantModel): MediumMappingInfo {
        if (app.medium.isNotBlank()) {
            return resolveMediumMapping(app.medium)
        }
        if (app.languageCode.isNotBlank()) {
            return resolveMediumMapping(app.languageCode)
        }
        return resolveMediumMapping(app.primaryLanguage)
    }

    fun detectAppMediumById(appId: String): MediumMappingInfo {
        val app = SampleData.appsListState.find { it.id == appId } ?: SampleData.getActiveApp()
        return detectAppMedium(app)
    }

    // =========================================================================
    // 2. UNIVERSAL MULTILINGUAL CURRENT AFFAIRS DOMAIN MODELS
    // =========================================================================

    data class UniversalQuestionTranslation(
        val bcp47Code: String,                  // e.g., "en-IN", "te-IN", "hi-IN"
        val question: String,
        val options: Map<String, String>,       // Strictly "A", "B", "C", "D"
        val explanation: String
    )

    data class UniversalSourceRef(
        val name: String,                       // e.g., "PIB"
        val url: String                         // e.g., "https://pib.gov.in"
    )

    data class UniversalCurrentAffairsQuestion(
        val id: String,                         // e.g., "OCT26-001"
        val category: String,                   // e.g., "National Affairs", "Economy", "Science & Technology"
        val difficulty: String = "Medium",      // "Easy", "Medium", "Hard"
        val correctOption: String,              // Strictly "A", "B", "C", or "D" (identical across all languages)
        val examTags: List<String> = emptyList(),
        val translations: Map<String, UniversalQuestionTranslation>, // Keyed by canonical BCP-47 code
        val source: UniversalSourceRef = UniversalSourceRef("PIB", "https://pib.gov.in")
    )

    data class UniversalMonthlyCompilation(
        val id: String,                         // e.g., "ca-October-2026"
        val schemaVersion: String = "2.0",
        val documentType: String = "universal_monthly_current_affairs",
        val month: String,                      // e.g., "October"
        val year: Int,                          // e.g., 2026
        val title: String,                      // e.g., "October 2026 Current Affairs"
        val supportedLanguages: List<String>,   // e.g., ["en-IN", "te-IN", "hi-IN"]
        val questions: List<UniversalCurrentAffairsQuestion>,
        val mappedAppIds: List<String> = listOf("ALL"),
        val isActive: Boolean = true,
        val version: Int = 1,
        val publishedDate: String = currentDateStr(),
        val lastUpdatedTimestamp: String = currentTimestampStr(),
        val publicationStatus: String = "PUBLISHED", // "PUBLISHED", "UPDATED", "ROLLED_BACK"
        val startDate: String = currentDateStr(),
        val startTime: String = "00:00",
        val endDate: String = "9999-12-31",
        val endTime: String = "23:59",
        val cardImageUrl: String = "",
        val pdfUrl: String = "",
        val pdfStoragePath: String = "",
        val tenantId: String = "",
        val rawJsonSnapshot: String = ""
    )

    data class AppDistributionStatus(
        val appId: String,
        val appName: String,
        val mediumCode: String,
        val languageName: String,
        val questionCount: Int,
        val status: String,
        val error: String = ""
    )

    data class UniversalCaVersionSnapshot(
        val versionId: String = "v-${UUID.randomUUID().toString().take(8)}",
        val monthCompilationId: String,
        val month: String,
        val year: Int,
        val versionNumber: Int,
        val actionType: String,                 // "INITIAL_PUBLISH", "MONTH_UPDATE", "MISSING_TRANSLATION_PATCH", "PRE_ROLLBACK_BACKUP"
        val summary: String,
        val supportedLanguages: List<String>,
        val questionCount: Int,
        val createdAt: String = currentTimestampStr(),
        val snapshotCompilation: UniversalMonthlyCompilation
    )

    data class MissingTranslationRecord(
        val id: String,
        val monthCompilationId: String,
        val month: String,
        val year: Int,
        val questionId: String,                 // Or "ALL_QUESTIONS" if entire language missing from month
        val missingBcp47Code: String,           // e.g., "te-IN"
        val mediumCode: String,                 // e.g., "TM"
        val languageName: String,               // e.g., "Telugu"
        val affectedAppCount: Int,
        val sampleAffectedApps: List<String>,
        val detectedAt: String = currentTimestampStr()
    )

    data class ValidationReport(
        val isValid: Boolean,
        val schemaVersion: String,
        val documentType: String,
        val month: String,
        val year: Int,
        val declaredQuestionCount: Int,
        val parsedQuestionCount: Int,
        val supportedLanguages: List<String>,
        val categories: List<String>,
        val errors: List<String>,
        val warnings: List<String>,
        val missingTranslationByQuestion: Map<String, List<String>>, // questionId -> missing bcp47 list
        val parsedCompilation: UniversalMonthlyCompilation?
    )

    data class MediumResolutionResult(
        val appId: String,
        val appName: String,
        val mediumInfo: MediumMappingInfo,
        val monthId: String,
        val monthTitle: String,
        val totalQuestionsInMonth: Int,
        val availableQuestionsForMedium: List<Question>,
        val missingQuestionIdsForMedium: List<String>,
        val isFullyAvailable: Boolean,
        val isPartiallyAvailable: Boolean,
        val isCompletelyUnavailable: Boolean,
        val unavailableReasonMessage: String?
    )

    // =========================================================================
    // 3. CENTRALIZED STATE & AUDIT LOGS
    // =========================================================================

    val universalCompilationsState = mutableStateListOf<UniversalMonthlyCompilation>()
    val versionHistoryState = mutableStateListOf<UniversalCaVersionSnapshot>()
    val missingTranslationsState = mutableStateListOf<MissingTranslationRecord>()
    val appDistributionStatusState = mutableStateMapOf<String, AppDistributionStatus>()

    val lastUploadDateState = mutableStateOf(currentTimestampStr())
    val lastPublicationStatusState = mutableStateOf("Published & Synced across All Connected Apps")

    private fun currentDateStr(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    private fun currentTimestampStr(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

    // Production policy: do not seed dummy/hardcoded Current Affairs compilations at startup.
    // Compilations load dynamically from Firestore or Admin publishing workflows.

    // =========================================================================
    // 4. STRICT MULTILINGUAL JSON VALIDATOR (SCHEMA v2.0 + BACKWARD COMPATIBLE)
    // =========================================================================

    /**
     * Validates a Universal Multilingual Current Affairs JSON string before publishing.
     * Checks:
     * 1. Valid JSON structure & metadata (month, year, supported_languages)
     * 2. All language translations
     * 3. Question IDs and duplicate records
     * 4. Four MCQ options (A, B, C, D)
     * 5. Valid correct_option (A, B, C, D)
     * 6. Non-empty explanations
     * 7. Valid source references (name & url)
     */
    fun validateUniversalJson(
        jsonString: String,
        fallbackMonth: String = "October",
        fallbackYear: Int = 2026,
        targetAppIds: List<String> = listOf("ALL")
    ): ValidationReport {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val missingByQuestion = mutableMapOf<String, List<String>>()

        val trimmed = jsonString.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) {
            return ValidationReport(
                isValid = false,
                schemaVersion = "2.0",
                documentType = "universal_monthly_current_affairs",
                month = fallbackMonth,
                year = fallbackYear,
                declaredQuestionCount = 0,
                parsedQuestionCount = 0,
                supportedLanguages = emptyList(),
                categories = emptyList(),
                errors = listOf("JSON input is empty. Please paste or upload a valid Universal Multilingual JSON file."),
                warnings = emptyList(),
                missingTranslationByQuestion = emptyMap(),
                parsedCompilation = null
            )
        }

        try {
            val rootObj = if (trimmed.startsWith("{")) {
                JSONObject(trimmed)
            } else {
                errors.add("Root JSON must be an object containing 'schema_version', 'metadata', and 'questions'.")
                return ValidationReport(
                    isValid = false,
                    schemaVersion = "unknown",
                    documentType = "unknown",
                    month = fallbackMonth,
                    year = fallbackYear,
                    declaredQuestionCount = 0,
                    parsedQuestionCount = 0,
                    supportedLanguages = emptyList(),
                    categories = emptyList(),
                    errors = errors,
                    warnings = warnings,
                    missingTranslationByQuestion = emptyMap(),
                    parsedCompilation = null
                )
            }

            val schemaVersion = rootObj.optString("schema_version", "2.0").trim()
            val documentType = rootObj.optString("document_type", "universal_monthly_current_affairs").trim()

            val metadataObj = rootObj.optJSONObject("metadata")
            var month = metadataObj?.optString("month", "")?.trim().orEmpty()
            var year = metadataObj?.optInt("year", 0) ?: 0
            val declaredCount = metadataObj?.optInt("question_count", -1) ?: -1

            if (month.isBlank()) {
                month = rootObj.optString("month", fallbackMonth).trim().ifBlank { fallbackMonth }
                if (metadataObj == null) {
                    warnings.add("No 'metadata' block found; using month='$month', year='$fallbackYear'.")
                } else {
                    errors.add("metadata.month is missing or empty.")
                }
            }
            if (year <= 2000) {
                year = rootObj.optInt("year", fallbackYear).takeIf { it > 2000 } ?: fallbackYear
                if (metadataObj != null && !metadataObj.has("year")) {
                    errors.add("metadata.year is missing or invalid.")
                }
            }

            val supportedLangs = mutableListOf<String>()
            val langArray = metadataObj?.optJSONArray("supported_languages")
            if (langArray != null) {
                for (i in 0 until langArray.length()) {
                    val rawLang = langArray.optString(i, "").trim()
                    if (rawLang.isNotBlank()) {
                        val canonical = resolveMediumMapping(rawLang).bcp47Code
                        if (!supportedLangs.contains(canonical)) {
                            supportedLangs.add(canonical)
                        }
                    }
                }
            }

            val rawQuestionsList = mutableListOf<Pair<JSONObject, String>>()
            val topQuestionsArray = when {
                rootObj.has("questions") -> rootObj.optJSONArray("questions")
                rootObj.has("mcqs") -> rootObj.optJSONArray("mcqs")
                else -> null
            }

            if (rootObj.has("languages") && rootObj.optJSONObject("languages") != null) {
                val languagesObj = rootObj.getJSONObject("languages")
                val langKeys = languagesObj.keys()
                val questionMapByQId = linkedMapOf<String, JSONObject>()
                val optionLetters = listOf("A", "B", "C", "D", "E", "F")

                while (langKeys.hasNext()) {
                    val rawLangKey = langKeys.next().trim()
                    val canonicalBcp47 = resolveMediumMapping(rawLangKey).bcp47Code
                    if (!supportedLangs.contains(canonicalBcp47)) {
                        supportedLangs.add(canonicalBcp47)
                    }

                    val langBlock = languagesObj.optJSONObject(rawLangKey) ?: continue
                    val qArray = when {
                        langBlock.has("questions") -> langBlock.optJSONArray("questions")
                        langBlock.has("mcqs") -> langBlock.optJSONArray("mcqs")
                        else -> null
                    } ?: continue

                    for (qIdx in 0 until qArray.length()) {
                        val qObj = qArray.optJSONObject(qIdx) ?: continue
                        val rawId = qObj.optString("id", qObj.optString("questionId", "OCT26-${String.format("%03d", qIdx + 1)}")).trim()
                        val qId = if (rawId.isBlank()) "OCT26-${String.format("%03d", qIdx + 1)}" else rawId

                        val category = qObj.optString("category", qObj.optString("section", "General Current Affairs")).trim().ifBlank { "General Current Affairs" }
                        val correctOption = qObj.optString("correctOption", qObj.optString("answer", "A")).trim().uppercase()

                        val questionText = qObj.optString("question", qObj.optString("questionText", "")).trim()
                        val explanation = qObj.optString("explanation", qObj.optString("expl", "")).trim()

                        val optionsObj = JSONObject()
                        val optRaw = qObj.opt("options")
                        if (optRaw is JSONArray) {
                            for (oIdx in 0 until optRaw.length()) {
                                val key = optionLetters.getOrElse(oIdx) { ('A' + oIdx).toString() }
                                optionsObj.put(key, optRaw.optString(oIdx, "").trim())
                            }
                        } else if (optRaw is JSONObject) {
                            val oKeys = optRaw.keys()
                            while (oKeys.hasNext()) {
                                val k = oKeys.next().uppercase()
                                optionsObj.put(k, optRaw.optString(k, "").trim())
                            }
                        }

                        val existingQ = questionMapByQId.getOrPut(qId.uppercase()) {
                            JSONObject().apply {
                                put("id", qId)
                                put("category", category)
                                put("correctOption", correctOption)
                                put("translations", JSONObject())
                            }
                        }

                        val transMap = existingQ.getJSONObject("translations")
                        val langNode = JSONObject().apply {
                            put("question", questionText)
                            put("options", optionsObj)
                            put("explanation", explanation)
                        }
                        transMap.put(canonicalBcp47, langNode)
                    }
                }

                questionMapByQId.values.forEach { qSynthObj ->
                    rawQuestionsList.add(qSynthObj to qSynthObj.optString("category", "General Current Affairs"))
                }
            } else if (topQuestionsArray != null && topQuestionsArray.length() > 0) {
                for (i in 0 until topQuestionsArray.length()) {
                    val qObj = topQuestionsArray.optJSONObject(i)
                    if (qObj != null) {
                        rawQuestionsList.add(qObj to "General Current Affairs")
                    } else {
                        errors.add("Question at index $i is not a valid JSON object.")
                    }
                }
            } else if (rootObj.has("sections")) {
                val sectionsArray = rootObj.optJSONArray("sections")
                if (sectionsArray != null && sectionsArray.length() > 0) {
                    val emptySectionNames = mutableListOf<String>()
                    var populatedSectionCount = 0
                    for (sIdx in 0 until sectionsArray.length()) {
                        val secObj = sectionsArray.optJSONObject(sIdx) ?: continue
                        val secName = secObj.optString(
                            "section_name",
                            secObj.optString("section_id", "Section ${sIdx + 1}")
                        ).trim().ifBlank { "Section ${sIdx + 1}" }
                        val secQuestions = secObj.optJSONArray("questions")
                        if (secQuestions == null || secQuestions.length() == 0) {
                            emptySectionNames.add(secName)
                        } else {
                            populatedSectionCount++
                            for (qIdx in 0 until secQuestions.length()) {
                                val qObj = secQuestions.optJSONObject(qIdx)
                                if (qObj != null) {
                                    rawQuestionsList.add(qObj to secName)
                                } else {
                                    errors.add("Section '$secName' question at index $qIdx is not a valid JSON object.")
                                }
                            }
                        }
                    }
                    if (emptySectionNames.isNotEmpty()) {
                        warnings.add(
                            "${emptySectionNames.size} of ${sectionsArray.length()} sections have 0 questions ($populatedSectionCount populated): ${emptySectionNames.joinToString(", ")}."
                        )
                    }
                }
            }

            if (rawQuestionsList.isEmpty()) {
                errors.add("JSON must contain a non-empty 'questions' array or 'sections' array with questions.")
                return ValidationReport(
                    isValid = false,
                    schemaVersion = schemaVersion,
                    documentType = documentType,
                    month = month,
                    year = year,
                    declaredQuestionCount = declaredCount.coerceAtLeast(0),
                    parsedQuestionCount = 0,
                    supportedLanguages = supportedLangs,
                    categories = emptyList(),
                    errors = errors,
                    warnings = warnings,
                    missingTranslationByQuestion = emptyMap(),
                    parsedCompilation = null
                )
            }

            if (declaredCount > 0 && declaredCount != rawQuestionsList.size) {
                warnings.add("metadata.question_count ($declaredCount) differs from actual parsed questions count (${rawQuestionsList.size}).")
            }

            val seenQuestionIds = mutableSetOf<String>()
            val parsedQuestions = mutableListOf<UniversalCurrentAffairsQuestion>()
            val categoriesSet = linkedSetOf<String>()
            val discoveredLangs = linkedSetOf<String>()
            val requiredOptions = listOf("A", "B", "C", "D")

            for (i in rawQuestionsList.indices) {
                val (qObj, fallbackSectionCategory) = rawQuestionsList[i]

                val qLabel = "Question #${i + 1}"
                val qId = qObj.optString("id", "").trim()
                if (qId.isBlank()) {
                    errors.add("$qLabel: Missing 'id' field (e.g., 'OCT26-00${i + 1}').")
                } else if (!seenQuestionIds.add(qId.uppercase())) {
                    errors.add("$qLabel ($qId): Duplicate question ID detected.")
                }

                val category = qObj.optString("category", fallbackSectionCategory).trim().ifBlank { fallbackSectionCategory }
                categoriesSet.add(category)

                val difficulty = qObj.optString("difficulty", "Medium").trim().ifBlank { "Medium" }
                val correctOption = qObj.optString(
                    "correct_option",
                    qObj.optString("correctOption", "")
                ).trim().uppercase()

                if (correctOption !in requiredOptions) {
                    errors.add("$qLabel (${qId.ifBlank { "idx-$i" }}): 'correct_option' must be A, B, C, or D (found '$correctOption').")
                }

                val examTags = mutableListOf<String>()
                val tagsArray = qObj.optJSONArray("exam_tags")
                if (tagsArray != null) {
                    for (t in 0 until tagsArray.length()) {
                        val tag = tagsArray.optString(t, "").trim()
                        if (tag.isNotBlank()) examTags.add(tag)
                    }
                }

                // Validate Source Reference
                val sourceObj = qObj.optJSONObject("source")
                val sourceName: String
                val sourceUrl: String
                if (sourceObj != null) {
                    sourceName = sourceObj.optString("name", "").trim()
                    sourceUrl = sourceObj.optString("url", "").trim()
                    if (sourceName.isBlank()) {
                        errors.add("$qLabel ($qId): 'source.name' is empty.")
                    }
                    if (sourceUrl.isBlank()) {
                        errors.add("$qLabel ($qId): 'source.url' is empty.")
                    } else if (sourceUrl.contains("PressReleseDetailm.aspx", ignoreCase = true)) {
                        warnings.add("$qLabel ($qId): Source URL contains typo 'PressReleseDetailm.aspx' (expected 'PressReleaseDetailm.aspx').")
                    }
                } else {
                    val flatSource = qObj.optString("source", "").trim()
                    if (flatSource.isNotBlank()) {
                        sourceName = flatSource
                        sourceUrl = "https://pib.gov.in"
                    } else {
                        errors.add("$qLabel ($qId): Missing 'source' reference object ({ \"name\": \"...\", \"url\": \"...\" }).")
                        sourceName = ""
                        sourceUrl = ""
                    }
                }

                // Validate Translations
                val translationsMap = linkedMapOf<String, UniversalQuestionTranslation>()
                val transObj = qObj.optJSONObject("translations")

                // Extract English options first (if present) to detect untranslated English option copy-pastes into Telugu/Hindi
                val englishOptsNode = transObj?.optJSONObject("en-IN")?.optJSONObject("options")
                val englishOptsSnapshot = linkedMapOf<String, String>()
                if (englishOptsNode != null) {
                    for (optKey in requiredOptions) {
                        englishOptsSnapshot[optKey] = englishOptsNode.optString(optKey, "").trim()
                    }
                }

                if (transObj != null) {
                    val keys = transObj.keys()
                    while (keys.hasNext()) {
                        val rawLangKey = keys.next().trim()
                        val canonicalBcp47 = resolveMediumMapping(rawLangKey).bcp47Code
                        val langNode = transObj.optJSONObject(rawLangKey)
                        if (langNode == null) {
                            errors.add("$qLabel ($qId) [$rawLangKey]: Translation block is not a valid JSON object.")
                            continue
                        }

                        var langHasError = false
                        val rawQuestionNode = if (langNode.has("question")) langNode.opt("question") else langNode.opt("questionText")
                        val qText = when (rawQuestionNode) {
                            is JSONObject, is JSONArray -> {
                                errors.add(
                                    "$qLabel ($qId) [$canonicalBcp47]: Invalid schema type — 'question' must be a text String, but found a JSON Object/Array (${rawQuestionNode.toString().take(65)})."
                                )
                                langHasError = true
                                ""
                            }
                            is String -> rawQuestionNode.trim()
                            else -> langNode.optString("question", langNode.optString("questionText", "")).trim()
                        }

                        if (qText.isBlank() && !langHasError) {
                            errors.add("$qLabel ($qId) [$canonicalBcp47]: Translated 'question' text is missing or empty.")
                            langHasError = true
                        }

                        val optsNode = langNode.optJSONObject("options")
                        val optsMap = linkedMapOf<String, String>()
                        if (optsNode == null) {
                            errors.add("$qLabel ($qId) [$canonicalBcp47]: Missing 'options' object.")
                            langHasError = true
                        } else {
                            for (optKey in requiredOptions) {
                                val rawOpt = optsNode.opt(optKey)
                                if (rawOpt is JSONObject || rawOpt is JSONArray) {
                                    errors.add("$qLabel ($qId) [$canonicalBcp47]: Option '$optKey' must be a String, not a JSON object/array.")
                                    langHasError = true
                                } else {
                                    val optVal = optsNode.optString(optKey, "").trim()
                                    if (optVal.isBlank()) {
                                        errors.add("$qLabel ($qId) [$canonicalBcp47]: Option '$optKey' is missing or empty.")
                                        langHasError = true
                                    } else {
                                        optsMap[optKey] = optVal
                                    }
                                }
                            }
                        }

                        val explanationText = langNode.optString("explanation", "").trim()
                        if (explanationText.isBlank()) {
                            errors.add("$qLabel ($qId) [$canonicalBcp47]: Translated 'explanation' is missing or empty.")
                            langHasError = true
                        }

                        // Script & Language Purity Check (No language mixing inside a Medium!)
                        if (!langHasError && qText.isNotBlank() && optsMap.size == 4 && explanationText.isNotBlank()) {
                            val scriptErrors = validateTranslationScriptPurity(
                                qLabel = qLabel,
                                qId = qId,
                                bcp47Code = canonicalBcp47,
                                questionText = qText,
                                options = optsMap,
                                explanationText = explanationText,
                                referenceEnglishOptions = englishOptsSnapshot
                            )
                            if (scriptErrors.isNotEmpty()) {
                                errors.addAll(scriptErrors)
                                langHasError = true
                            }
                        }

                        if (!langHasError && qText.isNotBlank() && optsMap.size == 4 && explanationText.isNotBlank()) {
                            translationsMap[canonicalBcp47] = UniversalQuestionTranslation(
                                bcp47Code = canonicalBcp47,
                                question = qText,
                                options = optsMap,
                                explanation = explanationText
                            )
                            discoveredLangs.add(canonicalBcp47)
                        }
                    }
                } else {
                    errors.add("$qLabel ($qId): Missing 'translations' object.")
                }

                if (translationsMap.isEmpty()) {
                    errors.add("$qLabel ($qId): Contains no valid language translations.")
                }

                // Check if any declared supported_languages are missing or rejected in this question
                val missingForThisQ = supportedLangs.filter { !translationsMap.containsKey(it) }
                if (missingForThisQ.isNotEmpty()) {
                    missingByQuestion[qId.ifBlank { "Q-${i + 1}" }] = missingForThisQ
                    warnings.add("$qLabel ($qId): Missing or invalid translation(s) for declared language(s): ${missingForThisQ.joinToString(", ")}.")
                }

                parsedQuestions.add(
                    UniversalCurrentAffairsQuestion(
                        id = qId.ifBlank { "${month.take(3).uppercase()}${year.toString().takeLast(2)}-${String.format("%03d", i + 1)}" },
                        category = category,
                        difficulty = difficulty,
                        correctOption = correctOption.ifBlank { "A" },
                        examTags = examTags,
                        translations = translationsMap,
                        source = UniversalSourceRef(
                            name = sourceName.ifBlank { "PIB" },
                            url = sourceUrl.ifBlank { "https://pib.gov.in" }
                        )
                    )
                )
            }

            val finalSupportedLanguages = if (supportedLangs.isNotEmpty()) {
                (supportedLangs + discoveredLangs).distinct()
            } else {
                discoveredLangs.toList()
            }

            if (finalSupportedLanguages.isEmpty()) {
                errors.add("No supported languages found in metadata or question translations.")
            }

            val isValid = errors.isEmpty() && parsedQuestions.isNotEmpty()
            val compId = "ca-$month-$year"
            val existingVersion = universalCompilationsState.find {
                it.month.equals(month, ignoreCase = true) && it.year == year
            }?.version ?: 0

            val compilation = if (isValid) {
                UniversalMonthlyCompilation(
                    id = compId,
                    schemaVersion = schemaVersion,
                    documentType = documentType,
                    month = month,
                    year = year,
                    title = "$month $year Current Affairs",
                    supportedLanguages = finalSupportedLanguages,
                    questions = parsedQuestions,
                    mappedAppIds = targetAppIds.ifEmpty { listOf("ALL") },
                    isActive = true,
                    version = existingVersion + 1,
                    publishedDate = currentDateStr(),
                    lastUpdatedTimestamp = currentTimestampStr(),
                    publicationStatus = if (existingVersion > 0) "UPDATED" else "PUBLISHED",
                    rawJsonSnapshot = jsonString
                )
            } else null

            return ValidationReport(
                isValid = isValid,
                schemaVersion = schemaVersion,
                documentType = documentType,
                month = month,
                year = year,
                declaredQuestionCount = if (declaredCount > 0) declaredCount else parsedQuestions.size,
                parsedQuestionCount = parsedQuestions.size,
                supportedLanguages = finalSupportedLanguages,
                categories = categoriesSet.toList(),
                errors = errors,
                warnings = warnings,
                missingTranslationByQuestion = missingByQuestion,
                parsedCompilation = compilation
            )
        } catch (e: Exception) {
            return ValidationReport(
                isValid = false,
                schemaVersion = "2.0",
                documentType = "universal_monthly_current_affairs",
                month = fallbackMonth,
                year = fallbackYear,
                declaredQuestionCount = 0,
                parsedQuestionCount = 0,
                supportedLanguages = emptyList(),
                categories = emptyList(),
                errors = listOf("JSON Syntax Error: ${e.message}"),
                warnings = emptyList(),
                missingTranslationByQuestion = emptyMap(),
                parsedCompilation = null
            )
        }
    }

    /**
     * Enforces strict script and language purity within a question translation so that:
     * - Telugu Medium (te-IN / TM) never contains Hindi (Devanagari) questions or untranslated English options
     * - Hindi Medium (hi-IN / HM) never contains Telugu script
     * - English Medium (en-IN / EM) never contains Telugu or Devanagari script
     */
    private fun validateTranslationScriptPurity(
        qLabel: String,
        qId: String,
        bcp47Code: String,
        questionText: String,
        options: Map<String, String>,
        explanationText: String,
        referenceEnglishOptions: Map<String, String>
    ): List<String> {
        val purityErrors = mutableListOf<String>()
        val hasTeluguInQ = questionText.any { it in '\u0C00'..'\u0C7F' }
        val hasDevanagariInQ = questionText.any { it in '\u0900'..'\u097F' }
        val hasTeluguInExp = explanationText.any { it in '\u0C00'..'\u0C7F' }
        val hasDevanagariInExp = explanationText.any { it in '\u0900'..'\u097F' }

        when (bcp47Code) {
            "te-IN" -> {
                if (hasDevanagariInQ) {
                    purityErrors.add(
                        "$qLabel ($qId) [te-IN]: Language mismatch — Telugu 'question' contains Hindi/Devanagari script ('${questionText.take(45)}...')."
                    )
                } else if (!hasTeluguInQ) {
                    purityErrors.add(
                        "$qLabel ($qId) [te-IN]: Telugu 'question' does not contain any Telugu script characters."
                    )
                }
                if (hasDevanagariInExp) {
                    purityErrors.add(
                        "$qLabel ($qId) [te-IN]: Language mismatch — Telugu 'explanation' contains Hindi/Devanagari script."
                    )
                } else if (!hasTeluguInExp) {
                    purityErrors.add(
                        "$qLabel ($qId) [te-IN]: Telugu 'explanation' does not contain any Telugu script characters."
                    )
                }
                // Check if options A-D are untranslated English phrases (ignoring pure numbers/acronyms like 77, NVS-01, PMAY-Gramin 2.0)
                val anyOptionHasTelugu = options.values.any { opt -> opt.any { it in '\u0C00'..'\u0C7F' } }
                val allIdenticalToEnglish = referenceEnglishOptions.size == 4 &&
                    options.all { (k, v) -> referenceEnglishOptions[k].equals(v, ignoreCase = true) }
                val looksLikeTranslatableEnglishWords = options.values.all { opt ->
                    opt.any { it.isLetter() } &&
                        !opt.any { it.isDigit() } &&
                        opt.contains(" ")
                }
                if (!anyOptionHasTelugu && allIdenticalToEnglish && looksLikeTranslatableEnglishWords) {
                    purityErrors.add(
                        "$qLabel ($qId) [te-IN]: Language mixing detected — Telugu options A–D are untranslated English text (${options.values.joinToString(", ")})."
                    )
                }
            }
            "hi-IN" -> {
                if (hasTeluguInQ) {
                    purityErrors.add(
                        "$qLabel ($qId) [hi-IN]: Language mismatch — Hindi 'question' contains Telugu script ('${questionText.take(45)}...')."
                    )
                } else if (!hasDevanagariInQ) {
                    purityErrors.add(
                        "$qLabel ($qId) [hi-IN]: Hindi 'question' does not contain any Hindi/Devanagari script characters."
                    )
                }
                if (hasTeluguInExp) {
                    purityErrors.add(
                        "$qLabel ($qId) [hi-IN]: Language mismatch — Hindi 'explanation' contains Telugu script."
                    )
                } else if (!hasDevanagariInExp) {
                    purityErrors.add(
                        "$qLabel ($qId) [hi-IN]: Hindi 'explanation' does not contain any Hindi/Devanagari script characters."
                    )
                }
            }
            "en-IN" -> {
                if (hasTeluguInQ || hasDevanagariInQ) {
                    purityErrors.add(
                        "$qLabel ($qId) [en-IN]: Language mismatch — English 'question' contains non-English Indic script."
                    )
                }
            }
        }
        return purityErrors
    }

    // =========================================================================
    // 5. PUBLISH, UPDATE EXISTING MONTH, PARTIAL TRANSLATION PATCH & ROLLBACK
    // =========================================================================

    /**
     * Publishes a validated UniversalMonthlyCompilation to its selected apps,
     * automatically backing up any existing version before overwriting,
     * auditing missing translations across all registered app mediums,
     * and syncing with Cloud Firestore.
     */
    private fun preparePublishCompilation(
        compilation: UniversalMonthlyCompilation,
        actionType: String = "INITIAL_PUBLISH",
        summaryNote: String = ""
    ): Pair<UniversalMonthlyCompilation, List<String>> {
        val translationErrors = validateTranslationsForApps(compilation, compilation.mappedAppIds)
        require(translationErrors.isEmpty()) {
            "Cannot publish Current Affairs with missing app-medium translations:\n${translationErrors.joinToString("\n")}"
        }

        val existingIndex = universalCompilationsState.indexOfFirst {
            it.month.equals(compilation.month, ignoreCase = true) && it.year == compilation.year
        }
        val previousAppIds = universalCompilationsState.getOrNull(existingIndex)
            ?.let(::resolveTargetAppIds)
            .orEmpty()

        val finalVersion: Int
        val finalCompilation: UniversalMonthlyCompilation

        if (existingIndex != -1) {
            val previous = universalCompilationsState[existingIndex]
            val backupExists = versionHistoryState.any {
                it.monthCompilationId == previous.id && it.versionNumber == previous.version
            }
            if (!backupExists) {
                versionHistoryState.add(
                    0,
                    UniversalCaVersionSnapshot(
                        monthCompilationId = previous.id,
                        month = previous.month,
                        year = previous.year,
                        versionNumber = previous.version,
                        actionType = "PRE_UPDATE_BACKUP",
                        summary = "Automatic backup of ${previous.month} ${previous.year} (v${previous.version}) prior to update",
                        supportedLanguages = previous.supportedLanguages,
                        questionCount = previous.questions.size,
                        snapshotCompilation = previous
                    )
                )
            }
            finalVersion = previous.version + 1
            finalCompilation = compilation.copy(
                id = previous.id,
                version = finalVersion,
                publicationStatus = "UPDATED (v$finalVersion)",
                lastUpdatedTimestamp = currentTimestampStr(),
                rawJsonSnapshot = compilation.rawJsonSnapshot.ifBlank { serializeCompilationToJson(compilation) }
            )
            universalCompilationsState[existingIndex] = finalCompilation
        } else {
            finalVersion = 1
            finalCompilation = compilation.copy(
                version = 1,
                publicationStatus = "PUBLISHED (v1)",
                lastUpdatedTimestamp = currentTimestampStr(),
                rawJsonSnapshot = compilation.rawJsonSnapshot.ifBlank { serializeCompilationToJson(compilation) }
            )
            universalCompilationsState.add(0, finalCompilation)
        }

        versionHistoryState.add(
            0,
            UniversalCaVersionSnapshot(
                monthCompilationId = finalCompilation.id,
                month = finalCompilation.month,
                year = finalCompilation.year,
                versionNumber = finalVersion,
                actionType = actionType,
                summary = summaryNote.ifBlank {
                    "Published ${finalCompilation.questions.size} multilingual MCQs (${finalCompilation.supportedLanguages.joinToString(", ")})"
                },
                supportedLanguages = finalCompilation.supportedLanguages,
                questionCount = finalCompilation.questions.size,
                snapshotCompilation = finalCompilation
            )
        )

        lastUploadDateState.value = finalCompilation.lastUpdatedTimestamp
        lastPublicationStatusState.value =
            "${finalCompilation.month} ${finalCompilation.year} v$finalVersion Published (${finalCompilation.supportedLanguages.joinToString(", ")})"

        refreshMissingTranslationsAudit()
        syncAllToSampleDataMonthlyState()
        return finalCompilation to previousAppIds
    }

    fun publishUniversalCompilation(
        compilation: UniversalMonthlyCompilation,
        actionType: String = "INITIAL_PUBLISH",
        summaryNote: String = ""
    ): UniversalMonthlyCompilation {
        val (finalCompilation, previousAppIds) = preparePublishCompilation(
            compilation = compilation,
            actionType = actionType,
            summaryNote = summaryNote
        )
        syncCompilationToFirestore(finalCompilation)
        syncCompilationToApps(finalCompilation, previousAppIds)
        return finalCompilation
    }

    suspend fun publishUniversalCompilationAndAwait(
        compilation: UniversalMonthlyCompilation,
        actionType: String = "INITIAL_PUBLISH",
        summaryNote: String = ""
    ): Result<UniversalMonthlyCompilation> {
        return try {
            val (finalCompilation, previousAppIds) = preparePublishCompilation(
                compilation = compilation,
                actionType = actionType,
                summaryNote = summaryNote
            )
            val centralResult = syncCompilationToFirestoreAndAwait(finalCompilation)
            if (centralResult.isFailure) {
                return Result.failure(
                    centralResult.exceptionOrNull()
                        ?: Exception("Failed to synchronize central Current Affairs tables.")
                )
            }
            val appsResult = syncCompilationToAppsAndAwait(finalCompilation, previousAppIds)
            if (appsResult.isFailure) {
                return Result.failure(
                    appsResult.exceptionOrNull()
                        ?: Exception("Failed to distribute Current Affairs to one or more apps.")
                )
            }
            Result.success(finalCompilation)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun validateTranslationsForApps(
        compilation: UniversalMonthlyCompilation,
        appIds: List<String>
    ): List<String> {
        val targetIds = if (
            appIds.isEmpty() || appIds.any { it.equals("ALL", ignoreCase = true) }
        ) {
            SampleData.appsListState.filter { it.isActive }.map { it.id }
        } else {
            appIds
        }
        val apps = SampleData.appsListState.filter { targetIds.contains(it.id) }
        val errors = mutableListOf<String>()
        if (compilation.questions.isEmpty()) {
            errors.add("Current Affairs compilation contains no questions.")
        }
        val missingApps = targetIds.filterNot { id -> apps.any { it.id == id } }
        missingApps.forEach { errors.add("Selected app '$it' is not present in the application registry.") }
        if (apps.isEmpty()) return errors.ifEmpty { listOf("Select at least one registered app.") }

        apps.forEach { app ->
            val medium = detectAppMedium(app)
            compilation.questions.forEach { question ->
                val translation = question.translations[medium.bcp47Code]
                val isComplete = translation != null &&
                    translation.question.isNotBlank() &&
                    listOf("A", "B", "C", "D").all { !translation.options[it].isNullOrBlank() } &&
                    translation.explanation.isNotBlank()
                if (!isComplete) {
                    errors.add("${app.name} (${medium.mediumCode}): question ${question.id} is missing a complete ${medium.bcp47Code} translation.")
                }
            }
        }
        return errors
    }

    fun retryAppDistribution(compilationId: String, appId: String): Boolean {
        val compilation = universalCompilationsState.firstOrNull { it.id == compilationId } ?: return false
        val app = SampleData.appsListState.firstOrNull { it.id == appId } ?: return false
        syncCompilationToApp(compilation, app)
        return true
    }

    suspend fun retryAppDistributionAndAwait(compilationId: String, appId: String): Result<Unit> {
        val compilation = universalCompilationsState.firstOrNull { it.id == compilationId }
            ?: return Result.failure(IllegalArgumentException("Compilation '$compilationId' is unavailable."))
        val app = SampleData.appsListState.firstOrNull { it.id == appId }
            ?: return Result.failure(IllegalArgumentException("App '$appId' is not registered."))
        return syncCompilationToAppAndAwait(compilation, app)
    }

    private fun distributionStatusKey(compilationId: String, appId: String): String =
        "${compilationId}_$appId"

    private fun resolveTargetAppIds(compilation: UniversalMonthlyCompilation): List<String> =
        compilation.mappedAppIds
            .filterNot { it.equals("ALL", ignoreCase = true) }
            .ifEmpty { SampleData.appsListState.filter { it.isActive }.map { it.id } }

    private fun syncCompilationToApps(
        compilation: UniversalMonthlyCompilation,
        previousAppIds: List<String>
    ) {
        val targetIds = resolveTargetAppIds(compilation)
        FirebaseSyncManager.deleteLegacyMonthlyCurrentAffairsProjection(compilation.id)
        (previousAppIds - targetIds.toSet()).forEach { removedAppId ->
            FirebaseSyncManager.deleteUniversalMonthlyCurrentAffairsFromFirestore(
                compilationId = compilation.id,
                appId = removedAppId
            )
        }
        val apps = SampleData.appsListState.filter { targetIds.contains(it.id) }
        apps.forEach { syncCompilationToApp(compilation, it) }
    }

    private suspend fun syncCompilationToAppsAndAwait(
        compilation: UniversalMonthlyCompilation,
        previousAppIds: List<String>
    ): Result<Unit> = coroutineScope {
        val targetIds = resolveTargetAppIds(compilation)
        FirebaseSyncManager.deleteLegacyMonthlyCurrentAffairsProjection(compilation.id)
        (previousAppIds - targetIds.toSet()).forEach { removedAppId ->
            FirebaseSyncManager.deleteUniversalMonthlyCurrentAffairsFromFirestore(
                compilationId = compilation.id,
                appId = removedAppId
            )
        }
        val apps = SampleData.appsListState.filter { targetIds.contains(it.id) }
        if (apps.isEmpty()) {
            return@coroutineScope Result.failure(IllegalStateException("No matching target apps found."))
        }
        val results = apps.map { app ->
            async { app to syncCompilationToAppAndAwait(compilation, app) }
        }.awaitAll()
        val firstFailure = results.firstOrNull { it.second.isFailure }
        if (firstFailure != null) {
            val failedCount = results.count { it.second.isFailure }
            val errMsg = firstFailure.second.exceptionOrNull()?.message ?: "Distribution failed."
            Result.failure(Exception("Distribution failed for $failedCount app(s): $errMsg", firstFailure.second.exceptionOrNull()))
        } else {
            Result.success(Unit)
        }
    }

    private fun prepareAppSyncModel(
        compilation: UniversalMonthlyCompilation,
        app: AppTenantModel
    ): Triple<MediumMappingInfo, MonthlyCurrentAffairsModel?, AppDistributionStatus> {
        val medium = detectAppMedium(app)
        val resolved = resolveCompilationForApp(compilation, app)
        if (!resolved.isFullyAvailable) {
            return Triple(
                medium,
                null,
                AppDistributionStatus(
                    appId = app.id,
                    appName = app.name,
                    mediumCode = medium.mediumCode,
                    languageName = medium.languageName,
                    questionCount = resolved.availableQuestionsForMedium.size,
                    status = "BLOCKED",
                    error = resolved.unavailableReasonMessage.orEmpty()
                )
            )
        }
        val localized = toMonthlyCurrentAffairsModelForApp(compilation, app).copy(
            appId = app.id,
            mappedAppIds = listOf(app.id),
            pdfUrl = compilation.pdfUrl,
            pdfStoragePath = compilation.pdfStoragePath,
            tenantId = compilation.tenantId
        )
        val pending = AppDistributionStatus(
            appId = app.id,
            appName = app.name,
            mediumCode = medium.mediumCode,
            languageName = medium.languageName,
            questionCount = resolved.availableQuestionsForMedium.size,
            status = "PENDING"
        )
        return Triple(medium, localized, pending)
    }

    private fun syncCompilationToApp(
        compilation: UniversalMonthlyCompilation,
        app: AppTenantModel
    ) {
        val key = distributionStatusKey(compilation.id, app.id)
        val (medium, localized, initialStatus) = prepareAppSyncModel(compilation, app)
        appDistributionStatusState[key] = initialStatus
        if (localized == null) return

        FirebaseSyncManager.syncUniversalMonthlyCurrentAffairsToFirestore(
            ca = localized,
            documentId = "${compilation.id}_${app.id}"
        ) { error ->
            appDistributionStatusState[key] = AppDistributionStatus(
                appId = app.id,
                appName = app.name,
                mediumCode = medium.mediumCode,
                languageName = medium.languageName,
                questionCount = initialStatus.questionCount,
                status = if (error == null) "PUBLISHED" else "FAILED",
                error = error?.message.orEmpty()
            )
        }
    }

    private suspend fun syncCompilationToAppAndAwait(
        compilation: UniversalMonthlyCompilation,
        app: AppTenantModel
    ): Result<Unit> {
        val key = distributionStatusKey(compilation.id, app.id)
        val (medium, localized, initialStatus) = prepareAppSyncModel(compilation, app)
        appDistributionStatusState[key] = initialStatus
        if (localized == null) {
            return Result.failure(IllegalStateException(initialStatus.error.ifBlank { "Translation incomplete for ${app.name}" }))
        }
        val syncResult = FirebaseSyncManager.syncUniversalMonthlyCurrentAffairsToFirestoreAndAwait(
            ca = localized,
            documentId = "${compilation.id}_${app.id}"
        )
        val err = syncResult.exceptionOrNull()
        appDistributionStatusState[key] = AppDistributionStatus(
            appId = app.id,
            appName = app.name,
            mediumCode = medium.mediumCode,
            languageName = medium.languageName,
            questionCount = initialStatus.questionCount,
            status = if (syncResult.isSuccess) "PUBLISHED" else "FAILED",
            error = err?.message.orEmpty()
        )
        return syncResult
    }

    private fun buildPatchedTranslationCompilation(
        month: String,
        year: Int,
        bcp47LanguageCode: String,
        questionTranslations: Map<String, UniversalQuestionTranslation>
    ): Result<Pair<String, UniversalMonthlyCompilation>> {
        val canonicalBcp47 = resolveMediumMapping(bcp47LanguageCode).bcp47Code
        val existingIndex = universalCompilationsState.indexOfFirst {
            it.month.equals(month, ignoreCase = true) && it.year == year
        }
        if (existingIndex == -1) {
            return Result.failure(IllegalArgumentException("Month compilation '$month $year' not found."))
        }

        val existing = universalCompilationsState[existingIndex]
        var updatedCount = 0
        val updatedQuestions = existing.questions.map { q ->
            val patch = questionTranslations[q.id]
            if (patch != null) {
                updatedCount++
                val mergedTranslations = q.translations.toMutableMap()
                mergedTranslations[canonicalBcp47] = patch.copy(bcp47Code = canonicalBcp47)
                q.copy(translations = mergedTranslations)
            } else {
                q
            }
        }

        if (updatedCount == 0) {
            return Result.failure(IllegalArgumentException("No matching question IDs found in '$month $year' for translation update."))
        }

        val updatedLangs = (existing.supportedLanguages + canonicalBcp47).distinct()
        val patchedCompilation = existing.copy(
            supportedLanguages = updatedLangs,
            questions = updatedQuestions
        )
        val note = "Added/Updated $canonicalBcp47 translations for $updatedCount question(s) without altering other languages"
        return Result.success(
            note to patchedCompilation.copy(rawJsonSnapshot = serializeCompilationToJson(patchedCompilation))
        )
    }

    fun updateMissingTranslationForMonth(
        month: String,
        year: Int,
        bcp47LanguageCode: String,
        questionTranslations: Map<String, UniversalQuestionTranslation>
    ): Result<UniversalMonthlyCompilation> {
        val prep = buildPatchedTranslationCompilation(month, year, bcp47LanguageCode, questionTranslations)
        if (prep.isFailure) return Result.failure(prep.exceptionOrNull()!!)
        val (summaryNote, patched) = prep.getOrThrow()
        return try {
            val published = publishUniversalCompilation(
                compilation = patched,
                actionType = "MISSING_TRANSLATION_PATCH",
                summaryNote = summaryNote
            )
            Result.success(published)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateMissingTranslationForMonthAndAwait(
        month: String,
        year: Int,
        bcp47LanguageCode: String,
        questionTranslations: Map<String, UniversalQuestionTranslation>
    ): Result<UniversalMonthlyCompilation> {
        val prep = buildPatchedTranslationCompilation(month, year, bcp47LanguageCode, questionTranslations)
        if (prep.isFailure) return Result.failure(prep.exceptionOrNull()!!)
        val (summaryNote, patched) = prep.getOrThrow()
        return publishUniversalCompilationAndAwait(
            compilation = patched,
            actionType = "MISSING_TRANSLATION_PATCH",
            summaryNote = summaryNote
        )
    }

    fun patchMissingLanguageFromJson(
        month: String,
        year: Int,
        targetBcp47Code: String,
        jsonPatchString: String
    ): Result<UniversalMonthlyCompilation> {
        return try {
            val canonicalBcp47 = resolveMediumMapping(targetBcp47Code).bcp47Code
            val root = JSONObject(jsonPatchString.trimStart('\uFEFF').trim())
            val qArray = root.optJSONArray("questions")
                ?: return Result.failure(IllegalArgumentException("JSON must contain a 'questions' array."))

            val map = mutableMapOf<String, UniversalQuestionTranslation>()
            for (i in 0 until qArray.length()) {
                val qObj = qArray.optJSONObject(i) ?: continue
                val qId = qObj.optString("id", "").trim()
                if (qId.isBlank()) continue

                val transNode = qObj.optJSONObject("translations")?.optJSONObject(canonicalBcp47)
                    ?: qObj.optJSONObject("translations")?.let { t ->
                        val matchingKey = t.keys().asSequence().firstOrNull { k ->
                            resolveMediumMapping(k).bcp47Code == canonicalBcp47
                        }
                        if (matchingKey != null) t.optJSONObject(matchingKey) else null
                    }
                    ?: qObj

                val qText = transNode.optString("question", transNode.optString("questionText", "")).trim()
                val optsObj = transNode.optJSONObject("options")
                val explanation = transNode.optString("explanation", "").trim()
                if (qText.isBlank() || optsObj == null || explanation.isBlank()) {
                    return Result.failure(
                        IllegalArgumentException("Question '$qId' has incomplete translation fields (question, options A-D, or explanation) for $canonicalBcp47.")
                    )
                }

                val opts = linkedMapOf<String, String>()
                for (letter in listOf("A", "B", "C", "D")) {
                    val v = optsObj.optString(letter, "").trim()
                    if (v.isBlank()) {
                        return Result.failure(IllegalArgumentException("Question '$qId' is missing option '$letter' for $canonicalBcp47."))
                    }
                    opts[letter] = v
                }

                map[qId] = UniversalQuestionTranslation(
                    bcp47Code = canonicalBcp47,
                    question = qText,
                    options = opts,
                    explanation = explanation
                )
            }

            updateMissingTranslationForMonth(month, year, canonicalBcp47, map)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Rolls back a month's Current Affairs compilation to a previous version snapshot.
     * Creates a safety backup of the current state before restoring the target version.
     */
    private fun applyRollbackLocalState(versionId: String): Result<UniversalMonthlyCompilation> {
        val targetSnapshot = versionHistoryState.find { it.versionId == versionId }
            ?: return Result.failure(IllegalArgumentException("Version '$versionId' not found in history."))

        val restored = targetSnapshot.snapshotCompilation
        val currentIndex = universalCompilationsState.indexOfFirst {
            it.id == restored.id || (it.month.equals(restored.month, ignoreCase = true) && it.year == restored.year)
        }

        if (currentIndex != -1) {
            val currentActive = universalCompilationsState[currentIndex]
            versionHistoryState.add(
                0,
                UniversalCaVersionSnapshot(
                    monthCompilationId = currentActive.id,
                    month = currentActive.month,
                    year = currentActive.year,
                    versionNumber = currentActive.version,
                    actionType = "PRE_ROLLBACK_BACKUP",
                    summary = "Backup of v${currentActive.version} before rolling back to v${restored.version}",
                    supportedLanguages = currentActive.supportedLanguages,
                    questionCount = currentActive.questions.size,
                    snapshotCompilation = currentActive
                )
            )
            val newVersionNum = currentActive.version + 1
            val rolledBackComp = restored.copy(
                version = newVersionNum,
                publicationStatus = "ROLLED BACK TO v${restored.version} (now v$newVersionNum)",
                lastUpdatedTimestamp = currentTimestampStr()
            )
            universalCompilationsState[currentIndex] = rolledBackComp

            versionHistoryState.add(
                0,
                UniversalCaVersionSnapshot(
                    monthCompilationId = rolledBackComp.id,
                    month = rolledBackComp.month,
                    year = rolledBackComp.year,
                    versionNumber = newVersionNum,
                    actionType = "ROLLBACK_RESTORE",
                    summary = "Rolled back ${rolledBackComp.month} ${rolledBackComp.year} to v${restored.version}",
                    supportedLanguages = rolledBackComp.supportedLanguages,
                    questionCount = rolledBackComp.questions.size,
                    snapshotCompilation = rolledBackComp
                )
            )

            lastPublicationStatusState.value =
                "Rolled back ${rolledBackComp.month} ${rolledBackComp.year} to v${restored.version}"

            refreshMissingTranslationsAudit()
            syncAllToSampleDataMonthlyState()
            return Result.success(rolledBackComp)
        } else {
            universalCompilationsState.add(0, restored)
            refreshMissingTranslationsAudit()
            syncAllToSampleDataMonthlyState()
            return Result.success(restored)
        }
    }

    fun rollbackToVersion(versionId: String): Result<UniversalMonthlyCompilation> {
        val localResult = applyRollbackLocalState(versionId)
        val rolledBack = localResult.getOrNull() ?: return localResult
        syncCompilationToFirestore(rolledBack)
        syncCompilationToApps(rolledBack, resolveTargetAppIds(rolledBack))
        return localResult
    }

    suspend fun rollbackToVersionAndAwait(versionId: String): Result<UniversalMonthlyCompilation> {
        val localResult = applyRollbackLocalState(versionId)
        val rolledBack = localResult.getOrNull() ?: return localResult
        val centralResult = syncCompilationToFirestoreAndAwait(rolledBack)
        if (centralResult.isFailure) {
            return Result.failure(
                centralResult.exceptionOrNull()
                    ?: Exception("Rollback failed while updating central Current Affairs records.")
            )
        }
        val appsResult = syncCompilationToAppsAndAwait(rolledBack, resolveTargetAppIds(rolledBack))
        if (appsResult.isFailure) {
            return Result.failure(
                appsResult.exceptionOrNull()
                    ?: Exception("Rollback failed while updating per-app Current Affairs distributions.")
            )
        }
        return Result.success(rolledBack)
    }

    // =========================================================================
    // 6. AUTOMATIC MEDIUM DETECTION & QUESTION RESOLUTION (NO LANGUAGE MIXING)
    // =========================================================================

    /**
     * Resolves a UniversalMonthlyCompilation strictly for the given application's assigned Medium.
     *
     * Rules enforced:
     * 1. Detects the app's existing Medium Code (TM -> te-IN, EM -> en-IN, HM -> hi-IN, etc.)
     * 2. Selects ONLY `translations[bcp47Code]` for that Medium
     * 3. Never substitutes another language if a translation is missing
     * 4. Keeps option keys A/B/C/D and `correct_option` identical across all languages
     * 5. Records any missing translation in the Admin Missing Translations Registry
     */
    fun resolveCompilationForApp(
        compilation: UniversalMonthlyCompilation,
        app: AppTenantModel = SampleData.getActiveApp()
    ): MediumResolutionResult {
        val mediumInfo = detectAppMedium(app)
        return resolveCompilationForBcp47(
            compilation = compilation,
            bcp47Code = mediumInfo.bcp47Code,
            appId = app.id,
            appName = app.name
        )
    }

    /**
     * Resolves a UniversalMonthlyCompilation for a specific BCP-47 language code (used by both
     * automatic app Medium detection and Admin Panel Language Preview tabs).
     */
    fun resolveCompilationForBcp47(
        compilation: UniversalMonthlyCompilation,
        bcp47Code: String,
        appId: String = SampleData.currentActiveAppId.value,
        appName: String = SampleData.getActiveApp().name
    ): MediumResolutionResult {
        val mediumInfo = resolveMediumMapping(bcp47Code)
        val canonicalBcp47 = mediumInfo.bcp47Code

        val availableQuestions = mutableListOf<Question>()
        val missingQuestionIds = mutableListOf<String>()

        for (uq in compilation.questions) {
            val translation = uq.translations[canonicalBcp47]
            if (translation != null &&
                translation.question.isNotBlank() &&
                translation.options.size >= 4 &&
                translation.explanation.isNotBlank()
            ) {
                availableQuestions.add(
                    Question(
                        id = "${uq.id}-${mediumInfo.shortLangCode}",
                        appId = appId,
                        subjectId = "subj-current-affairs",
                        unitId = compilation.id,
                        topicId = uq.category,
                        contentLevel = "SUBJECT",
                        subtopic = "${compilation.month} ${compilation.year} • ${uq.category}",
                        questionText = translation.question,
                        options = linkedMapOf(
                            "A" to (translation.options["A"] ?: ""),
                            "B" to (translation.options["B"] ?: ""),
                            "C" to (translation.options["C"] ?: ""),
                            "D" to (translation.options["D"] ?: "")
                        ),
                        correctOption = uq.correctOption,
                        explanation = "${translation.explanation}\n\nSource: ${uq.source.name} (${uq.source.url})",
                        difficulty = uq.difficulty,
                        source = "${uq.source.name} | ${uq.id}",
                        language = "${mediumInfo.languageName} (${mediumInfo.mediumCode} • ${mediumInfo.bcp47Code})",
                        isActive = compilation.isActive
                    )
                )
            } else {
                // STRICT RULE: Do NOT substitute another language!
                missingQuestionIds.add(uq.id)
            }
        }

        val total = compilation.questions.size
        val isFullyAvailable = availableQuestions.size == total && total > 0
        val isCompletelyUnavailable = availableQuestions.isEmpty()
        val isPartiallyAvailable = availableQuestions.isNotEmpty() && missingQuestionIds.isNotEmpty()

        val unavailableMessage = when {
            isCompletelyUnavailable ->
                "${compilation.month} ${compilation.year} Current Affairs is currently unavailable for ${mediumInfo.mediumName} (${mediumInfo.mediumCode} • ${mediumInfo.bcp47Code}). Content will appear automatically once the ${mediumInfo.languageName} translation is published by the Administrator."
            isPartiallyAvailable ->
                "${missingQuestionIds.size} of $total question(s) (${missingQuestionIds.joinToString(", ")}) are awaiting ${mediumInfo.mediumName} (${mediumInfo.mediumCode} • ${mediumInfo.bcp47Code}) translation and have been withheld to prevent mixed-language display."
            else -> null
        }

        return MediumResolutionResult(
            appId = appId,
            appName = appName,
            mediumInfo = mediumInfo,
            monthId = compilation.id,
            monthTitle = compilation.title,
            totalQuestionsInMonth = total,
            availableQuestionsForMedium = availableQuestions,
            missingQuestionIdsForMedium = missingQuestionIds,
            isFullyAvailable = isFullyAvailable,
            isPartiallyAvailable = isPartiallyAvailable,
            isCompletelyUnavailable = isCompletelyUnavailable,
            unavailableReasonMessage = unavailableMessage
        )
    }

    /**
     * Converts a UniversalMonthlyCompilation into a MonthlyCurrentAffairsModel localized strictly
     * for the target app's assigned Medium.
     */
    fun toMonthlyCurrentAffairsModelForApp(
        compilation: UniversalMonthlyCompilation,
        app: AppTenantModel = SampleData.getActiveApp()
    ): MonthlyCurrentAffairsModel {
        val resolution = resolveCompilationForApp(compilation, app)
        val localizedQuestions = if (resolution.isFullyAvailable) {
            resolution.availableQuestionsForMedium
        } else {
            emptyList()
        }
        val caSets = localizedQuestions.chunked(10).mapIndexed { idx, chunk ->
            val startQ = idx * 10 + 1
            val endQ = startQ + chunk.size - 1
            MonthlyMcqSetModel(
                id = "ca-set-${compilation.month}-${compilation.year}-${idx + 1}",
                title = "Set ${idx + 1} (Q$startQ – Q$endQ) • ${resolution.mediumInfo.mediumCode}",
                month = compilation.month,
                year = compilation.year.toString(),
                questions = chunk
            )
        }

        return MonthlyCurrentAffairsModel(
            id = compilation.id,
            appId = app.id,
            mappedAppIds = compilation.mappedAppIds,
            month = compilation.month,
            year = compilation.year.toString(),
            title = compilation.title,
            sets = caSets,
            publishedDate = compilation.publishedDate,
            isActive = compilation.isActive,
            startDate = compilation.startDate,
            startTime = compilation.startTime,
            endDate = compilation.endDate,
            endTime = compilation.endTime,
            cardImageUrl = compilation.cardImageUrl,
            pdfUrl = compilation.pdfUrl,
            pdfStoragePath = compilation.pdfStoragePath,
            tenantId = compilation.tenantId
        )
    }

    /**
     * Synchronizes UniversalCompilations into `SampleData.monthlyCurrentAffairsState`
     * for the currently active app so all existing screens (HomeScreen, CurrentAffairsScreen,
     * MockTestGeneratorScreen) immediately reflect the active app's Medium.
     */
    fun syncAllToSampleDataMonthlyState() {
        try {
            val activeApp = SampleData.getActiveApp()
            val resolvedList = universalCompilationsState.map { comp ->
                toMonthlyCurrentAffairsModelForApp(comp, activeApp)
            }
            val replacedMonths = resolvedList.map { "${it.month.lowercase()}-${it.year}" }.toSet()
            val otherMonths = SampleData.monthlyCurrentAffairsState.filterNot {
                replacedMonths.contains("${it.month.lowercase()}-${it.year}")
            }
            SampleData.monthlyCurrentAffairsState.clear()
            SampleData.monthlyCurrentAffairsState.addAll(otherMonths + resolvedList)
        } catch (e: Exception) {
            Log.w(TAG, "syncAllToSampleDataMonthlyState deferred: ${e.message}")
        }
    }

    // =========================================================================
    // 7. MISSING TRANSLATION AUDIT ACROSS ALL REGISTERED APPS & MEDIUMS
    // =========================================================================

    fun refreshMissingTranslationsAudit() {
        missingTranslationsState.clear()
        val apps = try {
            SampleData.appsListState.toList()
        } catch (_: Exception) {
            emptyList()
        }

        // Group registered apps by their canonical BCP-47 medium code
        val appsByBcp47 = apps.groupBy { detectAppMedium(it).bcp47Code }

        // Always audit the core mediums (TM -> te-IN, EM -> en-IN, HM -> hi-IN) + any other active mediums in compilation
        val auditedBcp47Codes = (listOf("te-IN", "en-IN", "hi-IN") + appsByBcp47.keys).distinct()

        for (comp in universalCompilationsState) {
            for (bcp47 in auditedBcp47Codes) {
                val mediumInfo = resolveMediumMapping(bcp47)
                val affectedApps = appsByBcp47[bcp47].orEmpty()
                val missingQIds = comp.questions.filter { !it.translations.containsKey(bcp47) }.map { it.id }

                if (missingQIds.size == comp.questions.size && comp.questions.isNotEmpty()) {
                    // Only flag full-month missing translations for primary mediums (te-IN, en-IN, hi-IN)
                    // or if explicitly declared in supportedLanguages
                    if (bcp47 in listOf("te-IN", "en-IN", "hi-IN") || bcp47 in comp.supportedLanguages) {
                        missingTranslationsState.add(
                            MissingTranslationRecord(
                                id = "missing-${comp.id}-$bcp47-ALL",
                                monthCompilationId = comp.id,
                                month = comp.month,
                                year = comp.year,
                                questionId = "ALL (${comp.questions.size} MCQs)",
                                missingBcp47Code = bcp47,
                                mediumCode = mediumInfo.mediumCode,
                                languageName = mediumInfo.languageName,
                                affectedAppCount = affectedApps.size.coerceAtLeast(1),
                                sampleAffectedApps = affectedApps.take(3).map { it.shortName.ifBlank { it.name } }
                                    .ifEmpty { listOf("${mediumInfo.mediumName} Apps") }
                            )
                        )
                    }
                } else if (missingQIds.isNotEmpty()) {
                    for (qId in missingQIds) {
                        missingTranslationsState.add(
                            MissingTranslationRecord(
                                id = "missing-${comp.id}-$qId-$bcp47",
                                monthCompilationId = comp.id,
                                month = comp.month,
                                year = comp.year,
                                questionId = qId,
                                missingBcp47Code = bcp47,
                                mediumCode = mediumInfo.mediumCode,
                                languageName = mediumInfo.languageName,
                                affectedAppCount = affectedApps.size.coerceAtLeast(1),
                                sampleAffectedApps = affectedApps.take(3).map { it.shortName.ifBlank { it.name } }
                                    .ifEmpty { listOf("${mediumInfo.mediumName} Apps") }
                            )
                        )
                    }
                }
            }
        }
    }

    // =========================================================================
    // 8. CENTRALIZED CLOUD FIRESTORE SYNCHRONIZATION
    // =========================================================================

    /**
     * Synchronizes the Universal Monthly Current Affairs compilation to the 5 central Firestore tables:
     * - current_affairs_months
     * - current_affairs_questions
     * - current_affairs_translations
     * - current_affairs_app_assignments
     * - current_affairs_versions
     */
    private fun buildCentralFirestoreOps(
        compilation: UniversalMonthlyCompilation
    ): List<Pair<DocumentReference, Map<String, Any?>>> {
        val db = FirebaseSyncManager.firestore
        val ops = mutableListOf<Pair<DocumentReference, Map<String, Any?>>>()

        // 1. current_affairs_months
        val monthDoc = hashMapOf<String, Any?>(
            "id" to compilation.id,
            "schema_version" to compilation.schemaVersion,
            "document_type" to compilation.documentType,
            "month" to compilation.month,
            "year" to compilation.year,
            "title" to compilation.title,
            "question_count" to compilation.questions.size,
            "supported_languages" to compilation.supportedLanguages,
            "mapped_app_ids" to compilation.mappedAppIds,
            "version" to compilation.version,
            "published_date" to compilation.publishedDate,
            "last_updated" to compilation.lastUpdatedTimestamp,
            "status" to compilation.publicationStatus,
            "is_active" to compilation.isActive,
            "pdf_url" to compilation.pdfUrl,
            "pdf_storage_path" to compilation.pdfStoragePath,
            "tenant_id" to compilation.tenantId
        )
        ops += db.collection("current_affairs_months").document(compilation.id) to monthDoc

        // 2. current_affairs_app_assignments
        val assignmentDoc = hashMapOf<String, Any?>(
            "month_id" to compilation.id,
            "mapped_app_ids" to compilation.mappedAppIds,
            "medium_mappings" to MEDIUM_REGISTRY.associate { it.mediumCode to it.bcp47Code },
            "updated_at" to compilation.lastUpdatedTimestamp
        )
        ops += db.collection("current_affairs_app_assignments").document(compilation.id) to assignmentDoc

        // 3. current_affairs_questions & 4. current_affairs_translations
        for (q in compilation.questions) {
            val qDocId = "${compilation.id}_${q.id}"
            val qDoc = hashMapOf<String, Any?>(
                "id" to q.id,
                "month_id" to compilation.id,
                "month" to compilation.month,
                "year" to compilation.year,
                "category" to q.category,
                "difficulty" to q.difficulty,
                "correct_option" to q.correctOption,
                "exam_tags" to q.examTags,
                "source_name" to q.source.name,
                "source_url" to q.source.url,
                "available_languages" to q.translations.keys.toList()
            )
            ops += db.collection("current_affairs_questions").document(qDocId) to qDoc

            for ((bcp47, trans) in q.translations) {
                val transDocId = "${qDocId}_$bcp47"
                val transDoc = hashMapOf<String, Any?>(
                    "question_id" to q.id,
                    "month_id" to compilation.id,
                    "language_code" to bcp47,
                    "question" to trans.question,
                    "options" to trans.options,
                    "correct_option" to q.correctOption,
                    "explanation" to trans.explanation
                )
                ops += db.collection("current_affairs_translations").document(transDocId) to transDoc
            }
        }

        // 5. current_affairs_versions
        val latestSnap = versionHistoryState.firstOrNull { it.monthCompilationId == compilation.id }
        if (latestSnap != null) {
            val vDoc = hashMapOf<String, Any?>(
                "version_id" to latestSnap.versionId,
                "month_id" to latestSnap.monthCompilationId,
                "month" to latestSnap.month,
                "year" to latestSnap.year,
                "version_number" to latestSnap.versionNumber,
                "action_type" to latestSnap.actionType,
                "summary" to latestSnap.summary,
                "supported_languages" to latestSnap.supportedLanguages,
                "question_count" to latestSnap.questionCount,
                "created_at" to latestSnap.createdAt,
                "raw_json" to compilation.rawJsonSnapshot
            )
            ops += db.collection("current_affairs_versions").document(latestSnap.versionId) to vDoc
        }

        return ops
    }

    suspend fun syncCompilationToFirestoreAndAwait(compilation: UniversalMonthlyCompilation): Result<Unit> {
        if (!FirebaseSyncManager.isCurrentSessionSingleAdmin()) {
            return Result.success(Unit)
        }
        return try {
            val db = FirebaseSyncManager.firestore
            val ops = buildCentralFirestoreOps(compilation)
            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, doc) -> batch.set(ref, doc) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Cloud Firestore central CA sync failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun syncCompilationToFirestore(compilation: UniversalMonthlyCompilation) {
        if (!FirebaseSyncManager.isCurrentSessionSingleAdmin()) return
        FirebaseSyncManager.masterSyncScope.launch {
            syncCompilationToFirestoreAndAwait(compilation)
        }
    }

    // =========================================================================
    // 9. JSON SERIALIZATION & SAMPLE UNIVERSAL MULTILINGUAL JSON GENERATOR
    // =========================================================================

    fun serializeCompilationToJson(compilation: UniversalMonthlyCompilation): String {
        val root = JSONObject()
        root.put("schema_version", compilation.schemaVersion)
        root.put("document_type", compilation.documentType)

        val meta = JSONObject()
        meta.put("month", compilation.month)
        meta.put("year", compilation.year)
        meta.put("question_count", compilation.questions.size)
        meta.put("supported_languages", JSONArray(compilation.supportedLanguages))
        root.put("metadata", meta)
        if (compilation.pdfUrl.isNotBlank()) {
            root.put("pdf_url", compilation.pdfUrl)
            root.put("pdf_storage_path", compilation.pdfStoragePath)
            root.put("tenant_id", compilation.tenantId)
        }

        val qArr = JSONArray()
        for (q in compilation.questions) {
            val qObj = JSONObject()
            qObj.put("id", q.id)
            qObj.put("category", q.category)
            qObj.put("difficulty", q.difficulty)
            qObj.put("correct_option", q.correctOption)
            qObj.put("exam_tags", JSONArray(q.examTags))

            val transRoot = JSONObject()
            for ((lang, t) in q.translations) {
                val tObj = JSONObject()
                tObj.put("question", t.question)
                val optsObj = JSONObject()
                optsObj.put("A", t.options["A"] ?: "")
                optsObj.put("B", t.options["B"] ?: "")
                optsObj.put("C", t.options["C"] ?: "")
                optsObj.put("D", t.options["D"] ?: "")
                tObj.put("options", optsObj)
                tObj.put("explanation", t.explanation)
                transRoot.put(lang, tObj)
            }
            qObj.put("translations", transRoot)

            val srcObj = JSONObject()
            srcObj.put("name", q.source.name)
            srcObj.put("url", q.source.url)
            qObj.put("source", srcObj)

            qArr.put(qObj)
        }
        root.put("questions", qArr)
        return root.toString(2)
    }

    fun getSampleUniversalMultilingualJson(month: String = "October", year: Int = 2026): String {
        if (month.equals("October", ignoreCase = true) && year == 2026) {
            return getUploadedOct2026RepairedSampleJson()
        }
        val comp = universalCompilationsState.find {
            it.month.equals(month, ignoreCase = true) && it.year == year
        } ?: universalCompilationsState.firstOrNull()
        if (comp != null) {
            return serializeCompilationToJson(comp)
        }
        return getUploadedOct2026RepairedSampleJson()
    }

    /**
     * Returns the exact uploaded October 2026 Universal Monthly Current Affairs SAMPLE JSON
     * (12 sections, 8 questions OCT26-S001..OCT26-S008) in its RAW form (including the Q8
     * te-IN / hi-IN swap & object corruption) so administrators can test validation blocking.
     */
    fun getUploadedOct2026RawSampleJson(): String = buildUploadedOct2026SampleJson(repaired = false)

    /**
     * Returns the October 2026 Universal Monthly Current Affairs SAMPLE JSON (12 sections,
     * 8 questions OCT26-S001..OCT26-S008) with OCT26-S008's Telugu/Hindi translations and
     * PIB URLs repaired so all 8 questions validate and publish cleanly across TM, EM, and HM apps.
     */
    fun getUploadedOct2026RepairedSampleJson(): String = buildUploadedOct2026SampleJson(repaired = true)

    private fun buildUploadedOct2026SampleJson(repaired: Boolean): String {
        val url123 = if (repaired) {
            "https://www.pib.gov.in/PressReleaseDetailm.aspx?PRID=2318899&lang=1&reg=3"
        } else {
            "https://www.pib.gov.in/PressReleseDetailm.aspx?PRID=2318899&lang=1&reg=3"
        }
        val url8 = if (repaired) {
            "https://www.pib.gov.in/PressReleaseDetailm.aspx?PRID=2328434&lang=1&reg=3"
        } else {
            "https://www.pib.gov.in/PressReleseDetailm.aspx?PRID=2328434&lang=1&reg=3"
        }

        val q8TranslationsBlock = if (repaired) {
            """
            "en-IN": {
              "question": "According to the Press Information Bureau, Cyclonic Storm ARNAB formed over which water body on 26 October 2026?",
              "options": {
                "A": "Arabian Sea",
                "B": "Bay of Bengal",
                "C": "Andaman Sea",
                "D": "South China Sea"
              },
              "explanation": "The PIB release dated 26 October 2026 stated that the deep depression intensified into Cyclonic Storm ARNAB over the east-central and adjoining west-central Bay of Bengal."
            },
            "te-IN": {
              "question": "ప్రెస్ ఇన్ఫర్మేషన్ బ్యూరో ప్రకారం 2026 అక్టోబర్ 26న ARNAB తుఫాను ఏ సముద్ర ప్రాంతంలో ఏర్పడింది?",
              "options": {
                "A": "అరేబియా సముద్రం",
                "B": "బంగాళాఖాతం",
                "C": "అండమాన్ సముద్రం",
                "D": "దక్షిణ చైనా సముద్రం"
              },
              "explanation": "2026 అక్టోబర్ 26 PIB ప్రకటన ప్రకారం తూర్పు-మధ్య మరియు దానికి ఆనుకుని ఉన్న పశ్చిమ-మధ్య బంగాళాఖాతంలో ఏర్పడిన తీవ్ర వాయుగుండం ARNAB తుఫానుగా బలపడింది."
            },
            "hi-IN": {
              "question": "प्रेस सूचना ब्यूरो के अनुसार 26 अक्टूबर 2026 को चक्रवाती तूफान ARNAB किस समुद्री क्षेत्र में बना?",
              "options": {
                "A": "अरब सागर",
                "B": "बंगाल की खाड़ी",
                "C": "अंडमान सागर",
                "D": "दक्षिण चीन सागर"
              },
              "explanation": "26 अक्टूबर 2026 की PIB विज्ञप्ति के अनुसार पूर्व-मध्य और उससे सटे पश्चिम-मध्य बंगाल की खाड़ी में बना गहरा अवदाब चक्रवाती तूफान ARNAB में तीव्र हुआ।"
            }
            """.trimIndent()
        } else {
            """
            "en-IN": {
              "question": "According to the Press Information Bureau, Cyclonic Storm ARNAB formed over which water body on 26 October 2026?",
              "options": {
                "A": "Arabian Sea",
                "B": "Bay of Bengal",
                "C": "Andaman Sea",
                "D": "South China Sea"
              },
              "explanation": "The PIB release dated 26 October 2026 stated that the deep depression intensified into Cyclonic Storm ARNAB over the east-central and adjoining west-central Bay of Bengal."
            },
            "te-IN": {
              "question": "प्रेस सूचना ब्यूरो के अनुसार 26 अक्टूबर 2026 को चक्रवाती तूफान ARNAB किस समुद्री क्षेत्र में बना?",
              "options": {
                "A": "Arabian Sea",
                "B": "Bay of Bengal",
                "C": "Andaman Sea",
                "D": "South China Sea"
              },
              "explanation": "2026 అక్టోబర్ 26 PIB ప్రకటన ప్రకారం తూర్పు-మధ్య మరియు దానికి ఆనుకుని ఉన్న పశ్చిమ-మధ్య బంగాళాఖాతంలో ఏర్పడిన తీవ్ర వాయుగుండం ARNAB తుఫానుగా బలపడింది."
            },
            "hi-IN": {
              "question": {
                "A": "అరేబియా సముద్రం",
                "B": "బంగాళాఖాతం",
                "C": "అండమాన్ సముద్రం",
                "D": "దక్షిణ చైనా సముద్రం"
              },
              "options": {
                "A": "अरब सागर",
                "B": "बंगाल की खाड़ी",
                "C": "अंडमान सागर",
                "D": "दक्षिण चीन सागर"
              },
              "explanation": "26 अक्टूबर 2026 की PIB विज्ञप्ति के अनुसार पूर्व-मध्य और उससे सटे पश्चिम-मध्य बंगाल की खाड़ी में बना गहरा अवदाब चक्रवाती तूफान ARNAB में तीव्र हुआ।"
            }
            """.trimIndent()
        }

        return """
{
  "schema_version": "2.0",
  "document_type": "universal_monthly_current_affairs",
  "metadata": {
    "title": "October 2026 Universal Current Affairs – Sample Upload",
    "month": "October",
    "year": 2026,
    "coverage_start": "2026-10-01",
    "coverage_end": "2026-10-31",
    "content_status": "${if (repaired) "VALIDATED_READY" else "SAMPLE_DRAFT"}",
    "publish_recommendation": "Review translations and verify every source before production publishing.",
    "default_language": "en-IN",
    "supported_languages": [
      "en-IN",
      "te-IN",
      "hi-IN"
    ],
    "language_extensible": true,
    "question_count": 8,
    "section_count": 12,
    "exam_tags": [
      "APPSC Group 2",
      "UPSC",
      "SSC",
      "State PSC",
      "General Competitive Exams"
    ],
    "medium_mapping": {
      "TM": "te-IN",
      "EM": "en-IN",
      "HM": "hi-IN"
    }
  },
  "sections": [
    {
      "section_id": "national_affairs",
      "section_name": "National Affairs",
      "questions": []
    },
    {
      "section_id": "andhra_pradesh_affairs",
      "section_name": "Andhra Pradesh Current Affairs",
      "questions": [
        {
          "id": "OCT26-S001",
          "date": "2026-10-04",
          "category": "Andhra Pradesh Current Affairs",
          "difficulty": "Easy",
          "exam_tags": ["APPSC Group 2", "UPSC", "SSC", "State PSC", "General Competitive Exams"],
          "correct_option": "A",
          "translations": {
            "en-IN": {
              "question": "At which village in Andhra Pradesh was the foundation laid for the pilot housing project using 3D concrete-printing technology?",
              "options": { "A": "Burripalem", "B": "Amaravati", "C": "Madanapalle", "D": "Namburu" },
              "explanation": "The foundation stone was laid at Burripalem village in Guntur district on 4 October 2026."
            },
            "te-IN": {
              "question": "3D కాంక్రీట్ ప్రింటింగ్ సాంకేతికతతో పైలట్ గృహ నిర్మాణ ప్రాజెక్టుకు ఆంధ్రప్రదేశ్‌లోని ఏ గ్రామంలో శంకుస్థాపన చేశారు?",
              "options": { "A": "బుర్రిపాలెం", "B": "అమరావతి", "C": "మదనపల్లె", "D": "నంబూరు" },
              "explanation": "2026 అక్టోబర్ 4న గుంటూరు జిల్లాలోని బుర్రిపాలెం గ్రామంలో ఈ ప్రాజెక్టుకు శంకుస్థాపన చేశారు."
            },
            "hi-IN": {
              "question": "आंध्र प्रदेश में 3D कंक्रीट-प्रिंटिंग तकनीक वाली पायलट आवास परियोजना की आधारशिला किस गांव में रखी गई?",
              "options": { "A": "बुर्रिपालेम", "B": "अमरावती", "C": "मदनपल्ले", "D": "नंबूरु" },
              "explanation": "4 अक्टूबर 2026 को गुंटूर जिले के बुर्रिपालेम गांव में इस परियोजना की आधारशिला रखी गई।"
            }
          },
          "source": {
            "name": "Press Information Bureau – 3D Concrete-Printed Housing Project",
            "url": "$url123",
            "verification_status": "official_source_linked"
          }
        },
        {
          "id": "OCT26-S002",
          "date": "2026-10-04",
          "category": "Andhra Pradesh Current Affairs",
          "difficulty": "Easy",
          "exam_tags": ["APPSC Group 2", "UPSC", "SSC", "State PSC", "General Competitive Exams"],
          "correct_option": "C",
          "translations": {
            "en-IN": {
              "question": "How many houses were included in the pilot 3D concrete-printing housing project in Andhra Pradesh?",
              "options": { "A": "77", "B": "117", "C": "177", "D": "300" },
              "explanation": "The pilot project comprises 177 houses at a cost of ₹14 crore, according to the Ministry of Rural Development's PIB release."
            },
            "te-IN": {
              "question": "ఆంధ్రప్రదేశ్‌లోని 3D కాంక్రీట్ ప్రింటింగ్ పైలట్ గృహ ప్రాజెక్టులో ఎన్ని ఇళ్లు ఉన్నాయి?",
              "options": { "A": "77", "B": "117", "C": "177", "D": "300" },
              "explanation": "గ్రామీణాభివృద్ధి మంత్రిత్వ శాఖ PIB ప్రకటన ప్రకారం ఈ పైలట్ ప్రాజెక్టులో ₹14 కోట్ల వ్యయంతో 177 ఇళ్లు నిర్మించనున్నారు."
            },
            "hi-IN": {
              "question": "इस 3D कंक्रीट-प्रिंटिंग पायलट आवास परियोजना में कितने घर शामिल थे?",
              "options": { "A": "77", "B": "117", "C": "177", "D": "300" },
              "explanation": "ग्रामीण विकास मंत्रालय की PIB विज्ञप्ति के अनुसार इस पायलट परियोजना में ₹14 करोड़ की लागत से 177 घर बनाए जाने हैं।"
            }
          },
          "source": {
            "name": "Press Information Bureau – 3D Concrete-Printed Housing Project",
            "url": "$url123",
            "verification_status": "official_source_linked"
          }
        }
      ]
    },
    {
      "section_id": "international_affairs",
      "section_name": "International Affairs",
      "questions": []
    },
    {
      "section_id": "economy_banking",
      "section_name": "Economy & Banking",
      "questions": []
    },
    {
      "section_id": "science_technology",
      "section_name": "Science & Technology",
      "questions": [
        {
          "id": "OCT26-S007",
          "date": "2026-10-30",
          "category": "Science & Technology",
          "difficulty": "Easy",
          "exam_tags": ["APPSC Group 2", "UPSC", "SSC", "State PSC", "General Competitive Exams"],
          "correct_option": "C",
          "translations": {
            "en-IN": {
              "question": "Which satellite was launched by ISRO on the GSLV-F18 mission on 30 October 2026?",
              "options": { "A": "NVS-01", "B": "NVS-02", "C": "NVS-03", "D": "GSAT-7C" },
              "explanation": "ISRO's GSLV-F18 mission placed NVS-03, the third satellite in the second-generation NVS series, into Geosynchronous Transfer Orbit."
            },
            "te-IN": {
              "question": "2026 అక్టోబర్ 30న GSLV-F18 ప్రయోగం ద్వారా ISRO ఏ ఉపగ్రహాన్ని ప్రయోగించింది?",
              "options": { "A": "NVS-01", "B": "NVS-02", "C": "NVS-03", "D": "GSAT-7C" },
              "explanation": "ISRO GSLV-F18 ప్రయోగం ద్వారా రెండో తరం NVS శ్రేణిలో మూడవ ఉపగ్రహమైన NVS-03ను జియోసింక్రోనస్ ట్రాన్స్‌ఫర్ ఆర్బిట్‌లో ప్రవేశపెట్టింది."
            },
            "hi-IN": {
              "question": "30 अक्टूबर 2026 को GSLV-F18 मिशन के माध्यम से ISRO ने कौन-सा उपग्रह प्रक्षेपित किया?",
              "options": { "A": "NVS-01", "B": "NVS-02", "C": "NVS-03", "D": "GSAT-7C" },
              "explanation": "ISRO के GSLV-F18 मिशन ने दूसरी पीढ़ी की NVS श्रृंखला के तीसरे उपग्रह NVS-03 को जियोसिंक्रोनस ट्रांसफर ऑर्बिट में स्थापित किया।"
            }
          },
          "source": {
            "name": "Press Information Bureau – GSLV-F18/NVS-03 Mission",
            "url": "https://www.pib.gov.in/FactsheetDetails.aspx?ModuleId=16&NoteId=151153&id=151153&lang=1&reg=3",
            "verification_status": "official_source_linked"
          }
        }
      ]
    },
    {
      "section_id": "awards_honours",
      "section_name": "Awards & Honours",
      "questions": []
    },
    {
      "section_id": "sports",
      "section_name": "Sports",
      "questions": []
    },
    {
      "section_id": "appointments_persons_news",
      "section_name": "Appointments & Persons in News",
      "questions": []
    },
    {
      "section_id": "important_days",
      "section_name": "Important Days",
      "questions": []
    },
    {
      "section_id": "government_schemes",
      "section_name": "Government Schemes",
      "questions": [
        {
          "id": "OCT26-S003",
          "date": "2026-10-04",
          "category": "Government Schemes",
          "difficulty": "Easy",
          "exam_tags": ["APPSC Group 2", "UPSC", "SSC", "State PSC", "General Competitive Exams"],
          "correct_option": "B",
          "translations": {
            "en-IN": {
              "question": "Under which scheme were three lakh houses sanctioned for Andhra Pradesh in October 2026?",
              "options": { "A": "PMAY-Urban 2.0", "B": "PMAY-Gramin 2.0", "C": "PM-KISAN", "D": "PMGSY" },
              "explanation": "The first instalment for three lakh houses worth ₹3,600 crore was handed over to Andhra Pradesh under Pradhan Mantri Awas Yojana-Gramin 2.0."
            },
            "te-IN": {
              "question": "2026 అక్టోబర్‌లో ఆంధ్రప్రదేశ్‌కు మంజూరైన మూడు లక్షల ఇళ్లు ఏ పథకం కింద ఉన్నాయి?",
              "options": { "A": "PMAY-Urban 2.0", "B": "PMAY-Gramin 2.0", "C": "PM-KISAN", "D": "PMGSY" },
              "explanation": "ప్రధానమంత్రి ఆవాస్ యోజన–గ్రామీణ్ 2.0 కింద ₹3,600 కోట్ల విలువైన మూడు లక్షల ఇళ్లకు సంబంధించిన తొలి విడతను ఆంధ్రప్రదేశ్‌కు అందించారు."
            },
            "hi-IN": {
              "question": "अक्टूबर 2026 में आंध्र प्रदेश के लिए स्वीकृत तीन लाख घर किस योजना के अंतर्गत थे?",
              "options": { "A": "PMAY-Urban 2.0", "B": "PMAY-Gramin 2.0", "C": "PM-KISAN", "D": "PMGSY" },
              "explanation": "प्रधानमंत्री आवास योजना–ग्रामीण 2.0 के तहत ₹3,600 करोड़ मूल्य के तीन लाख घरों की पहली किस्त आंध्र प्रदेश को सौंपी गई।"
            }
          },
          "source": {
            "name": "Press Information Bureau – PMAY-Gramin 2.0 in Andhra Pradesh",
            "url": "$url123",
            "verification_status": "official_source_linked"
          }
        },
        {
          "id": "OCT26-S004",
          "date": "2026-10-14",
          "category": "Government Schemes",
          "difficulty": "Easy",
          "exam_tags": ["APPSC Group 2", "UPSC", "SSC", "State PSC", "General Competitive Exams"],
          "correct_option": "A",
          "translations": {
            "en-IN": {
              "question": "What was the new name given to the National Social Assistance Programme (NSAP) after the Union Cabinet's October 2026 decision?",
              "options": {
                "A": "Pradhan Mantri Samajik Sahayata Yojana",
                "B": "Pradhan Mantri Jan Dhan Yojana",
                "C": "Pradhan Mantri Suraksha Bima Yojana",
                "D": "Deendayal Antyodaya Yojana"
              },
              "explanation": "The Union Cabinet approved renaming the National Social Assistance Programme as Pradhan Mantri Samajik Sahayata Yojana."
            },
            "te-IN": {
              "question": "2026 అక్టోబర్‌లో కేంద్ర మంత్రివర్గ నిర్ణయం తర్వాత జాతీయ సామాజిక సహాయ కార్యక్రమానికి పెట్టిన కొత్త పేరు ఏమిటి?",
              "options": {
                "A": "ప్రధానమంత్రి సామాజిక సహాయత యోజన",
                "B": "ప్రధానమంత్రి జనధన్ యోజన",
                "C": "ప్రధానమంత్రి సురక్ష బీమా యోజన",
                "D": "దీన్‌దయాళ్ అంత్యోదయ యోజన"
              },
              "explanation": "జాతీయ సామాజిక సహాయ కార్యక్రమాన్ని ప్రధానమంత్రి సామాజిక సహాయత యోజనగా పేరు మార్చేందుకు కేంద్ర మంత్రివర్గం ఆమోదం తెలిపింది."
            },
            "hi-IN": {
              "question": "अक्टूबर 2026 के केंद्रीय मंत्रिमंडल के निर्णय के बाद राष्ट्रीय सामाजिक सहायता कार्यक्रम का नया नाम क्या रखा गया?",
              "options": {
                "A": "प्रधानमंत्री सामाजिक सहायता योजना",
                "B": "प्रधानमंत्री जन धन योजना",
                "C": "प्रधानमंत्री सुरक्षा बीमा योजना",
                "D": "दीनदयाल अंत्योदय योजना"
              },
              "explanation": "केंद्रीय मंत्रिमंडल ने राष्ट्रीय सामाजिक सहायता कार्यक्रम का नाम बदलकर प्रधानमंत्री सामाजिक सहायता योजना करने की मंजूरी दी।"
            }
          },
          "source": {
            "name": "Press Information Bureau – Pradhan Mantri Samajik Sahayata Yojana",
            "url": "https://www.pib.gov.in/PressNoteDetails.aspx?ModuleId=3&NoteId=160529&lang=2&reg=48",
            "verification_status": "official_source_linked"
          }
        },
        {
          "id": "OCT26-S005",
          "date": "2026-10-14",
          "category": "Government Schemes",
          "difficulty": "Easy",
          "exam_tags": ["APPSC Group 2", "UPSC", "SSC", "State PSC", "General Competitive Exams"],
          "correct_option": "B",
          "translations": {
            "en-IN": {
              "question": "For which period was the National Social Assistance Programme approved for continuation?",
              "options": {
                "A": "2025–26 to 2027–28",
                "B": "2026–27 to 2030–31",
                "C": "2027–28 to 2031–32",
                "D": "2026–27 to 2028–29"
              },
              "explanation": "The Cabinet approved continuation for five years, from 2026–27 to 2030–31, with an outlay of ₹53,428 crore."
            },
            "te-IN": {
              "question": "జాతీయ సామాజిక సహాయ కార్యక్రమాన్ని ఏ కాలానికి కొనసాగించేందుకు ఆమోదించారు?",
              "options": {
                "A": "2025–26 నుంచి 2027–28 వరకు",
                "B": "2026–27 నుంచి 2030–31 వరకు",
                "C": "2027–28 నుంచి 2031–32 వరకు",
                "D": "2026–27 నుంచి 2028–29 వరకు"
              },
              "explanation": "₹53,428 కోట్ల వ్యయంతో 2026–27 నుంచి 2030–31 వరకు ఐదు సంవత్సరాల పాటు కొనసాగించేందుకు కేంద్ర మంత్రివర్గం ఆమోదించింది."
            },
            "hi-IN": {
              "question": "किस अवधि के लिए राष्ट्रीय सामाजिक सहायता कार्यक्रम को जारी रखने की मंजूरी दी गई?",
              "options": {
                "A": "2025–26 से 2027–28",
                "B": "2026–27 से 2030–31",
                "C": "2027–28 से 2031–32",
                "D": "2026–27 से 2028–29"
              },
              "explanation": "मंत्रिमंडल ने ₹53,428 करोड़ के परिव्यय के साथ 2026–27 से 2030–31 तक पांच वर्षों के लिए इसे जारी रखने की मंजूरी दी।"
            }
          },
          "source": {
            "name": "Press Information Bureau – Pradhan Mantri Samajik Sahayata Yojana",
            "url": "https://www.pib.gov.in/PressNoteDetails.aspx?ModuleId=3&NoteId=160529&lang=2&reg=48",
            "verification_status": "official_source_linked"
          }
        }
      ]
    },
    {
      "section_id": "reports_rankings",
      "section_name": "Reports & Rankings",
      "questions": []
    },
    {
      "section_id": "other_current_affairs",
      "section_name": "Agriculture, Disaster Management & Other Affairs",
      "questions": [
        {
          "id": "OCT26-S006",
          "date": "2026-10-30",
          "category": "Agriculture & Farmers Welfare",
          "difficulty": "Easy",
          "exam_tags": ["APPSC Group 2", "UPSC", "SSC", "State PSC", "General Competitive Exams"],
          "correct_option": "C",
          "translations": {
            "en-IN": {
              "question": "How many farmers received assistance through the 24th instalment of PM-KISAN released on 30 October 2026?",
              "options": { "A": "5.34 crore", "B": "7.50 crore", "C": "9.34 crore", "D": "12.34 crore" },
              "explanation": "The PIB factsheet states that more than 9.34 crore eligible farmers received the 24th instalment."
            },
            "te-IN": {
              "question": "2026 అక్టోబర్ 30న విడుదలైన PM-KISAN 24వ విడత ద్వారా ఎంతమంది రైతులు లబ్ధి పొందారు?",
              "options": { "A": "5.34 కోట్లు", "B": "7.50 కోట్లు", "C": "9.34 కోట్లు", "D": "12.34 కోట్లు" },
              "explanation": "PIB ఫ్యాక్ట్‌షీట్ ప్రకారం 9.34 కోట్లకు పైగా అర్హులైన రైతులు 24వ విడతను అందుకున్నారు."
            },
            "hi-IN": {
              "question": "कितने किसानों को 30 अक्टूबर 2026 को जारी PM-KISAN की 24वीं किस्त का लाभ मिला?",
              "options": { "A": "5.34 करोड़", "B": "7.50 करोड़", "C": "9.34 करोड़", "D": "12.34 करोड़" },
              "explanation": "PIB फैक्टशीट के अनुसार 9.34 करोड़ से अधिक पात्र किसानों को 24वीं किस्त मिली।"
            }
          },
          "source": {
            "name": "Press Information Bureau – 24th Instalment of PM-KISAN",
            "url": "https://www.pib.gov.in/PressNoteDetails.aspx?ModuleId=3&NoteId=160645&lang=2&reg=48",
            "verification_status": "official_source_linked"
          }
        },
        {
          "id": "OCT26-S008",
          "date": "2026-10-26",
          "category": "Disaster Management",
          "difficulty": "Easy",
          "exam_tags": ["APPSC Group 2", "UPSC", "SSC", "State PSC", "General Competitive Exams"],
          "correct_option": "B",
          "translations": {
            $q8TranslationsBlock
          },
          "source": {
            "name": "Press Information Bureau – Cyclone ARNAB Preparedness Review",
            "url": "$url8",
            "verification_status": "official_source_linked"
          }
        }
      ]
    }
  ]
}
        """.trimIndent()
    }

    // =========================================================================
    // 10. INITIAL MULTILINGUAL SEED DATA (OCTOBER 2026 SAMPLE + SEPTEMBER 2026)
    // =========================================================================

    private fun seedInitialUniversalCompilations() {
        if (universalCompilationsState.isNotEmpty()) return

        // Force import October 2026 JSON (full 25 questions)
        val octJsonString = """
            {
              "metadata": {
                "title": "October 2026 Monthly Current Affairs",
                "month": "2026-10",
                "total_questions": 25,
                "category_count": 12,
                "primary_language": "en-IN",
                "display_mode": "single_continuous_category_wise_serial_order",
                "set_wise_display": false,
                "serial_numbering": "continuous_1_based"
              },
              "questions": [
                {
                  "id": "OCT26-001",
                  "category": "Agriculture & Rural Development",
                  "question": "How many Aspirational Agricultural Districts does PMDDKY target?",
                  "options": {"A": "50", "B": "75", "C": "100", "D": "150"},
                  "correct_option": "C",
                  "explanation": "PIB says PMDDKY seeks focused development across 100 Aspirational Agricultural Districts.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "How many Aspirational Agricultural Districts does PMDDKY target?", "options": {"A": "50", "B": "75", "C": "100", "D": "150"}, "explanation": "PIB says PMDDKY seeks focused development across 100 Aspirational Agricultural Districts."}}
                },
                {
                  "id": "OCT26-002",
                  "category": "Agriculture & Rural Development",
                  "question": "On which date did PMDDKY complete its first year in 2026?",
                  "options": {"A": "2 October", "B": "11 October", "C": "15 October", "D": "31 October"},
                  "correct_option": "B",
                  "explanation": "The scheme was formally launched on 11 October 2025; its first anniversary was 11 October 2026.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "On which date did PMDDKY complete its first year in 2026?", "options": {"A": "2 October", "B": "11 October", "C": "15 October", "D": "31 October"}, "explanation": "The scheme was formally launched on 11 October 2025; its first anniversary was 11 October 2026."}}
                },
                {
                  "id": "OCT26-003",
                  "category": "Inter-Ministerial Scheme Convergence",
                  "question": "PMDDKY converges how many Central schemes across how many Ministries and Departments?",
                  "options": {"A": "20 across 8", "B": "36 across 11", "C": "40 across 15", "D": "50 across 20"},
                  "correct_option": "B",
                  "explanation": "PIB reports convergence of 36 Central schemes across 11 Ministries and Departments.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "PMDDKY converges how many Central schemes across how many Ministries and Departments?", "options": {"A": "20 across 8", "B": "36 across 11", "C": "40 across 15", "D": "50 across 20"}, "explanation": "PIB reports convergence of 36 Central schemes across 11 Ministries and Departments."}}
                },
                {
                  "id": "OCT26-004",
                  "category": "Government Schemes & Policy",
                  "question": "The GOBARdhan scheme aims to accelerate which sector?",
                  "options": {"A": "Compressed Biogas", "B": "Solar panel exports", "C": "Offshore wind", "D": "Hydrogen aviation"},
                  "correct_option": "A",
                  "explanation": "The scheme is intended to accelerate development of India's Compressed Biogas sector.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "The GOBARdhan scheme aims to accelerate which sector?", "options": {"A": "Compressed Biogas", "B": "Solar panel exports", "C": "Offshore wind", "D": "Hydrogen aviation"}, "explanation": "The scheme is intended to accelerate development of India's Compressed Biogas sector."}}
                },
                {
                  "id": "OCT26-005",
                  "category": "Bioenergy & Circular Economy",
                  "question": "Compressed Biogas under the GOBARdhan context can be produced from what feedstock?",
                  "options": {"A": "Iron ore", "B": "Organic waste and biodegradable feedstock", "C": "Uranium ore", "D": "Crude petroleum"},
                  "correct_option": "B",
                  "explanation": "PIB describes CBG as being produced from organic waste and other biodegradable feedstocks.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "Compressed Biogas under the GOBARdhan context can be produced from what feedstock?", "options": {"A": "Iron ore", "B": "Organic waste and biodegradable feedstock", "C": "Uranium ore", "D": "Crude petroleum"}, "explanation": "PIB describes CBG as being produced from organic waste and other biodegradable feedstocks."}}
                },
                {
                  "id": "OCT26-006",
                  "category": "Bioenergy & Circular Economy",
                  "question": "Which Union Ministry announced the GOBARdhan scheme launch for the CBG sector?",
                  "options": {"A": "Petroleum and Natural Gas", "B": "Textiles", "C": "Tourism", "D": "Education"},
                  "correct_option": "A",
                  "explanation": "The 1 October PIB release identifies the Ministry of Petroleum and Natural Gas.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "Which Union Ministry announced the GOBARdhan scheme launch for the CBG sector?", "options": {"A": "Petroleum and Natural Gas", "B": "Textiles", "C": "Tourism", "D": "Education"}, "explanation": "The 1 October PIB release identifies the Ministry of Petroleum and Natural Gas."}}
                },
                {
                  "id": "OCT26-007",
                  "category": "BIMSTEC & Regional Cooperation",
                  "question": "Where was the first BIMSTEC Home Ministers’ Meeting held?",
                  "options": {"A": "Colombo", "B": "Kathmandu", "C": "New Delhi", "D": "Bangkok"},
                  "correct_option": "C",
                  "explanation": "India hosted the first BIMSTEC Home Ministers’ Meeting in New Delhi on 13 October 2026.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "Where was the first BIMSTEC Home Ministers’ Meeting held?", "options": {"A": "Colombo", "B": "Kathmandu", "C": "New Delhi", "D": "Bangkok"}, "explanation": "India hosted the first BIMSTEC Home Ministers’ Meeting in New Delhi on 13 October 2026."}}
                },
                {
                  "id": "OCT26-008",
                  "category": "BIMSTEC & Regional Cooperation",
                  "question": "Which declaration was adopted at the first BIMSTEC Home Ministers’ Meeting?",
                  "options": {"A": "Colombo Declaration", "B": "Delhi Declaration", "C": "Bangkok Declaration", "D": "Kathmandu Declaration"},
                  "correct_option": "B",
                  "explanation": "The meeting concluded with the adoption of the Delhi Declaration.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "Which declaration was adopted at the first BIMSTEC Home Ministers’ Meeting?", "options": {"A": "Colombo Declaration", "B": "Delhi Declaration", "C": "Bangkok Declaration", "D": "Kathmandu Declaration"}, "explanation": "The meeting concluded with the adoption of the Delhi Declaration."}}
                },
                {
                  "id": "OCT26-009",
                  "category": "BIMSTEC & Regional Cooperation",
                  "question": "BIMSTEC is centred on cooperation among countries around which region?",
                  "options": {"A": "Baltic Sea", "B": "Bay of Bengal", "C": "Caribbean Sea", "D": "Mediterranean Sea"},
                  "correct_option": "B",
                  "explanation": "BIMSTEC is the Bay of Bengal Initiative for Multi-Sectoral Technical and Economic Cooperation.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "BIMSTEC is centred on cooperation among countries around which region?", "options": {"A": "Baltic Sea", "B": "Bay of Bengal", "C": "Caribbean Sea", "D": "Mediterranean Sea"}, "explanation": "BIMSTEC is the Bay of Bengal Initiative for Multi-Sectoral Technical and Economic Cooperation."}}
                },
                {
                  "id": "OCT26-010",
                  "category": "Regional Security Cooperation",
                  "question": "Which issue was included among security cooperation priorities in the Delhi Declaration?",
                  "options": {"A": "Transnational organised crime", "B": "Deep-sea tourism", "C": "Polar research", "D": "Space tourism"},
                  "correct_option": "A",
                  "explanation": "The declaration calls for cooperation against terrorism, violent extremism, transnational organised crime, trafficking and narcotics.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "Which issue was included among security cooperation priorities in the Delhi Declaration?", "options": {"A": "Transnational organised crime", "B": "Deep-sea tourism", "C": "Polar research", "D": "Space tourism"}, "explanation": "The declaration calls for cooperation against terrorism, violent extremism, transnational organised crime, trafficking and narcotics."}}
                },
                {
                  "id": "OCT26-011",
                  "category": "Regional Security Cooperation",
                  "question": "The first BIMSTEC Home Ministers’ Meeting primarily sought to strengthen which area?",
                  "options": {"A": "Regional security", "B": "Film production", "C": "Sports leagues", "D": "Fashion exports"},
                  "correct_option": "A",
                  "explanation": "PIB describes the meeting as a milestone for institutionalising security cooperation under BIMSTEC.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "The first BIMSTEC Home Ministers’ Meeting primarily sought to strengthen which area?", "options": {"A": "Regional security", "B": "Film production", "C": "Sports leagues", "D": "Fashion exports"}, "explanation": "PIB describes the meeting as a milestone for institutionalising security cooperation under BIMSTEC."}}
                },
                {
                  "id": "OCT26-012",
                  "category": "Tiger Conservation",
                  "question": "A tigress was released under the Tiger Reintroduction Programme in which reserve?",
                  "options": {"A": "Buxa Tiger Reserve", "B": "Sariska Tiger Reserve", "C": "Pench Tiger Reserve", "D": "Periyar Tiger Reserve"},
                  "correct_option": "A",
                  "explanation": "PIB reported the release of the first tigress in Buxa Tiger Reserve on 2 October 2026.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "A tigress was released under the Tiger Reintroduction Programme in which reserve?", "options": {"A": "Buxa Tiger Reserve", "B": "Sariska Tiger Reserve", "C": "Pench Tiger Reserve", "D": "Periyar Tiger Reserve"}, "explanation": "PIB reported the release of the first tigress in Buxa Tiger Reserve on 2 October 2026."}}
                },
                {
                  "id": "OCT26-013",
                  "category": "Tiger Conservation",
                  "question": "Buxa Tiger Reserve is located in which state?",
                  "options": {"A": "Assam", "B": "West Bengal", "C": "Odisha", "D": "Jharkhand"},
                  "correct_option": "B",
                  "explanation": "The PIB release identifies Buxa Tiger Reserve as being in West Bengal.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "Buxa Tiger Reserve is located in which state?", "options": {"A": "Assam", "B": "West Bengal", "C": "Odisha", "D": "Jharkhand"}, "explanation": "The PIB release identifies Buxa Tiger Reserve as being in West Bengal."}}
                },
                {
                  "id": "OCT26-014",
                  "category": "Cheetah Conservation",
                  "question": "How many cubs did Indian-born cheetah KJP21 give birth to at Kuno in October 2026?",
                  "options": {"A": "Two", "B": "Three", "C": "Five", "D": "Seven"},
                  "correct_option": "C",
                  "explanation": "PIB reported that KJP21 gave birth to five healthy cubs on 5 October 2026.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "How many cubs did Indian-born cheetah KJP21 give birth to at Kuno in October 2026?", "options": {"A": "Two", "B": "Three", "C": "Five", "D": "Seven"}, "explanation": "PIB reported that KJP21 gave birth to five healthy cubs on 5 October 2026."}}
                },
                {
                  "id": "OCT26-015",
                  "category": "Cheetah Conservation",
                  "question": "After KJP21’s five cubs were born, what total cheetah population in India did PIB report?",
                  "options": {"A": "45", "B": "53", "C": "60", "D": "72"},
                  "correct_option": "C",
                  "explanation": "The 5 October PIB release stated that India's cheetah population reached 60, including 41 Indian-born cheetahs.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "After KJP21’s five cubs were born, what total cheetah population in India did PIB report?", "options": {"A": "45", "B": "53", "C": "60", "D": "72"}, "explanation": "The 5 October PIB release stated that India's cheetah population reached 60, including 41 Indian-born cheetahs."}}
                },
                {
                  "id": "OCT26-016",
                  "category": "Cheetah Conservation",
                  "question": "Which national park was the site of KJP21’s five cubs’ birth?",
                  "options": {"A": "Gir National Park", "B": "Kuno National Park", "C": "Kaziranga National Park", "D": "Bandipur National Park"},
                  "correct_option": "B",
                  "explanation": "The five cubs were born at Kuno National Park in Madhya Pradesh.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "Which national park was the site of KJP21’s five cubs’ birth?", "options": {"A": "Gir National Park", "B": "Kuno National Park", "C": "Kaziranga National Park", "D": "Bandipur National Park"}, "explanation": "The five cubs were born at Kuno National Park in Madhya Pradesh."}}
                },
                {
                  "id": "OCT26-017",
                  "category": "Space & Navigation Technology",
                  "question": "Which satellite was carried by the GSLV-F18 mission reported at the end of October 2026?",
                  "options": {"A": "NVS-03", "B": "EOS-06", "C": "Chandrayaan-4", "D": "Aditya-L2"},
                  "correct_option": "A",
                  "explanation": "PIB reported that GSLV-F18 successfully carried the navigation satellite NVS-03.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "Which satellite was carried by the GSLV-F18 mission reported at the end of October 2026?", "options": {"A": "NVS-03", "B": "EOS-06", "C": "Chandrayaan-4", "D": "Aditya-L2"}, "explanation": "PIB reported that GSLV-F18 successfully carried the navigation satellite NVS-03."}}
                },
                {
                  "id": "OCT26-018",
                  "category": "Space & Navigation Technology",
                  "question": "NVS-03 is intended to strengthen which Indian system?",
                  "options": {"A": "NavIC", "B": "UPI", "C": "FASTag", "D": "DigiLocker"},
                  "correct_option": "A",
                  "explanation": "NVS-03 is part of India's next-generation navigation satellite series and is designed to strengthen NavIC.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "NVS-03 is intended to strengthen which Indian system?", "options": {"A": "NavIC", "B": "UPI", "C": "FASTag", "D": "DigiLocker"}, "explanation": "NVS-03 is part of India's next-generation navigation satellite series and is designed to strengthen NavIC."}}
                },
                {
                  "id": "OCT26-019",
                  "category": "Space & Navigation Technology",
                  "question": "From which spaceport was the GSLV-F18/NVS-03 mission launched?",
                  "options": {"A": "Thumba", "B": "Satish Dhawan Space Centre, Sriharikota", "C": "Dr APJ Abdul Kalam Island", "D": "Mahendragiri"},
                  "correct_option": "B",
                  "explanation": "The PIB mission backgrounder identifies Satish Dhawan Space Centre, Sriharikota, as the launch site.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "From which spaceport was the GSLV-F18/NVS-03 mission launched?", "options": {"A": "Thumba", "B": "Satish Dhawan Space Centre, Sriharikota", "C": "Dr APJ Abdul Kalam Island", "D": "Mahendragiri"}, "explanation": "The PIB mission backgrounder identifies Satish Dhawan Space Centre, Sriharikota, as the launch site."}}
                },
                {
                  "id": "OCT26-020",
                  "category": "Space & Navigation Technology",
                  "question": "NVS-03 is which satellite in India's series of five next-generation navigation satellites?",
                  "options": {"A": "First", "B": "Second", "C": "Third", "D": "Fifth"},
                  "correct_option": "C",
                  "explanation": "The PIB backgrounder identifies NVS-03 as the third satellite in the series of five.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "NVS-03 is which satellite in India's series of five next-generation navigation satellites?", "options": {"A": "First", "B": "Second", "C": "Third", "D": "Fifth"}, "explanation": "The PIB backgrounder identifies NVS-03 as the third satellite in the series of five."}}
                },
                {
                  "id": "OCT26-021",
                  "category": "Census & Demography",
                  "question": "What is the Census 2027 reference date for most States and Union Territories?",
                  "options": {"A": "1 January 2027", "B": "1 March 2027", "C": "1 April 2027", "D": "1 October 2027"},
                  "correct_option": "B",
                  "explanation": "The reference date for most States and UTs is 00:00 hours on 1 March 2027, with specified snow-bound exceptions.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "What is the Census 2027 reference date for most States and Union Territories?", "options": {"A": "1 January 2027", "B": "1 March 2027", "C": "1 April 2027", "D": "1 October 2027"}, "explanation": "The reference date for most States and UTs is 00:00 hours on 1 March 2027, with specified snow-bound exceptions."}}
                },
                {
                  "id": "OCT26-022",
                  "category": "Census & Demography",
                  "question": "At what time is the Census 2027 reference moment fixed on 1 March 2027?",
                  "options": {"A": "00:00 hours", "B": "06:00 hours", "C": "12:00 noon", "D": "18:00 hours"},
                  "correct_option": "A",
                  "explanation": "The notified reference moment is midnight (00:00 hours) on 1 March 2027 for most of India.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "At what time is the Census 2027 reference moment fixed on 1 March 2027?", "options": {"A": "00:00 hours", "B": "06:00 hours", "C": "12:00 noon", "D": "18:00 hours"}, "explanation": "The notified reference moment is midnight (00:00 hours) on 1 March 2027 for most of India."}}
                },
                {
                  "id": "OCT26-023",
                  "category": "Nobel Prize Calendar",
                  "question": "According to the official Nobel schedule, during which period were the 2026 Nobel Prize announcements scheduled?",
                  "options": {"A": "1–5 October", "B": "5–12 October", "C": "15–20 October", "D": "20–31 October"},
                  "correct_option": "B",
                  "explanation": "The Nobel Foundation's official calendar listed 5–12 October 2026 for prize announcements.",
                  "source": "Nobel Prize official website",
                  "translations": {"en-IN": {"question": "According to the official Nobel schedule, during which period were the 2026 Nobel Prize announcements scheduled?", "options": {"A": "1–5 October", "B": "5–12 October", "C": "15–20 October", "D": "20–31 October"}, "explanation": "The Nobel Foundation's official calendar listed 5–12 October 2026 for prize announcements."}}
                },
                {
                  "id": "OCT26-024",
                  "category": "Nobel Prize Calendar",
                  "question": "Which Nobel category was scheduled for announcement on 12 October 2026?",
                  "options": {"A": "Physics", "B": "Literature", "C": "Peace", "D": "Economic Sciences"},
                  "correct_option": "D",
                  "explanation": "The official Nobel schedule set 12 October 2026 for the Sveriges Riksbank Prize in Economic Sciences.",
                  "source": "Nobel Prize official website",
                  "translations": {"en-IN": {"question": "Which Nobel category was scheduled for announcement on 12 October 2026?", "options": {"A": "Physics", "B": "Literature", "C": "Peace", "D": "Economic Sciences"}, "explanation": "The official Nobel schedule set 12 October 2026 for the Sveriges Riksbank Prize in Economic Sciences."}}
                },
                {
                  "id": "OCT26-025",
                  "category": "Sports & Institutional Events",
                  "question": "Which team won the POWERGRID Inter-Regional Volleyball Tournament 2026 final in Nagpur?",
                  "options": {"A": "Corporate Centre", "B": "Western Region-I", "C": "Northern Western Region", "D": "Southern Region-I"},
                  "correct_option": "B",
                  "explanation": "PIB reported that Western Region-I defeated Corporate Centre in the final at Shivaji Stadium, Nagpur, on 28 October 2026.",
                  "source": "PIB",
                  "translations": {"en-IN": {"question": "Which team won the POWERGRID Inter-Regional Volleyball Tournament 2026 final in Nagpur?", "options": {"A": "Corporate Centre", "B": "Western Region-I", "C": "Northern Western Region", "D": "Southern Region-I"}, "explanation": "PIB reported that Western Region-I defeated Corporate Centre in the final at Shivaji Stadium, Nagpur, on 28 October 2026."}}
                }
              ]
            }
        """.trimIndent()
        
        // Remove existing October 2026 data
        universalCompilationsState.removeAll { it.month.equals("October", ignoreCase = true) && it.year == 2026 }
        versionHistoryState.removeAll { it.month.equals("October", ignoreCase = true) && it.year == 2026 }

        // Re-publish with new data
        val octReport = validateUniversalJson(
            jsonString = octJsonString,
            fallbackMonth = "October",
            fallbackYear = 2026,
            targetAppIds = listOf("ALL", "appsc-group2", "appsc-group1", "ap-dsc", "ap-tet")
        )
        val octWithRaw = octReport.parsedCompilation?.copy(
            id = "ca-October-2026",
            version = 1,
            publishedDate = currentDateStr(),
            publicationStatus = "PUBLISHED (v1)",
            rawJsonSnapshot = octJsonString
        )
        if (octWithRaw != null) {
            universalCompilationsState.add(0, octWithRaw)
            versionHistoryState.add(
                0,
                UniversalCaVersionSnapshot(
                    versionId = "v-oct26-init",
                    monthCompilationId = octWithRaw.id,
                    month = octWithRaw.month,
                    year = octWithRaw.year,
                    versionNumber = 1,
                    actionType = "INITIAL_PUBLISH",
                    summary = "Published October 2026 Universal Current Affairs (25 MCQs across 12 Sections in en-IN)",
                    supportedLanguages = octWithRaw.supportedLanguages,
                    questionCount = octWithRaw.questions.size,
                    snapshotCompilation = octWithRaw
                )
            )
        }


        // Also seed September 2026 with Multilingual translations so existing archives work across all mediums
        val sep2026Questions = listOf(
            UniversalCurrentAffairsQuestion(
                id = "SEP26-001",
                category = "National Governance",
                difficulty = "Medium",
                correctOption = "A",
                examTags = listOf("APPSC Group 2", "UPSC"),
                translations = mapOf(
                    "en-IN" to UniversalQuestionTranslation(
                        bcp47Code = "en-IN",
                        question = "What is the enhanced health insurance cover approved under 'Ayushman Bharat PM-JAY' for all senior citizens aged 70 years and above, irrespective of income?",
                        options = mapOf(
                            "A" to "₹5 Lakh per family per year",
                            "B" to "₹2.5 Lakh per family per year",
                            "C" to "₹10 Lakh per family per year",
                            "D" to "₹7.5 Lakh per family per year"
                        ),
                        explanation = "The Union Cabinet expanded Ayushman Bharat PM-JAY to provide free health coverage of ₹5 Lakh per year to all senior citizens aged 70 and above regardless of socio-economic status."
                    ),
                    "te-IN" to UniversalQuestionTranslation(
                        bcp47Code = "te-IN",
                        question = "ఆదాయంతో సంబంధం లేకుండా 70 ఏళ్లు మరియు అంతకంటే ఎక్కువ వయస్సు ఉన్న వృద్ధులందరికీ 'ఆయుష్మాన్ భారత్ PM-JAY' కింద ఆమోదించబడిన ఉచిత ఆరోగ్య బీమా కవరేజ్ ఎంత?",
                        options = mapOf(
                            "A" to "కుటుంబానికి ఏడాదికి ₹5 లక్షలు",
                            "B" to "కుటుంబానికి ఏడాదికి ₹2.5 లక్షలు",
                            "C" to "కుటుంబానికి ఏడాదికి ₹10 లక్షలు",
                            "D" to "కుటుంబానికి ఏడాదికి ₹7.5 లక్షలు"
                        ),
                        explanation = "ఆదాయ పరిమితితో సంబంధం లేకుండా 70 ఏళ్లు నిండిన ప్రతి సీనియర్ సిటిజన్‌కు ఏడాదికి ₹5 లక్షల ఉచిత ఆరోగ్య బీమా కవరేజీని ఆయుష్మాన్ భారత్ PM-JAY కింద కేంద్ర మంత్రివర్గం ఆమోదించింది."
                    ),
                    "hi-IN" to UniversalQuestionTranslation(
                        bcp47Code = "hi-IN",
                        question = "आय की परवाह किए बिना 70 वर्ष और उससे अधिक आयु के सभी वरिष्ठ नागरिकों के लिए 'आयुष्मान भारत PM-JAY' के तहत स्वीकृत स्वास्थ्य बीमा कवर कितना है?",
                        options = mapOf(
                            "A" to "₹5 लाख प्रति परिवार प्रति वर्ष",
                            "B" to "₹2.5 लाख प्रति परिवार प्रति वर्ष",
                            "C" to "₹10 लाख प्रति परिवार प्रति वर्ष",
                            "D" to "₹7.5 लाख प्रति परिवार प्रति वर्ष"
                        ),
                        explanation = "केंद्रीय मंत्रिमंडल ने 70 वर्ष और उससे अधिक आयु के सभी वरिष्ठ नागरिकों को आय की परवाह किए बिना ₹5 लाख प्रति वर्ष का मुफ्त स्वास्थ्य कवर प्रदान करने के लिए आयुष्मान भारत PM-JAY का विस्तार किया।"
                    )
                ),
                source = UniversalSourceRef("Ministry of Health & Family Welfare / PIB", "https://pib.gov.in")
            ),
            UniversalCurrentAffairsQuestion(
                id = "SEP26-002",
                category = "Science & Technology",
                difficulty = "Medium",
                correctOption = "C",
                examTags = listOf("APPSC Group 2", "UPSC", "SSC"),
                translations = mapOf(
                    "en-IN" to UniversalQuestionTranslation(
                        bcp47Code = "en-IN",
                        question = "Which national supercomputing mission system deployed at IIT Delhi and C-DAC Pune belongs to the indigenous 'PARAM Rudra' series launched in September?",
                        options = mapOf(
                            "A" to "PARAM Shakti-X",
                            "B" to "AIRAWAT-Pro",
                            "C" to "PARAM Rudra Supercomputers",
                            "D" to "Pratyush-Next"
                        ),
                        explanation = "Three indigenous PARAM Rudra supercomputers developed under the National Supercomputing Mission (NSM) were dedicated to the nation at Pune (GMRT), Delhi (IUAC), and Kolkata (SNBNCBS)."
                    ),
                    "te-IN" to UniversalQuestionTranslation(
                        bcp47Code = "te-IN",
                        question = "నేషనల్ సూపర్ కంప్యూటింగ్ మిషన్ (NSM) కింద స్వదేశీ పరిజ్ఞానంతో రూపొందించబడి పూణే, ఢిల్లీ మరియు కోల్‌కతా పరిశోధనా సంస్థలకు అంకితం చేయబడిన సూపర్ కంప్యూటర్ల శ్రేణి ఏది?",
                        options = mapOf(
                            "A" to "పరమ్ శక్తి-X",
                            "B" to "ఐరావత్-ప్రో",
                            "C" to "పరమ్ రుద్ర (PARAM Rudra) సూపర్ కంప్యూటర్లు",
                            "D" to "ప్రత్యూష్-నెక్స్ట్"
                        ),
                        explanation = "నేషనల్ సూపర్ కంప్యూటింగ్ మిషన్ (NSM) కింద దేశీయంగా అభివృద్ధి చేసిన మూడు 'పరమ్ రుద్ర' (PARAM Rudra) సూపర్ కంప్యూటర్లను పూణే, ఢిల్లీ మరియు కోల్‌కతాలోని శాస్త్రీయ పరిశోధనా కేంద్రాలకు అంకితం చేశారు."
                    ),
                    "hi-IN" to UniversalQuestionTranslation(
                        bcp47Code = "hi-IN",
                        question = "राष्ट्रीय सुपरकंप्यूटिंग मिशन (NSM) के तहत विकसित किस स्वदेशी सुपरकंप्यूटर श्रृंखला को पुणे, दिल्ली और कोलकाता के प्रमुख अनुसंधान संस्थानों को समर्पित किया गया?",
                        options = mapOf(
                            "A" to "परम शक्ति-X",
                            "B" to "ऐरावत-प्रो",
                            "C" to "परम रुद्र (PARAM Rudra) सुपरकंप्यूटर",
                            "D" to "प्रत्युष-नेक्स्ट"
                        ),
                        explanation = "राष्ट्रीय सुपरकंप्यूटिंग मिशन (NSM) के तहत स्वदेशी रूप से निर्मित तीन 'परम रुद्र' (PARAM Rudra) सुपरकंप्यूटर पुणे, दिल्ली और कोलकाता के शोध संस्थानों को समर्पित किए गए।"
                    )
                ),
                source = UniversalSourceRef("MeitY / PIB", "https://pib.gov.in")
            )
        )

        val sepComp = UniversalMonthlyCompilation(
            id = "ca-September-2026",
            schemaVersion = "2.0",
            documentType = "universal_monthly_current_affairs",
            month = "September",
            year = 2026,
            title = "September 2026 Current Affairs",
            supportedLanguages = listOf("en-IN", "te-IN", "hi-IN"),
            questions = sep2026Questions,
            mappedAppIds = listOf("ALL", "appsc-group2", "appsc-group1", "ap-dsc", "ap-tet"),
            isActive = true,
            version = 1,
            publishedDate = "2026-09-25",
            publicationStatus = "PUBLISHED (v1)"
        )
        val sepWithRaw = sepComp.copy(rawJsonSnapshot = serializeCompilationToJson(sepComp))
        universalCompilationsState.add(sepWithRaw)

        versionHistoryState.add(
            UniversalCaVersionSnapshot(
                versionId = "v-sep26-init",
                monthCompilationId = sepWithRaw.id,
                month = sepWithRaw.month,
                year = sepWithRaw.year,
                versionNumber = 1,
                actionType = "INITIAL_PUBLISH",
                summary = "Initial Universal Multilingual Publish for September 2026 (en-IN, te-IN, hi-IN)",
                supportedLanguages = sepWithRaw.supportedLanguages,
                questionCount = sepWithRaw.questions.size,
                snapshotCompilation = sepWithRaw
            )
        )

        refreshMissingTranslationsAudit()
    }

    // =========================================================================
    // INDEPENDENT CURRENT AFFAIRS MULTI-SOURCE MANAGEMENT (JSON, PDF, URL)
    // =========================================================================

    val currentAffairsWebUrlsState = mutableStateListOf<com.example.model.WebUrlContentModel>()
    val currentAffairsPdfDocsState = mutableStateListOf<com.example.model.PdfDocumentModel>()

    /**
     * Saves a Website URL for Current Affairs independently of any Exam App's Subject/Unit/Topic source model.
     */
    fun saveCurrentAffairsWebsiteUrl(
        appId: String = "ALL",
        monthId: String = "",
        title: String,
        rawUrl: String,
        isPublished: Boolean = true,
        context: android.content.Context? = null
    ): Result<com.example.model.WebUrlContentModel> {
        val consistency = ContentStatisticsEngine.validateContentSourceForExam(
            appId = appId,
            requestedType = com.example.model.ExamContentSourceModel.URL,
            isCurrentAffairs = true
        )
        if (consistency.isFailure) {
            return Result.failure(consistency.exceptionOrNull() ?: IllegalStateException("Validation failed"))
        }
        val urlValidation = ContentStatisticsEngine.validateWebsiteUrl(rawUrl)
        if (!urlValidation.isValid) {
            return Result.failure(IllegalArgumentException(urlValidation.errorMessage ?: "Invalid Current Affairs URL"))
        }
        val now = System.currentTimeMillis()
        val urlHash = Integer.toHexString(urlValidation.normalizedUrl.hashCode())
        val id = "ca_url_${appId}_${monthId.ifBlank { "general" }}_$urlHash".replace(Regex("[^A-Za-z0-9_-]"), "_")
        val cleanTitle = title.trim().ifBlank { "Current Affairs External Link" }
        val model = com.example.model.WebUrlContentModel(
            id = id,
            appId = appId.ifBlank { "ALL" },
            subjectId = "subj-current-affairs",
            unitId = monthId,
            topicId = "",
            title = cleanTitle,
            url = urlValidation.normalizedUrl,
            normalizedUrl = urlValidation.normalizedUrl,
            sourceHost = urlValidation.host,
            isHttps = urlValidation.isHttps,
            isPublished = isPublished,
            uploadedAt = now,
            updatedAt = now,
            validationStatus = "VALID",
            publicationStatus = if (isPublished) "PUBLISHED" else "DRAFT",
            sourceWebsiteName = urlValidation.host,
            localizedTitles = mapOf("en" to cleanTitle)
        )
        val saved = upsertCurrentAffairsWebsiteUrl(context = context, updated = model, syncToCloud = true)
        return Result.success(saved)
    }

    fun upsertCurrentAffairsWebsiteUrl(
        context: android.content.Context? = null,
        updated: com.example.model.WebUrlContentModel,
        syncToCloud: Boolean = true
    ): com.example.model.WebUrlContentModel {
        val stamped = updated.copy(updatedAt = System.currentTimeMillis())
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            val existingIdx = currentAffairsWebUrlsState.indexOfFirst { it.id == stamped.id }
            if (existingIdx != -1) {
                currentAffairsWebUrlsState[existingIdx] = stamped
            } else {
                currentAffairsWebUrlsState.add(0, stamped)
            }
        }
        persistCurrentAffairsWebUrlsToDisk(context)
        if (syncToCloud) {
            try {
                FirebaseSyncManager.syncUniversalCaWebUrlToFirestore(stamped)
            } catch (_: Exception) {
            }
        }
        return stamped
    }

    fun syncUniversalCaWebUrlsFromRemote(
        context: android.content.Context? = null,
        remoteUrls: List<com.example.model.WebUrlContentModel>
    ) {
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            val byId = currentAffairsWebUrlsState.associateBy { it.id }.toMutableMap()
            remoteUrls.forEach { remote ->
                val prev = byId[remote.id]
                if (prev == null || remote.updatedAt >= prev.updatedAt) {
                    byId[remote.id] = remote
                }
            }
            val remoteIds = remoteUrls.mapTo(HashSet()) { it.id }
            val merged = byId.values.filter { it.id in remoteIds || it.uploadedAt == 0L }
            currentAffairsWebUrlsState.clear()
            currentAffairsWebUrlsState.addAll(merged.sortedByDescending { it.updatedAt })
        }
        persistCurrentAffairsWebUrlsToDisk(context)
    }

    private fun persistCurrentAffairsWebUrlsToDisk(context: android.content.Context?) {
        val ctx = context?.applicationContext ?: SampleData.getAppContext() ?: return
        val snapshot = try { currentAffairsWebUrlsState.toList() } catch (_: Exception) { return }
        try {
            com.example.data.CatalogPersistenceStore.saveUniversalCaWebUrls(ctx, snapshot)
        } catch (_: Exception) {
        }
    }

    /**
     * Saves a PDF document for Current Affairs independently of any Exam App's Subject/Unit/Topic source model.
     */
    fun saveCurrentAffairsPdfDocument(
        appId: String = "ALL",
        monthId: String = "",
        title: String,
        fileName: String,
        pdfUrl: String,
        fileSizeBytes: Long = 0L,
        isPublished: Boolean = true
    ): Result<com.example.model.PdfDocumentModel> {
        val consistency = ContentStatisticsEngine.validateContentSourceForExam(
            appId = appId,
            requestedType = com.example.model.ExamContentSourceModel.PDF,
            isCurrentAffairs = true
        )
        if (consistency.isFailure) {
            return Result.failure(consistency.exceptionOrNull() ?: IllegalStateException("Validation failed"))
        }
        if (pdfUrl.isBlank()) {
            return Result.failure(IllegalArgumentException("PDF URL cannot be blank."))
        }
        val now = System.currentTimeMillis()
        val pdfHash = Integer.toHexString(pdfUrl.trim().hashCode())
        val id = "ca_pdf_${appId}_${monthId.ifBlank { "general" }}_$pdfHash".replace(Regex("[^A-Za-z0-9_-]"), "_")
        val doc = com.example.model.PdfDocumentModel(
            id = id,
            appId = appId.ifBlank { "ALL" },
            subjectId = "subj-current-affairs",
            unitId = monthId,
            topicId = "",
            title = title.trim().ifBlank { fileName.ifBlank { "Current Affairs PDF" } },
            fileName = fileName.ifBlank { "current_affairs.pdf" },
            pdfUrl = pdfUrl.trim(),
            fileSizeBytes = fileSizeBytes,
            isPublished = isPublished,
            uploadedAt = now,
            updatedAt = now
        )
        val existingIdx = currentAffairsPdfDocsState.indexOfFirst { it.id == doc.id }
        if (existingIdx != -1) {
            currentAffairsPdfDocsState[existingIdx] = doc
        } else {
            currentAffairsPdfDocsState.add(0, doc)
        }
        return Result.success(doc)
    }

    fun getCurrentAffairsWebsiteUrlsForApp(appId: String): List<com.example.model.WebUrlContentModel> {
        val clean = appId.trim()
        return currentAffairsWebUrlsState.filter {
            !it.id.startsWith("linked_article_", ignoreCase = true) &&
                (it.appId.equals("ALL", ignoreCase = true) ||
                    clean.isBlank() ||
                    it.appId.equals(clean, ignoreCase = true))
        }
    }

    fun getCurrentAffairsPdfsForApp(appId: String): List<com.example.model.PdfDocumentModel> {
        val clean = appId.trim()
        return currentAffairsPdfDocsState.filter {
            it.appId.equals("ALL", ignoreCase = true) ||
                clean.isBlank() ||
                it.appId.equals(clean, ignoreCase = true)
        }
    }

    fun removeCurrentAffairsWebsiteUrl(urlId: String, context: android.content.Context? = null) {
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            currentAffairsWebUrlsState.removeAll { it.id == urlId }
        }
        persistCurrentAffairsWebUrlsToDisk(context)
        try {
            FirebaseSyncManager.deleteUniversalCaWebUrlFromFirestore(urlId)
        } catch (_: Exception) {
        }
    }

    fun removeCurrentAffairsPdfDocument(pdfId: String) {
        currentAffairsPdfDocsState.removeAll { it.id == pdfId }
    }
}

