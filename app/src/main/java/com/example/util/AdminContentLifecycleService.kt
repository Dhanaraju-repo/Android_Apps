package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.SampleData
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.StorageReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class AdminTrashEntry(
    val id: String,
    val appId: String,
    val fileType: String,
    val fileName: String,
    val title: String,
    val subjectId: String,
    val subjectName: String,
    val unitId: String,
    val unitName: String,
    val topicId: String,
    val topicName: String,
    val fileSizeBytes: Long,
    val deletedAtMs: Long,
    val cleanupPending: Boolean
) {
    val destinationLabel: String
        get() = listOf(subjectName, unitName, topicName)
            .filter { it.isNotBlank() }
            .joinToString(" → ")
}

data class AdminTrashPage(
    val entries: List<AdminTrashEntry>,
    val nextCursor: String?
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
 * Replaces Blaze-only Cloud Functions callables with direct client SDK operations against
 * Firestore (`FirebaseSyncManager.firestore`) and Firebase Storage (`FirebaseSyncManager.storage`),
 * gated by [AdminFirebaseAuthManager.requireAuthorizedCloudAdmin] and enforced server-side by
 * deployment Security Rules (`authorizedAdminUid()`).
 */
object AdminContentLifecycleService {
    private const val TAG = "AdminContentLifecycle"
    private const val MAX_JSON_PACKAGE_BYTES = 50L * 1024L * 1024L
    private const val MAX_TRASH_PAGE_SIZE = 50
    private val ALLOWED_MULTI_APP_CONTENT_TYPES = setOf(
        "POSTER",
        "WALLPAPER",
        "CARD_IMAGE",
        "CAROUSEL_ITEM",
        "SYLLABUS_SUBJECT",
        "MONTHLY_CURRENT_AFFAIRS"
    )
    private val METADATA_ONLY_TRASH_TYPES = setOf(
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

    private suspend fun requireAuthorizedScope(appId: String): Pair<String, String> {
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

    suspend fun listTrash(
        appId: String,
        search: String = "",
        cursor: String? = null,
        pageSize: Int = 25
    ): AdminTrashPage = withContext(Dispatchers.IO) {
        val (cleanAppId, _) = requireAuthorizedScope(appId)
        val clampedSize = pageSize.coerceIn(1, MAX_TRASH_PAGE_SIZE)
        val normalizedSearch = search.trim().lowercase().take(80)
        val trashCol = FirebaseSyncManager.firestore
            .collection("apps")
            .document(cleanAppId)
            .collection("trash")

        var query: Query = if (normalizedSearch.isNotBlank()) {
            trashCol.orderBy("fileNameLower")
                .startAt(normalizedSearch)
                .endAt("$normalizedSearch\uf8ff")
        } else {
            trashCol.orderBy("deletedAtMs", Query.Direction.DESCENDING)
        }

        val cleanCursor = cursor?.trim()?.takeIf { it.isNotBlank() }
        if (cleanCursor != null) {
            val cursorId = cleanId(cleanCursor, "cursor")
            val cursorSnap = trashCol.document(cursorId).get().await()
            if (cursorSnap.exists()) {
                query = query.startAfter(cursorSnap)
            }
        }

        val snapshot = query.limit((clampedSize + 1).toLong()).get().await()
        val hasMore = snapshot.documents.size > clampedSize
        val pageDocs = snapshot.documents.take(clampedSize)
        AdminTrashPage(
            entries = pageDocs.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                if (data.stringValue("appId") != cleanAppId) return@mapNotNull null
                AdminTrashEntry(
                    id = doc.id,
                    appId = data.stringValue("appId"),
                    fileType = data.stringValue("fileType"),
                    fileName = data.stringValue("fileName"),
                    title = data.stringValue("title"),
                    subjectId = data.stringValue("subjectId"),
                    subjectName = data.stringValue("subjectName"),
                    unitId = data.stringValue("unitId"),
                    unitName = data.stringValue("unitName"),
                    topicId = data.stringValue("topicId"),
                    topicName = data.stringValue("topicName"),
                    fileSizeBytes = data.longValue("fileSizeBytes"),
                    deletedAtMs = data.longValue("deletedAtMs"),
                    cleanupPending = data["cleanupPending"] == true
                )
            },
            nextCursor = if (hasMore && pageDocs.isNotEmpty()) pageDocs.last().id else null
        )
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

    suspend fun moveFileToTrash(
        appId: String,
        fileType: String,
        resourceId: String
    ): String = withContext(Dispatchers.IO) {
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
        if (allExistingRecords.isEmpty()) {
            throw NoSuchElementException("The file reference '$cleanResourceId' was not found.")
        }
        val primary = allExistingRecords.firstOrNull { it.first.startsWith("apps/$cleanAppId/") }
            ?: allExistingRecords.first()
        val source = primary.second
        val sourceAppId = source.stringValue("appId")
        val isMetadataOnly = normalizedType in METADATA_ONLY_TRASH_TYPES
        if (sourceAppId != cleanAppId &&
            !(isMetadataOnly && sourceAppId.equals("ALL", ignoreCase = true))
        ) {
            throw SecurityException("The file reference belongs to a different app.")
        }
        val sourceTenant = source.stringValue("firebaseAuthTenantId").ifBlank { source.stringValue("tenantId") }
        if (sourceTenant.isNotBlank() && sourceTenant != tenantId) {
            throw SecurityException("Cross-tenant file operation rejected.")
        }
        val storagePath = if (isMetadataOnly) {
            source.stringValue("storagePath")
        } else {
            validateObjectPath(source.stringValue("storagePath"), cleanAppId, normalizedType)
        }
        val sharedReferenceOnly = normalizedType == "JSON" && storagePath.isNotBlank() &&
            db.collection("json_upload_packages")
                .whereEqualTo("storagePath", storagePath)
                .get()
                .await()
                .documents
                .map { it.getString("appId").orEmpty() }
                .any {
                    it.isNotBlank() && !it.equals(cleanAppId, ignoreCase = true)
                }
        val refsToDelete = if (sharedReferenceOnly) {
            refs.filter { it.path.startsWith("apps/$cleanAppId/") }
        } else {
            refs
        }
        val existingRecords = allExistingRecords.filter { (path, _) ->
            refsToDelete.any { it.path == path }
        }
        if (existingRecords.isEmpty()) {
            throw NoSuchElementException("The app-specific file reference '$cleanResourceId' was not found.")
        }
        val r2Bucket = if (normalizedType == "PDF") CloudflareR2Client.BUCKET_DOCUMENTS else CloudflareR2Client.BUCKET_CONTENT
        val r2Meta = if (isMetadataOnly || storagePath.isBlank()) null else {
            runCatching { CloudflareR2Client.getObjectMeta(r2Bucket, storagePath) }.getOrNull()
        }
        val isCloudflareObject = !isMetadataOnly && (r2Meta != null ||
            source.stringValue("storageProvider").equals("cloudflare_r2", ignoreCase = true) ||
            CloudflareR2Client.isCloudflareDocumentUrl(source.stringValue("pdfUrl")) ||
            CloudflareR2Client.isCloudflareContentUrl(source.stringValue("contentCdnUrl")))

        val trashRef = db.collection("apps").document(cleanAppId).collection("trash").document()
        val fileName = source.stringValue("fileName")
            .ifBlank { source.stringValue("originalFileName") }
            .ifBlank { source.stringValue("title") }
            .ifBlank { File(storagePath).name }
        val trashStoragePath = if (isMetadataOnly) "" else {
            makeTrashStoragePath(cleanAppId, trashRef.id, fileName)
        }
        val trashedQuestionIds = if (normalizedType == "JSON") {
            val questionIds = LinkedHashSet<String>()
            try {
                val batchSnap = db.collection("apps").document(cleanAppId)
                    .collection("questions")
                    .whereEqualTo("importBatchId", cleanResourceId)
                    .get()
                    .await()
                batchSnap.documents.forEach { questionIds.add(it.id) }
                if (fileName.isNotBlank()) {
                    val sourceSnap = db.collection("apps").document(cleanAppId)
                        .collection("questions")
                        .whereEqualTo("source", fileName)
                        .get()
                        .await()
                    sourceSnap.documents.forEach { questionIds.add(it.id) }
                }
            } catch (e: Exception) {
                throw IllegalStateException(
                    "Could not snapshot JSON questions before moving the file to Trash.",
                    e
                )
            }
            questionIds.toList()
        } else {
            emptyList()
        }

        var resolvedSizeBytes = source.longValue("fileSizeBytes")
        var resolvedMd5Hash = ""

        if (isMetadataOnly || sharedReferenceOnly) {
            resolvedSizeBytes = source.longValue("fileSizeBytes")
        } else if (isCloudflareObject && r2Meta != null) {
            val copied = CloudflareR2Client.copyObject(r2Bucket, storagePath, trashStoragePath)
            if (!copied) {
                throw IllegalStateException("Failed to copy Cloudflare R2 file to Trash.")
            }
            if (resolvedSizeBytes <= 0L) resolvedSizeBytes = r2Meta.sizeBytes
            resolvedMd5Hash = r2Meta.etag
        } else if (isCloudflareObject && r2Meta == null) {
            // R2 object already missing — proceed with metadata-only cleanup (idempotent)
            android.util.Log.w(TAG, "R2 object missing at '$storagePath'; proceeding with metadata-only trash cleanup.")
        } else {
            val sourceRef = storage.reference.child(storagePath)
            val sourceMeta = try {
                sourceRef.metadata.await()
            } catch (e: Exception) {
                throw IllegalStateException("The referenced Storage file is missing or inaccessible at '$storagePath'.", e)
            }
            val trashStorageRef = storage.reference.child(trashStoragePath)
            val destContentType = sourceMeta.contentType?.takeIf { it.isNotBlank() }
                ?: if (normalizedType == "PDF") "application/pdf" else "application/json"
            copyStorageObject(
                sourceRef = sourceRef,
                destRef = trashStorageRef,
                contentType = destContentType,
                appId = cleanAppId,
                tenantId = tenantId
            )
            if (resolvedSizeBytes <= 0L) resolvedSizeBytes = sourceMeta.sizeBytes
            resolvedMd5Hash = sourceMeta.md5Hash.orEmpty()
        }

        val destNames = resolveDestinationNames(
            appId = cleanAppId,
            subjectId = source.stringValue("subjectId"),
            unitId = source.stringValue("unitId"),
            topicId = source.stringValue("topicId")
        )
        val nowMs = System.currentTimeMillis()
        val serializedOriginalRecords = existingRecords.map { (path, data) ->
            mapOf("path" to path, "data" to data)
        }
        val trashRecord = hashMapOf<String, Any>(
            "id" to trashRef.id,
            "appId" to cleanAppId,
            "tenantId" to tenantId,
            "fileType" to normalizedType,
            "fileName" to fileName,
            "fileNameLower" to fileName.lowercase(),
            "title" to source.stringValue("title").ifBlank { fileName },
            "subjectId" to source.stringValue("subjectId"),
            "subjectName" to source.stringValue("subjectName").ifBlank { destNames.first },
            "unitId" to source.stringValue("unitId"),
            "unitName" to source.stringValue("unitName").ifBlank { destNames.second },
            "topicId" to source.stringValue("topicId"),
            "topicName" to source.stringValue("topicName").ifBlank { destNames.third },
            "fileSizeBytes" to resolvedSizeBytes,
            "originalStoragePath" to storagePath,
            "originalMd5Hash" to resolvedMd5Hash,
            "trashStoragePath" to trashStoragePath,
            "storageProvider" to if (isMetadataOnly) "metadata_only" else {
                if (isCloudflareObject) "cloudflare_r2" else "firebase_storage"
            },
            "metadataOnly" to isMetadataOnly,
            "sharedReferenceOnly" to sharedReferenceOnly,
            "originalResourceId" to cleanResourceId,
            "trashedQuestionIds" to trashedQuestionIds,
            "originalRecords" to serializedOriginalRecords,
            "deletedAt" to FieldValue.serverTimestamp(),
            "deletedAtMs" to nowMs,
            "cleanupPending" to false
        )

        try {
            val batch = db.batch()
            batch.set(trashRef, trashRecord)
            refsToDelete.forEach { batch.delete(it) }
            batch.commit().await()
        } catch (e: Exception) {
            try {
                if (isMetadataOnly || sharedReferenceOnly) {
                    Unit
                } else if (isCloudflareObject) {
                    CloudflareR2Client.deleteObject(r2Bucket, trashStoragePath)
                } else {
                    storage.reference.child(trashStoragePath).delete().await()
                }
            } catch (cleanupEx: Exception) {
                Log.w(TAG, "Failed to clean up Trash copy after Firestore batch error", cleanupEx)
            }
            throw IllegalStateException("The file could not be moved to Trash: ${e.message}", e)
        }

        try {
            if (isMetadataOnly || sharedReferenceOnly) {
                Unit
            } else if (isCloudflareObject) {
                CloudflareR2Client.deleteObject(r2Bucket, storagePath)
            } else {
                storage.reference.child(storagePath).delete().await()
            }
        } catch (deleteEx: Exception) {
            val rollback = db.batch()
            existingRecords.forEach { (path, data) -> rollback.set(db.document(path), data) }
            rollback.delete(trashRef)
            try {
                rollback.commit().await()
                if (isCloudflareObject) {
                    CloudflareR2Client.deleteObject(r2Bucket, trashStoragePath)
                } else {
                    storage.reference.child(trashStoragePath).delete().await()
                }
            } catch (rbEx: Exception) {
                Log.e(TAG, "Trash move rollback failed; manual repair may be needed.", rbEx)
            }
            throw IllegalStateException("The original Storage object could not be removed during Trash move.", deleteEx)
        }

        if (normalizedType == "PDF") {
            SampleData.removePdfDocumentFromLocalState(cleanResourceId)
        } else if (normalizedType == "JSON") {
            TranslationHierarchyInventoryEngine.purgeDeletedFileCascade(
                appId = cleanAppId,
                fileId = cleanResourceId,
                fileName = fileName,
                batchId = cleanResourceId,
                context = SampleData.getAppContext()
            )
        } else when (normalizedType) {
            "SYLLABUS_URL" -> {
                SampleData.deleteWebUrlContent(cleanResourceId)
                TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(
                    listOf(cleanResourceId),
                    SampleData.getAppContext()
                )
            }
            "CA_EXTERNAL_URL" -> {
                UniversalCurrentAffairsManager.removeCurrentAffairsWebsiteUrl(
                    cleanResourceId,
                    SampleData.getAppContext()
                )
                TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(
                    listOf(cleanResourceId),
                    SampleData.getAppContext()
                )
            }
            "CA_ARTICLE" -> {
                SampleData.deleteCurrentAffairLocalOnly(cleanResourceId)
                TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(
                    listOf(cleanResourceId),
                    SampleData.getAppContext()
                )
            }
        }

        trashRef.id
    }

    suspend fun restoreFromTrash(appId: String, trashId: String) {
        withContext(Dispatchers.IO) {
            val (cleanAppId, tenantId) = requireAuthorizedScope(appId)
            val cleanTrashId = cleanId(trashId, "trashId")
            val db = FirebaseSyncManager.firestore
            val storage = FirebaseSyncManager.storage

            val trashRef = db.collection("apps").document(cleanAppId)
                .collection("trash").document(cleanTrashId)
            val trashSnap = trashRef.get().await()
            if (!trashSnap.exists()) {
                throw NoSuchElementException("The Trash item no longer exists.")
            }
            val trash = trashSnap.data ?: emptyMap()
            if (trash.stringValue("appId") != cleanAppId ||
                trash.stringValue("tenantId") != tenantId
            ) {
                throw SecurityException("Cross-tenant Trash restore rejected.")
            }

            val fileType = trash.stringValue("fileType").uppercase()
            val isMetadataOnly = trash["metadataOnly"] == true ||
                fileType in METADATA_ONLY_TRASH_TYPES
            val originalStoragePath = if (isMetadataOnly) {
                trash.stringValue("originalStoragePath")
            } else {
                validateObjectPath(
                    trash.stringValue("originalStoragePath"),
                    cleanAppId,
                    fileType
                )
            }
            val trashStoragePath = if (isMetadataOnly) "" else {
                cleanStoragePath(trash.stringValue("trashStoragePath"))
            }
            if (!isMetadataOnly && !trashStoragePath.startsWith("trash/$cleanAppId/$cleanTrashId/")) {
                throw SecurityException("The Trash Storage object is outside the app scope.")
            }

            @Suppress("UNCHECKED_CAST")
            val originalRecords = (trash["originalRecords"] as? List<*>)
                ?.mapNotNull { it as? Map<String, Any?> }
                ?: emptyList()
            if (originalRecords.isEmpty() || originalRecords.any { rec ->
                    !validateOriginalRecordPath(cleanAppId, rec["path"] as? String, fileType)
                }
            ) {
                throw IllegalStateException("Original file references are incomplete or invalid.")
            }

            val recordRefs = originalRecords.map { db.document(it["path"].toString()) }
            val currentSnaps = recordRefs.map { it.get().await() }
            if (currentSnaps.any { it.exists() }) {
                throw IllegalStateException("A file already occupies the original location. Move it to Trash before restoring this version.")
            }

            val r2Bucket = if (fileType == "PDF") CloudflareR2Client.BUCKET_DOCUMENTS else CloudflareR2Client.BUCKET_CONTENT
            val isCloudflareTrash = !isMetadataOnly && (
                trash.stringValue("storageProvider").equals("cloudflare_r2", ignoreCase = true) ||
                    runCatching {
                        CloudflareR2Client.getObjectMeta(r2Bucket, trashStoragePath) != null
                    }.getOrDefault(false)
                )

            if (isMetadataOnly) {
                Unit
            } else if (isCloudflareTrash) {
                val copied = CloudflareR2Client.copyObject(r2Bucket, trashStoragePath, originalStoragePath)
                if (!copied) {
                    throw IllegalStateException("Failed to restore Cloudflare R2 object from Trash.")
                }
            } else {
                val destRef = storage.reference.child(originalStoragePath)
                val trashStorageRef = storage.reference.child(trashStoragePath)
                val destExistingMeta = try {
                    destRef.metadata.await()
                } catch (_: Exception) {
                    null
                }
                if (destExistingMeta != null) {
                    val cleanupPending = trash["cleanupPending"] == true
                    val origMd5 = trash.stringValue("originalMd5Hash")
                    if (!cleanupPending || origMd5.isBlank() || destExistingMeta.md5Hash != origMd5) {
                        throw IllegalStateException("The original Storage path is already occupied.")
                    }
                } else {
                    val destContentType = if (fileType == "PDF") "application/pdf" else "application/json"
                    copyStorageObject(
                        sourceRef = trashStorageRef,
                        destRef = destRef,
                        contentType = destContentType,
                        appId = cleanAppId,
                        tenantId = tenantId
                    )
                }
            }

            val batch = db.batch()
            originalRecords.forEachIndexed { index, rec ->
                @Suppress("UNCHECKED_CAST")
                val dataMap = rec["data"] as? Map<String, Any?> ?: emptyMap()
                batch.set(recordRefs[index], dataMap)
            }
            batch.delete(trashRef)
            try {
                batch.commit().await()
                try {
                    if (!isMetadataOnly && isCloudflareTrash) {
                        CloudflareR2Client.deleteObject(r2Bucket, trashStoragePath)
                    } else if (!isMetadataOnly) {
                        storage.reference.child(trashStoragePath).delete().await()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Restored metadata but could not remove Trash storage object '$trashStoragePath'", e)
                }
                if (fileType == "JSON") {
                    val origId = trash.stringValue("originalResourceId").ifBlank { trash.stringValue("id") }
                    val restoredFileName = trash.stringValue("fileName").ifBlank { trash.stringValue("title") }
                    val questionIds = (trash["trashedQuestionIds"] as? List<*>)
                        ?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
                        .orEmpty()
                    ContentFileRegistryEngine.clearTombstonesForIds(
                        (listOf(origId, restoredFileName) + questionIds).filter { it.isNotBlank() },
                        SampleData.getAppContext()
                    )
                } else if (isMetadataOnly) {
                    ContentFileRegistryEngine.clearTombstonesForIds(
                        listOf(
                            trash.stringValue("originalResourceId"),
                            trash.stringValue("fileName"),
                            trash.stringValue("title")
                        ).filter { it.isNotBlank() },
                        SampleData.getAppContext()
                    )
                }
            } catch (e: Exception) {
                val rollback = db.batch()
                recordRefs.forEach { rollback.delete(it) }
                rollback.set(trashRef, trash)
                try {
                    rollback.commit().await()
                    if (!isMetadataOnly && isCloudflareTrash) {
                        CloudflareR2Client.deleteObject(r2Bucket, originalStoragePath)
                    } else if (!isMetadataOnly) {
                        storage.reference.child(originalStoragePath).delete().await()
                    }
                } catch (rbEx: Exception) {
                    Log.e(TAG, "Trash restore rollback failed; manual repair required.", rbEx)
                }
                throw IllegalStateException("The file could not be restored; its Trash entry was retained.", e)
            }
        }
    }

    suspend fun permanentlyDeleteFromTrash(appId: String, trashId: String, confirmationText: String) {
        withContext(Dispatchers.IO) {
            val (cleanAppId, tenantId) = requireAuthorizedScope(appId)
            if (confirmationText != "DELETE") {
                throw IllegalArgumentException("Explicit DELETE confirmation is required.")
            }
            val cleanTrashId = cleanId(trashId, "trashId")
            val db = FirebaseSyncManager.firestore
            val storage = FirebaseSyncManager.storage

            val trashRef = db.collection("apps").document(cleanAppId)
                .collection("trash").document(cleanTrashId)
            val snapshot = trashRef.get().await()
            if (!snapshot.exists()) return@withContext

            val trash = snapshot.data ?: emptyMap()
            if (trash.stringValue("appId") != cleanAppId ||
                trash.stringValue("tenantId") != tenantId
            ) {
                throw SecurityException("Cross-tenant Trash purge rejected.")
            }

            trashRef.set(
                mapOf(
                    "purgeState" to "PURGING",
                    "purgeStartedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            val trashFileType = trash.stringValue("fileType").uppercase()
            val r2Bucket = if (trashFileType == "PDF") CloudflareR2Client.BUCKET_DOCUMENTS else CloudflareR2Client.BUCKET_CONTENT
            val isMetadataOnly = trash["metadataOnly"] == true ||
                trashFileType in METADATA_ONLY_TRASH_TYPES
            val sharedReferenceOnly = trash["sharedReferenceOnly"] == true
            val trashStoragePath = if (isMetadataOnly) "" else {
                cleanStoragePath(trash.stringValue("trashStoragePath"))
            }
            if (!isMetadataOnly && !trashStoragePath.startsWith("trash/$cleanAppId/$cleanTrashId/")) {
                throw SecurityException("The Trash Storage object is outside the app scope.")
            }
            if (trashFileType != "JSON" && trashFileType != "PDF" && !isMetadataOnly) {
                throw IllegalStateException("Unsupported Trash file type '$trashFileType'.")
            }

            if (!isMetadataOnly && !sharedReferenceOnly &&
                trash["cleanupPending"] == true &&
                trash.stringValue("originalStoragePath").isNotBlank()
            ) {
                val origPath = validateObjectPath(trash.stringValue("originalStoragePath"), cleanAppId, trashFileType)
                val refs = resourceRefs(cleanAppId, trashFileType, trash.stringValue("id").ifBlank { cleanTrashId })
                val (rootMatches, appMatches) = coroutineScope {
                    val rootQuery = async { refs[0].parent.whereEqualTo("storagePath", origPath).limit(1).get().await() }
                    val appQuery = async { refs[1].parent.whereEqualTo("storagePath", origPath).limit(1).get().await() }
                    rootQuery.await() to appQuery.await()
                }
                if (!rootMatches.isEmpty || !appMatches.isEmpty) {
                    throw IllegalStateException("The original Storage object is still referenced and cannot be purged.")
                }
                deleteStorageObjectFromBothProviders(r2Bucket, storage, origPath)
            }

            if (!isMetadataOnly) {
                deleteStorageObjectFromBothProviders(r2Bucket, storage, trashStoragePath)
            }

            if (trashFileType == "JSON") {
                val originalResourceId = trash.stringValue("originalResourceId")
                    .ifBlank { trash.stringValue("id") }
                    .ifBlank { cleanTrashId }
                val deletedFileName = trash.stringValue("fileName")
                    .ifBlank { trash.stringValue("title") }

                val firestoreQuestionIds = LinkedHashSet<String>()
                try {
                    val batchSnap = db.collection("apps").document(cleanAppId)
                        .collection("questions")
                        .whereEqualTo("importBatchId", originalResourceId)
                        .get()
                        .await()
                    batchSnap.documents.forEach { firestoreQuestionIds.add(it.id) }
                } catch (e: Exception) {
                    throw IllegalStateException(
                        "Could not inspect JSON questions before permanent deletion.",
                        e
                    )
                }
                if (deletedFileName.isNotBlank()) {
                    try {
                        val sourceSnap = db.collection("apps").document(cleanAppId)
                            .collection("questions")
                            .whereEqualTo("source", deletedFileName)
                            .get()
                            .await()
                        sourceSnap.documents.forEach { firestoreQuestionIds.add(it.id) }
                    } catch (e: Exception) {
                        throw IllegalStateException(
                            "Could not inspect JSON question sources before permanent deletion.",
                            e
                        )
                    }
                }
                SampleData.questionsState.forEach { q ->
                    if (TenantAuthManager.normalizeInternalAppId(q.appId) == cleanAppId && (
                            q.importBatchId?.trim().equals(originalResourceId, ignoreCase = true) ||
                                (deletedFileName.isNotBlank() && q.source?.trim().equals(deletedFileName, ignoreCase = true))
                            )
                    ) {
                        firestoreQuestionIds.add(q.id)
                    }
                }

                // 1. Delete associated questions from Firestore
                firestoreQuestionIds.toList().chunked(450).forEach { chunk ->
                    try {
                        val qBatch = db.batch()
                        chunk.forEach { qId ->
                            qBatch.delete(
                                db.collection("apps").document(cleanAppId)
                                    .collection("questions").document(qId)
                            )
                        }
                        qBatch.commit().await()
                    } catch (e: Exception) {
                        throw IllegalStateException(
                            "Could not delete all JSON questions during permanent deletion.",
                            e
                        )
                    }
                }

                // 2. Delete associated questions from local Room cache
                SampleData.getAppContext()?.let { appCtx ->
                    if (firestoreQuestionIds.isNotEmpty()) {
                        try {
                            val dao = com.example.db.AppDatabase.getDatabase(appCtx).questionDao()
                            firestoreQuestionIds.toList().chunked(400).forEach { chunk ->
                                dao.deleteQuestionsByIds(chunk, cleanAppId)
                            }
                        } catch (e: Exception) {
                            throw IllegalStateException(
                                "Could not clear local JSON question cache during permanent deletion.",
                                e
                            )
                        }
                    }
                }

                // 3. Cascade purge in-memory questions, tombstones, translation queues, and version history
                TranslationHierarchyInventoryEngine.purgeDeletedFileCascade(
                    appId = cleanAppId,
                    fileId = originalResourceId,
                    fileName = deletedFileName,
                    batchId = originalResourceId,
                    explicitQuestionIds = firestoreQuestionIds,
                    context = SampleData.getAppContext()
                )
            }

            if (isMetadataOnly) {
                val resourceId = trash.stringValue("originalResourceId")
                    .ifBlank { trash.stringValue("id") }
                    .ifBlank { cleanTrashId }
                when (trashFileType) {
                    "SYLLABUS_URL" -> SampleData.deleteWebUrlContent(resourceId)
                    "CA_EXTERNAL_URL" -> UniversalCurrentAffairsManager.removeCurrentAffairsWebsiteUrl(
                        resourceId,
                        SampleData.getAppContext()
                    )
                    "CA_ARTICLE" -> SampleData.deleteCurrentAffairLocalOnly(resourceId)
                }
                TranslationHierarchyInventoryEngine.purgeDeletedResourceIds(
                    listOf(resourceId),
                    SampleData.getAppContext()
                )
            }

            trashRef.delete().await()
        }
    }

    private suspend fun deleteStorageObjectFromBothProviders(
        r2Bucket: String,
        storage: com.google.firebase.storage.FirebaseStorage,
        path: String
    ) {
        val failures = mutableListOf<Exception>()
        try {
            CloudflareR2Client.deleteObject(r2Bucket, path)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failures += e
        }

        try {
            val storageRef = storage.reference.child(path)
            storageRef.metadata.await()
            storageRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val storageError = generateSequence(e as Throwable?) { it.cause }
                .filterIsInstance<StorageException>()
                .firstOrNull()
            val isMissing = storageError?.httpResultCode == 404 ||
                storageError?.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND
            if (!isMissing) failures += e
        }

        if (failures.isNotEmpty()) {
            val error = IllegalStateException("Storage cleanup failed for '$path'.", failures.first())
            failures.drop(1).forEach(error::addSuppressed)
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

            var previousTrashRef: DocumentReference? = null
            var previousTrashRecord: HashMap<String, Any>? = null
            var previousTrashStoragePath: String? = null
            var previousWasCloudflare = false

            if (previous != null && previousPath.isNotBlank() && previousPath != storagePath) {
                val validatedPrevPath = validateObjectPath(previousPath, cleanAppId, "JSON")
                val prevR2Meta = runCatching {
                    CloudflareR2Client.getObjectMeta(CloudflareR2Client.BUCKET_CONTENT, validatedPrevPath)
                }.getOrNull()
                previousWasCloudflare = prevR2Meta != null ||
                    previous.stringValue("storageProvider").equals("cloudflare_r2", ignoreCase = true)

                val trashRef = db.collection("apps").document(cleanAppId).collection("trash").document()
                val prevFileName = previous.stringValue("fileName").ifBlank { File(validatedPrevPath).name }
                val trashStoragePath = makeTrashStoragePath(cleanAppId, trashRef.id, prevFileName)
                var prevSize = previous.longValue("fileSizeBytes")
                var prevHash = ""

                if (previousWasCloudflare && prevR2Meta != null) {
                    CloudflareR2Client.copyObject(CloudflareR2Client.BUCKET_CONTENT, validatedPrevPath, trashStoragePath)
                    if (prevSize <= 0L) prevSize = prevR2Meta.sizeBytes
                    prevHash = prevR2Meta.etag
                } else {
                    val prevStorageRef = storage.reference.child(validatedPrevPath)
                    val prevMeta = runCatching { prevStorageRef.metadata.await() }.getOrNull()
                    if (prevMeta != null) {
                        copyStorageObject(
                            sourceRef = prevStorageRef,
                            destRef = storage.reference.child(trashStoragePath),
                            contentType = "application/json",
                            appId = cleanAppId,
                            tenantId = tenantId
                        )
                        if (prevSize <= 0L) prevSize = prevMeta.sizeBytes
                        prevHash = prevMeta.md5Hash.orEmpty()
                    }
                }

                previousTrashStoragePath = trashStoragePath
                previousTrashRef = trashRef
                previousTrashRecord = hashMapOf(
                    "id" to trashRef.id,
                    "appId" to cleanAppId,
                    "tenantId" to tenantId,
                    "fileType" to "JSON",
                    "fileName" to prevFileName,
                    "fileNameLower" to prevFileName.lowercase(),
                    "title" to previous.stringValue("title").ifBlank { prevFileName },
                    "subjectId" to previous.stringValue("subjectId"),
                    "subjectName" to previous.stringValue("subjectName"),
                    "unitId" to previous.stringValue("unitId"),
                    "unitName" to previous.stringValue("unitName"),
                    "topicId" to previous.stringValue("topicId"),
                    "topicName" to previous.stringValue("topicName"),
                    "fileSizeBytes" to prevSize,
                    "originalStoragePath" to validatedPrevPath,
                    "originalMd5Hash" to prevHash,
                    "trashStoragePath" to trashStoragePath,
                    "storageProvider" to if (previousWasCloudflare) "cloudflare_r2" else "firebase_storage",
                    "originalRecords" to listOf(
                        mapOf("path" to rootRef.path, "data" to (rootSnap.data ?: previous)),
                        mapOf("path" to appRef.path, "data" to (appSnap.data ?: previous))
                    ),
                    "deletedAt" to FieldValue.serverTimestamp(),
                    "deletedAtMs" to nowMs,
                    "cleanupPending" to false
                )
            }

            val batch = db.batch()
            batch.set(rootRef, packageData)
            batch.set(appRef, packageData)
            if (previousTrashRef != null && previousTrashRecord != null) {
                batch.set(previousTrashRef, previousTrashRecord)
            }
            try {
                batch.commit().await()
            } catch (e: Exception) {
                previousTrashStoragePath?.let { trashPath ->
                    try {
                        if (previousWasCloudflare) {
                            CloudflareR2Client.deleteObject(CloudflareR2Client.BUCKET_CONTENT, trashPath)
                        } else {
                            storage.reference.child(trashPath).delete().await()
                        }
                    } catch (cleanupEx: Exception) {
                        Log.w(TAG, "Failed to remove unpublished JSON Trash copy", cleanupEx)
                    }
                }
                throw IllegalStateException("The JSON package could not be published: ${e.message}", e)
            }

            FirebaseSyncManager.bumpLiveContentVersion(
                appId = cleanAppId,
                section = "mcq_json_${level.lowercase()}",
                contentKey = storagePath,
                contentUrl = contentCdnUrl
            )

            if (previousTrashRef != null && previousPath.isNotBlank()) {
                try {
                    if (previousWasCloudflare) {
                        CloudflareR2Client.deleteObject(CloudflareR2Client.BUCKET_CONTENT, previousPath)
                    } else {
                        storage.reference.child(previousPath).delete().await()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Previous JSON Storage cleanup is pending: ${e.message}")
                    previousTrashRef.set(mapOf("cleanupPending" to true), SetOptions.merge()).await()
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
                CloudflareR2Client.deleteObject(CloudflareR2Client.BUCKET_CONTENT, validatedPath)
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
        val contentHash: String
    )

    private suspend fun inspectJsonPackage(
        appId: String,
        tenantId: String,
        storagePath: String
    ): JsonInspectionResult {
        val r2Meta = runCatching {
            CloudflareR2Client.getObjectMeta(CloudflareR2Client.BUCKET_CONTENT, storagePath)
        }.getOrNull()

        if (r2Meta != null) {
            val sizeBytes = r2Meta.sizeBytes
            if (sizeBytes <= 0L || sizeBytes > MAX_JSON_PACKAGE_BYTES) {
                throw IllegalArgumentException("The JSON file is empty or exceeds the 50 MB limit.")
            }
            val metaAppId = r2Meta.customMetadata["appId"]
            if (!metaAppId.isNullOrBlank() && metaAppId != appId) {
                throw SecurityException("The staged JSON file does not match the authenticated app.")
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
                contentHash = hash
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
                contentHash = hash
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

    private suspend fun copyStorageObject(
        sourceRef: StorageReference,
        destRef: StorageReference,
        contentType: String,
        appId: String,
        tenantId: String
    ) {
        val appContext = resolveAppContext()
        val tempFile = File.createTempFile("storage_move_", ".tmp", appContext.cacheDir)
        try {
            sourceRef.getFile(tempFile).await()
            val metadata = StorageMetadata.Builder()
                .setContentType(contentType)
                .setCustomMetadata("appId", appId)
                .setCustomMetadata("tenantId", tenantId)
                .build()
            destRef.putFile(Uri.fromFile(tempFile), metadata).await()
        } finally {
            tempFile.delete()
        }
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

    private fun validateOriginalRecordPath(appId: String, recordPath: String?, fileType: String): Boolean {
        if (recordPath.isNullOrBlank()) return false
        val allowedPrefixes = when (fileType) {
            "PDF" -> listOf("pdf_documents/", "apps/$appId/pdf_documents/")
            "JSON" -> listOf("json_upload_packages/", "apps/$appId/json_upload_packages/")
            "SYLLABUS_URL" -> listOf("apps/$appId/web_url_contents/")
            "CA_EXTERNAL_URL" -> listOf("universal_ca_web_urls/")
            "CA_ARTICLE" -> listOf("apps/$appId/current_affairs_articles/")
            else -> emptyList()
        }
        return allowedPrefixes.any { prefix ->
            if (!recordPath.startsWith(prefix)) false
            else {
                val suffix = recordPath.removePrefix(prefix)
                suffix.isNotBlank() && !suffix.contains("/") && suffix != "." && suffix != ".."
            }
        }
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

    private fun makeTrashStoragePath(appId: String, trashId: String, fileName: String): String {
        val base = File(fileName.ifBlank { "file" }).name
        val sanitized = base.replace(Regex("[^\\w.-]"), "_").take(160).ifBlank { "file" }
        return "trash/$appId/$trashId/${UUID.randomUUID().toString().take(8)}_$sanitized"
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
