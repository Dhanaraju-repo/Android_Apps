package com.example.util

import com.example.data.SampleData
import com.example.model.AppTenantModel
import com.example.model.ExamType
import com.example.model.SupportedLanguage
import com.example.model.SupportedLanguageCatalog
import com.example.model.UnifiedExamConfig
import com.example.model.normalizeTranslationLanguageCode
import java.util.Locale

/**
 * Single source of truth for the platform-wide Unified Two-Language System:
 * - State Government Exam Apps: English + State's Official Mother Language
 * - Central Government Exam Apps: English + Hindi

 */
object LanguagePolicyEngine {
    /**
     * Resolves the complete two-language configuration for an app.
     * English is always the source/master language; the second language is
     * strict and must match the app's configured medium.
     */
    fun resolveConfiguredLanguageCodesForApp(
        appIdOrExamId: String,
        app: AppTenantModel? = null
    ): List<String> {
        val resolvedApp = app ?: SampleData.appsListState.firstOrNull {
            it.id.equals(appIdOrExamId, ignoreCase = true) ||
                it.legacyAppIds.any { legacy -> legacy.equals(appIdOrExamId, ignoreCase = true) }
        }
        val explicit = buildList {
            resolvedApp?.supportedLanguages.orEmpty().forEach { code ->
                normalizeSupportedCodeOrNull(code)?.let(::add)
            }
            resolvedApp?.allowedLanguages.orEmpty().forEach { code ->
                normalizeSupportedCodeOrNull(code)?.let(::add)
            }
            resolvedApp?.medium?.let { normalizeSupportedCodeOrNull(it)?.let(::add) }
            resolvedApp?.primaryLanguage?.let { normalizeSupportedCodeOrNull(it)?.let(::add) }
            resolvedApp?.languageCode?.let { normalizeSupportedCodeOrNull(it)?.let(::add) }
        }.filter { it.isNotBlank() }.distinct()

        val secondary = explicit.firstOrNull { it != "en" }
            ?: resolveSecondaryLanguageCode(appIdOrExamId, resolvedApp)
        return listOf("en", secondary).distinct()
    }

    fun resolveTranslationOptionsForApp(appIdOrExamId: String): List<SupportedLanguage> =
        resolveConfiguredLanguageCodesForApp(appIdOrExamId)
            .filter { it != "en" }
            .map { SupportedLanguageCatalog.findByCode(it) }

    fun resolveEligibleAppsForLanguage(languageCode: String): List<AppTenantModel> {
        val normalized = normalizeSupportedCodeOrNull(languageCode) ?: return emptyList()
        return SampleData.appsListState.filter { app ->
            resolveConfiguredLanguageCodesForApp(app.id, app).contains(normalized)
        }.distinctBy { it.id }
    }

    /**
     * Returns all distinct non-English translation target languages configured across the 264 apps,
     * prioritizing Telugu ("te") and Hindi ("hi") first, followed by remaining regional mediums.
     */
    fun resolveAllAvailableTranslationOptionsAcrossApps(): List<SupportedLanguage> {
        val apps = SampleData.appsListState.ifEmpty { com.example.data.ExamAppsData.allExams }
        val discoveredCodes = apps
            .flatMap { app -> resolveConfiguredLanguageCodesForApp(app.id, app) }
            .map { normalizeTranslationLanguageCode(it) }
            .filter { it.isNotBlank() && it != "en" && !isRemovedLegacyLanguage(it) }
            .distinct()
        val priority = listOf("te", "hi", "kn", "ta", "ml", "mr", "gu", "or", "bn", "as", "pa", "mni")
        val sorted = discoveredCodes.sortedWith(
            compareBy<String> { code ->
                val idx = priority.indexOf(code)
                if (idx >= 0) idx else priority.size
            }.thenBy { it }
        )
        return sorted.map { SupportedLanguageCatalog.findByCode(it) }
    }

