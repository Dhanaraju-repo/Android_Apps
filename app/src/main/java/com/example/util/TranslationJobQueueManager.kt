package com.example.util

import android.content.Context
import com.example.data.SampleData
import com.example.model.TranslationContentType
import com.example.model.TranslationJobItem
import com.example.model.TranslationJobItemStatus
import com.example.model.TranslationJobRecord
import com.example.model.TranslationJobStatus
import com.example.model.normalizeTranslationLanguageCode
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class EnqueueJobOutcome(
    val job: TranslationJobRecord,
    val wasDuplicatePrevented: Boolean,
    val message: String
)

/**
 * Persistent background queue processor for batch translation across MCQs,
 * Syllabus Nodes (Subjects/Units/Topics), Current Affairs MCQs, CA Articles, and URLs.
 * Supports configurable batch size, pause/resume/cancel, retry with rate-limit backoff,
 * duplicate job prevention, restart recovery, and incomplete-job publish guards.
 */
object TranslationJobQueueManager {

    private const val PREFS_NAME = "learning_academy_translation_jobs_v1"
    private const val KEY_JOBS = "persisted_jobs"
    private const val MAX_JOBS = 60
    private val gson = Gson()

    @Volatile
    private var appContext: Context? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val activeRunnerJobs = ConcurrentHashMap<String, Job>()

    /** Customizable backoff delays for rate-limit/transient retries; tests can shorten these. */
    @Volatile
    internal var retryBackoffDelaysMs: List<Long> = listOf(450L, 1200L)

    /** Optional hook for deterministic queue item execution in unit tests. */
    @Volatile
    internal var customItemExecutorOverride: (suspend (TranslationJobRecord, TranslationJobItem) -> Result<Unit>)? = null

    private val _jobs = MutableStateFlow<List<TranslationJobRecord>>(emptyList())
    val jobs: StateFlow<List<TranslationJobRecord>> = _jobs.asStateFlow()

    fun init(context: Context, autoResumeInterrupted: Boolean = false) {
        appContext = context.applicationContext
        restoreInterruptedJobs(context.applicationContext, autoResume = autoResumeInterrupted)
    }

    fun clearForTesting() {
        activeRunnerJobs.values.forEach { it.cancel() }
        activeRunnerJobs.clear()
        _jobs.value = emptyList()
        customItemExecutorOverride = null
        retryBackoffDelaysMs = listOf(450L, 1200L)
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }

