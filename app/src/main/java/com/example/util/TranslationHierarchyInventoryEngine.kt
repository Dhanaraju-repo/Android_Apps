package com.example.util

import android.content.Context
import com.example.data.SampleData
import com.example.model.PdfDocumentModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.TranslationWorkflowStatus
import com.example.model.UnitModel
import com.example.model.WebUrlContentModel
import com.example.model.normalizeTranslationLanguageCode
import java.util.Locale

data class ActiveFileTranslationSummary(
    val fileId: String,
    val fileName: String,
    val subjectId: String,
    val unitId: String,
    val topicId: String,
    val totalActiveMcqs: Int,
    val pendingMcqs: Int,
    val approvedMcqs: Int,
    val rejectedMcqs: Int,
    val failedMcqs: Int,
    val pendingQuestionIds: List<String>
) {
    val hasPendingWork: Boolean get() = pendingMcqs > 0
}

data class TopicTranslationNode(
    val subjectId: String,
    val unitId: String,
    val topic: TopicModel,
    val files: List<ActiveFileTranslationSummary>,
    val activeQuestions: List<Question>,
    val pendingQuestions: List<Question>,
    val activeUrls: List<WebUrlContentModel>,
    val pendingUrls: List<WebUrlContentModel>,
    val activeOtherFiles: List<PdfDocumentModel> = emptyList(),
    val pendingOtherFiles: List<PdfDocumentModel> = emptyList()
) {
    val activeMcqCount: Int get() = activeQuestions.size
    val pendingMcqCount: Int get() = pendingQuestions.size
    val approvedMcqCount: Int get() = (activeMcqCount - pendingMcqCount).coerceAtLeast(0)
    val activeJsonFileCount: Int get() = files.size
    val pendingJsonFileCount: Int get() = files.count { it.hasPendingWork }
    val activeOtherFileCount: Int get() = activeOtherFiles.size
    val pendingOtherFileCount: Int get() = pendingOtherFiles.size
    val activeFileCount: Int get() = activeJsonFileCount + activeOtherFileCount
    val pendingFileCount: Int get() = pendingJsonFileCount + pendingOtherFileCount
    val activeUrlCount: Int get() = activeUrls.size
    val pendingUrlCount: Int get() = pendingUrls.size
    val approvedUrlCount: Int get() = (activeUrlCount - pendingUrlCount).coerceAtLeast(0)
    val totalPendingItems: Int get() = pendingMcqCount + pendingOtherFileCount + pendingUrlCount
}

data class UnitTranslationNode(
    val subjectId: String,
    val unit: UnitModel,
    val directFiles: List<ActiveFileTranslationSummary>,
    val directActiveQuestions: List<Question>,
    val directPendingQuestions: List<Question>,
    val directActiveUrls: List<WebUrlContentModel>,
    val directPendingUrls: List<WebUrlContentModel>,
    val topics: List<TopicTranslationNode>,
    val directActiveOtherFiles: List<PdfDocumentModel> = emptyList(),
    val directPendingOtherFiles: List<PdfDocumentModel> = emptyList()
) {
    val allFiles: List<ActiveFileTranslationSummary> get() = directFiles + topics.flatMap { it.files }
    val allActiveQuestions: List<Question> get() = directActiveQuestions + topics.flatMap { it.activeQuestions }
    val allPendingQuestions: List<Question> get() = directPendingQuestions + topics.flatMap { it.pendingQuestions }
    val allActiveUrls: List<WebUrlContentModel> get() = directActiveUrls + topics.flatMap { it.activeUrls }
    val allPendingUrls: List<WebUrlContentModel> get() = directPendingUrls + topics.flatMap { it.pendingUrls }
    val allActiveOtherFiles: List<PdfDocumentModel> get() = directActiveOtherFiles + topics.flatMap { it.activeOtherFiles }
    val allPendingOtherFiles: List<PdfDocumentModel> get() = directPendingOtherFiles + topics.flatMap { it.pendingOtherFiles }

    val activeMcqCount: Int get() = allActiveQuestions.size
    val pendingMcqCount: Int get() = allPendingQuestions.size
    val approvedMcqCount: Int get() = (activeMcqCount - pendingMcqCount).coerceAtLeast(0)
    val activeJsonFileCount: Int get() = allFiles.size
    val pendingJsonFileCount: Int get() = allFiles.count { it.hasPendingWork }
    val activeOtherFileCount: Int get() = allActiveOtherFiles.size
    val pendingOtherFileCount: Int get() = allPendingOtherFiles.size
    val activeFileCount: Int get() = activeJsonFileCount + activeOtherFileCount
    val pendingFileCount: Int get() = pendingJsonFileCount + pendingOtherFileCount
    val activeUrlCount: Int get() = allActiveUrls.size
    val pendingUrlCount: Int get() = allPendingUrls.size
    val approvedUrlCount: Int get() = (activeUrlCount - pendingUrlCount).coerceAtLeast(0)
    val totalPendingItems: Int get() = pendingMcqCount + pendingOtherFileCount + pendingUrlCount
}

