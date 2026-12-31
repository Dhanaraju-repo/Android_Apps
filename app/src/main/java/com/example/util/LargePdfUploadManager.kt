package com.example.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.SampleData
import com.example.model.PdfDocumentModel
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale

import com.google.gson.reflect.TypeToken

/**
 * Upload status states for the large-PDF upload pipeline.
 */
enum class PdfUploadStatus {
    IDLE,
    PENDING,
    VALIDATING,
    UPLOADING,
    PAUSED,
    INTERRUPTED_RETRYABLE,
    VERIFYING_METADATA,
    COMPLETED,
    FAILED,
    CANCELLED
}

/**
 * File inspection summary extracted off the Main thread via Storage Access Framework.
 */
data class SelectedPdfInspectionResult(
    val uriString: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val isValid: Boolean,
    val validationError: String? = null
)

data class PdfValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null
)

data class PdfTransferMetrics(
    val bytesTransferred: Long,
    val totalBytes: Long,
    val progressPercent: Float,
    val speedBytesPerSec: Double,
    val etaSeconds: Long?,
    val formattedTransferred: String,
    val formattedTotal: String,
    val formattedSpeed: String,
    val formattedEta: String
)

data class MetadataVerificationResult(
    val isValid: Boolean,
    val verifiedSizeBytes: Long,
    val errorMessage: String? = null
)

data class DuplicateCheckResult(
    val isDuplicate: Boolean,
    val reason: String? = null
)

/**
 * Persisted upload state for private R2 transfers up to 3 GB.
 */
