package com.example.util

import android.content.Context
import com.example.data.SampleData
import com.example.model.LocalizedQuestionContent
import com.example.model.TranslationContentType
import com.example.model.TranslationVersionRecord
import com.example.model.TranslationWorkflowStatus
import com.example.model.normalizeTranslationLanguageCode
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Tracks immutable translation version history across MCQs, Subjects/Units/Topics,
 * Current Affairs MCQs, CA Articles, and URL Articles, and enables safe one-click
 * version restoration without modifying the original English source content.
 */
object TranslationHistoryManager {

    private const val PREFS_NAME = "learning_academy_translation_history_v1"
    private const val KEY_RECORDS = "version_records"
    private const val MAX_HISTORY_RECORDS = 600
    private val gson = Gson()

    @Volatile
    private var appContext: Context? = null

    private val _records = MutableStateFlow<List<TranslationVersionRecord>>(emptyList())
    val records: StateFlow<List<TranslationVersionRecord>> = _records.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        val json = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, null)
            ?: return
        runCatching {
            val type = object : TypeToken<List<TranslationVersionRecord>>() {}.type
            val parsed: List<TranslationVersionRecord>? = gson.fromJson(json, type)
            if (parsed != null) {
                _records.value = parsed.take(MAX_HISTORY_RECORDS)
            }
        }
    }

    fun clearForTesting() {
        _records.value = emptyList()
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }

    private fun persist() {
        val prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) ?: return
        prefs.edit().putString(KEY_RECORDS, gson.toJson(_records.value)).apply()
    }

    /**
     * Purges stale translation version history records associated with permanently deleted
     * JSON files, questions, or URLs.
     */
    fun purgeStaleContentIds(staleIds: Collection<String>): Int {
        val staleSet = staleIds.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        if (staleSet.isEmpty()) return 0
        val current = _records.value
        val filtered = current.filterNot { it.contentId.trim() in staleSet }
        val removed = current.size - filtered.size
        if (removed > 0) {
            _records.value = filtered
            persist()
        }
        return removed
    }

    fun recordVersion(
        contentId: String,
        contentType: TranslationContentType,
        examAppId: String,
        targetLang: String,
        titleOrQuestion: String,
        optionsSnapshot: Map<String, String> = emptyMap(),
        explanationOrSummary: String = "",
        bodyContent: String = "",
        translationStatus: TranslationWorkflowStatus,
        approvalStatus: String,
        verifiedBy: String = "",
        changeSummary: String = "",
        errorMessage: String = "",
        originalVersion: Int = 1
    ): TranslationVersionRecord {
        val normTarget = normalizeTranslationLanguageCode(targetLang)
        val cleanExam = examAppId.trim().ifBlank { "default" }
        val existingVersions = _records.value.filter {
            it.contentId == contentId &&
                it.examAppId.equals(cleanExam, ignoreCase = true) &&
                it.targetLang == normTarget
        }
        val nextVersion = (existingVersions.maxOfOrNull { it.translationVersion } ?: 0) + 1
        val now = System.currentTimeMillis()
        val entry = TranslationVersionRecord(
            contentId = contentId,
            contentType = contentType.code,
            examAppId = cleanExam,
            sourceLang = "en",
            targetLang = normTarget,
            originalVersion = originalVersion.coerceAtLeast(1),
            translationVersion = nextVersion,
            titleOrQuestion = titleOrQuestion,
            optionsSnapshot = optionsSnapshot.toMap(),
            explanationOrSummary = explanationOrSummary,
            bodyContent = bodyContent,
            translationStatus = translationStatus.code,
            approvalStatus = approvalStatus.uppercase(Locale.ROOT),
            createdAt = existingVersions.minOfOrNull { it.createdAt } ?: now,
            updatedAt = now,
            verifiedBy = verifiedBy.trim(),
            changeSummary = changeSummary.trim(),
            errorMessage = errorMessage.trim()
        )
        _records.value = (listOf(entry) + _records.value).take(MAX_HISTORY_RECORDS)
        persist()
        return entry
    }

    fun getHistoryFor(
        contentId: String,
        examAppId: String? = null,
        targetLang: String? = null
    ): List<TranslationVersionRecord> {
        val normLang = targetLang?.let { normalizeTranslationLanguageCode(it) }
        return _records.value.filter { rec ->
            rec.contentId == contentId &&
                (examAppId.isNullOrBlank() || rec.examAppId.equals(examAppId.trim(), ignoreCase = true)) &&
                (normLang.isNullOrBlank() || rec.targetLang == normLang)
        }
    }

    fun getRecentHistory(
        examAppId: String? = null,
        contentType: TranslationContentType? = null,
        limit: Int = 100
    ): List<TranslationVersionRecord> {
        return _records.value.filter { rec ->
            (examAppId.isNullOrBlank() || rec.examAppId.equals(examAppId.trim(), ignoreCase = true)) &&
                (contentType == null || rec.contentType == contentType.code)
        }.take(limit)
    }

    /**
     * Restores a historical translation version into active Draft/Pending Verification state
     * without overwriting the English original content.
     */
    fun restoreVersion(
        record: TranslationVersionRecord,
        restoredBy: String = "Admin"
    ): Result<TranslationVersionRecord> {
        val normLang = normalizeTranslationLanguageCode(record.targetLang)
        if (normLang == "en") {
            return Result.failure(IllegalArgumentException("Original English content cannot be overwritten via translation restore."))
        }
        if (LanguagePolicyEngine.isRemovedLegacyLanguage(normLang)) {
            return Result.failure(IllegalArgumentException("Unsupported legacy language cannot be restored."))
        }

        val ok = when (record.contentType) {
            TranslationContentType.MCQ.code -> restoreMcqVersion(record, normLang)
            TranslationContentType.CA_MCQ.code -> restoreCaMcqVersion(record, normLang)
            TranslationContentType.CA_ARTICLE.code -> restoreCaArticleVersion(record, normLang)
            TranslationContentType.URL_ARTICLE.code -> restoreWebUrlVersion(record, normLang)
            TranslationContentType.SUBJECT.code,
            TranslationContentType.UNIT.code,
            TranslationContentType.TOPIC.code -> restoreSyllabusNodeVersion(record, normLang)
            else -> false
        }
        if (!ok) {
            return Result.failure(IllegalStateException("Target ${record.contentType} (${record.contentId}) was not found in store."))
        }

        val log = recordVersion(
            contentId = record.contentId,
            contentType = TranslationContentType.values().firstOrNull { it.code == record.contentType }
                ?: TranslationContentType.MCQ,
            examAppId = record.examAppId,
            targetLang = normLang,
            titleOrQuestion = record.titleOrQuestion,
            optionsSnapshot = record.optionsSnapshot,
            explanationOrSummary = record.explanationOrSummary,
            bodyContent = record.bodyContent,
            translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION,
            approvalStatus = "PENDING",
            verifiedBy = restoredBy,
            changeSummary = "Restored snapshot v${record.translationVersion} (requires verification)",
            originalVersion = record.originalVersion
        )
        return Result.success(log)
    }

    private fun restoreMcqVersion(record: TranslationVersionRecord, normLang: String): Boolean {
        val idx = SampleData.questionsState.indexOfFirst { it.id == record.contentId }
        if (idx < 0) return false
        val q = SampleData.questionsState[idx]
        val langs = q.languages.toMutableMap()
        langs[normLang] = LocalizedQuestionContent(
            question = record.titleOrQuestion,
            options = record.optionsSnapshot,
            explanation = record.explanationOrSummary,
            isVerified = false,
            translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION.code,
            updatedAt = System.currentTimeMillis()
        )
        SampleData.questionsState[idx] = q.copy(languages = langs, updatedAt = System.currentTimeMillis())
        return true
    }

    private fun restoreCaMcqVersion(record: TranslationVersionRecord, normLang: String): Boolean {
        var found = false
        for (mIdx in SampleData.monthlyCurrentAffairsState.indices) {
            val month = SampleData.monthlyCurrentAffairsState[mIdx]
            var monthDirty = false
            val updatedSets = month.sets.map { set ->
                var setDirty = false
                val qs = set.questions.map { q ->
                    if (q.id == record.contentId) {
                        found = true
                        setDirty = true
                        val langs = q.languages.toMutableMap()
                        langs[normLang] = LocalizedQuestionContent(
                            question = record.titleOrQuestion,
                            options = record.optionsSnapshot,
                            explanation = record.explanationOrSummary,
                            isVerified = false,
                            translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION.code,
                            updatedAt = System.currentTimeMillis()
                        )
                        q.copy(languages = langs, updatedAt = System.currentTimeMillis())
                    } else q
                }
                if (setDirty) {
                    monthDirty = true
                    set.copy(questions = qs)
                } else set
            }
            val updatedTopQs = month.questions.map { q ->
                if (q.id == record.contentId) {
                    found = true
                    monthDirty = true
                    val langs = q.languages.toMutableMap()
                    langs[normLang] = LocalizedQuestionContent(
                        question = record.titleOrQuestion,
                        options = record.optionsSnapshot,
                        explanation = record.explanationOrSummary,
                        isVerified = false,
                        translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION.code,
                        updatedAt = System.currentTimeMillis()
                    )
                    q.copy(languages = langs, updatedAt = System.currentTimeMillis())
                } else q
            }
            if (monthDirty) {
                SampleData.monthlyCurrentAffairsState[mIdx] = month.copy(
                    sets = updatedSets,
                    questions = updatedTopQs,
                    updatedAt = System.currentTimeMillis()
                )
                break
            }
        }
        return found
    }

    private fun restoreCaArticleVersion(record: TranslationVersionRecord, normLang: String): Boolean {
        val article = SampleData.currentAffairsState.firstOrNull { it.id == record.contentId } ?: return false
        UrlArticleContentEngine.saveManualTranslationEditForCurrentAffair(
            article = article,
            languageCode = normLang,
            title = record.titleOrQuestion,
            summary = record.explanationOrSummary,
            content = record.bodyContent
        )
        return true
    }

    private fun restoreWebUrlVersion(record: TranslationVersionRecord, normLang: String): Boolean {
        val urlModel = SampleData.webUrlContentsState.firstOrNull { it.id == record.contentId }
            ?: UniversalCurrentAffairsManager.currentAffairsWebUrlsState.firstOrNull { it.id == record.contentId }
            ?: return false
        val isUni = UniversalCurrentAffairsManager.currentAffairsWebUrlsState.any { it.id == record.contentId }
        UrlArticleContentEngine.saveManualTranslationEditForWebUrl(
            context = appContext,
            urlModel = urlModel,
            languageCode = normLang,
            title = record.titleOrQuestion,
            summary = record.explanationOrSummary,
            content = record.bodyContent,
            isUniversalCa = isUni
        )
        return true
    }

    private fun restoreSyllabusNodeVersion(record: TranslationVersionRecord, normLang: String): Boolean {
        return MultilingualExamManager.saveManualSyllabusNodeTranslation(
            nodeType = TranslationContentType.values().first { it.code == record.contentType },
            nodeId = record.contentId,
            examAppId = record.examAppId,
            targetLanguageCode = normLang,
            localizedName = record.titleOrQuestion,
            localizedSubtitle = record.explanationOrSummary,
            recordHistory = false
        )
    }
}
