package com.example.util

import org.junit.Assert.assertFalse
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
}
