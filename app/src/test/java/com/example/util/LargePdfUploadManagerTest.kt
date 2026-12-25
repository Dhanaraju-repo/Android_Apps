package com.example.util

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.model.PdfDocumentModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class LargePdfUploadManagerTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PdfUploadSessionStore(context).clearSession()
    }

    @Test
    fun `validateCandidate accepts 50MB 100MB 500MB 1GB and exact 3GB PDF tiers and rejects 0B or over 3GB`() {
        val validHeader = "%PDF-1.7\n".toByteArray()
        val tiers = listOf(
            50L * 1024 * 1024,
            100L * 1024 * 1024,
            500L * 1024 * 1024,
            1L * 1024 * 1024 * 1024,
            3L * 1024 * 1024 * 1024 // Exact 3 GiB boundary
        )

        tiers.forEach { size ->
            val result = PdfUploadMetricsCalculator.validateCandidate(
                fileName = "appsc_notes_${size}.pdf",
                sizeBytes = size,
                mimeType = "application/pdf",
                headerSample = validHeader
            )
            assertTrue("Expected size $size bytes to pass validation: ${result.errorMessage}", result.isValid)
        }

        val emptyResult = PdfUploadMetricsCalculator.validateCandidate(
            fileName = "empty.pdf",
            sizeBytes = 0L,
            mimeType = "application/pdf",
            headerSample = validHeader
        )
        assertFalse("0-byte PDF must be rejected", emptyResult.isValid)

        val overLimitResult = PdfUploadMetricsCalculator.validateCandidate(
            fileName = "too_big.pdf",
            sizeBytes = PdfUploadMetricsCalculator.MAX_PDF_UPLOAD_BYTES + 1L,
            mimeType = "application/pdf",
            headerSample = validHeader
        )
        assertFalse("Files larger than 3 GB must be rejected", overLimitResult.isValid)
        assertTrue(overLimitResult.errorMessage.orEmpty().contains("3.00 GB"))
    }

    @Test
    fun `validateCandidate rejects disguised non-PDF files via header magic bytes`() {
        val fakePdfBytes = "<html><body>Not a PDF</body></html>".toByteArray()
        val result = PdfUploadMetricsCalculator.validateCandidate(
            fileName = "disguised.pdf",
            sizeBytes = 1024L * 1024L,
            mimeType = "application/pdf",
            headerSample = fakePdfBytes
        )
        assertFalse("File without %PDF- magic header must be rejected", result.isValid)
        assertTrue(result.errorMessage.orEmpty().contains("%PDF-"))
    }

    @Test
    fun `validateCandidate rejects unreadable headers even when file name and MIME claim PDF`() {
        val result = PdfUploadMetricsCalculator.validateCandidate(
            fileName = "notes.pdf",
            sizeBytes = 1024L,
            mimeType = "application/pdf",
            headerSample = null
        )

        assertFalse(result.isValid)
        assertTrue(result.errorMessage.orEmpty().contains("Could not read the selected file header"))
    }

    @Test
    fun `inspectSelectedUri inspects a 3GB sparse PDF file off Main thread with O(1) RAM`() = runBlocking {
        val sparseFile = File.createTempFile("sparse_3gb_test_", ".pdf", context.cacheDir)
        try {
            val targetSize = 3L * 1024L * 1024L * 1024L
            RandomAccessFile(sparseFile, "rw").use { raf ->
                raf.write("%PDF-1.7\n%Sparse large PDF header\n".toByteArray())
                raf.setLength(targetSize)
            }

            val inspection = LargePdfUploadManager.inspectSelectedUri(context, Uri.fromFile(sparseFile))
            assertTrue("3 GB sparse PDF should pass metadata & magic inspection: ${inspection.validationError}", inspection.isValid)
            assertEquals(targetSize, inspection.sizeBytes)
            assertNull(inspection.validationError)
        } finally {
            sparseFile.delete()
        }
    }

    @Test
    fun `computeMetrics formats progress bytes speed and ETA accurately across multi-GB tiers`() {
        val total3Gb = 3L * 1024L * 1024L * 1024L
        val transferred1_5Gb = total3Gb / 2L
        val metrics = PdfUploadMetricsCalculator.computeMetrics(
            bytesTransferred = transferred1_5Gb,
            totalBytes = total3Gb,
            deltaBytes = 10L * 1024L * 1024L, // 10 MB transferred in last 1000 ms => 10 MB/s
            deltaMillis = 1000L,
            previousSmoothedSpeedBps = 0.0
        )

        assertEquals(50.0f, metrics.progressPercent, 0.1f)
        assertEquals("1.50 GB", metrics.formattedTransferred)
        assertEquals("3.00 GB", metrics.formattedTotal)
        assertEquals("10.00 MB/s", metrics.formattedSpeed)
        assertNotNull(metrics.etaSeconds)
        assertTrue("ETA should remain formatted in minutes/seconds", metrics.formattedEta.contains("m"))

        val model = PdfDocumentModel(
            id = "doc_3gb",
            fileSizeBytes = total3Gb
        )
        assertEquals("3.00 GB", model.formattedFileSize)
    }

    @Test
    fun `session store persists and restores resumable uploadSessionUri across lifecycle and clears on cancel`() {
        val store = PdfUploadSessionStore(context)
        val sessionUri = "https://firebasestorage.googleapis.com/v0/b/test/o?upload_id=RESUMABLE_SESSION_XYZ"
        val fingerprint = PdfUploadMetricsCalculator.buildUploadFingerprint(
            appId = "tn-andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_history",
            unitId = "unit_1",
            topicId = "topic_2",
            safeFileName = "indian_history_1gb.pdf",
            sizeBytes = 1024L * 1024L * 1024L
        )
        val session = PersistedPdfUploadSession(
            sessionId = "session_1",
            uploadFingerprint = fingerprint,
            appId = "tn-andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_history",
            unitId = "unit_1",
            topicId = "topic_2",
            title = "Indian History 1GB Compendium",
            fileName = "indian_history_1gb.pdf",
            contentUriString = "content://com.android.providers.downloads.documents/document/42",
            storagePath = "pdf_documents/tn-andhra-pradesh-appsc-group-2-en/subj_history/unit_1/topic_2_indian_history_1gb.pdf",
            uploadSessionUri = sessionUri,
            completedMultipartParts = listOf(
                MultipartUploadPart(partNumber = 1, etag = "etag-1", sizeBytes = 10 * 1024 * 1024),
                MultipartUploadPart(partNumber = 2, etag = "etag-2", sizeBytes = 10 * 1024 * 1024)
            ),
            expectedSizeBytes = 1024L * 1024L * 1024L,
            bytesTransferred = 536_870_912L,
            status = PdfUploadStatus.PAUSED
        )

        store.saveSession(session)
        val restored = store.loadSession()
        assertNotNull(restored)
        assertEquals(sessionUri, restored!!.uploadSessionUri)
        assertEquals(2, restored.completedMultipartParts.size)
        assertEquals(2, restored.completedMultipartParts.last().partNumber)
        assertEquals(PdfUploadStatus.PAUSED, restored.status)
        assertEquals(536_870_912L, restored.bytesTransferred)

        store.clearSession()
        assertNull("Cleared/cancelled upload must leave no persisted resumable session", store.loadSession())
    }

    @Test
    fun `isDuplicateUpload blocks active concurrent uploads and existing documents unless replacing`() {
        val size500Mb = 500L * 1024L * 1024L
        val fingerprint = PdfUploadMetricsCalculator.buildUploadFingerprint(
            appId = "tn-andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_polity",
            unitId = "unit_1",
            topicId = "",
            safeFileName = "polity_master.pdf",
            sizeBytes = size500Mb
        )

        val active = PersistedPdfUploadSession(
            sessionId = "s1",
            uploadFingerprint = fingerprint,
            appId = "tn-andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_polity",
            unitId = "unit_1",
            topicId = "",
            title = "Polity Master",
            fileName = "polity_master.pdf",
            contentUriString = "content://docs/1",
            storagePath = "pdf_documents/path",
            expectedSizeBytes = size500Mb,
            status = PdfUploadStatus.UPLOADING
        )

        val activeCheck = PdfUploadMetricsCalculator.isDuplicateUpload(
            fingerprint = fingerprint,
            activeSession = active,
            existingDocuments = emptyList(),
            appId = "tn-andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_polity",
            unitId = "unit_1",
            topicId = "",
            safeFileName = "polity_master.pdf",
            sizeBytes = size500Mb,
            isReplacing = false
        )
        assertTrue("Active concurrent upload must block duplicates", activeCheck.isDuplicate)

        val existingDoc = PdfDocumentModel(
            id = "pdf_existing",
            appId = "tn-andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_polity",
            unitId = "unit_1",
            topicId = "",
            title = "Polity Master",
            fileName = "polity_master.pdf",
            pdfUrl = "https://example.com/polity.pdf",
            fileSizeBytes = size500Mb
        )

        val existingCheck = PdfUploadMetricsCalculator.isDuplicateUpload(
            fingerprint = fingerprint,
            activeSession = null,
            existingDocuments = listOf(existingDoc),
            appId = "tn-andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_polity",
            unitId = "unit_1",
            topicId = "",
            safeFileName = "polity_master.pdf",
            sizeBytes = size500Mb,
            isReplacing = false
        )
        assertTrue("Duplicate publication must be blocked when not replacing", existingCheck.isDuplicate)

        val replaceCheck = PdfUploadMetricsCalculator.isDuplicateUpload(
            fingerprint = fingerprint,
            activeSession = null,
            existingDocuments = listOf(existingDoc),
            appId = "tn-andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_polity",
            unitId = "unit_1",
            topicId = "",
            safeFileName = "polity_master.pdf",
            sizeBytes = size500Mb,
            isReplacing = true
        )
        assertFalse("Explicit Replace operation must be allowed", replaceCheck.isDuplicate)
    }

    @Test
    fun `verifyUploadedMetadata prevents incomplete publication on size or contentType mismatch`() {
        val expected1Gb = 1L * 1024L * 1024L * 1024L

        val sizeMismatch = PdfUploadMetricsCalculator.verifyUploadedMetadata(
            uploadedSizeBytes = expected1Gb - 4096L,
            expectedSizeBytes = expected1Gb,
            contentType = "application/pdf",
            downloadUrl = "https://app-api.learning-academy.in/documents/pdf_documents/appsc-group2/test.pdf"
        )
        assertFalse("Partial byte size mismatch must block publication", sizeMismatch.isValid)

        val badMime = PdfUploadMetricsCalculator.verifyUploadedMetadata(
            uploadedSizeBytes = expected1Gb,
            expectedSizeBytes = expected1Gb,
            contentType = "text/html",
            downloadUrl = "https://app-api.learning-academy.in/documents/pdf_documents/appsc-group2/test.pdf"
        )
        assertFalse("Unexpected non-PDF contentType must block publication", badMime.isValid)

        val emptyUrl = PdfUploadMetricsCalculator.verifyUploadedMetadata(
            uploadedSizeBytes = expected1Gb,
            expectedSizeBytes = expected1Gb,
            contentType = "application/pdf",
            downloadUrl = ""
        )
        assertFalse("Blank downloadUrl must block publication", emptyUrl.isValid)

        val publicStorageUrl = PdfUploadMetricsCalculator.verifyUploadedMetadata(
            uploadedSizeBytes = expected1Gb,
            expectedSizeBytes = expected1Gb,
            contentType = "application/pdf",
            downloadUrl = "https://firebasestorage.googleapis.com/v0/b/bucket/o/large.pdf?alt=media&token=public-token"
        )
        assertFalse("Firebase token URLs must not be published as private PDFs", publicStorageUrl.isValid)

        val wrongStoragePath = PdfUploadMetricsCalculator.verifyUploadedMetadata(
            uploadedSizeBytes = expected1Gb,
            expectedSizeBytes = expected1Gb,
            contentType = "application/pdf",
            downloadUrl = "https://app-api.learning-academy.in/documents/pdf_documents/appsc-group2/other.pdf",
            expectedStorageKey = "pdf_documents/appsc-group2/large.pdf"
        )
        assertFalse("Published private URL must reference the uploaded object key", wrongStoragePath.isValid)

        val valid3Gb = PdfUploadMetricsCalculator.verifyUploadedMetadata(
            uploadedSizeBytes = 3L * 1024L * 1024L * 1024L,
            expectedSizeBytes = 3L * 1024L * 1024L * 1024L,
            contentType = "application/pdf",
            downloadUrl = "https://app-api.learning-academy.in/documents/pdf_documents/appsc-group2/large.pdf",
            expectedStorageKey = "pdf_documents/appsc-group2/large.pdf"
        )
        assertTrue("Exact verified 3 GB upload must succeed", valid3Gb.isValid)
        assertEquals(3L * 1024L * 1024L * 1024L, valid3Gb.verifiedSizeBytes)
    }

    @Test
    fun `session store persists FIFO multi-file queue and blocks duplicate queued uploads`() {
        val store = PdfUploadSessionStore(context)
        store.clearQueue()

        val fp1 = PdfUploadMetricsCalculator.buildUploadFingerprint(
            appId = "andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_1",
            unitId = "unit_1",
            topicId = "",
            safeFileName = "part1_500mb.pdf",
            sizeBytes = 500L * 1024L * 1024L
        )
        val fp2 = PdfUploadMetricsCalculator.buildUploadFingerprint(
            appId = "andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_1",
            unitId = "unit_2",
            topicId = "",
            safeFileName = "part2_1gb.pdf",
            sizeBytes = 1024L * 1024L * 1024L
        )

        val item1 = PersistedPdfUploadSession(
            sessionId = "q1",
            uploadFingerprint = fp1,
            appId = "andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_1",
            unitId = "unit_1",
            topicId = "",
            title = "Part 1",
            fileName = "part1_500mb.pdf",
            contentUriString = "content://docs/q1",
            storagePath = "pdf_documents/andhra-pradesh-appsc-group-2-en/subj_1/unit_1/part1.pdf",
            expectedSizeBytes = 500L * 1024L * 1024L,
            status = PdfUploadStatus.PENDING
        )
        val item2 = item1.copy(
            sessionId = "q2",
            uploadFingerprint = fp2,
            unitId = "unit_2",
            title = "Part 2",
            fileName = "part2_1gb.pdf",
            expectedSizeBytes = 1024L * 1024L * 1024L
        )

        store.saveQueue(listOf(item1, item2))
        val loaded = store.loadQueue()
        assertEquals(2, loaded.size)
        assertEquals("q1", loaded[0].sessionId)
        assertEquals("q2", loaded[1].sessionId)

        val queuedDup = PdfUploadMetricsCalculator.isDuplicateUpload(
            fingerprint = fp2,
            activeSession = null,
            existingDocuments = emptyList(),
            appId = "andhra-pradesh-appsc-group-2-en",
            subjectId = "subj_1",
            unitId = "unit_2",
            topicId = "",
            safeFileName = "part2_1gb.pdf",
            sizeBytes = 1024L * 1024L * 1024L,
            isReplacing = false,
            queuedSessions = loaded
        )
        assertTrue("Duplicate PDF already waiting in queue must be blocked", queuedDup.isDuplicate)

        store.clearQueue()
        assertTrue(store.loadQueue().isEmpty())
    }
}
