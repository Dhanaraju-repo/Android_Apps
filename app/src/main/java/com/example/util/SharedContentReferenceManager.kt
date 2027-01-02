package com.example.util

import android.content.Context
import com.example.data.SampleData
import com.example.model.ContentAuditLogEntry
import com.example.model.ContentDuplicateDetectionResult
import com.example.model.ContentFileRecord
import com.example.model.ContentLevel
import com.example.model.ContentSubscriptionAccess
import com.example.model.FileHierarchyCategory
import com.example.model.LocalizedQuestionContent
import com.example.model.ManagedContentAssetType
import com.example.model.Question
import com.example.model.SharedContentAppBinding
import com.example.model.SharedContentAsset
import com.example.model.StoredTranslatedArtifact
import com.example.model.SupportedLanguageCatalog
import com.example.model.SynchronizedDeletionMode
import com.example.model.TranslationWorkflowStatus
import com.google.firebase.firestore.SetOptions
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages:
 * - Deterministic SHA-256 content hashing (independent of filenames)
 * - Verified Syllabus/Topic cross-app matching
 * - Shared Content References across multiple Exam Apps (zero duplicate storage or translations)
 * - Structured Translated File Artifact storage in Exam App / Subject / Unit / Topic folders
 * - Duplicate translation prevention & reusable translation lookup
 * - Independent App-Wise Visibility, Approval & Subscription Access controls
 * - Immutable Content Audit Log persistence
 */
object SharedContentReferenceManager {
    private const val PREFS_NAME = "shared_content_registry_v1"
    private const val KEY_SHARED_ASSETS = "shared_assets_json"
    private const val KEY_TRANSLATED_ARTIFACTS = "translated_artifacts_json"
    private const val KEY_AUDIT_LOGS = "content_audit_logs_json"
    private const val KEY_BATCH_HASHES = "batch_hashes_json"
    private const val MAX_AUDIT_LOGS = 500

    private val gson = Gson()
    private val sharedAssetsMap = ConcurrentHashMap<String, SharedContentAsset>()
    private val translatedArtifactsMap = ConcurrentHashMap<String, StoredTranslatedArtifact>()
    private val batchHashMap = ConcurrentHashMap<String, String>()
    private val activeTranslationLocks = ConcurrentHashMap<String, Long>()

    private val _sharedAssetsState = MutableStateFlow<List<SharedContentAsset>>(emptyList())
    val sharedAssetsState: StateFlow<List<SharedContentAsset>> = _sharedAssetsState.asStateFlow()

    private val _translatedArtifactsState = MutableStateFlow<List<StoredTranslatedArtifact>>(emptyList())
    val translatedArtifactsState: StateFlow<List<StoredTranslatedArtifact>> = _translatedArtifactsState.asStateFlow()

    private val _auditLogsState = MutableStateFlow<List<ContentAuditLogEntry>>(emptyList())
    val auditLogsState: StateFlow<List<ContentAuditLogEntry>> = _auditLogsState.asStateFlow()

    @Volatile
    private var initialized = false