data class PersistedPdfUploadSession(
    val sessionId: String,
    val uploadFingerprint: String,
    val appId: String,
    val subjectId: String,
    val unitId: String,
    val topicId: String,
    val documentToReplaceId: String? = null,
    val documentToReplaceUploadedAt: Long? = null,
    val title: String,
    val fileName: String,
    val contentUriString: String,
    val storagePath: String,
    val uploadSessionUri: String? = null,
    val completedMultipartParts: List<MultipartUploadPart> = emptyList(),
    val expectedSizeBytes: Long,
    val bytesTransferred: Long = 0L,
    val isPublished: Boolean = true,
    val status: PdfUploadStatus = PdfUploadStatus.UPLOADING,
    val errorMessage: String? = null,
    val isBucketMissing: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class PdfUploadStartRequest(
    val appId: String,
    val subjectId: String,
    val unitId: String,
    val topicId: String,
    val documentToReplace: PdfDocumentModel? = null,
    val title: String,
    val fileName: String,
    val fileUri: Uri,
    val fileSizeBytes: Long,
    val isPublished: Boolean
)

data class LargePdfUploadUiState(
    val activeSession: PersistedPdfUploadSession? = null,
    val queuedSessions: List<PersistedPdfUploadSession> = emptyList(),
    val status: PdfUploadStatus = PdfUploadStatus.IDLE,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val progressPercent: Float = 0f,
    val speedBytesPerSec: Double = 0.0,
    val etaSeconds: Long? = null,
    val formattedTransferred: String = "0 B",
    val formattedTotal: String = "0 B",
    val formattedSpeed: String = "--",
    val formattedEta: String = "--",
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val isBucketMissing: Boolean = false,
    val hasResumableSessionUri: Boolean = false,
    val lastPublishedDocument: PdfDocumentModel? = null
) {
    val isBusy: Boolean
        get() = status == PdfUploadStatus.VALIDATING ||
            status == PdfUploadStatus.UPLOADING ||
            status == PdfUploadStatus.VERIFYING_METADATA

    val isUploadActiveOrPaused: Boolean
        get() = status == PdfUploadStatus.VALIDATING ||
            status == PdfUploadStatus.UPLOADING ||
            status == PdfUploadStatus.PAUSED ||
            status == PdfUploadStatus.VERIFYING_METADATA

    val pendingQueueCount: Int get() = queuedSessions.size
}

/**
 * Pure, JVM-unit-testable validation, metrics, deduplication, and verification rules
 * for large PDF uploads up to 3 GB (3 GiB = 3,221,225,472 bytes).
 */
object PdfUploadMetricsCalculator {

    const val MAX_PDF_UPLOAD_BYTES: Long = 3L * 1024L * 1024L * 1024L // 3.00 GiB
    const val STREAM_BUFFER_BYTES: Int = 64 * 1024 // 64 KB bounded buffer

    private val PDF_MAGIC = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D) // "%PDF-"

    fun startsWithPdfMagic(headerSample: ByteArray?): Boolean {
        if (headerSample == null || headerSample.size < PDF_MAGIC.size) return false
        val limit = minOf(headerSample.size, 1024)
        for (start in 0..(limit - PDF_MAGIC.size)) {
            var matched = true
            for (offset in PDF_MAGIC.indices) {
                if (headerSample[start + offset] != PDF_MAGIC[offset]) {
                    matched = false
                    break
                }
            }
            if (matched) return true
        }
        return false
    }

    fun validateCandidate(
        fileName: String,
        sizeBytes: Long,
        mimeType: String?,
        headerSample: ByteArray?
    ): PdfValidationResult {
        if (sizeBytes <= 0L) {
            return PdfValidationResult(
                isValid = false,
                errorMessage = "Selected PDF '$fileName' is empty (0 bytes) or unreadable."
            )
        }
        if (sizeBytes > MAX_PDF_UPLOAD_BYTES) {
            return PdfValidationResult(
                isValid = false,
                errorMessage = "File '$fileName' (${formatByteSize(sizeBytes)}) exceeds the maximum ${formatByteSize(MAX_PDF_UPLOAD_BYTES)} (3 GB) upload limit."
            )
        }
        if (headerSample == null || headerSample.isEmpty()) {
            return PdfValidationResult(
                isValid = false,
                errorMessage = "Could not read the selected file header. Re-select the PDF from a local or accessible storage provider."
            )
        }
        if (!startsWithPdfMagic(headerSample)) {
            return PdfValidationResult(
                isValid = false,
                errorMessage = "File '$fileName' does not contain a valid PDF header (%PDF-)."
            )
        }
        val mimeLooksPdf = mimeType.orEmpty().contains("pdf", ignoreCase = true)
        val extLooksPdf = fileName.endsWith(".pdf", ignoreCase = true)
        val magicLooksPdf = startsWithPdfMagic(headerSample)
        if (!mimeLooksPdf && !extLooksPdf && !magicLooksPdf) {
            return PdfValidationResult(
                isValid = false,
                errorMessage = "Selected file '$fileName' is not a PDF document (MIME: ${mimeType ?: "unknown"})."
            )
        }
        return PdfValidationResult(isValid = true)
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatTransferSpeed(bytesPerSecond: Double): String {
        if (bytesPerSecond <= 0.0 || !bytesPerSecond.isFinite()) return "--"
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytesPerSecond >= mb -> String.format(Locale.US, "%.2f MB/s", bytesPerSecond / mb)
            bytesPerSecond >= kb -> String.format(Locale.US, "%.1f KB/s", bytesPerSecond / kb)
            else -> String.format(Locale.US, "%.0f B/s", bytesPerSecond)
        }
    }

    fun formatEta(remainingBytes: Long, bytesPerSecond: Double): String {
        if (remainingBytes <= 0L) return "0s"
        if (bytesPerSecond <= 0.0 || !bytesPerSecond.isFinite()) return "--"
        val totalSeconds = (remainingBytes / bytesPerSecond).toLong().coerceAtLeast(1L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> String.format(Locale.US, "%dh %02dm", hours, minutes)
            minutes > 0L -> String.format(Locale.US, "%dm %02ds", minutes, seconds)
            else -> "${seconds}s"
        }
    }

    fun computeMetrics(
        bytesTransferred: Long,
        totalBytes: Long,
        deltaBytes: Long,
        deltaMillis: Long,
        previousSmoothedSpeedBps: Double
    ): PdfTransferMetrics {
        val safeTotal = totalBytes.coerceAtLeast(0L)
        val safeTransferred = if (safeTotal > 0L) {
            bytesTransferred.coerceIn(0L, safeTotal)
        } else {
            bytesTransferred.coerceAtLeast(0L)
        }
        val progress = if (safeTotal > 0L) {
            ((safeTransferred.toDouble() / safeTotal.toDouble()) * 100.0).toFloat().coerceIn(0f, 100f)
        } else {
            0f
        }

        val instantSpeedBps = if (deltaBytes > 0L && deltaMillis > 0L) {
            (deltaBytes.toDouble() * 1000.0) / deltaMillis.toDouble()
        } else {
            0.0
        }
        val smoothedSpeed = when {
            instantSpeedBps > 0.0 && previousSmoothedSpeedBps > 0.0 ->
                (0.35 * instantSpeedBps) + (0.65 * previousSmoothedSpeedBps)
            instantSpeedBps > 0.0 -> instantSpeedBps
            else -> previousSmoothedSpeedBps
        }
        val remaining = (safeTotal - safeTransferred).coerceAtLeast(0L)
        val etaSeconds = if (smoothedSpeed > 0.0 && remaining > 0L) {
            (remaining / smoothedSpeed).toLong().coerceAtLeast(1L)
        } else if (safeTotal > 0L && remaining == 0L) {
            0L
        } else {
            null
        }

        return PdfTransferMetrics(
            bytesTransferred = safeTransferred,
            totalBytes = safeTotal,
            progressPercent = progress,
            speedBytesPerSec = smoothedSpeed,
            etaSeconds = etaSeconds,
            formattedTransferred = formatByteSize(safeTransferred),
            formattedTotal = formatByteSize(safeTotal),
            formattedSpeed = formatTransferSpeed(smoothedSpeed),
            formattedEta = if (etaSeconds == null) "--" else formatEta(remaining, smoothedSpeed)
        )
    }

    fun buildUploadFingerprint(
        appId: String,
        subjectId: String,
        unitId: String,
        topicId: String,
        safeFileName: String,
        sizeBytes: Long
    ): String {
        return listOf(
            appId.trim().lowercase(Locale.US),
            subjectId.trim().lowercase(Locale.US),
            unitId.trim().lowercase(Locale.US),
            topicId.trim().lowercase(Locale.US),
            safeFileName.trim().lowercase(Locale.US),
            sizeBytes.toString()
        ).joinToString("|")
    }

    fun isDuplicateUpload(
        fingerprint: String,
        activeSession: PersistedPdfUploadSession?,
        existingDocuments: List<PdfDocumentModel>,
        appId: String,
        subjectId: String,
        unitId: String,
        topicId: String,
        safeFileName: String,
        sizeBytes: Long,
        isReplacing: Boolean,
        queuedSessions: List<PersistedPdfUploadSession> = emptyList()
    ): DuplicateCheckResult {
        if (activeSession != null &&
            activeSession.uploadFingerprint == fingerprint &&
            (activeSession.status == PdfUploadStatus.VALIDATING ||
                activeSession.status == PdfUploadStatus.UPLOADING ||
                activeSession.status == PdfUploadStatus.PAUSED ||
                activeSession.status == PdfUploadStatus.VERIFYING_METADATA)
        ) {
            return DuplicateCheckResult(
                isDuplicate = true,
                reason = "An upload for '${activeSession.fileName}' is already ${activeSession.status.name.lowercase(Locale.US).replace('_', ' ')} at this location."
            )
        }

        val queuedMatch = queuedSessions.firstOrNull { it.uploadFingerprint == fingerprint }
        if (queuedMatch != null) {
            return DuplicateCheckResult(
                isDuplicate = true,
                reason = "'${queuedMatch.fileName}' is already waiting in the upload queue for this location."
            )
        }

        if (!isReplacing) {
            val matchingDoc = existingDocuments.firstOrNull { doc ->
                doc.appId.equals(appId, ignoreCase = true) &&
                    doc.subjectId.equals(subjectId, ignoreCase = true) &&
                    doc.unitId.equals(unitId, ignoreCase = true) &&
                    doc.topicId.equals(topicId, ignoreCase = true) &&
                    doc.fileName.equals(safeFileName, ignoreCase = true) &&
                    (sizeBytes <= 0L || doc.fileSizeBytes == sizeBytes)
            }
            if (matchingDoc != null) {
                return DuplicateCheckResult(
                    isDuplicate = true,
                    reason = "Duplicate blocked: '${matchingDoc.title}' (${matchingDoc.fileName}) already exists here. Use 'Replace' on that document card to update it."
                )
            }
        }

        return DuplicateCheckResult(isDuplicate = false)
    }

    fun verifyUploadedMetadata(
        uploadedSizeBytes: Long?,
        expectedSizeBytes: Long,
        contentType: String?,
        downloadUrl: String?,
        expectedStorageKey: String? = null
    ): MetadataVerificationResult {
        val url = downloadUrl?.trim().orEmpty()
        if (url.isBlank()) {
            return MetadataVerificationResult(
                isValid = false,
                verifiedSizeBytes = 0L,
                errorMessage = "Upload verification failed: download URL could not be obtained."
            )
        }
        val isPrivateDocumentUrl = expectedStorageKey?.let {
            CloudflareR2Client.isPrivateDocumentUrlForKey(url, it)
        } ?: CloudflareR2Client.isCloudflareDocumentUrl(url)
        if (!isPrivateDocumentUrl) {
            return MetadataVerificationResult(
                isValid = false,
                verifiedSizeBytes = uploadedSizeBytes ?: expectedSizeBytes,
                errorMessage = "Upload verification failed: the PDF URL does not match its authenticated private R2 storage reference."
            )
        }
        if (contentType != null &&
            contentType.isNotBlank() &&
            !contentType.contains("pdf", ignoreCase = true) &&
            !contentType.equals("application/octet-stream", ignoreCase = true)
        ) {
            return MetadataVerificationResult(
                isValid = false,
                verifiedSizeBytes = uploadedSizeBytes ?: expectedSizeBytes,
                errorMessage = "Upload verification failed: unexpected remote content type '$contentType'."
            )
        }
        val remoteSize = uploadedSizeBytes ?: -1L
        if (expectedSizeBytes > 0L && remoteSize > 0L && remoteSize != expectedSizeBytes) {
            return MetadataVerificationResult(
                isValid = false,
                verifiedSizeBytes = remoteSize,
                errorMessage = "Incomplete upload detected: uploaded ${formatByteSize(remoteSize)} does not match expected ${formatByteSize(expectedSizeBytes)}."
            )
        }
        val finalSize = when {
            remoteSize > 0L -> remoteSize
            expectedSizeBytes > 0L -> expectedSizeBytes
            else -> 0L
        }
        return MetadataVerificationResult(
            isValid = true,
            verifiedSizeBytes = finalSize
        )
    }
}

