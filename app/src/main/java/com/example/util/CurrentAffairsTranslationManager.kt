package com.example.util

import com.example.data.SampleData
import com.example.model.LocalizedQuestionContent
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMcqSetModel
import com.example.model.Question
import com.example.model.SupportedLanguage
import com.example.model.TranslationContentType
import com.example.model.TranslationWorkflowStatus
import com.example.model.normalizeTranslationLanguageCode
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Coordinates the English-only Monthly Current Affairs MCQ upload workflow:
 * 1. Validates & parses strictly English-only MCQ JSON (rejects legacy 13-language payloads).
 * 2. Auto-prepares draft translations into each target Exam App's official second language
 *    (State Mother Language for State apps; Hindi for Central apps) using `PENDING` workflow status (`isVerified = false`).
 * 3. Persists an independent MonthlyCurrentAffairsModel per Exam App so Admin edits,
 *    verification, approvals, and rejections for one Exam App never affect another.
 * 4. Gates student visibility strictly to English + Admin-approved translations.
 */
object CurrentAffairsTranslationManager {
    data class LanguageTranslationVersion(
        val languageCode: String,
        val isReady: Boolean,
        val isManuallyEdited: Boolean,
        val isPublished: Boolean,
        val publishedAppIds: List<String>,
        val updatedAt: Long
    )

    fun resolveEligibleAppsForLanguage(languageCode: String): List<com.example.model.AppTenantModel> =
        LanguagePolicyEngine.resolveEligibleAppsForLanguage(languageCode)

    fun isAppLanguageCompatible(appId: String, languageCode: String): Boolean {
        val normalized = normalizeTranslationLanguageCode(languageCode)
        if (normalized == "en") return true
        return LanguagePolicyEngine.resolveConfiguredLanguageCodesForApp(appId).contains(normalized)
    }

    fun filterExplicitlyCompatibleAppIds(
        appIds: Collection<String>,
        languageCode: String
    ): List<String> = appIds
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .filter { isAppLanguageCompatible(it, languageCode) }

    data class EnglishCaUploadPreview(
        val title: String,
        val month: String,
        val year: String,
        val questions: List<Question>,
        val setCount: Int,
        val warnings: List<String> = emptyList()
    )

    data class PerAppUploadOutcome(
        val appId: String,
        val editionId: String,
        val translatedLanguages: List<String>,
        val pendingDrafts: Int,
        val failedDrafts: Int,
        val cloudSynced: Boolean,
        val cloudError: String? = null
    )

    data class CaTranslationUploadOutcome(
        val totalQuestionsUploaded: Int,
        val appOutcomes: List<PerAppUploadOutcome>
    )

    data class TranslationStatusCounts(
        val total: Int,
        val approved: Int,
        val pending: Int,
        val rejected: Int,
        val failed: Int,
        val missing: Int
    )

    data class BatchApproveSummary(
        val approvedCount: Int,
        val skippedCount: Int,
        val errors: List<String> = emptyList()
    )

    private val monthNames = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    fun getSampleEnglishCaJson(month: String, year: String): String {
        val cleanMonth = month.trim().ifBlank { "October" }
        val cleanYear = year.trim().ifBlank { "2026" }
        return """
            {
              "title": "$cleanMonth $cleanYear Current Affairs MCQs",
              "language": "English",
              "month": "$cleanMonth",
              "year": "$cleanYear",
              "questions": [
                {
                  "question": "Which Indian state launched the unified digital skill passport initiative for competitive exam aspirants in $cleanYear?",
                  "options": {
                    "A": "Andhra Pradesh",
                    "B": "Karnataka",
                    "C": "Maharashtra",
                    "D": "Gujarat"
                  },
                  "correctOption": "A",
                  "explanation": "Andhra Pradesh introduced the unified digital skill passport linking technical certification and public recruitment readiness."
                },
                {
                  "question": "What is the primary objective of the National Quantum Mission progress review held in $cleanMonth $cleanYear?",
                  "options": {
                    "A": "Subsidizing fossil fuel imports",
                    "B": "Accelerating indigenous quantum computing and secure communication nodes",
                    "C": "Replacing all state electricity boards",
                    "D": "Privatizing municipal water distribution"
                  },
                  "correctOption": "B",
                  "explanation": "The National Quantum Mission focuses on building indigenous quantum processors, communication satellites, and sensor research hubs."
                }
              ]
            }
        """.trimIndent()
    }

    /**
     * Resolves the official second language for an Exam App under the Unified Two-Language System
     * (e.g., `["te"]` for Andhra Pradesh / Telangana, `["hi"]` for Central Govt / Hindi-belt exams).
     */
    fun getTargetTranslationLanguagesForApp(appId: String): List<String> {
        val cleanId = TenantAuthManager.normalizeInternalAppId(appId)
        return LanguagePolicyEngine.resolveTargetTranslationLanguage(cleanId)
    }

