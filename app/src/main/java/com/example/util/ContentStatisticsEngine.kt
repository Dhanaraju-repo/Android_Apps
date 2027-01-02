package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.SampleData
import com.example.model.ContentLevel
import com.example.model.ContentSourceMigrationReport
import com.example.model.ExamContentSourceModel
import com.example.model.PdfDocumentModel
import com.example.model.PracticeSetModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.model.WebUrlContentModel
import com.example.ui.components.CompactDashboardStat
import com.example.ui.theme.EntityColorScheme
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ValidatedWebsiteUrlResult(
    val isValid: Boolean,
    val normalizedUrl: String = "",
    val host: String = "",
    val isHttps: Boolean = false,
    val errorMessage: String? = null
)

data class JsonHierarchyExtractionSummary(
    val identifiedTopics: List<String> = emptyList(),
    val identifiedSets: List<String> = emptyList(),
    val identifiedSubtopics: List<String> = emptyList(),
    val topicsCount: Int = 0,
    val setsCount: Int = 0,
    val subtopicsCount: Int = 0,
    val mcqsCount: Int = 0
)

data class TopicHierarchicalStats(
    val appId: String,
    val subjectId: String,
    val unitId: String,
    val topicId: String,
    val contentSourceModel: ExamContentSourceModel,
    val setsCount: Int,
    val subtopicsCount: Int,
    val mcqsCount: Int,
    val pdfCount: Int,
    val directPdf: PdfDocumentModel?,
    val urlCount: Int,
    val directUrl: WebUrlContentModel?,
    val lastUpdatedAt: Long = 0L
) {
    val isPdfAvailable: Boolean get() = pdfCount > 0 && directPdf != null
    val isUrlAvailable: Boolean get() = urlCount > 0 && directUrl != null
}

data class UnitHierarchicalStats(
    val appId: String,
    val subjectId: String,
    val unitId: String,
    val contentSourceModel: ExamContentSourceModel,
    val topicsCount: Int,
    val setsCount: Int,
    val subtopicsCount: Int,
    val mcqsCount: Int,
    val directPdfCount: Int,
    val totalPdfCount: Int,
    val directPdf: PdfDocumentModel?,
    val directUrlCount: Int,
    val totalUrlCount: Int,
    val directUrl: WebUrlContentModel?,
    val lastUpdatedAt: Long = 0L
) {
    val hasDirectPdf: Boolean get() = directPdfCount > 0 && directPdf != null
    val hasDirectUrl: Boolean get() = directUrlCount > 0 && directUrl != null
}

data class SubjectHierarchicalStats(
    val appId: String,
    val subjectId: String,
    val contentSourceModel: ExamContentSourceModel,
    val unitsCount: Int,
    val topicsCount: Int,
    val setsCount: Int,
    val subtopicsCount: Int,
    val mcqsCount: Int,
    val directPdfCount: Int,
    val totalPdfCount: Int,
    val directPdf: PdfDocumentModel?,
    val directUrlCount: Int,
    val totalUrlCount: Int,
    val directUrl: WebUrlContentModel?,
    val lastUpdatedAt: Long = 0L
) {
    val hasDirectPdf: Boolean get() = directPdfCount > 0 && directPdf != null
    val hasDirectUrl: Boolean get() = directUrlCount > 0 && directUrl != null
}

data class ExamAppHierarchicalStats(
    val appId: String,
    val contentSourceModel: ExamContentSourceModel,
    val subjectsCount: Int,
    val unitsCount: Int,
    val topicsCount: Int,
    val setsCount: Int,
    val subtopicsCount: Int,
    val mcqsCount: Int,
    val pdfsCount: Int,
    val urlsCount: Int
)

sealed class DirectStudentNavigationTarget {
    data class OpenPdfDirectly(
        val pdf: PdfDocumentModel,
        val subjectId: String,
        val unitId: String,
        val topicId: String,
        val subject: Subject? = null,
        val topic: TopicModel? = null
    ) : DirectStudentNavigationTarget()

    data class OpenWebsiteUrlDirectly(
        val urlContent: WebUrlContentModel,
        val subjectId: String,
        val unitId: String,
        val topicId: String
    ) : DirectStudentNavigationTarget()

    data class NavigateToUnitsScreen(
        val subject: Subject
    ) : DirectStudentNavigationTarget()

    data class NavigateToTopicsScreen(
        val subject: Subject,
        val unit: UnitModel
    ) : DirectStudentNavigationTarget()

    data class NavigateToSetsAndSubtopicsScreen(
        val subject: Subject,
        val unit: UnitModel,
        val topic: TopicModel
    ) : DirectStudentNavigationTarget()

    data class NavigateToDirectMcqPractice(
        val subjectId: String,
        val unitId: String,
        val topicId: String,
        val title: String
    ) : DirectStudentNavigationTarget()

    data class EmptyContentState(
        val level: ContentLevel,
        val sourceModel: ExamContentSourceModel,
        val message: String
    ) : DirectStudentNavigationTarget()
}

/**
 * Centralized Content Source Consistency, External Website URL Validator,
 * Direct Student Navigation Resolver, and Hierarchical Statistics Engine.
 */
object ContentStatisticsEngine {

    private val BLOCKED_URL_SCHEMES = setOf(
        "javascript", "data", "file", "content", "intent",
        "vbscript", "about", "blob", "chrome", "ftp", "ws", "wss"
    )