data class SubjectTranslationNode(
    val subject: Subject,
    val directFiles: List<ActiveFileTranslationSummary>,
    val directActiveQuestions: List<Question>,
    val directPendingQuestions: List<Question>,
    val directActiveUrls: List<WebUrlContentModel>,
    val directPendingUrls: List<WebUrlContentModel>,
    val units: List<UnitTranslationNode>,
    val directActiveOtherFiles: List<PdfDocumentModel> = emptyList(),
    val directPendingOtherFiles: List<PdfDocumentModel> = emptyList()
) {
    val allFiles: List<ActiveFileTranslationSummary> get() = directFiles + units.flatMap { it.allFiles }
    val allActiveQuestions: List<Question> get() = directActiveQuestions + units.flatMap { it.allActiveQuestions }
    val allPendingQuestions: List<Question> get() = directPendingQuestions + units.flatMap { it.allPendingQuestions }
    val allActiveUrls: List<WebUrlContentModel> get() = directActiveUrls + units.flatMap { it.allActiveUrls }
    val allPendingUrls: List<WebUrlContentModel> get() = directPendingUrls + units.flatMap { it.allPendingUrls }
    val allActiveOtherFiles: List<PdfDocumentModel> get() = directActiveOtherFiles + units.flatMap { it.allActiveOtherFiles }
    val allPendingOtherFiles: List<PdfDocumentModel> get() = directPendingOtherFiles + units.flatMap { it.allPendingOtherFiles }

    val activeMcqCount: Int get() = allActiveQuestions.size
    val pendingMcqCount: Int get() = allPendingQuestions.size
    val approvedMcqCount: Int get() = (activeMcqCount - pendingMcqCount).coerceAtLeast(0)
    val activeJsonFileCount: Int get() = allFiles.size
    val pendingJsonFileCount: Int get() = allFiles.count { it.hasPendingWork }
    val activeOtherFileCount: Int get() = allActiveOtherFiles.size
    val pendingOtherFileCount: Int get() = allPendingOtherFiles.size
    val activeFileCount: Int get() = activeJsonFileCount + activeOtherFileCount
    val pendingFileCount: Int get() = pendingJsonFileCount + pendingOtherFileCount
    val activeUrlCount: Int get() = allActiveUrls.size
    val pendingUrlCount: Int get() = allPendingUrls.size
    val approvedUrlCount: Int get() = (activeUrlCount - pendingUrlCount).coerceAtLeast(0)
    val totalPendingItems: Int get() = pendingMcqCount + pendingOtherFileCount + pendingUrlCount
}

data class ExamTranslationHierarchy(
    val examId: String,
    val targetLangCode: String,
    val subjects: List<SubjectTranslationNode>
) {
    val allFiles: List<ActiveFileTranslationSummary> get() = subjects.flatMap { it.allFiles }
    val allActiveQuestions: List<Question> get() = subjects.flatMap { it.allActiveQuestions }
    val allPendingQuestions: List<Question> get() = subjects.flatMap { it.allPendingQuestions }
    val allActiveUrls: List<WebUrlContentModel> get() = subjects.flatMap { it.allActiveUrls }
    val allPendingUrls: List<WebUrlContentModel> get() = subjects.flatMap { it.allPendingUrls }
    val allActiveOtherFiles: List<PdfDocumentModel> get() = subjects.flatMap { it.allActiveOtherFiles }
    val allPendingOtherFiles: List<PdfDocumentModel> get() = subjects.flatMap { it.allPendingOtherFiles }

    val totalActiveMcqs: Int get() = allActiveQuestions.size
    val totalPendingMcqs: Int get() = allPendingQuestions.size
    val totalApprovedMcqs: Int get() = (totalActiveMcqs - totalPendingMcqs).coerceAtLeast(0)
    val totalActiveJsonFiles: Int get() = allFiles.size
    val totalPendingJsonFiles: Int get() = allFiles.count { it.hasPendingWork }
    val totalActiveOtherFiles: Int get() = allActiveOtherFiles.size
    val totalPendingOtherFiles: Int get() = allPendingOtherFiles.size
    val totalActiveFiles: Int get() = totalActiveJsonFiles + totalActiveOtherFiles
    val totalPendingFiles: Int get() = totalPendingJsonFiles + totalPendingOtherFiles
    val totalActiveUrls: Int get() = allActiveUrls.size
    val totalPendingUrls: Int get() = allPendingUrls.size
    val totalApprovedUrls: Int get() = (totalActiveUrls - totalPendingUrls).coerceAtLeast(0)
}

