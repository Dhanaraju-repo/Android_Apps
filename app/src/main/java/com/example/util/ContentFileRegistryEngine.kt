package com.example.util

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import com.example.data.SampleData
import com.example.model.ContentFileCategoryTab
import com.example.model.ContentFileRecord
import com.example.model.ContentSubscriptionAccess
import com.example.model.CurrentAffair
import com.example.model.FileHierarchyCategory
import com.example.model.FileTranslationStats
import com.example.model.ManagedContentAssetType
import com.example.model.SupportedLanguageCatalog
import com.example.model.SynchronizedDeletionMode
import com.example.model.SynchronizedDeletionPlan
import com.example.model.SynchronizedDeletionResult
import com.example.model.TranslatedDerivativeRecord
import com.example.model.TranslationWorkflowStatus
import com.example.model.WebUrlContentModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Centralized Category-Wise Content & Translation File Registry and Reference-Safe Deletion Engine.
 *
 * - Automatically groups all JSON MCQ packages, PDFs, Syllabus URLs, Current Affairs articles,
 *   CA Web URLs, and their stored translated files into:
 *     - Exam App / Subject / Unit / Topic
 *     - Exam App / Current Affairs / Year / Month
 * - Separately categorizes Original Files, Translated Files, Approved, Rejected, and Failed items.
 * - Computes strictly deduplicated ONCE-PER-FILE translation statistics (`successfullyTranslated`,
 *   `failed`, `pending`, `rejected`, `approvedMcqs`).
 * - Executes reference-safe synchronized deletion (detaches app reference when sibling apps
 *   share the file, and cascades original + translated file cleanup only when 0 references remain).
 */
object ContentFileRegistryEngine {

    private const val TOMBSTONE_PREFS = "content_file_tombstones_v1"
    private const val KEY_TOMBSTONE_IDS = "tombstoned_resource_ids"

    val registryRevision = mutableIntStateOf(0)

    fun notifyRegistryChanged() {
        registryRevision.intValue += 1
    }
    private val memoryTombstones = mutableStateListOf<String>()

    fun clearTombstonesForTesting(context: Context? = null) {
        memoryTombstones.clear()
        context?.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
        registryRevision.intValue += 1
    }

    fun isTombstoned(resourceId: String?, context: Context? = null): Boolean {
        val clean = resourceId?.trim().orEmpty()
        if (clean.isBlank()) return false
        if (clean in memoryTombstones) return true
        val persisted = context?.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
            ?.getStringSet(KEY_TOMBSTONE_IDS, emptySet())
            .orEmpty()
        return clean in persisted
    }

    fun addTombstones(ids: Collection<String>, context: Context?) {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return
        cleanIds.forEach { id ->
            if (id !in memoryTombstones) memoryTombstones.add(id)
        }
        val prefs = context?.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE) ?: return
        val existing = prefs.getStringSet(KEY_TOMBSTONE_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        existing.addAll(cleanIds)
        prefs.edit().putStringSet(KEY_TOMBSTONE_IDS, existing).apply()
    }

    fun recordDeletedResourceTombstones(
        ids: Collection<String>,
        context: Context? = SampleData.getAppContext()
    ) {
        addTombstones(ids, context)
        registryRevision.intValue += 1
    }

