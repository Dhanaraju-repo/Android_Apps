package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException
import okhttp3.Interceptor
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject

data class R2UploadResult(
    val bucket: String,
    val key: String,
    val url: String,
    val sizeBytes: Long,
    val contentType: String,
    val version: Long = System.currentTimeMillis()
)

data class R2ObjectMeta(
    val bucket: String,
    val key: String,
    val sizeBytes: Long,
    val etag: String,
    val contentType: String,
    val customMetadata: Map<String, String>
)

data class MultipartUploadPart(
    val partNumber: Int,
    val etag: String,
    val sizeBytes: Int
)

class CloudflareSubscriptionRequiredException(
    val errorCode: String,
    message: String
) : IOException(message)

class CloudflareAuthException(message: String) : SecurityException(message)

class CloudflareWorkerException(
    val statusCode: Int,
    message: String
) : Exception(message)

/**
 * Zero-secret Android client for the Cloudflare Workers + R2 + CDN backend.
 *
 * - Images & Posters  -> learning-app-assets (Public CDN: PUBLIC_ASSETS_BASE_URL)
 * - MCQ JSON Files    -> learning-app-content (Cloudflare Edge CDN via Worker /content/<key>)
 * - Private Study PDF -> learning-app-documents (Subscription-gated Worker /documents/<key>)
 *
 * Authentication uses live Firebase Auth ID tokens (Bearer JWT) — no Cloudflare API keys or
 * R2 credentials are ever stored in the Android app.
 */
object CloudflareR2Client {
    private const val TAG = "CloudflareR2Client"

    const val WORKER_BASE_URL = "https://app-api.learning-academy.in"
    const val WORKER_FALLBACK_BASE_URL = "https://learning-app-api.sobhadhanaraju2.workers.dev"
    private const val LEGACY_WORKER_BASE_URL = "https://learning-app-api.sobhadhanaraju1.workers.dev"
    private val KNOWN_WORKER_BASE_URLS =
        listOf(WORKER_BASE_URL, WORKER_FALLBACK_BASE_URL, LEGACY_WORKER_BASE_URL)
    const val PUBLIC_ASSETS_BASE_URL = com.example.model.CdnStorageConfig.DEFAULT_CDN_BASE_URL

    const val BUCKET_ASSETS = "assets"
    const val BUCKET_CONTENT = "content"
    const val BUCKET_DOCUMENTS = "documents"

    private const val SINGLE_PDF_THRESHOLD_BYTES = 20L * 1024L * 1024L // 20 MB
    private const val MULTIPART_CHUNK_BYTES = 10 * 1024 * 1024 // 10 MB per part
    private const val MAX_PDF_UPLOAD_BYTES = 3L * 1024L * 1024L * 1024L

    private val JSON_MEDIA_TYPE: MediaType = "application/json; charset=utf-8".toMediaType()
    private val PDF_MEDIA_TYPE: MediaType = "application/pdf".toMediaType()

    internal fun validateUploadResponseContract(
        responseBucket: String,
        responseKey: String,
        expectedBucket: String,
        expectedKey: String
    ) {
        if (responseBucket != expectedBucket) {
            throw IllegalStateException(
                "Cloudflare Worker returned bucket '$responseBucket'; expected '$expectedBucket'."
            )
        }
        if (responseKey != expectedKey) {
            throw IllegalStateException(
                "Cloudflare Worker returned object key '$responseKey'; expected '$expectedKey'."
            )
        }
    }

    internal fun isRetryableWorkerStatus(statusCode: Int): Boolean =
        statusCode in 500..599 || statusCode == 429

    internal fun validateDeleteResponse(raw: String): Boolean {
        val deleted = JSONObject(raw).optBoolean("deleted", false)
        if (!deleted) {
            throw IllegalStateException("Cloudflare Worker did not confirm deletion.")
        }
        return true
    }

    internal fun validateAbortResponse(raw: String): Boolean {
        val aborted = JSONObject(raw).optBoolean("aborted", false)
        if (!aborted) {
            throw IllegalStateException("Cloudflare Worker did not confirm multipart abort.")
        }
        return true
    }

    internal fun validateMultipartCompletionContract(
        expectedSizeBytes: Long,
        parts: List<MultipartUploadPart>
    ) {
        if (expectedSizeBytes <= 0L || expectedSizeBytes > MAX_PDF_UPLOAD_BYTES) {
            throw IllegalArgumentException("Multipart PDF size must be between 1 byte and 3 GB.")
        }
        val expectedPartCount =
            ((expectedSizeBytes + MULTIPART_CHUNK_BYTES - 1) / MULTIPART_CHUNK_BYTES).toInt()
        val orderedParts = parts.sortedBy(MultipartUploadPart::partNumber)
        if (orderedParts.size != expectedPartCount) {
            throw IllegalArgumentException("Multipart PDF is missing one or more upload parts.")
        }

        var totalBytes = 0L
        orderedParts.forEachIndexed { index, part ->
            val expectedPartNumber = index + 1
            val expectedPartSize = minOf(
                MULTIPART_CHUNK_BYTES.toLong(),
                expectedSizeBytes - index.toLong() * MULTIPART_CHUNK_BYTES
            ).toInt()
            if (
                part.partNumber != expectedPartNumber ||
                part.etag.isBlank() ||
                part.sizeBytes != expectedPartSize
            ) {
                throw IllegalArgumentException("Multipart PDF part $expectedPartNumber is invalid.")
            }
            totalBytes += part.sizeBytes
        }
        if (totalBytes != expectedSizeBytes) {
            throw IllegalArgumentException("Multipart PDF parts do not match the expected total size.")
        }
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(WorkerFallbackInterceptor())
            .build()
    }