/**
 * Single source of truth for Unified Translation Studio counts, queues, and category hierarchy.
 *
 * Guarantees:
 * 1. Organizes content strictly in Subjects -> Units -> Topics hierarchy.
 * 2. Excludes permanently deleted / tombstoned JSON files, other files, URLs, and their MCQs.
 * 3. Excludes duplicate, obsolete (orphan subject/unit/topic), and already-approved items from pending counts.
 * 4. Integrates Uploaded JSON Files, Other Applicable Content Files (PDF/docs), and URL-Linked Content at Subject, Unit, and Topic levels.
 */
object TranslationHierarchyInventoryEngine {

    fun isQuestionPendingForLanguage(question: Question, targetLangCode: String): Boolean {
        val normLang = normalizeTranslationLanguageCode(targetLangCode)
        if (normLang == "en") return false
        val status = question.languages[normLang]?.resolvedStatus()
        return status != TranslationWorkflowStatus.APPROVED
    }

    fun isUrlPendingForLanguage(url: WebUrlContentModel, targetLangCode: String): Boolean {
        val normLang = normalizeTranslationLanguageCode(targetLangCode)
        if (normLang == "en") return false
        if (url.approvedLanguages[normLang] == true) return false
        val status = url.resolvedTranslationStatus(normLang)
        return status != TranslationWorkflowStatus.APPROVED
    }

    fun isOtherFilePendingForLanguage(pdf: PdfDocumentModel, targetLangCode: String): Boolean {
        val normLang = normalizeTranslationLanguageCode(targetLangCode)
        if (normLang == "en") return false
        return pdf.approvedLanguages[normLang] != true
    }

    private fun normalizeTextKey(raw: String?): String =
        raw.orEmpty().trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    private fun questionContentDedupKey(q: Question): String {
        val optionsSig = listOf("A", "B", "C", "D")
            .joinToString("|") { key -> normalizeTextKey(q.options[key]) }
        return "${q.subjectId.trim()}|${q.unitId.trim()}|${q.topicId.trim()}|${normalizeTextKey(q.questionText)}|$optionsSig"
    }

    private fun matchesExamOrApp(
        itemAppId: String,
        examIdOrAppId: String,
        validIdsLower: Set<String>
    ): Boolean {
        val rawLower = itemAppId.trim().lowercase(Locale.ROOT)
        if (rawLower.isBlank()) return false
        val normLower = runCatching {
            TenantAuthManager.normalizeInternalAppId(itemAppId).lowercase(Locale.ROOT)
        }.getOrDefault(rawLower)
        if (rawLower in validIdsLower || normLower in validIdsLower) return true
        val resolvedExam = MultilingualExamManager.resolveUnifiedExamIdForApp(itemAppId)
        val targetExam = MultilingualExamManager.resolveUnifiedExamIdForApp(examIdOrAppId)
        return resolvedExam.equals(examIdOrAppId, ignoreCase = true) ||
            resolvedExam.equals(targetExam, ignoreCase = true)
    }

    private fun resolveValidIdsLower(examIdOrAppId: String): Set<String> {
        val exam = MultilingualExamManager.getExamById(examIdOrAppId)
            ?: MultilingualExamManager.getExamById(MultilingualExamManager.resolveUnifiedExamIdForApp(examIdOrAppId))
        val normInput = runCatching { TenantAuthManager.normalizeInternalAppId(examIdOrAppId) }.getOrDefault(examIdOrAppId)
        return buildSet {
            add(examIdOrAppId.trim().lowercase(Locale.ROOT))
            add(normInput.trim().lowercase(Locale.ROOT))
            exam?.examId?.let { add(it.trim().lowercase(Locale.ROOT)) }
            exam?.legacyAppIds?.forEach { legacy ->
                add(legacy.trim().lowercase(Locale.ROOT))
                runCatching { TenantAuthManager.normalizeInternalAppId(legacy).lowercase(Locale.ROOT) }
                    .getOrNull()?.let { add(it) }
            }
        }.filter { it.isNotBlank() }.toSet()
    }