    fun initialize(context: Context?) {
        if (initialized || context == null) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getString(KEY_SHARED_ASSETS, null)?.let { raw ->
                runCatching {
                    val type = object : TypeToken<List<SharedContentAsset>>() {}.type
                    val parsed: List<SharedContentAsset>? = gson.fromJson(raw, type)
                    parsed?.forEach { asset -> sharedAssetsMap[asset.sharedContentId] = asset }
                }
            }
            prefs.getString(KEY_TRANSLATED_ARTIFACTS, null)?.let { raw ->
                runCatching {
                    val type = object : TypeToken<List<StoredTranslatedArtifact>>() {}.type
                    val parsed: List<StoredTranslatedArtifact>? = gson.fromJson(raw, type)
                    parsed?.forEach { art -> translatedArtifactsMap[art.translatedFileId] = art }
                }
            }
            prefs.getString(KEY_BATCH_HASHES, null)?.let { raw ->
                runCatching {
                    val type = object : TypeToken<Map<String, String>>() {}.type
                    val parsed: Map<String, String>? = gson.fromJson(raw, type)
                    parsed?.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) batchHashMap[k] = v }
                }
            }
            prefs.getString(KEY_AUDIT_LOGS, null)?.let { raw ->
                runCatching {
                    val type = object : TypeToken<List<ContentAuditLogEntry>>() {}.type
                    val parsed: List<ContentAuditLogEntry>? = gson.fromJson(raw, type)
                    if (parsed != null) _auditLogsState.value = parsed
                }
            }
            publishFlows()
            initialized = true
        }
    }

    fun resetForTesting(context: Context? = null) {
        sharedAssetsMap.clear()
        translatedArtifactsMap.clear()
        batchHashMap.clear()
        activeTranslationLocks.clear()
        _auditLogsState.value = emptyList()
        publishFlows()
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
        initialized = false
    }

    private fun publishFlows() {
        _sharedAssetsState.value = sharedAssetsMap.values.sortedByDescending { it.updatedAt }
        _translatedArtifactsState.value = translatedArtifactsMap.values.sortedByDescending { it.updatedAt }
    }

    private fun persist(context: Context?) {
        val ctx = context?.applicationContext ?: SampleData.getAppContext()?.applicationContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_SHARED_ASSETS, gson.toJson(sharedAssetsMap.values.toList()))
            .putString(KEY_TRANSLATED_ARTIFACTS, gson.toJson(translatedArtifactsMap.values.toList()))
            .putString(KEY_BATCH_HASHES, gson.toJson(batchHashMap.toMap()))
            .putString(KEY_AUDIT_LOGS, gson.toJson(_auditLogsState.value.take(MAX_AUDIT_LOGS)))
            .apply()
    }

    fun recordAuditLog(
        context: Context?,
        actionType: String,
        appId: String,
        details: String,
        fileId: String = "",
        sharedContentId: String = "",
        contentHash: String = "",
        folderPath: String = "",
        actorName: String = "Admin"
    ): ContentAuditLogEntry {
        initialize(context)
        val entry = ContentAuditLogEntry(
            id = "audit_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
            timestamp = System.currentTimeMillis(),
            actionType = actionType,
            appId = appId,
            fileId = fileId,
            sharedContentId = sharedContentId,
            contentHash = contentHash,
            folderPath = folderPath,
            actorName = actorName,
            details = details
        )
        _auditLogsState.value = (listOf(entry) + _auditLogsState.value).take(MAX_AUDIT_LOGS)
        persist(context)

        val isRobo = android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        if (!isRobo && appId.isNotBlank() && !appId.equals("ALL", ignoreCase = true)) {
            runCatching {
                val normApp = TenantAuthManager.normalizeInternalAppId(appId)
                val payload = hashMapOf<String, Any>(
                    "id" to entry.id,
                    "timestamp" to entry.timestamp,
                    "actionType" to entry.actionType,
                    "appId" to normApp,
                    "fileId" to entry.fileId,
                    "sharedContentId" to entry.sharedContentId,
                    "contentHash" to entry.contentHash,
                    "folderPath" to entry.folderPath,
                    "actorName" to entry.actorName,
                    "details" to entry.details
                )
                FirebaseSyncManager.firestore
                    .collection("apps").document(normApp)
                    .collection("content_audit_logs").document(entry.id)
                    .set(payload, SetOptions.merge())
            }
        }
        return entry
    }

    // =========================================================================
    // CANONICAL HASHING & VERIFIED TOPIC / SYLLABUS MATCHING
    // =========================================================================

    private fun normalizeTextToken(raw: String): String =
        raw.trim().lowercase(Locale.US)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun computeCanonicalMcqPackageHash(questions: List<Question>): String {
        if (questions.isEmpty()) return ""
        val canonicalItems = questions.map { q ->
            val enText = q.languages["en"]?.question?.takeIf { it.isNotBlank() } ?: q.questionText
            val enOptions = q.languages["en"]?.options?.takeIf { it.isNotEmpty() } ?: q.options
            val enExplanation = q.languages["en"]?.explanation?.takeIf { it.isNotBlank() } ?: q.explanation.orEmpty()
            val qHash = SyllabusJsonParser.calculateQuestionHash(enText, enOptions)
            val ans = q.correctOption.trim().uppercase(Locale.US)
            val expNorm = normalizeTextToken(enExplanation)
            "$qHash|$ans|$expNorm"
        }.sorted()
        return SyllabusJsonParser.calculateHash(canonicalItems.joinToString("\n"))
    }

    fun normalizeSyllabusTopicSignature(
        subjectName: String,
        unitName: String = "",
        topicName: String = "",
        contentLevel: String = "TOPIC"
    ): String {
        val level = contentLevel.trim().uppercase(Locale.US).ifBlank { "TOPIC" }
        val s = normalizeTextToken(subjectName)
        val u = if (level == "SUBJECT") "" else normalizeTextToken(unitName)
        val t = if (level == "TOPIC") normalizeTextToken(topicName) else ""
        return when (level) {
            "SUBJECT" -> "SUBJECT|$s"
            "UNIT" -> "UNIT|$s|$u"
            else -> "TOPIC|$s|$u|$t"
        }
    }

    fun verifyTopicAndSyllabusMatch(
        signatureA: String,
        signatureB: String
    ): Boolean {
        val cleanA = signatureA.trim()
        val cleanB = signatureB.trim()
        if (cleanA.isBlank() || cleanB.isBlank()) return false
        val partsA = cleanA.split("|")
        val partsB = cleanB.split("|")
        if (partsA.firstOrNull() != partsB.firstOrNull()) return false
        return cleanA == cleanB && partsA.drop(1).any { it.isNotBlank() }
    }

    fun resolveBatchHash(batchId: String?, questions: List<Question>): String {
        val cleanBatch = batchId?.trim().orEmpty()
        if (cleanBatch.isNotBlank()) {
            batchHashMap[cleanBatch]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val computed = computeCanonicalMcqPackageHash(questions)
        if (cleanBatch.isNotBlank() && computed.isNotBlank()) {
            batchHashMap[cleanBatch] = computed
        }
        return computed
    }

    fun getSharedAssetById(sharedContentId: String): SharedContentAsset? =
        sharedAssetsMap[sharedContentId.trim()]

    fun findSharedAssetForBatchOrHash(
        batchId: String = "",
        contentHash: String = ""
    ): SharedContentAsset? {
        val cleanHash = contentHash.trim()
        if (cleanHash.isNotBlank()) {
            sharedAssetsMap.values.firstOrNull { it.canonicalContentHash == cleanHash }?.let { return it }
        }
        val cleanBatch = batchId.trim()
        if (cleanBatch.isNotBlank()) {
            sharedAssetsMap.values.firstOrNull { asset ->
                asset.appBindings.any { it.importBatchId == cleanBatch }
            }?.let { return it }
        }
        return null
    }

    fun getAppBinding(
        sharedContentId: String,
        appId: String
    ): SharedContentAppBinding? {
        val asset = sharedAssetsMap[sharedContentId] ?: return null
        val normApp = TenantAuthManager.normalizeInternalAppId(appId)
        return asset.appBindings.firstOrNull {
            TenantAuthManager.normalizeInternalAppId(it.appId).equals(normApp, ignoreCase = true)
        }
    }

    // =========================================================================
    // AUTOMATIC DUPLICATE DETECTION (HASH + VERIFIED SYLLABUS/TOPIC)
    // =========================================================================

    fun detectDuplicateOrSharedMatch(
        contentHash: String,
        fileName: String,
        target: UploadDestinationTarget,
        existingRecords: List<ContentFileRecord>
    ): ContentDuplicateDetectionResult {
        val cleanHash = contentHash.trim()
        val targetNormApp = TenantAuthManager.normalizeInternalAppId(target.appId)
        val targetSig = normalizeSyllabusTopicSignature(
            subjectName = target.subjectName.ifBlank { target.subjectId },
            unitName = target.unitName.ifBlank { target.effectiveUnitId },
            topicName = target.topicName.ifBlank { target.effectiveTopicId },
            contentLevel = target.level.value
        )

        val filenameOnlyDifferentHash = fileName.isNotBlank() && existingRecords.any { rec ->
            rec.fileName.equals(fileName.trim(), ignoreCase = true) &&
                rec.contentHash.isNotBlank() &&
                cleanHash.isNotBlank() &&
                rec.contentHash != cleanHash
        }

        if (cleanHash.isBlank()) {
            return ContentDuplicateDetectionResult(
                contentHash = "",
                canonicalTopicSignature = targetSig,
                filenameOnlyMatchIgnored = filenameOnlyDifferentHash
            )
        }

        val sameAppDup = existingRecords.firstOrNull { rec ->
            rec.assetType == ManagedContentAssetType.JSON_PACKAGE &&
                TenantAuthManager.normalizeInternalAppId(rec.category.appId).equals(targetNormApp, ignoreCase = true) &&
                rec.contentHash == cleanHash &&
                rec.category.subjectId == target.subjectId &&
                rec.category.unitId == target.effectiveUnitId &&
                rec.category.topicId == target.effectiveTopicId
        }

        val existingAsset = sharedAssetsMap.values.firstOrNull { asset ->
            asset.canonicalContentHash == cleanHash &&
                verifyTopicAndSyllabusMatch(asset.canonicalSyllabusTopicKey, targetSig)
        }

        val crossAppRecord = existingRecords.firstOrNull { rec ->
            if (rec.assetType != ManagedContentAssetType.JSON_PACKAGE) return@firstOrNull false
            val recApp = TenantAuthManager.normalizeInternalAppId(rec.category.appId)
            if (recApp.equals(targetNormApp, ignoreCase = true)) return@firstOrNull false
            val recHash = rec.contentHash
            if (recHash != cleanHash) return@firstOrNull false
            val recLevel = when {
                rec.category.topicId.isNotBlank() || rec.category.topicName.isNotBlank() -> "TOPIC"
                rec.category.unitId.isNotBlank() || rec.category.unitName.isNotBlank() -> "UNIT"
                else -> "SUBJECT"
            }
            val recSig = normalizeSyllabusTopicSignature(
                subjectName = rec.category.subjectName.ifBlank { rec.category.subjectId },
                unitName = rec.category.unitName.ifBlank { rec.category.unitId },
                topicName = rec.category.topicName.ifBlank { rec.category.topicId },
                contentLevel = recLevel
            )
            verifyTopicAndSyllabusMatch(recSig, targetSig)
        }

        val matchedApps = buildList {
            existingAsset?.appBindings?.forEach { add(it.appId) }
            crossAppRecord?.category?.appId?.let { add(it) }
        }.map { TenantAuthManager.normalizeInternalAppId(it) }.distinct()

        val canReuse = sameAppDup == null && (existingAsset != null || crossAppRecord != null)
        val summary = when {
            sameAppDup != null ->
                "Duplicate content detected at this exact destination (SHA-256 hash match with '${sameAppDup.fileName}')."
            canReuse ->
                "Content hash & Topic/Syllabus match found in ${matchedApps.joinToString(", ")}. Reuse via Shared Content Reference to avoid duplicate files & translations."
            filenameOnlyDifferentHash ->
                "Filename matches an earlier file, but content hashes differ — treated as distinct content."
            else -> ""
        }

        return ContentDuplicateDetectionResult(
            contentHash = cleanHash,
            canonicalTopicSignature = targetSig,
            sameAppExactDuplicate = sameAppDup,
            matchedSharedAsset = existingAsset,
            crossAppSourceRecord = crossAppRecord,
            filenameOnlyMatchIgnored = filenameOnlyDifferentHash && sameAppDup == null && !canReuse,
            canReuseAsSharedReference = canReuse,
            matchedAppIds = matchedApps,
            summaryMessage = summary
        )
    }

    // =========================================================================
    // REGISTER ORIGINAL & REUSE SHARED CONTENT ACROSS EXAM APPS
    // =========================================================================

    fun registerOriginalJsonUpload(
        context: Context?,
        target: UploadDestinationTarget,
        fileName: String,
        storagePath: String,
        contentHash: String,
        sizeBytes: Long,
        packageId: String,
        questions: List<Question>,
        jsonPayload: String,
        actorName: String = "Admin"
    ): SharedContentAsset {
        initialize(context)
        val normApp = TenantAuthManager.normalizeInternalAppId(target.appId)
        val cleanHash = contentHash.ifBlank { computeCanonicalMcqPackageHash(questions) }
        if (packageId.isNotBlank() && cleanHash.isNotBlank()) {
            batchHashMap[packageId] = cleanHash
        }
        val sig = normalizeSyllabusTopicSignature(
            subjectName = target.subjectName.ifBlank { target.subjectId },
            unitName = target.unitName.ifBlank { target.effectiveUnitId },
            topicName = target.topicName.ifBlank { target.effectiveTopicId },
            contentLevel = target.level.value
        )
        val existingByHashAndSig = sharedAssetsMap.values.firstOrNull {
            it.canonicalContentHash == cleanHash && verifyTopicAndSyllabusMatch(it.canonicalSyllabusTopicKey, sig)
        }
        val sharedId = existingByHashAndSig?.sharedContentId
            ?: "shared_${cleanHash.take(16).ifBlank { UUID.randomUUID().toString().take(8) }}"
        val now = System.currentTimeMillis()
        val binding = SharedContentAppBinding(
            appId = normApp,
            appName = target.appName,
            subjectId = target.subjectId,
            subjectName = target.subjectName,
            unitId = target.effectiveUnitId,
            unitName = target.unitName,
            topicId = target.effectiveTopicId,
            topicName = target.topicName,
            contentLevel = target.level.value,
            importBatchId = packageId,
            isVisibleToStudents = true,
            isApprovedForApp = true,
            subscriptionAccess = ContentSubscriptionAccess.INHERIT_SUBJECT,
            attachedAt = now,
            updatedAt = now
        )

        val currentBindings = existingByHashAndSig?.appBindings.orEmpty()
            .filterNot { TenantAuthManager.normalizeInternalAppId(it.appId).equals(normApp, ignoreCase = true) }
        val updatedAsset = (existingByHashAndSig ?: SharedContentAsset(
            sharedContentId = sharedId,
            assetType = ManagedContentAssetType.JSON_PACKAGE,
            canonicalContentHash = cleanHash,
            canonicalSyllabusTopicKey = sig,
            canonicalSubjectName = target.subjectName.ifBlank { target.subjectId },
            canonicalUnitName = target.unitName,
            canonicalTopicName = target.topicName,
            contentLevel = target.level.value,
            originalFileName = fileName,
            canonicalStoragePath = storagePath,
            sizeBytes = sizeBytes,
            totalItems = questions.size,
            sourceJsonPayload = jsonPayload,
            createdAt = now
        )).copy(
            canonicalStoragePath = existingByHashAndSig?.canonicalStoragePath?.ifBlank { storagePath } ?: storagePath,
            sourceJsonPayload = existingByHashAndSig?.sourceJsonPayload?.ifBlank { jsonPayload } ?: jsonPayload,
            appBindings = currentBindings + binding,
            updatedAt = now
        )
        sharedAssetsMap[sharedId] = updatedAsset
        publishFlows()
        persist(context)

        val folder = FileHierarchyCategory(
            appId = normApp,
            appName = target.appName,
            subjectId = target.subjectId,
            subjectName = target.subjectName,
            unitId = target.effectiveUnitId,
            unitName = target.unitName,
            topicId = target.effectiveTopicId,
            topicName = target.topicName
        ).originalFolderPath

        recordAuditLog(
            context = context,
            actionType = "UPLOADED_ORIGINAL",
            appId = normApp,
            details = "Uploaded original JSON '$fileName' (${questions.size} MCQs) into '$folder'",
            fileId = packageId,
            sharedContentId = sharedId,
            contentHash = cleanHash,
            folderPath = folder,
            actorName = actorName
        )
        return updatedAsset
    }

    fun reuseSharedContentForTargetApp(
        context: Context?,
        sourceRecord: ContentFileRecord? = null,
        sharedAsset: SharedContentAsset? = null,
        target: UploadDestinationTarget,
        actorName: String = "Admin"
    ): Result<SharedContentAsset> {
        initialize(context)
        val destCheck = target.validate()
        if (!destCheck.isValid) {
            return Result.failure(IllegalArgumentException(destCheck.errorMessage ?: "Invalid target destination."))
        }
        val targetNormApp = TenantAuthManager.normalizeInternalAppId(target.appId)
        val targetSig = normalizeSyllabusTopicSignature(
            subjectName = target.subjectName.ifBlank { target.subjectId },
            unitName = target.unitName.ifBlank { target.effectiveUnitId },
            topicName = target.topicName.ifBlank { target.effectiveTopicId },
            contentLevel = target.level.value
        )

        val baseQuestions: List<Question> = when {
            sourceRecord != null && sourceRecord.linkedQuestionIds.isNotEmpty() -> {
                val idSet = sourceRecord.linkedQuestionIds.toSet()
                SampleData.questionsState.filter { it.id in idSet }
            }
            sharedAsset != null -> {
                val batchIds = sharedAsset.appBindings.mapNotNull { it.importBatchId.takeIf(String::isNotBlank) }.toSet()
                val fromState = SampleData.questionsState.filter { it.importBatchId in batchIds }
                if (fromState.isNotEmpty()) fromState
                else parseQuestionsFromPayload(sharedAsset.sourceJsonPayload, targetNormApp)
            }
            else -> emptyList()
        }

        if (baseQuestions.isEmpty()) {
            return Result.failure(IllegalStateException("Source MCQs are not available to link as a shared reference."))
        }

        val resolvedHash = sharedAsset?.canonicalContentHash?.ifBlank { null }
            ?: sourceRecord?.contentHash?.ifBlank { null }
            ?: computeCanonicalMcqPackageHash(baseQuestions)

        val sourceSig = sharedAsset?.canonicalSyllabusTopicKey?.ifBlank { null }
            ?: sourceRecord?.let { rec ->
                val lvl = when {
                    rec.category.topicId.isNotBlank() || rec.category.topicName.isNotBlank() -> "TOPIC"
                    rec.category.unitId.isNotBlank() || rec.category.unitName.isNotBlank() -> "UNIT"
                    else -> "SUBJECT"
                }
                normalizeSyllabusTopicSignature(
                    subjectName = rec.category.subjectName.ifBlank { rec.category.subjectId },
                    unitName = rec.category.unitName.ifBlank { rec.category.unitId },
                    topicName = rec.category.topicName.ifBlank { rec.category.topicId },
                    contentLevel = lvl
                )
            }.orEmpty()

        if (!verifyTopicAndSyllabusMatch(sourceSig, targetSig)) {
            return Result.failure(
                IllegalArgumentException(
                    "Topic & Syllabus mismatch: Shared content reuse requires matching Subject, Unit, and Topic ($sourceSig != $targetSig)."
                )
            )
        }

        val canonicalAssetId = sharedAsset?.sharedContentId
            ?: sourceRecord?.sharedContentId?.takeIf { it.isNotBlank() }
            ?: "shared_${resolvedHash.take(16).ifBlank { UUID.randomUUID().toString().take(8) }}"
        val sharedBatchId = sourceRecord?.importBatchId?.takeIf { it.isNotBlank() }
            ?: sharedAsset?.appBindings?.firstOrNull()?.importBatchId?.takeIf { it.isNotBlank() }
            ?: "shared_batch_${resolvedHash.take(16)}"
        batchHashMap[sharedBatchId] = resolvedHash

        val now = System.currentTimeMillis()
        val existingAsset = sharedAssetsMap[canonicalAssetId] ?: SharedContentAsset(
            sharedContentId = canonicalAssetId,
            assetType = ManagedContentAssetType.JSON_PACKAGE,
            canonicalContentHash = resolvedHash,
            canonicalSyllabusTopicKey = sourceSig,
            canonicalSubjectName = sourceRecord?.category?.subjectName ?: target.subjectName,
            canonicalUnitName = sourceRecord?.category?.unitName ?: target.unitName,
            canonicalTopicName = sourceRecord?.category?.topicName ?: target.topicName,
            contentLevel = target.level.value,
            originalFileName = sourceRecord?.fileName ?: "shared_mcqs.json",
            canonicalStoragePath = sourceRecord?.storagePath.orEmpty(),
            sizeBytes = sourceRecord?.sizeBytes ?: 0L,
            totalItems = baseQuestions.size,
            appBindings = buildList {
                if (sourceRecord != null) {
                    val srcApp = TenantAuthManager.normalizeInternalAppId(sourceRecord.category.appId)
                    add(
                        SharedContentAppBinding(
                            appId = srcApp,
                            appName = sourceRecord.category.appName,
                            subjectId = sourceRecord.category.subjectId,
                            subjectName = sourceRecord.category.subjectName,
                            unitId = sourceRecord.category.unitId,
                            unitName = sourceRecord.category.unitName,
                            topicId = sourceRecord.category.topicId,
                            topicName = sourceRecord.category.topicName,
                            contentLevel = target.level.value,
                            importBatchId = sharedBatchId,
                            isVisibleToStudents = sourceRecord.isVisibleToStudents,
                            isApprovedForApp = sourceRecord.isApprovedForApp,
                            subscriptionAccess = sourceRecord.subscriptionAccess,
                            attachedAt = sourceRecord.updatedAt.takeIf { it > 0L } ?: now,
                            updatedAt = now
                        )
                    )
                }
            },
            createdAt = now
        )

        val targetSecondaryLang = LanguagePolicyEngine.resolveSecondaryLanguageCode(targetNormApp)
        var reusedExistingTranslationCount = 0

        val linkedQuestionsForTarget = baseQuestions.distinctBy { it.contentHash ?: it.id }.map { srcQ ->
            val qHash = srcQ.contentHash ?: SyllabusJsonParser.calculateQuestionHash(srcQ.questionText, srcQ.options)
            val updatedLangs = srcQ.languages.toMutableMap()
            if (targetSecondaryLang != "en") {
                val existingTargetEntry = updatedLangs[targetSecondaryLang]
                if (existingTargetEntry != null && existingTargetEntry.question.isNotBlank() &&
                    existingTargetEntry.resolvedStatus() != TranslationWorkflowStatus.FAILED
                ) {
                    reusedExistingTranslationCount++
                } else {
                    val cached = findReusableTranslation(qHash, targetSecondaryLang)
                    if (cached != null) {
                        updatedLangs[targetSecondaryLang] = cached
                        reusedExistingTranslationCount++
                    }
                }
            }
            val scopePrefix = target.effectiveTopicId.ifBlank { target.effectiveUnitId.ifBlank { target.subjectId } }
            val uniqueTargetQId = "ref_${targetNormApp}_${scopePrefix}_${srcQ.id.substringAfterLast('_')}".take(96)
            srcQ.copy(
                id = uniqueTargetQId,
                appId = targetNormApp,
                subjectId = target.subjectId,
                unitId = target.effectiveUnitId,
                topicId = target.effectiveTopicId,
                contentLevel = target.level.value,
                importBatchId = sharedBatchId,
                source = existingAsset.originalFileName.ifBlank { srcQ.source },
                contentHash = qHash,
                languages = updatedLangs,
                isActive = true,
                updatedAt = now
            )
        }

        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            linkedQuestionsForTarget.forEach { targetQ ->
                val idx = SampleData.questionsState.indexOfFirst { it.id == targetQ.id && it.appId == targetNormApp }
                if (idx != -1) {
                    SampleData.questionsState[idx] = targetQ
                } else {
                    SampleData.questionsState.add(targetQ)
                }
            }
        }
        SampleData.invalidateQuestionIndex()

        val targetBinding = SharedContentAppBinding(
            appId = targetNormApp,
            appName = target.appName,
            subjectId = target.subjectId,
            subjectName = target.subjectName,
            unitId = target.effectiveUnitId,
            unitName = target.unitName,
            topicId = target.effectiveTopicId,
            topicName = target.topicName,
            contentLevel = target.level.value,
            importBatchId = sharedBatchId,
            isVisibleToStudents = true,
            isApprovedForApp = true,
            subscriptionAccess = ContentSubscriptionAccess.INHERIT_SUBJECT,
            attachedAt = now,
            updatedAt = now
        )
        val mergedBindings = existingAsset.appBindings
            .filterNot { TenantAuthManager.normalizeInternalAppId(it.appId).equals(targetNormApp, ignoreCase = true) } + targetBinding

        val updatedAsset = existingAsset.copy(
            appBindings = mergedBindings,
            updatedAt = now
        )
        sharedAssetsMap[canonicalAssetId] = updatedAsset

        if (reusedExistingTranslationCount > 0 && targetSecondaryLang != "en") {
            val langMeta = SupportedLanguageCatalog.findByCode(targetSecondaryLang)
            val folder = FileHierarchyCategory(
                appId = targetNormApp,
                appName = target.appName,
                subjectId = target.subjectId,
                subjectName = target.subjectName,
                unitId = target.effectiveUnitId,
                unitName = target.unitName,
                topicId = target.effectiveTopicId,
                topicName = target.topicName
            ).translatedFolderPath(targetSecondaryLang)

            val artifactId = "trans_${canonicalAssetId}_${targetNormApp}_$targetSecondaryLang"
            val approvedCnt = linkedQuestionsForTarget.count {
                it.languages[targetSecondaryLang]?.resolvedStatus() == TranslationWorkflowStatus.APPROVED
            }
            val artifact = StoredTranslatedArtifact(
                translatedFileId = artifactId,
                parentOriginalFileId = "file_json_${targetNormApp}_$sharedBatchId",
                sharedContentId = canonicalAssetId,
                sourceContentHash = resolvedHash,
                appId = targetNormApp,
                folderPath = folder,
                storagePath = existingAsset.translatedLanguagePaths[targetSecondaryLang]
                    ?: "json_packages/$targetNormApp/translated/$targetSecondaryLang/${canonicalAssetId}.json",
                languageCode = targetSecondaryLang,
                languageLabel = langMeta.englishName,
                status = if (approvedCnt == linkedQuestionsForTarget.size) "APPROVED" else "PENDING",
                totalUnits = linkedQuestionsForTarget.size,
                translatedUnits = reusedExistingTranslationCount,
                approvedUnits = approvedCnt,
                pendingUnits = (linkedQuestionsForTarget.size - approvedCnt).coerceAtLeast(0),
                updatedAt = now
            )
            translatedArtifactsMap[artifactId] = artifact
        }

        publishFlows()
        persist(context)
        ContentFileRegistryEngine.registryRevision.intValue += 1

        recordAuditLog(
            context = context,
            actionType = "REUSED_SHARED_REFERENCE",
            appId = targetNormApp,
            details = "Reused shared JSON '${existingAsset.originalFileName}' across ${mergedBindings.size} exam apps; reused $reusedExistingTranslationCount existing translations without duplicate files.",
            fileId = sharedBatchId,
            sharedContentId = canonicalAssetId,
            contentHash = resolvedHash,
            folderPath = target.breadcrumb(),
            actorName = actorName
        )

        return Result.success(updatedAsset)
    }

    private fun parseQuestionsFromPayload(jsonPayload: String, appId: String): List<Question> {
        if (jsonPayload.isBlank()) return emptyList()
        return when (val parsed = SyllabusJsonParser.parseJson(jsonPayload, appId)) {
            is SyllabusParseResult.FlatMcqs -> parsed.questions
            is SyllabusParseResult.HierarchyMcqs -> parsed.packages.flatMap { pkg ->
                pkg.subtopicPackages.flatMap { sub -> sub.questions }
            }
            else -> emptyList()
        }
    }

    // =========================================================================
    // TRANSLATION ARTIFACT STORAGE & DUPLICATE TRANSLATION PREVENTION
    // =========================================================================

    fun tryAcquireTranslationLock(contentHash: String, languageCode: String): Boolean {
        val cleanHash = contentHash.trim()
        val normLang = languageCode.trim().lowercase(Locale.US)
        if (cleanHash.isBlank() || normLang.isBlank()) return true
        val lockKey = "$cleanHash|$normLang"
        return activeTranslationLocks.putIfAbsent(lockKey, System.currentTimeMillis()) == null
    }

    fun releaseTranslationLock(contentHash: String, languageCode: String) {
        val cleanHash = contentHash.trim()
        val normLang = languageCode.trim().lowercase(Locale.US)
        if (cleanHash.isNotBlank() && normLang.isNotBlank()) {
            activeTranslationLocks.remove("$cleanHash|$normLang")
        }
    }

    fun findReusableTranslation(
        questionContentHash: String,
        languageCode: String
    ): LocalizedQuestionContent? {
        val cleanHash = questionContentHash.trim()
        val normLang = com.example.model.normalizeTranslationLanguageCode(languageCode)
        if (cleanHash.isBlank() || normLang.isBlank() || normLang == "en") return null

        val matchInQuestions = SampleData.questionsState.firstOrNull { q ->
            val qHash = q.contentHash ?: SyllabusJsonParser.calculateQuestionHash(q.questionText, q.options)
            if (qHash != cleanHash) return@firstOrNull false
            val entry = q.languages[normLang] ?: return@firstOrNull false
            val status = entry.resolvedStatus()
            val enText = q.languages["en"]?.question?.ifBlank { q.questionText } ?: q.questionText
            entry.question.isNotBlank() &&
                entry.options.isNotEmpty() &&
                status != TranslationWorkflowStatus.FAILED &&
                status != TranslationWorkflowStatus.REJECTED &&
                !entry.question.trim().equals(enText.trim(), ignoreCase = true)
        }?.languages?.get(normLang)

        if (matchInQuestions != null) {
            return matchInQuestions
        }
        return null
    }

    fun storeTranslatedArtifact(
        context: Context?,
        artifact: StoredTranslatedArtifact,
        recordAudit: Boolean = true
    ): StoredTranslatedArtifact {
        initialize(context)
        translatedArtifactsMap[artifact.translatedFileId] = artifact
        if (artifact.sharedContentId.isNotBlank()) {
            sharedAssetsMap[artifact.sharedContentId]?.let { existing ->
                val updatedPaths = existing.translatedLanguagePaths.toMutableMap().apply {
                    put(artifact.languageCode, artifact.storagePath.ifBlank { artifact.folderPath })
                }
                sharedAssetsMap[artifact.sharedContentId] = existing.copy(
                    translatedLanguagePaths = updatedPaths,
                    updatedAt = System.currentTimeMillis()
                )
            }
        }
        publishFlows()
        persist(context)
        ContentFileRegistryEngine.registryRevision.intValue += 1
        if (recordAudit) {
            recordAuditLog(
                context = context,
                actionType = "TRANSLATION_STORED",
                appId = artifact.appId,
                details = "Stored ${artifact.languageLabel} translated file (${artifact.translatedUnits}/${artifact.totalUnits}) in '${artifact.folderPath}'",
                fileId = artifact.translatedFileId,
                sharedContentId = artifact.sharedContentId,
                contentHash = artifact.sourceContentHash,
                folderPath = artifact.folderPath
            )
        }
        return artifact
    }

    // =========================================================================
    // INDEPENDENT APP-WISE VISIBILITY, APPROVAL & SUBSCRIPTION ACCESS
    // =========================================================================

    fun setAppVisibility(
        context: Context?,
        record: ContentFileRecord,
        visible: Boolean,
        actorName: String = "Admin"
    ): Boolean {
        initialize(context)
        val normApp = TenantAuthManager.normalizeInternalAppId(record.category.appId)
        val now = System.currentTimeMillis()
        val asset = findSharedAssetForBatchOrHash(record.importBatchId, record.contentHash)
        if (asset != null) {
            val updatedBindings = asset.appBindings.map { binding ->
                if (TenantAuthManager.normalizeInternalAppId(binding.appId).equals(normApp, ignoreCase = true)) {
                    binding.copy(isVisibleToStudents = visible, updatedAt = now)
                } else binding
            }
            sharedAssetsMap[asset.sharedContentId] = asset.copy(appBindings = updatedBindings, updatedAt = now)
        }

        when (record.assetType) {
            ManagedContentAssetType.JSON_PACKAGE -> {
                val idSet = record.linkedQuestionIds.toSet()
                androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                    for (i in SampleData.questionsState.indices) {
                        val q = SampleData.questionsState[i]
                        if (q.id in idSet && TenantAuthManager.normalizeInternalAppId(q.appId).equals(normApp, ignoreCase = true)) {
                            SampleData.questionsState[i] = q.copy(isActive = visible, updatedAt = now)
                        }
                    }
                }
                SampleData.invalidateQuestionIndex()
            }
            else -> {
                ContentFileRegistryEngine.updateFileMetadata(
                    context = context,
                    record = record,
                    updatedTitle = record.title,
                    isPublished = visible
                )
            }
        }

        publishFlows()
        persist(context)
        ContentFileRegistryEngine.registryRevision.intValue += 1
        recordAuditLog(
            context = context,
            actionType = "VISIBILITY_CHANGED",
            appId = normApp,
            details = "Set app-wise visibility to ${if (visible) "VISIBLE" else "HIDDEN"} for '${record.title}' (other apps unchanged)",
            fileId = record.fileId,
            sharedContentId = asset?.sharedContentId.orEmpty(),
            contentHash = record.contentHash,
            folderPath = record.category.folderPath,
            actorName = actorName
        )
        return true
    }

    fun setAppApproval(
        context: Context?,
        record: ContentFileRecord,
        approved: Boolean,
        actorName: String = "Admin"
    ): Boolean {
        initialize(context)
        val normApp = TenantAuthManager.normalizeInternalAppId(record.category.appId)
        val now = System.currentTimeMillis()
        val asset = findSharedAssetForBatchOrHash(record.importBatchId, record.contentHash)
        if (asset != null) {
            val updatedBindings = asset.appBindings.map { binding ->
                if (TenantAuthManager.normalizeInternalAppId(binding.appId).equals(normApp, ignoreCase = true)) {
                    binding.copy(isApprovedForApp = approved, updatedAt = now)
                } else binding
            }
            sharedAssetsMap[asset.sharedContentId] = asset.copy(appBindings = updatedBindings, updatedAt = now)
        }

        if (record.assetType == ManagedContentAssetType.JSON_PACKAGE) {
            val idSet = record.linkedQuestionIds.toSet()
            val secLang = record.targetSecondaryLanguageCode
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                for (i in SampleData.questionsState.indices) {
                    val q = SampleData.questionsState[i]
                    if (q.id in idSet && TenantAuthManager.normalizeInternalAppId(q.appId).equals(normApp, ignoreCase = true)) {
                        val updatedLangs = q.languages.toMutableMap()
                        updatedLangs[secLang]?.let { loc ->
                            updatedLangs[secLang] = loc.copy(
                                isVerified = approved,
                                translationStatus = if (approved) TranslationWorkflowStatus.APPROVED.code else TranslationWorkflowStatus.PENDING.code,
                                updatedAt = now
                            )
                        }
                        SampleData.questionsState[i] = q.copy(
                            isVerified = approved,
                            languages = updatedLangs,
                            updatedAt = now
                        )
                    }
                }
            }
            SampleData.invalidateQuestionIndex()
        }

        publishFlows()
        persist(context)
        ContentFileRegistryEngine.registryRevision.intValue += 1
        recordAuditLog(
            context = context,
            actionType = "APPROVAL_CHANGED",
            appId = normApp,
            details = "Set app-wise approval to ${if (approved) "APPROVED" else "PENDING"} for '${record.title}' (other apps unchanged)",
            fileId = record.fileId,
            sharedContentId = asset?.sharedContentId.orEmpty(),
            contentHash = record.contentHash,
            folderPath = record.category.folderPath,
            actorName = actorName
        )
        return true
    }

    fun setAppSubscriptionAccess(
        context: Context?,
        record: ContentFileRecord,
        access: ContentSubscriptionAccess,
        actorName: String = "Admin"
    ): Boolean {
        initialize(context)
        val normApp = TenantAuthManager.normalizeInternalAppId(record.category.appId)
        val now = System.currentTimeMillis()
        val asset = findSharedAssetForBatchOrHash(record.importBatchId, record.contentHash)
            ?: SharedContentAsset(
                sharedContentId = record.sharedContentId.ifBlank { "shared_${record.fileId}" },
                assetType = record.assetType,
                canonicalContentHash = record.contentHash,
                canonicalSyllabusTopicKey = normalizeSyllabusTopicSignature(
                    subjectName = record.category.subjectName.ifBlank { record.category.subjectId },
                    unitName = record.category.unitName,
                    topicName = record.category.topicName
                ),
                originalFileName = record.fileName,
                canonicalStoragePath = record.storagePath,
                sizeBytes = record.sizeBytes,
                totalItems = record.stats.totalItems,
                appBindings = listOf(
                    SharedContentAppBinding(
                        appId = normApp,
                        appName = record.category.appName,
                        subjectId = record.category.subjectId,
                        subjectName = record.category.subjectName,
                        unitId = record.category.unitId,
                        unitName = record.category.unitName,
                        topicId = record.category.topicId,
                        topicName = record.category.topicName,
                        importBatchId = record.importBatchId,
                        isVisibleToStudents = record.isVisibleToStudents,
                        isApprovedForApp = record.isApprovedForApp,
                        subscriptionAccess = access
                    )
                )
            )

        val updatedBindings = asset.appBindings
            .filterNot { TenantAuthManager.normalizeInternalAppId(it.appId).equals(normApp, ignoreCase = true) } +
            (asset.appBindings.firstOrNull {
                TenantAuthManager.normalizeInternalAppId(it.appId).equals(normApp, ignoreCase = true)
            }?.copy(subscriptionAccess = access, updatedAt = now)
                ?: SharedContentAppBinding(
                    appId = normApp,
                    appName = record.category.appName,
                    subjectId = record.category.subjectId,
                    subjectName = record.category.subjectName,
                    unitId = record.category.unitId,
                    unitName = record.category.unitName,
                    topicId = record.category.topicId,
                    topicName = record.category.topicName,
                    importBatchId = record.importBatchId,
                    subscriptionAccess = access,
                    updatedAt = now
                ))

        sharedAssetsMap[asset.sharedContentId] = asset.copy(appBindings = updatedBindings, updatedAt = now)
        publishFlows()
        persist(context)
        ContentFileRegistryEngine.registryRevision.intValue += 1
        recordAuditLog(
            context = context,
            actionType = "SUBSCRIPTION_ACCESS_CHANGED",
            appId = normApp,
            details = "Set app-wise subscription access to '${access.label}' for '${record.title}' (other apps unchanged)",
            fileId = record.fileId,
            sharedContentId = asset.sharedContentId,
            contentHash = record.contentHash,
            folderPath = record.category.folderPath,
            actorName = actorName
        )
        return true
    }

    fun resolveSubscriptionAccessForBatch(appId: String, importBatchId: String?): ContentSubscriptionAccess {
        if (importBatchId.isNullOrBlank()) return ContentSubscriptionAccess.INHERIT_SUBJECT
        val normApp = TenantAuthManager.normalizeInternalAppId(appId)
        val binding = sharedAssetsMap.values
            .flatMap { it.appBindings }
            .firstOrNull {
                it.importBatchId == importBatchId &&
                    TenantAuthManager.normalizeInternalAppId(it.appId).equals(normApp, ignoreCase = true)
            }
        return binding?.subscriptionAccess ?: ContentSubscriptionAccess.INHERIT_SUBJECT
    }

    // =========================================================================
    // REFERENCE-SAFE SHARED DELETION
    // =========================================================================

    data class SharedDeletionDecision(
        val mode: SynchronizedDeletionMode,
        val sharedContentId: String,
        val remainingReferencingAppIds: List<String>,
        val storagePathsToDelete: List<String>
    )

    fun evaluateDeletionSafety(record: ContentFileRecord): SharedDeletionDecision {
        val normApp = TenantAuthManager.normalizeInternalAppId(record.category.appId)
        val asset = findSharedAssetForBatchOrHash(record.importBatchId, record.contentHash)
            ?: return SharedDeletionDecision(
                mode = SynchronizedDeletionMode.CASCADE_DELETE_FINAL,
                sharedContentId = "",
                remainingReferencingAppIds = emptyList(),
                storagePathsToDelete = listOfNotNull(record.storagePath.takeIf { it.isNotBlank() })
            )

        val remainingApps = asset.appBindings
            .map { TenantAuthManager.normalizeInternalAppId(it.appId) }
            .filter { !it.equals(normApp, ignoreCase = true) }
            .distinct()

        return if (remainingApps.isNotEmpty()) {
            SharedDeletionDecision(
                mode = SynchronizedDeletionMode.DETACH_SHARED_REFERENCE,
                sharedContentId = asset.sharedContentId,
                remainingReferencingAppIds = remainingApps,
                storagePathsToDelete = emptyList()
            )
        } else {
            val paths = buildList {
                if (record.storagePath.isNotBlank()) add(record.storagePath)
                if (asset.canonicalStoragePath.isNotBlank()) add(asset.canonicalStoragePath)
                addAll(asset.translatedLanguagePaths.values)
            }.distinct()
            SharedDeletionDecision(
                mode = SynchronizedDeletionMode.CASCADE_DELETE_FINAL,
                sharedContentId = asset.sharedContentId,
                remainingReferencingAppIds = emptyList(),
                storagePathsToDelete = paths
            )
        }
    }

    suspend fun finalizeDeletionInRegistry(
        context: Context?,
        record: ContentFileRecord,
        decision: SharedDeletionDecision,
        deleteStorageObjects: Boolean = true
    ) {
        initialize(context)
        val normApp = TenantAuthManager.normalizeInternalAppId(record.category.appId)
        val now = System.currentTimeMillis()
        if (decision.mode == SynchronizedDeletionMode.DETACH_SHARED_REFERENCE) {
            if (decision.sharedContentId.isNotBlank()) {
                sharedAssetsMap[decision.sharedContentId]?.let { existing ->
                    val filteredBindings = existing.appBindings.filterNot {
                        TenantAuthManager.normalizeInternalAppId(it.appId).equals(normApp, ignoreCase = true)
                    }
                    sharedAssetsMap[decision.sharedContentId] = existing.copy(
                        appBindings = filteredBindings,
                        updatedAt = now
                    )
                }
            }
            val appArtifactIds = translatedArtifactsMap.values
                .filter {
                    (decision.sharedContentId.isNotBlank() && it.sharedContentId == decision.sharedContentId ||
                        it.parentOriginalFileId == record.fileId) &&
                        TenantAuthManager.normalizeInternalAppId(it.appId).equals(normApp, ignoreCase = true)
                }
                .map { it.translatedFileId }
            appArtifactIds.forEach { translatedArtifactsMap.remove(it) }

            recordAuditLog(
                context = context,
                actionType = "DETACHED_SHARED_REFERENCE",
                appId = normApp,
                details = "Detached '${record.title}' for $normApp only; preserved shared original & translated files for ${decision.remainingReferencingAppIds.joinToString(", ")}.",
                fileId = record.fileId,
                sharedContentId = decision.sharedContentId,
                contentHash = record.contentHash,
                folderPath = record.category.folderPath
            )
        } else {
            if (decision.sharedContentId.isNotBlank()) {
                sharedAssetsMap.remove(decision.sharedContentId)
            }
            val artifactIdsToRemove = translatedArtifactsMap.values.filter { art ->
                art.parentOriginalFileId == record.fileId ||
                    (decision.sharedContentId.isNotBlank() && art.sharedContentId == decision.sharedContentId) ||
                    (record.contentHash.isNotBlank() && art.sourceContentHash == record.contentHash &&
                        TenantAuthManager.normalizeInternalAppId(art.appId).equals(normApp, ignoreCase = true))
            }.map { it.translatedFileId }
            artifactIdsToRemove.forEach { translatedArtifactsMap.remove(it) }

            val isRobo = android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
            if (deleteStorageObjects && !isRobo && decision.storagePathsToDelete.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    decision.storagePathsToDelete.forEach { path ->
                        val bucket = if (record.assetType == ManagedContentAssetType.PDF_DOCUMENT ||
                            record.assetType == ManagedContentAssetType.CA_PDF_DOCUMENT
                        ) CloudflareR2Client.BUCKET_DOCUMENTS else CloudflareR2Client.BUCKET_CONTENT
                        runCatching { CloudflareR2Client.deleteObject(bucket, path) }
                    }
                }
            }

            recordAuditLog(
                context = context,
                actionType = "CASCADE_DELETED_NO_REFS_REMAINING",
                appId = normApp,
                details = "Deleted '${record.title}' and ${artifactIdsToRemove.size} associated translated artifact(s); 0 referencing apps remained.",
                fileId = record.fileId,
                sharedContentId = decision.sharedContentId,
                contentHash = record.contentHash,
                folderPath = record.category.folderPath
            )
        }

        publishFlows()
        persist(context)
    }

    fun getMatchingEligibleAppsForReuse(
        sourceRecord: ContentFileRecord
    ): List<UploadDestinationTarget> {
        if (sourceRecord.assetType != ManagedContentAssetType.JSON_PACKAGE) return emptyList()
        val srcApp = TenantAuthManager.normalizeInternalAppId(sourceRecord.category.appId)
        val srcLevel = when {
            sourceRecord.category.topicId.isNotBlank() || sourceRecord.category.topicName.isNotBlank() -> ContentLevel.TOPIC
            sourceRecord.category.unitId.isNotBlank() || sourceRecord.category.unitName.isNotBlank() -> ContentLevel.UNIT
            else -> ContentLevel.SUBJECT
        }
        val srcSig = normalizeSyllabusTopicSignature(
            subjectName = sourceRecord.category.subjectName.ifBlank { sourceRecord.category.subjectId },
            unitName = sourceRecord.category.unitName.ifBlank { sourceRecord.category.unitId },
            topicName = sourceRecord.category.topicName.ifBlank { sourceRecord.category.topicId },
            contentLevel = srcLevel.value
        )

        val targets = mutableListOf<UploadDestinationTarget>()
        SampleData.appsListState.forEach { app ->
            val appNorm = TenantAuthManager.normalizeInternalAppId(app.id)
            if (appNorm.equals(srcApp, ignoreCase = true)) return@forEach
            if (appNorm in sourceRecord.referencedAppIds.map { TenantAuthManager.normalizeInternalAppId(it) }) return@forEach

            val appSubjects = SampleData.getSubjectsForApp(app.id)
            appSubjects.forEach { subj ->
                if (srcLevel == ContentLevel.SUBJECT) {
                    val candidateSig = normalizeSyllabusTopicSignature(subj.name, "", "", "SUBJECT")
                    if (verifyTopicAndSyllabusMatch(srcSig, candidateSig)) {
                        targets += UploadDestinationTarget(
                            appId = app.id,
                            appName = app.name,
                            subjectId = subj.id,
                            subjectName = subj.name,
                            level = ContentLevel.SUBJECT
                        )
                    }
                } else {
                    subj.units.forEach { unit ->
                        if (srcLevel == ContentLevel.UNIT) {
                            val candidateSig = normalizeSyllabusTopicSignature(subj.name, unit.name, "", "UNIT")
                            if (verifyTopicAndSyllabusMatch(srcSig, candidateSig)) {
                                targets += UploadDestinationTarget(
                                    appId = app.id,
                                    appName = app.name,
                                    subjectId = subj.id,
                                    subjectName = subj.name,
                                    unitId = unit.id,
                                    unitName = unit.name,
                                    level = ContentLevel.UNIT
                                )
                            }
                        } else {
                            unit.topics.forEach { topic ->
                                val candidateSig = normalizeSyllabusTopicSignature(subj.name, unit.name, topic.name, "TOPIC")
                                if (verifyTopicAndSyllabusMatch(srcSig, candidateSig)) {
                                    targets += UploadDestinationTarget(
                                        appId = app.id,
                                        appName = app.name,
                                        subjectId = subj.id,
                                        subjectName = subj.name,
                                        unitId = unit.id,
                                        unitName = unit.name,
                                        topicId = topic.id,
                                        topicName = topic.name,
                                        level = ContentLevel.TOPIC
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return targets
    }
}