    fun clearTombstonesForIds(
        ids: Collection<String>,
        context: Context? = SampleData.getAppContext()
    ) {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        if (cleanIds.isEmpty()) return
        memoryTombstones.removeAll { it in cleanIds }
        val prefs = context?.getSharedPreferences(TOMBSTONE_PREFS, Context.MODE_PRIVATE)
        if (prefs != null) {
            val existing = prefs.getStringSet(KEY_TOMBSTONE_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
            if (existing.removeAll(cleanIds)) {
                prefs.edit().putStringSet(KEY_TOMBSTONE_IDS, existing).apply()
            }
        }
        registryRevision.intValue += 1
    }

    fun isQuestionOrBatchTombstoned(
        question: com.example.model.Question,
        context: Context? = SampleData.getAppContext()
    ): Boolean {
        if (isTombstoned(question.id, context)) return true
        val batchId = question.importBatchId?.trim().orEmpty()
        if (batchId.isNotBlank() && isTombstoned(batchId, context)) return true
        val sourceName = question.source?.trim().orEmpty()
        if (sourceName.isNotBlank() && isTombstoned(sourceName, context)) return true
        return false
    }

    fun buildCategoryFileIndex(appIdFilter: String = "ALL"): List<ContentFileRecord> {
        SampleData.getAppContext()?.let { SharedContentReferenceManager.initialize(it) }

        val normFilter = appIdFilter.trim().let {
            if (it.isBlank() || it.equals("ALL", ignoreCase = true)) "ALL"
            else TenantAuthManager.normalizeInternalAppId(it)
        }
        val appsById = SampleData.appsListState.associateBy {
            TenantAuthManager.normalizeInternalAppId(it.id).ifBlank { it.id }
        }
        val subjectsList = SampleData.subjectsState.toList()
        val subjectLookup = subjectsList.associateBy { it.id }
        val unitLookup = mutableMapOf<String, String>()
        val topicLookup = mutableMapOf<String, String>()
        subjectsList.forEach { subj ->
            subj.units.forEach { unit ->
                unitLookup[unit.id] = unit.name
                unit.topics.forEach { topic ->
                    topicLookup[topic.id] = topic.name
                }
            }
        }

        val recordsById = LinkedHashMap<String, ContentFileRecord>()

        val ctx = SampleData.getAppContext()
        // 1. JSON / MCQ Batches grouped strictly by unique source package/batch & destination
        val activeQuestions = SampleData.questionsState.toList()
            .asSequence()
            .filter { q ->
                SampleData.isValidActiveQuestion(q, ctx) &&
                    (normFilter == "ALL" || SampleData.matchesStrictAppId(q.appId, normFilter))
            }
            .distinctBy { "${TenantAuthManager.normalizeInternalAppId(it.appId).ifBlank { it.appId }}|${it.id.trim()}" }
            .toList()

        val jsonGroups = activeQuestions.groupBy { q ->
            val appNorm = TenantAuthManager.normalizeInternalAppId(q.appId).ifBlank { q.appId }
            val batchOrFileKey = q.importBatchId?.takeIf { it.isNotBlank() }
                ?: q.source?.takeIf { it.isNotBlank() }
                ?: "scope_${q.subjectId}_${q.unitId}_${q.topicId}"
            "$appNorm|$batchOrFileKey|${q.subjectId}|${q.unitId}|${q.topicId}"
        }

        jsonGroups.forEach { (groupKey, rawQuestions) ->
            val uniqueQuestions = rawQuestions.distinctBy { it.id }
            val first = uniqueQuestions.firstOrNull() ?: return@forEach
            val normApp = TenantAuthManager.normalizeInternalAppId(first.appId).ifBlank { first.appId }
            val secondaryCode = LanguagePolicyEngine.resolveSecondaryLanguageCode(normApp)
            val secondaryLang = SupportedLanguageCatalog.findByCode(secondaryCode)

            val fileId = buildDeterministicJsonFileId(normApp, groupKey)
            if (isTombstoned(fileId, ctx)) return@forEach

            var translatedCount = 0
            var failedCount = 0
            var rejectedCount = 0
            var pendingCount = 0
            var approvedMcqsCount = 0

            uniqueQuestions.forEach { q ->
                val secContent = q.languages[secondaryCode]
                val status = secContent?.resolvedStatus()
                val hasContent = secContent != null &&
                    secContent.question.isNotBlank() &&
                    secContent.options.values.any { it.isNotBlank() }

                when (status) {
                    TranslationWorkflowStatus.APPROVED -> {
                        approvedMcqsCount++
                        translatedCount++
                    }
                    TranslationWorkflowStatus.FAILED -> failedCount++
                    TranslationWorkflowStatus.REJECTED -> rejectedCount++
                    TranslationWorkflowStatus.PENDING, null -> {
                        if (hasContent) {
                            translatedCount++
                            pendingCount++
                        } else {
                            pendingCount++
                        }
                    }
                    else -> {
                        if (hasContent) {
                            translatedCount++
                            pendingCount++
                        } else {
                            pendingCount++
                        }
                    }
                }
            }

            val subjName = subjectLookup[first.subjectId]?.name ?: first.subjectId
            val unitName = unitLookup[first.unitId].orEmpty()
            val topicName = topicLookup[first.topicId].orEmpty()
            val appName = appsById[normApp]?.name ?: normApp.uppercase(Locale.US)
            val displayFileName = first.source?.takeIf { it.isNotBlank() }
                ?: "${topicName.ifBlank { unitName.ifBlank { subjName } }.replace(" ", "_")}_mcqs.json"

            val batchId = first.importBatchId.orEmpty()
            val packageHash = SharedContentReferenceManager.resolveBatchHash(batchId, uniqueQuestions)
            val sharedAsset = SharedContentReferenceManager.findSharedAssetForBatchOrHash(batchId, packageHash)
            val appBinding = sharedAsset?.appBindings?.firstOrNull {
                TenantAuthManager.normalizeInternalAppId(it.appId).equals(normApp, ignoreCase = true)
            }
            val refAppIds = sharedAsset?.appBindings
                ?.map { TenantAuthManager.normalizeInternalAppId(it.appId) }
                ?.distinct()
                ?.takeIf { it.isNotEmpty() }
                ?: listOf(normApp)

            val category = FileHierarchyCategory(
                isCurrentAffairs = false,
                appId = normApp,
                appName = appName,
                subjectId = first.subjectId,
                subjectName = subjName,
                unitId = first.unitId,
                unitName = unitName,
                topicId = first.topicId,
                topicName = topicName
            )
            val translatedFolder = category.translatedFolderPath(secondaryCode)
            val storedArtifact = SharedContentReferenceManager.translatedArtifactsState.value.firstOrNull { art ->
                (art.sharedContentId.isNotBlank() && art.sharedContentId == sharedAsset?.sharedContentId &&
                    art.languageCode == secondaryCode &&
                    TenantAuthManager.normalizeInternalAppId(art.appId).equals(normApp, ignoreCase = true)) ||
                    (art.parentOriginalFileId == fileId && art.languageCode == secondaryCode)
            }

            val derivativeStatus = when {
                approvedMcqsCount == uniqueQuestions.size && uniqueQuestions.isNotEmpty() -> "APPROVED"
                failedCount > 0 && translatedCount == 0 -> "FAILED"
                rejectedCount > 0 && approvedMcqsCount == 0 -> "REJECTED"
                else -> "PENDING"
            }

            val derivative = TranslatedDerivativeRecord(
                translatedFileId = storedArtifact?.translatedFileId ?: "${fileId}_$secondaryCode",
                parentOriginalFileId = fileId,
                languageCode = secondaryCode,
                languageLabel = secondaryLang.englishName,
                status = derivativeStatus,
                totalUnits = uniqueQuestions.size,
                translatedUnits = translatedCount,
                approvedUnits = approvedMcqsCount,
                failedUnits = failedCount,
                rejectedUnits = rejectedCount,
                pendingUnits = pendingCount,
                storageRefOrCacheKey = storedArtifact?.storagePath
                    ?: sharedAsset?.translatedLanguagePaths?.get(secondaryCode)
                    ?: batchId,
                folderPath = storedArtifact?.folderPath ?: translatedFolder,
                sourceContentHash = packageHash,
                updatedAt = storedArtifact?.updatedAt ?: uniqueQuestions.maxOfOrNull { it.updatedAt } ?: System.currentTimeMillis()
            )

            val visibleFlag = appBinding?.isVisibleToStudents ?: uniqueQuestions.any { it.isActive }
            val approvedFlag = appBinding?.isApprovedForApp ?: (approvedMcqsCount == uniqueQuestions.size && uniqueQuestions.isNotEmpty())
            val subscriptionAccess = appBinding?.subscriptionAccess ?: ContentSubscriptionAccess.INHERIT_SUBJECT

            recordsById[fileId] = ContentFileRecord(
                fileId = fileId,
                assetType = ManagedContentAssetType.JSON_PACKAGE,
                category = category,
                title = displayFileName,
                fileName = displayFileName,
                storagePath = sharedAsset?.canonicalStoragePath.orEmpty(),
                contentHash = packageHash,
                sizeBytes = sharedAsset?.sizeBytes ?: 0L,
                importBatchId = batchId,
                linkedQuestionIds = uniqueQuestions.map { it.id },
                targetSecondaryLanguageCode = secondaryCode,
                targetSecondaryLanguageLabel = secondaryLang.englishName,
                translatedDerivatives = listOf(derivative),
                stats = FileTranslationStats(
                    successfullyTranslated = translatedCount,
                    failed = failedCount,
                    rejected = rejectedCount,
                    pending = pendingCount,
                    approvedMcqs = approvedMcqsCount,
                    totalItems = uniqueQuestions.size
                ),
                publicationStatus = if (visibleFlag) "PUBLISHED" else "HIDDEN",
                updatedAt = uniqueQuestions.maxOfOrNull { it.updatedAt } ?: System.currentTimeMillis(),
                sharedContentId = sharedAsset?.sharedContentId.orEmpty(),
                referencedAppIds = refAppIds,
                isSharedAcrossApps = refAppIds.size > 1,
                isVisibleToStudents = visibleFlag,
                isApprovedForApp = approvedFlag,
                subscriptionAccess = subscriptionAccess,
                originalFolderPath = category.originalFolderPath,
                translatedFolderPaths = mapOf(secondaryCode to derivative.folderPath)
            )
        }

        // 2. Syllabus PDFs
        SampleData.pdfDocumentsState.toList()
            .filter { pdf ->
                pdf.id.isNotBlank() &&
                    !isTombstoned(pdf.id, ctx) &&
                    matchesAppFilter(pdf.appId, normFilter)
            }
            .distinctBy { it.id }
            .forEach { pdf ->
                val normApp = TenantAuthManager.normalizeInternalAppId(pdf.appId).ifBlank { pdf.appId }
                val fileId = "file_pdf_${pdf.id}"
                if (isTombstoned(fileId, ctx)) return@forEach
                val secondaryCode = LanguagePolicyEngine.resolveSecondaryLanguageCode(normApp)
                val secondaryLang = SupportedLanguageCatalog.findByCode(secondaryCode)
                val category = FileHierarchyCategory(
                    isCurrentAffairs = false,
                    appId = normApp,
                    appName = appsById[normApp]?.name ?: normApp.uppercase(Locale.US),
                    subjectId = pdf.subjectId,
                    subjectName = subjectLookup[pdf.subjectId]?.name ?: pdf.subjectId,
                    unitId = pdf.unitId,
                    unitName = unitLookup[pdf.unitId].orEmpty(),
                    topicId = pdf.topicId,
                    topicName = topicLookup[pdf.topicId].orEmpty()
                )
                recordsById[fileId] = ContentFileRecord(
                    fileId = fileId,
                    assetType = ManagedContentAssetType.PDF_DOCUMENT,
                    category = category,
                    title = pdf.title.ifBlank { pdf.fileName },
                    fileName = pdf.fileName.ifBlank { pdf.title },
                    sourceUrl = pdf.pdfUrl,
                    storagePath = pdf.storagePath,
                    sizeBytes = pdf.fileSizeBytes,
                    linkedPdfId = pdf.id,
                    targetSecondaryLanguageCode = secondaryCode,
                    targetSecondaryLanguageLabel = secondaryLang.englishName,
                    stats = FileTranslationStats(totalItems = 1),
                    publicationStatus = if (pdf.isPublished) "PUBLISHED" else "DRAFT",
                    updatedAt = pdf.updatedAt,
                    referencedAppIds = listOf(normApp),
                    isVisibleToStudents = pdf.isPublished,
                    isApprovedForApp = pdf.isPublished,
                    originalFolderPath = category.originalFolderPath
                )
            }

        // 3. Syllabus Website URLs
        SampleData.webUrlContentsState.toList()
            .filter { urlDoc ->
                urlDoc.id.isNotBlank() &&
                    !urlDoc.id.startsWith("sublink_", ignoreCase = true) &&
                    !urlDoc.id.startsWith("linked_page_", ignoreCase = true) &&
                    !isTombstoned(urlDoc.id, ctx) &&
                    matchesAppFilter(urlDoc.appId, normFilter)
            }
            .distinctBy { it.id }
            .forEach { urlDoc ->
                val normApp = TenantAuthManager.normalizeInternalAppId(urlDoc.appId).ifBlank { urlDoc.appId }
                val fileId = "file_url_${urlDoc.id}"
                if (isTombstoned(fileId, ctx)) return@forEach
                val secondaryCode = LanguagePolicyEngine.resolveSecondaryLanguageCode(normApp)
                val secondaryLang = SupportedLanguageCatalog.findByCode(secondaryCode)
                val category = FileHierarchyCategory(
                    isCurrentAffairs = false,
                    appId = normApp,
                    appName = appsById[normApp]?.name ?: normApp.uppercase(Locale.US),
                    subjectId = urlDoc.subjectId,
                    subjectName = subjectLookup[urlDoc.subjectId]?.name ?: urlDoc.subjectId,
                    unitId = urlDoc.unitId,
                    unitName = unitLookup[urlDoc.unitId].orEmpty(),
                    topicId = urlDoc.topicId,
                    topicName = topicLookup[urlDoc.topicId].orEmpty()
                )
                val (stats, derivative) = computeUrlTranslationStats(
                    parentFileId = fileId,
                    urlDoc = urlDoc,
                    secondaryCode = secondaryCode,
                    secondaryLabel = secondaryLang.englishName,
                    translatedFolderPath = category.translatedFolderPath(secondaryCode)
                )
                recordsById[fileId] = ContentFileRecord(
                    fileId = fileId,
                    assetType = ManagedContentAssetType.SYLLABUS_URL,
                    category = category,
                    title = urlDoc.title.ifBlank { urlDoc.sourceHost },
                    fileName = urlDoc.normalizedUrl.ifBlank { urlDoc.url },
                    sourceUrl = urlDoc.normalizedUrl.ifBlank { urlDoc.url },
                    contentHash = urlDoc.sourceContentHash,
                    linkedUrlId = urlDoc.id,
                    targetSecondaryLanguageCode = secondaryCode,
                    targetSecondaryLanguageLabel = secondaryLang.englishName,
                    translatedDerivatives = listOf(derivative),
                    stats = stats,
                    publicationStatus = if (urlDoc.isPublished) "PUBLISHED" else "DRAFT",
                    updatedAt = urlDoc.updatedAt,
                    referencedAppIds = listOf(normApp),
                    isVisibleToStudents = urlDoc.isPublished,
                    isApprovedForApp = urlDoc.isTranslationApproved(secondaryCode),
                    originalFolderPath = category.originalFolderPath,
                    translatedFolderPaths = mapOf(secondaryCode to derivative.folderPath)
                )
            }

        // 4. Current Affairs Articles & External Links (Year -> Month)
        SampleData.currentAffairsState.toList()
            .filter { ca ->
                ca.id.isNotBlank() &&
                    !isTombstoned(ca.id, ctx) &&
                    matchesAppFilter(ca.appId, normFilter)
            }
            .distinctBy { ca -> ca.id }
            .forEach { ca ->
                val rawApp = ca.appId.ifBlank { "ALL" }
                val normApp = if (rawApp.equals("ALL", ignoreCase = true)) "ALL" else TenantAuthManager.normalizeInternalAppId(rawApp)
                val fileId = "file_ca_${ca.id}"
                if (isTombstoned(fileId, ctx)) return@forEach
                val secondaryCode = if (normApp == "ALL") "hi" else LanguagePolicyEngine.resolveSecondaryLanguageCode(normApp)
                val secondaryLang = SupportedLanguageCatalog.findByCode(secondaryCode)
                val category = FileHierarchyCategory(
                    isCurrentAffairs = true,
                    appId = normApp,
                    appName = if (normApp == "ALL") "All Exam Apps" else (appsById[normApp]?.name ?: normApp.uppercase(Locale.US)),
                    caYear = ca.year.ifBlank { extractYearFallback(ca.publishedDate) },
                    caMonth = ca.month.ifBlank { extractMonthFallback(ca.publishedDate) }
                )
                val allLangCodes = buildSet {
                    add(secondaryCode)
                    (ca.localizedTitles as Map<String, String>?).orEmpty().keys.forEach { add(it) }
                    (ca.localizedContents as Map<String, String>?).orEmpty().keys.forEach { add(it) }
                    (ca.translationStatuses as Map<String, String>?).orEmpty().keys.forEach { add(it) }
                    (ca.approvedLanguages as Map<String, Boolean>?).orEmpty().keys.forEach { add(it) }
                    ca.publishedAppIdsByLanguage.keys.forEach { add(it) }
                }.map { com.example.model.normalizeTranslationLanguageCode(it) }
                    .filter { it.isNotBlank() && it != "en" && !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
                    .distinct()

                val derivatives = allLangCodes.map { langCode ->
                    val langInfo = SupportedLanguageCatalog.findByCode(langCode)
                    computeCurrentAffairStats(
                        parentFileId = fileId,
                        article = ca,
                        secondaryCode = langCode,
                        secondaryLabel = langInfo.englishName,
                        translatedFolderPath = category.translatedFolderPath(langCode)
                    ).second
                }
                val (stats, primaryDerivative) = computeCurrentAffairStats(
                    parentFileId = fileId,
                    article = ca,
                    secondaryCode = secondaryCode,
                    secondaryLabel = secondaryLang.englishName,
                    translatedFolderPath = category.translatedFolderPath(secondaryCode)
                )
                val resolvedUrl = ca.externalUrl.ifBlank { ca.sourceUrl.orEmpty() }
                val mappedApps = (ca.mappedAppIds + ca.publishedAppIdsByLanguage.values.flatten())
                    .filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
                    .distinct()
                recordsById[fileId] = ContentFileRecord(
                    fileId = fileId,
                    assetType = ManagedContentAssetType.CA_ARTICLE,
                    category = category,
                    title = ca.title,
                    fileName = if (resolvedUrl.isNotBlank()) resolvedUrl else "${ca.title.take(40)}.json",
                    sourceUrl = resolvedUrl,
                    contentHash = (ca.sourceContentHash as String?).orEmpty(),
                    linkedArticleId = ca.id,
                    targetSecondaryLanguageCode = secondaryCode,
                    targetSecondaryLanguageLabel = secondaryLang.englishName,
                    translatedDerivatives = derivatives.ifEmpty { listOf(primaryDerivative) },
                    stats = stats,
                    publicationStatus = ca.status.ifBlank { "PUBLISHED" },
                    updatedAt = ca.updatedAt,
                    referencedAppIds = mappedApps.ifEmpty { if (normApp == "ALL") emptyList() else listOf(normApp) },
                    isVisibleToStudents = ca.status.equals("PUBLISHED", ignoreCase = true),
                    isApprovedForApp = ca.isTranslationApproved(secondaryCode),
                    originalFolderPath = category.originalFolderPath,
                    translatedFolderPaths = derivatives.associate { it.languageCode to it.folderPath }
                        .ifEmpty { mapOf(secondaryCode to primaryDerivative.folderPath) }
                )
            }

        // 4b. Monthly Current Affairs Practice MCQ Compilations (Master & App Editions)
        SampleData.monthlyCurrentAffairsState.toList()
            .filter { ed ->
                ed.id.isNotBlank() &&
                    !isTombstoned(ed.id, ctx) &&
                    (normFilter == "ALL" || ed.appId.equals(normFilter, ignoreCase = true) || ed.mappedAppIds.contains(normFilter) || ed.appId.equals("ALL", ignoreCase = true))
            }
            .distinctBy { it.id }
            .forEach { ed ->
                val rawApp = ed.appId.ifBlank { "ALL" }
                val normApp = if (rawApp.equals("ALL", ignoreCase = true)) "ALL" else TenantAuthManager.normalizeInternalAppId(rawApp)
                val fileId = "file_ca_mcq_${ed.id}"
                if (isTombstoned(fileId, ctx)) return@forEach
                val secondaryCode = if (normApp == "ALL") "te" else LanguagePolicyEngine.resolveSecondaryLanguageCode(normApp)
                val secondaryLang = SupportedLanguageCatalog.findByCode(secondaryCode)
                val category = FileHierarchyCategory(
                    isCurrentAffairs = true,
                    appId = normApp,
                    appName = if (normApp == "ALL") "All Exam Apps" else (appsById[normApp]?.name ?: normApp.uppercase(Locale.US)),
                    caYear = ed.year.ifBlank { "2026" },
                    caMonth = ed.month.ifBlank { "General" }
                )
                val allQuestions = ed.sets.flatMap { it.questions }.ifEmpty { ed.questions }
                val langCodes = buildSet {
                    ed.languageVersions.keys.forEach { add(it) }
                    allQuestions.forEach { q -> q.languages.keys.forEach { add(it) } }
                }.map { com.example.model.normalizeTranslationLanguageCode(it) }
                    .filter { it.isNotBlank() && it != "en" && !LanguagePolicyEngine.isRemovedLegacyLanguage(it) }
                    .distinct()
                    .ifEmpty { listOf(secondaryCode) }

                val derivatives = langCodes.map { langCode ->
                    val langInfo = SupportedLanguageCatalog.findByCode(langCode)
                    val counts = CurrentAffairsTranslationManager.summarizeEditionLanguageStatus(ed, langCode)
                    val verState = ed.languageVersions[langCode]
                    val derivedStatus = when {
                        verState?.isPublished == true || (counts.total > 0 && counts.approved == counts.total) -> TranslationWorkflowStatus.APPROVED.code
                        counts.failed > 0 -> TranslationWorkflowStatus.FAILED.code
                        counts.rejected > 0 -> TranslationWorkflowStatus.REJECTED.code
                        else -> TranslationWorkflowStatus.PENDING.code
                    }
                    TranslatedDerivativeRecord(
                        translatedFileId = "${fileId}_$langCode",
                        parentOriginalFileId = fileId,
                        languageCode = langCode,
                        languageLabel = langInfo.englishName,
                        status = derivedStatus,
                        totalUnits = counts.total,
                        translatedUnits = counts.approved + counts.pending,
                        approvedUnits = counts.approved,
                        failedUnits = counts.failed,
                        rejectedUnits = counts.rejected,
                        pendingUnits = counts.pending,
                        folderPath = category.translatedFolderPath(langCode),
                        updatedAt = verState?.updatedAt ?: ed.updatedAt
                    )
                }
                val primaryCounts = CurrentAffairsTranslationManager.summarizeEditionLanguageStatus(ed, langCodes.first())
                val mappedApps = (ed.mappedAppIds + ed.languageVersions.values.flatMap { it.publishedAppIds })
                    .filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
                    .distinct()
                recordsById[fileId] = ContentFileRecord(
                    fileId = fileId,
                    assetType = ManagedContentAssetType.CA_MCQ_COMPILATION,
                    category = category,
                    title = ed.title.ifBlank { "${ed.month} ${ed.year} Current Affairs MCQs" },
                    fileName = "${ed.month}_${ed.year}_CA_MCQs.json",
                    linkedQuestionIds = allQuestions.map { it.id },
                    targetSecondaryLanguageCode = langCodes.first(),
                    targetSecondaryLanguageLabel = SupportedLanguageCatalog.findByCode(langCodes.first()).englishName,
                    translatedDerivatives = derivatives,
                    stats = FileTranslationStats(
                        successfullyTranslated = primaryCounts.approved + primaryCounts.pending,
                        failed = primaryCounts.failed,
                        rejected = primaryCounts.rejected,
                        pending = primaryCounts.pending,
                        approvedMcqs = primaryCounts.approved,
                        totalItems = allQuestions.size
                    ),
                    publicationStatus = if (ed.isActive && !ed.isArchived) "PUBLISHED" else "DRAFT",
                    updatedAt = ed.updatedAt,
                    referencedAppIds = mappedApps.ifEmpty { if (normApp == "ALL") emptyList() else listOf(normApp) },
                    isVisibleToStudents = ed.isActive && !ed.isArchived,
                    isApprovedForApp = ed.languageVersions.values.any { it.isPublished } || primaryCounts.approved > 0,
                    originalFolderPath = category.originalFolderPath,
                    translatedFolderPaths = derivatives.associate { it.languageCode to it.folderPath }
                )
            }

        // 5. Universal Current Affairs Website URLs
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.toList()
            .filter { urlDoc ->
                urlDoc.id.isNotBlank() &&
                    !isTombstoned(urlDoc.id, ctx) &&
                    matchesAppFilter(urlDoc.appId, normFilter)
            }
            .distinctBy { it.id }
            .forEach { urlDoc ->
                val rawApp = urlDoc.appId.ifBlank { "ALL" }
                val normApp = if (rawApp.equals("ALL", ignoreCase = true)) "ALL" else TenantAuthManager.normalizeInternalAppId(rawApp)
                val fileId = "file_ca_url_${urlDoc.id}"
                if (isTombstoned(fileId, ctx)) return@forEach
                val secondaryCode = if (normApp == "ALL") "hi" else LanguagePolicyEngine.resolveSecondaryLanguageCode(normApp)
                val secondaryLang = SupportedLanguageCatalog.findByCode(secondaryCode)
                val year = extractYearFromEpoch(urlDoc.uploadedAt)
                val month = extractMonthFromEpoch(urlDoc.uploadedAt)
                val category = FileHierarchyCategory(
                    isCurrentAffairs = true,
                    appId = normApp,
                    appName = if (normApp == "ALL") "All Exam Apps" else (appsById[normApp]?.name ?: normApp.uppercase(Locale.US)),
                    caYear = year,
                    caMonth = month
                )
                val (stats, derivative) = computeUrlTranslationStats(
                    parentFileId = fileId,
                    urlDoc = urlDoc,
                    secondaryCode = secondaryCode,
                    secondaryLabel = secondaryLang.englishName,
                    translatedFolderPath = category.translatedFolderPath(secondaryCode)
                )
                recordsById[fileId] = ContentFileRecord(
                    fileId = fileId,
                    assetType = ManagedContentAssetType.CA_EXTERNAL_URL,
                    category = category,
                    title = urlDoc.title.ifBlank { urlDoc.sourceHost },
                    fileName = urlDoc.normalizedUrl.ifBlank { urlDoc.url },
                    sourceUrl = urlDoc.normalizedUrl.ifBlank { urlDoc.url },
                    contentHash = urlDoc.sourceContentHash,
                    linkedUrlId = urlDoc.id,
                    targetSecondaryLanguageCode = secondaryCode,
                    targetSecondaryLanguageLabel = secondaryLang.englishName,
                    translatedDerivatives = listOf(derivative),
                    stats = stats,
                    publicationStatus = if (urlDoc.isPublished) "PUBLISHED" else "DRAFT",
                    updatedAt = urlDoc.updatedAt,
                    referencedAppIds = if (normApp == "ALL") emptyList() else listOf(normApp),
                    isVisibleToStudents = urlDoc.isPublished,
                    isApprovedForApp = urlDoc.isTranslationApproved(secondaryCode),
                    originalFolderPath = category.originalFolderPath,
                    translatedFolderPaths = mapOf(secondaryCode to derivative.folderPath)
                )
            }

        // 6. Posters
        SampleData.postersState.toList()
            .filter { poster ->
                poster.id.isNotBlank() &&
                    !isTombstoned(poster.id, ctx) &&
                    !isTombstoned("file_poster_${poster.id}", ctx) &&
                    (normFilter == "ALL" || poster.mappedAppIds.isEmpty() ||
                        matchesAppFilter(poster.appId, normFilter) ||
                        poster.mappedAppIds.any { matchesAppFilter(it, normFilter) })
            }
            .distinctBy { it.id }
            .forEach { poster ->
                val rawApp = poster.mappedAppIds.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: poster.appId.ifBlank { "ALL" }
                val normApp = if (rawApp.equals("ALL", ignoreCase = true)) "ALL" else TenantAuthManager.normalizeInternalAppId(rawApp)
                val fileId = "file_poster_${poster.id}"
                val category = FileHierarchyCategory(
                    isCurrentAffairs = false,
                    appId = normApp,
                    appName = if (normApp == "ALL") "All Exam Apps" else (appsById[normApp]?.name ?: normApp.uppercase(Locale.US)),
                    subjectName = "Posters"
                )
                recordsById[fileId] = ContentFileRecord(
                    fileId = fileId,
                    assetType = ManagedContentAssetType.POSTER,
                    category = category,
                    title = poster.title.ifBlank { "Poster ${poster.id}" },
                    fileName = poster.title.ifBlank { poster.id },
                    sourceUrl = poster.imageUrl,
                    storagePath = poster.imageUrl,
                    stats = FileTranslationStats(totalItems = 1),
                    publicationStatus = if (poster.isActive) "PUBLISHED" else "DRAFT",
                    updatedAt = System.currentTimeMillis(),
                    referencedAppIds = poster.mappedAppIds,
                    isSharedAcrossApps = poster.isSharedMultiApp || poster.mappedAppIds.size > 1,
                    isVisibleToStudents = poster.isActive,
                    isApprovedForApp = poster.isActive,
                    originalFolderPath = category.originalFolderPath
                )
            }

        // 7. Wallpapers
        SampleData.appWallpapersState.toList()
            .filter { wp ->
                wp.id.isNotBlank() &&
                    !isTombstoned(wp.id, ctx) &&
                    !isTombstoned("file_wallpaper_${wp.id}", ctx) &&
                    (normFilter == "ALL" || wp.mappedAppIds.isEmpty() ||
                        wp.mappedAppIds.any { matchesAppFilter(it, normFilter) })
            }
            .distinctBy { it.id }
            .forEach { wp ->
                val rawApp = wp.mappedAppIds.firstOrNull()?.takeIf { it.isNotBlank() } ?: "ALL"
                val normApp = if (rawApp.equals("ALL", ignoreCase = true)) "ALL" else TenantAuthManager.normalizeInternalAppId(rawApp)
                val fileId = "file_wallpaper_${wp.id}"
                val category = FileHierarchyCategory(
                    isCurrentAffairs = false,
                    appId = normApp,
                    appName = if (normApp == "ALL") "All Exam Apps" else (appsById[normApp]?.name ?: normApp.uppercase(Locale.US)),
                    subjectName = "Wallpapers"
                )
                recordsById[fileId] = ContentFileRecord(
                    fileId = fileId,
                    assetType = ManagedContentAssetType.WALLPAPER,
                    category = category,
                    title = wp.screenName.ifBlank { "Wallpaper ${wp.id}" },
                    fileName = wp.screenName.ifBlank { wp.id },
                    sourceUrl = wp.url,
                    storagePath = wp.url,
                    stats = FileTranslationStats(totalItems = 1),
                    publicationStatus = if (wp.isEnabled) "PUBLISHED" else "DRAFT",
                    updatedAt = if (wp.updatedAt > 0L) wp.updatedAt else System.currentTimeMillis(),
                    referencedAppIds = wp.mappedAppIds,
                    isSharedAcrossApps = wp.mappedAppIds.size > 1,
                    isVisibleToStudents = wp.isEnabled,
                    isApprovedForApp = wp.isEnabled,
                    originalFolderPath = category.originalFolderPath
                )
            }

        // 8. Card Images
        SampleData.cardImagesState.toList()
            .filter { card ->
                card.id.isNotBlank() &&
                    !isTombstoned(card.id, ctx) &&
                    !isTombstoned("file_card_${card.id}", ctx) &&
                    (normFilter == "ALL" || card.mappedAppIds.isEmpty() ||
                        card.mappedAppIds.any { matchesAppFilter(it, normFilter) })
            }
            .distinctBy { it.id }
            .forEach { card ->
                val rawApp = card.mappedAppIds.firstOrNull()?.takeIf { it.isNotBlank() } ?: "ALL"
                val normApp = if (rawApp.equals("ALL", ignoreCase = true)) "ALL" else TenantAuthManager.normalizeInternalAppId(rawApp)
                val fileId = "file_card_${card.id}"
                val category = FileHierarchyCategory(
                    isCurrentAffairs = false,
                    appId = normApp,
                    appName = if (normApp == "ALL") "All Exam Apps" else (appsById[normApp]?.name ?: normApp.uppercase(Locale.US)),
                    subjectName = "Card Images"
                )
                recordsById[fileId] = ContentFileRecord(
                    fileId = fileId,
                    assetType = ManagedContentAssetType.CARD_IMAGE,
                    category = category,
                    title = card.cardTitle.ifBlank { "${card.cardType} Card" },
                    fileName = card.cardTitle.ifBlank { card.id },
                    sourceUrl = card.imageUrl,
                    storagePath = card.imageUrl,
                    stats = FileTranslationStats(totalItems = 1),
                    publicationStatus = if (card.isEnabled) "PUBLISHED" else "DRAFT",
                    updatedAt = System.currentTimeMillis(),
                    referencedAppIds = card.mappedAppIds,
                    isSharedAcrossApps = card.mappedAppIds.size > 1,
                    isVisibleToStudents = card.isEnabled,
                    isApprovedForApp = card.isEnabled,
                    originalFolderPath = category.originalFolderPath
                )
            }

        // 9. App Icons
        SampleData.appsListState.toList()
            .filter { app ->
                app.iconUrl.isNotBlank() &&
                    !isTombstoned("app_icon_${app.id}", ctx) &&
                    matchesAppFilter(app.id, normFilter)
            }
            .forEach { app ->
                val normApp = TenantAuthManager.normalizeInternalAppId(app.id).ifBlank { app.id }
                val fileId = "file_icon_$normApp"
                val category = FileHierarchyCategory(
                    isCurrentAffairs = false,
                    appId = normApp,
                    appName = app.name,
                    subjectName = "App Icons"
                )
                recordsById[fileId] = ContentFileRecord(
                    fileId = fileId,
                    assetType = ManagedContentAssetType.APP_ICON,
                    category = category,
                    title = "${app.shortName.ifBlank { app.name }} Icon",
                    fileName = "icon_$normApp.png",
                    sourceUrl = app.iconUrl,
                    storagePath = app.iconUrl,
                    stats = FileTranslationStats(totalItems = 1),
                    publicationStatus = if (app.isActive) "PUBLISHED" else "DRAFT",
                    updatedAt = System.currentTimeMillis(),
                    referencedAppIds = listOf(normApp),
                    isVisibleToStudents = app.isActive,
                    isApprovedForApp = true,
                    originalFolderPath = category.originalFolderPath
                )
            }

        return recordsById.values.sortedWith(
            compareBy<ContentFileRecord> { it.category.folderPath.lowercase(Locale.US) }
                .thenByDescending { it.updatedAt }
        )
    }

    fun filterByCategoryTab(
        records: List<ContentFileRecord>,
        categoryTab: ContentFileCategoryTab
    ): List<ContentFileRecord> = when (categoryTab) {
        ContentFileCategoryTab.ALL -> records
        ContentFileCategoryTab.ORIGINAL_FILES -> records
        ContentFileCategoryTab.TRANSLATED_FILES -> records.filter { rec ->
            rec.stats.successfullyTranslated > 0 ||
                rec.translatedDerivatives.any { it.translatedUnits > 0 || it.approvedUnits > 0 }
        }
        ContentFileCategoryTab.APPROVED -> records.filter { rec ->
            rec.stats.approvedMcqs > 0 ||
                rec.translatedDerivatives.any { it.status == "APPROVED" || it.approvedUnits > 0 }
        }
        ContentFileCategoryTab.REJECTED -> records.filter { rec ->
            rec.stats.rejected > 0 ||
                rec.translatedDerivatives.any { it.status == "REJECTED" || it.rejectedUnits > 0 }
        }
        ContentFileCategoryTab.FAILED -> records.filter { rec ->
            rec.stats.failed > 0 ||
                rec.translatedDerivatives.any { it.status == "FAILED" || it.failedUnits > 0 }
        }
    }

    fun computeDeduplicatedAggregateStats(records: List<ContentFileRecord>): FileTranslationStats {
        val unique = records.distinctBy { it.fileId }
        return FileTranslationStats(
            successfullyTranslated = unique.sumOf { it.stats.successfullyTranslated },
            failed = unique.sumOf { it.stats.failed },
            rejected = unique.sumOf { it.stats.rejected },
            pending = unique.sumOf { it.stats.pending },
            approvedMcqs = unique.sumOf { it.stats.approvedMcqs },
            totalItems = unique.sumOf { it.stats.totalItems }
        )
    }

    fun buildDeletionPlan(record: ContentFileRecord): SynchronizedDeletionPlan {
        val safety = SharedContentReferenceManager.evaluateDeletionSafety(record)
        val otherAppsCount = if (safety.mode == SynchronizedDeletionMode.DETACH_SHARED_REFERENCE) {
            safety.remainingReferencingAppIds.size
        } else {
            SampleData.appsListState.count {
                !TenantAuthManager.normalizeInternalAppId(it.id)
                    .equals(TenantAuthManager.normalizeInternalAppId(record.category.appId), ignoreCase = true)
            }
        }
        val translationIds = if (safety.mode == SynchronizedDeletionMode.DETACH_SHARED_REFERENCE) {
            emptyList()
        } else {
            record.translatedDerivatives.map { it.translatedFileId }
        }
        val cacheKeys = if (safety.mode == SynchronizedDeletionMode.DETACH_SHARED_REFERENCE) {
            emptyList()
        } else {
            buildList {
                if (record.sourceUrl.isNotBlank()) add(record.sourceUrl)
                if (record.contentHash.isNotBlank()) add("hash:${record.contentHash}")
            }
        }
        val storagePaths = safety.storagePathsToDelete
        val summary = if (safety.mode == SynchronizedDeletionMode.DETACH_SHARED_REFERENCE) {
            buildString {
                append("This file '${record.title}' is shared across ${safety.remainingReferencingAppIds.size + 1} exam apps. ")
                append("Choose whether to permanently detach it from '${record.category.appName.ifBlank { record.category.appId }}' only ")
                append("(${record.linkedQuestionIds.size} app-scoped MCQ binding(s), preserving ${safety.remainingReferencingAppIds.joinToString(", ")}), ")
                append("or delete it everywhere.")
            }
        } else {
            buildString {
                append("Permanently deletes '${record.title}' (${record.assetType.label}) from Cloudflare R2, Firestore, and local cache")
                if (translationIds.isNotEmpty()) {
                    append(", along with ${translationIds.size} linked translation record(s)")
                }
                if (record.linkedQuestionIds.isNotEmpty()) {
                    append(" and ${record.linkedQuestionIds.size} linked MCQ(s)")
                }
                if (cacheKeys.isNotEmpty()) {
                    append(" and cached URL translation segments")
                }
                append(". This cannot be undone. Unrelated files and $otherAppsCount other exam app(s) stay untouched.")
            }
        }
        return SynchronizedDeletionPlan(
            targetFile = record,
            associatedTranslatedFileIds = translationIds,
            associatedQuestionIds = record.linkedQuestionIds,
            cacheKeysToClear = cacheKeys,
            storagePathsToRemove = storagePaths,
            preservedAppsCount = otherAppsCount,
            summary = summary,
            deletionMode = safety.mode,
            sharedContentId = safety.sharedContentId,
            remainingReferencingAppIds = safety.remainingReferencingAppIds
        )
    }

    suspend fun performSynchronizedDelete(
        context: Context?,
        record: ContentFileRecord,
        syncToCloud: Boolean = true
    ): SynchronizedDeletionResult {
        if (record.assetType == ManagedContentAssetType.JSON_PACKAGE && syncToCloud) {
            val packageId = record.importBatchId.ifBlank { record.fileId.substringAfterLast('_') }
            deleteJsonPackageDirectly(context, packageId, record.category.appId, syncToCloud = true)
                ?.let { return it }
        }

        val decision = SharedContentReferenceManager.evaluateDeletionSafety(record)
        val isDetachOnly = decision.mode == SynchronizedDeletionMode.DETACH_SHARED_REFERENCE

        val tombstones = buildList {
            add(record.fileId)
            if (record.linkedPdfId.isNotBlank()) add(record.linkedPdfId)
            if (record.linkedUrlId.isNotBlank()) add(record.linkedUrlId)
            if (record.linkedArticleId.isNotBlank()) add(record.linkedArticleId)
            addAll(record.linkedQuestionIds)
            if (!isDetachOnly) {
                if (record.importBatchId.isNotBlank()) add(record.importBatchId)
                record.translatedDerivatives.forEach { add(it.translatedFileId) }
            }
        }
        addTombstones(tombstones, context)

        var removedQuestions = 0
        var clearedCacheEntries = 0
        var cloudOk = true

        if (!isDetachOnly && (record.sourceUrl.isNotBlank() || record.contentHash.isNotBlank())) {
            clearedCacheEntries += UrlArticleContentEngine.clearCachedArticleAndTranslations(
                context = context,
                rawUrl = record.sourceUrl,
                contentHash = record.contentHash
            )
        }

        when (record.assetType) {
            ManagedContentAssetType.SYLLABUS_URL -> {
                val urlId = record.linkedUrlId.ifBlank { record.fileId.removePrefix("file_url_") }
                SampleData.deleteWebUrlContent(urlId)
            }
            ManagedContentAssetType.CA_EXTERNAL_URL -> {
                val urlId = record.linkedUrlId.ifBlank { record.fileId.removePrefix("file_ca_url_") }
                UniversalCurrentAffairsManager.removeCurrentAffairsWebsiteUrl(urlId, context)
            }
            ManagedContentAssetType.CA_ARTICLE -> {
                val artId = record.linkedArticleId.ifBlank { record.fileId.removePrefix("file_ca_") }
                if (syncToCloud) {
                    val res = runCatching {
                        withContext(Dispatchers.IO) {
                            FirebaseSyncManager.deleteCurrentAffairsArticleFromFirestoreAndAwait(
                                id = artId,
                                appId = record.category.appId
                            )
                        }
                    }.getOrElse { Result.failure(it) }
                    cloudOk = res.isSuccess
                }
                SampleData.deleteCurrentAffairLocalOnly(artId)
            }
            ManagedContentAssetType.CA_MCQ_COMPILATION -> {
                val edId = record.fileId.removePrefix("file_ca_mcq_")
                SampleData.monthlyCurrentAffairsState.removeAll { it.id == edId }
                if (syncToCloud) {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            FirebaseSyncManager.deleteMonthlyCurrentAffairsFromFirestoreAndAwait(
                                id = edId,
                                appId = record.category.appId
                            )
                        }
                    }
                }
            }
            ManagedContentAssetType.PDF_DOCUMENT -> {
                val pdfId = record.linkedPdfId.ifBlank { record.fileId.removePrefix("file_pdf_") }
                SampleData.deletePdfDocument(pdfId)
            }
            ManagedContentAssetType.CA_PDF_DOCUMENT -> {
                val pdfId = record.linkedPdfId.ifBlank { record.fileId.removePrefix("file_ca_pdf_") }
                UniversalCurrentAffairsManager.removeCurrentAffairsPdfDocument(pdfId)
            }
            ManagedContentAssetType.JSON_PACKAGE -> {
                val targetApp = record.category.appId
                record.linkedQuestionIds.distinct().forEach { qId ->
                    SampleData.deleteQuestion(qId, targetApp)
                    removedQuestions++
                }
            }
            ManagedContentAssetType.POSTER -> {
                val id = record.fileId.removePrefix("file_poster_")
                SampleData.postersState.removeAll { it.id == id }
                addTombstones(listOf(id, record.fileId), context)
            }
            ManagedContentAssetType.WALLPAPER -> {
                val id = record.fileId.removePrefix("file_wallpaper_")
                SampleData.appWallpapersState.removeAll { it.id == id }
                addTombstones(listOf(id, record.fileId), context)
            }
            ManagedContentAssetType.CARD_IMAGE -> {
                val id = record.fileId.removePrefix("file_card_")
                SampleData.cardImagesState.removeAll { it.id == id }
                addTombstones(listOf(id, record.fileId), context)
            }
            ManagedContentAssetType.APP_ICON -> {
                val id = record.fileId.removePrefix("file_icon_")
                addTombstones(listOf("app_icon_$id", record.fileId), context)
            }
            ManagedContentAssetType.MEDIA_ASSET -> {
                addTombstones(listOf(record.fileId), context)
            }
        }

        SharedContentReferenceManager.finalizeDeletionInRegistry(context, record, decision)

        if (record.category.appId.isNotBlank() && !record.category.appId.equals("ALL", ignoreCase = true)) {
            runCatching { SampleData.syncCategoryCountsForApp(record.category.appId) }
        }
        registryRevision.intValue += 1

        val removedTranslations = if (isDetachOnly) 0 else record.translatedDerivatives.size
        val summary = if (isDetachOnly) {
            "Detached shared reference '${record.title}' for ${record.category.appId} ($removedQuestions app-scoped MCQ(s) removed). Preserved original & translated files for ${decision.remainingReferencingAppIds.size} other app(s)."
        } else {
            "Synchronized deletion completed for '${record.title}': removed $removedTranslations translation file(s), $removedQuestions batch MCQ(s), and $clearedCacheEntries cached segment(s)."
        }
        return SynchronizedDeletionResult(
            deletedFileId = record.fileId,
            removedTranslationCount = removedTranslations,
            removedQuestionCount = removedQuestions,
            clearedCacheEntries = clearedCacheEntries,
            syncToCloudSucceeded = cloudOk,
            summaryMessage = summary,
            deletionMode = decision.mode,
            detachedReferenceOnly = isDetachOnly,
            remainingReferencingAppsCount = decision.remainingReferencingAppIds.size,
            deletedUnderlyingStorageFiles = !isDetachOnly
        )
    }