    /**
     * Filters out deleted/tombstoned, blank, obsolete (non-existent Subject/Unit/Topic when
     * activeSubjects is non-empty), and duplicate questions.
     */
    fun filterActiveDeduplicatedQuestions(
        questions: List<Question>,
        activeSubjects: List<Subject>? = null,
        context: Context? = SampleData.getAppContext()
    ): List<Question> {
        val subjectMap = activeSubjects?.associateBy { it.id.trim() }
        val seenIds = HashSet<String>()
        val seenSignatures = HashSet<String>()

        return questions.filter { q ->
            val cleanId = q.id.trim()
            if (cleanId.isBlank() || q.questionText.isBlank()) return@filter false
            if (ContentFileRegistryEngine.isQuestionOrBatchTombstoned(q, context)) return@filter false

            if (subjectMap != null) {
                val subj = subjectMap[q.subjectId.trim()] ?: return@filter false
                val cleanUnitId = q.unitId.trim()
                val cleanTopicId = q.topicId.trim()
                if (cleanUnitId.isNotBlank()) {
                    val unit = subj.units.firstOrNull { it.id.trim() == cleanUnitId } ?: return@filter false
                    if (cleanTopicId.isNotBlank()) {
                        val hasTopic = unit.topics.any { it.id.trim() == cleanTopicId }
                        if (!hasTopic) return@filter false
                    }
                } else if (cleanTopicId.isNotBlank()) {
                    // Topic specified without matching Unit -> obsolete/malformed reference
                    val hasTopicAnywhere = subj.units.any { u -> u.topics.any { it.id.trim() == cleanTopicId } }
                    if (!hasTopicAnywhere) return@filter false
                }
            }

            if (!seenIds.add(cleanId)) return@filter false
            val contentSig = questionContentDedupKey(q)
            seenSignatures.add(contentSig)
        }
    }

    /**
     * Filters out deleted/tombstoned, unpublished, obsolete, and duplicate URL-linked items.
     */
    fun filterActiveDeduplicatedUrls(
        urls: List<WebUrlContentModel>,
        activeSubjects: List<Subject>,
        context: Context? = SampleData.getAppContext()
    ): List<WebUrlContentModel> {
        val subjectMap = activeSubjects.associateBy { it.id.trim() }
        val seenIds = HashSet<String>()
        val seenScopeUrls = HashSet<String>()

        return urls.filter { url ->
            val cleanId = url.id.trim()
            val cleanHref = url.normalizedUrl.ifBlank { url.url }.trim()
            if (cleanId.isBlank() || cleanHref.isBlank()) return@filter false
            if (!url.isPublished) return@filter false
            if (ContentFileRegistryEngine.isTombstoned(cleanId, context)) return@filter false

            val subj = subjectMap[url.subjectId.trim()] ?: return@filter false
            val cleanUnitId = url.unitId.trim()
            val cleanTopicId = url.topicId.trim()
            if (cleanUnitId.isNotBlank()) {
                val unit = subj.units.firstOrNull { it.id.trim() == cleanUnitId } ?: return@filter false
                if (cleanTopicId.isNotBlank() && unit.topics.none { it.id.trim() == cleanTopicId }) {
                    return@filter false
                }
            } else if (cleanTopicId.isNotBlank()) {
                val hasTopic = subj.units.any { u -> u.topics.any { it.id.trim() == cleanTopicId } }
                if (!hasTopic) return@filter false
            }

            if (!seenIds.add(cleanId)) return@filter false
            val scopeKey = "${url.subjectId.trim()}|$cleanUnitId|$cleanTopicId|${cleanHref.lowercase(Locale.ROOT)}"
            seenScopeUrls.add(scopeKey)
        }
    }

    /**
     * Filters out deleted/tombstoned, unpublished, obsolete, and duplicate other uploaded files (e.g. PDFs).
     */
    fun filterActiveDeduplicatedOtherFiles(
        pdfs: List<PdfDocumentModel>,
        activeSubjects: List<Subject>,
        context: Context? = SampleData.getAppContext()
    ): List<PdfDocumentModel> {
        val subjectMap = activeSubjects.associateBy { it.id.trim() }
        val seenIds = HashSet<String>()
        val seenScopeFiles = HashSet<String>()

        return pdfs.filter { pdf ->
            val cleanId = pdf.id.trim()
            val cleanName = pdf.fileName.ifBlank { pdf.title }.trim()
            val cleanRef = pdf.pdfUrl.ifBlank { pdf.storagePath }.trim()
            if (cleanId.isBlank() || (cleanName.isBlank() && cleanRef.isBlank())) return@filter false
            if (!pdf.isPublished) return@filter false
            if (ContentFileRegistryEngine.isTombstoned(cleanId, context)) return@filter false
            if (cleanName.isNotBlank() && ContentFileRegistryEngine.isTombstoned(cleanName, context)) return@filter false

            val subj = subjectMap[pdf.subjectId.trim()] ?: return@filter false
            val cleanUnitId = pdf.unitId.trim()
            val cleanTopicId = pdf.topicId.trim()
            if (cleanUnitId.isNotBlank()) {
                val unit = subj.units.firstOrNull { it.id.trim() == cleanUnitId } ?: return@filter false
                if (cleanTopicId.isNotBlank() && unit.topics.none { it.id.trim() == cleanTopicId }) {
                    return@filter false
                }
            } else if (cleanTopicId.isNotBlank()) {
                val hasTopic = subj.units.any { u -> u.topics.any { it.id.trim() == cleanTopicId } }
                if (!hasTopic) return@filter false
            }

            if (!seenIds.add(cleanId)) return@filter false
            val dedupName = (cleanRef.ifBlank { cleanName }).lowercase(Locale.ROOT)
            val scopeKey = "${pdf.subjectId.trim()}|$cleanUnitId|$cleanTopicId|$dedupName"
            seenScopeFiles.add(scopeKey)
        }
    }