    fun workerFallbackInterceptor(): Interceptor = WorkerFallbackInterceptor()

    internal fun buildFallbackWorkerRequest(request: Request): Request? {
        val primaryBase = WORKER_BASE_URL.toHttpUrl()
        if (request.url.host != primaryBase.host) return null

        val fallbackBase = WORKER_FALLBACK_BASE_URL.toHttpUrl()
        val fallbackUrl = request.url.newBuilder()
            .scheme(fallbackBase.scheme)
            .host(fallbackBase.host)
            .port(fallbackBase.port)
            .build()
        return request.newBuilder().url(fallbackUrl).build()
    }

    fun isCloudflareDocumentUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return KNOWN_WORKER_BASE_URLS.any { base ->
            url.startsWith("$base/documents/", ignoreCase = true)
        }
    }

    internal fun isFirebaseStorageDownloadUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = Uri.parse(url.trim())
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("firebasestorage.googleapis.com", ignoreCase = true)
    }

    internal fun isPrivateFirebaseStorageDownloadUrl(url: String?): Boolean =
        firebaseStorageObjectKey(url)?.let(::isPrivatePdfObjectKey) == true

    internal fun privateDocumentWorkerUrlFromFirebaseDownloadUrl(
        url: String?,
        appId: String
    ): String? {
        val objectKey = firebaseStorageObjectKey(url) ?: return null
        if (!isPrivatePdfStorageKey(objectKey, appId)) return null
        return buildPrivateDocumentUrl(objectKey)
    }

    private fun firebaseStorageObjectKey(url: String?): String? {
        val cleanUrl = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (!isFirebaseStorageDownloadUrl(cleanUrl)) return null
        val segments = Uri.parse(cleanUrl).pathSegments
        if (
            segments.size < 5 ||
            segments[0] != "v0" ||
            segments[1] != "b" ||
            segments[3] != "o"
        ) {
            return null
        }
        return segments.drop(4).joinToString("/")
    }

    internal fun isPrivatePdfStorageKey(objectKey: String, appId: String): Boolean {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        if (cleanAppId.isBlank() || !isPrivatePdfObjectKey(objectKey)) return false
        return objectKey.startsWith("pdf_documents/$cleanAppId/") ||
            objectKey.startsWith("apps/$cleanAppId/current_affairs/") ||
            objectKey.startsWith("apps/$cleanAppId/current_affairs_pdfs/")
    }

    private fun isPrivatePdfObjectKey(objectKey: String): Boolean {
        if (objectKey.isBlank()) return false
        val segments = objectKey.split("/")
        if (segments.any { it.isBlank() || it == "." || it == ".." }) return false
        if (!objectKey.matches(Regex("[A-Za-z0-9._/-]+"))) return false
        return objectKey.startsWith("pdf_documents/") ||
            objectKey.startsWith("current_affairs_pdfs/") ||
            (segments.size >= 3 &&
                segments[0] == "apps" &&
                segments[2] in setOf("current_affairs", "current_affairs_pdfs"))
    }

    fun isPrivateDocumentUrlForKey(url: String?, objectKey: String): Boolean {
        val cleanUrl = url?.trim().orEmpty()
        return isCloudflareDocumentUrl(cleanUrl) &&
            KNOWN_WORKER_BASE_URLS.any { base ->
                cleanUrl.equals(buildPrivateDocumentUrl(objectKey).replace(WORKER_BASE_URL, base), ignoreCase = true)
            }
    }

    fun isCloudflareContentUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return KNOWN_WORKER_BASE_URLS.any { base ->
            url.startsWith("$base/content/", ignoreCase = true)
        }
    }

    fun normalizeWorkerUrl(url: String): String {
        val trimmed = url.trim()
        val knownFallback = KNOWN_WORKER_BASE_URLS.firstOrNull { base ->
            base != WORKER_BASE_URL && trimmed.startsWith("$base/", ignoreCase = true)
        } ?: return trimmed
        return WORKER_BASE_URL + trimmed.substring(knownFallback.length)
    }

    private class WorkerFallbackInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val fallbackRequest = CloudflareR2Client.buildFallbackWorkerRequest(request)
                ?: return chain.proceed(request)

            val response = try {
                chain.proceed(request)
            } catch (error: IOException) {
                if (error !is UnknownHostException &&
                    error !is ConnectException &&
                    error !is SSLHandshakeException
                ) {
                    throw error
                }
                return tryFallback(chain, fallbackRequest, error)
            }

            if (request.method == "GET" && response.code in 502..504) {
                response.close()
                return tryFallback(chain, fallbackRequest, null)
            }
            return response
        }

        private fun tryFallback(
            chain: Interceptor.Chain,
            fallbackRequest: Request,
            primaryError: IOException?
        ): Response = try {
            chain.proceed(fallbackRequest)
        } catch (fallbackError: IOException) {
            primaryError?.let(fallbackError::addSuppressed)
            throw fallbackError
        }
    }

    fun isCloudflarePublicAssetUrl(url: String?): Boolean {
        return CdnConfigManager.isManagedCdnUrl(url)
    }

    fun buildContentCdnUrl(objectKey: String): String =
        "$WORKER_BASE_URL/content/${encodePathSegments(objectKey)}"

    fun buildPrivateDocumentUrl(objectKey: String): String =
        "$WORKER_BASE_URL/documents/${encodePathSegments(objectKey)}"

    fun buildPublicAssetUrl(objectKey: String): String =
        CdnConfigManager.buildAssetUrl(objectKey)

    suspend fun getFirebaseIdToken(forceRefresh: Boolean = false): String {
        val user = FirebaseSyncManager.auth.currentUser
            ?: throw CloudflareAuthException("Please sign in to access cloud content.")
        val tokenResult = user.getIdToken(forceRefresh).await()
        val token = tokenResult?.token?.trim().orEmpty()
        if (token.isBlank()) {
            throw CloudflareAuthException("Unable to verify Firebase login session. Please sign in again.")
        }
        return token
    }

    suspend fun buildAuthenticatedDocumentRequest(
        pdfUrl: String,
        appId: String,
        forceRefreshToken: Boolean = false
    ): Request {
        val token = getFirebaseIdToken(forceRefresh = forceRefreshToken)
        return Request.Builder()
            .url(normalizeWorkerUrl(pdfUrl))
            .get()
            .header("Authorization", "Bearer $token")
            .header("X-App-Id", TenantAuthManager.normalizeInternalAppId(appId))
            .build()
    }

    fun parseWorkerErrorMessage(statusCode: Int, responseBody: String?): Exception {
        var code = ""
        var msg = ""
        if (!responseBody.isNullOrBlank()) {
            try {
                val json = JSONObject(responseBody)
                code = json.optString("code").ifBlank { json.optString("error") }
                msg = json.optString("message")
            } catch (_: Exception) {
                // Non-JSON response body
            }
        }
        return when (statusCode) {
            401 -> CloudflareAuthException(
                msg.ifBlank { "Please sign in with your account to view this protected PDF." }
            )
            403 -> if (code.contains("SUBSCRIPTION", ignoreCase = true) ||
                code.equals("PROFILE_NOT_SUBSCRIBED", ignoreCase = true) ||
                code.equals("NO_ACTIVE_SUBSCRIPTION", ignoreCase = true)
            ) {
                CloudflareSubscriptionRequiredException(
                    errorCode = code.ifBlank { "SUBSCRIPTION_REQUIRED" },
                    message = msg.ifBlank {
                        "Active Subscription is required to view this PDF. Please upgrade or renew your Pro plan."
                    }
                )
            } else {
                CloudflareWorkerException(
                    statusCode = statusCode,
                    message = msg.ifBlank { "Access denied by the Cloudflare Worker (HTTP $statusCode)." }
                )
            }
            404 -> CloudflareWorkerException(
                statusCode = statusCode,
                message = msg.ifBlank { "The requested file was not found on Cloudflare R2." }
            )
            else -> CloudflareWorkerException(
                statusCode = statusCode,
                message = msg.ifBlank { "Cloudflare Worker request failed (HTTP $statusCode)." }
            )
        }
    }

    suspend fun uploadAssetBytes(
        objectKey: String,
        bytes: ByteArray,
        contentType: String = "image/jpeg",
        appId: String,
        tenantId: String = "",
        onProgress: (Float) -> Unit = {}
    ): R2UploadResult = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeKey(objectKey)
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        if (cleanKey.startsWith("apps/")) {
            val pathAppId = cleanKey.split("/").getOrNull(1).orEmpty()
            require(pathAppId == cleanAppId) {
                "Requested app ID '$cleanAppId' does not match storage path '$cleanKey'."
            }
        }
        val mediaType = contentType.toMediaType()
        val url = "$WORKER_BASE_URL/api/upload/asset?key=${encodeQuery(cleanKey)}"

        suspend fun attempt(forceRefresh: Boolean): R2UploadResult {
            val token = getFirebaseIdToken(forceRefresh = forceRefresh)
            onProgress(10f)
            val body = ProgressByteArrayRequestBody(bytes, mediaType) { written, total ->
                if (total > 0L) {
                    onProgress(((written.toFloat() / total.toFloat()) * 95f).coerceIn(10f, 95f))
                }
            }
            val request = Request.Builder()
                .url(url)
                .post(body)
                .header("Authorization", "Bearer $token")
                .header("X-App-Id", cleanAppId)
                .apply { if (tenantId.isNotBlank()) header("X-Tenant-Id", tenantId) }
                .build()
            return executeJsonUploadRequest(
                request,
                expectedBucket = "learning-app-assets",
                expectedKey = cleanKey
            )
        }

        val rawResult = try {
            attempt(forceRefresh = false)
        } catch (_: CloudflareAuthException) {
            attempt(forceRefresh = true)
        }
        val resolvedUrl = CdnConfigManager.buildAssetUrl(rawResult.key.ifBlank { cleanKey })
        onProgress(100f)
        rawResult.copy(url = resolvedUrl)
    }

    suspend fun uploadAssetUri(
        context: Context,
        objectKey: String,
        sourceUri: Uri,
        contentType: String = "image/jpeg",
        appId: String,
        tenantId: String = "",
        onProgress: (Float) -> Unit = {}
    ): R2UploadResult = withContext(Dispatchers.IO) {
        val stream = if (sourceUri.scheme.equals("file", ignoreCase = true)) {
            sourceUri.path?.let { java.io.File(it) }?.takeIf { it.exists() }?.inputStream()
                ?: context.contentResolver.openInputStream(sourceUri)
        } else {
            context.contentResolver.openInputStream(sourceUri)
        }
        val bytes = stream?.use { it.readBytes() }
            ?: throw IOException("Unable to read selected image file.")
        uploadAssetBytes(
            objectKey = objectKey,
            bytes = bytes,
            contentType = contentType,
            appId = appId,
            tenantId = tenantId,
            onProgress = onProgress
        )
    }

    suspend fun uploadContentJsonBytes(
        objectKey: String,
        jsonBytes: ByteArray,
        appId: String,
        tenantId: String = "",
        onProgress: (Float) -> Unit = {}
    ): R2UploadResult = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeKey(objectKey)
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val url = "$WORKER_BASE_URL/api/upload/content?key=${encodeQuery(cleanKey)}"

        suspend fun attempt(forceRefresh: Boolean): R2UploadResult {
            val token = getFirebaseIdToken(forceRefresh = forceRefresh)
            onProgress(10f)
            val body = ProgressByteArrayRequestBody(jsonBytes, JSON_MEDIA_TYPE) { written, total ->
                if (total > 0L) {
                    onProgress(((written.toFloat() / total.toFloat()) * 95f).coerceIn(10f, 95f))
                }
            }
            val request = Request.Builder()
                .url(url)
                .post(body)
                .header("Authorization", "Bearer $token")
                .header("X-App-Id", cleanAppId)
                .apply { if (tenantId.isNotBlank()) header("X-Tenant-Id", tenantId) }
                .build()
            return executeJsonUploadRequest(
                request,
                expectedBucket = "learning-app-content",
                expectedKey = cleanKey
            )
        }

        val result = try {
            attempt(forceRefresh = false)
        } catch (_: CloudflareAuthException) {
            attempt(forceRefresh = true)
        }
        onProgress(100f)
        result
    }

    suspend fun uploadContentJsonUri(
        context: Context,
        objectKey: String,
        sourceUri: Uri,
        appId: String,
        tenantId: String = "",
        onProgress: (Float) -> Unit = {}
    ): R2UploadResult = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: throw IOException("Unable to read selected MCQ JSON file.")
        uploadContentJsonBytes(
            objectKey = objectKey,
            jsonBytes = bytes,
            appId = appId,
            tenantId = tenantId,
            onProgress = onProgress
        )
    }

    suspend fun uploadPrivatePdfUri(
        context: Context,
        objectKey: String,
        pdfUri: Uri,
        totalBytes: Long,
        appId: String,
        tenantId: String = "",
        isCancelled: () -> Boolean = { false },
        onProgress: (bytesTransferred: Long, totalBytes: Long) -> Unit = { _, _ -> },
        resumeUploadId: String = "",
        completedParts: List<MultipartUploadPart> = emptyList(),
        targetScope: String = "",
        targetAppIds: List<String> = emptyList(),
        onResumeState: (uploadId: String, parts: List<MultipartUploadPart>, bytesTransferred: Long) -> Unit =
            { _, _, _ -> }
    ): R2UploadResult = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeKey(objectKey)
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val resolvedSize = if (totalBytes > 0L) {
            totalBytes
        } else {
            context.contentResolver.openAssetFileDescriptor(pdfUri, "r")?.use { it.length } ?: -1L
        }
        if (resolvedSize <= 0L || resolvedSize > MAX_PDF_UPLOAD_BYTES) {
            throw IOException("PDF size could not be verified or exceeds the 3.00 GB upload limit.")
        }

        if (resolvedSize in 1L..SINGLE_PDF_THRESHOLD_BYTES) {
            uploadPrivatePdfSingleRequest(
                context = context,
                cleanKey = cleanKey,
                pdfUri = pdfUri,
                totalBytes = resolvedSize,
                cleanAppId = cleanAppId,
                tenantId = tenantId,
                targetScope = targetScope,
                targetAppIds = targetAppIds,
                isCancelled = isCancelled,
                onProgress = onProgress
            )
        } else {
            uploadPrivatePdfMultipart(
                context = context,
                cleanKey = cleanKey,
                pdfUri = pdfUri,
                totalBytes = resolvedSize,
                cleanAppId = cleanAppId,
                tenantId = tenantId,
                targetScope = targetScope,
                targetAppIds = targetAppIds,
                isCancelled = isCancelled,
                onProgress = onProgress,
                resumeUploadId = resumeUploadId,
                completedParts = completedParts,
                onResumeState = onResumeState
            )
        }
    }

    private suspend fun uploadPrivatePdfSingleRequest(
        context: Context,
        cleanKey: String,
        pdfUri: Uri,
        totalBytes: Long,
        cleanAppId: String,
        tenantId: String,
        targetScope: String = "",
        targetAppIds: List<String> = emptyList(),
        isCancelled: () -> Boolean,
        onProgress: (Long, Long) -> Unit
    ): R2UploadResult {
        val url = "$WORKER_BASE_URL/api/upload/document?key=${encodeQuery(cleanKey)}"
        val localFile = if (pdfUri.scheme.equals("file", ignoreCase = true)) {
            pdfUri.path?.let { java.io.File(it) }?.takeIf { it.exists() && it.isFile }
        } else {
            null
        }
        val exactContentLength = localFile?.length() ?: -1L

        suspend fun attempt(forceRefresh: Boolean): R2UploadResult {
            val token = getFirebaseIdToken(forceRefresh = forceRefresh)
            val requestBody = object : RequestBody() {
                override fun contentType(): MediaType = PDF_MEDIA_TYPE
                override fun contentLength(): Long = exactContentLength
                override fun writeTo(sink: BufferedSink) {
                    val input = localFile?.inputStream()
                        ?: context.contentResolver.openInputStream(pdfUri)
                        ?: throw IOException("Unable to open PDF stream for upload.")
                    input.use { stream ->
                        val buffer = ByteArray(64 * 1024)
                        var uploaded = 0L
                        val progressTotal = if (exactContentLength > 0L) exactContentLength else totalBytes
                        while (true) {
                            if (isCancelled()) throw CancellationException("PDF upload cancelled.")
                            val read = stream.read(buffer)
                            if (read == -1) break
                            sink.write(buffer, 0, read)
                            uploaded += read
                            onProgress(uploaded, maxOf(progressTotal, uploaded))
                        }
                        sink.flush()
                    }
                }
            }
            val request = Request.Builder()
                .url(url)
                .post(requestBody)
                .header("Authorization", "Bearer $token")
                .header("X-App-Id", cleanAppId)
                .apply {
                    if (tenantId.isNotBlank()) header("X-Tenant-Id", tenantId)
                    if (targetScope.isNotBlank()) header("X-Target-Scope", targetScope.trim().uppercase())
                    if (targetAppIds.isNotEmpty()) {
                        header("X-Target-App-Ids", targetAppIds.map { TenantAuthManager.normalizeInternalAppId(it) }.distinct().joinToString(","))
                    }
                }
                .build()
            return executeJsonUploadRequest(
                request,
                expectedBucket = "learning-app-documents",
                expectedKey = cleanKey
            )
        }

        return try {
            attempt(forceRefresh = false)
        } catch (_: CloudflareAuthException) {
            attempt(forceRefresh = true)
        }
    }

    private suspend fun uploadPrivatePdfMultipart(
        context: Context,
        cleanKey: String,
        pdfUri: Uri,
        totalBytes: Long,
        cleanAppId: String,
        tenantId: String,
        targetScope: String = "",
        targetAppIds: List<String> = emptyList(),
        isCancelled: () -> Boolean,
        onProgress: (Long, Long) -> Unit,
        resumeUploadId: String,
        completedParts: List<MultipartUploadPart>,
        onResumeState: (String, List<MultipartUploadPart>, Long) -> Unit
    ): R2UploadResult {
        // 1. Start multipart upload
        val startPayload = JSONObject().apply {
            put("key", cleanKey)
            put("tenantId", tenantId)
            put("expectedSizeBytes", totalBytes)
            if (targetScope.isNotBlank()) put("targetScope", targetScope.trim().uppercase())
            if (targetAppIds.isNotEmpty()) {
                put("targetAppIds", targetAppIds.map { TenantAuthManager.normalizeInternalAppId(it) }.distinct().joinToString(","))
            }
        }.toString()
        val uploadId = resumeUploadId.ifBlank {
            executeAuthenticatedWorkerRequest(
                requestFactory = { authToken ->
                    Request.Builder()
                        .url("$WORKER_BASE_URL/api/upload/document/multipart/start")
                        .post(ProgressByteArrayRequestBody(startPayload.toByteArray(StandardCharsets.UTF_8), JSON_MEDIA_TYPE) { _, _ -> })
                        .header("Authorization", "Bearer $authToken")
                        .header("X-App-Id", cleanAppId)
                        .apply {
                            if (tenantId.isNotBlank()) header("X-Tenant-Id", tenantId)
                            if (targetScope.isNotBlank()) header("X-Target-Scope", targetScope.trim().uppercase())
                            if (targetAppIds.isNotEmpty()) {
                                header("X-Target-App-Ids", targetAppIds.map { TenantAuthManager.normalizeInternalAppId(it) }.distinct().joinToString(","))
                            }
                        }
                        .build()
                }
            ) { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) throw parseWorkerErrorMessage(res.code, raw)
                JSONObject(raw).getString("uploadId")
            }
        }

        val completed = if (resumeUploadId.isBlank()) mutableListOf() else completedParts.toMutableList()
        var totalUploaded = completed.sumOf { it.sizeBytes.toLong() }
        onResumeState(uploadId, completed.toList(), totalUploaded)
        try {
            val input = if (pdfUri.scheme.equals("file", ignoreCase = true) && !pdfUri.path.isNullOrBlank()) {
                java.io.File(pdfUri.path!!).inputStream()
            } else {
                context.contentResolver.openInputStream(pdfUri)
            } ?: throw IOException("Unable to open PDF stream for multipart upload.")
            input.use { stream ->
                if (totalUploaded > 0L) {
                    var skipped = 0L
                    while (skipped < totalUploaded) {
                        val skippedNow = stream.skip(totalUploaded - skipped)
                        if (skippedNow <= 0L) {
                            if (stream.read() == -1) {
                                throw IOException("The selected PDF changed during resumable upload.")
                            }
                            skipped++
                        } else {
                            skipped += skippedNow
                        }
                    }
                }
                var partNumber = completed.maxOfOrNull { it.partNumber }?.plus(1) ?: 1
                val partBuffer = ByteArray(MULTIPART_CHUNK_BYTES)

                while (true) {
                    if (isCancelled()) throw CancellationException("PDF upload cancelled.")
                    var offset = 0
                    while (offset < partBuffer.size) {
                        val read = stream.read(partBuffer, offset, partBuffer.size - offset)
                        if (read == -1) break
                        offset += read
                    }
                    if (offset == 0) break

                    val chunkBytes = if (offset == partBuffer.size) partBuffer else partBuffer.copyOf(offset)
                    val baseUploaded = totalUploaded
                    val partUrl = "$WORKER_BASE_URL/api/upload/document/multipart/part" +
                        "?key=${encodeQuery(cleanKey)}&uploadId=${encodeQuery(uploadId)}&partNumber=$partNumber"

                    val partBody = ProgressByteArrayRequestBody(chunkBytes, PDF_MEDIA_TYPE) { written, _ ->
                        if (isCancelled()) throw CancellationException("PDF upload cancelled.")
                        onProgress(baseUploaded + written, maxOf(totalBytes, baseUploaded + written))
                    }
                    val etag = executeAuthenticatedWorkerRequest(
                        requestFactory = { authToken ->
                            Request.Builder()
                                .url(partUrl)
                                .put(partBody)
                                .header("Authorization", "Bearer $authToken")
                                .header("X-App-Id", cleanAppId)
                                .apply { if (tenantId.isNotBlank()) header("X-Tenant-Id", tenantId) }
                                .build()
                        }
                    ) { res ->
                        val raw = res.body?.string().orEmpty()
                        if (!res.isSuccessful) throw parseWorkerErrorMessage(res.code, raw)
                        JSONObject(raw).getString("etag")
                    }
                    completed += MultipartUploadPart(partNumber, etag, chunkBytes.size)
                    totalUploaded += offset
                    onProgress(totalUploaded, maxOf(totalBytes, totalUploaded))
                    onResumeState(uploadId, completed.toList(), totalUploaded)
                    partNumber++
                }
            }

            if (completed.isEmpty()) {
                throw IOException("Selected PDF file is empty.")
            }
            if (totalUploaded != totalBytes) {
                throw IOException(
                    "The selected PDF changed during upload: read ${totalUploaded} bytes, expected $totalBytes bytes."
                )
            }
            val orderedParts = completed.sortedBy(MultipartUploadPart::partNumber)
            validateMultipartCompletionContract(totalBytes, orderedParts)

            // 3. Complete multipart upload
            val partsArray = JSONArray()
            orderedParts.forEach { part ->
                partsArray.put(JSONObject().apply {
                    put("partNumber", part.partNumber)
                    put("etag", part.etag)
                    put("sizeBytes", part.sizeBytes)
                })
            }
            val completePayload = JSONObject().apply {
                put("key", cleanKey)
                put("uploadId", uploadId)
                put("expectedSizeBytes", totalBytes)
                put("parts", partsArray)
            }.toString()

            return executeAuthenticatedWorkerRequest(
                requestFactory = { authToken ->
                    Request.Builder()
                        .url("$WORKER_BASE_URL/api/upload/document/multipart/complete")
                        .post(ProgressByteArrayRequestBody(completePayload.toByteArray(StandardCharsets.UTF_8), JSON_MEDIA_TYPE) { _, _ -> })
                        .header("Authorization", "Bearer $authToken")
                        .header("X-App-Id", cleanAppId)
                        .apply { if (tenantId.isNotBlank()) header("X-Tenant-Id", tenantId) }
                        .build()
                }
            ) { res ->
                parseJsonUploadResponse(
                    res,
                    expectedBucket = "learning-app-documents",
                    expectedKey = cleanKey
                )
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            // Preserve the multipart uploadId so Pause -> Resume continues instead of destroying the session.
            throw cancelled
        } catch (err: Exception) {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    abortMultipartUpload(cleanKey, uploadId, cleanAppId)
                }
            }
            throw err
        }
    }

    private suspend fun <T> executeAuthenticatedWorkerRequest(
        requestFactory: (token: String) -> Request,
        parseResponse: (okhttp3.Response) -> T
    ): T = withContext(Dispatchers.IO) {
        var token = getFirebaseIdToken(forceRefresh = false)
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                val response = httpClient.newCall(requestFactory(token)).execute()
                if (response.code == 401 && attempt < 2) {
                    response.close()
                    token = getFirebaseIdToken(forceRefresh = true)
                    return@repeat
                }
                if (isRetryableWorkerStatus(response.code) && attempt < 2) {
                    response.close()
                    delay(250L * (attempt + 1))
                    return@repeat
                }
                return@withContext response.use(parseResponse)
            } catch (error: IOException) {
                lastError = error
                if (attempt < 2) {
                    delay(250L * (attempt + 1))
                } else {
                    throw error
                }
            }
        }
        throw lastError ?: CloudflareAuthException(
            "Firebase session expired or the Worker request failed. Sign in again and retry."
        )
    }

    suspend fun abortMultipartUpload(cleanKey: String, uploadId: String, appId: String) {
        val cleanAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val tenantId = TenantAuthManager.resolveBindingForAppId(cleanAppId).firebaseAuthTenantId
        val payload = JSONObject().apply {
            put("key", cleanKey)
            put("uploadId", uploadId)
        }.toString()
        withContext(Dispatchers.IO) {
            executeAuthenticatedWorkerRequest(
                requestFactory = { token ->
                    Request.Builder()
                        .url("$WORKER_BASE_URL/api/upload/document/multipart/abort")
                        .post(ProgressByteArrayRequestBody(payload.toByteArray(StandardCharsets.UTF_8), JSON_MEDIA_TYPE) { _, _ -> })
                        .header("Authorization", "Bearer $token")
                        .header("X-App-Id", cleanAppId)
                        .header("X-Tenant-Id", tenantId)
                        .build()
                }
            ) { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw parseWorkerErrorMessage(response.code, raw)
                }
                validateAbortResponse(raw)
            }
        }
    }

    suspend fun getObjectMeta(
        bucket: String,
        objectKey: String,
        appId: String? = null
    ): R2ObjectMeta? = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeKey(objectKey)
        val url = "$WORKER_BASE_URL/api/object/meta?bucket=${encodeQuery(bucket)}&key=${encodeQuery(cleanKey)}"
        val normalized = appId?.let { TenantAuthManager.normalizeInternalAppId(it) }.orEmpty()
        executeAuthenticatedWorkerRequest(
            requestFactory = { token ->
                Request.Builder()
                    .url(url)
                    .get()
                    .header("Authorization", "Bearer $token")
                    .apply {
                        if (normalized.isNotBlank() && normalized != "ALL") {
                            header("X-App-Id", normalized)
                        }
                    }
                    .build()
            }
        ) { res ->
            if (res.code == 404) return@executeAuthenticatedWorkerRequest null
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw parseWorkerErrorMessage(res.code, raw)
            val json = JSONObject(raw)
            val responseBucket = json.optString("bucket").trim()
            val responseKey = json.optString("key").trim()
            if (responseBucket.isNotBlank() && responseBucket != bucket) {
                throw IllegalStateException(
                    "Cloudflare Worker returned bucket '$responseBucket'; expected '$bucket'."
                )
            }
            if (responseKey.isNotBlank() && responseKey != cleanKey) {
                throw IllegalStateException(
                    "Cloudflare Worker returned object key '$responseKey'; expected '$cleanKey'."
                )
            }
            val metaJson = json.optJSONObject("customMetadata")
            val customMeta = mutableMapOf<String, String>()
            if (metaJson != null) {
                val keys = metaJson.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    customMeta[k] = metaJson.optString(k)
                }
            }
            R2ObjectMeta(
                bucket = responseBucket.ifBlank { bucket },
                key = responseKey.ifBlank { cleanKey },
                sizeBytes = json.optLong("sizeBytes", 0L),
                etag = json.optString("etag"),
                contentType = json.optString("contentType"),
                customMetadata = customMeta
            )
        }
    }

    suspend fun copyObject(bucket: String, sourceKey: String, destKey: String): Boolean = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("bucket", bucket)
            put("sourceKey", sanitizeKey(sourceKey))
            put("destKey", sanitizeKey(destKey))
        }.toString()
        executeAuthenticatedWorkerRequest(
            requestFactory = { token ->
                Request.Builder()
                    .url("$WORKER_BASE_URL/api/object/copy")
                    .post(ProgressByteArrayRequestBody(payload.toByteArray(StandardCharsets.UTF_8), JSON_MEDIA_TYPE) { _, _ -> })
                    .header("Authorization", "Bearer $token")
                    .build()
            }
        ) { res ->
            if (res.code == 404) return@executeAuthenticatedWorkerRequest false
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw parseWorkerErrorMessage(res.code, raw)
            true
        }
    }

    suspend fun deleteObject(
        bucket: String,
        objectKey: String,
        appId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeKey(objectKey)
        val url = "$WORKER_BASE_URL/api/object?bucket=${encodeQuery(bucket)}&key=${encodeQuery(cleanKey)}"
        val normalized = appId?.let { TenantAuthManager.normalizeInternalAppId(it) }.orEmpty()
        val deleteResponse = executeAuthenticatedWorkerRequest(
            requestFactory = { token ->
                Request.Builder()
                    .url(url)
                    .delete()
                    .header("Authorization", "Bearer $token")
                    .apply {
                        if (normalized.isNotBlank() && normalized != "ALL") {
                            header("X-App-Id", normalized)
                        }
                    }
                    .build()
            }
        ) { res ->
            if (res.code == 404) return@executeAuthenticatedWorkerRequest true
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw parseWorkerErrorMessage(res.code, raw)
            validateDeleteResponse(raw)
        }
        if (!deleteResponse) {
            throw IllegalStateException("Cloudflare Worker deletion failed for '$cleanKey'.")
        }
        val remaining = runCatching {
            getObjectMeta(bucket, cleanKey, appId = appId)
        }.getOrElse { null }
        if (remaining != null) {
            throw IllegalStateException(
                "Cloudflare R2 object '$cleanKey' still exists after deletion."
            )
        }
        true
    }

    suspend fun fetchContentJsonText(objectKey: String): String = withContext(Dispatchers.IO) {
        val cleanKey = sanitizeKey(objectKey)
        val url = buildContentCdnUrl(cleanKey)
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .build()
        httpClient.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw parseWorkerErrorMessage(res.code, raw)
            raw
        }
    }

    private suspend fun executeJsonUploadRequest(
        request: Request,
        expectedBucket: String,
        expectedKey: String
    ): R2UploadResult {
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                val response = httpClient.newCall(request).execute()
                if (isRetryableWorkerStatus(response.code) && attempt < 2) {
                    response.close()
                    delay(250L * (attempt + 1))
                    return@repeat
                }
                return response.use {
                    parseJsonUploadResponse(it, expectedBucket, expectedKey)
                }
            } catch (error: IOException) {
                lastError = error
                if (attempt < 2) {
                    delay(250L * (attempt + 1))
                } else {
                    throw error
                }
            }
        }
        throw lastError ?: IOException("Cloudflare Worker upload failed without a response.")
    }

    private fun parseJsonUploadResponse(
        response: okhttp3.Response,
        expectedBucket: String,
        expectedKey: String
    ): R2UploadResult {
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            Log.e(TAG, "Worker upload failed HTTP ${response.code}: $raw")
            throw parseWorkerErrorMessage(response.code, raw)
        }
        val json = JSONObject(raw)
        val responseBucket = json.optString("bucket").trim()
        val responseKey = json.optString("key").trim()
        validateUploadResponseContract(
            responseBucket = responseBucket,
            responseKey = responseKey,
            expectedBucket = expectedBucket,
            expectedKey = expectedKey
        )
        return R2UploadResult(
            bucket = responseBucket,
            key = responseKey,
            url = json.getString("url"),
            sizeBytes = json.optLong("sizeBytes", 0L),
            contentType = json.optString("contentType"),
            version = json.optLong("version", System.currentTimeMillis())
        )
    }

    private fun sanitizeKey(raw: String): String {
        val clean = raw.trim().trimStart('/')
        require(clean.isNotBlank() && !clean.contains("..") && !clean.contains("\\")) {
            "Invalid Cloudflare R2 object key."
        }
        return clean
    }

    private fun encodeQuery(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun encodePathSegments(key: String): String =
        key.split("/").joinToString("/") { segment ->
            URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20")
        }

    private class ProgressByteArrayRequestBody(
        private val bytes: ByteArray,
        private val mediaType: MediaType,
        private val onProgress: (written: Long, total: Long) -> Unit
    ) : RequestBody() {
        override fun contentType(): MediaType = mediaType
        override fun contentLength(): Long = bytes.size.toLong()
        override fun writeTo(sink: BufferedSink) {
            val total = bytes.size.toLong()
            var offset = 0
            val chunkSize = 64 * 1024
            while (offset < bytes.size) {
                val count = minOf(chunkSize, bytes.size - offset)
                sink.write(bytes, offset, count)
                offset += count
                onProgress(offset.toLong(), total)
            }
            sink.flush()
        }
    }
}
