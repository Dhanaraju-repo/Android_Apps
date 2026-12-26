package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.SampleData
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.StorageException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class SharedReferenceInfo(
    val isSharedAcrossApps: Boolean,
    val otherAppIds: List<String>
)

data class PermanentDeleteResult(
    val resourceId: String,
    val deletedStoragePaths: List<String>,
    val deletedQuestionCount: Int,
    val detachedSharedReferenceOnly: Boolean,
    val storageCleanupWarnings: List<String> = emptyList()
)

data class JsonPackagePublication(
    val appId: String,
    val packageId: String,
    val subjectId: String,
    val subjectName: String,
    val unitId: String,
    val unitName: String,
    val topicId: String,
    val topicName: String,
    val contentLevel: String,
    val fileName: String,
    val storagePath: String
)

data class ActiveJsonPackage(
    val id: String,
    val appId: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val subjectId: String,
    val subjectName: String,
    val unitId: String,
    val unitName: String,
    val topicId: String,
    val topicName: String,
    val contentLevel: String
)

/**
 * Spark-native Single-Admin Content Lifecycle Service.
 *
 * Performs direct client SDK operations against Firestore (`FirebaseSyncManager.firestore`),
 * Firebase Storage (`FirebaseSyncManager.storage`), and Cloudflare R2 (`CloudflareR2Client`),
 * gated by [AdminFirebaseAuthManager.requireAuthorizedCloudAdmin] and enforced server-side by
 * deployment Security Rules (`authorizedAdminUid()`).
 *
 * Deletions are PERMANENT (no Trash or Recycle Bin staging).
 */
object AdminContentLifecycleService {
    private const val TAG = "AdminContentLifecycle"
    private const val MAX_JSON_PACKAGE_BYTES = 50L * 1024L * 1024L
    private const val STORAGE_DELETE_MAX_ATTEMPTS = 3
    private val ALLOWED_MULTI_APP_CONTENT_TYPES = setOf(
        "POSTER",
        "WALLPAPER",
        "CARD_IMAGE",
        "CAROUSEL_ITEM",
        "SYLLABUS_SUBJECT",
        "MONTHLY_CURRENT_AFFAIRS"
    )
    private val METADATA_ONLY_FILE_TYPES = setOf(
        "SYLLABUS_URL",
        "CA_EXTERNAL_URL",
        "CA_ARTICLE"
    )

    private data class CollectionMapping(
        val appSub: String,
        val rootCol: String?,
        val globalCol: String?,
        val contentPrefix: String?
    )

    private val MULTI_APP_COLLECTIONS = mapOf(
        "POSTER" to CollectionMapping("posters", "posters", "posters", "poster_"),
        "WALLPAPER" to CollectionMapping("wallpapers", "wallpapers", "wallpapers", "wallpaper_"),
        "CARD_IMAGE" to CollectionMapping("card_images", "card_images", "card_images", "card_img_"),
        "CAROUSEL_ITEM" to CollectionMapping("cultural_carousel", null, null, null),
        "SYLLABUS_SUBJECT" to CollectionMapping("syllabus", "syllabus_subjects", "syllabus", "subj_"),
        "MONTHLY_CURRENT_AFFAIRS" to CollectionMapping("monthly_current_affairs", "monthly_current_affairs", "monthly_current_affairs", "ca_")
    )

    private fun resolveAppContext(): Context =
        SampleData.getAppContext()
            ?: try {
                FirebaseSyncManager.firestore.app.applicationContext
            } catch (e: Exception) {
                throw IllegalStateException("Application context is not initialized for Admin lifecycle operations.", e)
            }

    internal suspend fun requireAuthorizedScope(appId: String): Pair<String, String> {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(cleanId(appId, "appId"))
        val appContext = resolveAppContext()
        val authResult = AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
            context = appContext,
            appId = cleanAppId
        ).getOrElse { throw it }