    private fun summarizeFilesForScope(
        questions: List<Question>,
        subjectId: String,
        unitId: String,
        topicId: String,
        targetLangCode: String,
        fallbackScopeName: String
    ): List<ActiveFileTranslationSummary> {
        if (questions.isEmpty()) return emptyList()
        val normLang = normalizeTranslationLanguageCode(targetLangCode)
        return questions.groupBy { q ->
            q.importBatchId?.trim()?.takeIf { it.isNotBlank() }
                ?: q.source?.trim()?.takeIf { it.isNotBlank() }
                ?: "scope_${subjectId}_${unitId}_${topicId}"
        }.map { (groupKey, groupQuestions) ->
            val first = groupQuestions.first()
            val displayFileName = first.source?.trim()?.takeIf { it.isNotBlank() }
                ?: first.importBatchId?.trim()?.takeIf { it.isNotBlank() }?.let { "$it.json" }
                ?: "${fallbackScopeName.ifBlank { "mcqs" }.replace(Regex("[^A-Za-z0-9]+"), "_")}.json"
            var pending = 0
            var approved = 0
            var rejected = 0
            var failed = 0
            val pendingIds = mutableListOf<String>()
            groupQuestions.forEach { q ->
                when (q.languages[normLang]?.resolvedStatus()) {
                    TranslationWorkflowStatus.APPROVED -> approved++
                    TranslationWorkflowStatus.REJECTED -> {
                        rejected++
                        pending++
                        pendingIds.add(q.id)
                    }
                    TranslationWorkflowStatus.FAILED -> {
                        failed++
                        pending++
                        pendingIds.add(q.id)
                    }
                    else -> {
                        pending++
                        pendingIds.add(q.id)
                    }
                }
            }
            ActiveFileTranslationSummary(
                fileId = groupKey,
                fileName = displayFileName,
                subjectId = subjectId,
                unitId = unitId,
                topicId = topicId,
                totalActiveMcqs = groupQuestions.size,
                pendingMcqs = pending,
                approvedMcqs = approved,
                rejectedMcqs = rejected,
                failedMcqs = failed,
                pendingQuestionIds = pendingIds
            )
        }.sortedWith(compareByDescending<ActiveFileTranslationSummary> { it.pendingMcqs }.thenBy { it.fileName.lowercase(Locale.ROOT) })
    }