    private val DOMAIN_ONLY_REGEX = Regex(
        """^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+(:[0-9]{1,5})?(/.*)?$"""
    )

    /**
     * Validates an external Website URL, ensuring HTTP/HTTPS safety and blocking malicious schemes.
     */
    fun validateWebsiteUrl(rawUrl: String): ValidatedWebsiteUrlResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return ValidatedWebsiteUrlResult(
                isValid = false,
                errorMessage = "Please enter an external website URL."
            )
        }
        if (trimmed.any { it == '\n' || it == '\r' || it == '\t' || it == ' ' }) {
            return ValidatedWebsiteUrlResult(
                isValid = false,
                errorMessage = "Website URL cannot contain spaces or line breaks."
            )
        }

        val lower = trimmed.lowercase(Locale.US)
        val colonIndex = lower.indexOf(':')
        val slashIndex = lower.indexOf('/')
        if (colonIndex > 0 && (slashIndex == -1 || colonIndex < slashIndex)) {
            val schemeCandidate = lower.substring(0, colonIndex)
            if (schemeCandidate in BLOCKED_URL_SCHEMES) {
                return ValidatedWebsiteUrlResult(
                    isValid = false,
                    errorMessage = "Blocked unsafe URL scheme '$schemeCandidate:'. Only HTTPS/HTTP website URLs are permitted."
                )
            }
            if (schemeCandidate != "https" && schemeCandidate != "http" && !schemeCandidate.all { it.isLetterOrDigit() || it == '.' || it == '-' }) {
                return ValidatedWebsiteUrlResult(
                    isValid = false,
                    errorMessage = "Unsupported URL scheme '$schemeCandidate:'. Use an https:// website link."
                )
            }
        }

        val candidateWithScheme = when {
            lower.startsWith("https://") || lower.startsWith("http://") -> trimmed
            lower.contains("://") -> {
                val badScheme = lower.substringBefore("://")
                return ValidatedWebsiteUrlResult(
                    isValid = false,
                    errorMessage = "Unsupported URL protocol '$badScheme://'. Only https:// or http:// websites are supported."
                )
            }
            DOMAIN_ONLY_REGEX.matches(trimmed) -> "https://$trimmed"
            else -> {
                return ValidatedWebsiteUrlResult(
                    isValid = false,
                    errorMessage = "Invalid website URL format. Enter a complete URL such as https://example.gov.in/resource."
                )
            }
        }

        return try {
            val parsedUri = URI(candidateWithScheme)
            val scheme = parsedUri.scheme?.lowercase(Locale.US).orEmpty()
            if (scheme != "https" && scheme != "http") {
                return ValidatedWebsiteUrlResult(
                    isValid = false,
                    errorMessage = "Only HTTPS or HTTP website URLs are allowed."
                )
            }
            if (!parsedUri.userInfo.isNullOrBlank()) {
                return ValidatedWebsiteUrlResult(
                    isValid = false,
                    errorMessage = "Website URLs containing embedded credentials are not permitted."
                )
            }
            val host = parsedUri.host?.trim()?.lowercase(Locale.US).orEmpty()
            if (host.isBlank() || (!host.contains('.') && host != "localhost")) {
                return ValidatedWebsiteUrlResult(
                    isValid = false,
                    errorMessage = "Website URL must include a valid domain name (e.g., https://appsc.ap.gov.in)."
                )
            }
            val tld = host.substringAfterLast('.', "")
            if (host != "localhost" && (tld.length < 2 || !tld.all { it.isLetterOrDigit() })) {
                return ValidatedWebsiteUrlResult(
                    isValid = false,
                    errorMessage = "Website URL domain has an invalid top-level domain '.$tld'."
                )
            }
            ValidatedWebsiteUrlResult(
                isValid = true,
                normalizedUrl = parsedUri.toASCIIString(),
                host = host.removePrefix("www."),
                isHttps = scheme == "https",
                errorMessage = null
            )
        } catch (e: Exception) {
            ValidatedWebsiteUrlResult(
                isValid = false,
                errorMessage = "Malformed website URL: ${e.message ?: "invalid syntax"}"
            )
        }
    }

    /**
     * Opens an external website URL safely in the device browser without exposing private app tokens or state.
     */
    fun openExternalUrlSafely(
        context: Context,
        rawUrl: String,
        onError: ((String) -> Unit)? = null
    ): Boolean {
        val validation = validateWebsiteUrl(rawUrl)
        if (!validation.isValid) {
            val msg = validation.errorMessage ?: "Invalid or unavailable external website link."
            onError?.invoke(msg) ?: runCatching {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            return false
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validation.normalizedUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            val msg = "Unable to open external link (${validation.host}). Please check if a browser is installed."
            onError?.invoke(msg) ?: runCatching {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            false
        }
    }

    fun normalizeAppId(appId: String): String {
        val trimmed = appId.trim()
        if (trimmed.isBlank()) return SampleData.currentActiveAppId.value
        return TenantAuthManager.normalizeInternalAppId(trimmed).ifBlank { trimmed }
    }

    private fun matchesAppId(candidateAppId: String, targetAppId: String): Boolean {
        val a = candidateAppId.trim()
        val b = targetAppId.trim()
        if (a.equals(b, ignoreCase = true)) return true
        val normA = TenantAuthManager.normalizeInternalAppId(a)
        val normB = TenantAuthManager.normalizeInternalAppId(b)
        return normA.isNotBlank() && normA.equals(normB, ignoreCase = true)
    }

    /**
     * Counts existing active JSON MCQs, PDFs, and Website URLs for a given Exam App.
     */
    fun getExistingContentCountsForApp(appId: String): Triple<Int, Int, Int> {
        val cleanAppId = appId.trim().ifBlank { SampleData.currentActiveAppId.value }
        val mcqs = SampleData.getActiveQuestionsForApp(cleanAppId).size
        val pdfs = SampleData.pdfDocumentsState.count { doc ->
            matchesAppId(doc.appId, cleanAppId)
        }
        val urls = SampleData.webUrlContentsState.count { u ->
            matchesAppId(u.appId, cleanAppId)
        }
        return Triple(mcqs, pdfs, urls)
    }

    /**
     * Resolves the active ExamContentSourceModel for an Exam App.
     * Priority:
     * 1. Explicit model configured in SampleData.appContentSourceModelState or AppTenantModel.
     * 2. Existing non-empty content in that Exam App (URLs -> URL, PDFs -> PDF, MCQs -> JSON).
     * 3. Default ExamContentSourceModel.JSON.
     */
    fun getExamContentSourceModel(appId: String): ExamContentSourceModel {
        val cleanAppId = appId.trim().ifBlank { SampleData.currentActiveAppId.value }
        val normAppId = normalizeAppId(cleanAppId)

        SampleData.getConfiguredExamContentSourceModel(cleanAppId)?.let { return it }
        SampleData.getConfiguredExamContentSourceModel(normAppId)?.let { return it }

        val (mcqs, pdfs, urls) = getExistingContentCountsForApp(cleanAppId)
        return when {
            urls > 0 && mcqs == 0 && pdfs == 0 -> ExamContentSourceModel.URL
            pdfs > 0 && mcqs == 0 && urls == 0 -> ExamContentSourceModel.PDF
            mcqs > 0 -> ExamContentSourceModel.JSON
            urls > 0 -> ExamContentSourceModel.URL
            pdfs > 0 -> ExamContentSourceModel.PDF
            else -> {
                val tenantModel = SampleData.appsListState.find {
                    matchesAppId(it.id, cleanAppId)
                }?.resolvedContentSourceModel
                tenantModel ?: ExamContentSourceModel.JSON
            }
        }
    }

    /**
     * Multi-format learning content mode is enabled globally: an Exam App is never
     * locked to a single content source (MCQ JSON, Theory URL/Notes, and PDF coexist).
     */
    @Suppress("UNUSED_PARAMETER")
    fun getEstablishedContentSourceLock(appId: String): ExamContentSourceModel? = null

    /**
     * Permits MCQ JSON, PDF study materials, and Theory URLs/notes to coexist
     * simultaneously under the same Exam App, Subject, Unit, or Topic.
     */
    @Suppress("UNUSED_PARAMETER")
    fun validateContentSourceForExam(
        appId: String,
        requestedType: ExamContentSourceModel,
        isCurrentAffairs: Boolean = false
    ): Result<Unit> = Result.success(Unit)

    /**
     * Non-destructive migration inspection: switching the preferred default label
     * never deletes or conflicts with existing MCQs, Theory URLs, or PDFs.
     */
    fun inspectMigrationImpact(
        appId: String,
        targetModel: ExamContentSourceModel
    ): ContentSourceMigrationReport {
        val cleanAppId = appId.trim().ifBlank { SampleData.currentActiveAppId.value }
        val currentModel = getExamContentSourceModel(cleanAppId)
        val (mcqs, pdfs, urls) = getExistingContentCountsForApp(cleanAppId)

        return ContentSourceMigrationReport(
            appId = cleanAppId,
            currentModel = currentModel,
            targetModel = targetModel,
            existingMcqsCount = mcqs,
            existingPdfsCount = pdfs,
            existingUrlsCount = urls,
            requiresConfirmation = false,
            migratedSuccess = false,
            message = "Multi-format mode is active: MCQs ($mcqs), PDFs ($pdfs), and Theory URLs ($urls) are preserved and coexist safely."
        )
    }

    /**
     * Non-destructive preference update: never deletes existing MCQs, PDFs, or Theory URLs.
     */
    @Suppress("UNUSED_PARAMETER")
    fun migrateExamContentSourceModel(
        appId: String,
        targetModel: ExamContentSourceModel,
        confirmClearExistingContent: Boolean = false
    ): ContentSourceMigrationReport {
        val cleanAppId = appId.trim().ifBlank { SampleData.currentActiveAppId.value }
        val impact = inspectMigrationImpact(cleanAppId, targetModel)
        SampleData.setExamContentSourceModel(cleanAppId, targetModel)

        return impact.copy(
            currentModel = targetModel,
            targetModel = targetModel,
            requiresConfirmation = false,
            migratedSuccess = true,
            message = "Updated default studio view to ${targetModel.displayName}. All existing MCQs, Theory URLs, and PDFs were preserved."
        )
    }

    /**
     * Extracts Topics, Sets, Subtopics, and MCQs from a validated JSON inspection result.
     */
    fun extractJsonHierarchySummary(inspection: UnifiedFileInspectionResult): JsonHierarchyExtractionSummary {
        val previews = inspection.previewQuestions
        if (previews.isEmpty()) {
            return JsonHierarchyExtractionSummary()
        }
        val explicitTopics = previews.mapNotNull { q ->
            q.customFields["topic"]?.trim()?.takeIf { it.isNotBlank() }
                ?: q.customFields["topicName"]?.trim()?.takeIf { it.isNotBlank() }
                ?: q.topicId.trim().takeIf { it.isNotBlank() }
        }.distinctBy { it.lowercase(Locale.US) }

        val topics = if (explicitTopics.isNotEmpty()) {
            explicitTopics
        } else {
            val count = inspection.hierarchyPackageCount.coerceAtLeast(1)
            (1..count).map { "Topic $it" }
        }

        val subtopics = previews.mapNotNull { q ->
            q.subtopic.trim().takeIf { it.isNotBlank() }
                ?: q.customFields["subtopic"]?.trim()?.takeIf { it.isNotBlank() }
                ?: q.customFields["category"]?.trim()?.takeIf { it.isNotBlank() }
        }.distinctBy { it.lowercase(Locale.US) }

        val explicitSets = previews.mapNotNull { q ->
            q.setName.trim().takeIf { it.isNotBlank() }
                ?: q.customFields["set"]?.trim()?.takeIf { it.isNotBlank() }
                ?: q.customFields["setName"]?.trim()?.takeIf { it.isNotBlank() }
        }.distinctBy { it.lowercase(Locale.US) }

        val computedSetsCount = when {
            explicitSets.isNotEmpty() -> explicitSets.size
            previews.isNotEmpty() -> (previews.size + 9) / 10
            else -> 0
        }

        val setLabels = if (explicitSets.isNotEmpty()) {
            explicitSets
        } else {
            (1..computedSetsCount).map { "Set $it" }
        }

        return JsonHierarchyExtractionSummary(
            identifiedTopics = topics,
            identifiedSets = setLabels,
            identifiedSubtopics = subtopics,
            topicsCount = topics.size,
            setsCount = computedSetsCount,
            subtopicsCount = subtopics.size,
            mcqsCount = previews.size
        )
    }

    /**
     * Generates practice sets for a list of questions, honoring explicit setName grouping when present
     * or 10-question practice chunks otherwise.
     */
    fun generatePracticeSetsForQuestions(
        ownerId: String,
        questions: List<Question>
    ): List<PracticeSetModel> {
        if (questions.isEmpty()) return emptyList()

        val distinctSetNames = questions.mapNotNull { q ->
            q.setName.trim().takeIf { it.isNotBlank() }
        }.distinctBy { it.lowercase(Locale.US) }

        if (distinctSetNames.size > 1) {
            var runningQuestionIdx = 1
            return distinctSetNames.mapIndexed { idx, setName ->
                val setNumber = idx + 1
                val setQuestions = questions.filter { it.setName.trim().equals(setName, ignoreCase = true) }
                val startQ = runningQuestionIdx
                val endQ = runningQuestionIdx + setQuestions.size - 1
                runningQuestionIdx = endQ + 1
                PracticeSetModel(
                    id = "${ownerId}_set_$setNumber",
                    setNumber = setNumber,
                    title = setName,
                    subtitle = "${setQuestions.size} Qs • Q$startQ – Q$endQ",
                    questionsCount = setQuestions.size,
                    startQuestionNumber = startQ,
                    endQuestionNumber = endQ,
                    status = "Not Started",
                    isCompleted = false,
                    durationMinutes = setQuestions.size.coerceAtLeast(1),
                    totalMarks = setQuestions.size,
                    negativeMarks = 0.33,
                    difficulty = setQuestions.firstOrNull()?.difficulty ?: "Medium",
                    badge = "Practice Set",
                    bestScore = null,
                    questions = setQuestions
                )
            }
        }

        return questions.chunked(10).mapIndexed { idx, chunk ->
            val setNumber = idx + 1
            val startQ = idx * 10 + 1
            val endQ = startQ + chunk.size - 1
            val explicitTitle = chunk.firstOrNull()?.setName?.trim()?.takeIf { it.isNotBlank() } ?: "Set $setNumber"
            PracticeSetModel(
                id = "${ownerId}_set_$setNumber",
                setNumber = setNumber,
                title = explicitTitle,
                subtitle = "${chunk.size} Qs • Q$startQ – Q$endQ",
                questionsCount = chunk.size,
                startQuestionNumber = startQ,
                endQuestionNumber = endQ,
                status = "Not Started",
                isCompleted = false,
                durationMinutes = chunk.size.coerceAtLeast(1),
                totalMarks = chunk.size,
                negativeMarks = 0.33,
                difficulty = chunk.firstOrNull()?.difficulty ?: "Medium",
                badge = if (setNumber == 1) "Foundation" else "High Yield",
                bestScore = null,
                questions = chunk
            )
        }
    }

    fun calculateSetCountForQuestions(ownerId: String, questions: List<Question>): Int {
        return generatePracticeSetsForQuestions(ownerId, questions).size
    }

    fun calculateSubtopicsForTopic(topic: TopicModel, topicQuestions: List<Question>): List<String> {
        val result = linkedMapOf<String, String>()
        topic.subtopics.forEach { raw ->
            val clean = raw.trim()
            if (clean.isNotBlank()) {
                result.putIfAbsent(clean.lowercase(Locale.US), clean)
            }
        }
        topicQuestions.forEach { q ->
            val clean = q.subtopic.trim()
            if (clean.isNotBlank()) {
                result.putIfAbsent(clean.lowercase(Locale.US), clean)
            }
        }
        return result.values.toList()
    }

    /**
     * Calculates Topic-level statistics for JSON, PDF, and Website URL models.
     */
    fun calculateTopicStats(
        appId: String,
        subjectId: String,
        unit: UnitModel,
        topic: TopicModel,
        includeUnpublished: Boolean = false
    ): TopicHierarchicalStats {
        val effectiveAppId = appId.trim().ifBlank { topic.appId.ifBlank { SampleData.currentActiveAppId.value } }
        val model = getExamContentSourceModel(effectiveAppId)
        val topicQuestions = SampleData.getQuestionsForTopicDirect(subjectId, unit.id, topic.id, effectiveAppId)
        val setsCount = calculateSetCountForQuestions(topic.id, topicQuestions)
        val subtopicsCount = calculateSubtopicsForTopic(topic, topicQuestions).size
        val mcqsCount = topicQuestions.size

        val topicPdfs = SampleData.getPdfsForTopic(effectiveAppId, subjectId, unit.id, topic.id, includeUnpublished)
        val topicUrls = SampleData.getUrlsForTopic(effectiveAppId, subjectId, unit.id, topic.id, includeUnpublished)

        val lastUpdated = listOfNotNull(
            topicPdfs.maxOfOrNull { it.updatedAt.coerceAtLeast(it.uploadedAt) },
            topicUrls.maxOfOrNull { it.updatedAt.coerceAtLeast(it.uploadedAt) }
        ).maxOrNull() ?: 0L

        return TopicHierarchicalStats(
            appId = effectiveAppId,
            subjectId = subjectId,
            unitId = unit.id,
            topicId = topic.id,
            contentSourceModel = model,
            setsCount = setsCount,
            subtopicsCount = subtopicsCount,
            mcqsCount = mcqsCount,
            pdfCount = topicPdfs.size,
            directPdf = topicPdfs.firstOrNull(),
            urlCount = topicUrls.size,
            directUrl = topicUrls.firstOrNull(),
            lastUpdatedAt = lastUpdated
        )
    }

    /**
     * Calculates Unit-level statistics aggregating Topics, Sets, Subtopics, MCQs, PDFs, and Website URLs.
     */
    fun calculateUnitStats(
        appId: String,
        subjectId: String,
        unit: UnitModel,
        includeUnpublished: Boolean = false
    ): UnitHierarchicalStats {
        val effectiveAppId = appId.trim().ifBlank { unit.appId.ifBlank { SampleData.currentActiveAppId.value } }
        val model = getExamContentSourceModel(effectiveAppId)

        val topicStatsList = unit.topics.map { topic ->
            calculateTopicStats(effectiveAppId, subjectId, unit, topic, includeUnpublished)
        }

        val unitDirectQuestions = SampleData.getDirectUnitQuestions(subjectId, unit.id, effectiveAppId)
        val unitDirectSets = calculateSetCountForQuestions(unit.id, unitDirectQuestions)
        val totalSets = topicStatsList.sumOf { it.setsCount } + unitDirectSets

        val unitDirectSubtopics = unitDirectQuestions.mapNotNull {
            it.subtopic.trim().takeIf { s -> s.isNotBlank() }
        }.distinctBy { it.lowercase(Locale.US) }.size
        val totalSubtopics = topicStatsList.sumOf { it.subtopicsCount } + unitDirectSubtopics

        val totalMcqs = SampleData.getQuestionsCountForUnit(subjectId, unit.id, effectiveAppId)

        val directUnitPdfs = SampleData.getPdfsForUnit(effectiveAppId, subjectId, unit.id, includeUnpublished)
        val totalPdfs = directUnitPdfs.size + topicStatsList.sumOf { it.pdfCount }

        val directUnitUrls = SampleData.getUrlsForUnit(effectiveAppId, subjectId, unit.id, includeUnpublished)
        val totalUrls = directUnitUrls.size + topicStatsList.sumOf { it.urlCount }

        val lastUpdated = (
            topicStatsList.map { it.lastUpdatedAt } +
                directUnitPdfs.map { it.updatedAt.coerceAtLeast(it.uploadedAt) } +
                directUnitUrls.map { it.updatedAt.coerceAtLeast(it.uploadedAt) }
            ).maxOrNull() ?: 0L

        return UnitHierarchicalStats(
            appId = effectiveAppId,
            subjectId = subjectId,
            unitId = unit.id,
            contentSourceModel = model,
            topicsCount = unit.topics.size,
            setsCount = totalSets,
            subtopicsCount = totalSubtopics,
            mcqsCount = totalMcqs,
            directPdfCount = directUnitPdfs.size,
            totalPdfCount = totalPdfs,
            directPdf = directUnitPdfs.firstOrNull(),
            directUrlCount = directUnitUrls.size,
            totalUrlCount = totalUrls,
            directUrl = directUnitUrls.firstOrNull(),
            lastUpdatedAt = lastUpdated
        )
    }

    /**
     * Calculates Subject-level statistics aggregating Units, Topics, Sets, Subtopics, MCQs, PDFs, and Website URLs.
     */
    fun calculateSubjectStats(
        appId: String,
        subject: Subject,
        includeUnpublished: Boolean = false
    ): SubjectHierarchicalStats {
        val effectiveAppId = appId.trim().ifBlank { subject.appId.ifBlank { SampleData.currentActiveAppId.value } }
        val model = getExamContentSourceModel(effectiveAppId)

        val unitStatsList = subject.units.map { unit ->
            calculateUnitStats(effectiveAppId, subject.id, unit, includeUnpublished)
        }

        val subjectDirectQuestions = SampleData.getDirectSubjectQuestions(subject.id, effectiveAppId)
        val subjectDirectSets = calculateSetCountForQuestions(subject.id, subjectDirectQuestions)
        val totalSets = unitStatsList.sumOf { it.setsCount } + subjectDirectSets

        val subjectDirectSubtopics = subjectDirectQuestions.mapNotNull {
            it.subtopic.trim().takeIf { s -> s.isNotBlank() }
        }.distinctBy { it.lowercase(Locale.US) }.size
        val totalSubtopics = unitStatsList.sumOf { it.subtopicsCount } + subjectDirectSubtopics

        val totalMcqs = SampleData.getQuestionsCountForSubject(subject.id, effectiveAppId)

        val directSubjectPdfs = SampleData.getPdfsForSubject(effectiveAppId, subject.id, includeUnpublished)
        val totalPdfs = directSubjectPdfs.size + unitStatsList.sumOf { it.totalPdfCount }

        val directSubjectUrls = SampleData.getUrlsForSubject(effectiveAppId, subject.id, includeUnpublished)
        val totalUrls = directSubjectUrls.size + unitStatsList.sumOf { it.totalUrlCount }

        val lastUpdated = (
            unitStatsList.map { it.lastUpdatedAt } +
                directSubjectPdfs.map { it.updatedAt.coerceAtLeast(it.uploadedAt) } +
                directSubjectUrls.map { it.updatedAt.coerceAtLeast(it.uploadedAt) }
            ).maxOrNull() ?: 0L

        return SubjectHierarchicalStats(
            appId = effectiveAppId,
            subjectId = subject.id,
            contentSourceModel = model,
            unitsCount = subject.units.size,
            topicsCount = subject.units.sumOf { it.topics.size },
            setsCount = totalSets,
            subtopicsCount = totalSubtopics,
            mcqsCount = totalMcqs,
            directPdfCount = directSubjectPdfs.size,
            totalPdfCount = totalPdfs,
            directPdf = directSubjectPdfs.firstOrNull(),
            directUrlCount = directSubjectUrls.size,
            totalUrlCount = totalUrls,
            directUrl = directSubjectUrls.firstOrNull(),
            lastUpdatedAt = lastUpdated
        )
    }

    /**
     * Calculates Exam-App-level statistics across all Subjects in the Exam App.
     */
    fun calculateExamAppStats(appId: String): ExamAppHierarchicalStats {
        val effectiveAppId = appId.trim().ifBlank { SampleData.currentActiveAppId.value }
        val model = getExamContentSourceModel(effectiveAppId)
        val subjects = SampleData.getSubjectsForApp(effectiveAppId)
        val subjectStats = subjects.map { calculateSubjectStats(effectiveAppId, it) }

        return ExamAppHierarchicalStats(
            appId = effectiveAppId,
            contentSourceModel = model,
            subjectsCount = subjects.size,
            unitsCount = subjectStats.sumOf { it.unitsCount },
            topicsCount = subjectStats.sumOf { it.topicsCount },
            setsCount = subjectStats.sumOf { it.setsCount },
            subtopicsCount = subjectStats.sumOf { it.subtopicsCount },
            mcqsCount = subjectStats.sumOf { it.mcqsCount },
            pdfsCount = subjectStats.sumOf { it.totalPdfCount },
            urlsCount = subjectStats.sumOf { it.totalUrlCount }
        )
    }

    /**
     * Builds the unified statistics items for BOTH Subject Cards and the Top Subjects Statistics Dashboard
     * (located at the top of the Units screen).
     *
     * - JSON Model: Units, Topics, Sets, MCQs
     * - PDF Model: Units, Topics
     * - Website URL Model: Units, Topics
     */
    fun buildSubjectDashboardStats(
        subject: Subject,
        appId: String = subject.appId
    ): List<CompactDashboardStat> {
        val stats = calculateSubjectStats(appId, subject)
        val result = mutableListOf(
            CompactDashboardStat(
                value = stats.unitsCount.toString(),
                label = "Units",
                color = EntityColorScheme.Units.border
            ),
            CompactDashboardStat(
                value = stats.topicsCount.toString(),
                label = "Topics",
                color = EntityColorScheme.Topics.border
            )
        )
        val showMcqStat = subject.showMcq && subject.mcqPublished && stats.mcqsCount > 0
        val showPdfStat = subject.showPdf && subject.pdfPublished && stats.totalPdfCount > 0
        val hasTheory = subject.showTheory && subject.theoryPublished && (
            stats.totalUrlCount > 0 || ContentVisibilityResolver.hasManualTheory(
                subject.theoryTitle, subject.theoryUrl, subject.theoryContent, subject.theoryLocalizedContents
            )
        )
        if (showMcqStat) {
            result.add(
                CompactDashboardStat(
                    value = stats.setsCount.toString(),
                    label = "Sets",
                    color = EntityColorScheme.Tests.border
                )
            )
            result.add(
                CompactDashboardStat(
                    value = stats.mcqsCount.toString(),
                    label = "MCQs",
                    color = EntityColorScheme.Mcqs.border,
                    isMcq = true
                )
            )
        }
        if (showPdfStat) {
            result.add(
                CompactDashboardStat(
                    value = stats.totalPdfCount.toString(),
                    label = if (stats.totalPdfCount == 1) "PDF" else "PDFs",
                    color = EntityColorScheme.Tests.border
                )
            )
        }
        if (hasTheory && !showMcqStat) {
            val theoryItems = stats.totalUrlCount.coerceAtLeast(1)
            result.add(
                CompactDashboardStat(
                    value = theoryItems.toString(),
                    label = "Theory",
                    color = EntityColorScheme.Topics.border
                )
            )
        }
        return result
    }

    fun buildUnitDashboardStats(
        subject: Subject,
        unit: UnitModel,
        appId: String = subject.appId
    ): List<CompactDashboardStat> {
        val stats = calculateUnitStats(appId, subject.id, unit)
        val result = mutableListOf(
            CompactDashboardStat(
                value = stats.topicsCount.toString(),
                label = "Topics",
                color = EntityColorScheme.Topics.border
            )
        )
        val showMcqStat = subject.showMcq && unit.showMcq && subject.mcqPublished && unit.mcqPublished && stats.mcqsCount > 0
        val showPdfStat = subject.showPdf && unit.showPdf && subject.pdfPublished && unit.pdfPublished && stats.totalPdfCount > 0
        val hasTheory = subject.showTheory && unit.showTheory && subject.theoryPublished && unit.theoryPublished && (
            stats.totalUrlCount > 0 || ContentVisibilityResolver.hasManualTheory(
                unit.theoryTitle, unit.theoryUrl, unit.theoryContent, unit.theoryLocalizedContents
            )
        )
        if (showMcqStat) {
            result.add(
                CompactDashboardStat(
                    value = stats.setsCount.toString(),
                    label = "Sets",
                    color = EntityColorScheme.Tests.border
                )
            )
            result.add(
                CompactDashboardStat(
                    value = stats.mcqsCount.toString(),
                    label = "MCQs",
                    color = EntityColorScheme.Mcqs.border,
                    isMcq = true
                )
            )
        }
        if (showPdfStat) {
            result.add(
                CompactDashboardStat(
                    value = stats.totalPdfCount.toString(),
                    label = if (stats.totalPdfCount == 1) "PDF" else "PDFs",
                    color = EntityColorScheme.Tests.border
                )
            )
        }
        if (hasTheory && !showMcqStat) {
            result.add(
                CompactDashboardStat(
                    value = stats.totalUrlCount.coerceAtLeast(1).toString(),
                    label = "Theory",
                    color = EntityColorScheme.Topics.border
                )
            )
        }
        return result
    }

    fun buildTopicDashboardStats(
        subject: Subject,
        unit: UnitModel,
        topic: TopicModel,
        appId: String = subject.appId
    ): List<CompactDashboardStat> {
        val stats = calculateTopicStats(appId, subject.id, unit, topic)
        val visibility = ContentVisibilityResolver.resolveForTopic(
            subject = subject,
            unit = unit,
            topic = topic,
            mcqCount = stats.mcqsCount,
            theoryUrlCount = stats.urlCount,
            pdfCount = stats.pdfCount
        )
        val result = mutableListOf<CompactDashboardStat>()
        if (visibility.mcq.isVisibleToStudents) {
            result.add(
                CompactDashboardStat(
                    value = stats.setsCount.toString(),
                    label = "Sets",
                    color = EntityColorScheme.Tests.border
                )
            )
            result.add(
                CompactDashboardStat(
                    value = stats.mcqsCount.toString(),
                    label = "MCQs",
                    color = EntityColorScheme.Mcqs.border,
                    isMcq = true
                )
            )
        }
        if (visibility.theory.isVisibleToStudents) {
            result.add(
                CompactDashboardStat(
                    value = visibility.theory.itemCount.toString(),
                    label = "Theory",
                    color = EntityColorScheme.Topics.border
                )
            )
        }
        if (visibility.pdf.isVisibleToStudents) {
            result.add(
                CompactDashboardStat(
                    value = stats.pdfCount.toString(),
                    label = if (stats.pdfCount == 1) "PDF" else "PDFs",
                    color = EntityColorScheme.Tests.border
                )
            )
        }
        if (result.isEmpty()) {
            result.add(
                CompactDashboardStat(
                    value = if (visibility.areAllFormatsDisabled) "Hidden" else "Soon",
                    label = "Content",
                    color = EntityColorScheme.Topics.border
                )
            )
        }
        return result
    }

    /**
     * Multi-format Subject Card navigation: respects visibility & publishing flags and
     * keeps child Units reachable when multiple formats or Units exist.
     */
    fun resolveSubjectCardNavigation(
        subject: Subject,
        appId: String = subject.appId
    ): DirectStudentNavigationTarget {
        val effectiveAppId = appId.trim().ifBlank { subject.appId.ifBlank { SampleData.currentActiveAppId.value } }
        val stats = calculateSubjectStats(effectiveAppId, subject)
        val directSubjectQuestions = SampleData.getDirectSubjectQuestions(subject.id, effectiveAppId)
        val visibility = ContentVisibilityResolver.resolveForSubject(
            subject = subject,
            mcqCount = directSubjectQuestions.size,
            theoryUrlCount = stats.directUrlCount,
            pdfCount = stats.directPdfCount
        )

        if (subject.units.isNotEmpty()) {
            return DirectStudentNavigationTarget.NavigateToUnitsScreen(subject)
        }
        return when {
            visibility.visibleFormats.size > 1 -> DirectStudentNavigationTarget.NavigateToUnitsScreen(subject)
            visibility.pdf.isVisibleToStudents && stats.directPdf?.pdfUrl?.isNotBlank() == true ->
                DirectStudentNavigationTarget.OpenPdfDirectly(
                    pdf = stats.directPdf,
                    subjectId = subject.id,
                    unitId = "",
                    topicId = "",
                    subject = subject
                )
            visibility.theory.isVisibleToStudents && stats.directUrl?.url?.isNotBlank() == true ->
                DirectStudentNavigationTarget.OpenWebsiteUrlDirectly(
                    urlContent = stats.directUrl,
                    subjectId = subject.id,
                    unitId = "",
                    topicId = ""
                )
            visibility.mcq.isVisibleToStudents ->
                DirectStudentNavigationTarget.NavigateToDirectMcqPractice(
                    subjectId = subject.id,
                    unitId = "",
                    topicId = "",
                    title = subject.name
                )
            else -> DirectStudentNavigationTarget.NavigateToUnitsScreen(subject)
        }
    }

    /**
     * Multi-format Unit Card navigation: keeps child Topics reachable and never bypasses
     * sibling formats when multiple formats are enabled.
     */
    fun resolveUnitCardNavigation(
        subject: Subject,
        unit: UnitModel,
        appId: String = subject.appId
    ): DirectStudentNavigationTarget {
        val effectiveAppId = appId.trim().ifBlank { subject.appId.ifBlank { SampleData.currentActiveAppId.value } }
        val stats = calculateUnitStats(effectiveAppId, subject.id, unit)
        val directUnitQuestions = SampleData.getDirectUnitQuestions(subject.id, unit.id, effectiveAppId)
        val visibility = ContentVisibilityResolver.resolveForUnit(
            subject = subject,
            unit = unit,
            mcqCount = directUnitQuestions.size,
            theoryUrlCount = stats.directUrlCount,
            pdfCount = stats.directPdfCount
        )

        if (unit.topics.isNotEmpty()) {
            return DirectStudentNavigationTarget.NavigateToTopicsScreen(subject, unit)
        }
        return when {
            visibility.visibleFormats.size > 1 -> DirectStudentNavigationTarget.NavigateToTopicsScreen(subject, unit)
            visibility.pdf.isVisibleToStudents && stats.directPdf?.pdfUrl?.isNotBlank() == true ->
                DirectStudentNavigationTarget.OpenPdfDirectly(
                    pdf = stats.directPdf,
                    subjectId = subject.id,
                    unitId = unit.id,
                    topicId = ""
                )
            visibility.theory.isVisibleToStudents && stats.directUrl?.url?.isNotBlank() == true ->
                DirectStudentNavigationTarget.OpenWebsiteUrlDirectly(
                    urlContent = stats.directUrl,
                    subjectId = subject.id,
                    unitId = unit.id,
                    topicId = ""
                )
            visibility.mcq.isVisibleToStudents ->
                DirectStudentNavigationTarget.NavigateToDirectMcqPractice(
                    subjectId = subject.id,
                    unitId = unit.id,
                    topicId = "",
                    title = unit.name
                )
            else -> DirectStudentNavigationTarget.NavigateToTopicsScreen(subject, unit)
        }
    }

    /**
     * Multi-format Topic Card navigation: always routes to TopicSetsScreen so students can
     * seamlessly switch between all enabled & published formats (MCQs, Theory, PDFs) or see
     * the clean unavailable state when all formats are hidden/unpublished.
     */
    fun resolveTopicCardNavigation(
        subject: Subject,
        unit: UnitModel,
        topic: TopicModel,
        appId: String = subject.appId
    ): DirectStudentNavigationTarget {
        val effectiveAppId = appId.trim().ifBlank { subject.appId.ifBlank { SampleData.currentActiveAppId.value } }
        val stats = calculateTopicStats(effectiveAppId, subject.id, unit, topic)
        val visibility = ContentVisibilityResolver.resolveForTopic(
            subject = subject,
            unit = unit,
            topic = topic,
            mcqCount = stats.mcqsCount,
            theoryUrlCount = stats.urlCount,
            pdfCount = stats.pdfCount
        )
        return when {
            visibility.visibleFormats.size == 1 && visibility.pdf.isVisibleToStudents &&
                stats.pdfCount == 1 && stats.directPdf?.pdfUrl?.isNotBlank() == true ->
                DirectStudentNavigationTarget.OpenPdfDirectly(
                    pdf = stats.directPdf,
                    subjectId = subject.id,
                    unitId = unit.id,
                    topicId = topic.id,
                    topic = topic
                )
            else -> DirectStudentNavigationTarget.NavigateToSetsAndSubtopicsScreen(
                subject = subject,
                unit = unit,
                topic = topic
            )
        }
    }

    fun formatTimestamp(timestampMs: Long): String {
        if (timestampMs <= 0L) return "Not yet updated"
        return try {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(timestampMs))
        } catch (_: Exception) {
            "Recently updated"
        }
    }
}