/**
 * Lightweight SharedPreferences-backed persistence store for active/paused/interrupted
 * resumable PDF upload sessions. Stores metadata & resumable uploadSessionUri only (no file payloads).
 */
class PdfUploadSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val queueType = object : TypeToken<List<PersistedPdfUploadSession>>() {}.type

    fun saveSession(session: PersistedPdfUploadSession) {
        prefs.edit().putString(KEY_ACTIVE_SESSION, gson.toJson(session)).apply()
    }

    fun loadSession(): PersistedPdfUploadSession? {
        val raw = prefs.getString(KEY_ACTIVE_SESSION, null) ?: return null
        return try {
            gson.fromJson(raw, PersistedPdfUploadSession::class.java)
        } catch (_: Exception) {
            null
        }
    }

    fun clearSession() {
        prefs.edit().remove(KEY_ACTIVE_SESSION).apply()
    }

    fun saveQueue(queue: List<PersistedPdfUploadSession>) {
        if (queue.isEmpty()) {
            prefs.edit().remove(KEY_UPLOAD_QUEUE).apply()
        } else {
            prefs.edit().putString(KEY_UPLOAD_QUEUE, gson.toJson(queue)).apply()
        }
    }

    fun loadQueue(): List<PersistedPdfUploadSession> {
        val raw = prefs.getString(KEY_UPLOAD_QUEUE, null) ?: return emptyList()
        return try {
            gson.fromJson<List<PersistedPdfUploadSession>>(raw, queueType) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearQueue() {
        prefs.edit().remove(KEY_UPLOAD_QUEUE).apply()
    }

    companion object {
        private const val PREFS_NAME = "large_pdf_upload_sessions"
        private const val KEY_ACTIVE_SESSION = "active_resumable_pdf_session"
        private const val KEY_UPLOAD_QUEUE = "queued_pending_pdf_sessions"
    }
}

/**
 * WorkManager worker that automatically resumes an interrupted resumable PDF upload session
 * once the device regains network connectivity.
 */
class PdfResumeUploadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val store = PdfUploadSessionStore(applicationContext)
        val saved = store.loadSession() ?: return Result.success()
        if (saved.status != PdfUploadStatus.INTERRUPTED_RETRYABLE) {
            return Result.success()
        }
        val currentStatus = LargePdfUploadManager.uiState.value.status
        if (currentStatus == PdfUploadStatus.UPLOADING || currentStatus == PdfUploadStatus.VERIFYING_METADATA) {
            return Result.success()
        }
        val resumeJob = LargePdfUploadManager.resumeUpload(applicationContext)
        resumeJob?.join()
        return when (LargePdfUploadManager.uiState.value.status) {
            PdfUploadStatus.INTERRUPTED_RETRYABLE -> Result.retry()
            else -> Result.success()
        }
    }
}

/**
 * Application-scoped, lifecycle-safe manager for private R2 PDF uploads (up to 3 GB).
 * - Streams small PDFs directly and larger PDFs in bounded multipart chunks.
 * - Supports Pause, Retry, and recovery across tab switches or temporary network drops.
 * - Verifies remote size, content type, and protected URL before publishing.
 */
object LargePdfUploadManager {

    private const val TAG = "LargePdfUploadManager"
    private const val PDF_RESUME_WORK_NAME = "large_pdf_resume_upload_work"

    const val MAX_CONCURRENT_UPLOADS = 1

    private val managerScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val dispatchMutex = Mutex()
    private val _uiState = MutableStateFlow(LargePdfUploadUiState())
    val uiState: StateFlow<LargePdfUploadUiState> = _uiState.asStateFlow()

    @Volatile
    private var isTransferSlotActive = false

    @Volatile
    private var activeCloudflareUploadJob: kotlinx.coroutines.Job? = null

    @Volatile
    private var intentionalPauseRequested = false

    @Volatile
    private var intentionalCancelRequested = false

    @Volatile
    private var lastSampleTimestampMs = 0L

    @Volatile
    private var lastSampleBytes = 0L

    @Volatile
    private var lastUiUpdateMs = 0L

    @Volatile
    private var lastSessionPersistMs = 0L

    @Volatile
    private var smoothedSpeedBps = 0.0

    @Volatile
    private var sessionInitialized = false

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        if (sessionInitialized) return
        sessionInitialized = true