    /**
     * Builds the strict Subjects -> Units -> Topics translation hierarchy for an exam/app.
     */
    fun buildHierarchyForExam(
        examIdOrAppId: String,
        targetLangCode: String,
        subjectsSource: List<Subject> = SampleData.subjectsState.toList(),
        questionsSource: List<Question> = SampleData.questionsState.toList(),
        urlsSource: List<WebUrlContentModel> = SampleData.webUrlContentsState.toList(),
        pdfsSource: List<PdfDocumentModel> = SampleData.pdfDocumentsState.toList(),
        context: Context? = SampleData.getAppContext()
    ): ExamTranslationHierarchy {
        val normLang = normalizeTranslationLanguageCode(targetLangCode)
        val validIdsLower = resolveValidIdsLower(examIdOrAppId)

        val examSubjects = subjectsSource
            .filter { subj ->
                subj.id.isNotBlank() &&
                    !ContentFileRegistryEngine.isTombstoned(subj.id, context) &&
                    matchesExamOrApp(subj.appId, examIdOrAppId, validIdsLower)
            }
            .distinctBy { it.id.trim() }

        val rawExamQuestions = questionsSource.filter { q ->
            matchesExamOrApp(q.appId, examIdOrAppId, validIdsLower)
        }
        val activeQuestions = filterActiveDeduplicatedQuestions(
            questions = rawExamQuestions,
            activeSubjects = examSubjects,
            context = context
        )

        val rawExamUrls = urlsSource.filter { url ->
            matchesExamOrApp(url.appId, examIdOrAppId, validIdsLower)
        }
        val activeUrls = filterActiveDeduplicatedUrls(
            urls = rawExamUrls,
            activeSubjects = examSubjects,
            context = context
        )

        val rawExamPdfs = pdfsSource.filter { pdf ->
            matchesExamOrApp(pdf.appId, examIdOrAppId, validIdsLower)
        }
        val activeOtherFiles = filterActiveDeduplicatedOtherFiles(
            pdfs = rawExamPdfs,
            activeSubjects = examSubjects,
            context = context
        )

        val subjectNodes = examSubjects.map { subject ->
            val subjId = subject.id.trim()
            val subjQuestions = activeQuestions.filter { it.subjectId.trim() == subjId }
            val subjUrls = activeUrls.filter { it.subjectId.trim() == subjId }
            val subjOtherFiles = activeOtherFiles.filter { it.subjectId.trim() == subjId }

            val unitNodes = subject.units
                .filter { it.id.isNotBlank() && !ContentFileRegistryEngine.isTombstoned(it.id, context) }
                .distinctBy { it.id.trim() }
                .map { unit ->
                    val uId = unit.id.trim()
                    val unitScopedQuestions = subjQuestions.filter { it.unitId.trim() == uId }
                    val unitScopedUrls = subjUrls.filter { it.unitId.trim() == uId }
                    val unitScopedOtherFiles = subjOtherFiles.filter { it.unitId.trim() == uId }

                    val topicNodes = unit.topics
                        .filter { it.id.isNotBlank() && !ContentFileRegistryEngine.isTombstoned(it.id, context) }
                        .distinctBy { it.id.trim() }
                        .map { topic ->
                            val tId = topic.id.trim()
                            val topicQuestions = unitScopedQuestions.filter { it.topicId.trim() == tId }
                            val topicPendingQuestions = topicQuestions.filter { isQuestionPendingForLanguage(it, normLang) }
                            val topicUrls = unitScopedUrls.filter { it.topicId.trim() == tId }
                            val topicPendingUrls = topicUrls.filter { isUrlPendingForLanguage(it, normLang) }
                            val topicOtherFiles = unitScopedOtherFiles.filter { it.topicId.trim() == tId }
                            val topicPendingOtherFiles = topicOtherFiles.filter { isOtherFilePendingForLanguage(it, normLang) }
                            val topicFiles = summarizeFilesForScope(
                                questions = topicQuestions,
                                subjectId = subjId,
                                unitId = uId,
                                topicId = tId,
                                targetLangCode = normLang,
                                fallbackScopeName = topic.name
                            )
                            TopicTranslationNode(
                                subjectId = subjId,
                                unitId = uId,
                                topic = topic,
                                files = topicFiles,
                                activeQuestions = topicQuestions,
                                pendingQuestions = topicPendingQuestions,
                                activeUrls = topicUrls,
                                pendingUrls = topicPendingUrls,
                                activeOtherFiles = topicOtherFiles,
                                pendingOtherFiles = topicPendingOtherFiles
                            )
                        }

                    val directUnitQuestions = unitScopedQuestions.filter { it.topicId.isBlank() }
                    val directUnitPendingQuestions = directUnitQuestions.filter { isQuestionPendingForLanguage(it, normLang) }
                    val directUnitUrls = unitScopedUrls.filter { it.topicId.isBlank() }
                    val directUnitPendingUrls = directUnitUrls.filter { isUrlPendingForLanguage(it, normLang) }
                    val directUnitOtherFiles = unitScopedOtherFiles.filter { it.topicId.isBlank() }
                    val directUnitPendingOtherFiles = directUnitOtherFiles.filter { isOtherFilePendingForLanguage(it, normLang) }
                    val directUnitFiles = summarizeFilesForScope(
                        questions = directUnitQuestions,
                        subjectId = subjId,
                        unitId = uId,
                        topicId = "",
                        targetLangCode = normLang,
                        fallbackScopeName = unit.name
                    )

                    UnitTranslationNode(
                        subjectId = subjId,
                        unit = unit,
                        directFiles = directUnitFiles,
                        directActiveQuestions = directUnitQuestions,
                        directPendingQuestions = directUnitPendingQuestions,
                        directActiveUrls = directUnitUrls,
                        directPendingUrls = directUnitPendingUrls,
                        topics = topicNodes,
                        directActiveOtherFiles = directUnitOtherFiles,
                        directPendingOtherFiles = directUnitPendingOtherFiles
                    )
                }

            val directSubjectQuestions = subjQuestions.filter { it.unitId.isBlank() && it.topicId.isBlank() }
            val directSubjectPendingQuestions = directSubjectQuestions.filter { isQuestionPendingForLanguage(it, normLang) }
            val directSubjectUrls = subjUrls.filter { it.unitId.isBlank() && it.topicId.isBlank() }
            val directSubjectPendingUrls = directSubjectUrls.filter { isUrlPendingForLanguage(it, normLang) }
            val directSubjectOtherFiles = subjOtherFiles.filter { it.unitId.isBlank() && it.topicId.isBlank() }
            val directSubjectPendingOtherFiles = directSubjectOtherFiles.filter { isOtherFilePendingForLanguage(it, normLang) }
            val directSubjectFiles = summarizeFilesForScope(
                questions = directSubjectQuestions,
                subjectId = subjId,
                unitId = "",
                topicId = "",
                targetLangCode = normLang,
                fallbackScopeName = subject.name
            )

            SubjectTranslationNode(
                subject = subject,
                directFiles = directSubjectFiles,
                directActiveQuestions = directSubjectQuestions,
                directPendingQuestions = directSubjectPendingQuestions,
                directActiveUrls = directSubjectUrls,
                directPendingUrls = directSubjectPendingUrls,
                units = unitNodes,
                directActiveOtherFiles = directSubjectOtherFiles,
                directPendingOtherFiles = directSubjectPendingOtherFiles
            )
        }

        return ExamTranslationHierarchy(
            examId = examIdOrAppId,
            targetLangCode = normLang,
            subjects = subjectNodes
        )
    }

