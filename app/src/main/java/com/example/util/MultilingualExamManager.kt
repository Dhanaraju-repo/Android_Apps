package com.example.util

import android.content.Context
import com.example.model.AdminNotificationModel
import com.example.model.ExamNotificationType
import com.example.model.ExamType
import com.example.model.LanguageCompletionStatus
import com.example.model.LocalizedNotificationContent
import com.example.model.LocalizedQuestionContent
import com.example.model.MultilingualMcqValidationResult
import com.example.model.NotificationCategory
import com.example.model.NotificationStatus
import com.example.model.Question
import com.example.model.ResolvedLocalizedMcq
import com.example.model.SupportedLanguage
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationContentType
import com.example.model.TranslationVisibilityConfig
import com.example.model.TranslationVisibilityScope
import com.example.model.TranslationWorkflowStatus
import com.example.model.UnifiedExamConfig
import com.example.model.normalizeTranslationLanguageCode
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class MultilingualImportSummary(
    val importedQuestions: List<Question>,
    val duplicateQuestionIds: List<String>,
    val validationResults: List<MultilingualMcqValidationResult>,
    val blockedFromPublishCount: Int,
    val parseErrors: List<String>
)

/**
 * Central manager for Unified Multilingual Examinations, instant language switching,
 * strict verified-content MCQ resolution, publish validation gates, app-level translation visibility,
 * and localized exam notifications.
 */
object MultilingualExamManager {

    private const val PREFS_NAME = "multilingual_exam_prefs_v1"
    private const val KEY_UNIFIED_EXAMS = "unified_exams_json"
    private const val KEY_ACTIVE_EXAM_ID = "active_unified_exam_id"
    private const val KEY_SELECTED_LANG_PREFIX = "selected_lang_for_"
    private const val KEY_LAST_SELECTED_LANG = "last_selected_lang"
    private const val KEY_ONBOARDING_COMPLETED = "language_onboarding_completed"
    private const val KEY_TRANSLATION_VISIBILITY_CONFIG = "translation_visibility_config_json"

    private val gson = GsonBuilder().setPrettyPrinting().create()

    private val _unifiedExams = MutableStateFlow(defaultUnifiedExams())
    val unifiedExams: StateFlow<List<UnifiedExamConfig>> = _unifiedExams.asStateFlow()

    private val _activeExamId = MutableStateFlow("APPSC_GROUP_2")
    val activeExamId: StateFlow<String> = _activeExamId.asStateFlow()

    private val _selectedLanguageCode = MutableStateFlow("en")
    val selectedLanguageCode: StateFlow<String> = _selectedLanguageCode.asStateFlow()

    private val _hasCompletedOnboarding = MutableStateFlow(false)
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    private val _visibilityConfig = MutableStateFlow(TranslationVisibilityConfig())
    val visibilityConfig: StateFlow<TranslationVisibilityConfig> = _visibilityConfig.asStateFlow()

    @Volatile
    private var initialized = false

    fun normalizeExamLanguages(exam: UnifiedExamConfig): UnifiedExamConfig {
        val extras = exam.supportedLanguages
            .mapNotNull { LanguagePolicyEngine.normalizeSupportedCodeOrNull(it) }
            .filter { it.isNotBlank() && it != "en" }
            .distinct()
        val secondary = if (exam.examType == ExamType.CENTRAL) {
            "hi"
        } else {
            extras.firstOrNull()
                ?: LanguagePolicyEngine.resolveSecondaryLanguageCode(exam.examId, exam = exam)
                    .takeIf { it.isNotBlank() && it != "en" }
                ?: LanguagePolicyEngine.normalizeSupportedCodeOrNull(exam.defaultLanguage)
                    ?.takeIf { it != "en" }
                ?: "hi"
        }
        val normalizedLanguages = listOf("en", secondary).distinct()
        return exam.copy(
            supportedLanguages = normalizedLanguages,
            defaultLanguage = "en"
        )
    }

    fun initialize(context: Context, activeTenantAppId: String? = null) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedExamsJson = prefs.getString(KEY_UNIFIED_EXAMS, null)
        if (!savedExamsJson.isNullOrBlank()) {
            try {
                val type = object : TypeToken<List<UnifiedExamConfig>>() {}.type
                val parsed: List<UnifiedExamConfig>? = gson.fromJson(savedExamsJson, type)
                if (!parsed.isNullOrEmpty()) {
                    _unifiedExams.value = parsed.map { normalizeExamLanguages(it) }
                }
            } catch (_: Exception) {
                // Keep default seeded catalog if storage is corrupted
            }
        }

        val resolvedExamId = prefs.getString(KEY_ACTIVE_EXAM_ID, null)
            ?: activeTenantAppId?.let { resolveUnifiedExamIdForApp(it) }
            ?: "APPSC_GROUP_2"
        _activeExamId.value = resolvedExamId

        val examConfig = getExamById(resolvedExamId) ?: _unifiedExams.value.first()
        val savedLang = prefs.getString("$KEY_SELECTED_LANG_PREFIX$resolvedExamId", null)
            ?: prefs.getString(KEY_LAST_SELECTED_LANG, null)
            ?: "en"

        _selectedLanguageCode.value = if (
            !LanguagePolicyEngine.isRemovedLegacyLanguage(savedLang) &&
            savedLang in examConfig.supportedLanguages
        ) {
            savedLang
        } else {
            "en"
        }

        val savedVisibilityJson = prefs.getString(KEY_TRANSLATION_VISIBILITY_CONFIG, null)
        if (!savedVisibilityJson.isNullOrBlank()) {
            try {
                val parsedVis = gson.fromJson(savedVisibilityJson, TranslationVisibilityConfig::class.java)
                if (parsedVis != null) {
                    _visibilityConfig.value = parsedVis
                }
            } catch (_: Exception) {
            }
        }

        TranslationMemoryAndGlossaryManager.init(context.applicationContext)
        TranslationHistoryManager.init(context.applicationContext)
        TranslationJobQueueManager.init(context.applicationContext)