        managerScope.launch {
            val store = PdfUploadSessionStore(appContext)
            val savedQueue = store.loadQueue()
            val saved = store.loadSession()
            if (saved == null) {
                if (savedQueue.isNotEmpty()) {
                    _uiState.update { it.copy(queuedSessions = savedQueue) }
                }
                return@launch
            }
            // If app was killed mid-upload or mid-verification, surface as retryable/resumable
            val restoredStatus = when (saved.status) {
                PdfUploadStatus.UPLOADING,
                PdfUploadStatus.VERIFYING_METADATA,
                PdfUploadStatus.VALIDATING -> PdfUploadStatus.INTERRUPTED_RETRYABLE
                else -> saved.status
            }
            if (restoredStatus == PdfUploadStatus.CANCELLED || restoredStatus == PdfUploadStatus.COMPLETED) {
                store.clearSession()
                _uiState.update { it.copy(queuedSessions = savedQueue) }
                return@launch
            }
            val restoredSession = saved.copy(status = restoredStatus)
            if (restoredSession != saved) {
                store.saveSession(restoredSession)
            }
            val metrics = PdfUploadMetricsCalculator.computeMetrics(
                bytesTransferred = restoredSession.bytesTransferred,
                totalBytes = restoredSession.expectedSizeBytes,
                deltaBytes = 0L,
                deltaMillis = 0L,
                previousSmoothedSpeedBps = 0.0
            )
            _uiState.value = LargePdfUploadUiState(
                activeSession = restoredSession,
                queuedSessions = savedQueue,
                status = restoredStatus,
                bytesTransferred = metrics.bytesTransferred,
                totalBytes = metrics.totalBytes,
                progressPercent = metrics.progressPercent,
                speedBytesPerSec = 0.0,
                etaSeconds = null,
                formattedTransferred = metrics.formattedTransferred,
                formattedTotal = metrics.formattedTotal,
                formattedSpeed = "--",
                formattedEta = "--",
                statusMessage = when (restoredStatus) {
                    PdfUploadStatus.PAUSED -> "Paused upload restored (${metrics.formattedTransferred} / ${metrics.formattedTotal}). Resume restarts the upload."
                    PdfUploadStatus.INTERRUPTED_RETRYABLE -> "Interrupted upload found (${metrics.formattedTransferred} / ${metrics.formattedTotal}). Retry restarts the upload."
                    else -> null
                },
                errorMessage = restoredSession.errorMessage,
                isBucketMissing = restoredSession.isBucketMissing,
                hasResumableSessionUri = !restoredSession.uploadSessionUri.isNullOrBlank()
            )
        }
    }

    /**
     * Inspects a SAF content URI completely off the Main thread.
     * Reads only filename, stat/cursor size, MIME type, and up to 1 KB header bytes (%PDF- check).
     */
    suspend fun inspectSelectedUri(context: Context, uri: Uri): SelectedPdfInspectionResult =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var name = "document_${System.currentTimeMillis()}.pdf"
            var size = 0L
            val mime = resolver.getType(uri) ?: "application/pdf"

            try {
                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIndex != -1) cursor.getString(nameIndex)?.let { name = it }
                        if (sizeIndex != -1 && !cursor.isNull(sizeIndex)) {
                            size = cursor.getLong(sizeIndex)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Cursor metadata lookup failed: ${e.message}")
            }

            if (size <= 0L) {
                try {
                    resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        if (pfd.statSize > 0L) {
                            size = pfd.statSize
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "FileDescriptor size lookup failed: ${e.message}")
                }
            }

            val headerSample = try {
                resolver.openInputStream(uri)?.use { stream ->
                    val headerBuffer = ByteArray(1024)
                    var bytesRead = 0
                    while (bytesRead < headerBuffer.size) {
                        val read = stream.read(headerBuffer, bytesRead, headerBuffer.size - bytesRead)
                        if (read <= 0) break
                        bytesRead += read
                    }
                    headerBuffer.copyOf(bytesRead)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Header magic inspection failed: ${e.message}")
                null
            }

            val validation = PdfUploadMetricsCalculator.validateCandidate(
                fileName = name,
                sizeBytes = size,
                mimeType = mime,
                headerSample = headerSample
            )

            SelectedPdfInspectionResult(
                uriString = uri.toString(),
                name = name,
                sizeBytes = size,
                mimeType = mime,
                isValid = validation.isValid,
                validationError = validation.errorMessage
            )
        }

    fun startUpload(context: Context, request: PdfUploadStartRequest) {
        val appContext = context.applicationContext
        initialize(appContext)

        managerScope.launch {
            val scopeResult = runCatching {
                AdminContentLifecycleService.requireAuthorizedScope(request.appId)
            }
            if (scopeResult.isFailure) {
                val msg = scopeResult.exceptionOrNull()?.message
                    ?: "Firebase Admin sign-in is required to upload Study PDFs."
                failWithoutSession(msg, appContext)
                return@launch
            }

            val store = PdfUploadSessionStore(appContext)
            val inspection = inspectSelectedUri(appContext, request.fileUri)
            val resolvedSize = if (inspection.sizeBytes > 0L) inspection.sizeBytes else request.fileSizeBytes
            val safeFileName = (inspection.name.ifBlank { request.fileName })
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")

            if (!inspection.isValid && resolvedSize <= 0L) {
                _uiState.update { it.copy(errorMessage = inspection.validationError ?: "Selected PDF could not be read.") }
                return@launch
            }
            if (resolvedSize > PdfUploadMetricsCalculator.MAX_PDF_UPLOAD_BYTES) {
                _uiState.update {
                    it.copy(errorMessage = inspection.validationError ?: "File size exceeds 3.00 GB upload limit.")
                }
                return@launch
            }
            if (!inspection.isValid) {
                _uiState.update { it.copy(errorMessage = inspection.validationError ?: "Invalid PDF file selected.") }
                return@launch
            }

            val normalizedAppId = TenantAuthManager.normalizeInternalAppId(request.appId)
            val fingerprint = PdfUploadMetricsCalculator.buildUploadFingerprint(
                appId = normalizedAppId,
                subjectId = request.subjectId,
                unitId = request.unitId,
                topicId = request.topicId,
                safeFileName = safeFileName,
                sizeBytes = resolvedSize
            )

            val existingQueue = store.loadQueue()
            val dupCheck = PdfUploadMetricsCalculator.isDuplicateUpload(
                fingerprint = fingerprint,
                activeSession = _uiState.value.activeSession,
                existingDocuments = SampleData.pdfDocumentsState.toList(),
                appId = normalizedAppId,
                subjectId = request.subjectId,
                unitId = request.unitId,
                topicId = request.topicId,
                safeFileName = safeFileName,
                sizeBytes = resolvedSize,
                isReplacing = request.documentToReplace != null,
                queuedSessions = existingQueue
            )
            if (dupCheck.isDuplicate) {
                _uiState.update { it.copy(errorMessage = dupCheck.reason ?: "Duplicate PDF upload blocked.") }
                return@launch
            }

            val uniqueId = System.currentTimeMillis()
            val unitSegment = request.unitId.ifBlank { "subject" }
            val topicSegment = request.topicId.ifBlank { if (request.unitId.isBlank()) "subject" else "unit" }
            val storagePath = "pdf_documents/$normalizedAppId/${request.subjectId}/$unitSegment/${topicSegment}_${uniqueId}_$safeFileName"
            val durableLocalPdf = if (resolvedSize <= 150L * 1024L * 1024L) {
                com.example.data.CatalogPersistenceStore.saveLocalPdfFromUri(
                    context = appContext,
                    docId = "pdf_${request.subjectId}_${uniqueId}_$safeFileName",
                    sourceUri = request.fileUri
                )
            } else {
                null
            }
            val effectiveContentUri = durableLocalPdf?.let { Uri.fromFile(it).toString() }
                ?: request.fileUri.toString()
            val effectiveResolvedSize = durableLocalPdf?.length()?.takeIf { it > 0L } ?: resolvedSize
            val newSession = PersistedPdfUploadSession(
                sessionId = "session_$uniqueId",
                uploadFingerprint = fingerprint,
                appId = normalizedAppId,
                subjectId = request.subjectId,
                unitId = request.unitId,
                topicId = request.topicId,
                documentToReplaceId = request.documentToReplace?.id,
                documentToReplaceUploadedAt = request.documentToReplace?.uploadedAt,
                title = request.title,
                fileName = safeFileName,
                contentUriString = effectiveContentUri,
                storagePath = storagePath,
                uploadSessionUri = null,
                expectedSizeBytes = effectiveResolvedSize,
                bytesTransferred = 0L,
                isPublished = request.isPublished,
                status = PdfUploadStatus.PENDING,
                createdAt = uniqueId,
                updatedAt = uniqueId
            )

            val startImmediately = dispatchMutex.withLock {
                if (isTransferSlotActive || _uiState.value.isUploadActiveOrPaused) {
                    val updatedQueue = store.loadQueue() + newSession
                    store.saveQueue(updatedQueue)
                    FirebaseSyncManager.syncPdfUploadJobToFirestore(newSession)
                    _uiState.update {
                        it.copy(
                            queuedSessions = updatedQueue,
                            errorMessage = null,
                            statusMessage = "Queued '${newSession.fileName}' (#${updatedQueue.size} in FIFO upload queue; max $MAX_CONCURRENT_UPLOADS active)."
                        )
                    }
                    false
                } else {
                    isTransferSlotActive = true
                    true
                }
            }
            if (!startImmediately) return@launch

            val activeSession = newSession.copy(status = PdfUploadStatus.UPLOADING)
            store.saveSession(activeSession)
            FirebaseSyncManager.syncPdfUploadJobToFirestore(activeSession)
            startPrivatePdfUpload(appContext, activeSession)
        }
    }

    fun removeQueuedUpload(context: Context, sessionId: String) {
        val appContext = context.applicationContext
        managerScope.launch {
            dispatchMutex.withLock {
                val store = PdfUploadSessionStore(appContext)
                val target = store.loadQueue().firstOrNull { it.sessionId == sessionId }
                val updated = store.loadQueue().filterNot { it.sessionId == sessionId }
                store.saveQueue(updated)
                if (target != null) {
                    FirebaseSyncManager.deletePdfUploadJobFromFirestore(target.appId, target.sessionId)
                }
                _uiState.update { it.copy(queuedSessions = updated) }
            }
        }
    }

    fun clearQueue(context: Context) {
        val appContext = context.applicationContext
        managerScope.launch {
            dispatchMutex.withLock {
                val store = PdfUploadSessionStore(appContext)
                store.loadQueue().forEach { job ->
                    FirebaseSyncManager.deletePdfUploadJobFromFirestore(job.appId, job.sessionId)
                }
                store.clearQueue()
                _uiState.update { it.copy(queuedSessions = emptyList()) }
            }
        }
    }

    private fun failWithoutSession(message: String, appContext: Context? = null) {
        isTransferSlotActive = false
        appContext?.let { PdfUploadForegroundService.stop(it) }
        _uiState.update {
            it.copy(
                status = PdfUploadStatus.FAILED,
                statusMessage = null,
                errorMessage = message
            )
        }
    }

    private fun startPrivatePdfUpload(appContext: Context, session: PersistedPdfUploadSession) {
        intentionalPauseRequested = false
        intentionalCancelRequested = false
        smoothedSpeedBps = 0.0
        lastSampleTimestampMs = System.currentTimeMillis()
        lastSampleBytes = session.bytesTransferred
        lastUiUpdateMs = 0L
        lastSessionPersistMs = System.currentTimeMillis()

        val store = PdfUploadSessionStore(appContext)
        val initialMetrics = PdfUploadMetricsCalculator.computeMetrics(
            bytesTransferred = session.bytesTransferred,
            totalBytes = session.expectedSizeBytes,
            deltaBytes = 0L,
            deltaMillis = 0L,
            previousSmoothedSpeedBps = 0.0
        )

        isTransferSlotActive = true
        PdfUploadForegroundService.startOrUpdate(
            context = appContext,
            fileName = session.fileName,
            progressPercent = initialMetrics.progressPercent,
            statusText = "Starting upload (${initialMetrics.formattedTotal})"
        )

        _uiState.value = LargePdfUploadUiState(
            activeSession = session.copy(status = PdfUploadStatus.UPLOADING, errorMessage = null),
            queuedSessions = store.loadQueue(),
            status = PdfUploadStatus.UPLOADING,
            bytesTransferred = initialMetrics.bytesTransferred,
            totalBytes = initialMetrics.totalBytes,
            progressPercent = initialMetrics.progressPercent,
            speedBytesPerSec = 0.0,
            etaSeconds = null,
            formattedTransferred = initialMetrics.formattedTransferred,
            formattedTotal = initialMetrics.formattedTotal,
            formattedSpeed = "--",
            formattedEta = "--",
            statusMessage = "Starting private PDF upload...",
            errorMessage = null,
            isBucketMissing = false,
            hasResumableSessionUri = !session.uploadSessionUri.isNullOrBlank()
        )

        try {
            val fileUri = Uri.parse(session.contentUriString)
            val resolvedTenantId = TenantAuthManager.resolveBindingForAppId(session.appId).firebaseAuthTenantId

            _uiState.update {
                it.copy(statusMessage = "Streaming PDF to Private Cloudflare R2 (learning-app-documents)...")
            }

            activeCloudflareUploadJob = managerScope.launch {
                try {
                    val onStreamProgress: (Long, Long) -> Unit = { transferred, totalBytes ->
                        if (!intentionalPauseRequested && !intentionalCancelRequested) {
                            val now = System.currentTimeMillis()
                            val total = if (totalBytes > 0L) totalBytes else session.expectedSizeBytes
                            val deltaMillis = (now - lastSampleTimestampMs).coerceAtLeast(1L)
                            val deltaBytes = (transferred - lastSampleBytes).coerceAtLeast(0L)
                            val shouldSampleSpeed = deltaMillis >= 400L || deltaBytes >= 256L * 1024L

                            val metrics = if (shouldSampleSpeed) {
                                val computed = PdfUploadMetricsCalculator.computeMetrics(
                                    bytesTransferred = transferred,
                                    totalBytes = total,
                                    deltaBytes = deltaBytes,
                                    deltaMillis = deltaMillis,
                                    previousSmoothedSpeedBps = smoothedSpeedBps
                                )
                                smoothedSpeedBps = computed.speedBytesPerSec
                                lastSampleTimestampMs = now
                                lastSampleBytes = transferred
                                computed
                            } else {
                                PdfUploadMetricsCalculator.computeMetrics(
                                    bytesTransferred = transferred,
                                    totalBytes = total,
                                    deltaBytes = 0L,
                                    deltaMillis = 0L,
                                    previousSmoothedSpeedBps = smoothedSpeedBps
                                )
                            }

                            val currentSession = (_uiState.value.activeSession ?: session).copy(
                                expectedSizeBytes = total,
                                bytesTransferred = transferred,
                                status = PdfUploadStatus.UPLOADING,
                                updatedAt = now
                            )

                            if (now - lastSessionPersistMs >= 1500L) {
                                store.saveSession(currentSession)
                                lastSessionPersistMs = now
                            }

                            if (now - lastUiUpdateMs >= 200L || transferred == total) {
                                lastUiUpdateMs = now
                                PdfUploadForegroundService.startOrUpdate(
                                    context = appContext,
                                    fileName = session.fileName,
                                    progressPercent = metrics.progressPercent,
                                    statusText = "${metrics.formattedTransferred} / ${metrics.formattedTotal} (${metrics.formattedSpeed})"
                                )
                                _uiState.value = _uiState.value.copy(
                                    activeSession = currentSession,
                                    status = PdfUploadStatus.UPLOADING,
                                    bytesTransferred = metrics.bytesTransferred,
                                    totalBytes = metrics.totalBytes,
                                    progressPercent = metrics.progressPercent,
                                    speedBytesPerSec = metrics.speedBytesPerSec,
                                    etaSeconds = metrics.etaSeconds,
                                    formattedTransferred = metrics.formattedTransferred,
                                    formattedTotal = metrics.formattedTotal,
                                    formattedSpeed = metrics.formattedSpeed,
                                    formattedEta = metrics.formattedEta,
                                    statusMessage = "Uploading PDF (${metrics.formattedTransferred} / ${metrics.formattedTotal})...",
                                    errorMessage = null,
                                    isBucketMissing = false
                                )
                            }
                        }
                    }

                    val uploadResult = CloudflareR2Client.uploadPrivatePdfUri(
                        context = appContext,
                        objectKey = session.storagePath,
                        pdfUri = fileUri,
                        totalBytes = session.expectedSizeBytes,
                        appId = session.appId,
                        tenantId = resolvedTenantId,
                        isCancelled = { intentionalPauseRequested || intentionalCancelRequested },
                        onProgress = onStreamProgress,
                        resumeUploadId = session.uploadSessionUri.orEmpty(),
                        completedParts = session.completedMultipartParts,
                        onResumeState = { uploadId, parts, transferred ->
                            val resumed = session.copy(
                                uploadSessionUri = uploadId,
                                completedMultipartParts = parts,
                                bytesTransferred = transferred,
                                status = PdfUploadStatus.UPLOADING,
                                updatedAt = System.currentTimeMillis()
                            )
                            store.saveSession(resumed)
                            _uiState.update {
                                it.copy(
                                    activeSession = resumed,
                                    hasResumableSessionUri = uploadId.isNotBlank()
                                )
                            }
                        }
                    )

                    activeCloudflareUploadJob = null
                    cancelScheduledResumeWork(appContext)
                    val latestSession = (_uiState.value.activeSession ?: session).copy(
                        bytesTransferred = uploadResult.sizeBytes,
                        status = PdfUploadStatus.VERIFYING_METADATA,
                        updatedAt = System.currentTimeMillis()
                    )
                    store.saveSession(latestSession)
                    _uiState.update {
                        it.copy(
                            activeSession = latestSession,
                            status = PdfUploadStatus.VERIFYING_METADATA,
                            progressPercent = 99.5f,
                            statusMessage = "Verifying PDF & publishing metadata..."
                        )
                    }

                    verifyAndPublishCloudflareUpload(appContext, latestSession, uploadResult)
                } catch (ex: kotlinx.coroutines.CancellationException) {
                    activeCloudflareUploadJob = null
                    isTransferSlotActive = false
                    PdfUploadForegroundService.stop(appContext)
                    if (intentionalCancelRequested) {
                        store.clearSession()
                        _uiState.value = LargePdfUploadUiState(
                            status = PdfUploadStatus.CANCELLED,
                            statusMessage = "Upload cancelled."
                        )
                    }
                } catch (ex: Exception) {
                    activeCloudflareUploadJob = null
                    isTransferSlotActive = false
                    PdfUploadForegroundService.stop(appContext)
                    if (intentionalCancelRequested) {
                        store.clearSession()
                        _uiState.value = LargePdfUploadUiState(
                            status = PdfUploadStatus.CANCELLED,
                            statusMessage = "Upload cancelled."
                        )
                        return@launch
                    }
                    if (intentionalPauseRequested) {
                        return@launch
                    }

                    val currentSession = _uiState.value.activeSession ?: session
                    val isNetworkRetryable = isRecoverableNetworkFailure(ex)
                    val nextStatus = if (isNetworkRetryable) {
                        PdfUploadStatus.INTERRUPTED_RETRYABLE
                    } else {
                        PdfUploadStatus.FAILED
                    }
                    val message = if (isNetworkRetryable) {
                        "Network interrupted while uploading to Cloudflare R2. Tap Resume/Retry or wait for auto-resume when back online."
                    } else {
                        ex.localizedMessage ?: ex.message ?: "Cloudflare R2 PDF upload failed."
                    }
                    val errText = ex.message.orEmpty()
                    val isStaleMultipartSession = !currentSession.uploadSessionUri.isNullOrBlank() && (
                        errText.contains("NoSuchUpload", ignoreCase = true) ||
                            errText.contains("uploadId", ignoreCase = true) ||
                            errText.contains("multipart", ignoreCase = true) ||
                            errText.contains("HTTP 404", ignoreCase = true) ||
                            errText.contains("not found", ignoreCase = true)
                        )
                    val updatedSession = currentSession.copy(
                        status = nextStatus,
                        errorMessage = if (isStaleMultipartSession) {
                            "$message Tap Retry to restart the upload cleanly."
                        } else {
                            message
                        },
                        uploadSessionUri = if (isStaleMultipartSession) null else currentSession.uploadSessionUri,
                        completedMultipartParts = if (isStaleMultipartSession) emptyList() else currentSession.completedMultipartParts,
                        bytesTransferred = if (isStaleMultipartSession) 0L else currentSession.bytesTransferred,
                        isBucketMissing = false,
                        updatedAt = System.currentTimeMillis()
                    )
                    store.saveSession(updatedSession)
                    if (isNetworkRetryable) {
                        scheduleAutoResumeOnNetwork(appContext)
                    }
                    val metrics = PdfUploadMetricsCalculator.computeMetrics(
                        bytesTransferred = updatedSession.bytesTransferred,
                        totalBytes = updatedSession.expectedSizeBytes,
                        deltaBytes = 0L,
                        deltaMillis = 0L,
                        previousSmoothedSpeedBps = 0.0
                    )
                    _uiState.value = _uiState.value.copy(
                        activeSession = updatedSession,
                        status = nextStatus,
                        bytesTransferred = metrics.bytesTransferred,
                        totalBytes = metrics.totalBytes,
                        progressPercent = metrics.progressPercent,
                        speedBytesPerSec = 0.0,
                        etaSeconds = null,
                        formattedTransferred = metrics.formattedTransferred,
                        formattedTotal = metrics.formattedTotal,
                        formattedSpeed = "--",
                        formattedEta = "--",
                        statusMessage = null,
                        errorMessage = updatedSession.errorMessage,
                        isBucketMissing = false
                    )
                }
            }
        } catch (e: Exception) {
            activeCloudflareUploadJob = null
            isTransferSlotActive = false
            PdfUploadForegroundService.stop(appContext)
            val failedSession = session.copy(
                status = PdfUploadStatus.FAILED,
                errorMessage = "Could not start upload: ${e.localizedMessage ?: e.message}",
                updatedAt = System.currentTimeMillis()
            )
            store.saveSession(failedSession)
            _uiState.update {
                it.copy(
                    activeSession = failedSession,
                    status = PdfUploadStatus.FAILED,
                    statusMessage = null,
                    errorMessage = failedSession.errorMessage
                )
            }
        }
    }

    private suspend fun verifyAndPublishCloudflareUpload(
        appContext: Context,
        session: PersistedPdfUploadSession,
        uploadResult: R2UploadResult
    ) {
        val store = PdfUploadSessionStore(appContext)
        try {
            val storedObject = CloudflareR2Client.getObjectMeta(
                bucket = CloudflareR2Client.BUCKET_DOCUMENTS,
                objectKey = session.storagePath
            ) ?: throw IOException("PDF upload completed, but the object was not found in private R2 storage.")
            if (!storedObject.customMetadata["appId"].equals(session.appId, ignoreCase = true)) {
                throw SecurityException("PDF storage verification failed: the object belongs to a different exam app.")
            }
            val resolvedTenantId = TenantAuthManager.resolveBindingForAppId(session.appId).firebaseAuthTenantId
            if (!storedObject.customMetadata["tenantId"].equals(resolvedTenantId, ignoreCase = true)) {
                throw SecurityException("PDF storage verification failed: the object belongs to a different Firebase tenant.")
            }
            val verification = PdfUploadMetricsCalculator.verifyUploadedMetadata(
                uploadedSizeBytes = storedObject.sizeBytes,
                expectedSizeBytes = session.expectedSizeBytes,
                contentType = storedObject.contentType,
                downloadUrl = uploadResult.url,
                expectedStorageKey = session.storagePath
            )

            if (!verification.isValid) {
                val failed = session.copy(
                    status = PdfUploadStatus.FAILED,
                    errorMessage = verification.errorMessage,
                    updatedAt = System.currentTimeMillis()
                )
                store.saveSession(failed)
                _uiState.update {
                    it.copy(
                        activeSession = failed,
                        status = PdfUploadStatus.FAILED,
                        statusMessage = null,
                        errorMessage = verification.errorMessage
                    )
                }
                return
            }

            val now = System.currentTimeMillis()
            val unitSeg = session.unitId.ifBlank { "subject" }
            val topicSeg = session.topicId.ifBlank { if (session.unitId.isBlank()) "subject" else "unit" }
            val docId = session.documentToReplaceId ?: "pdf_${session.appId}_${session.subjectId}_${unitSeg}_${topicSeg}_${session.createdAt}"
            val pdfDoc = PdfDocumentModel(
                id = docId,
                appId = session.appId,
                subjectId = session.subjectId,
                unitId = session.unitId,
                topicId = session.topicId,
                title = session.title,
                fileName = session.fileName,
                pdfUrl = CloudflareR2Client.buildPrivateDocumentUrl(session.storagePath),
                fileSizeBytes = verification.verifiedSizeBytes,
                isPublished = session.isPublished,
                uploadedAt = session.documentToReplaceUploadedAt ?: now,
                updatedAt = now,
                tenantId = resolvedTenantId,
                storagePath = session.storagePath,
                publicationStatus = if (session.isPublished) "PUBLISHED" else "DRAFT"
            )

            val firestoreSyncResult = FirebaseSyncManager.syncPdfDocumentToFirestoreAndAwait(pdfDoc)
            if (firestoreSyncResult.isFailure) {
                throw (firestoreSyncResult.exceptionOrNull()
                    ?: Exception("PDF uploaded, but saving Firestore metadata failed."))
            }

            if (firestoreSyncResult.isSuccess) {
                FirebaseSyncManager.bumpLiveContentVersion(
                    appId = session.appId,
                    section = "study_pdf",
                    contentKey = session.storagePath,
                    contentUrl = pdfDoc.pdfUrl
                )
            }

            withContext(Dispatchers.Main) {
                SampleData.savePdfDocument(pdfDoc)
            }

            store.clearSession()
            FirebaseSyncManager.deletePdfUploadJobFromFirestoreAndAwait(session.appId, session.sessionId)
            val remainingQueue = store.loadQueue()
            _uiState.value = LargePdfUploadUiState(
                activeSession = null,
                queuedSessions = remainingQueue,
                status = PdfUploadStatus.COMPLETED,
                bytesTransferred = verification.verifiedSizeBytes,
                totalBytes = verification.verifiedSizeBytes,
                progressPercent = 100f,
                formattedTransferred = PdfUploadMetricsCalculator.formatByteSize(verification.verifiedSizeBytes),
                formattedTotal = PdfUploadMetricsCalculator.formatByteSize(verification.verifiedSizeBytes),
                formattedSpeed = "Verified",
                formattedEta = "Done",
                statusMessage = "Verified & published in Private R2 (${PdfUploadMetricsCalculator.formatByteSize(verification.verifiedSizeBytes)}).",
                lastPublishedDocument = pdfDoc
            )
            if (remainingQueue.isNotEmpty()) {
                processNextQueuedUpload(appContext)
            }
        } catch (e: Exception) {
            val message = e.localizedMessage ?: e.message ?: "Failed to publish Private R2 PDF metadata."
            val failed = session.copy(
                status = PdfUploadStatus.FAILED,
                errorMessage = message,
                isBucketMissing = false,
                updatedAt = System.currentTimeMillis()
            )
            store.saveSession(failed)
            FirebaseSyncManager.syncPdfUploadJobToFirestore(failed)
            _uiState.update {
                it.copy(
                    activeSession = failed,
                    status = PdfUploadStatus.FAILED,
                    statusMessage = null,
                    errorMessage = message,
                    isBucketMissing = false
                )
            }
        } finally {
            isTransferSlotActive = false
            PdfUploadForegroundService.stop(appContext)
        }
    }

    fun pauseUpload(context: Context) {
        val appContext = context.applicationContext
        cancelScheduledResumeWork(appContext)
        isTransferSlotActive = false
        PdfUploadForegroundService.stop(appContext)
        val cfJob = activeCloudflareUploadJob
        if (cfJob != null) {
            intentionalPauseRequested = true
            cfJob.cancel()
            activeCloudflareUploadJob = null
        }
        val currentSession = _uiState.value.activeSession ?: PdfUploadSessionStore(appContext).loadSession()
        if (currentSession != null) {
            val paused = currentSession.copy(
                status = PdfUploadStatus.PAUSED,
                updatedAt = System.currentTimeMillis()
            )
            PdfUploadSessionStore(appContext).saveSession(paused)
            _uiState.update {
                it.copy(
                    activeSession = paused,
                    status = PdfUploadStatus.PAUSED,
                    formattedSpeed = "Paused",
                    formattedEta = "--",
                    statusMessage = "Upload stopped at ${it.formattedTransferred} / ${it.formattedTotal}. Resume continues from the last completed multipart part."
                )
            }
        }
    }

    fun resumeUpload(context: Context): kotlinx.coroutines.Job? {
        val appContext = context.applicationContext
        cancelScheduledResumeWork(appContext)
        val session = _uiState.value.activeSession ?: PdfUploadSessionStore(appContext).loadSession() ?: return null
        return managerScope.launch {
            val scopeResult = runCatching {
                AdminContentLifecycleService.requireAuthorizedScope(session.appId)
            }
            if (scopeResult.isFailure) {
                val authError = scopeResult.exceptionOrNull()?.message
                    ?: "Firebase Admin sign-in is required to resume this upload."
                val paused = session.copy(
                    status = PdfUploadStatus.INTERRUPTED_RETRYABLE,
                    errorMessage = authError,
                    updatedAt = System.currentTimeMillis()
                )
                PdfUploadSessionStore(appContext).saveSession(paused)
                _uiState.update {
                    it.copy(
                        activeSession = paused,
                        status = PdfUploadStatus.INTERRUPTED_RETRYABLE,
                        errorMessage = authError
                    )
                }
                return@launch
            }

            val slotAcquired = dispatchMutex.withLock {
                if (isTransferSlotActive) {
                    false
                } else {
                    isTransferSlotActive = true
                    true
                }
            }
            if (!slotAcquired) return@launch

            val uri = Uri.parse(session.contentUriString)
            val isReadable = try {
                if (uri.scheme.equals("file", ignoreCase = true)) {
                    val path = uri.path
                    !path.isNullOrBlank() && java.io.File(path).let { it.exists() && it.canRead() && it.length() > 0L }
                } else {
                    appContext.contentResolver.openInputStream(uri)?.use { true } ?: false
                }
            } catch (_: Exception) {
                false
            }
            if (!isReadable) {
                isTransferSlotActive = false
                PdfUploadForegroundService.stop(appContext)
                val failed = session.copy(
                    status = PdfUploadStatus.FAILED,
                    errorMessage = "Read permission to the selected PDF expired. Please re-select the PDF file and start upload again.",
                    updatedAt = System.currentTimeMillis()
                )
                PdfUploadSessionStore(appContext).saveSession(failed)
                _uiState.update {
                    it.copy(
                        activeSession = failed,
                        status = PdfUploadStatus.FAILED,
                        errorMessage = failed.errorMessage
                    )
                }
                return@launch
            }
            val hasValidMultipartResume = !session.uploadSessionUri.isNullOrBlank() &&
                session.completedMultipartParts.isNotEmpty()
            val resumedBytes = if (hasValidMultipartResume) {
                session.completedMultipartParts.sumOf { it.sizeBytes.toLong() }
            } else {
                0L
            }
            startPrivatePdfUpload(
                appContext,
                session.copy(
                    bytesTransferred = resumedBytes,
                    uploadSessionUri = if (hasValidMultipartResume) session.uploadSessionUri else null,
                    completedMultipartParts = if (hasValidMultipartResume) session.completedMultipartParts else emptyList(),
                    status = PdfUploadStatus.UPLOADING,
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun retryUpload(context: Context) {
        val appContext = context.applicationContext
        val session = _uiState.value.activeSession ?: PdfUploadSessionStore(appContext).loadSession() ?: return
        _uiState.update { it.copy(errorMessage = null, isBucketMissing = false) }
        if (!ConnectivityObserver.isOnline.value) {
            val waiting = session.copy(
                status = PdfUploadStatus.INTERRUPTED_RETRYABLE,
                errorMessage = "Device appears offline. Session queued and will resume automatically when internet reconnects.",
                updatedAt = System.currentTimeMillis()
            )
            PdfUploadSessionStore(appContext).saveSession(waiting)
            scheduleAutoResumeOnNetwork(appContext)
            _uiState.update {
                it.copy(
                    activeSession = waiting,
                    status = PdfUploadStatus.INTERRUPTED_RETRYABLE,
                    errorMessage = waiting.errorMessage
                )
            }
            return
        }
        resumeUpload(appContext)
    }

    fun cancelUpload(context: Context) {
        val appContext = context.applicationContext
        intentionalCancelRequested = true
        intentionalPauseRequested = false
        cancelScheduledResumeWork(appContext)
        isTransferSlotActive = false
        PdfUploadForegroundService.stop(appContext)

        activeCloudflareUploadJob?.cancel()
        activeCloudflareUploadJob = null


        val store = PdfUploadSessionStore(appContext)
        _uiState.value.activeSession?.let { active ->
            val uploadId = active.uploadSessionUri.orEmpty()
            if (uploadId.isNotBlank()) {
                managerScope.launch {
                    try {
                        CloudflareR2Client.abortMultipartUpload(
                            cleanKey = active.storagePath,
                            uploadId = uploadId,
                            appId = active.appId
                        )
                    } catch (error: Exception) {
                        val message =
                            "Upload was cancelled, but the Cloudflare multipart upload could not be aborted: " +
                                (error.localizedMessage ?: error.message ?: "unknown error")
                        android.util.Log.e("LargePdfUploadManager", message, error)
                        _uiState.update {
                            it.copy(statusMessage = message, errorMessage = message)
                        }
                    }
                }
            }
            FirebaseSyncManager.deletePdfUploadJobFromFirestore(active.appId, active.sessionId)
        }
        store.clearSession()
        val remainingQueue = store.loadQueue()
        _uiState.value = LargePdfUploadUiState(
            queuedSessions = remainingQueue,
            status = PdfUploadStatus.IDLE,
            statusMessage = null,
            errorMessage = null
        )
        if (remainingQueue.isNotEmpty()) {
            processNextQueuedUpload(appContext)
        }
    }

    private fun processNextQueuedUpload(appContext: Context) {
        managerScope.launch {
            val nextSession = dispatchMutex.withLock {
                if (isTransferSlotActive) {
                    null
                } else {
                    val store = PdfUploadSessionStore(appContext)
                    val queue = store.loadQueue()
                    if (queue.isEmpty()) {
                        null
                    } else {
                        val head = queue.first()
                        val remaining = queue.drop(1)
                        store.saveQueue(remaining)
                        val activeHead = head.copy(status = PdfUploadStatus.UPLOADING, updatedAt = System.currentTimeMillis())
                        store.saveSession(activeHead)
                        FirebaseSyncManager.syncPdfUploadJobToFirestore(activeHead)
                        isTransferSlotActive = true
                        activeHead
                    }
                }
            } ?: return@launch

            startPrivatePdfUpload(appContext, nextSession)
        }
    }

    fun clearCompletedOrDismissError(context: Context) {
        val current = _uiState.value.status
        if (current == PdfUploadStatus.COMPLETED || current == PdfUploadStatus.CANCELLED || current == PdfUploadStatus.FAILED) {
            if (current == PdfUploadStatus.FAILED) {
                PdfUploadSessionStore(context.applicationContext).clearSession()
            }
            _uiState.update {
                LargePdfUploadUiState(queuedSessions = it.queuedSessions)
            }
        }
    }

    private fun isRecoverableNetworkFailure(ex: Exception): Boolean {
        if (!ConnectivityObserver.isOnline.value) return true
        if (ex is SecurityException || ex is CloudflareSubscriptionRequiredException ||
            ex is CloudflareWorkerException
        ) return false
        return ex is IOException
    }

    private fun scheduleAutoResumeOnNetwork(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val workRequest = OneTimeWorkRequestBuilder<PdfResumeUploadWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(PDF_RESUME_WORK_NAME, ExistingWorkPolicy.REPLACE, workRequest)
        } catch (e: Exception) {
            Log.w(TAG, "Could not schedule WorkManager auto-resume: ${e.message}")
        }
    }

    private fun cancelScheduledResumeWork(context: Context) {
        try {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PDF_RESUME_WORK_NAME)
        } catch (_: Exception) {
        }
    }
}
