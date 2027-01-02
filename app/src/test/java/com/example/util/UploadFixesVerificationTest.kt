package com.example.util

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class UploadFixesVerificationTest {

    @Test
    fun `ImageStorageManager calculateInSampleSize downsamples huge bitmaps cleanly`() {
        assertEquals(1, ImageStorageManager.calculateInSampleSize(960, 720, 960))
        assertEquals(4, ImageStorageManager.calculateInSampleSize(4000, 3000, 960))
        assertEquals(1, ImageStorageManager.calculateInSampleSize(0, 1000, 960))
    }

    @Test
    fun `ImageStorageManager computes deterministic content hash for duplicate detection`() {
        val bytes = "duplicate-image-payload".toByteArray(Charsets.UTF_8)
        val first = ImageStorageManager.computeContentHash(bytes)
        val second = ImageStorageManager.computeContentHash(bytes)
        assertEquals(64, first.length)
        assertEquals(first, second)
        assertFalse(first.equals(ImageStorageManager.computeContentHash("different".toByteArray())))
    }

    @Test
    fun `ImageStorageManager rejects source images above the upload limit before decoding`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val oversizedImage = File(context.cacheDir, "oversized_admin_image.jpg")
        java.io.RandomAccessFile(oversizedImage, "rw").use { file ->
            file.setLength(25L * 1024L * 1024L + 1L)
        }

        try {
            val error = assertThrows(java.io.IOException::class.java) {
                ImageStorageManager.prepareImageBytes(context, Uri.fromFile(oversizedImage))
            }
            assertTrue(error.message.orEmpty().contains("25 MB"))
        } finally {
            oversizedImage.delete()
        }
    }

    @Test
    fun `processUploadedMcqs strips UTF-8 BOM and invokes completion callback on failure`() {
        val validBomJson = "\uFEFF" + """
            [
              {
                "id": "bom_q_1",
                "question": "Which article guarantees equality before law?",
                "options": { "A": "Article 14", "B": "Article 19", "C": "Article 21", "D": "Article 32" },
                "correctOption": "A",
                "explanation": "Article 14 ensures equality before law."
              }
            ]
        """.trimIndent()

        var failureCallbackError: Exception? = null
        val failureResult = SampleData.processUploadedMcqs(
            jsonString = validBomJson,
            subjectId = "non_existent_subject_id",
            unitId = "non_existent_unit_id",
            contentLevel = "UNIT",
            onQuestionPackageSyncComplete = { err -> failureCallbackError = err }
        )
        assertTrue(failureResult.isFailure)
        assertNotNull("onQuestionPackageSyncComplete must fire even on early validation rejection", failureCallbackError)

        var emptyCallbackInvoked = false
        var emptyCallbackError: Exception? = Exception("sentinel")
        val emptyResult = SampleData.processUploadedMcqs(
            jsonString = "\uFEFF{}",
            subjectId = "non_existent_subject_id",
            onQuestionPackageSyncComplete = { err ->
                emptyCallbackInvoked = true
                emptyCallbackError = err
            }
        )
        assertTrue(emptyResult.isFailure)
        assertTrue(emptyCallbackInvoked)
        assertNotNull(emptyCallbackError)
    }

    @Test
    fun `UniversalCurrentAffairsManager validateUniversalJson accepts UTF-8 BOM prefixed JSON`() {
        val sample = "\uFEFF" + UniversalCurrentAffairsManager.getUploadedOct2026RepairedSampleJson()
        val report = UniversalCurrentAffairsManager.validateUniversalJson(
            jsonString = sample,
            fallbackMonth = "October",
            fallbackYear = 2026
        )
        assertTrue("Expected BOM-prefixed Universal JSON to validate cleanly: ${report.errors}", report.isValid)
        assertTrue(report.parsedQuestionCount > 0)
    }

    @Test
    fun `validateCurrentAffairsPdfUri accepts valid PDF header and rejects spoofed non-PDF file`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val validPdfFile = File(context.cacheDir, "valid_ca_sample.pdf")
        validPdfFile.writeBytes("%PDF-1.7\n1 0 obj\n<<>>\nendobj\n".toByteArray(StandardCharsets.US_ASCII))

        val validResult = FirebaseSyncManager.validateCurrentAffairsPdfUri(context, Uri.fromFile(validPdfFile))
        assertTrue("Valid %PDF- file should pass inspection: ${validResult.errorMessage}", validResult.isValid)
        assertEquals("valid_ca_sample.pdf", validResult.fileName)
        assertTrue(validResult.sizeBytes > 0L)
        assertNull(validResult.errorMessage)

        val spoofedPdfFile = File(context.cacheDir, "spoofed_text_as_pdf.pdf")
        spoofedPdfFile.writeText("<html>not a pdf</html>")
        val spoofedResult = FirebaseSyncManager.validateCurrentAffairsPdfUri(context, Uri.fromFile(spoofedPdfFile))
        assertFalse("File without %PDF- signature must be rejected", spoofedResult.isValid)
        assertNotNull(spoofedResult.errorMessage)

        validPdfFile.delete()
        spoofedPdfFile.delete()
    }
}