    suspend fun deleteJsonPackageFromContentUpload(
        context: Context?,
        packageId: String,
        appId: String,
        syncToCloud: Boolean = true
    ): SynchronizedDeletionResult? {
        return deleteJsonPackageDirectly(context, packageId, appId, syncToCloud = syncToCloud)
    }

    suspend fun deleteJsonPackageDirectly(
        context: Context?,
        packageId: String,
        appId: String,
        syncToCloud: Boolean = true
    ): SynchronizedDeletionResult? {
        val normApp = TenantAuthManager.normalizeInternalAppId(appId)
        val cleanPackageId = packageId.trim()
        if (cleanPackageId.isBlank()) return null
        require(normApp.isNotBlank() && !normApp.equals("ALL", ignoreCase = true)) {
            "A specific Exam App is required to delete a JSON package."
        }

        val localRecord = buildCategoryFileIndex(normApp).firstOrNull {
            it.assetType == ManagedContentAssetType.JSON_PACKAGE && it.importBatchId == cleanPackageId
        }
        val db = FirebaseSyncManager.firestore
        val rootRef = db.collection("json_upload_packages").document(cleanPackageId)
        val appRef = db.collection("apps").document(normApp)
            .collection("json_upload_packages").document(cleanPackageId)

        val data = if (syncToCloud) {
            val (rootSnap, appSnap) = coroutineScope {
                val rootRequest = async { rootRef.get().await() }
                val appRequest = async { appRef.get().await() }
                rootRequest.await() to appRequest.await()
            }
            if (!rootSnap.exists() && !appSnap.exists() && localRecord == null) return null
            (if (appSnap.exists()) appSnap else rootSnap).data ?: emptyMap()
        } else {
            if (localRecord == null) return null
            emptyMap()
        }

        val storedAppId = data.stringValue("appId").ifBlank { localRecord?.category?.appId ?: normApp }
        if (storedAppId != normApp) {
            throw SecurityException("The JSON package '$cleanPackageId' belongs to app '$storedAppId', not '$normApp'.")
        }

        val storagePath = data.stringValue("storagePath").ifBlank { localRecord?.storagePath.orEmpty() }
        val contentHash = data.stringValue("contentHash").ifBlank { localRecord?.contentHash.orEmpty() }
        val sharedContentId = data.stringValue("sharedContentId").ifBlank { localRecord?.sharedContentId.orEmpty() }
        val fileName = data.stringValue("fileName").ifBlank { localRecord?.fileName.orEmpty() }
        val fileSizeBytes = data.longValue("fileSizeBytes").takeIf { it > 0L } ?: localRecord?.sizeBytes ?: 0L
        val subjectId = data.stringValue("subjectId").ifBlank { localRecord?.category?.subjectId.orEmpty() }
        val unitId = data.stringValue("unitId").ifBlank { localRecord?.category?.unitId.orEmpty() }
        val topicId = data.stringValue("topicId").ifBlank { localRecord?.category?.topicId.orEmpty() }

        val category = FileHierarchyCategory(
            isCurrentAffairs = false,
            appId = normApp,
            appName = data.stringValue("appName").ifBlank { localRecord?.category?.appName.orEmpty() },
            subjectId = subjectId,
            subjectName = data.stringValue("subjectName").ifBlank { localRecord?.category?.subjectName.orEmpty() },
            unitId = unitId,
            unitName = data.stringValue("unitName").ifBlank { localRecord?.category?.unitName.orEmpty() },
            topicId = topicId,
            topicName = data.stringValue("topicName").ifBlank { localRecord?.category?.topicName.orEmpty() }
        )

        val record = ContentFileRecord(
            fileId = "file_json_${normApp}_$cleanPackageId",
            assetType = ManagedContentAssetType.JSON_PACKAGE,
            category = category,
            title = fileName.ifBlank { cleanPackageId },
            fileName = fileName.ifBlank { cleanPackageId },
            storagePath = storagePath,
            contentHash = contentHash,
            sizeBytes = fileSizeBytes,
            importBatchId = cleanPackageId,
            linkedQuestionIds = (data["linkedQuestionIds"] as? List<*>)
                ?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
                ?: localRecord?.linkedQuestionIds.orEmpty(),
            sharedContentId = sharedContentId,
            referencedAppIds = (data["referencedAppIds"] as? List<*>)
                ?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
                ?: localRecord?.referencedAppIds.orEmpty(),
            translatedDerivatives = localRecord?.translatedDerivatives.orEmpty(),
            updatedAt = data.longValue("updatedAt").takeIf { it > 0L } ?: localRecord?.updatedAt ?: 0L
        )

        var decision = SharedContentReferenceManager.evaluateDeletionSafety(record)
        if (syncToCloud && storagePath.isNotBlank()) {
            val sharedPackageDocs = db.collection("json_upload_packages")
                .whereEqualTo("storagePath", storagePath)
                .get()
                .await()
            val remotelyReferencedApps = sharedPackageDocs.documents
                .map { it.getString("appId").orEmpty().ifBlank { "unknown app" } }
                .filterNot { it.equals(normApp, ignoreCase = true) }
                .distinct()
            if (remotelyReferencedApps.isNotEmpty()) {
                decision = decision.copy(
                    mode = SynchronizedDeletionMode.DETACH_SHARED_REFERENCE,
                    sharedContentId = decision.sharedContentId.ifBlank { sharedContentId },
                    remainingReferencingAppIds = (decision.remainingReferencingAppIds + remotelyReferencedApps).distinct(),
                    storagePathsToDelete = emptyList()
                )
            }
        }
        val isDetachOnly = decision.mode == SynchronizedDeletionMode.DETACH_SHARED_REFERENCE

        var questionIds = record.linkedQuestionIds.mapNotNull { it.toString().takeIf(String::isNotBlank) }.toSet()
        questionIds = questionIds + SampleData.questionsState
            .filter { TenantAuthManager.normalizeInternalAppId(it.appId) == normApp && it.importBatchId == cleanPackageId }
            .map { it.id }
        if (syncToCloud) {
            val questionCollection = db.collection("apps").document(normApp).collection("questions")
            val batchQuery = questionCollection.whereEqualTo("importBatchId", cleanPackageId).get().await()
            questionIds = questionIds + batchQuery.documents
                .filter { it.getString("appId") == normApp }
                .map { it.id }
        }
        require(questionIds.none { it.contains("/") || it == "." || it == ".." }) {
            "The package contains an invalid question document reference."
        }

        if (syncToCloud && !isDetachOnly) {
            val storagePaths = (decision.storagePathsToDelete + storagePath +
                record.translatedDerivatives.map { it.storageRefOrCacheKey })
                .filter { it.isNotBlank() }
                .distinct()
            for (path in storagePaths) {
                require(path.startsWith("json_packages/") &&
                    !path.startsWith("/") && !path.contains("\\") &&
                    path.split("/").none { it == "." || it == ".." || it.isBlank() }) {
                    "Refusing to delete JSON storage object outside the package namespace."
                }
                deleteJsonObjectFromR2(path, normApp)
            }
        }

        if (syncToCloud) {
            questionIds.toList().chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { questionId -> batch.delete(db.collection("apps").document(normApp)
                    .collection("questions").document(questionId)) }
                batch.commit().await()
            }
        }

