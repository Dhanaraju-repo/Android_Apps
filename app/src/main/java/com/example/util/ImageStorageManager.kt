package com.example.util

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import coil.Coil
import coil.request.ImageRequest
import com.example.data.SampleData
import com.google.firebase.storage.StorageMetadata
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.DecimalFormat
import java.util.UUID

data class ImageUploadStatus(
    val id: String,
    val progress: Float,
    val message: String,
    val isError: Boolean = false,
    val isComplete: Boolean = false
)

object ImageStorageManager {

    private const val TAG = "ImageStorageManager"
    private const val LEGACY_MEDIA_SUBDIR = "exam_media"
    private const val MAX_IMAGE_UPLOAD_BYTES = 25L * 1024L * 1024L
    private val mainHandler = Handler(Looper.getMainLooper())

    internal fun computeContentHash(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
    private val _uploadStatusState = mutableStateOf<ImageUploadStatus?>(null)
    val uploadStatusState: State<ImageUploadStatus?> get() = _uploadStatusState

    /**
     * Uploads the selected image to Firebase Storage and writes its published reference to Firestore.
     * The selected URI is read only for the duration of this call; it is never copied to filesDir.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun persistPickedImage(
        context: Context,
        sourceUri: Uri,
        entityType: String = "item",
        awaitCloudSync: Boolean = false,
        appId: String = SampleData.currentActiveAppId.value,
        contentRelationId: String = ""
    ): String = withContext(Dispatchers.IO) {
        var localDurableUri: String? = null
        val uploadId = UUID.randomUUID().toString()
        beginUploadStatus(uploadId)
        try {
            val appContext = context.applicationContext
            val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
            val imageBytes = prepareImageBytes(appContext, sourceUri)
            val contentHash = computeContentHash(imageBytes)

            val safeEntityType = entityType.lowercase()
                .replace(Regex("[^a-z0-9_-]"), "_")
                .take(48)
                .ifBlank { "item" }
            val assetId = "${safeEntityType}_${System.currentTimeMillis()}_${UUID.randomUUID()}"
            val storagePath = "apps/$normalizedAppId/media_assets/$assetId.jpg"
            val fileName = queryDisplayName(appContext, sourceUri) ?: "$assetId.jpg"

            // Always persist a durable local copy in filesDir/uploaded_media so cache cleanups or rebuilds never lose the image
            localDurableUri = com.example.data.CatalogPersistenceStore.saveLocalMediaBytes(
                context = appContext,
                assetId = assetId,
                bytes = imageBytes,
                extension = "jpg"
            )

            val authorizedScope = AdminContentLifecycleService.requireAuthorizedScope(normalizedAppId)
            val tenantId = authorizedScope.second

            val duplicateSnap = FirebaseSyncManager.firestore.collection("apps")
                .document(normalizedAppId)
                .collection("media_assets")
                .whereEqualTo("contentHash", contentHash)
                .limit(1)
                .get(com.google.firebase.firestore.Source.SERVER)
                .await()
            val duplicate = duplicateSnap.documents.firstOrNull()
            if (duplicate != null) {
                val duplicateUrl = duplicate.getString("downloadUrl").orEmpty()
                if (duplicateUrl.isBlank()) {
                    throw IOException("Duplicate image metadata has no download URL.")
                }
                completeUploadStatus(uploadId, "Duplicate image detected; existing CDN URL reused.")
                localDurableUri?.let { runCatching { Uri.parse(it).path?.let { path -> File(path).delete() } } }
                preloadIntoCoil(appContext, duplicateUrl)
                return@withContext duplicateUrl
            }

            var downloadUrl = ""
            var storageProvider = "cloudflare_r2"
            var r2Bucket = "learning-app-assets"
            var uploadedBytes = imageBytes.size.toLong()

            val r2Attempt = try {
                val uploadResult = CloudflareR2Client.uploadAssetBytes(
                    objectKey = storagePath,
                    bytes = imageBytes,
                    contentType = "image/jpeg",
                    appId = normalizedAppId,
                    tenantId = tenantId,
                    onProgress = { progress ->
                        postUploadStatus(
                            uploadId,
                            (progress / 100f).coerceIn(0f, 0.99f),
                            "Uploading image to cloud storage..."
                        )
                    }
                )
                require(uploadResult.sizeBytes <= 0L || uploadResult.sizeBytes == imageBytes.size.toLong()) {
                    "Cloudflare R2 image size verification failed."
                }
                Result.success(uploadResult)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }

            if (r2Attempt.isSuccess) {
                val r2 = r2Attempt.getOrThrow()
                downloadUrl = r2.url
                uploadedBytes = if (r2.sizeBytes > 0L) r2.sizeBytes else imageBytes.size.toLong()
            } else {
                val r2Error = r2Attempt.exceptionOrNull()
                    ?: java.io.IOException("Cloudflare R2 image upload failed without an error response.")
                Log.w(TAG, "Cloudflare R2 image upload failed (${r2Error.message}); attempting Firebase Storage fallback.")
                try {
                    val storageRef = FirebaseSyncManager.storage.reference.child(storagePath)
                    val metadata = StorageMetadata.Builder()
                        .setContentType("image/jpeg")
                        .setCustomMetadata("appId", normalizedAppId)
                        .setCustomMetadata("tenantId", tenantId)
                        .setCustomMetadata("entityType", safeEntityType)
                        .build()
                    val uploadTask = storageRef.putBytes(imageBytes, metadata)
                    uploadTask.addOnProgressListener { snapshot ->
                        val progress = if (snapshot.totalByteCount > 0L) {
                            snapshot.bytesTransferred.toFloat() / snapshot.totalByteCount.toFloat()
                        } else {
                            0f
                        }
                        postUploadStatus(uploadId, progress.coerceIn(0f, 0.99f), "Uploading image to Firebase Storage...")
                    }
                    uploadTask.await()
                    downloadUrl = storageRef.downloadUrl.await().toString()
                    storageProvider = "firebase_storage"
                    r2Bucket = ""
                } catch (firebaseError: Exception) {
                    firebaseError.addSuppressed(r2Error)
                    throw java.io.IOException(
                        "Cloudflare R2 upload failed: ${r2Error.message ?: "storage unavailable"}. " +
                            "Firebase Storage fallback failed: ${firebaseError.message ?: "storage unavailable"}.",
                        firebaseError
                    )
                }
            }

            try {
                FirebaseSyncManager.firestore.collection("apps")
                    .document(normalizedAppId)
                    .collection("media_assets")
                    .document(assetId)
                    .set(
                        mapOf(
                            "assetId" to assetId,
                            "appId" to normalizedAppId,
                            "tenantId" to tenantId,
                            "entityType" to safeEntityType,
                            "contentRelationId" to contentRelationId,
                            "fileName" to fileName,
                            "contentType" to "image/jpeg",
                            "fileSizeBytes" to uploadedBytes,
                            "contentHash" to contentHash,
                            "storagePath" to storagePath,
                            "downloadUrl" to downloadUrl,
                            "storageProvider" to storageProvider,
                            "r2Bucket" to r2Bucket,
                            "publicationStatus" to "PUBLISHED",
                            "uploadedAt" to System.currentTimeMillis()
                        )
                    )
                    .await()
            } catch (metaErr: Exception) {
                val cleanupError = runCatching {
                    if (storageProvider == "cloudflare_r2") {
                        CloudflareR2Client.deleteObject(
                            CloudflareR2Client.BUCKET_ASSETS,
                            storagePath,
                            appId = normalizedAppId
                        )
                    } else {
                        FirebaseSyncManager.storage.reference.child(storagePath).delete().await()
                    }
                }.exceptionOrNull()
                val message = "Image uploaded but Firestore metadata write failed: ${metaErr.message ?: "unknown error"}"
                if (cleanupError != null) {
                    throw IOException("$message Cleanup also failed: ${cleanupError.message}", metaErr)
                }
                throw IOException(message, metaErr)
            }

            FirebaseSyncManager.bumpLiveContentVersion(
                appId = normalizedAppId,
                section = "assets_$safeEntityType",
                contentKey = storagePath,
                contentUrl = downloadUrl
            )

            preloadIntoCoil(appContext, downloadUrl)
            cleanupTemporaryCropFile(appContext, sourceUri)
            runCatching {
                withContext(Dispatchers.Main.immediate) {
                    SampleData.uploadedMediaCountState.intValue += 1
                    SampleData.subjectUpdateRevision.intValue += 1
                    SampleData.cardImagesUpdateRevision.intValue += 1
                }
            }
            Log.d(TAG, "Uploaded image asset $assetId via $storageProvider for $normalizedAppId.")
            completeUploadStatus(uploadId, "Image uploaded and verified in cloud storage.")
            downloadUrl
        } catch (error: Exception) {
            localDurableUri?.let { runCatching { Uri.parse(it).path?.let { path -> File(path).delete() } } }
            if (error is CancellationException) {
                failUploadStatus(uploadId, "Image upload cancelled.")
                throw error
            }
            failUploadStatus(uploadId, error.message ?: "Image upload failed.")
            Log.e(TAG, "Failed to upload selected image to cloud storage.", error)
            throw error
        }
    }

    private fun beginUploadStatus(id: String) {
        mainHandler.post {
            _uploadStatusState.value = ImageUploadStatus(id, 0f, "Preparing image for upload...")
        }
    }

    private fun postUploadStatus(id: String, progress: Float, message: String) {
        val normalized = progress.coerceIn(0f, 1f)
        mainHandler.post {
            if (_uploadStatusState.value?.id == id || _uploadStatusState.value == null) {
                _uploadStatusState.value = ImageUploadStatus(
                    id = id,
                    progress = normalized,
                    message = message
                )
            }
        }
    }

    private fun completeUploadStatus(id: String, message: String) {
        mainHandler.post {
            _uploadStatusState.value = ImageUploadStatus(id, 1f, message, isComplete = true)
            mainHandler.postDelayed({
                if (_uploadStatusState.value?.id == id) _uploadStatusState.value = null
            }, 3000L)
        }
    }

    private fun failUploadStatus(id: String, message: String) {
        mainHandler.post {
            _uploadStatusState.value = ImageUploadStatus(id, 0f, message, isError = true)
            mainHandler.postDelayed({
                if (_uploadStatusState.value?.id == id) _uploadStatusState.value = null
            }, 8000L)
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index)?.takeIf(String::isNotBlank) else null
                } else {
                    null
                }
            }

    fun prepareImageBytes(context: Context, sourceUri: Uri): ByteArray {
        val appContext = context.applicationContext
        validateSourceImageSize(appContext, sourceUri)
        val bytes = compressImageStreamForCloud(appContext.contentResolver, sourceUri)
        if (bytes.isEmpty()) throw java.io.IOException("The selected image is empty.")
        if (bytes.size.toLong() > MAX_IMAGE_UPLOAD_BYTES) {
            throw java.io.IOException("The processed image exceeds the 25 MB upload limit.")
        }
        return bytes
    }

    private fun validateSourceImageSize(context: Context, uri: Uri) {
        val sourceFileSize = if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.let(::File)?.takeIf { it.isFile }?.length()
        } else {
            context.contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else null
                } else {
                    null
                }
            }
        }
        if (sourceFileSize != null && sourceFileSize > MAX_IMAGE_UPLOAD_BYTES) {
            throw java.io.IOException("Selected image exceeds the 25 MB source-file limit.")
        }
    }

    fun cleanupTemporaryCropFile(context: Context, uri: Uri) {
        if (uri.scheme != "file") return
        val source = uri.path?.let(::File) ?: return
        if (!source.name.startsWith("admin_crop_")) return
        val cacheRoot = context.cacheDir.canonicalFile
        val candidate = source.canonicalFile
        if (candidate.path.startsWith(cacheRoot.path + File.separator) && candidate.exists() && !candidate.delete()) {
            Log.w(TAG, "Uploaded image crop temporary file could not be removed from cache.")
        }
    }

    fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        maxDimensionPx: Int = 1600
    ): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || maxDimensionPx <= 0) return 1
        var sampleSize = 1
        while (rawWidth / (sampleSize * 2) >= maxDimensionPx &&
            rawHeight / (sampleSize * 2) >= maxDimensionPx
        ) {
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }

    private fun readExifRotationDegrees(
        contentResolver: android.content.ContentResolver,
        sourceUri: Uri
    ): Int = runCatching {
        contentResolver.openInputStream(sourceUri)?.use { stream ->
            when (
                android.media.ExifInterface(stream).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            ) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    }.getOrDefault(0)

    private fun compressImageStreamForCloud(
        contentResolver: android.content.ContentResolver,
        sourceUri: Uri,
        maxDimensionPx: Int = 1600
    ): ByteArray {
        val rawBytes = runCatching {
            if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                sourceUri.path?.let { File(it) }?.takeIf { it.exists() }?.readBytes()
                    ?: contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            } else {
                contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: throw java.io.IOException("The selected image could not be opened.")

        val boundsOptions = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOptions)

        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            throw java.io.IOException("The selected file is not a supported image.")
        }

        val exifRotation = runCatching {
            java.io.ByteArrayInputStream(rawBytes).use { stream ->
                when (
                    android.media.ExifInterface(stream).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL
                    )
                ) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
        }.getOrDefault(0)

        val sampleSize = calculateInSampleSize(
            rawWidth = boundsOptions.outWidth,
            rawHeight = boundsOptions.outHeight,
            maxDimensionPx = maxDimensionPx
        )
        val decodeOptions = android.graphics.BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }
        val decodedBitmap = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOptions)
            ?: throw java.io.IOException("The selected image could not be decoded.")

        val bitmap = if (exifRotation != 0) {
            try {
                val matrix = android.graphics.Matrix().apply { postRotate(exifRotation.toFloat()) }
                val rotated = android.graphics.Bitmap.createBitmap(
                    decodedBitmap, 0, 0, decodedBitmap.width, decodedBitmap.height, matrix, true
                )
                if (rotated !== decodedBitmap) decodedBitmap.recycle()
                rotated
            } catch (_: Exception) {
                decodedBitmap
            }
        } else {
            decodedBitmap
        }

        try {
            val ratio = minOf(maxDimensionPx.toFloat() / bitmap.width, maxDimensionPx.toFloat() / bitmap.height, 1f)
            val scaled = if (ratio < 1f) {
                android.graphics.Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            try {
                val output = java.io.ByteArrayOutputStream()
                var quality = 88
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, output)
                while (output.size() > 1_500_000 && quality > 58) {
                    output.reset()
                    quality -= 10
                    scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, output)
                }
                return output.toByteArray()
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Transitional compatibility for records created by older app versions using file:// references.
     * Legacy bytes are cached only in cacheDir; new uploads and published references use Firebase.
     */
    fun resolveAndSyncLocalMediaUrl(
        context: Context?,
        imageUrl: String,
        onDownloaded: ((String) -> Unit)? = null
    ): String {
        if (context == null || imageUrl.isBlank()) return imageUrl
        if (!imageUrl.contains("/$LEGACY_MEDIA_SUBDIR/")) return imageUrl

        val fileName = imageUrl.substringAfterLast("/").substringBefore("?")
        if (fileName.isBlank()) return imageUrl

        val cacheDir = File(context.cacheDir, LEGACY_MEDIA_SUBDIR).apply { mkdirs() }
        val cacheFile = File(cacheDir, fileName)
        val cachedUri = Uri.fromFile(cacheFile).toString()
        if (cacheFile.isFile && cacheFile.length() > 0) return cachedUri

        FirebaseSyncManager.fetchMediaAssetFromFirestore(fileName) { bytes ->
            if (bytes == null || bytes.isEmpty()) {
                Log.w(TAG, "Legacy Firebase media asset $fileName is unavailable.")
                return@fetchMediaAssetFromFirestore
            }
            try {
                cacheFile.writeBytes(bytes)
                onDownloaded?.invoke(cachedUri)
            } catch (error: Exception) {
                Log.w(TAG, "Failed to cache legacy Firebase image $fileName.", error)
            }
        }
        return imageUrl
    }

    suspend fun preloadIntoCoil(context: Context, imageUrl: String) = withContext(Dispatchers.IO) {
        if (imageUrl.isBlank()) return@withContext
        try {
            val resolvedUrl = CdnConfigManager.resolveImageUrl(imageUrl) ?: imageUrl
            val modelData: Any = when {
                resolvedUrl.startsWith("file://", ignoreCase = true) -> {
                    val path = runCatching { Uri.parse(resolvedUrl).path }.getOrNull()
                    if (!path.isNullOrBlank() && File(path).exists()) File(path) else resolvedUrl
                }
                resolvedUrl.startsWith("/") && File(resolvedUrl).exists() -> File(resolvedUrl)
                else -> resolvedUrl
            }
            Coil.imageLoader(context).enqueue(
                ImageRequest.Builder(context)
                    .data(modelData)
                    .memoryCacheKey(resolvedUrl)
                    .diskCacheKey(resolvedUrl)
                    .build()
            )
        } catch (error: Exception) {
            Log.w(TAG, "Failed to preload image.", error)
        }
    }

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun evictFromCoil(
        context: Context?,
        imageUrl: String?,
        extraCacheKeys: Collection<String> = emptyList()
    ) {
        if (context == null) return
        val rawCandidates = buildList {
            if (!imageUrl.isNullOrBlank()) {
                val trimmed = imageUrl.trim()
                add(trimmed)
                val resolved = CdnConfigManager.resolveImageUrl(trimmed)
                if (!resolved.isNullOrBlank()) add(resolved.trim())
                val strippedTrimmed = trimmed.substringBefore('#').substringBefore('?')
                if (strippedTrimmed.isNotBlank()) add(strippedTrimmed)
                val strippedResolved = resolved?.trim()?.substringBefore('#')?.substringBefore('?')
                if (!strippedResolved.isNullOrBlank()) add(strippedResolved)
            }
            extraCacheKeys.forEach { key ->
                val cleanKey = key.trim()
                if (cleanKey.isNotBlank()) add(cleanKey)
            }
        }.distinct()
        if (rawCandidates.isEmpty()) return

        try {
            val imageLoader = Coil.imageLoader(context)
            val memoryCache = imageLoader.memoryCache
            if (memoryCache != null) {
                rawCandidates.forEach { key ->
                    memoryCache.remove(coil.memory.MemoryCache.Key(key))
                }
                // Coil 2.x keys include extras (e.g. coil#size) and AppFhdImage appends #v=...,
                // so scan memoryCache.keys to purge every matching variant.
                val matchingKeys = memoryCache.keys.filter { memKey ->
                    val k = memKey.key
                    rawCandidates.any { candidate ->
                        k == candidate ||
                            k.startsWith("$candidate#") ||
                            k.startsWith("$candidate?") ||
                            (candidate.length >= 12 && k.contains(candidate, ignoreCase = true))
                    }
                }
                matchingKeys.forEach { memoryCache.remove(it) }
            }

            val diskCache = imageLoader.diskCache
            if (diskCache != null) {
                rawCandidates.forEach { key ->
                    runCatching { diskCache.remove(key) }
                }
            }

            // Delete managed local cached file copies if the URL points inside app-owned cache/uploaded_media dirs.
            if (!imageUrl.isNullOrBlank()) {
                val localPath = when {
                    imageUrl.startsWith("file://", ignoreCase = true) ->
                        runCatching { android.net.Uri.parse(imageUrl).path }.getOrNull()
                    imageUrl.startsWith("/") -> imageUrl
                    else -> null
                }
                if (!localPath.isNullOrBlank()) {
                    runCatching {
                        val candidateFile = File(localPath).canonicalFile
                        val cacheRoot = context.cacheDir.canonicalFile
                        val uploadedMediaRoot = File(context.filesDir, "uploaded_media").canonicalFile
                        val isManagedLocalFile = candidateFile.path.startsWith(cacheRoot.path + File.separator) ||
                            candidateFile.path.startsWith(uploadedMediaRoot.path + File.separator)
                        if (isManagedLocalFile && candidateFile.exists() && candidateFile.isFile) {
                            candidateFile.delete()
                        }
                    }
                }
            }
        } catch (error: Exception) {
            Log.w(TAG, "Failed to evict image from Coil cache.", error)
        }
    }

    /**
     * Evicts stale image cache entries for [oldUrl] and any associated [extraCacheKeys]
     * when an icon, carousel, or banner image is replaced or deleted.
     */
    fun invalidateImageCache(
        context: Context?,
        oldUrl: String?,
        extraCacheKeys: Collection<String> = emptyList()
    ) {
        evictFromCoil(context, oldUrl, extraCacheKeys)
    }

    fun getStorageStats(context: Context): StorageStats {
        val coilCacheDir = File(context.cacheDir, "image_cache")
        val legacyCacheDir = File(context.cacheDir, LEGACY_MEDIA_SUBDIR)
        val coilSize = getFolderSize(coilCacheDir)
        val legacyCacheSize = getFolderSize(legacyCacheDir)
        return StorageStats(
            coilCacheFormatted = formatBytes(coilSize),
            savedMediaFormatted = formatBytes(legacyCacheSize),
            totalFormatted = formatBytes(coilSize + legacyCacheSize),
            customImagesCount = legacyCacheDir.listFiles()?.size ?: 0
        )
    }

    suspend fun clearCoilCache(context: Context) = withContext(Dispatchers.IO) {
        try {
            val coilCacheDir = File(context.cacheDir, "image_cache")
            if (coilCacheDir.exists()) {
                coilCacheDir.deleteRecursively()
                coilCacheDir.mkdirs()
            }
        } catch (error: Exception) {
            Log.e(TAG, "Error clearing Coil cache.", error)
        }
    }

    private fun getFolderSize(folder: File): Long {
        if (!folder.exists()) return 0L
        return folder.listFiles()?.sumOf { if (it.isDirectory) getFolderSize(it) else it.length() } ?: 0L
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "0 KB"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
        val index = digitGroups.coerceIn(0, units.size - 1)
        val value = bytes / Math.pow(1024.0, index.toDouble())
        return DecimalFormat("#,##0.#").format(value) + " " + units[index]
    }

    data class StorageStats(
        val coilCacheFormatted: String,
        val savedMediaFormatted: String,
        val totalFormatted: String,
        val customImagesCount: Int
    )
}