    private val STATE_MOTHER_LANGUAGE_MAP = mapOf(
        "andhra pradesh" to "te",
        "telangana" to "te",
        "karnataka" to "kn",
        "tamil nadu" to "ta",
        "kerala" to "ml",
        "maharashtra" to "mr",
        "gujarat" to "gu",
        "odisha" to "or",
        "west bengal" to "bn",
        "tripura" to "bn",
        "assam" to "as",
        "punjab" to "pa",
        "manipur" to "mni",
        "uttar pradesh" to "hi",
        "bihar" to "hi",
        "rajasthan" to "hi",
        "madhya pradesh" to "hi",
        "haryana" to "hi",
        "jharkhand" to "hi",
        "uttarakhand" to "hi",
        "chhattisgarh" to "hi",
        "himachal pradesh" to "hi",
        "delhi" to "hi"
    )

    private val CENTRAL_EXAM_KEYWORDS = listOf(
        "central", "ssc", "rrb", "upsc", "banking", "ibps", "sbi", "rbi",
        "ctet", "kvs", "nvs", "nda", "cds", "afcat", "capf", "epfo", "gate", "ugc"
    )

    fun isRemovedLegacyLanguage(rawCodeOrName: String?): Boolean {
        val normalized = rawCodeOrName
            ?.trim()
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        if (normalized.isBlank()) return false
        return normalized == "ur" ||
            normalized == "urd" ||
            normalized == "urdu" ||
            normalized.contains("urdu") ||
            normalized == "اردو"
    }

    fun isCentralGovernmentApp(appIdOrExamId: String, app: AppTenantModel? = null, exam: UnifiedExamConfig? = null): Boolean {
        if (exam?.examType == ExamType.CENTRAL) return true
        if (exam?.examType == ExamType.STATE) return false

        val catLower = (app?.category ?: exam?.category ?: "").lowercase(Locale.ROOT)
        val regionLower = (app?.region ?: "").lowercase(Locale.ROOT)
        val idLower = appIdOrExamId.trim().lowercase(Locale.ROOT)
        val nameLower = (app?.name ?: exam?.name ?: "").lowercase(Locale.ROOT)

        if (STATE_MOTHER_LANGUAGE_MAP.keys.any { state ->
                catLower.contains(state) || regionLower.contains(state) || idLower.startsWith(state.replace(" ", "-"))
            }
        ) {
            return false
        }
        return CENTRAL_EXAM_KEYWORDS.any { kw ->
            catLower.contains(kw) || regionLower.contains(kw) || idLower.contains(kw) || nameLower.contains(kw)
        }
    }

    private val STATE_ABBREVIATION_MAP = mapOf(
        "appsc" to "te",
        "ap_dsc" to "te",
        "ap-dsc" to "te",
        "ap_tet" to "te",
        "ap-tet" to "te",
        "tspsc" to "te",
        "tnpsc" to "ta",
        "kpsc" to "kn",
        "mpsc" to "mr",
        "gpsc" to "gu",
        "opsc" to "or",
        "wbpsc" to "bn",
        "wbcsc" to "bn",
        "apsc" to "as",
        "ppsc" to "pa"
    )

    fun resolveStateMotherLanguageCode(stateOrCategory: String): String? {
        val lower = stateOrCategory.trim().lowercase(Locale.ROOT)
        if (lower.isBlank()) return null
        STATE_MOTHER_LANGUAGE_MAP.entries.firstOrNull { (state, _) ->
            lower.contains(state) || lower.contains(state.replace(" ", "-"))
        }?.let { return it.value }

        STATE_ABBREVIATION_MAP.entries.firstOrNull { (abbrev, _) ->
            lower.contains(abbrev)
        }?.let { return it.value }

        if (lower.startsWith("ap_") || lower.startsWith("ap-") || lower.startsWith("apsc")) {
            return "te"
        }
        return null
    }