    /**
     * Records tombstones and removes stale translation queue/history entries for any permanently
     * deleted question, PDF/content file, or URL resource IDs.
     */
    fun purgeDeletedResourceIds(
        resourceIds: Collection<String>,
        context: Context? = SampleData.getAppContext()
    ) {
        val cleanIds = resourceIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return
        ContentFileRegistryEngine.recordDeletedResourceTombstones(cleanIds, context)
        TranslationJobQueueManager.purgeStaleItemIds(cleanIds)
        TranslationHistoryManager.purgeStaleContentIds(cleanIds)
    }

    /**
     * Full cascade purge when a Subject, Unit, or Topic is permanently deleted.
     * Removes in-memory questions, PDFs, and URLs within that scope and clears all
     * stale tombstones, translation queues, and translation history records.
     */
    fun purgeDeletedScopeCascade(
        appId: String,
        subjectId: String,
        unitId: String = "",
        topicId: String = "",
        context: Context? = SampleData.getAppContext()
    ): Int {
        val normApp = runCatching { TenantAuthManager.normalizeInternalAppId(appId) }.getOrDefault(appId)
        val cleanSubj = subjectId.trim()
        val cleanUnit = unitId.trim()
        val cleanTopic = topicId.trim()
        if (cleanSubj.isBlank()) return 0

        fun matchesApp(itemAppId: String): Boolean {
            if (normApp.isBlank() || normApp.equals("ALL", ignoreCase = true)) return true
            val itemNorm = runCatching { TenantAuthManager.normalizeInternalAppId(itemAppId) }.getOrDefault(itemAppId)
            return itemNorm.equals(normApp, ignoreCase = true) || itemAppId.equals("ALL", ignoreCase = true)
        }

        fun matchesScope(sId: String, uId: String, tId: String): Boolean {
            if (!sId.trim().equals(cleanSubj, ignoreCase = true)) return false
            if (cleanUnit.isNotBlank() && !uId.trim().equals(cleanUnit, ignoreCase = true)) return false
            if (cleanTopic.isNotBlank() && !tId.trim().equals(cleanTopic, ignoreCase = true)) return false
            return true
        }

        val staleIds = LinkedHashSet<String>()
        if (cleanTopic.isNotBlank()) staleIds.add(cleanTopic)
        else if (cleanUnit.isNotBlank()) staleIds.add(cleanUnit)
        else staleIds.add(cleanSubj)

        val matchedQuestions = SampleData.questionsState.filter { q ->
            matchesApp(q.appId) && matchesScope(q.subjectId, q.unitId, q.topicId)
        }
        matchedQuestions.forEach { q ->
            staleIds.add(q.id)
        }

        val matchedPdfs = SampleData.pdfDocumentsState.filter { pdf ->
            matchesApp(pdf.appId) && matchesScope(pdf.subjectId, pdf.unitId, pdf.topicId)
        }
        matchedPdfs.forEach { pdf ->
            staleIds.add(pdf.id)
        }

        val matchedUrls = SampleData.webUrlContentsState.filter { url ->
            matchesApp(url.appId) && matchesScope(url.subjectId, url.unitId, url.topicId)
        }
        matchedUrls.forEach { url ->
            staleIds.add(url.id)
        }

        var removed = 0
        if (matchedQuestions.isNotEmpty()) {
            val qIds = matchedQuestions.mapTo(HashSet()) { it.id }
            if (SampleData.questionsState.removeAll { it.id in qIds }) {
                SampleData.invalidateQuestionIndex()
                removed += qIds.size
            }
        }
        if (matchedPdfs.isNotEmpty()) {
            val pdfIds = matchedPdfs.mapTo(HashSet()) { it.id }
            if (SampleData.pdfDocumentsState.removeAll { it.id in pdfIds }) {
                removed += pdfIds.size
            }
        }
        if (matchedUrls.isNotEmpty()) {
            val urlIds = matchedUrls.mapTo(HashSet()) { it.id }
            if (SampleData.webUrlContentsState.removeAll { it.id in urlIds }) {
                removed += urlIds.size
            }
        }

        purgeDeletedResourceIds(staleIds, context)
        return removed
    }