    private fun persistJobs() {
        val prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) ?: return
        prefs.edit().putString(KEY_JOBS, gson.toJson(_jobs.value.take(MAX_JOBS))).apply()
    }

    /**
     * Removes stale/deleted item IDs from all translation queue jobs and removes
     * any jobs whose items were completely deleted.
     */
    fun purgeStaleItemIds(staleIds: Collection<String>): Int {
        val staleSet = staleIds.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        if (staleSet.isEmpty()) return 0
        var removedCount = 0
        val updatedJobs = _jobs.value.mapNotNull { job ->
            val filteredItems = job.items.filterNot { item -> item.itemId.trim() in staleSet }
            val delta = job.items.size - filteredItems.size
            if (delta == 0) {
                job
            } else {
                removedCount += delta
                if (filteredItems.isEmpty()) {
                    activeRunnerJobs.remove(job.jobId)?.cancel()
                    null
                } else {
                    val completed = filteredItems.count { it.status == TranslationJobItemStatus.COMPLETED.code }
                    val failed = filteredItems.count { it.status == TranslationJobItemStatus.FAILED.code }
                    val skipped = filteredItems.count { it.status == TranslationJobItemStatus.SKIPPED.code }
                    val hasPending = filteredItems.any {
                        it.status == TranslationJobItemStatus.PENDING.code ||
                            it.status == TranslationJobItemStatus.PROCESSING.code
                    }
                    val nextStatus = when {
                        !hasPending && failed == 0 -> TranslationJobStatus.COMPLETED.code
                        !hasPending && failed > 0 -> TranslationJobStatus.FAILED.code
                        else -> job.status
                    }
                    job.copy(
                        status = nextStatus,
                        totalItems = filteredItems.size,
                        completedItems = completed,
                        failedItems = failed,
                        skippedItems = skipped,
                        items = filteredItems,
                        updatedAt = System.currentTimeMillis()
                    )
                }
            }
        }
        if (removedCount > 0) {
            _jobs.value = updatedJobs
            persistJobs()
        }
        return removedCount
    }

    fun restoreInterruptedJobs(context: Context? = appContext, autoResume: Boolean = false): List<TranslationJobRecord> {
        val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) ?: return emptyList()
        val json = prefs.getString(KEY_JOBS, null) ?: return emptyList()
        val parsed = runCatching {
            val type = object : TypeToken<List<TranslationJobRecord>>() {}.type
            gson.fromJson<List<TranslationJobRecord>>(json, type)
        }.getOrNull().orEmpty()

        val recovered = parsed.map { job ->
            if (job.status == TranslationJobStatus.RUNNING.code || job.status == TranslationJobStatus.QUEUED.code) {
                val resetItems = job.items.map { item ->
                    if (item.status == TranslationJobItemStatus.PROCESSING.code) {
                        item.copy(status = TranslationJobItemStatus.PENDING.code)
                    } else item
                }
                job.copy(
                    status = if (autoResume) TranslationJobStatus.QUEUED.code else TranslationJobStatus.PAUSED.code,
                    items = resetItems,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                job
            }
        }
        _jobs.value = recovered.take(MAX_JOBS)
        persistJobs()
        if (autoResume) {
            recovered.filter { it.status == TranslationJobStatus.QUEUED.code }.forEach { launchRunner(it.jobId) }
        }
        return recovered
    }

    fun computeSignature(
        examAppId: String,
        contentType: TranslationContentType,
        targetLang: String,
        itemIds: List<String>
    ): String {
        val normIds = itemIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted().joinToString(",")
        val raw = "${examAppId.trim().lowercase(Locale.ROOT)}|${contentType.code}|${normalizeTranslationLanguageCode(targetLang)}|$normIds"
        val hash = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun enqueueTranslationJob(
        examAppId: String,
        contentType: TranslationContentType,
        targetLang: String,
        items: List<TranslationJobItem>,
        batchSize: Int = 10,
        startImmediately: Boolean = true
    ): EnqueueJobOutcome {
        val normLang = normalizeTranslationLanguageCode(targetLang)
        if (normLang == "en" || LanguagePolicyEngine.isRemovedLegacyLanguage(normLang)) {
            val emptyJob = TranslationJobRecord(
                examAppId = examAppId,
                contentType = contentType.code,
                targetLang = normLang,
                status = TranslationJobStatus.FAILED.code,
                lastError = "Unsupported target language: $targetLang"
            )
            return EnqueueJobOutcome(emptyJob, false, emptyJob.lastError)
        }

        val cleanItems = items
            .filter { it.itemId.isNotBlank() && !ContentFileRegistryEngine.isTombstoned(it.itemId, appContext) }
            .distinctBy { it.itemId }
        if (cleanItems.isEmpty()) {
            val emptyJob = TranslationJobRecord(
                examAppId = examAppId,
                contentType = contentType.code,
                targetLang = normLang,
                status = TranslationJobStatus.COMPLETED.code
            )
            return EnqueueJobOutcome(emptyJob, false, "No items require translation.")
        }

        val sig = computeSignature(examAppId, contentType, normLang, cleanItems.map { it.itemId })
        val duplicate = _jobs.value.firstOrNull { existing ->
            existing.signatureKey == sig && !existing.isTerminal
        }
        if (duplicate != null) {
            return EnqueueJobOutcome(
                job = duplicate,
                wasDuplicatePrevented = true,
                message = "Duplicate active job prevented (${duplicate.jobId.take(8)} already ${duplicate.status.lowercase()})."
            )
        }

        val job = TranslationJobRecord(
            signatureKey = sig,
            examAppId = examAppId.trim().ifBlank { "default" },
            contentType = contentType.code,
            targetLang = normLang,
            batchSize = batchSize.coerceIn(1, 50),
            status = TranslationJobStatus.QUEUED.code,
            totalItems = cleanItems.size,
            items = cleanItems
        )
        _jobs.value = (listOf(job) + _jobs.value).take(MAX_JOBS)
        persistJobs()
        if (startImmediately) {
            launchRunner(job.jobId)
        }
        return EnqueueJobOutcome(
            job = job,
            wasDuplicatePrevented = false,
            message = "Queued ${cleanItems.size} ${contentType.displayLabel} item(s) in batches of ${job.batchSize}."
        )
    }

    fun pauseJob(jobId: String): TranslationJobRecord? {
        activeRunnerJobs.remove(jobId)?.cancel()
        val updated = updateJob(jobId) { current ->
            if (current.isTerminal) current
            else current.copy(
                status = TranslationJobStatus.PAUSED.code,
                items = current.items.map {
                    if (it.status == TranslationJobItemStatus.PROCESSING.code) {
                        it.copy(status = TranslationJobItemStatus.PENDING.code)
                    } else it
                },
                updatedAt = System.currentTimeMillis()
            )
        }
        persistJobs()
        return updated
    }

    fun resumeJob(jobId: String, startRunner: Boolean = true): TranslationJobRecord? {
        val current = _jobs.value.firstOrNull { it.jobId == jobId } ?: return null
        if (current.isTerminal && current.failedItems == 0) return current
        val updated = updateJob(jobId) { job ->
            job.copy(
                status = TranslationJobStatus.QUEUED.code,
                updatedAt = System.currentTimeMillis()
            )
        }
        persistJobs()
        if (startRunner && updated != null) {
            launchRunner(jobId)
        }
        return updated
    }

    fun cancelJob(jobId: String): TranslationJobRecord? {
        activeRunnerJobs.remove(jobId)?.cancel()
        val updated = updateJob(jobId) { current ->
            if (current.status == TranslationJobStatus.COMPLETED.code) current
            else current.copy(
                status = TranslationJobStatus.CANCELLED.code,
                items = current.items.map {
                    if (it.status == TranslationJobItemStatus.PROCESSING.code ||
                        it.status == TranslationJobItemStatus.PENDING.code
                    ) {
                        it.copy(status = TranslationJobItemStatus.SKIPPED.code)
                    } else it
                },
                skippedItems = current.items.count {
                    it.status == TranslationJobItemStatus.SKIPPED.code ||
                        it.status == TranslationJobItemStatus.PENDING.code ||
                        it.status == TranslationJobItemStatus.PROCESSING.code
                },
                updatedAt = System.currentTimeMillis()
            )
        }
        persistJobs()
        return updated
    }

    fun retryFailedItems(jobId: String, startRunner: Boolean = true): TranslationJobRecord? {
        val current = _jobs.value.firstOrNull { it.jobId == jobId } ?: return null
        val resetItems = current.items.map {
            if (it.status == TranslationJobItemStatus.FAILED.code) {
                it.copy(status = TranslationJobItemStatus.PENDING.code, errorMessage = "")
            } else it
        }
        val completed = resetItems.count { it.status == TranslationJobItemStatus.COMPLETED.code }
        val skipped = resetItems.count { it.status == TranslationJobItemStatus.SKIPPED.code }
        val updated = updateJob(jobId) {
            it.copy(
                items = resetItems,
                completedItems = completed,
                failedItems = 0,
                skippedItems = skipped,
                status = TranslationJobStatus.QUEUED.code,
                lastError = "",
                updatedAt = System.currentTimeMillis()
            )
        }
        persistJobs()
        if (startRunner && updated != null) {
            launchRunner(jobId)
        }
        return updated
    }

    fun removeJob(jobId: String) {
        activeRunnerJobs.remove(jobId)?.cancel()
        _jobs.value = _jobs.value.filterNot { it.jobId == jobId }
        persistJobs()
    }

    /**
     * Explicit reliability guard: prevents publishing / bulk-approving results from
     * any incomplete, paused, cancelled, or partially failed job.
     */
    fun canPublishJobResults(jobId: String): Pair<Boolean, String> {
        val job = _jobs.value.firstOrNull { it.jobId == jobId }
            ?: return false to "Job not found."
        if (!job.canPublish) {
            return false to "Job ${job.jobId.take(8)} is ${job.status} (${job.completedItems}/${job.totalItems} completed, ${job.failedItems} failed) and cannot be published."
        }
        return true to "Job is complete and ready for Admin verification/approval."
    }

    fun launchRunner(jobId: String): Job {
        activeRunnerJobs[jobId]?.let { existing ->
            if (existing.isActive) return existing
        }
        val launched = scope.launch {
            processJobSynchronously(jobId)
        }
        activeRunnerJobs[jobId] = launched
        return launched
    }

    suspend fun awaitJob(jobId: String) {
        activeRunnerJobs[jobId]?.join()
    }

    /**
     * Runs queued/pending items of a job in configured batch sizes with retry backoff,
     * pause/cancel responsiveness, and persistence. Also callable directly from tests.
     */
    suspend fun processJobSynchronously(jobId: String): TranslationJobRecord? {
        val initial = _jobs.value.firstOrNull { it.jobId == jobId } ?: return null
        if (initial.status == TranslationJobStatus.CANCELLED.code ||
            initial.status == TranslationJobStatus.PAUSED.code
        ) {
            return initial
        }

        updateJob(jobId) { it.copy(status = TranslationJobStatus.RUNNING.code, updatedAt = System.currentTimeMillis()) }
        persistJobs()

        try {
            while (true) {
                val snapshot = _jobs.value.firstOrNull { it.jobId == jobId } ?: break
                if (snapshot.status == TranslationJobStatus.PAUSED.code ||
                    snapshot.status == TranslationJobStatus.CANCELLED.code
                ) {
                    return snapshot
                }

                val nextBatch = snapshot.items
                    .filter { it.status == TranslationJobItemStatus.PENDING.code }
                    .take(snapshot.batchSize.coerceIn(1, 50))
                if (nextBatch.isEmpty()) break

                for (item in nextBatch) {
                    val latest = _jobs.value.firstOrNull { it.jobId == jobId } ?: break
                    if (latest.status == TranslationJobStatus.PAUSED.code ||
                        latest.status == TranslationJobStatus.CANCELLED.code
                    ) {
                        return latest
                    }

                    markItemStatus(jobId, item.itemId, TranslationJobItemStatus.PROCESSING, item.attempts, "")
                    val outcome = executeItemWithRetry(latest, item)
                    if (outcome.isSuccess) {
                        markItemStatus(
                            jobId,
                            item.itemId,
                            TranslationJobItemStatus.COMPLETED,
                            item.attempts + 1,
                            ""
                        )
                    } else {
                        val errMsg = outcome.exceptionOrNull()?.message?.ifBlank { "Translation failed" }
                            ?: "Translation failed"
                        markItemStatus(
                            jobId,
                            item.itemId,
                            TranslationJobItemStatus.FAILED,
                            item.attempts + 1,
                            errMsg
                        )
                    }
                }
                persistJobs()
            }

            val finalState = updateJob(jobId) { current ->
                if (current.status == TranslationJobStatus.PAUSED.code ||
                    current.status == TranslationJobStatus.CANCELLED.code
                ) {
                    current
                } else {
                    val finalStatus = if (current.failedItems > 0) {
                        TranslationJobStatus.FAILED.code
                    } else {
                        TranslationJobStatus.COMPLETED.code
                    }
                    current.copy(status = finalStatus, updatedAt = System.currentTimeMillis())
                }
            }
            persistJobs()
            return finalState
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            activeRunnerJobs.remove(jobId)
        }
    }

    private suspend fun executeItemWithRetry(
        job: TranslationJobRecord,
        item: TranslationJobItem
    ): Result<Unit> {
        val delays = retryBackoffDelaysMs
        var attempt = 0
        while (true) {
            val res = runCatching {
                val override = customItemExecutorOverride
                if (override != null) {
                    override.invoke(job, item).getOrThrow()
                } else {
                    executeDefaultItem(job, item).getOrThrow()
                }
            }
            if (res.isSuccess) return Result.success(Unit)
            val err = res.exceptionOrNull()?.message.orEmpty()
            val retryable = err.contains("429", ignoreCase = true) ||
                err.contains("rate", ignoreCase = true) ||
                err.contains("timeout", ignoreCase = true) ||
                err.contains("temporar", ignoreCase = true) ||
                attempt < delays.size
            if (!retryable || attempt >= delays.size) {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Translation failed"))
            }
            val waitMs = delays[attempt]
            attempt++
            if (waitMs > 0) delay(waitMs)
        }
    }

    private suspend fun executeDefaultItem(
        job: TranslationJobRecord,
        item: TranslationJobItem
    ): Result<Unit> {
        return when (job.contentType) {
            TranslationContentType.MCQ.code -> {
                val q = SampleData.questionsState.firstOrNull { it.id == item.itemId }
                    ?: return Result.failure(IllegalStateException("MCQ ${item.itemId} not found"))
                val updated = MultilingualExamManager.autoTranslateQuestionAndSave(q, job.targetLang)
                val entry = updated.languages[job.targetLang]
                val st = entry?.resolvedStatus()
                if (st != null && st != com.example.model.TranslationWorkflowStatus.FAILED && entry.question.isNotBlank()) {
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException(entry?.resolvedErrorMessage?.ifBlank { "Translation failed" } ?: "Translation failed"))
                }
            }
            TranslationContentType.CA_MCQ.code -> {
                CurrentAffairsTranslationManager.autoTranslateCaQuestionAndSave(
                    questionId = item.itemId,
                    targetLanguageCode = job.targetLang
                ).map { }
            }
            TranslationContentType.SUBJECT.code,
            TranslationContentType.UNIT.code,
            TranslationContentType.TOPIC.code -> {
                val nodeType = TranslationContentType.values().first { it.code == job.contentType }
                val res = MultilingualExamManager.autoTranslateSyllabusNodeAndSave(
                    nodeType = nodeType,
                    nodeId = item.itemId,
                    examAppId = job.examAppId,
                    targetLanguageCode = job.targetLang
                )
                if (res.isSuccess) Result.success(Unit)
                else Result.failure(res.exceptionOrNull() ?: IllegalStateException("Node translation failed"))
            }
            TranslationContentType.CA_ARTICLE.code -> {
                val article = SampleData.currentAffairsState.firstOrNull { it.id == item.itemId }
                    ?: return Result.failure(IllegalStateException("CA Article ${item.itemId} not found"))
                val (_, result) = UrlArticleContentEngine.fetchAndPrepareTranslationsForCurrentAffair(
                    context = appContext,
                    article = article,
                    targetLanguageCodes = listOf(job.targetLang)
                )
                val failMsg = result.failedLanguages[job.targetLang] ?: result.fetchError ?: result.persistenceError
                if (failMsg.isNullOrBlank()) Result.success(Unit)
                else Result.failure(IllegalStateException(failMsg))
            }
            TranslationContentType.URL_ARTICLE.code -> {
                val urlModel = SampleData.webUrlContentsState.firstOrNull { it.id == item.itemId }
                    ?: UniversalCurrentAffairsManager.currentAffairsWebUrlsState.firstOrNull { it.id == item.itemId }
                    ?: return Result.failure(IllegalStateException("URL item ${item.itemId} not found"))
                val isUni = UniversalCurrentAffairsManager.currentAffairsWebUrlsState.any { it.id == item.itemId }
                val (_, result) = UrlArticleContentEngine.fetchAndPrepareTranslationsForWebUrl(
                    context = appContext,
                    urlModel = urlModel,
                    targetLanguageCodes = listOf(job.targetLang),
                    isUniversalCa = isUni
                )
                val failMsg = result.failedLanguages[job.targetLang] ?: result.fetchError ?: result.persistenceError
                if (failMsg.isNullOrBlank()) Result.success(Unit)
                else Result.failure(IllegalStateException(failMsg))
            }
            else -> Result.failure(IllegalArgumentException("Unsupported content type ${job.contentType}"))
        }
    }

    private fun markItemStatus(
        jobId: String,
        itemId: String,
        itemStatus: TranslationJobItemStatus,
        attempts: Int,
        errorMessage: String
    ) {
        updateJob(jobId) { job ->
            val updatedItems = job.items.map { item ->
                if (item.itemId == itemId) {
                    item.copy(
                        status = itemStatus.code,
                        attempts = attempts,
                        errorMessage = errorMessage
                    )
                } else item
            }
            job.copy(
                items = updatedItems,
                completedItems = updatedItems.count { it.status == TranslationJobItemStatus.COMPLETED.code },
                failedItems = updatedItems.count { it.status == TranslationJobItemStatus.FAILED.code },
                skippedItems = updatedItems.count { it.status == TranslationJobItemStatus.SKIPPED.code },
                lastError = if (errorMessage.isNotBlank()) errorMessage else job.lastError,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    private inline fun updateJob(jobId: String, transform: (TranslationJobRecord) -> TranslationJobRecord): TranslationJobRecord? {
        var result: TranslationJobRecord? = null
        _jobs.value = _jobs.value.map { job ->
            if (job.jobId == jobId) {
                transform(job).also { result = it }
            } else job
        }
        return result
    }
}