    fun resolveSecondaryLanguageCode(
        appIdOrExamId: String,
        app: AppTenantModel? = null,
        exam: UnifiedExamConfig? = null
    ): String {
        val resolvedApp = app ?: SampleData.appsListState.firstOrNull {
            it.id.equals(appIdOrExamId, ignoreCase = true) ||
                it.legacyAppIds.any { legacy -> legacy.equals(appIdOrExamId, ignoreCase = true) }
        }
        if (isCentralGovernmentApp(appIdOrExamId, resolvedApp, exam)) {
            return "hi"
        }

        // Check state mapping first, then explicit non-English language on the app/exam config.
        val stateCandidate = resolveStateMotherLanguageCode(
            listOfNotNull(
                exam?.stateName,
                resolvedApp?.region,
                resolvedApp?.category,
                exam?.category,
                appIdOrExamId
            ).joinToString(" ")
        )
        if (!stateCandidate.isNullOrBlank() && stateCandidate != "en" && !isRemovedLegacyLanguage(stateCandidate)) {
            return stateCandidate
        }

        val appDeclared = resolvedApp?.supportedLanguages
            ?.mapNotNull { normalizeSupportedCodeOrNull(it) }
            ?.firstOrNull { it != "en" }
        if (!appDeclared.isNullOrBlank()) return appDeclared

        val examDeclared = exam?.supportedLanguages
            ?.mapNotNull { normalizeSupportedCodeOrNull(it) }
            ?.firstOrNull { it != "en" }
        if (!examDeclared.isNullOrBlank()) return examDeclared

        val appLangField = listOfNotNull(resolvedApp?.medium, resolvedApp?.primaryLanguage, resolvedApp?.languageCode)
            .mapNotNull { normalizeSupportedCodeOrNull(it) }
            .firstOrNull { it != "en" }
        return appLangField ?: "hi"
    }

    fun resolveTwoLanguageCodes(
        appIdOrExamId: String,
        app: AppTenantModel? = null,
        exam: UnifiedExamConfig? = null
    ): List<String> {
        val secondary = resolveSecondaryLanguageCode(appIdOrExamId, app, exam)
        return listOf("en", secondary).distinct()
    }

    fun resolveTargetTranslationLanguage(appIdOrExamId: String): List<String> {
        val secondary = resolveSecondaryLanguageCode(appIdOrExamId)
        return if (secondary == "en" || secondary.isBlank()) emptyList() else listOf(secondary)
    }

    fun resolveTwoSupportedLanguages(
        appIdOrExamId: String,
        app: AppTenantModel? = null,
        exam: UnifiedExamConfig? = null
    ): List<SupportedLanguage> {
        return resolveTwoLanguageCodes(appIdOrExamId, app, exam)
            .map { SupportedLanguageCatalog.findByCode(it) }
    }

    fun resolveLanguagesForExam(
        appIdOrExamId: String,
        app: AppTenantModel? = null,
        exam: UnifiedExamConfig? = null
    ): List<SupportedLanguage> = resolveTwoSupportedLanguages(appIdOrExamId, app, exam)

    fun resolveLanguageCodes(
        appId: String,
        category: String = "",
        examName: String = "",
        explicitSecondaryCode: String? = null
    ): List<String> {
        val syntheticExam = UnifiedExamConfig(
            examId = appId,
            name = examName.ifBlank { appId },
            shortName = examName.ifBlank { appId },
            category = category,
            examType = if (isCentralGovernmentApp(appId, exam = UnifiedExamConfig(examId = appId, name = examName, shortName = examName, category = category, examType = ExamType.STATE, supportedLanguages = listOf("en")))) ExamType.CENTRAL else ExamType.STATE,
            supportedLanguages = listOfNotNull("en", explicitSecondaryCode).distinct()
        )
        return resolveTwoLanguageCodes(appId, exam = syntheticExam)
    }

    fun normalizeLanguageList(
        appId: String,
        rawCodes: List<String>,
        examType: ExamType,
        stateName: String = "",
        category: String = ""
    ): List<String> {
        val cleanSecondary = rawCodes
            .mapNotNull { normalizeSupportedCodeOrNull(it) }
            .firstOrNull { it != "en" }
        val syntheticExam = UnifiedExamConfig(
            examId = appId,
            name = appId,
            shortName = appId,
            category = category,
            stateName = stateName,
            examType = examType,
            supportedLanguages = listOfNotNull("en", cleanSecondary).distinct()
        )
        return resolveTwoLanguageCodes(appId, exam = syntheticExam)
    }

    fun normalizeSupportedCodeOrNull(raw: String?): String? {
        if (isRemovedLegacyLanguage(raw)) return null
        val norm = normalizeTranslationLanguageCode(raw)
        if (norm.isBlank() || isRemovedLegacyLanguage(norm)) return null
        return norm
    }
}