    /**
     * Full local + registry + queue + history cascade purge whenever a JSON file is permanently
     * deleted (or moved to Trash). Guarantees deleted files and their questions immediately
     * disappear from all pending counts, queues, and version history.
     */
    fun purgeDeletedFileCascade(
        appId: String,
        fileId: String = "",
        fileName: String = "",
        batchId: String = "",
        explicitQuestionIds: Collection<String> = emptyList(),
        context: Context? = SampleData.getAppContext()
    ): Int {
        val normApp = runCatching { TenantAuthManager.normalizeInternalAppId(appId) }.getOrDefault(appId)
        val cleanFileId = fileId.trim()
        val cleanBatchId = batchId.trim()
        val cleanFileName = fileName.trim()

        val matchedQuestionIds = LinkedHashSet<String>()
        explicitQuestionIds.map { it.trim() }.filter { it.isNotBlank() }.forEach { matchedQuestionIds.add(it) }

        SampleData.questionsState.forEach { q ->
            val qApp = runCatching { TenantAuthManager.normalizeInternalAppId(q.appId) }.getOrDefault(q.appId)
            val appMatches = normApp.isBlank() || normApp.equals("ALL", ignoreCase = true) || qApp.equals(normApp, ignoreCase = true)
            if (!appMatches) return@forEach
            val matchesBatch = (cleanBatchId.isNotBlank() && q.importBatchId?.trim().equals(cleanBatchId, ignoreCase = true)) ||
                (cleanFileId.isNotBlank() && q.importBatchId?.trim().equals(cleanFileId, ignoreCase = true))
            val matchesFile = cleanFileName.isNotBlank() && q.source?.trim().equals(cleanFileName, ignoreCase = true)
            if (matchesBatch || matchesFile || q.id in matchedQuestionIds) {
                matchedQuestionIds.add(q.id)
            }
        }

        val removedCount = if (matchedQuestionIds.isNotEmpty() || cleanBatchId.isNotBlank() || cleanFileId.isNotBlank()) {
            val before = SampleData.questionsState.size
            SampleData.questionsState.removeAll { q ->
                val qApp = runCatching { TenantAuthManager.normalizeInternalAppId(q.appId) }.getOrDefault(q.appId)
                val appMatches = normApp.isBlank() || normApp.equals("ALL", ignoreCase = true) || qApp.equals(normApp, ignoreCase = true)
                appMatches && (
                    q.id in matchedQuestionIds ||
                        (cleanBatchId.isNotBlank() && q.importBatchId?.trim().equals(cleanBatchId, ignoreCase = true)) ||
                        (cleanFileId.isNotBlank() && q.importBatchId?.trim().equals(cleanFileId, ignoreCase = true)) ||
                        (cleanFileName.isNotBlank() && q.source?.trim().equals(cleanFileName, ignoreCase = true))
                    )
            }
            val delta = (before - SampleData.questionsState.size).coerceAtLeast(0)
            if (delta > 0) {
                SampleData.invalidateQuestionIndex()
            }
            delta
        } else 0

        val allStaleIds = buildList {
            if (cleanFileId.isNotBlank()) add(cleanFileId)
            if (cleanBatchId.isNotBlank()) add(cleanBatchId)
            if (cleanFileName.isNotBlank()) add(cleanFileName)
            addAll(matchedQuestionIds)
        }.distinct()

        purgeDeletedResourceIds(allStaleIds, context)
        return removedCount
    }
}