        val db = FirebaseSyncManager.firestore
        val binding = TenantAuthManager.resolveBindingForAppId(cleanAppId)
        val tenantSnap = db.collection("tenant_auth_configs").document(cleanAppId).get().await()
        val configuredTenantId = tenantSnap.getString("firebaseAuthTenantId")?.trim()
            ?: tenantSnap.getString("tenantId")?.trim()
            ?: binding.firebaseAuthTenantId
        val configuredProjectId = tenantSnap.getString("firebaseProjectId")?.trim()
            ?: binding.firebaseProjectId
        val actualProjectId = try {
            FirebaseSyncManager.auth.app.options.projectId
        } catch (_: Exception) {
            null
        }
        if (!actualProjectId.isNullOrBlank() && configuredProjectId != actualProjectId) {
            throw SecurityException("Target app '$cleanAppId' does not match Firebase project '$actualProjectId'.")
        }
        if (configuredTenantId.isBlank()) {
            throw SecurityException("Missing Identity Platform tenant configuration for app '$cleanAppId'.")
        }
        if (authResult.tenantId.isBlank()) {
            throw SecurityException("A tenant-scoped Single-Admin Firebase Auth session is required.")
        }
        return cleanAppId to configuredTenantId
    }

    fun packageId(
        appId: String,
        subjectId: String,
        unitId: String,
        topicId: String,
        contentLevel: String
    ): String {
        val scope = listOf(appId, subjectId, unitId, topicId, contentLevel.uppercase()).joinToString("|")
        return "pkg_${SyllabusJsonParser.calculateHash(scope).take(40)}"
    }

    suspend fun inspectSharedReference(
        appId: String,
        fileType: String,
        resourceId: String
    ): SharedReferenceInfo = withContext(Dispatchers.IO) {
        val (cleanAppId, _) = requireAuthorizedScope(appId)
        val normalizedType = fileType.trim().uppercase()
        if (normalizedType != "JSON") {
            return@withContext SharedReferenceInfo(false, emptyList())
        }
        val cleanResourceId = cleanId(resourceId, "resourceId")
        val db = FirebaseSyncManager.firestore
        val appSnap = db.collection("apps").document(cleanAppId)
            .collection("json_upload_packages").document(cleanResourceId).get().await()
        val rootSnap = db.collection("json_upload_packages").document(cleanResourceId).get().await()
        val storagePath = (appSnap.getString("storagePath") ?: rootSnap.getString("storagePath")).orEmpty()
        if (storagePath.isBlank()) {
            return@withContext SharedReferenceInfo(false, emptyList())
        }
        val otherApps = db.collection("json_upload_packages")
            .whereEqualTo("storagePath", storagePath)
            .get()
            .await()
            .documents
            .map { TenantAuthManager.normalizeInternalAppId(it.getString("appId").orEmpty()) }
            .filter { it.isNotBlank() && !it.equals(cleanAppId, ignoreCase = true) }
            .distinct()
        SharedReferenceInfo(isSharedAcrossApps = otherApps.isNotEmpty(), otherAppIds = otherApps)
    }

    suspend fun getActiveJsonPackage(
        appId: String,
        subjectId: String,
        unitId: String,
        topicId: String,
        contentLevel: String
    ): ActiveJsonPackage? = withContext(Dispatchers.IO) {
        val (cleanAppId, tenantId) = requireAuthorizedScope(appId)
        val cleanSubjectId = cleanId(subjectId, "subjectId")
        val cleanUnitId = if (unitId.isNotBlank()) cleanId(unitId, "unitId") else ""
        val cleanTopicId = if (topicId.isNotBlank()) cleanId(topicId, "topicId") else ""
        val level = validateContentLevelAndScope(contentLevel, cleanSubjectId, cleanUnitId, cleanTopicId)
        val pkgId = packageId(cleanAppId, cleanSubjectId, cleanUnitId, cleanTopicId, level)

        val db = FirebaseSyncManager.firestore
        val appSnap = db.collection("apps").document(cleanAppId)
            .collection("json_upload_packages").document(pkgId).get().await()
        val rootSnap = db.collection("json_upload_packages").document(pkgId).get().await()
        val snap = if (appSnap.exists()) appSnap else rootSnap
        if (!snap.exists()) return@withContext null

        val data = snap.data ?: return@withContext null
        val recordTenant = data.stringValue("firebaseAuthTenantId").ifBlank { data.stringValue("tenantId") }
        if (data.stringValue("appId") != cleanAppId ||
            (recordTenant.isNotBlank() && recordTenant != tenantId) ||
            data.stringValue("status") != "ACTIVE"
        ) {
            throw SecurityException("The JSON package does not belong to the active app tenant.")
        }
        ActiveJsonPackage(
            id = pkgId,
            appId = cleanAppId,
            fileName = data.stringValue("fileName"),
            fileSizeBytes = data.longValue("fileSizeBytes"),
            subjectId = data.stringValue("subjectId").ifBlank { cleanSubjectId },
            subjectName = data.stringValue("subjectName").ifBlank { cleanSubjectId },
            unitId = data.stringValue("unitId"),
            unitName = data.stringValue("unitName"),
            topicId = data.stringValue("topicId"),
            topicName = data.stringValue("topicName"),
            contentLevel = level
        )
    }

    /**
     * Permanently deletes a file from its actual storage location (Cloudflare R2 + Firebase Storage),
     * Firestore metadata and linked questions, Room local cache, and in-memory registries.
     *
     * No Trash or Recycle Bin copy is ever created.
     * For files shared across multiple apps, set [deleteSharedEverywhere] = false to detach only
     * this app's reference while preserving other apps' active content, or true to delete everywhere.
     */
    suspend fun permanentlyDeleteFile(
        appId: String,
        fileType: String,
        resourceId: String,
        deleteSharedEverywhere: Boolean = false
    ): PermanentDeleteResult = withContext(Dispatchers.IO) {
        val (cleanAppId, tenantId) = requireAuthorizedScope(appId)
        val normalizedType = fileType.trim().uppercase()
        val cleanResourceId = cleanId(resourceId, "resourceId")

        val db = FirebaseSyncManager.firestore
        val storage = FirebaseSyncManager.storage
        val refs = resourceRefs(cleanAppId, normalizedType, cleanResourceId)
        val snapshots = refs.map { it.get().await() }
        val allExistingRecords = snapshots.mapIndexedNotNull { index, snap ->
            if (snap.exists()) refs[index].path to (snap.data ?: emptyMap<String, Any>()) else null
        }

        val isMetadataOnly = normalizedType in METADATA_ONLY_FILE_TYPES
        val primary = allExistingRecords.firstOrNull { it.first.startsWith("apps/$cleanAppId/") }
            ?: allExistingRecords.firstOrNull()
        val source = primary?.second ?: emptyMap()

        if (allExistingRecords.isNotEmpty()) {
            val sourceAppId = source.stringValue("appId")
            if (sourceAppId.isNotBlank() &&
                sourceAppId != cleanAppId &&
                !(isMetadataOnly && sourceAppId.equals("ALL", ignoreCase = true))
            ) {
                throw SecurityException("The file reference belongs to a different app.")
            }
            val sourceTenant = source.stringValue("firebaseAuthTenantId").ifBlank { source.stringValue("tenantId") }
            if (sourceTenant.isNotBlank() && sourceTenant != tenantId) {
                throw SecurityException("Cross-tenant permanent file deletion rejected.")
            }
        } else if (normalizedType != "PDF" && normalizedType != "JSON" && !isMetadataOnly) {
            throw NoSuchElementException("The file reference '$cleanResourceId' was not found.")
        }

        val rawStoragePath = source.stringValue("storagePath")
        val storagePath = if (isMetadataOnly || rawStoragePath.isBlank()) "" else {
            validateObjectPath(rawStoragePath, cleanAppId, normalizedType)
        }

        // Detect cross-app references for shared JSON packages
        val otherAppPackageDocs = if (normalizedType == "JSON" && storagePath.isNotBlank()) {
            db.collection("json_upload_packages")
                .whereEqualTo("storagePath", storagePath)
                .get()
                .await()
                .documents
                .filter { doc ->
                    val docAppId = doc.getString("appId").orEmpty()
                    docAppId.isNotBlank() && !docAppId.equals(cleanAppId, ignoreCase = true)
                }
        } else {
            emptyList()
        }
        val otherAppIds = otherAppPackageDocs
            .map { TenantAuthManager.normalizeInternalAppId(it.getString("appId").orEmpty()) }
            .distinct()

        val detachSharedOnly = otherAppIds.isNotEmpty() && !deleteSharedEverywhere
        val r2Bucket = if (normalizedType == "PDF") {
            CloudflareR2Client.BUCKET_DOCUMENTS
        } else {
            CloudflareR2Client.BUCKET_CONTENT
        }

        val deletedStoragePaths = mutableListOf<String>()
        val storageWarnings = mutableListOf<String>()

        // 1. Delete underlying Storage object FIRST (retryable up to 3x) unless detaching a shared ref only
        if (!isMetadataOnly && !detachSharedOnly && storagePath.isNotBlank()) {
            deleteStorageObjectFromBothProviders(r2Bucket, storage, storagePath, cleanAppId)
            deletedStoragePaths += storagePath
        }

        // 2. Delete associated Firestore metadata docs
        val refsToDelete = mutableListOf<DocumentReference>()
        if (detachSharedOnly) {
            refsToDelete += refs.filter { it.path.startsWith("apps/$cleanAppId/") }
        } else {
            refsToDelete += refs
            if (deleteSharedEverywhere && otherAppPackageDocs.isNotEmpty()) {
                otherAppPackageDocs.forEach { otherDoc ->
                    refsToDelete += otherDoc.reference
                    val otherAppId = TenantAuthManager.normalizeInternalAppId(otherDoc.getString("appId").orEmpty())
                    if (otherAppId.isNotBlank()) {
                        refsToDelete += db.collection("apps").document(otherAppId)
                            .collection("json_upload_packages").document(otherDoc.id)
                    }
                }
            }
        }

        refsToDelete.distinctBy { it.path }.chunked(450).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }

        // 3. Delete associated questions (Firestore + Room) & purge in-memory caches + tombstones
        val fileName = source.stringValue("fileName")
            .ifBlank { source.stringValue("originalFileName") }
            .ifBlank { source.stringValue("title") }
            .ifBlank { if (storagePath.isNotBlank()) File(storagePath).name else "" }

        var deletedQuestionCount = 0
        val appContext = SampleData.getAppContext()

        if (normalizedType == "JSON") {
            val targetApps = if (deleteSharedEverywhere) (listOf(cleanAppId) + otherAppIds).distinct() else listOf(cleanAppId)
            for (targetApp in targetApps) {
                val qIds = LinkedHashSet<String>()
                db.collection("apps").document(targetApp)
                    .collection("questions")
                    .whereEqualTo("importBatchId", cleanResourceId)
                    .get()
                    .await()
                    .documents.forEach { qIds.add(it.id) }
                if (fileName.isNotBlank()) {
                    db.collection("apps").document(targetApp)
                        .collection("questions")
                        .whereEqualTo("source", fileName)
                        .get()
                        .await()
                        .documents.forEach { qIds.add(it.id) }
                }
                SampleData.questionsState.forEach { q ->
                    if (TenantAuthManager.normalizeInternalAppId(q.appId) == targetApp && (
                            q.importBatchId?.trim().equals(cleanResourceId, ignoreCase = true) ||
                                (fileName.isNotBlank() && q.source?.trim().equals(fileName, ignoreCase = true))
                            )
                    ) {
                        qIds.add(q.id)
                    }
                }

                // Batch-delete questions from Firestore
                qIds.toList().chunked(450).forEach { chunk ->
                    val qBatch = db.batch()
                    chunk.forEach { qId ->
                        qBatch.delete(
                            db.collection("apps").document(targetApp)
                                .collection("questions").document(qId)
                        )
                    }
                    qBatch.commit().await()
                }

                // Delete from local Room cache
                if (appContext != null && qIds.isNotEmpty()) {
                    val dao = com.example.db.AppDatabase.getDatabase(appContext).questionDao()
                    qIds.toList().chunked(400).forEach { chunk ->
                        dao.deleteQuestionsByIds(chunk, targetApp)
                    }
                }

                // Cascade purge in-memory questions, tombstones, queues, version history
                TranslationHierarchyInventoryEngine.purgeDeletedFileCascade(
                    appId = targetApp,
                    fileId = cleanResourceId,
                    fileName = fileName,
                    batchId = cleanResourceId,
                    explicitQuestionIds = qIds,
                    context = appContext
                )
                deletedQuestionCount += qIds.size
            }
        } else if (normalizedType == "PDF") {
            SampleData.removePdfDocumentFromLocalState(cleanResourceId)
            ContentFileRegistryEngine.addTombstones(
                listOf(cleanResourceId, "file_pdf_$cleanResourceId"),
                appContext
            )
            TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(
                listOf(cleanResourceId, "file_pdf_$cleanResourceId"),
                appContext
            )
        } else {
            when (normalizedType) {
                "SYLLABUS_URL" -> SampleData.deleteWebUrlContent(cleanResourceId)
                "CA_EXTERNAL_URL" -> UniversalCurrentAffairsManager.removeCurrentAffairsWebsiteUrl(
                    cleanResourceId,
                    appContext
                )
                "CA_ARTICLE" -> SampleData.deleteCurrentAffairLocalOnly(cleanResourceId)
            }
            ContentFileRegistryEngine.addTombstones(listOf(cleanResourceId), appContext)
            TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(listOf(cleanResourceId), appContext)
        }

        // Remove stale references in SharedContentReferenceManager
        runCatching {
            val fileIdPrefix = when (normalizedType) {
                "PDF" -> "file_pdf_$cleanResourceId"
                "SYLLABUS_URL" -> "file_url_$cleanResourceId"
                "CA_EXTERNAL_URL" -> "file_ca_url_$cleanResourceId"
                "CA_ARTICLE" -> "file_ca_$cleanResourceId"
                else -> cleanResourceId
            }
            SharedContentReferenceManager.recordAuditLog(
                context = appContext,
                actionType = if (detachSharedOnly) "SHARED_REF_DETACHED" else "FILE_PERMANENTLY_DELETED",
                appId = cleanAppId,
                details = if (detachSharedOnly) {
                    "Detached shared reference '$fileName' ($cleanResourceId) from $cleanAppId. Preserved for: ${otherAppIds.joinToString(", ")}"
                } else {
                    "Permanently deleted '$fileName' ($normalizedType/$cleanResourceId); removed $deletedQuestionCount linked MCQ(s) and storage path(s): ${deletedStoragePaths.joinToString(", ").ifBlank { "metadata-only" }}"
                },
                fileId = fileIdPrefix
            )
        }

        // Bump live content version so student clients immediately drop deleted content
        runCatching {
            FirebaseSyncManager.bumpLiveContentVersion(
                appId = cleanAppId,
                section = "permanent_delete_${normalizedType.lowercase()}",
                contentKey = cleanResourceId,
                contentUrl = ""
            )
        }

        ContentFileRegistryEngine.notifyRegistryChanged()

        PermanentDeleteResult(
            resourceId = cleanResourceId,
            deletedStoragePaths = deletedStoragePaths,
            deletedQuestionCount = deletedQuestionCount,
            detachedSharedReferenceOnly = detachSharedOnly,
            storageCleanupWarnings = storageWarnings
        )
    }

    /**
     * Audits and permanently removes any legacy Trash documents (`apps/{appId}/trash`) and their
     * leftover Storage objects so previously soft-deleted records cannot remain orphaned.
     */
    suspend fun cleanupLegacyTrashRecords(appId: String): Int = withContext(Dispatchers.IO) {
        val (cleanAppId, _) = requireAuthorizedScope(appId)
        val db = FirebaseSyncManager.firestore
        val storage = FirebaseSyncManager.storage
        val trashCol = db.collection("apps").document(cleanAppId).collection("trash")
        var cleanedCount = 0

        while (true) {
            val snap = trashCol.limit(50).get().await()
            if (snap.isEmpty) break
            val batch = db.batch()
            for (doc in snap.documents) {
                val data = doc.data ?: emptyMap()
                val trashType = data.stringValue("fileType").uppercase()
                val bucket = if (trashType == "PDF") {
                    CloudflareR2Client.BUCKET_DOCUMENTS
                } else {
                    CloudflareR2Client.BUCKET_CONTENT
                }
                val trashPath = data.stringValue("trashStoragePath")
                if (trashPath.startsWith("trash/$cleanAppId/")) {
                    runCatching {
                        deleteStorageObjectFromBothProviders(bucket, storage, trashPath, cleanAppId)
                    }.onFailure { err ->
                        Log.w(TAG, "Legacy trash object cleanup warning for '$trashPath': ${err.message}")
                    }
                }
                val origId = data.stringValue("originalResourceId").ifBlank { doc.id }
                val fileName = data.stringValue("fileName")
                ContentFileRegistryEngine.addTombstones(
                    listOfNotNull(
                        origId.takeIf { it.isNotBlank() },
                        fileName.takeIf { it.isNotBlank() }
                    ),
                    SampleData.getAppContext()
                )
                batch.delete(doc.reference)
                cleanedCount++
            }
            batch.commit().await()
            if (snap.size() < 50) break
        }
        cleanedCount
    }

    /**
     * Authoritatively refreshes File Manager state from Firestore & cleans stale/legacy trash records.
     */
    suspend fun syncActiveContentAndCleanup(appIdFilter: String): String = withContext(Dispatchers.IO) {
        val appIds = if (appIdFilter.isBlank() || appIdFilter.equals("ALL", ignoreCase = true)) {
            SampleData.appsListState
                .map { TenantAuthManager.normalizeInternalAppId(it.id) }
                .filter { it.isNotBlank() && it != "ALL" }
                .distinct()
        } else {
            listOf(TenantAuthManager.normalizeInternalAppId(appIdFilter))
        }

        var cleanedLegacy = 0
        var removedStaleLocal = 0
        val appContext = SampleData.getAppContext()
        val db = FirebaseSyncManager.firestore

        for (targetApp in appIds) {
            runCatching {
                cleanedLegacy += cleanupLegacyTrashRecords(targetApp)
            }.onFailure { err ->
                Log.w(TAG, "Legacy trash audit skipped for '$targetApp': ${err.message}")
            }

            // Reconcile active PDFs in memory against Firestore authoritative docs
            val serverPdfIds = runCatching {
                db.collection("apps").document(targetApp)
                    .collection("pdf_documents")
                    .get().await()
                    .documents
                    .filter { doc ->
                        val status = doc.getString("status").orEmpty().uppercase()
                        status != "DELETED" && status != "TRASHED"
                    }
                    .map { it.id }
                    .toSet()
            }.getOrNull()

            if (serverPdfIds != null) {
                val stalePdfs = SampleData.pdfDocumentsState.toList().filter { pdf ->
                    TenantAuthManager.normalizeInternalAppId(pdf.appId) == targetApp &&
                        ContentFileRegistryEngine.isTombstoned(pdf.id, appContext)
                }
                stalePdfs.forEach { pdf ->
                    SampleData.removePdfDocumentFromLocalState(pdf.id)
                    removedStaleLocal++
                }
            }

            // Purge any tombstoned/deleted questions lingering in memory
            val staleQuestions = SampleData.questionsState.toList().filter { q ->
                TenantAuthManager.normalizeInternalAppId(q.appId) == targetApp &&
                    (!SampleData.isValidActiveQuestion(q, appContext))
            }
            if (staleQuestions.isNotEmpty()) {
                val staleIds = staleQuestions.map { it.id }.toSet()
                SampleData.questionsState.removeAll { it.id in staleIds }
                removedStaleLocal += staleIds.size
            }
        }

        ContentFileRegistryEngine.notifyRegistryChanged()
        buildString {
            append("Refreshed active files for ${appIds.size} app(s).")
            if (cleanedLegacy > 0) append(" Purged $cleanedLegacy legacy trash record(s).")
            if (removedStaleLocal > 0) append(" Cleared $removedStaleLocal stale local entry/entries.")
        }
    }

    private suspend fun deleteStorageObjectFromBothProviders(
        r2Bucket: String,
        storage: com.google.firebase.storage.FirebaseStorage,
        path: String,
        appId: String? = null
    ) {
        val failures = mutableListOf<Exception>()

        // Retry Cloudflare R2 deletion up to STORAGE_DELETE_MAX_ATTEMPTS with backoff
        var r2Deleted = false
        var lastR2Error: Exception? = null
        for (attempt in 1..STORAGE_DELETE_MAX_ATTEMPTS) {
            try {
                val deleted = CloudflareR2Client.deleteObject(r2Bucket, path, appId = appId)
                if (!deleted) {
                    throw IllegalStateException("Cloudflare R2 deletion was not confirmed.")
                }
                r2Deleted = true
                lastR2Error = null
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastR2Error = e
                if (attempt < STORAGE_DELETE_MAX_ATTEMPTS) {
                    delay(300L * attempt)
                }
            }
        }
        if (!r2Deleted && lastR2Error != null) {
            failures += lastR2Error
        }

        // Retry Firebase Storage deletion up to STORAGE_DELETE_MAX_ATTEMPTS with backoff
        var fbDone = false
        var lastFbError: Exception? = null
        for (attempt in 1..STORAGE_DELETE_MAX_ATTEMPTS) {
            try {
                val storageRef = storage.reference.child(path)
                storageRef.metadata.await()
                storageRef.delete().await()
                try {
                    storageRef.metadata.await()
                    throw IllegalStateException(
                        "Firebase Storage object '$path' still exists after deletion."
                    )
                } catch (verifyError: StorageException) {
                    val isMissing = verifyError.httpResultCode == 404 ||
                        verifyError.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND
                    if (!isMissing) throw verifyError
                }
                fbDone = true
                lastFbError = null
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val storageError = generateSequence(e as Throwable?) { it.cause }
                    .filterIsInstance<StorageException>()
                    .firstOrNull()
                val isMissing = storageError?.httpResultCode == 404 ||
                    storageError?.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND
                if (isMissing) {
                    fbDone = true
                    lastFbError = null
                    break
                }
                lastFbError = e
                if (attempt < STORAGE_DELETE_MAX_ATTEMPTS) {
                    delay(300L * attempt)
                }
            }
        }
        if (!fbDone && lastFbError != null) {
            failures += lastFbError
        }

        if (failures.isNotEmpty()) {
            val detail = failures.joinToString("; ") { it.message ?: it.javaClass.simpleName }
            val error = IllegalStateException(
                "Permanent storage deletion failed for '$path' after $STORAGE_DELETE_MAX_ATTEMPTS attempts: $detail",
                failures.first()
            )
            failures.drop(1).forEach { error.addSuppressed(it) }
            throw error
        }
    }

    suspend fun validateStagedJsonPackage(appId: String, storagePath: String) {
        withContext(Dispatchers.IO) {
            val (cleanAppId, tenantId) = requireAuthorizedScope(appId)
            val validatedPath = validateObjectPath(storagePath, cleanAppId, "JSON")
            inspectJsonPackage(cleanAppId, tenantId, validatedPath)
        }
    }

    suspend fun publishJsonPackage(packageInfo: JsonPackagePublication) {
        withContext(Dispatchers.IO) {
            val (cleanAppId, tenantId) = requireAuthorizedScope(packageInfo.appId)
            val cleanSubjectId = cleanId(packageInfo.subjectId, "subjectId")
            val cleanUnitId = if (packageInfo.unitId.isNotBlank()) cleanId(packageInfo.unitId, "unitId") else ""
            val cleanTopicId = if (packageInfo.topicId.isNotBlank()) cleanId(packageInfo.topicId, "topicId") else ""
            val cleanPackageId = cleanId(packageInfo.packageId, "packageId")
            val level = validateContentLevelAndScope(packageInfo.contentLevel, cleanSubjectId, cleanUnitId, cleanTopicId)
            if (cleanPackageId != packageId(cleanAppId, cleanSubjectId, cleanUnitId, cleanTopicId, level)) {
                throw IllegalArgumentException("The JSON package ID does not match the selected destination.")
            }

            val storagePath = validateObjectPath(packageInfo.storagePath, cleanAppId, "JSON")
            val inspection = inspectJsonPackage(cleanAppId, tenantId, storagePath)
            if (inspection.storageProvider != "cloudflare_r2") {
                throw IllegalStateException(
                    "JSON packages must be staged in Cloudflare R2 before publication."
                )
            }
            val uid = AdminSessionManager.getVerifiedFirebaseUid(resolveAppContext())
                .ifBlank { FirebaseSyncManager.auth.currentUser?.uid.orEmpty() }
            val nowMs = System.currentTimeMillis()
            val contentCdnUrl = CloudflareR2Client.buildContentCdnUrl(storagePath)
            val packageData = hashMapOf<String, Any>(
                "id" to cleanPackageId,
                "packageId" to cleanPackageId,
                "appId" to cleanAppId,
                "tenantId" to tenantId,
                "firebaseAuthTenantId" to tenantId,
                "subjectId" to cleanSubjectId,
                "subjectName" to packageInfo.subjectName.ifBlank { cleanSubjectId },
                "unitId" to cleanUnitId,
                "unitName" to packageInfo.unitName.ifBlank { cleanUnitId },
                "topicId" to cleanTopicId,
                "topicName" to packageInfo.topicName.ifBlank { cleanTopicId },
                "contentLevel" to level,
                "fileName" to packageInfo.fileName.ifBlank { File(storagePath).name },
                "fileSizeBytes" to inspection.fileSizeBytes,
                "questionCount" to inspection.questionCount,
                "storagePath" to storagePath,
                "contentCdnUrl" to contentCdnUrl,
                "storageProvider" to "cloudflare_r2",
                "r2Bucket" to "learning-app-content",
                "contentHash" to inspection.contentHash,
                "uploadedBy" to uid,
                "updatedAt" to nowMs,
                "status" to "ACTIVE"
            )

            val db = FirebaseSyncManager.firestore
            val storage = FirebaseSyncManager.storage
            val rootRef = db.collection("json_upload_packages").document(cleanPackageId)
            val appRef = db.collection("apps").document(cleanAppId)
                .collection("json_upload_packages").document(cleanPackageId)
            val rootSnap = rootRef.get().await()
            val appSnap = appRef.get().await()
            val previousSnap = if (appSnap.exists()) appSnap else rootSnap
            val previous = if (previousSnap.exists()) previousSnap.data else null
            val previousPath = previous?.stringValue("storagePath").orEmpty()

            val validatedPrevPath = if (previous != null && previousPath.isNotBlank() && previousPath != storagePath) {
                validateObjectPath(previousPath, cleanAppId, "JSON")
            } else {
                ""
            }

            val batch = db.batch()
            batch.set(rootRef, packageData)
            batch.set(appRef, packageData)
            try {
                batch.commit().await()
            } catch (e: Exception) {
                throw IllegalStateException("The JSON package could not be published: ${e.message}", e)
            }

            FirebaseSyncManager.bumpLiveContentVersion(
                appId = cleanAppId,
                section = "mcq_json_${level.lowercase()}",
                contentKey = storagePath,
                contentUrl = contentCdnUrl
            )

            // Permanently delete the superseded storage object (no Trash staging)
            if (validatedPrevPath.isNotBlank()) {
                runCatching {
                    deleteStorageObjectFromBothProviders(
                        CloudflareR2Client.BUCKET_CONTENT,
                        storage,
                        validatedPrevPath,
                        cleanAppId
                    )
                }.onFailure { e ->
                    Log.w(TAG, "Superseded JSON Storage cleanup warning for '$validatedPrevPath': ${e.message}")
                }
            }
        }
    }

    suspend fun discardStagedJsonPackage(appId: String, storagePath: String) {
        withContext(Dispatchers.IO) {
            val (cleanAppId, tenantId) = requireAuthorizedScope(appId)
            val validatedPath = validateObjectPath(storagePath, cleanAppId, "JSON")
            val db = FirebaseSyncManager.firestore
            val storage = FirebaseSyncManager.storage

            val rootMatches = db.collection("json_upload_packages")
                .whereEqualTo("storagePath", validatedPath).limit(1).get().await()
            val appMatches = db.collection("apps").document(cleanAppId)
                .collection("json_upload_packages")
                .whereEqualTo("storagePath", validatedPath).limit(1).get().await()
            if (!rootMatches.isEmpty || !appMatches.isEmpty) {
                return@withContext
            }

            val deletedFromR2 = runCatching {
                CloudflareR2Client.deleteObject(
                    CloudflareR2Client.BUCKET_CONTENT,
                    validatedPath,
                    appId = cleanAppId
                )
            }.getOrDefault(false)
            if (deletedFromR2) return@withContext

            val fileRef = storage.reference.child(validatedPath)
            val meta = try {
                fileRef.metadata.await()
            } catch (_: Exception) {
                return@withContext
            }
            val metaAppId = meta.getCustomMetadata("appId")
            val metaTenantId = meta.getCustomMetadata("tenantId")
            if (metaAppId != cleanAppId || metaTenantId != tenantId) {
                throw SecurityException("The staged JSON file does not match the authenticated app and tenant.")
            }
            fileRef.delete().await()
        }
    }

    suspend fun publishMultiAppContent(
        contentType: String,
        resourceId: String,
        targetAppIds: List<String>,
        payload: Map<String, Any?> = emptyMap(),
        action: String = "UPSERT"
    ): List<String> = withContext(Dispatchers.IO) {
        val cleanType = contentType.trim().uppercase()
        if (cleanType !in ALLOWED_MULTI_APP_CONTENT_TYPES) {
            throw IllegalArgumentException("Unsupported multi-app contentType '$cleanType'.")
        }
        val cleanResourceId = cleanId(resourceId, "resourceId")
        val cleanAction = action.trim().uppercase()
        if (cleanAction != "UPSERT" && cleanAction != "DELETE") {
            throw IllegalArgumentException("action must be UPSERT or DELETE.")
        }
        val normalizedTargets = targetAppIds
            .map { TenantAuthManager.normalizeInternalAppId(cleanId(it, "targetAppId")) }
            .filter { !it.equals("ALL", ignoreCase = true) }
            .distinct()
        if (normalizedTargets.isEmpty() || normalizedTargets.size > 100) {
            throw IllegalArgumentException("Between 1 and 100 concrete targetAppIds are required.")
        }

        val appContext = resolveAppContext()
        AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(
            context = appContext,
            appId = normalizedTargets.first()
        ).getOrElse { throw it }

        val db = FirebaseSyncManager.firestore
        val actualProjectId = try {
            FirebaseSyncManager.auth.app.options.projectId
        } catch (_: Exception) {
            null
        } ?: ""

        val resolvedConfigs = normalizedTargets.associateWith { targetId ->
            val snap = db.collection("tenant_auth_configs").document(targetId).get().await()
            val binding = TenantAuthManager.resolveBindingForAppId(targetId)
            val cfgAppId = snap.getString("internalAppTenantId") ?: binding.internalAppTenantId
            val cfgProject = snap.getString("firebaseProjectId") ?: binding.firebaseProjectId
            val cfgTenant = snap.getString("firebaseAuthTenantId")
                ?: snap.getString("tenantId")
                ?: binding.firebaseAuthTenantId
            if (cfgAppId != targetId || cfgProject != actualProjectId || cfgTenant.isBlank()) {
                throw SecurityException("Target app '$targetId' does not match Firebase project '$actualProjectId'.")
            }
            cfgTenant
        }

        val mapping = MULTI_APP_COLLECTIONS.getValue(cleanType)
        val nowMs = System.currentTimeMillis()
        val operations = mutableListOf<Triple<String, DocumentReference, Map<String, Any?>?>>()

        if (mapping.rootCol != null && cleanType != "MONTHLY_CURRENT_AFFAIRS") {
            val globalRecord = HashMap(payload).apply {
                put("id", cleanResourceId)
                put("updatedAt", nowMs)
            }
            operations += Triple(
                cleanAction,
                db.collection(mapping.rootCol).document(cleanResourceId),
                globalRecord
            )
            if (mapping.globalCol != null) {
                operations += Triple(
                    cleanAction,
                    db.collection("content").document("global").collection(mapping.globalCol).document(cleanResourceId),
                    globalRecord
                )
            }
            if (mapping.contentPrefix != null) {
                operations += Triple(
                    cleanAction,
                    db.collection("content").document("${mapping.contentPrefix}$cleanResourceId"),
                    globalRecord
                )
            }
        }

        normalizedTargets.forEach { targetId ->
            val appTenantId = resolvedConfigs.getValue(targetId)
            val docId = if (cleanType == "MONTHLY_CURRENT_AFFAIRS") "${cleanResourceId}_$targetId" else cleanResourceId
            val appRecord = HashMap(payload).apply {
                put("id", cleanResourceId)
                put("appId", targetId)
                put("tenantId", appTenantId)
                put("firebaseAuthTenantId", appTenantId)
                put("updatedAt", nowMs)
            }
            operations += Triple(
                cleanAction,
                db.collection("apps").document(targetId).collection(mapping.appSub).document(cleanResourceId),
                appRecord
            )
            if (cleanType == "MONTHLY_CURRENT_AFFAIRS") {
                operations += Triple(
                    cleanAction,
                    db.collection("monthly_current_affairs").document(docId),
                    appRecord
                )
                operations += Triple(
                    cleanAction,
                    db.collection("content").document("global").collection("monthly_current_affairs").document(docId),
                    appRecord
                )
                operations += Triple(
                    cleanAction,
                    db.collection("current_affairs_app_assignments").document(docId),
                    mapOf(
                        "month_id" to cleanResourceId,
                        "app_id" to targetId,
                        "mapped_app_ids" to normalizedTargets,
                        "status" to "PUBLISHED",
                        "updated_at" to nowMs
                    )
                )
            }
        }

        operations.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (opType, ref, data) ->
                if (opType == "DELETE") {
                    batch.delete(ref)
                } else if (data != null) {
                    batch.set(ref, data, SetOptions.merge())
                }
            }
            batch.commit().await()
        }

        normalizedTargets
    }

    private data class JsonInspectionResult(
        val fileSizeBytes: Long,
        val questionCount: Int,
        val contentHash: String,
        val storageProvider: String
    )

    private suspend fun inspectJsonPackage(
        appId: String,
        tenantId: String,
        storagePath: String
    ): JsonInspectionResult {
        val r2Meta = CloudflareR2Client.getObjectMeta(CloudflareR2Client.BUCKET_CONTENT, storagePath)

        if (r2Meta != null) {
            val sizeBytes = r2Meta.sizeBytes
            if (sizeBytes <= 0L || sizeBytes > MAX_JSON_PACKAGE_BYTES) {
                throw IllegalArgumentException("The JSON file is empty or exceeds the 50 MB limit.")
            }
            val metaAppId = r2Meta.customMetadata["appId"]
            if (!metaAppId.isNullOrBlank() && metaAppId != appId) {
                throw SecurityException("The staged JSON file does not match the authenticated app.")
            }
            val metaTenantId = r2Meta.customMetadata["tenantId"]
            if (!metaTenantId.isNullOrBlank() && metaTenantId != tenantId) {
                throw SecurityException("The staged JSON file does not match the authenticated tenant.")
            }
            val rawText = CloudflareR2Client.fetchContentJsonText(storagePath)
                .removePrefix("\uFEFF")
                .trim()
            if (rawText.isBlank()) {
                throw IllegalArgumentException("The JSON package is empty.")
            }
            val root = JSONTokener(rawText).nextValue()
            val questionCount = countAndValidateJsonQuestions(root)
            val hash = sha256Hex(rawText)
            return JsonInspectionResult(
                fileSizeBytes = sizeBytes,
                questionCount = questionCount,
                contentHash = hash,
                storageProvider = "cloudflare_r2"
            )
        }

        // Legacy fallback for older Firebase Storage packages
        val fileRef = FirebaseSyncManager.storage.reference.child(storagePath)
        val meta = fileRef.metadata.await()
        val sizeBytes = meta.sizeBytes
        if (sizeBytes <= 0L || sizeBytes > MAX_JSON_PACKAGE_BYTES) {
            throw IllegalArgumentException("The JSON file is empty or exceeds the 50 MB limit.")
        }
        val metaAppId = meta.getCustomMetadata("appId")
        val metaTenantId = meta.getCustomMetadata("tenantId")
        if (metaAppId != appId || metaTenantId != tenantId) {
            throw SecurityException("The staged JSON file does not match the authenticated app and tenant.")
        }
        if (meta.contentType != "application/json") {
            throw IllegalArgumentException("The staged file is not an application/json object.")
        }

        val appContext = resolveAppContext()
        val tempFile = File.createTempFile("json_pkg_inspect_", ".json", appContext.cacheDir)
        return try {
            fileRef.getFile(tempFile).await()
            val rawText = tempFile.readText(Charsets.UTF_8).removePrefix("\uFEFF").trim()
            if (rawText.isBlank()) {
                throw IllegalArgumentException("The JSON package is empty.")
            }
            val root = JSONTokener(rawText).nextValue()
            val questionCount = countAndValidateJsonQuestions(root)
            val hash = sha256Hex(rawText)
            JsonInspectionResult(
                fileSizeBytes = sizeBytes,
                questionCount = questionCount,
                contentHash = hash,
                storageProvider = "firebase_storage"
            )
        } finally {
            tempFile.delete()
        }
    }

    internal fun countAndValidateJsonQuestions(root: Any?): Int {
        var total = 0
        var invalidCount = 0
        val questionKeys = listOf("questionText", "question_text", "question", "q")
        val answerKeys = listOf(
            "correctOption",
            "correct_option",
            "correctAnswer",
            "correct_answer",
            "answer",
            "right_answer",
            "correct"
        )

        fun visit(node: Any?) {
            when (node) {
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        visit(node.opt(i))
                    }
                }
                is JSONObject -> {
                    val qKey = questionKeys.firstOrNull { key ->
                        node.has(key) && node.opt(key) is String
                    }
                    if (qKey != null) {
                        val questionText = node.optString(qKey, "").trim()
                        val optionsVal = node.opt("options")
                        val hasOptions = when {
                            optionsVal is JSONArray -> optionsVal.length() >= 2
                            optionsVal is JSONObject -> optionsVal.length() >= 2
                            else -> listOf("a", "b").all { k ->
                                (node.opt(k) as? String) != null ||
                                    (node.opt("option${k.uppercase()}") as? String) != null ||
                                    (node.opt("option_$k") as? String) != null
                            }
                        }
                        val hasAnswer = answerKeys.any { key ->
                            if (!node.has(key) || node.isNull(key)) false
                            else node.opt(key)?.toString()?.trim()?.isNotEmpty() == true
                        }
                        total++
                        if (questionText.isEmpty() || !hasOptions || !hasAnswer) {
                            invalidCount++
                        }
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        visit(node.opt(key))
                    }
                }
            }
        }

        visit(root)
        if (total == 0) {
            throw IllegalArgumentException("The JSON package contains no recognizable MCQs.")
        }
        if (invalidCount > 0) {
            throw IllegalArgumentException("The JSON package contains MCQs missing question text, options, or an answer.")
        }
        return total
    }

    private suspend fun resolveDestinationNames(
        appId: String,
        subjectId: String,
        unitId: String,
        topicId: String
    ): Triple<String, String, String> {
        if (subjectId.isBlank()) return Triple("", "", "")
        val db = FirebaseSyncManager.firestore
        val appSubjectSnap = db.collection("apps").document(appId)
            .collection("syllabus").document(subjectId).get().await()
        val subjectSnap = if (appSubjectSnap.exists()) {
            appSubjectSnap
        } else {
            db.collection("syllabus_subjects").document(subjectId).get().await()
        }
        if (!subjectSnap.exists()) return Triple(subjectId, unitId, topicId)

        val subjectName = subjectSnap.getString("name")?.takeIf { it.isNotBlank() } ?: subjectId
        val units = subjectSnap.get("units") as? List<*> ?: emptyList<Any>()
        val unitMap = units.mapNotNull { it as? Map<*, *> }
            .firstOrNull { it["id"]?.toString() == unitId }
        val unitName = unitMap?.get("name")?.toString()?.takeIf { it.isNotBlank() } ?: unitId
        val topics = unitMap?.get("topics") as? List<*> ?: emptyList<Any>()
        val topicMap = topics.mapNotNull { it as? Map<*, *> }
            .firstOrNull { it["id"]?.toString() == topicId }
        val topicName = topicMap?.get("name")?.toString()?.takeIf { it.isNotBlank() } ?: topicId
        return Triple(subjectName, unitName, topicName)
    }

    private fun resourceRefs(appId: String, fileType: String, resourceId: String): List<DocumentReference> {
        val db = FirebaseSyncManager.firestore
        return when (fileType) {
            "PDF" -> listOf(
                db.collection("pdf_documents").document(resourceId),
                db.collection("apps").document(appId).collection("pdf_documents").document(resourceId)
            )
            "JSON" -> listOf(
                db.collection("json_upload_packages").document(resourceId),
                db.collection("apps").document(appId).collection("json_upload_packages").document(resourceId)
            )
            "SYLLABUS_URL" -> listOf(
                db.collection("apps").document(appId).collection("web_url_contents").document(resourceId)
            )
            "CA_EXTERNAL_URL" -> listOf(
                db.collection("universal_ca_web_urls").document(resourceId)
            )
            "CA_ARTICLE" -> listOf(
                db.collection("apps").document(appId).collection("current_affairs_articles").document(resourceId)
            )
            else -> throw IllegalArgumentException("Unsupported file type '$fileType'.")
        }
    }

    private fun allowedObjectPrefix(appId: String, fileType: String): String =
        if (fileType == "PDF") "pdf_documents/$appId/" else "json_packages/$appId/"

    private fun validateObjectPath(storagePath: String, appId: String, fileType: String): String {
        val clean = cleanStoragePath(storagePath)
        val expectedPrefix = allowedObjectPrefix(appId, fileType)
        if (!clean.startsWith(expectedPrefix)) {
            throw SecurityException("The Storage object does not belong to app '$appId'.")
        }
        return clean
    }

    private fun validateContentLevelAndScope(
        contentLevel: String,
        subjectId: String,
        unitId: String,
        topicId: String
    ): String {
        val level = contentLevel.trim().uppercase()
        if (level !in setOf("SUBJECT", "UNIT", "TOPIC")) {
            throw IllegalArgumentException("Invalid JSON destination level '$contentLevel'.")
        }
        val valid = when (level) {
            "SUBJECT" -> subjectId.isNotBlank() && unitId.isBlank() && topicId.isBlank()
            "UNIT" -> subjectId.isNotBlank() && unitId.isNotBlank() && topicId.isBlank()
            "TOPIC" -> subjectId.isNotBlank() && unitId.isNotBlank() && topicId.isNotBlank()
            else -> false
        }
        if (!valid) {
            throw IllegalArgumentException("The selected destination IDs do not match level '$level'.")
        }
        return level
    }

    private fun cleanId(value: String, label: String): String {
        val clean = value.trim()
        if (clean.isBlank() || clean.contains("/") || clean == "." || clean == "..") {
            throw IllegalArgumentException("$label is required and must be a single path segment.")
        }
        return clean
    }

    private fun cleanStoragePath(value: String): String {
        val clean = value.trim()
        if (clean.isBlank() ||
            clean.startsWith("/") ||
            clean.contains("\\") ||
            clean.split("/").any { it == "." || it == ".." }
        ) {
            throw IllegalArgumentException("Invalid Storage path.")
        }
        return clean
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun Map<*, *>.stringValue(key: String): String =
        this[key]?.toString().orEmpty()

    private fun Map<*, *>.longValue(key: String): Long =
        (this[key] as? Number)?.toLong() ?: 0L
}