    /**
     * Detects legacy 13-language / multi-language JSON payloads so only English MCQ JSON
     * can be uploaded through the new English-first Current Affairs pipeline.
     */
    fun detectLegacyMultiLanguageJsonReason(rawJson: String): String? {
        val trimmed = rawJson.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("{")) {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            val docType = root.optString("document_type", "").trim()
            if (docType.equals("universal_monthly_current_affairs", ignoreCase = true) ||
                root.optString("schema_version", "").trim() == "2.0"
            ) {
                return "13-language universal JSON upload has been retired. Please upload an English-only MCQ JSON."
            }
            val topLanguages = root.opt("languages")
            if (topLanguages is JSONArray && topLanguages.length() > 1) {
                return "Multi-language JSON payloads are not accepted here. Upload English-only MCQs; the app automatically prepares the 2 regional translations."
            }
            if (topLanguages is JSONObject && topLanguages.length() > 1) {
                return "Multi-language JSON payloads are not accepted here. Upload English-only MCQs."
            }
            val declaredLang = root.optString("language", "").trim()
            if (declaredLang.isNotBlank()) {
                val norm = normalizeTranslationLanguageCode(declaredLang)
                val isEng = norm == "en" || declaredLang.equals("English", ignoreCase = true)
                if (!isEng) {
                    return "Declared language '$declaredLang' is not English. Please upload English-only Current Affairs MCQs."
                }
            }
            val array = root.optJSONArray("questions")
                ?: root.optJSONArray("mcqs")
                ?: root.optJSONArray("data")
                ?: root.optJSONArray("items")
            if (array != null && array.length() > 0) {
                val firstObj = array.optJSONObject(0)
                if (firstObj != null && (firstObj.has("translations") || firstObj.has("languages"))) {
                    val nested = firstObj.optJSONObject("translations") ?: firstObj.optJSONObject("languages")
                    if (nested != null && nested.length() > 1) {
                        return "13-language/multi-language 'translations' blocks are not supported. Upload plain English MCQs instead."
                    }
                }
            }
        }
        return null
    }

    /**
     * Parses and validates an English-only Current Affairs MCQ JSON payload.
     */
    fun validateAndParseEnglishCaJson(
        jsonString: String,
        fallbackMonth: String,
        fallbackYear: String
    ): Result<EnglishCaUploadPreview> {
        val trimmed = jsonString.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please paste or upload an English Current Affairs JSON file."))
        }
        detectLegacyMultiLanguageJsonReason(trimmed)?.let { reason ->
            return Result.failure(IllegalArgumentException(reason))
        }

        return try {
            var targetMonth = fallbackMonth.trim().ifBlank { "October" }
            var targetYear = fallbackYear.trim().ifBlank { "2026" }
            var title = "$targetMonth $targetYear Current Affairs"

            val jsonArray: JSONArray = when {
                trimmed.startsWith("{") -> {
                    val rootObj = JSONObject(trimmed)
                    val explicitMonth = rootObj.optString("month", "").trim()
                    if (explicitMonth.isNotBlank()) {
                        monthNames.firstOrNull { it.equals(explicitMonth, ignoreCase = true) }
                            ?.let { targetMonth = it }
                    }
                    val explicitYear = rootObj.optString("year", "").trim()
                    if (explicitYear.matches(Regex("""20\d{2}"""))) {
                        targetYear = explicitYear
                    }
                    val rawTitle = rootObj.optString("title", "").trim()
                    if (rawTitle.isNotBlank()) {
                        title = rawTitle
                        if (explicitMonth.isBlank()) {
                            monthNames.firstOrNull { rawTitle.contains(it, ignoreCase = true) }
                                ?.let { targetMonth = it }
                        }
                        if (explicitYear.isBlank()) {
                            Regex("""\b(202\d|203\d)\b""").find(rawTitle)?.let { targetYear = it.value }
                        }
                    } else {
                        title = "$targetMonth $targetYear Current Affairs"
                    }

                    when {
                        rootObj.has("questions") -> rootObj.getJSONArray("questions")
                        rootObj.has("mcqs") -> rootObj.getJSONArray("mcqs")
                        rootObj.has("data") -> rootObj.getJSONArray("data")
                        rootObj.has("items") -> rootObj.getJSONArray("items")
                        else -> return Result.failure(
                            IllegalArgumentException("JSON object must contain a 'questions' or 'mcqs' array.")
                        )
                    }
                }
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> return Result.failure(
                    IllegalArgumentException("Invalid JSON format. Expected a JSON object or JSON array of English MCQs.")
                )
            }

            if (jsonArray.length() == 0) {
                return Result.failure(IllegalArgumentException("The JSON questions array is empty."))
            }

            val parsedQuestions = mutableListOf<Question>()
            val warnings = mutableListOf<String>()
            val optionLetters = listOf("A", "B", "C", "D", "E", "F")
            var nonEnglishStemCount = 0

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.optJSONObject(i) ?: continue
                if (obj.has("translations")) {
                    val tr = obj.optJSONObject("translations")
                    if (tr != null && tr.length() > 1) {
                        return Result.failure(
                            IllegalArgumentException("Question #${i + 1} contains multi-language 'translations'. Upload English-only MCQs.")
                        )
                    }
                }
                val qText = obj.optString("questionText", obj.optString("question", "")).trim()
                if (qText.isBlank()) {
                    warnings.add("Skipped item #${i + 1} with empty question text.")
                    continue
                }
                if (containsSignificantNonLatinLetters(qText)) {
                    nonEnglishStemCount++
                }

                val optionsMap = linkedMapOf<String, String>()
                if (obj.has("options")) {
                    when (val optRaw = obj.get("options")) {
                        is JSONArray -> {
                            for (idx in 0 until optRaw.length()) {
                                val letter = optionLetters.getOrElse(idx) { ('A' + idx).toString() }
                                val optVal = optRaw.optString(idx, "").trim()
                                if (optVal.isNotBlank()) optionsMap[letter] = optVal
                            }
                        }
                        is JSONObject -> {
                            val keys = optRaw.keys()
                            val ordered = mutableListOf<Pair<String, String>>()
                            while (keys.hasNext()) {
                                val rawKey = keys.next()
                                val normKey = rawKey.trim().uppercase(Locale.ROOT)
                                val valStr = optRaw.optString(rawKey, "").trim()
                                if (valStr.isNotBlank()) ordered.add(normKey to valStr)
                            }
                            ordered.sortedBy { it.first }.forEach { (k, v) -> optionsMap[k] = v }
                        }
                    }
                } else {
                    listOf("A", "B", "C", "D").forEach { key ->
                        val valStr = obj.optString("option$key", obj.optString(key, "")).trim()
                        if (valStr.isNotBlank()) optionsMap[key] = valStr
                    }
                }

                if (optionsMap.size < 2) {
                    return Result.failure(
                        IllegalArgumentException("Question #${i + 1} must provide at least 2 answer options (A–D).")
                    )
                }

                val explanation = obj.optString(
                    "explanation",
                    obj.optString("expl", obj.optString("note", ""))
                ).trim()

                var correctOption = obj.optString(
                    "correctOption",
                    obj.optString("correct_option", obj.optString("answer", obj.optString("correctAnswer", "")))
                ).trim().uppercase(Locale.ROOT)

                if (correctOption.length > 1) {
                    val matchedKey = optionsMap.entries.firstOrNull {
                        it.value.equals(correctOption, ignoreCase = true)
                    }?.key
                    correctOption = matchedKey ?: correctOption.first().toString()
                }
                if (correctOption.isBlank() && explanation.isNotBlank()) {
                    correctOption = optionsMap.filter { (_, text) ->
                        text.isNotBlank() && explanation.contains(text, ignoreCase = true)
                    }.maxByOrNull { it.value.length }?.key ?: "A"
                }
                if (!optionsMap.containsKey(correctOption)) {
                    correctOption = optionsMap.keys.firstOrNull() ?: "A"
                }

                val enLocalized = LocalizedQuestionContent(
                    question = qText,
                    options = LinkedHashMap(optionsMap),
                    explanation = explanation,
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code,
                    updatedAt = System.currentTimeMillis()
                )

                val qId = obj.optString("id", "").trim().ifBlank {
                    "ca-q-${targetMonth.lowercase(Locale.ROOT)}-$targetYear-${i + 1}-${UUID.randomUUID().toString().take(6)}"
                }

                parsedQuestions.add(
                    Question(
                        id = qId,
                        appId = SampleData.currentActiveAppId.value,
                        subjectId = "subj-current-affairs",
                        unitId = "",
                        topicId = "",
                        contentLevel = "SUBJECT",
                        subtopic = "$targetMonth $targetYear Current Affairs",
                        questionText = qText,
                        options = LinkedHashMap(optionsMap),
                        correctOption = correctOption,
                        explanation = explanation.ifBlank { null },
                        language = "English",
                        isVerified = true,
                        languages = mapOf("en" to enLocalized)
                    )
                )
            }

            if (parsedQuestions.isEmpty()) {
                return Result.failure(IllegalArgumentException("No valid English MCQs were found in the JSON."))
            }
            if (nonEnglishStemCount > parsedQuestions.size / 2) {
                return Result.failure(
                    IllegalArgumentException("Uploaded JSON appears to be non-English. Only English MCQ JSON is allowed here.")
                )
            }

            val setCount = parsedQuestions.chunked(10).size
            Result.success(
                EnglishCaUploadPreview(
                    title = title,
                    month = targetMonth,
                    year = targetYear,
                    questions = parsedQuestions,
                    setCount = setCount,
                    warnings = warnings
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Failed to parse English Current Affairs JSON: ${e.message}"))
        }
    }

    private fun containsSignificantNonLatinLetters(text: String): Boolean {
        val letters = text.filter { it.isLetter() }
        if (letters.isEmpty()) return false
        val nonBasicLatin = letters.count { ch -> ch.code > 0x024F }
        return nonBasicLatin > letters.length * 0.35
    }

    /**
     * Uploads English MCQs and prepares automatic draft translations in each target Exam App's
     * other 2 supported languages (`PENDING`, `isVerified = false`). Creates/updates an independent
     * [MonthlyCurrentAffairsModel] per Exam App so approvals and edits remain isolated per app.
     */
    suspend fun uploadEnglishCaAndAutoTranslateForApps(
        preview: EnglishCaUploadPreview,
        targetAppIds: List<String>,
        isActive: Boolean = true,
        startDate: String? = null,
        startTime: String = "00:00",
        endDate: String = "9999-12-31",
        endTime: String = "23:59",
        cardImageUrl: String? = null,
        pdfUrl: String = "",
        syncToCloud: Boolean = true,
        onProgress: ((String) -> Unit)? = null,
        translator: suspend (LocalizedQuestionContent, String) -> LocalizedQuestionContent = { en, lang ->
            EducationalTranslationEngine.generateAutoTranslationCheckedAsync(en, lang, markVerified = false)
        }
    ): Result<CaTranslationUploadOutcome> {
        val cleanTargets = targetAppIds
            .map { TenantAuthManager.normalizeInternalAppId(it) }
            .filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
            .distinct()
            .ifEmpty { listOf(TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)) }

        val finalStartDate = startDate?.takeIf { it.isNotBlank() }
            ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        val appOutcomes = mutableListOf<PerAppUploadOutcome>()

        for ((appIdx, cleanAppId) in cleanTargets.withIndex()) {
            val appLangs = getTargetTranslationLanguagesForApp(cleanAppId)
            val appName = SampleData.appsListState.firstOrNull {
                TenantAuthManager.normalizeInternalAppId(it.id) == cleanAppId || it.id == cleanAppId
            }?.shortName ?: cleanAppId

            onProgress?.invoke("Preparing translations for $appName (${appIdx + 1}/${cleanTargets.size})…")

            var pendingDrafts = 0
            var failedDrafts = 0
            val appQuestions = mutableListOf<Question>()

            for ((qIdx, baseQ) in preview.questions.withIndex()) {
                val enContent = baseQ.languages["en"] ?: LocalizedQuestionContent(
                    question = baseQ.questionText,
                    options = LinkedHashMap(baseQ.options),
                    explanation = baseQ.explanation.orEmpty(),
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code,
                    updatedAt = System.currentTimeMillis()
                )
                val perAppLangMap = linkedMapOf<String, LocalizedQuestionContent>(
                    "en" to enContent.copy(
                        isVerified = true,
                        translationStatus = TranslationWorkflowStatus.APPROVED.code
                    )
                )

                for (langCode in appLangs) {
                    val translated = runCatching { translator(enContent, langCode) }
                        .getOrElse { err ->
                            LocalizedQuestionContent(
                                isVerified = false,
                                translationStatus = TranslationWorkflowStatus.FAILED.code,
                                errorMessage = err.message ?: "Translation failed",
                                updatedAt = System.currentTimeMillis()
                            )
                        }
                    val normalizedDraft = if (translated.resolvedStatus() == TranslationWorkflowStatus.FAILED ||
                        translated.question.isBlank() ||
                        translated.options.isEmpty()
                    ) {
                        failedDrafts++
                        translated.copy(
                            isVerified = false,
                            translationStatus = TranslationWorkflowStatus.FAILED.code
                        )
                    } else {
                        pendingDrafts++
                        translated.copy(
                            isVerified = false,
                            translationStatus = TranslationWorkflowStatus.PENDING.code
                        )
                    }
                    perAppLangMap[langCode] = normalizedDraft
                }

                // Isolate question per Exam App
                val editionIdForApp = "ca-${cleanAppId}-${preview.month.lowercase(Locale.ROOT)}-${preview.year}"
                val scopedQId = "${baseQ.id}-${cleanAppId.takeLast(8)}"
                appQuestions.add(
                    baseQ.copy(
                        id = scopedQId,
                        appId = cleanAppId,
                        unitId = editionIdForApp,
                        isVerified = true,
                        language = "English",
                        languages = perAppLangMap,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }

            val existingEdition = findAppSpecificEdition(cleanAppId, preview.month, preview.year)
            val setOffset = existingEdition?.sets?.size ?: 0
            val editionId = existingEdition?.id ?: "ca-${cleanAppId}-${preview.month.lowercase(Locale.ROOT)}-${preview.year}"

            val newSets = appQuestions.chunked(10).mapIndexed { idx, chunk ->
                val setIndex = setOffset + idx + 1
                val setId = "ca-set-${preview.month.lowercase(Locale.ROOT)}-${preview.year}-$setIndex"
                val qNumStart = idx * 10 + 1
                val qNumEnd = qNumStart + chunk.size - 1
                val taggedQuestions = chunk.map { q ->
                    q.copy(
                        unitId = editionId,
                        topicId = setId,
                        setName = "Set $setIndex (Q$qNumStart – Q$qNumEnd)"
                    )
                }
                MonthlyMcqSetModel(
                    id = setId,
                    title = "Set $setIndex (Q$qNumStart – Q$qNumEnd)",
                    month = preview.month,
                    year = preview.year,
                    questions = taggedQuestions
                )
            }

            val finalSets = if (existingEdition != null) existingEdition.sets + newSets else newSets
            val mergedModel = if (existingEdition != null) {
                existingEdition.copy(
                    appId = cleanAppId,
                    mappedAppIds = listOf(cleanAppId),
                    title = preview.title.ifBlank { existingEdition.title },
                    sets = finalSets,
                    isActive = isActive,
                    startDate = finalStartDate,
                    startTime = startTime,
                    endDate = endDate,
                    endTime = endTime,
                    cardImageUrl = cardImageUrl?.takeIf { it.isNotBlank() } ?: existingEdition.cardImageUrl,
                    pdfUrl = pdfUrl.takeIf { it.isNotBlank() } ?: existingEdition.pdfUrl,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                MonthlyCurrentAffairsModel(
                    id = editionId,
                    appId = cleanAppId,
                    mappedAppIds = listOf(cleanAppId),
                    month = preview.month,
                    year = preview.year,
                    title = preview.title,
                    sets = finalSets,
                    isActive = isActive,
                    startDate = finalStartDate,
                    startTime = startTime,
                    endDate = endDate,
                    endTime = endTime,
                    cardImageUrl = cardImageUrl.orEmpty(),
                    pdfUrl = pdfUrl
                )
            }

            SampleData.upsertMonthlyCurrentAffairsLocalOnly(mergedModel)

            var cloudSynced = false
            var cloudErr: String? = null
            if (syncToCloud) {
                val res = FirebaseSyncManager.syncMonthlyCurrentAffairsToFirestoreAndAwait(mergedModel)
                cloudSynced = res.isSuccess
                cloudErr = res.exceptionOrNull()?.message
            }

            appOutcomes.add(
                PerAppUploadOutcome(
                    appId = cleanAppId,
                    editionId = mergedModel.id,
                    translatedLanguages = appLangs,
                    pendingDrafts = pendingDrafts,
                    failedDrafts = failedDrafts,
                    cloudSynced = cloudSynced,
                    cloudError = cloudErr
                )
            )
        }

        return Result.success(
            CaTranslationUploadOutcome(
                totalQuestionsUploaded = preview.questions.size,
                appOutcomes = appOutcomes
            )
        )
    }

    fun findAppSpecificEdition(appId: String, month: String, year: String): MonthlyCurrentAffairsModel? {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        return SampleData.monthlyCurrentAffairsState.firstOrNull { edition ->
            val edCleanApp = TenantAuthManager.normalizeInternalAppId(edition.appId)
            val isOwnedByApp = edition.appId == appId ||
                edCleanApp == cleanAppId ||
                (edition.mappedAppIds.size == 1 &&
                    TenantAuthManager.normalizeInternalAppId(edition.mappedAppIds.first()) == cleanAppId)
            isOwnedByApp &&
                edition.month.equals(month, ignoreCase = true) &&
                edition.year == year
        }
    }

    fun getEditionsForAdminApp(appId: String): List<MonthlyCurrentAffairsModel> {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val matching = SampleData.monthlyCurrentAffairsState.filter { edition ->
            val edClean = TenantAuthManager.normalizeInternalAppId(edition.appId)
            edition.appId == appId ||
                edClean == cleanAppId ||
                edition.mappedAppIds.any {
                    it.equals("ALL", ignoreCase = true) ||
                        it == appId ||
                        TenantAuthManager.normalizeInternalAppId(it) == cleanAppId
                }
        }
        return CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(matching)
    }

    /**
     * Ensures when an edition has shared `"ALL"` origin, editing/approving a translation for [appId]
     * clones an independent per-app copy first so no other Exam App is ever mutated!
     */
    private fun materializeIndependentEditionForApp(
        appId: String,
        sourceEdition: MonthlyCurrentAffairsModel
    ): MonthlyCurrentAffairsModel {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val alreadyAppOwned = !sourceEdition.mappedAppIds.any { it.equals("ALL", ignoreCase = true) } &&
            sourceEdition.mappedAppIds.size == 1 &&
            TenantAuthManager.normalizeInternalAppId(sourceEdition.mappedAppIds.first()) == cleanAppId &&
            TenantAuthManager.normalizeInternalAppId(sourceEdition.appId) == cleanAppId
        if (alreadyAppOwned) return sourceEdition

        val existingDedicated = findAppSpecificEdition(cleanAppId, sourceEdition.month, sourceEdition.year)
        if (existingDedicated != null && existingDedicated.id != sourceEdition.id) {
            return existingDedicated
        }

        val clonedEditionId = "ca-${cleanAppId}-${sourceEdition.month.lowercase(Locale.ROOT)}-${sourceEdition.year}"
        val clonedSets = sourceEdition.sets.map { set ->
            set.copy(
                questions = set.questions.map { q ->
                    q.copy(
                        appId = cleanAppId,
                        unitId = clonedEditionId,
                        languages = LinkedHashMap(q.languages)
                    )
                }
            )
        }
        return sourceEdition.copy(
            id = clonedEditionId,
            appId = cleanAppId,
            mappedAppIds = listOf(cleanAppId),
            sets = clonedSets,
            updatedAt = System.currentTimeMillis()
        )
    }

    /**
     * Edits a question's translation for a single Exam App and resets its status to `PENDING`
     * (`isVerified = false`) so Admin must explicitly verify & re-approve before students see the edit.
     */
    suspend fun editQuestionTranslationForApp(
        appId: String,
        editionId: String,
        setId: String,
        questionId: String,
        languageCode: String,
        updatedContent: LocalizedQuestionContent,
        syncToCloud: Boolean = true
    ): Result<MonthlyCurrentAffairsModel> {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        val source = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))
        val edition = materializeIndependentEditionForApp(appId, source)

        val enUpdated = normLang == "en"
        val savedEntry = updatedContent.copy(
            isVerified = enUpdated,
            translationStatus = if (enUpdated) {
                TranslationWorkflowStatus.APPROVED.code
            } else {
                TranslationWorkflowStatus.PENDING.code
            },
            errorMessage = "",
            rejectionReason = "",
            updatedAt = System.currentTimeMillis()
        )

        return updateQuestionEntryInEdition(
            edition = edition,
            setId = setId,
            questionId = questionId,
            languageCode = normLang,
            newEntry = savedEntry,
            auditAction = "EDIT_CA_TRANSLATION",
            details = "Edited $normLang draft for $questionId in ${edition.appId}",
            syncToCloud = syncToCloud
        )
    }

    /**
     * Validates and approves a question translation independently for [appId].
     */
    suspend fun approveQuestionTranslationForApp(
        appId: String,
        editionId: String,
        setId: String,
        questionId: String,
        languageCode: String,
        editedContent: LocalizedQuestionContent? = null,
        syncToCloud: Boolean = true
    ): Result<MonthlyCurrentAffairsModel> {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        val source = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))
        val edition = materializeIndependentEditionForApp(appId, source)

        val targetSet = edition.sets.firstOrNull { it.id == setId }
            ?: return Result.failure(IllegalArgumentException("Set '$setId' not found."))
        val targetQ = targetSet.questions.firstOrNull { it.id == questionId }
            ?: return Result.failure(IllegalArgumentException("Question '$questionId' not found."))

        val enSource = targetQ.languages["en"] ?: LocalizedQuestionContent(
            question = targetQ.questionText,
            options = targetQ.options,
            explanation = targetQ.explanation.orEmpty(),
            isVerified = true,
            translationStatus = TranslationWorkflowStatus.APPROVED.code
        )
        val candidate = editedContent ?: targetQ.languages[normLang]
            ?: return Result.failure(IllegalArgumentException("No $normLang translation exists to approve."))

        if (normLang != "en") {
            val validation = MultilingualExamManager.validateLocalizedQuestionEntry(normLang, candidate, enSource)
            if (!validation.isValid) {
                return Result.failure(IllegalArgumentException(validation.errorMessage))
            }
        }

        val approvedEntry = candidate.copy(
            isVerified = true,
            translationStatus = TranslationWorkflowStatus.APPROVED.code,
            errorMessage = "",
            rejectionReason = "",
            updatedAt = System.currentTimeMillis()
        )

        return updateQuestionEntryInEdition(
            edition = edition,
            setId = setId,
            questionId = questionId,
            languageCode = normLang,
            newEntry = approvedEntry,
            auditAction = "APPROVE_CA_TRANSLATION",
            details = "Approved $normLang translation for $questionId in ${edition.appId}",
            syncToCloud = syncToCloud
        )
    }

    /**
     * Rejects a question translation independently for [appId] and hides it from students.
     */
    suspend fun rejectQuestionTranslationForApp(
        appId: String,
        editionId: String,
        setId: String,
        questionId: String,
        languageCode: String,
        reason: String = "Translation needs revision",
        syncToCloud: Boolean = true
    ): Result<MonthlyCurrentAffairsModel> {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        if (normLang == "en") {
            return Result.failure(IllegalArgumentException("Primary English source cannot be rejected."))
        }
        val source = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))
        val edition = materializeIndependentEditionForApp(appId, source)

        val targetSet = edition.sets.firstOrNull { it.id == setId }
            ?: return Result.failure(IllegalArgumentException("Set '$setId' not found."))
        val targetQ = targetSet.questions.firstOrNull { it.id == questionId }
            ?: return Result.failure(IllegalArgumentException("Question '$questionId' not found."))

        val existing = targetQ.languages[normLang] ?: LocalizedQuestionContent()
        val rejectedEntry = existing.copy(
            isVerified = false,
            translationStatus = TranslationWorkflowStatus.REJECTED.code,
            rejectionReason = reason.trim().ifBlank { "Translation needs revision" },
            updatedAt = System.currentTimeMillis()
        )

        return updateQuestionEntryInEdition(
            edition = edition,
            setId = setId,
            questionId = questionId,
            languageCode = normLang,
            newEntry = rejectedEntry,
            auditAction = "REJECT_CA_TRANSLATION",
            details = "Rejected $normLang translation for $questionId in ${edition.appId}",
            syncToCloud = syncToCloud
        )
    }

    /**
     * Re-runs auto-translation for a single question translation in [appId] and leaves it as `PENDING`.
     */
    suspend fun retranslateQuestionForApp(
        appId: String,
        editionId: String,
        setId: String,
        questionId: String,
        languageCode: String,
        syncToCloud: Boolean = true,
        translator: suspend (LocalizedQuestionContent, String) -> LocalizedQuestionContent = { en, lang ->
            EducationalTranslationEngine.generateAutoTranslationCheckedAsync(en, lang, markVerified = false)
        }
    ): Result<MonthlyCurrentAffairsModel> {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        if (normLang == "en") {
            return Result.failure(IllegalArgumentException("English is already the primary source."))
        }
        val source = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))
        val edition = materializeIndependentEditionForApp(appId, source)
        val targetSet = edition.sets.firstOrNull { it.id == setId }
            ?: return Result.failure(IllegalArgumentException("Set '$setId' not found."))
        val targetQ = targetSet.questions.firstOrNull { it.id == questionId }
            ?: return Result.failure(IllegalArgumentException("Question '$questionId' not found."))

        val enSource = targetQ.languages["en"] ?: LocalizedQuestionContent(
            question = targetQ.questionText,
            options = targetQ.options,
            explanation = targetQ.explanation.orEmpty(),
            isVerified = true,
            translationStatus = TranslationWorkflowStatus.APPROVED.code
        )
        val regenerated = runCatching { translator(enSource, normLang) }
            .getOrElse { err ->
                LocalizedQuestionContent(
                    isVerified = false,
                    translationStatus = TranslationWorkflowStatus.FAILED.code,
                    errorMessage = err.message ?: "Translation failed",
                    updatedAt = System.currentTimeMillis()
                )
            }
        val draftEntry = if (regenerated.resolvedStatus() == TranslationWorkflowStatus.FAILED ||
            regenerated.question.isBlank()
        ) {
            regenerated.copy(isVerified = false, translationStatus = TranslationWorkflowStatus.FAILED.code)
        } else {
            regenerated.copy(isVerified = false, translationStatus = TranslationWorkflowStatus.PENDING.code)
        }

        return updateQuestionEntryInEdition(
            edition = edition,
            setId = setId,
            questionId = questionId,
            languageCode = normLang,
            newEntry = draftEntry,
            auditAction = "RETRANSLATE_CA_QUESTION",
            details = "Auto-prepared $normLang translation for $questionId in ${edition.appId}",
            syncToCloud = syncToCloud
        )
    }

    /**
     * Auto-prepares missing/failed translations for all questions in an edition's target language.
     */
    suspend fun autoTranslateMissingForAppEdition(
        appId: String,
        editionId: String,
        languageCode: String,
        syncToCloud: Boolean = true,
        translator: suspend (LocalizedQuestionContent, String) -> LocalizedQuestionContent = { en, lang ->
            EducationalTranslationEngine.generateAutoTranslationCheckedAsync(en, lang, markVerified = false)
        }
    ): Result<Int> {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        val source = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))
        val edition = materializeIndependentEditionForApp(appId, source)
        var preparedCount = 0

        val updatedSets = edition.sets.map { set ->
            val updatedQuestions = set.questions.map { q ->
                val existing = q.languages[normLang]
                val needsDraft = existing == null ||
                    existing.question.isBlank() ||
                    existing.resolvedStatus() == TranslationWorkflowStatus.FAILED
                if (!needsDraft) {
                    q
                } else {
                    val enSource = q.languages["en"] ?: LocalizedQuestionContent(
                        question = q.questionText,
                        options = q.options,
                        explanation = q.explanation.orEmpty(),
                        isVerified = true,
                        translationStatus = TranslationWorkflowStatus.APPROVED.code
                    )
                    val draft = runCatching { translator(enSource, normLang) }.getOrElse {
                        LocalizedQuestionContent(
                            isVerified = false,
                            translationStatus = TranslationWorkflowStatus.FAILED.code,
                            errorMessage = it.message ?: "Translation failed",
                            updatedAt = System.currentTimeMillis()
                        )
                    }
                    if (draft.resolvedStatus() != TranslationWorkflowStatus.FAILED && draft.question.isNotBlank()) {
                        preparedCount++
                    }
                    val nextMap = LinkedHashMap(q.languages)
                    nextMap["en"] = enSource
                    nextMap[normLang] = draft.copy(
                        isVerified = false,
                        translationStatus = if (draft.question.isBlank()) {
                            TranslationWorkflowStatus.FAILED.code
                        } else {
                            TranslationWorkflowStatus.PENDING.code
                        }
                    )
                    q.copy(languages = nextMap, updatedAt = System.currentTimeMillis())
                }
            }
            set.copy(questions = updatedQuestions)
        }

        val updatedEdition = edition.copy(sets = updatedSets, updatedAt = System.currentTimeMillis())
        persistEdition(updatedEdition, syncToCloud, "AUTO_TRANSLATE_CA_EDITION", "Prepared $preparedCount $normLang drafts")
        return Result.success(preparedCount)
    }

    /**
     * Validates and batch-approves all valid non-rejected drafts for [languageCode] in [appId]'s edition.
     */
    suspend fun approveAllValidTranslationsForAppEdition(
        appId: String,
        editionId: String,
        languageCode: String,
        syncToCloud: Boolean = true
    ): Result<BatchApproveSummary> {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        val source = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))
        val edition = materializeIndependentEditionForApp(appId, source)

        var approvedCount = 0
        var skippedCount = 0
        val errors = mutableListOf<String>()

        val updatedSets = edition.sets.map { set ->
            val updatedQuestions = set.questions.map { q ->
                val enSource = q.languages["en"] ?: LocalizedQuestionContent(
                    question = q.questionText,
                    options = q.options,
                    explanation = q.explanation.orEmpty(),
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code
                )
                val entry = q.languages[normLang]
                if (entry == null || entry.question.isBlank()) {
                    skippedCount++
                    q
                } else if (entry.resolvedStatus() == TranslationWorkflowStatus.APPROVED && entry.isVerified) {
                    q
                } else {
                    val check = MultilingualExamManager.validateLocalizedQuestionEntry(normLang, entry, enSource)
                    if (!check.isValid) {
                        skippedCount++
                        errors.add("${q.id}: ${check.errorMessage}")
                        q
                    } else {
                        approvedCount++
                        val nextMap = LinkedHashMap(q.languages)
                        nextMap["en"] = enSource
                        nextMap[normLang] = entry.copy(
                            isVerified = true,
                            translationStatus = TranslationWorkflowStatus.APPROVED.code,
                            errorMessage = "",
                            rejectionReason = "",
                            updatedAt = System.currentTimeMillis()
                        )
                        q.copy(languages = nextMap, updatedAt = System.currentTimeMillis())
                    }
                }
            }
            set.copy(questions = updatedQuestions)
        }

        val updatedEdition = edition.copy(sets = updatedSets, updatedAt = System.currentTimeMillis())
        persistEdition(updatedEdition, syncToCloud, "BATCH_APPROVE_CA_TRANSLATION", "Approved $approvedCount $normLang translations")
        return Result.success(BatchApproveSummary(approvedCount, skippedCount, errors))
    }

    suspend fun approveQuestionsPageForAppEdition(
        appId: String,
        editionId: String,
        questionIds: List<String>,
        languageCode: String,
        syncToCloud: Boolean = true
    ): Result<BatchApproveSummary> {
        val idSet = questionIds.toSet()
        if (idSet.isEmpty()) return Result.success(BatchApproveSummary(0, 0))
        val normLang = normalizeTranslationLanguageCode(languageCode)
        val source = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))
        val edition = materializeIndependentEditionForApp(appId, source)

        var approvedCount = 0
        var skippedCount = 0
        val errors = mutableListOf<String>()

        val updatedSets = edition.sets.map { set ->
            val updatedQuestions = set.questions.map { q ->
                if (q.id !in idSet) return@map q
                val enSource = q.languages["en"] ?: LocalizedQuestionContent(
                    question = q.questionText,
                    options = q.options,
                    explanation = q.explanation.orEmpty(),
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code
                )
                val entry = q.languages[normLang]
                if (entry == null || entry.question.isBlank()) {
                    skippedCount++
                    q
                } else if (entry.resolvedStatus() == TranslationWorkflowStatus.APPROVED && entry.isVerified) {
                    q
                } else {
                    val check = MultilingualExamManager.validateLocalizedQuestionEntry(normLang, entry, enSource)
                    if (!check.isValid) {
                        skippedCount++
                        errors.add("${q.id}: ${check.errorMessage}")
                        q
                    } else {
                        approvedCount++
                        val nextMap = LinkedHashMap(q.languages)
                        nextMap["en"] = enSource
                        nextMap[normLang] = entry.copy(
                            isVerified = true,
                            translationStatus = TranslationWorkflowStatus.APPROVED.code,
                            errorMessage = "",
                            rejectionReason = "",
                            updatedAt = System.currentTimeMillis()
                        )
                        TranslationMemoryAndGlossaryManager.recordMemory(
                            enSource.question,
                            entry.question,
                            normLang,
                            "${edition.appId}:Current Affairs",
                            isAdminApproved = true
                        )
                        TranslationHistoryManager.recordVersion(
                            contentId = q.id,
                            contentType = TranslationContentType.CA_MCQ,
                            examAppId = edition.appId,
                            targetLang = normLang,
                            titleOrQuestion = entry.question,
                            optionsSnapshot = entry.options,
                            explanationOrSummary = entry.explanation,
                            translationStatus = TranslationWorkflowStatus.APPROVED,
                            approvalStatus = "APPROVED",
                            verifiedBy = "Admin",
                            changeSummary = "Page bulk approval"
                        )
                        q.copy(languages = nextMap, updatedAt = System.currentTimeMillis())
                    }
                }
            }
            set.copy(questions = updatedQuestions)
        }

        val updatedEdition = edition.copy(sets = updatedSets, updatedAt = System.currentTimeMillis())
        persistEdition(updatedEdition, syncToCloud, "PAGE_APPROVE_CA_TRANSLATION", "Approved $approvedCount $normLang translations on page")
        return Result.success(BatchApproveSummary(approvedCount, skippedCount, errors))
    }

    suspend fun autoTranslateCaQuestionAndSave(
        questionId: String,
        targetLanguageCode: String,
        syncToCloud: Boolean = true
    ): Result<Question> {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        val edition = SampleData.monthlyCurrentAffairsState.firstOrNull { ed ->
            ed.sets.any { set -> set.questions.any { it.id == questionId } }
        } ?: return Result.failure(IllegalArgumentException("CA question '$questionId' not found"))
        val set = edition.sets.first { s -> s.questions.any { it.id == questionId } }
        val res = retranslateQuestionForApp(
            appId = edition.appId,
            editionId = edition.id,
            setId = set.id,
            questionId = questionId,
            languageCode = normLang,
            syncToCloud = syncToCloud
        )
        return res.mapCatching { updatedEd ->
            val updatedQ = updatedEd.sets.flatMap { it.questions }.first { it.id == questionId }
            val entry = updatedQ.languages[normLang]
            if (entry?.resolvedStatus() == TranslationWorkflowStatus.FAILED) {
                throw IllegalStateException(entry.resolvedErrorMessage.ifBlank { "Translation failed" })
            }
            updatedQ
        }
    }

    private suspend fun updateQuestionEntryInEdition(
        edition: MonthlyCurrentAffairsModel,
        setId: String,
        questionId: String,
        languageCode: String,
        newEntry: LocalizedQuestionContent,
        auditAction: String,
        details: String,
        syncToCloud: Boolean
    ): Result<MonthlyCurrentAffairsModel> {
        var found = false
        val updatedSets = edition.sets.map { set ->
            if (set.id != setId) {
                set
            } else {
                set.copy(
                    questions = set.questions.map { q ->
                        if (q.id != questionId) {
                            q
                        } else {
                            found = true
                            val nextMap = LinkedHashMap(q.languages)
                            val enEntry = nextMap["en"] ?: LocalizedQuestionContent(
                                question = q.questionText,
                                options = q.options,
                                explanation = q.explanation.orEmpty(),
                                isVerified = true,
                                translationStatus = TranslationWorkflowStatus.APPROVED.code
                            )
                            nextMap["en"] = enEntry
                            nextMap[languageCode] = newEntry
                            val updatedQ = q.copy(
                                languages = nextMap,
                                updatedAt = System.currentTimeMillis()
                            )
                            if (languageCode != "en") {
                                val status = newEntry.resolvedStatus()
                                if (status == TranslationWorkflowStatus.APPROVED) {
                                    TranslationMemoryAndGlossaryManager.recordMemory(
                                        enEntry.question,
                                        newEntry.question,
                                        languageCode,
                                        "${edition.appId}:Current Affairs",
                                        isAdminApproved = true
                                    )
                                }
                                TranslationHistoryManager.recordVersion(
                                    contentId = q.id,
                                    contentType = TranslationContentType.CA_MCQ,
                                    examAppId = edition.appId,
                                    targetLang = languageCode,
                                    titleOrQuestion = newEntry.question,
                                    optionsSnapshot = newEntry.options,
                                    explanationOrSummary = newEntry.explanation,
                                    translationStatus = status,
                                    approvalStatus = if (status == TranslationWorkflowStatus.APPROVED) "APPROVED" else status.code,
                                    verifiedBy = if (auditAction.contains("APPROVE") || auditAction.contains("EDIT") || auditAction.contains("REJECT")) "Admin" else "",
                                    changeSummary = details,
                                    errorMessage = newEntry.resolvedErrorMessage
                                )
                            }
                            if (languageCode == "en") {
                                updatedQ.copy(
                                    questionText = newEntry.question,
                                    options = LinkedHashMap(newEntry.options),
                                    explanation = newEntry.explanation.ifBlank { null }
                                )
                            } else {
                                updatedQ
                            }
                        }
                    }
                )
            }
        }
        if (!found) {
            return Result.failure(IllegalArgumentException("Question '$questionId' not found in set '$setId'."))
        }

        val updatedEdition = edition.copy(
            sets = updatedSets,
            updatedAt = System.currentTimeMillis()
        )
        persistEdition(updatedEdition, syncToCloud, auditAction, details)
        return Result.success(updatedEdition)
    }

    // =========================================================================
    // MASTER ENGLISH + MEDIUM-WISE TRANSLATION & SELECTIVE APP PUBLISHING
    // =========================================================================

    data class MediumTranslationOutcome(
        val edition: MonthlyCurrentAffairsModel,
        val translatedCount: Int,
        val preservedManualCount: Int,
        val failedCount: Int
    )

    data class MediumPublishOutcome(
        val masterEdition: MonthlyCurrentAffairsModel,
        val languageCode: String,
        val publishedAppIds: List<String>,
        val skippedIncompatibleAppIds: List<String>
    )

    /**
     * Saves or updates the Master English Practice MCQ compilation for a given month/year.
     * Preserves any existing medium translations and publishing states on the master record.
     */
    suspend fun saveMasterEnglishCaCompilation(
        preview: EnglishCaUploadPreview,
        isActive: Boolean = true,
        startDate: String? = null,
        startTime: String = "00:00",
        endDate: String = "9999-12-31",
        endTime: String = "23:59",
        cardImageUrl: String? = null,
        pdfUrl: String = "",
        syncToCloud: Boolean = false
    ): Result<MonthlyCurrentAffairsModel> {
        val masterId = "ca-master-${preview.month.lowercase(Locale.ROOT)}-${preview.year}"
        val existing = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == masterId }
        val finalStartDate = startDate?.takeIf { it.isNotBlank() }
            ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val setOffset = existing?.sets?.size ?: 0
        val newSets = preview.questions.chunked(10).mapIndexed { idx, chunk ->
            val setIndex = setOffset + idx + 1
            val setId = "ca-set-${preview.month.lowercase(Locale.ROOT)}-${preview.year}-$setIndex"
            val qNumStart = idx * 10 + 1
            val qNumEnd = qNumStart + chunk.size - 1
            val taggedQuestions = chunk.map { q ->
                val enEntry = q.languages["en"] ?: LocalizedQuestionContent(
                    question = q.questionText,
                    options = LinkedHashMap(q.options),
                    explanation = q.explanation.orEmpty(),
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code,
                    updatedAt = System.currentTimeMillis()
                )
                q.copy(
                    appId = "ALL",
                    unitId = masterId,
                    topicId = setId,
                    setName = "Set $setIndex (Q$qNumStart – Q$qNumEnd)",
                    isVerified = true,
                    language = "English",
                    languages = mapOf("en" to enEntry),
                    updatedAt = System.currentTimeMillis()
                )
            }
            MonthlyMcqSetModel(
                id = setId,
                title = "Set $setIndex (Q$qNumStart – Q$qNumEnd)",
                month = preview.month,
                year = preview.year,
                questions = taggedQuestions
            )
        }
        val finalSets = if (existing != null) existing.sets + newSets else newSets
        val now = System.currentTimeMillis()
        val masterModel = if (existing != null) {
            existing.copy(
                title = preview.title.ifBlank { existing.title },
                sets = finalSets,
                isActive = isActive,
                startDate = finalStartDate,
                startTime = startTime,
                endDate = endDate,
                endTime = endTime,
                cardImageUrl = cardImageUrl?.takeIf { it.isNotBlank() } ?: existing.cardImageUrl,
                pdfUrl = pdfUrl.ifBlank { existing.pdfUrl },
                updatedAt = now
            )
        } else {
            MonthlyCurrentAffairsModel(
                id = masterId,
                appId = "ALL",
                mappedAppIds = emptyList(),
                month = preview.month,
                year = preview.year,
                title = preview.title,
                sets = finalSets,
                isActive = isActive,
                startDate = finalStartDate,
                startTime = startTime,
                endDate = endDate,
                endTime = endTime,
                cardImageUrl = cardImageUrl.orEmpty(),
                pdfUrl = pdfUrl,
                updatedAt = now
            )
        }
        persistEdition(masterModel, syncToCloud, "SAVE_MASTER_CA_ENGLISH", "Saved master English CA MCQs (${preview.questions.size} Qs)")
        ContentFileRegistryEngine.notifyRegistryChanged()
        return Result.success(masterModel)
    }

    /**
     * Translates a Master (or App) Monthly Current Affairs MCQ edition into a single selected medium.
     * Never auto-publishes. When [preserveManualEdits] is true, existing manually edited questions
     * are preserved intact.
     */
    suspend fun translateCaCompilationIntoMedium(
        editionId: String,
        targetLanguageCode: String,
        preserveManualEdits: Boolean = true,
        syncToCloud: Boolean = false,
        translator: suspend (LocalizedQuestionContent, String) -> LocalizedQuestionContent = { en, lang ->
            EducationalTranslationEngine.generateAutoTranslationCheckedAsync(en, lang, markVerified = false)
        }
    ): Result<MediumTranslationOutcome> {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (normLang.isBlank() || normLang == "en") {
            return Result.failure(IllegalArgumentException("Please select a non-English target language."))
        }
        val edition = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))

        var translatedCount = 0
        var preservedManualCount = 0
        var failedCount = 0

        val updatedSets = edition.sets.map { set ->
            val updatedQuestions = set.questions.map { q ->
                val enSource = q.languages["en"] ?: LocalizedQuestionContent(
                    question = q.questionText,
                    options = LinkedHashMap(q.options),
                    explanation = q.explanation.orEmpty(),
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code,
                    updatedAt = System.currentTimeMillis()
                )
                val existingEntry = q.languages[normLang]
                if (preserveManualEdits && existingEntry != null &&
                    (existingEntry.isManualOverride || existingEntry.translationOrigin.equals("MANUAL", ignoreCase = true)) &&
                    existingEntry.question.isNotBlank()
                ) {
                    preservedManualCount++
                    return@map q
                }

                val generated = runCatching { translator(enSource, normLang) }
                    .getOrElse { err ->
                        LocalizedQuestionContent(
                            isVerified = false,
                            translationStatus = TranslationWorkflowStatus.FAILED.code,
                            errorMessage = err.message ?: "Translation failed",
                            updatedAt = System.currentTimeMillis()
                        )
                    }
                val isFailed = generated.resolvedStatus() == TranslationWorkflowStatus.FAILED ||
                    generated.question.isBlank() ||
                    generated.options.isEmpty()
                val stored = if (isFailed) {
                    failedCount++
                    generated.copy(
                        isVerified = false,
                        translationStatus = TranslationWorkflowStatus.FAILED.code,
                        translationOrigin = "AUTO",
                        isManualOverride = false
                    )
                } else {
                    translatedCount++
                    generated.copy(
                        isVerified = false,
                        translationStatus = TranslationWorkflowStatus.PENDING.code,
                        translationOrigin = "AUTO",
                        isManualOverride = false
                    )
                }
                val nextMap = LinkedHashMap(q.languages)
                nextMap["en"] = enSource
                nextMap[normLang] = stored
                q.copy(languages = nextMap, updatedAt = System.currentTimeMillis())
            }
            set.copy(questions = updatedQuestions)
        }

        val now = System.currentTimeMillis()
        val prevVer = edition.languageVersions[normLang]
        val nextVer = com.example.model.CaMediumVersionState(
            languageCode = normLang,
            isReady = failedCount == 0 && (translatedCount + preservedManualCount) > 0,
            isManuallyEdited = prevVer?.isManuallyEdited == true || preservedManualCount > 0,
            isPublished = prevVer?.isPublished ?: false,
            publishedAppIds = prevVer?.publishedAppIds.orEmpty(),
            updatedAt = now
        )
        val updatedVersions = edition.languageVersions.toMutableMap().apply {
            put(normLang, nextVer)
        }
        val updatedEdition = edition.copy(
            sets = updatedSets,
            languageVersions = updatedVersions,
            updatedAt = now
        )
        persistEdition(updatedEdition, syncToCloud, "TRANSLATE_CA_MEDIUM", "Translated ${edition.id} into $normLang")
        ContentFileRegistryEngine.notifyRegistryChanged()
        return Result.success(
            MediumTranslationOutcome(
                edition = updatedEdition,
                translatedCount = translatedCount,
                preservedManualCount = preservedManualCount,
                failedCount = failedCount
            )
        )
    }

    /**
     * Saves Admin's manual translation correction for a single question and language version
     * independently, preserving the English master and marking `isManualOverride = true`.
     */
    suspend fun updateManualCaTranslation(
        editionId: String,
        setId: String,
        questionId: String,
        languageCode: String,
        editedQuestion: String,
        editedOptions: Map<String, String>,
        editedExplanation: String,
        syncToCloud: Boolean = false
    ): Result<MonthlyCurrentAffairsModel> {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        if (normLang.isBlank() || normLang == "en") {
            return Result.failure(IllegalArgumentException("Use English master upload to change English source."))
        }
        val edition = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))

        val cleanQ = editedQuestion.trim()
        val cleanOpts = LinkedHashMap<String, String>().apply {
            editedOptions.forEach { (k, v) -> if (v.isNotBlank()) put(k.trim().uppercase(Locale.ROOT), v.trim()) }
        }
        if (cleanQ.isBlank() || cleanOpts.size < 2) {
            return Result.failure(IllegalArgumentException("Translated question and at least 2 options are required."))
        }
        val now = System.currentTimeMillis()
        val manualEntry = LocalizedQuestionContent(
            question = cleanQ,
            options = cleanOpts,
            explanation = editedExplanation.trim(),
            isVerified = true,
            translationStatus = TranslationWorkflowStatus.APPROVED.code,
            translationOrigin = "MANUAL",
            isManualOverride = true,
            updatedAt = now
        )
        val res = updateQuestionEntryInEdition(
            edition = edition,
            setId = setId,
            questionId = questionId,
            languageCode = normLang,
            newEntry = manualEntry,
            auditAction = "MANUAL_EDIT_CA_TRANSLATION",
            details = "Manually edited $normLang translation for $questionId",
            syncToCloud = syncToCloud
        )
        return res.map { updatedEd ->
            val prevVer = updatedEd.languageVersions[normLang]
            val nextVer = (prevVer ?: com.example.model.CaMediumVersionState(languageCode = normLang)).copy(
                isReady = true,
                isManuallyEdited = true,
                updatedAt = now
            )
            val withVer = updatedEd.copy(
                languageVersions = updatedEd.languageVersions.toMutableMap().apply { put(normLang, nextVer) },
                updatedAt = now
            )
            persistEdition(withVer, syncToCloud, "MANUAL_EDIT_CA_TRANSLATION", "Updated $normLang version state")
            ContentFileRegistryEngine.notifyRegistryChanged()
            withVer
        }
    }

    /**
     * Publishes a completed, verified medium translation of a Monthly Current Affairs MCQ edition
     * ONLY to explicitly selected, language-compatible apps. Rejects incompatible apps and never
     * overwrites existing published language versions.
     */
    suspend fun publishCaMediumToSelectedApps(
        editionId: String,
        languageCode: String,
        selectedAppIds: Collection<String>,
        syncToCloud: Boolean = false
    ): Result<MediumPublishOutcome> {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        if (normLang.isBlank() || normLang == "en") {
            return Result.failure(IllegalArgumentException("Select a non-English language medium to publish."))
        }
        val masterEdition = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == editionId }
            ?: return Result.failure(IllegalArgumentException("Edition '$editionId' not found."))

        val cleanSelected = selectedAppIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanSelected.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one eligible app before publishing."))
        }
        val compatible = filterExplicitlyCompatibleAppIds(cleanSelected, normLang)
        val incompatible = cleanSelected.filterNot { it in compatible }
        if (compatible.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("None of the selected apps are configured for language '$normLang'.")
            )
        }

        // Validate every question's translation in normLang before publishing
        val allQuestions = masterEdition.sets.flatMap { it.questions }
        if (allQuestions.isEmpty()) {
            return Result.failure(IllegalArgumentException("No MCQs found in this edition."))
        }
        for (q in allQuestions) {
            val enSource = q.languages["en"] ?: LocalizedQuestionContent(
                question = q.questionText,
                options = q.options,
                explanation = q.explanation.orEmpty(),
                isVerified = true,
                translationStatus = TranslationWorkflowStatus.APPROVED.code
            )
            val entry = q.languages[normLang]
                ?: return Result.failure(IllegalArgumentException("Question '${q.id}' has not been translated into $normLang yet."))
            val validation = MultilingualExamManager.validateLocalizedQuestionEntry(normLang, entry, enSource)
            if (!validation.isValid) {
                return Result.failure(IllegalArgumentException("Incomplete/invalid $normLang translation for '${q.id}': ${validation.errorMessage}"))
            }
        }

        val now = System.currentTimeMillis()
        // Mark normLang entries as APPROVED on masterEdition without touching other languages
        val approvedMasterSets = masterEdition.sets.map { set ->
            set.copy(
                questions = set.questions.map { q ->
                    val entry = q.languages[normLang]!!
                    val nextMap = LinkedHashMap(q.languages)
                    nextMap[normLang] = entry.copy(
                        isVerified = true,
                        translationStatus = TranslationWorkflowStatus.APPROVED.code,
                        errorMessage = "",
                        rejectionReason = "",
                        updatedAt = now
                    )
                    q.copy(languages = nextMap, updatedAt = now)
                }
            )
        }

        // Publish independent per-app edition for each selected compatible app
        for (appId in compatible) {
            val normAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val appEditionId = "ca-$normAppId-${masterEdition.month.lowercase(Locale.ROOT)}-${masterEdition.year}"
            val existingAppEdition = findAppSpecificEdition(normAppId, masterEdition.month, masterEdition.year)

            val appSets = approvedMasterSets.map { set ->
                set.copy(
                    questions = set.questions.map { q ->
                        val enEntry = q.languages["en"]!!
                        val langEntry = q.languages[normLang]!!
                        val existingAppQ = existingAppEdition?.sets
                            ?.flatMap { it.questions }
                            ?.firstOrNull { it.questionText == q.questionText }
                        val mergedLangs = LinkedHashMap(existingAppQ?.languages.orEmpty()).apply {
                            put("en", enEntry)
                            put(normLang, langEntry)
                        }
                        q.copy(
                            id = "${q.id}-${normAppId.takeLast(8)}",
                            appId = normAppId,
                            unitId = appEditionId,
                            languages = mergedLangs,
                            updatedAt = now
                        )
                    }
                )
            }

            val appVer = (existingAppEdition?.languageVersions.orEmpty()).toMutableMap().apply {
                put(
                    normLang,
                    com.example.model.CaMediumVersionState(
                        languageCode = normLang,
                        isReady = true,
                        isManuallyEdited = masterEdition.languageVersions[normLang]?.isManuallyEdited == true,
                        isPublished = true,
                        publishedAppIds = listOf(normAppId),
                        updatedAt = now
                    )
                )
            }

            val appModel = (existingAppEdition ?: masterEdition).copy(
                id = appEditionId,
                appId = normAppId,
                mappedAppIds = listOf(normAppId),
                title = masterEdition.title,
                month = masterEdition.month,
                year = masterEdition.year,
                sets = appSets,
                isActive = true,
                languageVersions = appVer,
                updatedAt = now
            )
            persistEdition(appModel, syncToCloud, "PUBLISH_CA_MEDIUM", "Published $normLang to $normAppId")
        }

        val prevVer = masterEdition.languageVersions[normLang]
        val mergedPublishedApps = (prevVer?.publishedAppIds.orEmpty() + compatible).distinct()
        val updatedVersions = masterEdition.languageVersions.toMutableMap().apply {
            put(
                normLang,
                com.example.model.CaMediumVersionState(
                    languageCode = normLang,
                    isReady = true,
                    isManuallyEdited = prevVer?.isManuallyEdited == true,
                    isPublished = true,
                    publishedAppIds = mergedPublishedApps,
                    updatedAt = now
                )
            )
        }
        val allPublishedApps = (masterEdition.mappedAppIds + mergedPublishedApps)
            .filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
            .distinct()
        val updatedMaster = masterEdition.copy(
            sets = approvedMasterSets,
            mappedAppIds = allPublishedApps,
            languageVersions = updatedVersions,
            updatedAt = now
        )
        persistEdition(updatedMaster, syncToCloud, "PUBLISH_CA_MEDIUM_MASTER", "Published $normLang to ${compatible.size} compatible apps")
        ContentFileRegistryEngine.notifyRegistryChanged()
        return Result.success(
            MediumPublishOutcome(
                masterEdition = updatedMaster,
                languageCode = normLang,
                publishedAppIds = compatible,
                skippedIncompatibleAppIds = incompatible
            )
        )
    }

    private suspend fun persistEdition(
        edition: MonthlyCurrentAffairsModel,
        syncToCloud: Boolean,
        auditAction: String,
        details: String
    ) {
        SampleData.upsertMonthlyCurrentAffairsLocalOnly(edition)
        if (syncToCloud) {
            runCatching {
                CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                    edition = edition,
                    auditAction = auditAction,
                    targetType = "MCQ_TRANSLATION",
                    details = details
                )
            }
        }
    }

    fun summarizeEditionLanguageStatus(
        edition: MonthlyCurrentAffairsModel,
        languageCode: String
    ): TranslationStatusCounts {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        val questions = edition.sets.flatMap { it.questions }.ifEmpty { edition.questions }
        var approved = 0
        var pending = 0
        var rejected = 0
        var failed = 0
        var missing = 0

        questions.forEach { q ->
            if (normLang == "en") {
                approved++
            } else {
                val entry = q.languages[normLang]
                if (entry == null) {
                    missing++
                } else {
                    when {
                        entry.resolvedStatus() == TranslationWorkflowStatus.REJECTED -> rejected++
                        entry.resolvedStatus() == TranslationWorkflowStatus.FAILED -> failed++
                        entry.isVerified || entry.resolvedStatus() == TranslationWorkflowStatus.APPROVED -> approved++
                        else -> pending++
                    }
                }
            }
        }
        return TranslationStatusCounts(
            total = questions.size,
            approved = approved,
            pending = pending,
            rejected = rejected,
            failed = failed,
            missing = missing
        )
    }

    /**
     * Checks whether a specific translation entry on a CA MCQ is verified and approved for student display.
     */
    fun isTranslationApprovedForStudent(question: Question, languageCode: String): Boolean {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        if (normLang == "en") return true
        if (!question.isVerified) return false
        val entry = question.languages[normLang] ?: question.languages.entries.firstOrNull {
            normalizeTranslationLanguageCode(it.key) == normLang
        }?.value ?: return false
        val status = entry.resolvedStatus()
        if (status == TranslationWorkflowStatus.REJECTED || status == TranslationWorkflowStatus.FAILED) {
            return false
        }
        if (status.isAwaitingReview && !entry.isVerified) {
            return false
        }
        return (entry.isVerified || status == TranslationWorkflowStatus.APPROVED) &&
            entry.question.isNotBlank() &&
            entry.options.isNotEmpty()
    }

    /**
     * Filters student reader languages for a Current Affairs MCQ set/list so ONLY English plus
     * Admin-approved (and visible) translations for the active Exam App are offered in the switcher.
     */
    fun getApprovedStudentLanguagesForCaQuestions(
        appId: String,
        questions: List<Question>
    ): List<SupportedLanguage> {
        val readerLanguages = MultilingualExamManager.getReaderLanguagesForExam(
            examIdOrAppId = appId,
            respectStudentVisibility = true
        )
        if (questions.isEmpty()) {
            return readerLanguages.filter { normalizeTranslationLanguageCode(it.code) == "en" }
                .ifEmpty { listOf(readerLanguages.first()) }
        }
        return readerLanguages.filter { lang ->
            val code = normalizeTranslationLanguageCode(lang.code)
            code == "en" || questions.any { q -> isTranslationApprovedForStudent(q, code) }
        }
    }
}
