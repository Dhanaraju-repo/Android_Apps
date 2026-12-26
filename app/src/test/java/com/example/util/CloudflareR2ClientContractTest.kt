package com.example.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CloudflareR2ClientContractTest {

    @Test
    fun `upload response contract rejects wrong bucket or object key`() {
        CloudflareR2Client.validateUploadResponseContract(
            responseBucket = "learning-app-content",
            responseKey = "json_packages/app/pkg/file.json",
            expectedBucket = "learning-app-content",
            expectedKey = "json_packages/app/pkg/file.json"
        )

        assertThrows(IllegalStateException::class.java) {
            CloudflareR2Client.validateUploadResponseContract(
                responseBucket = "learning-app-assets",
                responseKey = "json_packages/app/pkg/file.json",
                expectedBucket = "learning-app-content",
                expectedKey = "json_packages/app/pkg/file.json"
            )
        }
        assertThrows(IllegalStateException::class.java) {
            CloudflareR2Client.validateUploadResponseContract(
                responseBucket = "learning-app-content",
                responseKey = "json_packages/app/other.json",
                expectedBucket = "learning-app-content",
                expectedKey = "json_packages/app/pkg/file.json"
            )
        }
    }

    @Test
    fun `worker retry classification covers server and throttling failures only`() {
        assertTrue(CloudflareR2Client.isRetryableWorkerStatus(500))
        assertTrue(CloudflareR2Client.isRetryableWorkerStatus(503))
        assertTrue(CloudflareR2Client.isRetryableWorkerStatus(429))
        assertFalse(CloudflareR2Client.isRetryableWorkerStatus(400))
        assertFalse(CloudflareR2Client.isRetryableWorkerStatus(401))
        assertFalse(CloudflareR2Client.isRetryableWorkerStatus(404))
    }

    @Test
    fun `delete response requires explicit worker confirmation`() {
        assertTrue(CloudflareR2Client.validateDeleteResponse("""{"deleted":true}"""))
        assertThrows(IllegalStateException::class.java) {
            CloudflareR2Client.validateDeleteResponse("""{"deleted":false}""")
        }
        assertThrows(IllegalStateException::class.java) {
            CloudflareR2Client.validateDeleteResponse("""{}""")
        }
    }

    @Test
    fun `legacy Firebase private PDF URLs resolve only to same-app Worker paths`() {
        val objectKey =
            "pdf_documents/andhra-pradesh-ap-tet/subjects/math/private.pdf"
        val firebaseUrl =
            "https://firebasestorage.googleapis.com/v0/b/legacy-bucket/o/" +
                "pdf_documents%2Fandhra-pradesh-ap-tet%2Fsubjects%2Fmath%2Fprivate.pdf?alt=media"

        assertTrue(CloudflareR2Client.isFirebaseStorageDownloadUrl(firebaseUrl))
        assertEquals(
            CloudflareR2Client.buildPrivateDocumentUrl(objectKey),
            CloudflareR2Client.privateDocumentWorkerUrlFromFirebaseDownloadUrl(
                firebaseUrl,
                "andhra-pradesh-ap-tet"
            )
        )
        assertNull(
            CloudflareR2Client.privateDocumentWorkerUrlFromFirebaseDownloadUrl(
                firebaseUrl,
                "andhra-pradesh-ap-dsc"
            )
        )
        assertNull(
            CloudflareR2Client.privateDocumentWorkerUrlFromFirebaseDownloadUrl(
                firebaseUrl.replace("pdf_documents", "public_assets"),
                "andhra-pradesh-ap-tet"
            )
        )
    }

    @Test
    fun `multipart completion requires exact bounded parts and abort confirmation`() {
        val chunkBytes = 10 * 1024 * 1024
        CloudflareR2Client.validateMultipartCompletionContract(
            expectedSizeBytes = chunkBytes.toLong() + 3,
            parts = listOf(
                MultipartUploadPart(1, "etag-1", chunkBytes),
                MultipartUploadPart(2, "etag-2", 3)
            )
        )

        assertThrows(IllegalArgumentException::class.java) {
            CloudflareR2Client.validateMultipartCompletionContract(
                expectedSizeBytes = chunkBytes.toLong() + 3,
                parts = listOf(MultipartUploadPart(1, "etag-1", chunkBytes))
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudflareR2Client.validateMultipartCompletionContract(
                expectedSizeBytes = 3L * 1024L * 1024L * 1024L + 1L,
                parts = listOf(MultipartUploadPart(1, "etag-1", 1))
            )
        }
        assertTrue(CloudflareR2Client.validateAbortResponse("""{"aborted":true}"""))
        assertThrows(IllegalStateException::class.java) {
            CloudflareR2Client.validateAbortResponse("""{"aborted":false}""")
        }
    }
}