        val removedQuestions = questionIds.size
        SampleData.questionsState.removeAll { question ->
            TenantAuthManager.normalizeInternalAppId(question.appId) == normApp &&
                (question.id in questionIds || question.importBatchId == cleanPackageId)
        }
        SampleData.invalidateQuestionIndex()
        if (questionIds.isNotEmpty() || cleanPackageId.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val dbContext = SampleData.getAppContext() ?: context
                    ?: throw IllegalStateException("The local question database is unavailable.")
                val dao = com.example.db.AppDatabase.getDatabase(dbContext)
                    .questionDao()
                val rawCatApp = record.category.appId.trim().ifBlank { normApp }
                questionIds.toList().chunked(400).forEach { chunk ->
                    dao.deleteQuestionsByIds(chunk, normApp, altAppId = rawCatApp)
                }
                if (cleanPackageId.isNotBlank() || record.fileName.isNotBlank()) {
                    dao.deleteQuestionsByBatchOrSource(
                        appId = normApp,
                        batchId = cleanPackageId,
                        sourceName = record.fileName,
                        altAppId = rawCatApp
                    )
                }
            }
        }

        if (syncToCloud) {
            val deleteRoot = !isDetachOnly || data.stringValue("appId").ifBlank { normApp } == normApp
            val metadataBatch = db.batch()
            if (deleteRoot) metadataBatch.delete(rootRef)
            metadataBatch.delete(appRef)
            metadataBatch.commit().await()
        }

        val staleIds = buildList {
            add(record.fileId)
            add(cleanPackageId)
            if (record.fileName.isNotBlank()) add(record.fileName)
            addAll(questionIds)
        }.distinct()
        addTombstones(staleIds, context)
        TranslationJobQueueManager.purgeStaleItemIds(staleIds)
        TranslationHistoryManager.purgeStaleContentIds(staleIds)
        SharedContentReferenceManager.finalizeDeletionInRegistry(
            context,
            record,
            decision,
            deleteStorageObjects = false
        )

        if (normApp.isNotBlank() && !normApp.equals("ALL", ignoreCase = true)) {
            runCatching { SampleData.syncCategoryCountsForApp(normApp) }
        }
        registryRevision.intValue += 1

        val removedTranslations = if (isDetachOnly) 0 else record.translatedDerivatives.size
        val cloudOk = true
        val summary = if (isDetachOnly) {
            "Detached shared reference '${record.title}' for $normApp ($removedQuestions app-scoped MCQ(s) removed). Preserved original & translated files for ${decision.remainingReferencingAppIds.size} other app(s)."
        } else {
            "Synchronized deletion completed for '${record.title}': removed $removedTranslations translation file(s), $removedQuestions batch MCQ(s). Cloud cleanup succeeded=$cloudOk."
        }

        return SynchronizedDeletionResult(
            deletedFileId = record.fileId,
            removedTranslationCount = removedTranslations,
            removedQuestionCount = removedQuestions,
            clearedCacheEntries = 0,
            syncToCloudSucceeded = cloudOk,
            summaryMessage = summary,
            deletionMode = decision.mode,
            detachedReferenceOnly = isDetachOnly,
            remainingReferencingAppsCount = decision.remainingReferencingAppIds.size,
            deletedUnderlyingStorageFiles = !isDetachOnly
        )
    }

    private suspend fun deleteJsonObjectFromR2(path: String, appId: String) {
        val deleted = CloudflareR2Client.deleteObject(
            CloudflareR2Client.BUCKET_CONTENT,
            path,
            appId = appId
        )
        if (!deleted) {
            throw IllegalStateException("Cloudflare R2 deletion was not confirmed for '$path'.")
        }
    }

    fun updateFileMetadata(
        context: Context?,
        record: ContentFileRecord,
        updatedTitle: String,
        isPublished: Boolean
    ): Boolean {
        val cleanTitle = updatedTitle.trim()
        if (cleanTitle.isBlank()) return false
        when (record.assetType) {
            ManagedContentAssetType.SYLLABUS_URL -> {
                val urlDoc = SampleData.webUrlContentsState.find { it.id == record.linkedUrlId } ?: return false
                val updated = urlDoc.copy(
                    title = cleanTitle,
                    isPublished = isPublished,
                    publicationStatus = if (isPublished) "PUBLISHED" else "DRAFT",
                    updatedAt = System.currentTimeMillis()
                )
                SampleData.updateWebUrlContentInPlace(updated, syncToCloud = true)
            }
            ManagedContentAssetType.CA_EXTERNAL_URL -> {
                val urlDoc = UniversalCurrentAffairsManager.currentAffairsWebUrlsState.find { it.id == record.linkedUrlId }
                    ?: return false
                val updated = urlDoc.copy(
                    title = cleanTitle,
                    isPublished = isPublished,
                    publicationStatus = if (isPublished) "PUBLISHED" else "DRAFT",
                    updatedAt = System.currentTimeMillis()
                )
                UniversalCurrentAffairsManager.upsertCurrentAffairsWebsiteUrl(
                    context = context,
                    updated = updated,
                    syncToCloud = true
                )
            }
            ManagedContentAssetType.CA_ARTICLE -> {
                val ca = SampleData.currentAffairsState.find { it.id == record.linkedArticleId } ?: return false
                val updated = ca.copy(
                    title = cleanTitle,
                    status = if (isPublished) "PUBLISHED" else "DRAFT",
                    updatedAt = System.currentTimeMillis()
                )
                SampleData.upsertCurrentAffairLocalOnly(updated)
            }
            ManagedContentAssetType.CA_MCQ_COMPILATION -> {
                val edId = record.fileId.removePrefix("file_ca_mcq_")
                val idx = SampleData.monthlyCurrentAffairsState.indexOfFirst { it.id == edId }
                if (idx == -1) return false
                val current = SampleData.monthlyCurrentAffairsState[idx]
                SampleData.monthlyCurrentAffairsState[idx] = current.copy(
                    title = cleanTitle,
                    isActive = isPublished,
                    updatedAt = System.currentTimeMillis()
                )
            }
            ManagedContentAssetType.PDF_DOCUMENT -> {
                val idx = SampleData.pdfDocumentsState.indexOfFirst { it.id == record.linkedPdfId }
                if (idx == -1) return false
                val current = SampleData.pdfDocumentsState[idx]
                SampleData.pdfDocumentsState[idx] = current.copy(
                    title = cleanTitle,
                    isPublished = isPublished,
                    publicationStatus = if (isPublished) "PUBLISHED" else "DRAFT",
                    updatedAt = System.currentTimeMillis()
                )
            }
            else -> return false
        }
        registryRevision.intValue += 1
        SharedContentReferenceManager.recordAuditLog(
            context = context,
            actionType = "METADATA_UPDATED",
            appId = record.category.appId,
            details = "Updated metadata for '${record.title}' -> title='$cleanTitle', published=$isPublished",
            fileId = record.fileId,
            sharedContentId = record.sharedContentId,
            contentHash = record.contentHash,
            folderPath = record.category.folderPath
        )
        return true
    }

    private fun buildDeterministicJsonFileId(normAppId: String, groupKey: String): String {
        val slug = groupKey.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)
        return "file_json_${normAppId}_$slug"
    }

    private fun matchesAppFilter(itemAppId: String, normFilter: String): Boolean {
        if (normFilter == "ALL") return true
        val normItem = TenantAuthManager.normalizeInternalAppId(itemAppId).ifBlank { itemAppId }
        return normItem.equals("ALL", ignoreCase = true) || normItem.equals(normFilter, ignoreCase = true)
    }

    private fun computeUrlTranslationStats(
        parentFileId: String,
        urlDoc: WebUrlContentModel,
        secondaryCode: String,
        secondaryLabel: String,
        translatedFolderPath: String
    ): Pair<FileTranslationStats, TranslatedDerivativeRecord> {
        val status = urlDoc.resolvedTranslationStatus(secondaryCode)
        val hasText = urlDoc.hasLocalizedText(secondaryCode)
        val approved = if (urlDoc.isTranslationApproved(secondaryCode)) 1 else 0
        val translated = if (hasText && status != TranslationWorkflowStatus.FAILED && status != TranslationWorkflowStatus.REJECTED) 1 else 0
        val failed = if (status == TranslationWorkflowStatus.FAILED) 1 else 0
        val rejected = if (status == TranslationWorkflowStatus.REJECTED) 1 else 0
        val pending = if (approved == 0 && failed == 0 && rejected == 0) 1 else 0

        val derivative = TranslatedDerivativeRecord(
            translatedFileId = "${parentFileId}_$secondaryCode",
            parentOriginalFileId = parentFileId,
            languageCode = secondaryCode,
            languageLabel = secondaryLabel,
            status = status.code,
            totalUnits = 1,
            translatedUnits = translated,
            approvedUnits = approved,
            failedUnits = failed,
            rejectedUnits = rejected,
            pendingUnits = pending,
            storageRefOrCacheKey = urlDoc.sourceContentHash.ifBlank { urlDoc.normalizedUrl },
            folderPath = translatedFolderPath,
            sourceContentHash = urlDoc.sourceContentHash,
            updatedAt = urlDoc.updatedAt
        )
        return FileTranslationStats(
            successfullyTranslated = translated,
            failed = failed,
            rejected = rejected,
            pending = pending,
            approvedMcqs = 0,
            totalItems = 1
        ) to derivative
    }

    private fun computeCurrentAffairStats(
        parentFileId: String,
        article: CurrentAffair,
        secondaryCode: String,
        secondaryLabel: String,
        translatedFolderPath: String
    ): Pair<FileTranslationStats, TranslatedDerivativeRecord> {
        val status = article.resolvedTranslationStatus(secondaryCode)
        val hasText = article.hasLocalizedText(secondaryCode)
        val approved = if (article.isTranslationApproved(secondaryCode)) 1 else 0
        val translated = if (hasText && status != TranslationWorkflowStatus.FAILED && status != TranslationWorkflowStatus.REJECTED) 1 else 0
        val failed = if (status == TranslationWorkflowStatus.FAILED) 1 else 0
        val rejected = if (status == TranslationWorkflowStatus.REJECTED) 1 else 0
        val pending = if (approved == 0 && failed == 0 && rejected == 0) 1 else 0

        val derivative = TranslatedDerivativeRecord(
            translatedFileId = "${parentFileId}_$secondaryCode",
            parentOriginalFileId = parentFileId,
            languageCode = secondaryCode,
            languageLabel = secondaryLabel,
            status = status.code,
            totalUnits = 1,
            translatedUnits = translated,
            approvedUnits = approved,
            failedUnits = failed,
            rejectedUnits = rejected,
            pendingUnits = pending,
            storageRefOrCacheKey = (article.sourceContentHash as String?).orEmpty(),
            folderPath = translatedFolderPath,
            sourceContentHash = (article.sourceContentHash as String?).orEmpty(),
            updatedAt = article.updatedAt
        )
        return FileTranslationStats(
            successfullyTranslated = translated,
            failed = failed,
            rejected = rejected,
            pending = pending,
            approvedMcqs = 0,
            totalItems = 1
        ) to derivative
    }

    private fun extractYearFallback(date: String): String {
        val match = Regex("(20\\d{2})").find(date)?.groupValues?.getOrNull(1)
        return match ?: java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()
    }

    private fun extractMonthFallback(date: String): String {
        val monthNames = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
        monthNames.firstOrNull { date.contains(it, ignoreCase = true) || date.contains(it.take(3), ignoreCase = true) }
            ?.let { return it }
        return monthNames[java.util.Calendar.getInstance().get(java.util.Calendar.MONTH)]
    }

    private fun extractYearFromEpoch(epochMs: Long): String {
        val cal = java.util.Calendar.getInstance().apply {
            if (epochMs > 0L) timeInMillis = epochMs
        }
        return cal.get(java.util.Calendar.YEAR).toString()
    }

    private fun extractMonthFromEpoch(epochMs: Long): String {
        val monthNames = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
        val cal = java.util.Calendar.getInstance().apply {
            if (epochMs > 0L) timeInMillis = epochMs
        }
        return monthNames[cal.get(java.util.Calendar.MONTH).coerceIn(0, 11)]
    }

    private fun Map<*, *>.stringValue(key: String): String =
        this[key]?.toString().orEmpty()

    private fun Map<*, *>.longValue(key: String): Long =
        (this[key] as? Number)?.toLong() ?: 0L
}