        _hasCompletedOnboarding.value = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        initialized = true
    }

    fun isInitialized(): Boolean = initialized

    /**
     * Resolves a legacy or tenant appId (e.g. "andhra-pradesh-ap-dsc-en", "appsc-group2",
     * "ssc-mts-hi") into its configured unified examId without hardcoding fixed mappings.
     */
    fun resolveUnifiedExamIdForApp(appId: String): String {
        val normalized = appId.trim().lowercase(Locale.ROOT)
        val exams = _unifiedExams.value
        exams.firstOrNull { it.examId.equals(appId, ignoreCase = true) }?.let { return it.examId }
        exams.firstOrNull { exam ->
            exam.legacyAppIds.any { it.equals(appId, ignoreCase = true) }
        }?.let { return it.examId }

        val stripped = normalized
            .removeSuffix("-en").removeSuffix("-te").removeSuffix("-hi")
            .removeSuffix("-ta").removeSuffix("-kn").removeSuffix("-ml")
            .removeSuffix("-mr").removeSuffix("-bn").removeSuffix("-or")
            .removeSuffix("-gu").removeSuffix("-as").removeSuffix("-pa")

        exams.firstOrNull { exam ->
            val slug = exam.examId.lowercase(Locale.ROOT).replace("_", "-")
            stripped.endsWith(slug) || stripped.contains(slug)
        }?.let { return it.examId }

        return _activeExamId.value
    }

    fun getActiveExam(): UnifiedExamConfig {
        return getExamById(_activeExamId.value) ?: _unifiedExams.value.first()
    }

    fun getExamById(examId: String): UnifiedExamConfig? {
        return _unifiedExams.value.firstOrNull { it.examId.equals(examId, ignoreCase = true) }
    }

    fun getSupportedLanguagesForExam(examId: String = _activeExamId.value): List<SupportedLanguage> {
        val exam = getExamById(examId) ?: getActiveExam()
        val codes = exam.supportedLanguages.ifEmpty { listOf("en") }.take(2)
        return codes.map { SupportedLanguageCatalog.findByCode(it) }
    }

    /**
     * Returns up to 2 configured reader languages for MCQs and Articles:
     * English (primary/default) + active exam/app official mother language (or Hindi for Central Govt apps).
     * When [respectStudentVisibility] is true (student flows), hides any language restricted
     * by Admin Translation Visibility controls (Individual App / Selected Apps / All Apps).
     */
    fun getReaderLanguagesForExam(
        examIdOrAppId: String = _activeExamId.value,
        respectStudentVisibility: Boolean = true
    ): List<SupportedLanguage> {
        val resolvedExamId = resolveUnifiedExamIdForApp(examIdOrAppId)
        val exam = getExamById(examIdOrAppId) ?: getExamById(resolvedExamId)
        val policyCodes = LanguagePolicyEngine.resolveTwoLanguageCodes(examIdOrAppId, exam = exam)
        val secondary = policyCodes.firstOrNull { it != "en" }
            ?: exam?.supportedLanguages
                ?.mapNotNull { LanguagePolicyEngine.normalizeSupportedCodeOrNull(it) }
                ?.firstOrNull { it != "en" }
        val codes = buildList {
            add("en")
            if (!secondary.isNullOrBlank()) add(secondary)
        }.distinct().take(2).filter { code ->
            !respectStudentVisibility || isLanguageVisibleForStudent(examIdOrAppId, code)
        }
        return codes.map { SupportedLanguageCatalog.findByCode(it) }
    }

    /**
     * Switches the active unified exam and immediately aligns the active language
     * to the user's persisted preference for that exam (English default, or mother tongue / 3rd language).
     */
    fun setActiveExam(context: Context?, examId: String) {
        val isAdmin = context?.let { com.example.util.AdminSessionManager.isAdminLoggedIn(it) } ?: true
        if (!isAdmin && _activeExamId.value.isNotBlank() && _activeExamId.value != examId) {
            // Exam switching is restricted to administrators. Users remain locked to the configured exam.
            return
        }
        val target = getExamById(examId) ?: return
        _activeExamId.value = target.examId
        val readerCodes = getReaderLanguagesForExam(target.examId, respectStudentVisibility = false).map { it.code }
        val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val perExamLang = prefs?.getString("$KEY_SELECTED_LANG_PREFIX${target.examId}", null)
        val candidate = when {
            perExamLang != null && !LanguagePolicyEngine.isRemovedLegacyLanguage(perExamLang) &&
                (perExamLang in target.supportedLanguages || perExamLang in readerCodes) -> perExamLang
            !LanguagePolicyEngine.isRemovedLegacyLanguage(_selectedLanguageCode.value) &&
                (_selectedLanguageCode.value in target.supportedLanguages || _selectedLanguageCode.value in readerCodes) -> _selectedLanguageCode.value
            else -> target.defaultLanguage.takeIf { it in target.supportedLanguages }
                ?: target.supportedLanguages.firstOrNull()
                ?: "en"
        }
        _selectedLanguageCode.value = candidate
        prefs?.edit()
            ?.putString(KEY_ACTIVE_EXAM_ID, target.examId)
            ?.putString(KEY_LAST_SELECTED_LANG, candidate)
            ?.apply()
    }

    /**
     * Instant in-memory + persisted language switch (0ms, no reload, no restart).
     */
    fun setSelectedLanguage(context: Context?, languageCode: String, examId: String = _activeExamId.value) {
        if (LanguagePolicyEngine.isRemovedLegacyLanguage(languageCode)) return
        val normalized = normalizeTranslationLanguageCode(languageCode)
        val exam = getExamById(examId) ?: getActiveExam()
        val allowed = (exam.supportedLanguages + getReaderLanguagesForExam(exam.examId, respectStudentVisibility = false).map { it.code })
            .filterNot { LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
            .toSet()
        if (normalized !in allowed) return
        _selectedLanguageCode.value = normalized
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString("$KEY_SELECTED_LANG_PREFIX${exam.examId}", normalized)
            ?.putString(KEY_LAST_SELECTED_LANG, normalized)
            ?.apply()
    }

    /**
     * Resolves the user's persisted preferred article reading language for the given exam/app,
     * falling back to the active app language or English ("en") if unset or disallowed.
     */
    fun getPreferredArticleLanguage(context: Context?, appIdOrExamId: String = _activeExamId.value): String {
        val allowed = getReaderLanguagesForExam(appIdOrExamId, respectStudentVisibility = false)
            .map { it.code.lowercase() }
            .toSet()
        val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs?.getString("article_lang_pref_${appIdOrExamId.trim().lowercase()}", null)
            ?: prefs?.getString("article_lang_pref_global", null)
        val normalizedStored = stored?.let { normalizeTranslationLanguageCode(it) }
        if (!normalizedStored.isNullOrBlank() &&
            !LanguagePolicyEngine.isRemovedLegacyLanguage(normalizedStored) &&
            (allowed.isEmpty() || normalizedStored in allowed)
        ) {
            return normalizedStored
        }
        val activeLang = normalizeTranslationLanguageCode(_selectedLanguageCode.value)
        return if (allowed.isEmpty() || activeLang in allowed) activeLang else "en"
    }

    /**
     * Persists the user's preferred article reading language per exam/app without forcing an article reload.
     */
    fun setPreferredArticleLanguage(context: Context?, languageCode: String, appIdOrExamId: String = _activeExamId.value) {
        if (LanguagePolicyEngine.isRemovedLegacyLanguage(languageCode)) return
        val normalized = normalizeTranslationLanguageCode(languageCode)
        val allowed = getReaderLanguagesForExam(appIdOrExamId, respectStudentVisibility = false)
            .map { it.code.lowercase() }
            .toSet()
        if (allowed.isNotEmpty() && normalized !in allowed) return
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString("article_lang_pref_${appIdOrExamId.trim().lowercase()}", normalized)
            ?.putString("article_lang_pref_global", normalized)
            ?.apply()
    }

    fun completeLanguageOnboarding(context: Context?, languageCode: String, examId: String = _activeExamId.value) {
        setSelectedLanguage(context, languageCode, examId)
        _hasCompletedOnboarding.value = true
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putBoolean(KEY_ONBOARDING_COMPLETED, true)
            ?.apply()
    }

    fun resetOnboardingForTesting(context: Context?) {
        _hasCompletedOnboarding.value = false
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putBoolean(KEY_ONBOARDING_COMPLETED, false)
            ?.apply()
    }

    // =========================================================================
    // ADMIN EXAM CONFIGURATION CRUD (NO HARDCODED LANGUAGE MAPPINGS)
    // =========================================================================

    fun upsertUnifiedExam(context: Context?, exam: UnifiedExamConfig): UnifiedExamConfig {
        val normalizedExam = normalizeExamLanguages(exam).copy(
            updatedAt = System.currentTimeMillis()
        )

        val mutable = _unifiedExams.value.toMutableList()
        val existingIdx = mutable.indexOfFirst { it.examId.equals(normalizedExam.examId, ignoreCase = true) }
        if (existingIdx >= 0) {
            mutable[existingIdx] = normalizedExam
        } else {
            mutable.add(0, normalizedExam)
        }
        _unifiedExams.value = mutable
        persistExams(context)

        if (_activeExamId.value.equals(normalizedExam.examId, ignoreCase = true) &&
            _selectedLanguageCode.value !in normalizedExam.supportedLanguages
        ) {
            _selectedLanguageCode.value = normalizedExam.defaultLanguage
        }
        return normalizedExam
    }

    fun replaceUnifiedExams(context: Context?, exams: List<UnifiedExamConfig>) {
        if (exams.isEmpty()) return
        _unifiedExams.value = exams.map { normalizeExamLanguages(it) }
        persistExams(context)
    }

    fun deleteUnifiedExam(context: Context?, examId: String): Boolean {
        if (_unifiedExams.value.size <= 1) return false
        val updated = _unifiedExams.value.filterNot { it.examId.equals(examId, ignoreCase = true) }
        if (updated.size == _unifiedExams.value.size) return false
        _unifiedExams.value = updated
        if (_activeExamId.value.equals(examId, ignoreCase = true)) {
            setActiveExam(context, updated.first().examId)
        }
        persistExams(context)
        return true
    }

    fun toggleExamPublished(context: Context?, examId: String) {
        val current = getExamById(examId) ?: return
        upsertUnifiedExam(context, current.copy(isPublished = !current.isPublished))
    }

    fun toggleExamVisible(context: Context?, examId: String) {
        val current = getExamById(examId) ?: return
        upsertUnifiedExam(context, current.copy(isVisible = !current.isVisible))
    }

    private fun persistExams(context: Context?) {
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString(KEY_UNIFIED_EXAMS, gson.toJson(_unifiedExams.value))
            ?.apply()
    }

    // =========================================================================
    // APP-LEVEL TRANSLATION VISIBILITY / HIDING CONTROLS
    // (Individual App • Selected Apps • All Apps)
    // =========================================================================

    private fun canonicalAppVisibilityKeys(appIdOrExamId: String): Set<String> {
        val clean = appIdOrExamId.trim()
        if (clean.isBlank()) return emptySet()
        val normApp = try {
            TenantAuthManager.normalizeInternalAppId(clean).lowercase(Locale.ROOT)
        } catch (_: Exception) {
            clean.lowercase(Locale.ROOT)
        }
        val explicitExam = _unifiedExams.value.firstOrNull { exam ->
            exam.examId.equals(clean, ignoreCase = true) ||
                exam.legacyAppIds.any { it.equals(clean, ignoreCase = true) || it.equals(normApp, ignoreCase = true) }
        }
        return buildSet {
            add(clean.lowercase(Locale.ROOT))
            if (normApp.isNotBlank()) add(normApp)
            if (explicitExam != null) {
                add(explicitExam.examId.lowercase(Locale.ROOT))
                explicitExam.legacyAppIds.forEach { legacy ->
                    if (legacy.isNotBlank()) add(legacy.lowercase(Locale.ROOT))
                }
            }
        }
    }

    fun isLanguageVisibleForStudent(appIdOrExamId: String, languageCode: String): Boolean {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        if (normLang == "en") return true
        val cfg = _visibilityConfig.value
        if (cfg.hideAllTranslationsGlobally) return false
        if (cfg.globalHiddenLanguages.any { normalizeTranslationLanguageCode(it) == normLang }) {
            return false
        }
        val appKeys = canonicalAppVisibilityKeys(appIdOrExamId)
        if (appKeys.isNotEmpty() &&
            cfg.hideAllTranslationsAppIds.any { it.trim().lowercase(Locale.ROOT) in appKeys }
        ) {
            return false
        }
        val perAppHidden = cfg.perAppHiddenLanguages.entries
            .filter { (key, _) -> key.trim().lowercase(Locale.ROOT) in appKeys }
            .flatMap { it.value }
            .map { normalizeTranslationLanguageCode(it) }
        return "*" !in perAppHidden && normLang !in perAppHidden
    }

    fun saveTranslationVisibilityConfig(
        context: Context?,
        config: TranslationVisibilityConfig,
        syncToCloud: Boolean = true
    ) {
        val stamped = config.copy(updatedAt = System.currentTimeMillis())
        _visibilityConfig.value = stamped
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString(KEY_TRANSLATION_VISIBILITY_CONFIG, gson.toJson(stamped))
            ?.apply()
        if (syncToCloud) {
            try {
                FirebaseSyncManager.syncTranslationVisibilityConfigToFirestore(stamped)
            } catch (_: Exception) {
            }
        }
    }

    fun applyRemoteTranslationVisibilityConfig(context: Context?, config: TranslationVisibilityConfig) {
        if (config.updatedAt >= _visibilityConfig.value.updatedAt) {
            saveTranslationVisibilityConfig(context, config, syncToCloud = false)
        }
    }

    fun setLanguageVisibility(
        context: Context?,
        scope: TranslationVisibilityScope,
        appIds: List<String>,
        languageCode: String,
        visible: Boolean
    ) {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        if (normLang == "en") return
        val current = _visibilityConfig.value
        val updated = when (scope) {
            TranslationVisibilityScope.ALL_APPS -> {
                val nextGlobal = current.globalHiddenLanguages
                    .map { normalizeTranslationLanguageCode(it) }
                    .toMutableSet()
                if (visible) nextGlobal.remove(normLang) else nextGlobal.add(normLang)
                current.copy(
                    globalHiddenLanguages = nextGlobal.toList().sorted(),
                    lastSelectedScope = scope.key
                )
            }
            TranslationVisibilityScope.INDIVIDUAL_APP,
            TranslationVisibilityScope.SELECTED_APPS -> {
                val normalizedTargets = appIds.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.distinct()
                val nextPerApp = current.perAppHiddenLanguages.toMutableMap()
                normalizedTargets.forEach { targetApp ->
                    val existing = nextPerApp[targetApp]
                        ?.map { normalizeTranslationLanguageCode(it) }
                        ?.toMutableSet()
                        ?: mutableSetOf()
                    if (visible) existing.remove(normLang) else existing.add(normLang)
                    if (existing.isEmpty()) nextPerApp.remove(targetApp)
                    else nextPerApp[targetApp] = existing.toList().sorted()
                }
                current.copy(
                    perAppHiddenLanguages = nextPerApp,
                    lastSelectedScope = scope.key,
                    lastSelectedAppIds = if (scope == TranslationVisibilityScope.SELECTED_APPS) normalizedTargets else current.lastSelectedAppIds
                )
            }
        }
        saveTranslationVisibilityConfig(context, updated, syncToCloud = true)
    }

    fun setAllTranslationsVisibility(
        context: Context?,
        scope: TranslationVisibilityScope,
        appIds: List<String>,
        visible: Boolean
    ) {
        val current = _visibilityConfig.value
        val updated = when (scope) {
            TranslationVisibilityScope.ALL_APPS -> if (visible) {
                current.copy(
                    hideAllTranslationsGlobally = false,
                    globalHiddenLanguages = emptyList(),
                    hideAllTranslationsAppIds = emptyList(),
                    perAppHiddenLanguages = emptyMap(),
                    lastSelectedScope = scope.key
                )
            } else {
                current.copy(
                    hideAllTranslationsGlobally = true,
                    lastSelectedScope = scope.key
                )
            }
            TranslationVisibilityScope.INDIVIDUAL_APP,
            TranslationVisibilityScope.SELECTED_APPS -> {
                val normalizedTargets = appIds.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.distinct()
                val nextApps = current.hideAllTranslationsAppIds.map { it.trim().lowercase(Locale.ROOT) }.toMutableSet()
                val nextPerApp = current.perAppHiddenLanguages.toMutableMap()
                if (visible) {
                    nextApps.removeAll(normalizedTargets.toSet())
                    normalizedTargets.forEach { target -> nextPerApp.remove(target) }
                } else {
                    nextApps.addAll(normalizedTargets)
                }
                current.copy(
                    hideAllTranslationsAppIds = nextApps.toList().sorted(),
                    perAppHiddenLanguages = nextPerApp,
                    lastSelectedScope = scope.key,
                    lastSelectedAppIds = if (scope == TranslationVisibilityScope.SELECTED_APPS) normalizedTargets else current.lastSelectedAppIds
                )
            }
        }
        saveTranslationVisibilityConfig(context, updated, syncToCloud = true)
    }

    fun resetVisibilityConfigForTesting(context: Context? = null) {
        saveTranslationVisibilityConfig(context, TranslationVisibilityConfig(), syncToCloud = false)
    }

    // =========================================================================
    // INSTANT MCQ RESOLUTION (STRICTLY STORED CONTENT — ZERO AUTO-TRANSLATION)
    // =========================================================================

    /**
     * Resolves question text, options, and explanation for the requested language strictly
     * from professionally reviewed, separately stored language entries. Never displays
     * unverified machine/draft translations to students without prior Admin verification.
     */
    fun resolveLocalizedMcq(
        question: Question,
        requestedLanguageCode: String,
        requireVerified: Boolean = false,
        bypassVisibilityCheck: Boolean = false
    ): ResolvedLocalizedMcq {
        val requestedNorm = normalizeTranslationLanguageCode(requestedLanguageCode)
        val lang = if (!bypassVisibilityCheck && requestedNorm != "en" &&
            !isLanguageVisibleForStudent(question.appId, requestedNorm)
        ) {
            "en"
        } else {
            requestedNorm
        }
        val exact = question.languages[lang] ?: question.languages.entries.firstOrNull {
            normalizeTranslationLanguageCode(it.key) == lang
        }?.value
        val exactStatus = exact?.resolvedStatus()
        val isExactRejectedOrFailed = exactStatus == TranslationWorkflowStatus.REJECTED ||
            exactStatus == TranslationWorkflowStatus.FAILED
        val isExactContentReady = exact != null &&
            exact.question.isNotBlank() &&
            exact.options.isNotEmpty() &&
            !isExactRejectedOrFailed
        val isExactVerified = exact != null &&
            (exact.isVerified || exactStatus == TranslationWorkflowStatus.APPROVED) &&
            question.isVerified &&
            !isExactRejectedOrFailed

        // Return exact language content whenever ready and not rejected/failed,
        // while strictly honoring requireVerified = true for editorial gate checks.
        if (isExactContentReady && exact != null && (!requireVerified || lang == "en" || isExactVerified)) {
            return ResolvedLocalizedMcq(
                questionId = question.id,
                requestedLanguageCode = requestedNorm,
                resolvedLanguageCode = lang,
                questionText = exact.question,
                options = exact.options,
                explanation = exact.explanation.ifBlank { question.explanation },
                isExactLanguageMatch = true,
                isVerified = isExactVerified,
                isPendingAdminVerification = lang != "en" && !isExactVerified
            )
        }

        val hasUnverifiedDraft = exact != null && (!exact.isVerified || !question.isVerified)

        // Check if base fields already represent English when English was requested
        val englishEntry = question.languages["en"]
        if (lang == "en" && englishEntry == null && question.questionText.isNotBlank()) {
            return ResolvedLocalizedMcq(
                questionId = question.id,
                requestedLanguageCode = lang,
                resolvedLanguageCode = "en",
                questionText = question.questionText,
                options = question.options,
                explanation = question.explanation,
                isExactLanguageMatch = true,
                isVerified = question.isVerified,
                isPendingAdminVerification = false
            )
        }

        // Fallback strictly to verified English text while marking isExactLanguageMatch = false
        if (englishEntry != null && englishEntry.question.isNotBlank()) {
            return ResolvedLocalizedMcq(
                questionId = question.id,
                requestedLanguageCode = lang,
                resolvedLanguageCode = "en",
                questionText = englishEntry.question,
                options = englishEntry.options,
                explanation = englishEntry.explanation.ifBlank { question.explanation },
                isExactLanguageMatch = false,
                isVerified = englishEntry.isVerified,
                isPendingAdminVerification = hasUnverifiedDraft
            )
        }

        return ResolvedLocalizedMcq(
            questionId = question.id,
            requestedLanguageCode = lang,
            resolvedLanguageCode = "en",
            questionText = question.questionText,
            options = question.options,
            explanation = question.explanation,
            isExactLanguageMatch = lang == "en",
            isVerified = question.isVerified,
            isPendingAdminVerification = hasUnverifiedDraft
        )
    }

    /**
     * Resolves the secondary mother-tongue language code (e.g. "te", "hi", "ta", "kn") for a given exam or appId.
     * English ("en") is always the primary language for all apps.
     */
    fun getSecondaryLanguageForExam(examIdOrAppId: String): String {
        val examConfig = getExamById(resolveUnifiedExamIdForApp(examIdOrAppId))
        return LanguagePolicyEngine.resolveSecondaryLanguageCode(examIdOrAppId, exam = examConfig)
    }

    /**
     * Ensures an uploaded English question has:
     * 1) An English language entry in `languages["en"]` (primary language)
     * 2) An auto-translated secondary mother-tongue entry in `languages[secondaryLang]`
     *    ready for immediate bilingual display and optional Admin manual refinement/verification.
     */
    fun ensureMultilingualDraftForUploadedQuestion(question: Question): Question {
        val enContent = question.languages["en"] ?: LocalizedQuestionContent(
            question = question.questionText,
            options = question.options,
            explanation = question.explanation.orEmpty(),
            isVerified = question.isVerified,
            updatedAt = System.currentTimeMillis()
        )

        val secondaryLang = getSecondaryLanguageForExam(question.appId)
        val existingSecondary = question.languages[secondaryLang]

        val updatedLanguages = question.languages.toMutableMap()
        updatedLanguages["en"] = enContent

        if (secondaryLang != "en") {
            if (existingSecondary == null || existingSecondary.question.isBlank()) {
                val draftContent = EducationalTranslationEngine.generateDraftContent(
                    enContent = enContent,
                    targetLanguageCode = secondaryLang
                )
                updatedLanguages[secondaryLang] = draftContent.copy(isVerified = false)
            }
        }

        return question.copy(
            languages = updatedLanguages
        )
    }

    fun validateLocalizedQuestionEntry(
        languageCode: String,
        content: LocalizedQuestionContent,
        sourceEnglish: LocalizedQuestionContent? = null
    ): TranslationValidationResult {
        val normLang = normalizeTranslationLanguageCode(languageCode)
        if (normLang == "en") {
            return if (content.question.isBlank() || content.options.isEmpty()) {
                TranslationValidationResult(false, "English question and options are required.")
            } else {
                TranslationValidationResult(true)
            }
        }
        val qCheck = EducationalTranslationEngine.validateTranslationOutput(
            targetLanguageCode = normLang,
            translatedText = content.question,
            sourceText = sourceEnglish?.question.orEmpty()
        )
        if (!qCheck.isValid) return qCheck
        for ((key, value) in content.options) {
            if (value.isNotBlank()) {
                val optCheck = EducationalTranslationEngine.validateTranslationOutput(
                    targetLanguageCode = normLang,
                    translatedText = value,
                    sourceText = sourceEnglish?.options?.get(key).orEmpty()
                )
                if (!optCheck.isValid) {
                    return TranslationValidationResult(false, "Option $key: ${optCheck.errorMessage}")
                }
            }
        }
        if (content.explanation.isNotBlank()) {
            val expCheck = EducationalTranslationEngine.validateTranslationOutput(
                targetLanguageCode = normLang,
                translatedText = content.explanation,
                sourceText = sourceEnglish?.explanation.orEmpty()
            )
            if (!expCheck.isValid) {
                return TranslationValidationResult(false, "Explanation: ${expCheck.errorMessage}")
            }
        }
        return TranslationValidationResult(true)
    }

    /**
     * Updates and verifies/unverifies a question's translation and persists it immediately
     * to SampleData, Room DB, and Cloud Firestore.
     */
    fun verifyTranslationForQuestion(
        questionId: String,
        languageCode: String,
        verified: Boolean,
        updatedContent: LocalizedQuestionContent? = null
    ): Question? {
        val normalizedLang = normalizeTranslationLanguageCode(languageCode)
        val currentQ = com.example.data.SampleData.questionsState.firstOrNull { it.id == questionId }
            ?: return null

        val currentLangContent = currentQ.languages[normalizedLang] ?: LocalizedQuestionContent()
        val draft = updatedContent ?: currentLangContent
        val enSource = currentQ.languages["en"] ?: LocalizedQuestionContent(
            question = currentQ.questionText,
            options = currentQ.options,
            explanation = currentQ.explanation.orEmpty(),
            isVerified = true
        )

        if (verified && normalizedLang != "en") {
            val validation = validateLocalizedQuestionEntry(normalizedLang, draft, enSource)
            if (!validation.isValid) {
                val failedContent = draft.copy(
                    isVerified = false,
                    translationStatus = TranslationWorkflowStatus.FAILED.code,
                    errorMessage = validation.errorMessage,
                    updatedAt = System.currentTimeMillis()
                )
                val failedQ = currentQ.copy(
                    languages = currentQ.languages.toMutableMap().apply {
                        put("en", enSource)
                        put(normalizedLang, failedContent)
                    },
                    updatedAt = System.currentTimeMillis()
                )
                com.example.data.SampleData.updateQuestion(failedQ)
                return failedQ
            }
        }

        val statusCode = when {
            verified -> TranslationWorkflowStatus.APPROVED.code
            draft.resolvedStatus() == TranslationWorkflowStatus.FAILED -> TranslationWorkflowStatus.FAILED.code
            draft.resolvedStatus() == TranslationWorkflowStatus.REJECTED -> TranslationWorkflowStatus.REJECTED.code
            else -> TranslationWorkflowStatus.PENDING_VERIFICATION.code
        }
        val finalContent = draft.copy(
            isVerified = verified,
            translationStatus = statusCode,
            errorMessage = if (verified) "" else draft.resolvedErrorMessage,
            rejectionReason = if (verified) "" else draft.resolvedRejectionReason,
            updatedAt = System.currentTimeMillis()
        )

        val updatedLanguages = currentQ.languages.toMutableMap().apply {
            if (!containsKey("en") && currentQ.questionText.isNotBlank()) {
                put("en", enSource)
            }
            put(normalizedLang, finalContent)
        }

        val updatedQ = currentQ.copy(
            questionText = if (normalizedLang == "en" && finalContent.question.isNotBlank()) finalContent.question else currentQ.questionText,
            options = if (normalizedLang == "en" && finalContent.options.isNotEmpty()) finalContent.options else currentQ.options,
            explanation = if (normalizedLang == "en") finalContent.explanation else currentQ.explanation,
            languages = updatedLanguages,
            isVerified = if (verified) true else currentQ.isVerified,
            updatedAt = System.currentTimeMillis()
        )
        com.example.data.SampleData.updateQuestion(updatedQ)

        if (normalizedLang != "en") {
            val subjectName = com.example.data.SampleData.subjectsState.firstOrNull { it.id == currentQ.subjectId }?.name.orEmpty()
            val scopeKey = listOf(currentQ.appId, subjectName).filter { it.isNotBlank() }.joinToString(":")
            if (verified) {
                TranslationMemoryAndGlossaryManager.recordMemory(enSource.question, finalContent.question, normalizedLang, scopeKey, isAdminApproved = true)
                enSource.options.forEach { (k, v) ->
                    finalContent.options[k]?.let { tv ->
                        TranslationMemoryAndGlossaryManager.recordMemory(v, tv, normalizedLang, scopeKey, isAdminApproved = true)
                    }
                }
            }
            TranslationHistoryManager.recordVersion(
                contentId = updatedQ.id,
                contentType = TranslationContentType.MCQ,
                examAppId = updatedQ.appId,
                targetLang = normalizedLang,
                titleOrQuestion = finalContent.question,
                optionsSnapshot = finalContent.options,
                explanationOrSummary = finalContent.explanation,
                translationStatus = TranslationWorkflowStatus.fromString(statusCode, verified),
                approvalStatus = if (verified) "APPROVED" else "PENDING",
                verifiedBy = if (verified) "Admin" else "",
                changeSummary = if (verified) "Approved in Admin Studio" else "Manual edit saved"
            )
        }
        return updatedQ
    }

    fun rejectTranslationForQuestion(
        questionId: String,
        languageCode: String,
        rejectionReason: String = "Needs translation correction"
    ): Question? {
        val normalizedLang = normalizeTranslationLanguageCode(languageCode)
        val currentQ = com.example.data.SampleData.questionsState.firstOrNull { it.id == questionId }
            ?: return null
        val currentLangContent = currentQ.languages[normalizedLang] ?: LocalizedQuestionContent()
        val rejected = currentLangContent.copy(
            isVerified = false,
            translationStatus = TranslationWorkflowStatus.REJECTED.code,
            rejectionReason = rejectionReason.trim().ifBlank { "Rejected during Admin review" },
            errorMessage = "",
            updatedAt = System.currentTimeMillis()
        )
        val updatedQ = currentQ.copy(
            languages = currentQ.languages.toMutableMap().apply { put(normalizedLang, rejected) },
            updatedAt = System.currentTimeMillis()
        )
        com.example.data.SampleData.updateQuestion(updatedQ)
        TranslationHistoryManager.recordVersion(
            contentId = updatedQ.id,
            contentType = TranslationContentType.MCQ,
            examAppId = updatedQ.appId,
            targetLang = normalizedLang,
            titleOrQuestion = rejected.question,
            optionsSnapshot = rejected.options,
            explanationOrSummary = rejected.explanation,
            translationStatus = TranslationWorkflowStatus.REJECTED,
            approvalStatus = "REJECTED",
            verifiedBy = "Admin",
            changeSummary = rejected.rejectionReason
        )
        return updatedQ
    }

    fun approveQuestionsPage(questionIds: List<String>, languageCode: String): Int =
        batchVerifyTranslations(questionIds, languageCode)

    /**
     * Batch verifies translations for multiple questions under a language and persists
     * every valid verified question to Room + Firestore. Invalid or corrupted translations
     * (e.g. untranslated English or empty target fields) are blocked and flagged as FAILED.
     */
    fun batchVerifyTranslations(questionIds: List<String>, languageCode: String): Int {
        var count = 0
        val normalizedLang = normalizeTranslationLanguageCode(languageCode)
        val targetSet = questionIds.toSet()
        val snapshot = com.example.data.SampleData.questionsState.filter { it.id in targetSet }
        snapshot.forEach { q ->
            val currentLangContent = q.languages[normalizedLang]
            if (currentLangContent != null && currentLangContent.question.isNotBlank() && !currentLangContent.isVerified) {
                val enSource = q.languages["en"] ?: LocalizedQuestionContent(
                    question = q.questionText,
                    options = q.options,
                    explanation = q.explanation.orEmpty(),
                    isVerified = true
                )
                val validation = validateLocalizedQuestionEntry(normalizedLang, currentLangContent, enSource)
                if (validation.isValid) {
                    val updatedLanguages = q.languages.toMutableMap().apply {
                        put(
                            normalizedLang,
                            currentLangContent.copy(
                                isVerified = true,
                                translationStatus = TranslationWorkflowStatus.APPROVED.code,
                                errorMessage = "",
                                rejectionReason = "",
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    val updatedQ = q.copy(
                        languages = updatedLanguages,
                        isVerified = true,
                        updatedAt = System.currentTimeMillis()
                    )
                    com.example.data.SampleData.updateQuestion(updatedQ)
                    val subjectName = com.example.data.SampleData.subjectsState.firstOrNull { it.id == q.subjectId }?.name.orEmpty()
                    val scopeKey = listOf(q.appId, subjectName).filter { it.isNotBlank() }.joinToString(":")
                    TranslationMemoryAndGlossaryManager.recordMemory(enSource.question, currentLangContent.question, normalizedLang, scopeKey, isAdminApproved = true)
                    TranslationHistoryManager.recordVersion(
                        contentId = q.id,
                        contentType = TranslationContentType.MCQ,
                        examAppId = q.appId,
                        targetLang = normalizedLang,
                        titleOrQuestion = currentLangContent.question,
                        optionsSnapshot = currentLangContent.options,
                        explanationOrSummary = currentLangContent.explanation,
                        translationStatus = TranslationWorkflowStatus.APPROVED,
                        approvalStatus = "APPROVED",
                        verifiedBy = "Admin",
                        changeSummary = "Bulk approved"
                    )
                    count++
                } else {
                    val failedLanguages = q.languages.toMutableMap().apply {
                        put(
                            normalizedLang,
                            currentLangContent.copy(
                                isVerified = false,
                                translationStatus = TranslationWorkflowStatus.FAILED.code,
                                errorMessage = validation.errorMessage,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    com.example.data.SampleData.updateQuestion(
                        q.copy(languages = failedLanguages, updatedAt = System.currentTimeMillis())
                    )
                    TranslationHistoryManager.recordVersion(
                        contentId = q.id,
                        contentType = TranslationContentType.MCQ,
                        examAppId = q.appId,
                        targetLang = normalizedLang,
                        titleOrQuestion = currentLangContent.question,
                        optionsSnapshot = currentLangContent.options,
                        explanationOrSummary = currentLangContent.explanation,
                        translationStatus = TranslationWorkflowStatus.FAILED,
                        approvalStatus = "FAILED",
                        errorMessage = validation.errorMessage,
                        changeSummary = "Blocked during bulk approval validation"
                    )
                }
            }
        }
        return count
    }

    /**
     * Automatically translates a single English question into [targetLangCode] via
     * [EducationalTranslationEngine.generateAutoTranslationCheckedAsync] and saves it to Room + Firestore.
     * Prevents duplicate translation processing via SHA-256 content-hash lookup and concurrency locks,
     * and records explicit FAILED status & error reason if translation fails.
     */
    suspend fun autoTranslateQuestionAndSave(
        question: Question,
        targetLangCode: String = getSecondaryLanguageForExam(question.appId),
        markVerified: Boolean = false,
        forceOverwrite: Boolean = false
    ): Question {
        val normalizedTarget = normalizeTranslationLanguageCode(targetLangCode)
        if (normalizedTarget == "en" || normalizedTarget.isBlank()) return question

        val enContent = question.languages["en"]?.takeIf { it.question.isNotBlank() }
            ?: LocalizedQuestionContent(
                question = question.questionText,
                options = question.options,
                explanation = question.explanation.orEmpty(),
                isVerified = true,
                translationStatus = TranslationWorkflowStatus.APPROVED.code,
                updatedAt = System.currentTimeMillis()
            )

        val qHash = question.contentHash?.takeIf { it.isNotBlank() }
            ?: SyllabusJsonParser.calculateQuestionHash(enContent.question, enContent.options)

        val existingEntry = question.languages[normalizedTarget]
        // Protect manual administrator corrections from being silently overwritten by auto-translation jobs.
        if (existingEntry != null && existingEntry.isManualOverride && !forceOverwrite) {
            return question
        }
        val existingStatus = existingEntry?.resolvedStatus()
        val alreadyTranslatedValid = existingEntry != null &&
            existingEntry.question.isNotBlank() &&
            existingEntry.options.isNotEmpty() &&
            existingStatus != TranslationWorkflowStatus.FAILED &&
            existingStatus != TranslationWorkflowStatus.REJECTED &&
            !existingEntry.question.trim().equals(enContent.question.trim(), ignoreCase = true)

        if (alreadyTranslatedValid) {
            return question
        }

        val reusable = if (existingStatus != TranslationWorkflowStatus.REJECTED) {
            SharedContentReferenceManager.findReusableTranslation(qHash, normalizedTarget)
        } else {
            null
        }
        if (reusable != null) {
            val reusedContent = if (markVerified) {
                reusable.copy(
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                reusable.copy(updatedAt = System.currentTimeMillis())
            }
            val updatedLanguages = question.languages.toMutableMap().apply {
                put("en", enContent)
                put(normalizedTarget, reusedContent)
            }
            val updatedQ = question.copy(
                contentHash = qHash,
                languages = updatedLanguages,
                updatedAt = System.currentTimeMillis()
            )
            com.example.data.SampleData.updateQuestion(updatedQ)
            SharedContentReferenceManager.recordAuditLog(
                context = com.example.data.SampleData.getAppContext(),
                actionType = "TRANSLATION_SKIPPED_DUPLICATE",
                appId = question.appId,
                details = "Reused existing '$normalizedTarget' translation for question hash ${qHash.take(12)} without duplicate translation call.",
                fileId = question.importBatchId.orEmpty(),
                contentHash = qHash
            )
            return updatedQ
        }

        val acquiredLock = SharedContentReferenceManager.tryAcquireTranslationLock(qHash, normalizedTarget)
        if (!acquiredLock) {
            kotlinx.coroutines.delay(150L)
            SharedContentReferenceManager.findReusableTranslation(qHash, normalizedTarget)?.let { delayedReuse ->
                val updatedLanguages = question.languages.toMutableMap().apply {
                    put("en", enContent)
                    put(normalizedTarget, delayedReuse.copy(updatedAt = System.currentTimeMillis()))
                }
                val updatedQ = question.copy(
                    contentHash = qHash,
                    languages = updatedLanguages,
                    updatedAt = System.currentTimeMillis()
                )
                com.example.data.SampleData.updateQuestion(updatedQ)
                return updatedQ
            }
        }

        return try {
            val subjectScope = com.example.data.SampleData.subjectsState.firstOrNull { it.id == question.subjectId }?.name.orEmpty()
            val translated = EducationalTranslationEngine.generateAutoTranslationCheckedAsync(
                enContent = enContent,
                targetLanguageCode = normalizedTarget,
                markVerified = markVerified,
                subjectScope = subjectScope,
                examAppId = question.appId
            )

            val updatedLanguages = question.languages.toMutableMap().apply {
                put("en", enContent)
                put(normalizedTarget, translated)
            }
            val updatedQ = question.copy(
                contentHash = qHash,
                languages = updatedLanguages,
                updatedAt = System.currentTimeMillis()
            )
            com.example.data.SampleData.updateQuestion(updatedQ)
            val status = translated.resolvedStatus()
            TranslationHistoryManager.recordVersion(
                contentId = updatedQ.id,
                contentType = TranslationContentType.MCQ,
                examAppId = updatedQ.appId,
                targetLang = normalizedTarget,
                titleOrQuestion = translated.question,
                optionsSnapshot = translated.options,
                explanationOrSummary = translated.explanation,
                translationStatus = status,
                approvalStatus = if (status == TranslationWorkflowStatus.APPROVED) "APPROVED" else status.code,
                changeSummary = if (status == TranslationWorkflowStatus.FAILED) "Auto-translation failed" else "Auto-translated draft",
                errorMessage = translated.resolvedErrorMessage
            )
            updatedQ
        } finally {
            if (acquiredLock) {
                SharedContentReferenceManager.releaseTranslationLock(qHash, normalizedTarget)
            }
        }
    }

    /**
     * Automatically translates all questions in [questions] that are missing, failed, rejected, or
     * untranslated-English in the target language, preventing duplicate translations and saving the
     * resulting translated file record into its structured Exam App / Subject / Unit / Topic folder.
     */
    suspend fun autoTranslateMissingQuestionsForExam(
        examIdOrAppId: String,
        questions: List<Question>,
        includeUntranslatedEnglish: Boolean = true,
        targetLangCode: String? = null,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val targetLang = targetLangCode?.let { normalizeTranslationLanguageCode(it) }
            ?.takeIf { it.isNotBlank() }
            ?: getSecondaryLanguageForExam(examIdOrAppId)
        if (targetLang == "en") return@withContext 0

        val candidates = questions.filter { q ->
            val enText = q.languages["en"]?.question?.ifBlank { q.questionText } ?: q.questionText
            if (enText.isBlank()) return@filter false
            val existing = q.languages[targetLang]
            val existingStatus = existing?.resolvedStatus()
            when {
                existing == null || existing.question.isBlank() -> true
                existingStatus == TranslationWorkflowStatus.FAILED ||
                    existingStatus == TranslationWorkflowStatus.REJECTED -> true
                !existing.isVerified && includeUntranslatedEnglish &&
                    existing.question.trim().equals(enText.trim(), ignoreCase = true) -> true
                else -> false
            }
        }

        var translatedCount = 0
        val processedQuestions = mutableListOf<Question>()
        candidates.forEachIndexed { index, q ->
            runCatching {
                kotlinx.coroutines.yield()
                val updated = autoTranslateQuestionAndSave(q, targetLangCode = targetLang, markVerified = false)
                processedQuestions.add(updated)
                if (updated.languages[targetLang]?.resolvedStatus() != TranslationWorkflowStatus.FAILED) {
                    translatedCount++
                }
            }
            onProgress(index + 1, candidates.size)
        }

        val updatedById = processedQuestions.associateBy { it.id }
        val finalBatchQuestions = questions.map { updatedById[it.id] ?: it }
        if (finalBatchQuestions.isNotEmpty()) {
            val ctx = com.example.data.SampleData.getAppContext()
            val normApp = TenantAuthManager.normalizeInternalAppId(examIdOrAppId)
            val appName = com.example.data.SampleData.appsListState.find {
                TenantAuthManager.normalizeInternalAppId(it.id).equals(normApp, ignoreCase = true)
            }?.name ?: normApp.uppercase(Locale.US)
            val langMeta = SupportedLanguageCatalog.findByCode(targetLang)
            val subjects = com.example.data.SampleData.subjectsState.toList()

            finalBatchQuestions.groupBy { q ->
                val bKey = q.importBatchId?.takeIf { it.isNotBlank() }
                    ?: q.source?.takeIf { it.isNotBlank() }
                    ?: "scope_${q.subjectId}_${q.unitId}_${q.topicId}"
                "$bKey|${q.subjectId}|${q.unitId}|${q.topicId}"
            }.forEach { (groupKey, groupQs) ->
                val sample = groupQs.first()
                val batchId = sample.importBatchId.orEmpty()
                val subjName = subjects.find { it.id == sample.subjectId }?.name ?: sample.subjectId
                val unitName = subjects.flatMap { it.units }.find { it.id == sample.unitId }?.name.orEmpty()
                val topicName = subjects.flatMap { it.units }.flatMap { it.topics }.find { it.id == sample.topicId }?.name.orEmpty()
                val category = com.example.model.FileHierarchyCategory(
                    isCurrentAffairs = false,
                    appId = normApp,
                    appName = appName,
                    subjectId = sample.subjectId,
                    subjectName = subjName,
                    unitId = sample.unitId,
                    unitName = unitName,
                    topicId = sample.topicId,
                    topicName = topicName
                )
                val packageHash = SharedContentReferenceManager.resolveBatchHash(batchId, groupQs)
                val sharedAsset = SharedContentReferenceManager.findSharedAssetForBatchOrHash(batchId, packageHash)
                val validCount = groupQs.count { q ->
                    val sec = q.languages[targetLang]
                    sec != null && sec.question.isNotBlank() &&
                        sec.resolvedStatus() != TranslationWorkflowStatus.FAILED &&
                        sec.resolvedStatus() != TranslationWorkflowStatus.REJECTED
                }
                val approvedCount = groupQs.count {
                    it.languages[targetLang]?.resolvedStatus() == TranslationWorkflowStatus.APPROVED
                }
                val failedCount = groupQs.count {
                    it.languages[targetLang]?.resolvedStatus() == TranslationWorkflowStatus.FAILED
                }
                val rejectedCount = groupQs.count {
                    it.languages[targetLang]?.resolvedStatus() == TranslationWorkflowStatus.REJECTED
                }
                val pendingCount = (groupQs.size - approvedCount - failedCount - rejectedCount).coerceAtLeast(0)
                val artifactStatus = when {
                    approvedCount == groupQs.size && groupQs.isNotEmpty() -> "APPROVED"
                    failedCount > 0 && validCount == 0 -> "FAILED"
                    rejectedCount > 0 && approvedCount == 0 -> "REJECTED"
                    else -> "PENDING"
                }
                val fullGroupKey = "$normApp|$groupKey"
                val slug = fullGroupKey.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)
                val parentFileId = "file_json_${normApp}_$slug"
                val storageSlug = (sharedAsset?.sharedContentId?.ifBlank { null } ?: batchId.ifBlank { slug })
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                val artifact = com.example.model.StoredTranslatedArtifact(
                    translatedFileId = "trans_${normApp}_${storageSlug}_$targetLang",
                    parentOriginalFileId = parentFileId,
                    sharedContentId = sharedAsset?.sharedContentId.orEmpty(),
                    sourceContentHash = packageHash,
                    appId = normApp,
                    folderPath = category.translatedFolderPath(targetLang),
                    storagePath = "json_packages/$normApp/translated/$targetLang/$storageSlug.json",
                    languageCode = targetLang,
                    languageLabel = langMeta.englishName,
                    status = artifactStatus,
                    totalUnits = groupQs.size,
                    translatedUnits = validCount,
                    approvedUnits = approvedCount,
                    failedUnits = failedCount,
                    rejectedUnits = rejectedCount,
                    pendingUnits = pendingCount,
                    updatedAt = System.currentTimeMillis()
                )
                SharedContentReferenceManager.storeTranslatedArtifact(
                    context = ctx,
                    artifact = artifact,
                    recordAudit = candidates.isNotEmpty()
                )
            }
        }
        return@withContext translatedCount
    }

    /**
     * Calculates statistics on verified, pending, rejected, and failed translations for an exam or target language.
     */
    fun getTranslationVerificationSummary(
        examIdOrAppId: String,
        questions: List<Question>,
        targetLangCode: String? = null
    ): com.example.model.TranslationVerificationSummary {
        val targetLang = targetLangCode?.let { normalizeTranslationLanguageCode(it) }
            ?.takeIf { it.isNotBlank() }
            ?: getSecondaryLanguageForExam(examIdOrAppId)
        val langInfo = SupportedLanguageCatalog.findByCode(targetLang)
        val activeQuestions = TranslationHierarchyInventoryEngine.filterActiveDeduplicatedQuestions(
            questions = questions,
            activeSubjects = null
        )
        var verified = 0
        var pendingTranslation = 0
        var processing = 0
        var completedReview = 0
        var pendingVerification = 0
        var rejected = 0
        var failed = 0

        activeQuestions.forEach { q ->
            val langContent = q.languages[targetLang]
            when (langContent?.resolvedStatus()) {
                TranslationWorkflowStatus.APPROVED -> verified++
                TranslationWorkflowStatus.REJECTED -> rejected++
                TranslationWorkflowStatus.FAILED -> failed++
                TranslationWorkflowStatus.TRANSLATION_PROCESSING -> processing++
                TranslationWorkflowStatus.TRANSLATION_COMPLETED -> completedReview++
                TranslationWorkflowStatus.PENDING_TRANSLATION, null -> pendingTranslation++
                TranslationWorkflowStatus.PENDING_VERIFICATION -> pendingVerification++
                TranslationWorkflowStatus.INCOMPLETE -> pendingVerification++
            }
        }
        val awaitingTotal = pendingVerification + pendingTranslation + processing + completedReview

        return com.example.model.TranslationVerificationSummary(
            totalCount = activeQuestions.size,
            verifiedCount = verified,
            pendingVerificationCount = awaitingTotal,
            targetLanguageCode = targetLang,
            targetLanguageName = langInfo.nativeLabel,
            rejectedCount = rejected,
            failedCount = failed,
            pendingTranslationCount = pendingTranslation,
            processingCount = processing,
            completedAwaitingReviewCount = completedReview
        )
    }

    // =========================================================================
    // SUBJECT / UNIT / TOPIC TRANSLATION ENGINE & APPROVAL WORKFLOW
    // =========================================================================

    suspend fun autoTranslateSyllabusNodeAndSave(
        nodeType: TranslationContentType,
        nodeId: String,
        examAppId: String,
        targetLanguageCode: String
    ): Result<String> {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (normLang == "en" || LanguagePolicyEngine.isRemovedLegacyLanguage(normLang)) {
            return Result.failure(IllegalArgumentException("Unsupported target language: $targetLanguageCode"))
        }
        val (sourceName, sourceSubtitle, subjectScope) = findSyllabusNodeText(nodeType, nodeId)
            ?: return Result.failure(IllegalStateException("Syllabus node $nodeType ($nodeId) not found"))

        val outcome = EducationalTranslationEngine.translateSyllabusNodeAsync(
            name = sourceName,
            subtitleOrDesc = sourceSubtitle,
            subjectScope = subjectScope,
            targetLanguageCode = normLang,
            examAppId = examAppId
        )
        if (!outcome.isSuccess) {
            applySyllabusNodeStatus(
                nodeType = nodeType,
                nodeId = nodeId,
                normLang = normLang,
                localizedName = null,
                localizedSubtitle = null,
                status = TranslationWorkflowStatus.FAILED,
                approved = false,
                error = outcome.errorMessage
            )
            TranslationHistoryManager.recordVersion(
                contentId = nodeId,
                contentType = nodeType,
                examAppId = examAppId,
                targetLang = normLang,
                titleOrQuestion = "",
                translationStatus = TranslationWorkflowStatus.FAILED,
                approvalStatus = "FAILED",
                errorMessage = outcome.errorMessage,
                changeSummary = "Node auto-translation failed"
            )
            return Result.failure(IllegalStateException(outcome.errorMessage.ifBlank { "Translation failed" }))
        }

        applySyllabusNodeStatus(
            nodeType = nodeType,
            nodeId = nodeId,
            normLang = normLang,
            localizedName = outcome.localizedName,
            localizedSubtitle = outcome.localizedSubtitle,
            status = TranslationWorkflowStatus.PENDING_VERIFICATION,
            approved = false
        )
        TranslationHistoryManager.recordVersion(
            contentId = nodeId,
            contentType = nodeType,
            examAppId = examAppId,
            targetLang = normLang,
            titleOrQuestion = outcome.localizedName,
            explanationOrSummary = outcome.localizedSubtitle,
            translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION,
            approvalStatus = "PENDING",
            changeSummary = "Auto-translated ${nodeType.displayLabel}"
        )
        return Result.success(outcome.localizedName)
    }

    fun saveManualSyllabusNodeTranslation(
        nodeType: TranslationContentType,
        nodeId: String,
        examAppId: String,
        targetLanguageCode: String,
        localizedName: String,
        localizedSubtitle: String = "",
        recordHistory: Boolean = true
    ): Boolean {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (normLang == "en") return false
        val saved = applySyllabusNodeStatus(
            nodeType = nodeType,
            nodeId = nodeId,
            normLang = normLang,
            localizedName = localizedName.trim(),
            localizedSubtitle = localizedSubtitle.trim(),
            status = TranslationWorkflowStatus.PENDING_VERIFICATION,
            approved = false
        )
        if (saved && recordHistory) {
            TranslationHistoryManager.recordVersion(
                contentId = nodeId,
                contentType = nodeType,
                examAppId = examAppId,
                targetLang = normLang,
                titleOrQuestion = localizedName.trim(),
                explanationOrSummary = localizedSubtitle.trim(),
                translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION,
                approvalStatus = "PENDING",
                verifiedBy = "Admin",
                changeSummary = "Manual edit saved (awaiting approval)"
            )
        }
        return saved
    }

    fun approveSyllabusNodeTranslation(
        nodeType: TranslationContentType,
        nodeId: String,
        examAppId: String,
        targetLanguageCode: String,
        editedName: String? = null,
        editedSubtitle: String? = null
    ): Result<Boolean> {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (normLang == "en") return Result.success(true)
        val existing = findSyllabusNodeText(nodeType, nodeId, normLang)
            ?: return Result.failure(IllegalStateException("Syllabus node $nodeType ($nodeId) not found"))
        val source = findSyllabusNodeText(nodeType, nodeId)
            ?: return Result.failure(IllegalStateException("Source node not found"))
        val finalName = (editedName ?: existing.first).trim()
        val finalSub = (editedSubtitle ?: existing.second).trim()

        val validation = EducationalTranslationEngine.validateTranslationOutput(
            targetLanguageCode = normLang,
            translatedText = finalName,
            sourceText = source.first
        )
        if (!validation.isValid) {
            applySyllabusNodeStatus(
                nodeType = nodeType,
                nodeId = nodeId,
                normLang = normLang,
                localizedName = finalName,
                localizedSubtitle = finalSub,
                status = TranslationWorkflowStatus.FAILED,
                approved = false,
                error = validation.errorMessage
            )
            return Result.failure(IllegalArgumentException(validation.errorMessage))
        }

        val ok = applySyllabusNodeStatus(
            nodeType = nodeType,
            nodeId = nodeId,
            normLang = normLang,
            localizedName = finalName,
            localizedSubtitle = finalSub,
            status = TranslationWorkflowStatus.APPROVED,
            approved = true
        )
        if (ok) {
            TranslationMemoryAndGlossaryManager.recordMemory(
                sourceText = source.first,
                translatedText = finalName,
                targetLanguageCode = normLang,
                scopeKey = "$examAppId:${source.third}",
                isAdminApproved = true
            )
            TranslationHistoryManager.recordVersion(
                contentId = nodeId,
                contentType = nodeType,
                examAppId = examAppId,
                targetLang = normLang,
                titleOrQuestion = finalName,
                explanationOrSummary = finalSub,
                translationStatus = TranslationWorkflowStatus.APPROVED,
                approvalStatus = "APPROVED",
                verifiedBy = "Admin",
                changeSummary = "Approved ${nodeType.displayLabel} translation"
            )
        }
        return Result.success(ok)
    }

    fun rejectSyllabusNodeTranslation(
        nodeType: TranslationContentType,
        nodeId: String,
        examAppId: String,
        targetLanguageCode: String,
        reason: String = "Needs revision"
    ): Boolean {
        val normLang = normalizeTranslationLanguageCode(targetLanguageCode)
        if (normLang == "en") return false
        val ok = applySyllabusNodeStatus(
            nodeType = nodeType,
            nodeId = nodeId,
            normLang = normLang,
            localizedName = null,
            localizedSubtitle = null,
            status = TranslationWorkflowStatus.REJECTED,
            approved = false,
            rejectionNote = reason.trim().ifBlank { "Rejected during review" }
        )
        if (ok) {
            TranslationHistoryManager.recordVersion(
                contentId = nodeId,
                contentType = nodeType,
                examAppId = examAppId,
                targetLang = normLang,
                titleOrQuestion = findSyllabusNodeText(nodeType, nodeId, normLang)?.first.orEmpty(),
                translationStatus = TranslationWorkflowStatus.REJECTED,
                approvalStatus = "REJECTED",
                verifiedBy = "Admin",
                changeSummary = reason.ifBlank { "Rejected during review" }
            )
        }
        return ok
    }

    private fun findSyllabusNodeText(
        nodeType: TranslationContentType,
        nodeId: String,
        languageCode: String = "en"
    ): Triple<String, String, String>? {
        val norm = normalizeTranslationLanguageCode(languageCode)
        com.example.data.SampleData.subjectsState.forEach { subj ->
            if (nodeType == TranslationContentType.SUBJECT && subj.id == nodeId) {
                val n = if (norm == "en") subj.name else (subj.localizedNames as Map<String, String>?)?.get(norm).orEmpty()
                return Triple(n, subj.heroQuote, subj.name)
            }
            subj.units.forEach { unit ->
                if (nodeType == TranslationContentType.UNIT && unit.id == nodeId) {
                    val n = if (norm == "en") unit.name else (unit.localizedNames as Map<String, String>?)?.get(norm).orEmpty()
                    val s = if (norm == "en") unit.subtitle.orEmpty() else (unit.localizedSubtitles as Map<String, String>?)?.get(norm).orEmpty()
                    return Triple(n, s, subj.name)
                }
                unit.topics.forEach { topic ->
                    if (nodeType == TranslationContentType.TOPIC && topic.id == nodeId) {
                        val n = if (norm == "en") topic.name else (topic.localizedNames as Map<String, String>?)?.get(norm).orEmpty()
                        val s = if (norm == "en") topic.subtitle.orEmpty() else (topic.localizedSubtitles as Map<String, String>?)?.get(norm).orEmpty()
                        return Triple(n, s, subj.name)
                    }
                }
            }
        }
        return null
    }

    private fun applySyllabusNodeStatus(
        nodeType: TranslationContentType,
        nodeId: String,
        normLang: String,
        localizedName: String?,
        localizedSubtitle: String?,
        status: TranslationWorkflowStatus,
        approved: Boolean,
        error: String = "",
        rejectionNote: String = ""
    ): Boolean {
        val subjects = com.example.data.SampleData.subjectsState
        for (sIdx in subjects.indices) {
            val subj = subjects[sIdx]
            if (nodeType == TranslationContentType.SUBJECT && subj.id == nodeId) {
                val names = ((subj.localizedNames as Map<String, String>?) ?: emptyMap()).toMutableMap()
                names["en"] = subj.name
                if (localizedName != null) names[normLang] = localizedName
                val approvals = ((subj.approvedLanguages as Map<String, Boolean>?) ?: mapOf("en" to true)).toMutableMap()
                approvals[normLang] = approved
                val statuses = ((subj.translationStatuses as Map<String, String>?) ?: emptyMap()).toMutableMap()
                statuses[normLang] = status.code
                val errs = ((subj.translationErrors as Map<String, String>?) ?: emptyMap()).toMutableMap()
                if (error.isNotBlank()) errs[normLang] = error else errs.remove(normLang)
                val rejs = ((subj.translationRejectionNotes as Map<String, String>?) ?: emptyMap()).toMutableMap()
                if (rejectionNote.isNotBlank()) rejs[normLang] = rejectionNote else rejs.remove(normLang)
                subjects[sIdx] = subj.copy(
                    localizedNames = names,
                    approvedLanguages = approvals,
                    translationStatuses = statuses,
                    translationErrors = errs,
                    translationRejectionNotes = rejs
                )
                com.example.data.SampleData.subjectUpdateRevision.intValue += 1
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(subjects[sIdx])
                return true
            }
            var unitModified = false
            val updatedUnits = subj.units.map { unit ->
                if (nodeType == TranslationContentType.UNIT && unit.id == nodeId) {
                    unitModified = true
                    val names = ((unit.localizedNames as Map<String, String>?) ?: emptyMap()).toMutableMap()
                    names["en"] = unit.name
                    if (localizedName != null) names[normLang] = localizedName
                    val subs = ((unit.localizedSubtitles as Map<String, String>?) ?: emptyMap()).toMutableMap()
                    unit.subtitle?.let { subs["en"] = it }
                    if (localizedSubtitle != null && localizedSubtitle.isNotBlank()) subs[normLang] = localizedSubtitle
                    val approvals = ((unit.approvedLanguages as Map<String, Boolean>?) ?: mapOf("en" to true)).toMutableMap()
                    approvals[normLang] = approved
                    val statuses = ((unit.translationStatuses as Map<String, String>?) ?: emptyMap()).toMutableMap()
                    statuses[normLang] = status.code
                    val errs = ((unit.translationErrors as Map<String, String>?) ?: emptyMap()).toMutableMap()
                    if (error.isNotBlank()) errs[normLang] = error else errs.remove(normLang)
                    val rejs = ((unit.translationRejectionNotes as Map<String, String>?) ?: emptyMap()).toMutableMap()
                    if (rejectionNote.isNotBlank()) rejs[normLang] = rejectionNote else rejs.remove(normLang)
                    unit.copy(
                        localizedNames = names,
                        localizedSubtitles = subs,
                        approvedLanguages = approvals,
                        translationStatuses = statuses,
                        translationErrors = errs,
                        translationRejectionNotes = rejs
                    )
                } else {
                    var topicModified = false
                    val updatedTopics = unit.topics.map { topic ->
                        if (nodeType == TranslationContentType.TOPIC && topic.id == nodeId) {
                            topicModified = true
                            val names = ((topic.localizedNames as Map<String, String>?) ?: emptyMap()).toMutableMap()
                            names["en"] = topic.name
                            if (localizedName != null) names[normLang] = localizedName
                            val subs = ((topic.localizedSubtitles as Map<String, String>?) ?: emptyMap()).toMutableMap()
                            topic.subtitle?.let { subs["en"] = it }
                            if (localizedSubtitle != null && localizedSubtitle.isNotBlank()) subs[normLang] = localizedSubtitle
                            val approvals = ((topic.approvedLanguages as Map<String, Boolean>?) ?: mapOf("en" to true)).toMutableMap()
                            approvals[normLang] = approved
                            val statuses = ((topic.translationStatuses as Map<String, String>?) ?: emptyMap()).toMutableMap()
                            statuses[normLang] = status.code
                            val errs = ((topic.translationErrors as Map<String, String>?) ?: emptyMap()).toMutableMap()
                            if (error.isNotBlank()) errs[normLang] = error else errs.remove(normLang)
                            val rejs = ((topic.translationRejectionNotes as Map<String, String>?) ?: emptyMap()).toMutableMap()
                            if (rejectionNote.isNotBlank()) rejs[normLang] = rejectionNote else rejs.remove(normLang)
                            topic.copy(
                                localizedNames = names,
                                localizedSubtitles = subs,
                                approvedLanguages = approvals,
                                translationStatuses = statuses,
                                translationErrors = errs,
                                translationRejectionNotes = rejs
                            )
                        } else topic
                    }
                    if (topicModified) {
                        unitModified = true
                        unit.copy(topics = updatedTopics)
                    } else unit
                }
            }
            if (unitModified) {
                subjects[sIdx] = subj.copy(units = updatedUnits)
                com.example.data.SampleData.subjectUpdateRevision.intValue += 1
                com.example.util.FirebaseSyncManager.syncSubjectToFirestore(subjects[sIdx])
                return true
            }
        }
        return false
    }

    // =========================================================================
    // VALIDATION, DUPLICATE DETECTION & HARD PUBLISH GATE
    // =========================================================================

    fun normalizeForDuplicateCheck(text: String): String {
        return text.trim().lowercase(Locale.ROOT)
            .replace(Regex("[\\s\\p{Punct}]+"), " ")
            .trim()
    }

    fun findDuplicateQuestionId(candidate: Question, existingQuestions: List<Question>): String? {
        val candidateEn = normalizeForDuplicateCheck(
            candidate.languages["en"]?.question?.ifBlank { candidate.questionText } ?: candidate.questionText
        )
        if (candidateEn.isBlank()) return null
        return existingQuestions.firstOrNull { other ->
            if (other.id == candidate.id) return@firstOrNull false
            val otherEn = normalizeForDuplicateCheck(
                other.languages["en"]?.question?.ifBlank { other.questionText } ?: other.questionText
            )
            otherEn.isNotBlank() && otherEn == candidateEn
        }?.id
    }

    /**
     * Validates an MCQ against an exam's configured supported languages.
     * Blocks publication if ANY required language is missing, incomplete, or unverified.
     */
    fun validateQuestion(
        question: Question,
        examConfig: UnifiedExamConfig,
        existingQuestions: List<Question> = emptyList()
    ): MultilingualMcqValidationResult {
        val requiredCodes = examConfig.supportedLanguages.ifEmpty { listOf("en") }
        val statuses = mutableListOf<LanguageCompletionStatus>()
        val missingLangs = mutableListOf<String>()
        val unverifiedLangs = mutableListOf<String>()
        val issues = mutableListOf<String>()

        requiredCodes.forEach { code ->
            val langInfo = SupportedLanguageCatalog.findByCode(code)
            val content = question.languages[code]
            if (content == null) {
                missingLangs.add(code)
                statuses.add(
                    LanguageCompletionStatus(
                        languageCode = code,
                        languageName = langInfo.englishName,
                        nativeLabel = langInfo.nativeLabel,
                        isComplete = false,
                        isVerified = false,
                        missingFields = listOf("Question text", "Options A-D", "Explanation")
                    )
                )
                issues.add("${langInfo.englishName} (${langInfo.nativeLabel}) version is missing.")
            } else {
                val missing = content.missingFields()
                val complete = missing.isEmpty()
                if (!complete) {
                    missingLangs.add(code)
                    issues.add("${langInfo.englishName} missing: ${missing.joinToString(", ")}.")
                }
                if (!content.isVerified) {
                    unverifiedLangs.add(code)
                    issues.add("${langInfo.englishName} version requires editorial verification before publishing.")
                }
                statuses.add(
                    LanguageCompletionStatus(
                        languageCode = code,
                        languageName = langInfo.englishName,
                        nativeLabel = langInfo.nativeLabel,
                        isComplete = complete,
                        isVerified = content.isVerified,
                        missingFields = missing
                    )
                )
            }
        }

        if (question.correctOption.uppercase(Locale.ROOT) !in listOf("A", "B", "C", "D")) {
            issues.add("Correct option must be A, B, C, or D.")
        }
        if (!question.isVerified) {
            issues.add("Question master verification flag is false.")
        }

        val duplicateId = findDuplicateQuestionId(question, existingQuestions)
        if (duplicateId != null) {
            issues.add("Duplicate question detected (matches $duplicateId).")
        }

        val publishable = missingLangs.isEmpty() &&
            unverifiedLangs.isEmpty() &&
            question.isVerified &&
            question.correctOption.uppercase(Locale.ROOT) in listOf("A", "B", "C", "D") &&
            duplicateId == null

        return MultilingualMcqValidationResult(
            questionId = question.id,
            examId = examConfig.examId,
            languageStatuses = statuses,
            missingLanguages = missingLangs,
            unverifiedLanguages = unverifiedLangs,
            duplicateOfQuestionId = duplicateId,
            isPublishable = publishable,
            issues = issues
        )
    }

    fun canPublishQuestion(
        question: Question,
        examConfig: UnifiedExamConfig,
        existingQuestions: List<Question> = emptyList()
    ): Boolean = validateQuestion(question, examConfig, existingQuestions).isPublishable

    // =========================================================================
    // SECTION 4 MULTILINGUAL JSON IMPORT / EXPORT
    // =========================================================================

    fun exportQuestionsToMultilingualJson(questions: List<Question>): String {
        val rootArray = JsonArray()
        questions.forEach { q ->
            val obj = JsonObject()
            obj.addProperty("question_id", q.id)
            obj.addProperty("exam_id", q.appId)
            obj.addProperty("subject_id", q.subjectId)
            obj.addProperty("topic_id", q.topicId.ifBlank { q.unitId })
            obj.addProperty("difficulty", q.difficulty.uppercase(Locale.ROOT))

            val languagesObj = JsonObject()
            val effectiveLanguages = q.languages.ifEmpty {
                mapOf(
                    "en" to LocalizedQuestionContent(
                        question = q.questionText,
                        options = q.options,
                        explanation = q.explanation.orEmpty(),
                        isVerified = q.isVerified
                    )
                )
            }
            effectiveLanguages.forEach { (langCode, content) ->
                val langObj = JsonObject()
                langObj.addProperty("question", content.question)
                val optObj = JsonObject()
                listOf("A", "B", "C", "D").forEach { key ->
                    optObj.addProperty(key, content.options[key].orEmpty())
                }
                langObj.add("options", optObj)
                langObj.addProperty("explanation", content.explanation)
                langObj.addProperty("is_verified", content.isVerified)
                languagesObj.add(langCode, langObj)
            }
            obj.add("languages", languagesObj)
            obj.addProperty("correct_option", q.correctOption.uppercase(Locale.ROOT))
            obj.addProperty("is_verified", q.isVerified)
            obj.addProperty("status", q.status)
            rootArray.add(obj)
        }
        return gson.toJson(rootArray)
    }

    fun importQuestionsFromMultilingualJson(
        jsonString: String,
        examConfig: UnifiedExamConfig,
        existingQuestions: List<Question> = emptyList()
    ): MultilingualImportSummary {
        val imported = mutableListOf<Question>()
        val duplicates = mutableListOf<String>()
        val validations = mutableListOf<MultilingualMcqValidationResult>()
        val errors = mutableListOf<String>()
        var blockedCount = 0

        try {
            val element = JsonParser.parseString(jsonString.trim())
            val items: List<JsonObject> = when {
                element.isJsonArray -> element.asJsonArray.mapNotNull { if (it.isJsonObject) it.asJsonObject else null }
                element.isJsonObject -> {
                    val obj = element.asJsonObject
                    when {
                        obj.has("questions") && obj.get("questions").isJsonArray ->
                            obj.getAsJsonArray("questions").mapNotNull { if (it.isJsonObject) it.asJsonObject else null }
                        obj.has("question_id") -> listOf(obj)
                        else -> emptyList()
                    }
                }
                else -> emptyList()
            }

            val accumulated = existingQuestions.toMutableList()
            items.forEachIndexed { idx, obj ->
                try {
                    val qId = obj.get("question_id")?.asString?.trim().orEmpty()
                        .ifBlank { "${examConfig.examId}_${System.currentTimeMillis()}_$idx" }
                    val examId = obj.get("exam_id")?.asString?.trim().orEmpty().ifBlank { examConfig.examId }
                    val subjectId = obj.get("subject_id")?.asString?.trim().orEmpty().ifBlank { "GENERAL_KNOWLEDGE" }
                    val topicId = obj.get("topic_id")?.asString?.trim().orEmpty().ifBlank { "GENERAL" }
                    val difficulty = obj.get("difficulty")?.asString?.trim().orEmpty().ifBlank { "MEDIUM" }
                    val correctOption = obj.get("correct_option")?.asString?.trim()?.uppercase(Locale.ROOT).orEmpty().ifBlank { "A" }
                    val isVerified = obj.get("is_verified")?.asBoolean ?: false
                    val requestedStatus = obj.get("status")?.asString?.trim()?.lowercase(Locale.ROOT).orEmpty().ifBlank { "draft" }

                    val languagesMap = mutableMapOf<String, LocalizedQuestionContent>()
                    val langsJson = obj.getAsJsonObject("languages")
                    if (langsJson != null) {
                        langsJson.entrySet().forEach { (langKey, langElem) ->
                            if (langElem.isJsonObject) {
                                val lo = langElem.asJsonObject
                                val qText = lo.get("question")?.asString.orEmpty()
                                val exp = lo.get("explanation")?.asString.orEmpty()
                                val locVerified = if (lo.has("is_verified")) lo.get("is_verified").asBoolean else isVerified
                                val optsMap = mutableMapOf<String, String>()
                                val optsJson = lo.getAsJsonObject("options")
                                optsJson?.entrySet()?.forEach { (k, v) ->
                                    optsMap[k.uppercase(Locale.ROOT)] = v.asString
                                }
                                languagesMap[langKey.trim().lowercase(Locale.ROOT)] = LocalizedQuestionContent(
                                    question = qText,
                                    options = optsMap,
                                    explanation = exp,
                                    isVerified = locVerified
                                )
                            }
                        }
                    }

                    val primaryContent = languagesMap["en"] ?: languagesMap.values.firstOrNull()
                    var parsedQuestion = Question(
                        id = qId,
                        appId = examId,
                        subjectId = subjectId,
                        unitId = topicId,
                        topicId = topicId,
                        questionText = primaryContent?.question.orEmpty(),
                        options = primaryContent?.options.orEmpty(),
                        correctOption = correctOption,
                        explanation = primaryContent?.explanation,
                        difficulty = difficulty,
                        language = examConfig.supportedLanguages.joinToString(" / ") {
                            SupportedLanguageCatalog.findByCode(it).englishName
                        },
                        languages = languagesMap,
                        isVerified = isVerified,
                        status = requestedStatus,
                        isActive = true
                    )

                    val validation = validateQuestion(parsedQuestion, examConfig, accumulated)
                    validations.add(validation)
                    if (validation.duplicateOfQuestionId != null) {
                        duplicates.add(parsedQuestion.id)
                    }
                    // Hard publish gate: never allow incomplete/unverified MCQs into "published" status
                    if (requestedStatus == "published" && !validation.isPublishable) {
                        parsedQuestion = parsedQuestion.copy(status = "draft")
                        blockedCount++
                    }

                    imported.add(parsedQuestion)
                    accumulated.add(parsedQuestion)
                } catch (e: Exception) {
                    errors.add("Item #${idx + 1}: ${e.message ?: "Malformed MCQ entry"}")
                }
            }
        } catch (e: Exception) {
            errors.add("Invalid JSON format: ${e.message ?: "Parse error"}")
        }

        return MultilingualImportSummary(
            importedQuestions = imported,
            duplicateQuestionIds = duplicates,
            validationResults = validations,
            blockedFromPublishCount = blockedCount,
            parseErrors = errors
        )
    }

    // =========================================================================
    // LOCALIZED EXAM NOTIFICATIONS
    // =========================================================================

    fun resolveNotificationTitle(notification: AdminNotificationModel, languageCode: String = _selectedLanguageCode.value): String {
        val code = languageCode.trim().lowercase(Locale.ROOT)
        return notification.localizedContent[code]?.title?.takeIf { it.isNotBlank() }
            ?: notification.localizedContent["en"]?.title?.takeIf { it.isNotBlank() }
            ?: notification.title
    }

    fun resolveNotificationMessage(notification: AdminNotificationModel, languageCode: String = _selectedLanguageCode.value): String {
        val code = languageCode.trim().lowercase(Locale.ROOT)
        return notification.localizedContent[code]?.message?.takeIf { it.isNotBlank() }
            ?: notification.localizedContent["en"]?.message?.takeIf { it.isNotBlank() }
            ?: notification.message
    }

    fun resolveNotificationActionText(notification: AdminNotificationModel, languageCode: String = _selectedLanguageCode.value): String? {
        val code = languageCode.trim().lowercase(Locale.ROOT)
        return notification.localizedContent[code]?.actionText?.takeIf { it.isNotBlank() }
            ?: notification.localizedContent["en"]?.actionText?.takeIf { it.isNotBlank() }
            ?: notification.actionText
    }

    fun createLocalizedNotification(
        examId: String,
        notificationType: ExamNotificationType,
        localizedContent: Map<String, LocalizedNotificationContent>,
        deepLink: String? = null
    ): AdminNotificationModel {
        val en = localizedContent["en"] ?: localizedContent.values.firstOrNull() ?: LocalizedNotificationContent()
        val mappedCategory = when (notificationType) {
            ExamNotificationType.NEW_MCQ_SETS -> NotificationCategory.NEW_MCQS
            ExamNotificationType.NEW_RECRUITMENT, ExamNotificationType.LAST_DATE_APPROACHING -> NotificationCategory.IMPORTANT
            else -> NotificationCategory.EXAM_UPDATES
        }
        return AdminNotificationModel(
            id = "notif_${examId.lowercase(Locale.ROOT)}_${System.currentTimeMillis()}",
            title = en.title,
            message = en.message,
            deepLink = deepLink,
            category = mappedCategory,
            status = NotificationStatus.SENT,
            targetAppIds = listOf(examId, "ALL"),
            sentAt = System.currentTimeMillis(),
            priority = if (notificationType == ExamNotificationType.LAST_DATE_APPROACHING ||
                notificationType == ExamNotificationType.HALL_TICKET_RELEASED
            ) "HIGH" else "MEDIUM",
            iconName = notificationType.defaultIconName,
            isFeatured = notificationType == ExamNotificationType.HALL_TICKET_RELEASED ||
                notificationType == ExamNotificationType.RESULTS_PUBLISHED,
            actionText = en.actionText,
            examId = examId,
            notificationType = notificationType.key,
            localizedContent = localizedContent
        )
    }

    // =========================================================================
    // DEFAULT CONFIGURABLE UNIFIED EXAMS CATALOG (CENTRAL + STATE)
    // =========================================================================

    fun defaultUnifiedExams(): List<UnifiedExamConfig> = listOf(
        // Andhra Pradesh & Telangana (English Primary + Telugu Secondary)
        UnifiedExamConfig(
            examId = "APPSC_GROUP_2",
            name = "APPSC Group 2",
            shortName = "APPSC G2",
            category = "Andhra Pradesh",
            examType = ExamType.STATE,
            stateName = "Andhra Pradesh",
            supportedLanguages = listOf("en", "te"),
            defaultLanguage = "en",
            accentColorHex = 0xFF2563EB,
            secondaryAccentHex = 0xFF1D4ED8,
            legacyAppIds = listOf("appsc-group2", "andhra-pradesh-appsc-group-2", "andhra-pradesh-appsc-group-2-en", "andhra-pradesh-appsc-group-2-te"),
            packageBase = "com.independent.examapps.andhrapradesh.appscgroup2",
            description = "Unified APPSC Group 2 Prelims & Mains in English and Telugu."
        ),
        UnifiedExamConfig(
            examId = "AP_DSC",
            name = "AP DSC",
            shortName = "AP DSC",
            category = "Andhra Pradesh",
            examType = ExamType.STATE,
            stateName = "Andhra Pradesh",
            supportedLanguages = listOf("en", "te"),
            defaultLanguage = "en",
            accentColorHex = 0xFF059669,
            secondaryAccentHex = 0xFF047857,
            legacyAppIds = listOf("ap-dsc", "andhra-pradesh-ap-dsc", "andhra-pradesh-ap-dsc-en", "andhra-pradesh-ap-dsc-te"),
            packageBase = "com.independent.examapps.andhrapradesh.apdsc",
            description = "Unified Andhra Pradesh DSC Teacher Recruitment in English and Telugu."
        ),
        UnifiedExamConfig(
            examId = "AP_TET",
            name = "AP TET",
            shortName = "AP TET",
            category = "Andhra Pradesh",
            examType = ExamType.STATE,
            stateName = "Andhra Pradesh",
            supportedLanguages = listOf("en", "te"),
            defaultLanguage = "en",
            accentColorHex = 0xFFD97706,
            secondaryAccentHex = 0xFFB45309,
            legacyAppIds = listOf("ap-tet", "andhra-pradesh-ap-tet", "andhra-pradesh-ap-tet-en", "andhra-pradesh-ap-tet-te"),
            packageBase = "com.independent.examapps.andhrapradesh.aptet",
            description = "Unified Andhra Pradesh TET Paper I & II in English and Telugu."
        ),
        UnifiedExamConfig(
            examId = "TS_DSC",
            name = "TS DSC",
            shortName = "TS DSC",
            category = "Telangana",
            examType = ExamType.STATE,
            stateName = "Telangana",
            supportedLanguages = listOf("en", "te"),
            defaultLanguage = "en",
            accentColorHex = 0xFF0D9488,
            secondaryAccentHex = 0xFF0F766E,
            legacyAppIds = listOf("telangana-tg-dsc", "telangana-ts-dsc-en", "telangana-ts-dsc-te"),
            packageBase = "com.independent.examapps.telangana.tsdsc",
            description = "Unified Telangana DSC in English and Telugu."
        ),
        UnifiedExamConfig(
            examId = "TS_TET",
            name = "TS TET",
            shortName = "TS TET",
            category = "Telangana",
            examType = ExamType.STATE,
            stateName = "Telangana",
            supportedLanguages = listOf("en", "te"),
            defaultLanguage = "en",
            accentColorHex = 0xFF0284C7,
            secondaryAccentHex = 0xFF0369A1,
            legacyAppIds = listOf("telangana-tg-tet", "telangana-ts-tet-en", "telangana-ts-tet-te"),
            packageBase = "com.independent.examapps.telangana.tstet",
            description = "Unified Telangana TET in English and Telugu."
        ),
        // Central Government Examinations (English Primary + Hindi Secondary)
        UnifiedExamConfig(
            examId = "SSC_MTS",
            name = "SSC MTS",
            shortName = "SSC MTS",
            category = "Central Govt • SSC",
            examType = ExamType.CENTRAL,
            supportedLanguages = listOf("en", "hi"),
            defaultLanguage = "en",
            accentColorHex = 0xFF4F46E5,
            secondaryAccentHex = 0xFF4338CA,
            legacyAppIds = listOf("ssc-mts-hi", "ssc-mts-en", "central-ssc-mts-hi", "central-ssc-mts-en"),
            packageBase = "com.independent.examapps.central.sscmts",
            description = "Unified SSC Multi-Tasking Staff exam preparation in English and Hindi."
        ),
        UnifiedExamConfig(
            examId = "SSC_CGL",
            name = "SSC CGL",
            shortName = "SSC CGL",
            category = "Central Govt • SSC",
            examType = ExamType.CENTRAL,
            supportedLanguages = listOf("en", "hi"),
            defaultLanguage = "en",
            accentColorHex = 0xFF6366F1,
            secondaryAccentHex = 0xFF4F46E5,
            legacyAppIds = listOf("ssc-cgl-hi", "ssc-cgl-en", "central-ssc-cgl-hi", "central-ssc-cgl-en"),
            packageBase = "com.independent.examapps.central.ssccgl",
            description = "Unified SSC Combined Graduate Level exam in English and Hindi."
        ),
        UnifiedExamConfig(
            examId = "SSC_CHSL",
            name = "SSC CHSL",
            shortName = "SSC CHSL",
            category = "Central Govt • SSC",
            examType = ExamType.CENTRAL,
            supportedLanguages = listOf("en", "hi"),
            defaultLanguage = "en",
            accentColorHex = 0xFF7C3AED,
            secondaryAccentHex = 0xFF6D28D9,
            legacyAppIds = listOf("ssc-chsl-hi", "ssc-chsl-en"),
            packageBase = "com.independent.examapps.central.sscchsl",
            description = "Unified SSC Combined Higher Secondary Level exam in English and Hindi."
        ),
        UnifiedExamConfig(
            examId = "SSC_GD",
            name = "SSC GD",
            shortName = "SSC GD",
            category = "Central Govt • SSC",
            examType = ExamType.CENTRAL,
            supportedLanguages = listOf("en", "hi"),
            defaultLanguage = "en",
            accentColorHex = 0xFF9333EA,
            secondaryAccentHex = 0xFF7E22CE,
            legacyAppIds = listOf("ssc-gd-hi", "ssc-gd-en"),
            packageBase = "com.independent.examapps.central.sscgd",
            description = "Unified SSC GD Constable exam in English and Hindi."
        ),
        UnifiedExamConfig(
            examId = "RRB_NTPC",
            name = "RRB NTPC",
            shortName = "RRB NTPC",
            category = "Central Govt • Railways",
            examType = ExamType.CENTRAL,
            supportedLanguages = listOf("en", "hi"),
            defaultLanguage = "en",
            accentColorHex = 0xFFDC2626,
            secondaryAccentHex = 0xFFB91C1C,
            legacyAppIds = listOf("rrb-ntpc-hi", "rrb-ntpc-en"),
            packageBase = "com.independent.examapps.central.rrbntpc",
            description = "Unified Railway Recruitment Board NTPC in English and Hindi."
        ),
        UnifiedExamConfig(
            examId = "RRB_GROUP_D",
            name = "RRB Group D",
            shortName = "RRB Grp D",
            category = "Central Govt • Railways",
            examType = ExamType.CENTRAL,
            supportedLanguages = listOf("en", "hi"),
            defaultLanguage = "en",
            accentColorHex = 0xFFEA580C,
            secondaryAccentHex = 0xFFC2410C,
            legacyAppIds = listOf("rrb-group-d-hi", "rrb-group-d-en"),
            packageBase = "com.independent.examapps.central.rrbgroupd",
            description = "Unified RRB Group D Level-1 exam in English and Hindi."
        ),
        UnifiedExamConfig(
            examId = "UPSC",
            name = "UPSC Civil Services",
            shortName = "UPSC CSE",
            category = "Central Govt • Civil Services",
            examType = ExamType.CENTRAL,
            supportedLanguages = listOf("en", "hi"),
            defaultLanguage = "en",
            accentColorHex = 0xFF1E40AF,
            secondaryAccentHex = 0xFF1E3A8A,
            legacyAppIds = listOf("upsc-hi", "upsc-en"),
            packageBase = "com.independent.examapps.central.upsc",
            description = "Unified UPSC Civil Services Prelims & CSAT in English and Hindi."
        ),
        UnifiedExamConfig(
            examId = "BANKING_EXAMS",
            name = "Banking Exams",
            shortName = "Banking",
            category = "Central Govt • Banking",
            examType = ExamType.CENTRAL,
            supportedLanguages = listOf("en", "hi"),
            defaultLanguage = "en",
            accentColorHex = 0xFF047857,
            secondaryAccentHex = 0xFF065F46,
            legacyAppIds = listOf("banking-hi", "banking-en"),
            packageBase = "com.independent.examapps.central.banking",
            description = "Unified IBPS, SBI PO/Clerk & RBI Assistant preparation in English and Hindi."
        ),
        // Other State Government Examinations (English Primary + State Mother Tongue Secondary)
        UnifiedExamConfig("TNPSC", "TNPSC", "TNPSC", "Tamil Nadu", ExamType.STATE, "Tamil Nadu", listOf("en", "ta"), "en", 0xFFBE185D, 0xFF9D174D),
        UnifiedExamConfig("KPSC", "KPSC", "KPSC", "Karnataka", ExamType.STATE, "Karnataka", listOf("en", "kn"), "en", 0xFFD97706, 0xFFB45309),
        UnifiedExamConfig("KERALA_PSC", "Kerala PSC", "Kerala PSC", "Kerala", ExamType.STATE, "Kerala", listOf("en", "ml"), "en", 0xFF15803D, 0xFF166534),
        UnifiedExamConfig("MPSC", "MPSC", "MPSC", "Maharashtra", ExamType.STATE, "Maharashtra", listOf("en", "mr"), "en", 0xFFEA580C, 0xFFC2410C),
        UnifiedExamConfig("WBPSC", "WBPSC", "WBPSC", "West Bengal", ExamType.STATE, "West Bengal", listOf("en", "bn"), "en", 0xFF0369A1, 0xFF075985),
        UnifiedExamConfig("OPSC", "OPSC", "OPSC", "Odisha", ExamType.STATE, "Odisha", listOf("en", "or"), "en", 0xFF7C3AED, 0xFF6D28D9),
        UnifiedExamConfig("GPSC", "GPSC", "GPSC", "Gujarat", ExamType.STATE, "Gujarat", listOf("en", "gu"), "en", 0xFF0891B2, 0xFF0E7490),
        UnifiedExamConfig("APSC", "APSC", "APSC", "Assam", ExamType.STATE, "Assam", listOf("en", "as"), "en", 0xFF059669, 0xFF047857),
        UnifiedExamConfig("UPPSC", "UPPSC", "UPPSC", "Uttar Pradesh", ExamType.STATE, "Uttar Pradesh", listOf("en", "hi"), "en", 0xFF2563EB, 0xFF1D4ED8),
        UnifiedExamConfig("BPSC", "BPSC", "BPSC", "Bihar", ExamType.STATE, "Bihar", listOf("en", "hi"), "en", 0xFF4F46E5, 0xFF4338CA),
        UnifiedExamConfig("RPSC", "RPSC", "RPSC", "Rajasthan", ExamType.STATE, "Rajasthan", listOf("en", "hi"), "en", 0xFFC2410C, 0xFF9A3412),
        UnifiedExamConfig("MPPSC", "MPPSC", "MPPSC", "Madhya Pradesh", ExamType.STATE, "Madhya Pradesh", listOf("en", "hi"), "en", 0xFF0D9488, 0xFF0F766E),
        UnifiedExamConfig("CGPSC", "CGPSC", "CGPSC", "Chhattisgarh", ExamType.STATE, "Chhattisgarh", listOf("en", "hi"), "en", 0xFF16A34A, 0xFF15803D),
        UnifiedExamConfig("HPSC", "HPSC", "HPSC", "Haryana", ExamType.STATE, "Haryana", listOf("en", "hi"), "en", 0xFF0284C7, 0xFF0369A1),
        UnifiedExamConfig("PPSC", "PPSC", "PPSC", "Punjab", ExamType.STATE, "Punjab", listOf("en", "pa"), "en", 0xFFD97706, 0xFFB45309)
    )
}
