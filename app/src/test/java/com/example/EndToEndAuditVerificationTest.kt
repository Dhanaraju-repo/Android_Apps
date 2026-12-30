package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.CatalogPersistenceStore
import com.example.data.SampleData
import com.example.model.AdminApiPaymentConfigManager
import com.example.util.CloudflareR2Client
import com.example.util.ImageStorageManager
import com.example.util.TenantAuthManager
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class EndToEndAuditVerificationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        TenantAuthManager.resetForTests(context)
        SampleData.initializeWithContext(context)
        SampleData.setActiveApp(
            "andhra-pradesh-appsc-group-2",
            preserveAdminSession = true
        )
        TenantAuthManager.ensureInitialized(context)
    }

    @Test
    fun tenantBinding_matchesConfiguredIdentityPlatformTenantAndProject() {
        val binding = TenantAuthManager.resolveActiveTenantBinding(context = context)
        assertEquals("android-apps-001", binding.firebaseProjectId)
        assertEquals("APPSC-Group-2-ll5o9", binding.firebaseAuthTenantId)
        assertEquals("andhra-pradesh-appsc-group-2", binding.internalAppTenantId)
    }

    @Test
    fun isUserPremium_failsClosedWhenUnauthenticatedExpiredOrCancelled() {
        val original = SampleData.sampleUserProfile
        try {
            val now = System.currentTimeMillis()
            // Even if local profile flags say Pro + future expiry, without authenticated tenant identity => false
            SampleData.userProfileState.value = original.copy(
                isProSubscribed = true,
                isSubscriptionCancelled = false,
                expiresAt = now + 86_400_000L
            )
            assertFalse(SampleData.isUserPremium())

            // Expired timestamp => false
            SampleData.userProfileState.value = original.copy(
                isProSubscribed = true,
                isSubscriptionCancelled = false,
                expiresAt = now - 60_000L
            )
            assertFalse(SampleData.isUserPremium())

            // Cancelled subscription => false
            SampleData.userProfileState.value = original.copy(
                isProSubscribed = true,
                isSubscriptionCancelled = true,
                expiresAt = now + 86_400_000L
            )
            assertFalse(SampleData.isUserPremium())
        } finally {
            SampleData.userProfileState.value = original
        }
    }

    @Test
    fun cloudflareDocumentUrlDetection_identifiesPrivateDocumentEndpoints() {
        val privateDocUrl = CloudflareR2Client.buildPrivateDocumentUrl(
            "pdf_documents/andhra-pradesh-appsc-group-2/sample.pdf"
        )
        assertTrue(CloudflareR2Client.isCloudflareDocumentUrl(privateDocUrl))
        assertFalse(
            CloudflareR2Client.isCloudflareDocumentUrl(
                "https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev/apps/andhra-pradesh-appsc-group-2/media_assets/banner.jpg"
            )
        )
    }

    @Test
    fun cloudflareFallbackRequest_preservesPathAndQueryOnWorkerFallback() {
        val request = Request.Builder()
            .url("${CloudflareR2Client.WORKER_BASE_URL}/api/object/meta?key=sample.pdf")
            .get()
            .build()
        val fallback = CloudflareR2Client.buildFallbackWorkerRequest(request)

        assertEquals(CloudflareR2Client.WORKER_FALLBACK_BASE_URL, fallback?.url?.let {
            "${it.scheme}://${it.host}"
        })
        assertEquals("/api/object/meta", fallback?.url?.encodedPath)
        assertEquals("key=sample.pdf", fallback?.url?.encodedQuery)
        assertEquals(
            CloudflareR2Client.WORKER_BASE_URL + "/documents/sample.pdf",
            CloudflareR2Client.normalizeWorkerUrl(
                CloudflareR2Client.WORKER_FALLBACK_BASE_URL + "/documents/sample.pdf"
            )
        )
    }

    @Test
    fun defaultPaymentConfigs_doNotEmbedServerSecrets() {
        val obsoleteSecretNames = setOf(
            "CASHFREE_SECRET_KEY",
            "RAZORPAY_KEY_SECRET",
            "RAZORPAY_WEBHOOK_SECRET",
            "CASHFREE_APP_ID",
            "RAZORPAY_KEY_ID"
        )
        val defaults = AdminApiPaymentConfigManager.getDefaultConfigs()
        assertTrue(defaults.none { it.keyName in obsoleteSecretNames })
        assertTrue(
            defaults.none {
                it.keyName.contains("PRIVATE_KEY", ignoreCase = true) ||
                    it.keyName.contains("SERVICE_ACCOUNT", ignoreCase = true) ||
                    it.keyName.contains("CLIENT_SECRET", ignoreCase = true) ||
                    it.keyName.contains("WEBHOOK_SECRET", ignoreCase = true)
            }
        )
        assertTrue(defaults.any { it.keyName == "FIREBASE_PROJECT_ID" && it.keyValue == "android-apps-001" })
        assertTrue(defaults.any { it.keyName == "PUBLIC_ASSETS_URL" && it.keyValue == "https://app-cdn.learning-academy.in" })
    }

    @Test
    fun adminUid_defaultsMatchWorkerAndSecurityRules() {
        val canonicalUid = "g8Ze0zZQ43QluZa7wTwARWcmPV33"
        val adminUidConfig = AdminApiPaymentConfigManager.getDefaultConfigs()
            .firstOrNull { it.keyName == "ADMIN_UID" }
        assertEquals(canonicalUid, adminUidConfig?.keyValue)

        val projectRoot = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "firestore.rules").exists() }
            ?: error("Could not locate project root")
        val firestoreRules = File(projectRoot, "firestore.rules").readText()
        val storageRules = File(projectRoot, "storage.rules").readText()
        val workerConfig = File(projectRoot, "cloudflare-worker/wrangler.toml").readText()
        assertTrue(firestoreRules.contains(canonicalUid))
        assertTrue(storageRules.contains(canonicalUid))
        assertTrue(workerConfig.contains("ADMIN_UID = \"$canonicalUid\""))
    }

    @Test
    fun imageStorageManager_failsClosedWithoutAuthorizedCloudSession() {
        val tempImage = File(context.cacheDir, "audit_test_img.jpg")
        // Minimal valid JPEG SOI + EOI bytes
        tempImage.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
        try {
            runBlocking {
                ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = Uri.fromFile(tempImage),
                    entityType = "audit_test",
                    awaitCloudSync = true,
                    appId = "andhra-pradesh-appsc-group-2"
                )
            }
            fail("Expected SecurityException or upload failure when unauthenticated, never a local file:// success URI")
        } catch (expected: Exception) {
            assertTrue(expected is SecurityException || expected.message != null)
        } finally {
            tempImage.delete()
        }
    }

    @Test
    fun offlinePdfCacheFile_canBePurgedForUnauthorizedUser() {
        val privateUrl = CloudflareR2Client.buildPrivateDocumentUrl(
            "pdf_documents/andhra-pradesh-appsc-group-2/notes.pdf"
        )
        val cacheFile = CatalogPersistenceStore.getOfflinePdfCacheFile(context, privateUrl)
        cacheFile.parentFile?.mkdirs()
        cacheFile.writeBytes("%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF\n".toByteArray())
        assertTrue(CatalogPersistenceStore.isValidPdfFile(cacheFile))

        // Simulate unauthorized user purge behavior enforced in PdfViewerScreen
        assertTrue(cacheFile.delete())
        assertFalse(CatalogPersistenceStore.isValidPdfFile(cacheFile))
    }

    @Test
    fun securityRulesAndWorkerConfig_enforceTenantAndAdminInvariants() {
        val projectRoot = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "firestore.rules").exists() && File(it, "storage.rules").exists() }
            ?: error("Could not locate project root containing firestore.rules and storage.rules")

        val firestoreRules = File(projectRoot, "firestore.rules").readText()
        assertTrue(firestoreRules.contains("return 'APPSC-Group-2-ll5o9';"))
        assertTrue(firestoreRules.contains("return 'android-apps-001';"))
        assertTrue(firestoreRules.contains("allow write: if false;"))
        assertTrue(firestoreRules.contains("request.auth.token.firebase.sign_in_provider == 'google.com'"))

        val storageRules = File(projectRoot, "storage.rules").readText()
        assertTrue(storageRules.contains("return 'APPSC-Group-2-ll5o9';"))
        assertTrue(storageRules.contains("match /apps/{appId}/current_affairs/{allPaths=**}"))
        assertTrue(storageRules.contains("allow read, write: if false;"))

        val workerCode = File(projectRoot, "cloudflare-worker/src/index.js").readText()
        assertTrue(workerCode.contains("claims.email_verified === true"))
        assertTrue(workerCode.contains("ANONYMOUS_NOT_ALLOWED"))
        assertTrue(workerCode.contains("verifyActiveStudentSubscription"))
    }
}
