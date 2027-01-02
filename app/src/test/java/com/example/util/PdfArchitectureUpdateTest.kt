package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.PdfCardAppearanceConfig
import com.example.model.PdfCardDesignAuthGuard
import com.example.ui.components.SubjectCardDesignTokens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class PdfArchitectureUpdateTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        TenantAuthManager.ensureInitialized(context)
        AdminSessionManager.logout(context)
    }

    @After
    fun tearDown() {
        AdminSessionManager.logout(context)
    }

    @Test
    fun `per-app PDF card appearance is strictly isolated across APPSC apps without global leakage`() {
        val g2English = "andhra-pradesh-appsc-group-2-en"
        val g2Telugu = "andhra-pradesh-appsc-group-2-te"
        val g1English = "andhra-pradesh-appsc-group-1-en"

        val g2Tenant = TenantAuthManager.resolveBindingForAppId(g2English).firebaseAuthTenantId
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = AdminSessionManager.ALLOWED_ADMIN_EMAILS[0],
            role = AdminRole.ADMIN,
            sessionAppId = g2English
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = "uid_single_admin_pdf_test",
            tenantId = g2Tenant,
            appId = g2English
        )
        val customG2Config = PdfCardAppearanceConfig.defaultForApp(g2English, g2Tenant).copy(
            backgroundColorHex = "#1E1B4B",
            borderColorHex = "#38BDF8",
            fontFamily = "Montserrat",
            artworkUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/g2_banner.jpg",
            artworkStoragePath = "apps/$g2English/pdf_card_artwork/g2_banner.jpg"
        )

        var errorSeen: Throwable? = null
        SampleData.updatePdfCardAppearanceConfigForApp(
            appId = g2English,
            config = customG2Config,
            context = context,
            onFailure = { errorSeen = it }
        )
        // Note: Firestore SDK write is async / may be unconfigured in unit test runtime,
        // but in-memory isolated state mutation must be validated & applied ONLY to g2English.
        assertFalse(errorSeen is SecurityException)

        val resolvedG2En = SampleData.getPdfCardAppearanceConfigForApp(g2English)
        val resolvedG2Te = SampleData.getPdfCardAppearanceConfigForApp(g2Telugu)
        val resolvedG1En = SampleData.getPdfCardAppearanceConfigForApp(g1English)

        assertEquals("#1E1B4B", resolvedG2En.backgroundColorHex)
        assertEquals("#38BDF8", resolvedG2En.borderColorHex)
        assertEquals("Montserrat", resolvedG2En.fontFamily)
        assertEquals("https://firebasestorage.googleapis.com/v0/b/test/o/g2_banner.jpg", resolvedG2En.artworkUrl)

        // Other APPSC apps MUST remain completely unaffected with their own defaults & tenantIds
        assertEquals("#0F172A", resolvedG2Te.backgroundColorHex)
        assertEquals("#FFD700", resolvedG2Te.borderColorHex)
        assertEquals("Cinzel", resolvedG2Te.fontFamily)
        assertEquals("", resolvedG2Te.artworkUrl)
        assertNotEquals(resolvedG2En.tenantId, resolvedG2Te.tenantId)

        assertEquals("#0F172A", resolvedG1En.backgroundColorHex)
        assertEquals("Cinzel", resolvedG1En.fontFamily)
        assertEquals("", resolvedG1En.artworkUrl)
        assertNotEquals(resolvedG2En.tenantId, resolvedG1En.tenantId)

        // Resetting Group 2 English affects ONLY Group 2 English
        SampleData.resetPdfCardAppearanceConfigForApp(g2English, context = context)
        val resetG2En = SampleData.getPdfCardAppearanceConfigForApp(g2English)
        assertEquals("#0F172A", resetG2En.backgroundColorHex)
        assertEquals("", resetG2En.artworkUrl)
    }

    @Test
    fun `non-admin users, reviewer sessions, ALL scope, and mismatched tenantIds are rejected`() {
        val g2English = "andhra-pradesh-appsc-group-2-en"
        val g2Tenant = TenantAuthManager.resolveBindingForAppId(g2English).firebaseAuthTenantId
        val g1Tenant = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-1-en").firebaseAuthTenantId

        // 1. Regular user (not logged in as admin)
        AdminSessionManager.logout(context)
        assertFalse(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))
        var nonAdminFailure: Exception? = null
        SampleData.updatePdfCardAppearanceConfigForApp(
            appId = g2English,
            config = PdfCardAppearanceConfig.defaultForApp(g2English, g2Tenant).copy(backgroundColorHex = "#DC2626"),
            context = context,
            onFailure = { nonAdminFailure = it }
        )
        assertTrue(nonAdminFailure is SecurityException)
        assertEquals("#0F172A", SampleData.getPdfCardAppearanceConfigForApp(g2English).backgroundColorHex)

        // 2. Reviewer session is read-only and blocked
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = AdminSessionManager.DEFAULT_REVIEWER_EMAIL,
            role = AdminRole.REVIEWER
        )
        assertFalse(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))
        var reviewerFailure: Exception? = null
        SampleData.resetPdfCardAppearanceConfigForApp(
            appId = g2English,
            context = context,
            onFailure = { reviewerFailure = it }
        )
        assertTrue(reviewerFailure is SecurityException)

        // 3. Email-only session WITHOUT Firebase UID / Security Rules verification is rejected
        AdminSessionManager.logout(context)
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = AdminSessionManager.ALLOWED_ADMIN_EMAILS[0],
            role = AdminRole.ADMIN,
            sessionAppId = g2English
        )
        assertFalse(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))

        // 4. Verified Single Admin session is authorized
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = "uid_single_admin_pdf_test",
            tenantId = g2Tenant,
            appId = g2English
        )
        assertTrue(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))

        // 4. Rejects "ALL" global override & cross-tenant mismatch
        val allRejection = PdfCardDesignAuthGuard.validateAppAndTenantMatch(
            expectedAppId = "ALL",
            expectedTenantId = g2Tenant,
            config = PdfCardAppearanceConfig.defaultForApp(g2English, g2Tenant)
        )
        assertTrue(allRejection.isFailure)

        val tenantMismatchRejection = PdfCardDesignAuthGuard.validateAppAndTenantMatch(
            expectedAppId = g2English,
            expectedTenantId = g2Tenant,
            config = PdfCardAppearanceConfig.defaultForApp(g2English, g1Tenant)
        )
        assertTrue(tenantMismatchRejection.isFailure)
        assertTrue(tenantMismatchRejection.exceptionOrNull() is SecurityException)
    }

    @Test
    fun `SubjectStyledPdfCard and default PdfCardAppearanceConfig match exact Subject Card dimensions`() {
        assertEquals(166, SubjectCardDesignTokens.IMAGE_HEIGHT_DP)
        assertEquals(40, SubjectCardDesignTokens.FOOTER_HEIGHT_DP)
        assertEquals(206, SubjectCardDesignTokens.TOTAL_HEIGHT_DP)
        assertEquals(18, SubjectCardDesignTokens.CORNER_RADIUS_DP)
        assertEquals(2, SubjectCardDesignTokens.BORDER_WIDTH_DP)
        assertEquals(6, SubjectCardDesignTokens.SHADOW_ELEVATION_DP)
        assertEquals(4, SubjectCardDesignTokens.CARD_ELEVATION_DP)
        assertEquals(12, SubjectCardDesignTokens.HEADER_HORIZONTAL_PADDING_DP)
        assertEquals(10, SubjectCardDesignTokens.HEADER_VERTICAL_PADDING_DP)
        assertEquals(12, SubjectCardDesignTokens.GRID_ITEM_SPACING_DP)

        val defaults = PdfCardAppearanceConfig.defaultForApp(
            appId = "andhra-pradesh-appsc-group-2-en",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )
        assertEquals(18, defaults.cornerRadiusDp)
        assertEquals(2.0f, defaults.borderThicknessDp, 0.01f)
        assertEquals(6, defaults.shadowElevationDp)
        assertEquals(4, defaults.cardElevationDp)
        assertEquals("Cinzel", defaults.fontFamily)
        assertEquals(14.5f, defaults.titleFontSizeSp, 0.01f)
    }

    @Test
    fun `single active PDF upload concurrency and foreground service manifest declarations are enforced`() {
        assertEquals(1, LargePdfUploadManager.MAX_CONCURRENT_UPLOADS)

        val repoRoot = resolveRepoRoot()
        val manifestText = File(repoRoot, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifestText.contains("android.permission.FOREGROUND_SERVICE"))
        assertTrue(manifestText.contains("android.permission.FOREGROUND_SERVICE_DATA_SYNC"))
        assertTrue(manifestText.contains("android:name=\".util.PdfUploadForegroundService\""))
        assertTrue(manifestText.contains("android:foregroundServiceType=\"dataSync\""))
    }

    @Test
    fun `firestore rules, storage rules, and Gradle config enforce Firebase-only Admin & tenant isolation`() {
        val repoRoot = resolveRepoRoot()
        val firestoreRules = File(repoRoot, "firestore.rules").readText()
        val storageRules = File(repoRoot, "storage.rules").readText()
        val appGradle = File(repoRoot, "app/build.gradle.kts").readText()

        // Firebase only — no Supabase dependency
        assertFalse(appGradle.contains("supabase", ignoreCase = true))

        // Admin-only & app/tenant checks in Firestore rules
        assertTrue(firestoreRules.contains("match /configs/pdf_card_appearance"))
        assertTrue(firestoreRules.contains("isValidPerAppPdfAppearanceWrite(appId, request.resource.data)"))
        assertFalse(firestoreRules.contains("match /configs/{docId} {\n        allow read, write: if true;"))
        assertFalse(firestoreRules.contains("match /pdf_documents/{docId} {\n        allow read, write: if true;"))
        assertFalse(firestoreRules.contains("match /pdf_documents/{docId} {\n      allow read, write: if true;"))

        // Single-Admin UID & metadata checks in Storage rules (no Cloud Functions / custom claims)
        assertTrue(storageRules.contains("match /apps/{appId}/pdf_card_artwork/{allPaths=**}"))
        assertTrue(storageRules.contains("match /pdf_documents/{appId}/{allPaths=**}"))
        assertTrue(storageRules.contains("3 * 1024 * 1024 * 1024"))
        assertTrue(storageRules.contains("application/pdf"))
        assertTrue(storageRules.contains("isAuthorizedAdmin()"))
        assertTrue(storageRules.contains("authorizedAdminUid()"))
        assertTrue(storageRules.contains("request.resource.metadata.appId == appId"))
        assertTrue(storageRules.contains("hasValidMetadataTenant(request.resource.metadata.tenantId)"))
        assertTrue(storageRules.contains("match /{allPaths=**} {\n      allow read, write: if false;"))

        // Job isolation collection & tenantId enforcement in Firestore rules
        assertTrue(firestoreRules.contains("match /pdf_upload_jobs/{jobId}"))
        assertTrue(firestoreRules.contains("request.resource.data.tenantId is string"))
        assertTrue(firestoreRules.contains("authorizedAdminUid()"))
        assertFalse(firestoreRules.contains("request.auth.token.superAdmin == true"))
    }

    @Test
    fun `extended PdfCardAppearanceConfig properties support dashed edges, font weights, badges, and hex validation`() {
        val g2Tenant = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2-en").firebaseAuthTenantId
        val custom = PdfCardAppearanceConfig.defaultForApp("andhra-pradesh-appsc-group-2-en", g2Tenant).copy(
            edgeStyle = PdfCardAppearanceConfig.EDGE_DASHED,
            titleFontWeight = PdfCardAppearanceConfig.FONT_WEIGHT_BOLD,
            gradientDirection = PdfCardAppearanceConfig.GRADIENT_DIAGONAL,
            badgeTag = PdfCardAppearanceConfig.BADGE_PREMIUM,
            imageScaleMode = PdfCardAppearanceConfig.SCALE_FIT,
            imageAlignment = PdfCardAppearanceConfig.ALIGN_TOP,
            contentAlignment = PdfCardAppearanceConfig.TEXT_CENTER
        )
        assertTrue(PdfCardAppearanceConfig.EDGE_STYLES.contains(PdfCardAppearanceConfig.EDGE_DASHED))
        assertEquals(PdfCardAppearanceConfig.EDGE_DASHED, custom.edgeStyle)
        assertEquals(PdfCardAppearanceConfig.FONT_WEIGHT_BOLD, custom.titleFontWeight)
        assertEquals(PdfCardAppearanceConfig.GRADIENT_DIAGONAL, custom.gradientDirection)
        assertEquals(PdfCardAppearanceConfig.BADGE_PREMIUM, custom.badgeTag)
        assertEquals("#FF5500", com.example.model.normalizePdfCardHexColor("ff5500"))
        assertEquals(null, com.example.model.normalizePdfCardHexColor("not-a-hex"))
    }

    private fun resolveRepoRoot(): File {
        var dir: File? = File(".").canonicalFile
        while (dir != null) {
            if (File(dir, "firestore.rules").isFile && File(dir, "app/build.gradle.kts").isFile) {
                return dir
            }
            dir = dir.parentFile
        }
        return File("/app/applet")
    }
}
