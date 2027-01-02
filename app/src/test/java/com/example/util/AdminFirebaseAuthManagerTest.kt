package com.example.util

import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdminFirebaseAuthManagerTest {

    @Test
    fun `Google admin identity requires a verified allowlisted email and normalizes it`() {
        assertTrue(
            AdminFirebaseAuthManager.isAuthorizedGoogleAdminIdentity(
                email = "  SOBHADHANARAJU2@GMAIL.COM ",
                emailVerified = true
            )
        )
        assertFalse(
            AdminFirebaseAuthManager.isAuthorizedGoogleAdminIdentity(
                email = "sobhadhanaraju1@gmail.com",
                emailVerified = true
            )
        )
        assertFalse(
            AdminFirebaseAuthManager.isAuthorizedGoogleAdminIdentity(
                email = "sobhadhanaraju2@gmail.com",
                emailVerified = false
            )
        )
        assertFalse(
            AdminFirebaseAuthManager.isAuthorizedGoogleAdminIdentity(
                email = "other@gmail.com",
                emailVerified = true
            )
        )
        assertFalse(
            AdminFirebaseAuthManager.isAuthorizedGoogleAdminIdentity(
                email = null,
                emailVerified = true
            )
        )
    }

    @Test
    fun `evaluateTokenIdentity rejects unauthenticated null uid and anonymous accounts`() {
        val nullUid = AdminFirebaseAuthManager.evaluateTokenIdentity(
            uid = null,
            email = null,
            userTenantId = null,
            claims = emptyMap(),
            expectedAppId = "andhra-pradesh-appsc-group-2-en",
            expectedTenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )
        assertTrue(nullUid is AdminAuthVerificationResult.Unauthenticated)

        val anonUser = AdminFirebaseAuthManager.evaluateTokenIdentity(
            uid = "uid_anon",
            email = null,
            userTenantId = "tn-andhra-pradesh-appsc-group-2-en",
            claims = mapOf("firebase" to mapOf("tenant" to "tn-andhra-pradesh-appsc-group-2-en")),
            expectedAppId = "andhra-pradesh-appsc-group-2-en",
            expectedTenantId = "tn-andhra-pradesh-appsc-group-2-en",
            isAnonymous = true
        )
        assertTrue(anonUser is AdminAuthVerificationResult.Unauthenticated)
    }

    @Test
    fun `evaluateTokenIdentity rejects mismatched firebase tenant`() {
        val result = AdminFirebaseAuthManager.evaluateTokenIdentity(
            uid = "uid_123",
            email = "admin@example.com",
            userTenantId = "tn-andhra-pradesh-ap-dsc-en",
            claims = mapOf(
                "firebase" to mapOf("tenant" to "tn-andhra-pradesh-ap-dsc-en")
            ),
            expectedAppId = "andhra-pradesh-appsc-group-2-en",
            expectedTenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )
        assertTrue(result is AdminAuthVerificationResult.TenantMismatch)
        val mismatch = result as AdminAuthVerificationResult.TenantMismatch
        assertEquals("tn-andhra-pradesh-appsc-group-2-en", mismatch.expectedTenantId)
        assertEquals("tn-andhra-pradesh-ap-dsc-en", mismatch.actualTenantId)
    }

    @Test
    fun `evaluateTokenIdentity accepts matching tenant identity without requiring Cloud Function custom claims`() {
        val result = AdminFirebaseAuthManager.evaluateTokenIdentity(
            uid = "uid_single_admin",
            email = "sobhadhanaraju2@gmail.com",
            userTenantId = "tn-andhra-pradesh-appsc-group-2-en",
            claims = mapOf(
                "firebase" to mapOf("tenant" to "tn-andhra-pradesh-appsc-group-2-en")
            ),
            expectedAppId = "andhra-pradesh-appsc-group-2-en",
            expectedTenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )
        assertTrue(result is AdminAuthVerificationResult.Authorized)
        val authorized = result as AdminAuthVerificationResult.Authorized
        assertEquals("uid_single_admin", authorized.uid)
        assertEquals("tn-andhra-pradesh-appsc-group-2-en", authorized.tenantId)
        assertTrue(authorized.isAdmin)
    }

    @Test
    fun `evaluateTokenIdentity permits primary single-admin tenant cross-app access only when enabled`() {
        val crossAppAllowed = AdminFirebaseAuthManager.evaluateTokenIdentity(
            uid = "uid_single_admin",
            email = "sobhadhanaraju2@gmail.com",
            userTenantId = com.example.model.TenantAuthBinding.DEFAULT_FIREBASE_TENANT_ID,
            claims = mapOf("firebase" to mapOf("tenant" to com.example.model.TenantAuthBinding.DEFAULT_FIREBASE_TENANT_ID)),
            expectedAppId = "andhra-pradesh-ap-dsc-en",
            expectedTenantId = "tn-andhra-pradesh-ap-dsc-en",
            allowSingleAdminCrossApp = true
        )
        assertTrue(crossAppAllowed is AdminAuthVerificationResult.Authorized)

        // Non-primary tenant user cannot cross into another tenant even when cross-app is enabled
        val otherTenantBlocked = AdminFirebaseAuthManager.evaluateTokenIdentity(
            uid = "uid_other_tenant",
            email = "user@example.com",
            userTenantId = "tn-andhra-pradesh-ap-dsc-en",
            claims = mapOf("firebase" to mapOf("tenant" to "tn-andhra-pradesh-ap-dsc-en")),
            expectedAppId = "andhra-pradesh-appsc-group-2-en",
            expectedTenantId = "tn-andhra-pradesh-appsc-group-2-en",
            allowSingleAdminCrossApp = true
        )
        assertTrue(otherTenantBlocked is AdminAuthVerificationResult.TenantMismatch)
    }

    @Test
    fun `evaluateTokenIdentity rejects expired ID token`() {
        val now = 1_800_000_000_000L
        val result = AdminFirebaseAuthManager.evaluateTokenIdentity(
            uid = "uid_admin",
            email = "sobhadhanaraju2@gmail.com",
            userTenantId = "tn-andhra-pradesh-appsc-group-2-en",
            claims = mapOf("firebase" to mapOf("tenant" to "tn-andhra-pradesh-appsc-group-2-en")),
            expectedAppId = "andhra-pradesh-appsc-group-2-en",
            expectedTenantId = "tn-andhra-pradesh-appsc-group-2-en",
            tokenExpiryMillis = now - 5_000L,
            nowMs = now
        )
        assertTrue(result is AdminAuthVerificationResult.SessionExpired)
    }

    @Test
    fun `classifyProtectedVerificationFailure maps PERMISSION_DENIED to UnauthorizedAccount and UNAVAILABLE or IOException to ConnectivityError`() {
        val deniedEx = FirebaseFirestoreException(
            "Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val unauthorized = AdminFirebaseAuthManager.classifyProtectedVerificationFailure(
            throwable = deniedEx,
            uid = "uid_student_99",
            email = "student@gmail.com",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )
        assertTrue(unauthorized is AdminAuthVerificationResult.UnauthorizedAccount)
        val unauthTyped = unauthorized as AdminAuthVerificationResult.UnauthorizedAccount
        assertEquals("uid_student_99", unauthTyped.uid)
        assertTrue(unauthTyped.reason.contains("Unauthorized account", ignoreCase = true))

        val unavailableEx = FirebaseFirestoreException(
            "Service unavailable",
            FirebaseFirestoreException.Code.UNAVAILABLE
        )
        val unavailable = AdminFirebaseAuthManager.classifyProtectedVerificationFailure(
            throwable = unavailableEx,
            uid = "uid_admin",
            email = "sobhadhanaraju2@gmail.com",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )
        assertTrue(unavailable is AdminAuthVerificationResult.ConnectivityError)
        assertEquals("UNAVAILABLE", (unavailable as AdminAuthVerificationResult.ConnectivityError).errorCode)

        val deadlineEx = FirebaseFirestoreException(
            "Deadline exceeded",
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
        )
        val timeout = AdminFirebaseAuthManager.classifyProtectedVerificationFailure(
            throwable = deadlineEx,
            uid = "uid_admin",
            email = "sobhadhanaraju2@gmail.com",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )
        assertTrue(timeout is AdminAuthVerificationResult.ConnectivityError)
        assertEquals("DEADLINE_EXCEEDED", (timeout as AdminAuthVerificationResult.ConnectivityError).errorCode)

        val ioResult = AdminFirebaseAuthManager.classifyProtectedVerificationFailure(
            throwable = IOException("No network"),
            uid = "uid_admin",
            email = "sobhadhanaraju2@gmail.com",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )
        assertTrue(ioResult is AdminAuthVerificationResult.ConnectivityError)
    }

    @Test
    fun `mapNormalizedAuthErrorCode maps invalid credentials and tenant errors accurately`() {
        val invalidCredMsg = AdminFirebaseAuthManager.mapNormalizedAuthErrorCode("ERROR_INVALID_LOGIN_CREDENTIALS")
        assertTrue(invalidCredMsg.contains("Incorrect email or password", ignoreCase = true))

        val wrongPasswordMsg = AdminFirebaseAuthManager.mapNormalizedAuthErrorCode("ERROR_WRONG_PASSWORD")
        assertTrue(wrongPasswordMsg.contains("Incorrect email or password", ignoreCase = true))

        val tenantMismatchMsg = AdminFirebaseAuthManager.mapNormalizedAuthErrorCode("ERROR_TENANT_MISMATCH")
        assertTrue(tenantMismatchMsg.contains("tenant", ignoreCase = true))

        val timeoutMsg = AdminFirebaseAuthManager.mapNormalizedAuthErrorCode("ERROR_AUTH_TIMEOUT")
        assertTrue(timeoutMsg.contains("timed out", ignoreCase = true))

        val emailDisabledMsg = AdminFirebaseAuthManager.mapNormalizedAuthErrorCode("ERROR_OPERATION_NOT_ALLOWED", isGoogleSignInFlow = false)
        assertTrue(emailDisabledMsg.contains("Email/Password", ignoreCase = true))

        val googleDisabledMsg = AdminFirebaseAuthManager.mapNormalizedAuthErrorCode("ERROR_OPERATION_NOT_ALLOWED", isGoogleSignInFlow = true)
        assertTrue(googleDisabledMsg.contains("Google Sign-In", ignoreCase = true))
        assertTrue(googleDisabledMsg.contains("google.com", ignoreCase = true))
    }

    @Test
    fun `resolveAdminAuthBinding resolves valid home Identity Platform tenant for cross-project or unprovisioned apps while preserving same-project provisioned tenants`() {
        val projectId = com.example.model.TenantAuthBinding.DEFAULT_FIREBASE_PROJECT_ID

        val resolvedCrossProject = AdminFirebaseAuthManager.resolveAdminAuthBinding(
            requestedAppId = "telangana-tg-dsc-te",
            actualProjectId = projectId
        )
        assertEquals(
            com.example.model.TenantAuthBinding.DEFAULT_INTERNAL_TENANT_ID,
            resolvedCrossProject.internalAppTenantId
        )
        assertEquals(
            com.example.model.TenantAuthBinding.DEFAULT_FIREBASE_TENANT_ID,
            resolvedCrossProject.firebaseAuthTenantId
        )
        assertEquals(projectId, resolvedCrossProject.firebaseProjectId)

        val resolvedSameProjectProvisioned = AdminFirebaseAuthManager.resolveAdminAuthBinding(
            requestedAppId = "andhra-pradesh-ap-dsc-en",
            actualProjectId = projectId
        )
        assertEquals("andhra-pradesh-ap-dsc", resolvedSameProjectProvisioned.internalAppTenantId)
        assertEquals("tn-andhra-pradesh-ap-dsc", resolvedSameProjectProvisioned.firebaseAuthTenantId)
    }

    @Test
    fun `formatUserFriendlyAuthError presents clear messages for UnauthorizedAccount and ConnectivityError`() {
        val appId = "andhra-pradesh-appsc-group-2-en"
        val tenantId = "tn-andhra-pradesh-appsc-group-2-en"

        val unauthMsg = AdminFirebaseAuthManager.formatUserFriendlyAuthError(
            result = AdminAuthVerificationResult.UnauthorizedAccount(
                uid = "uid_non_admin",
                email = "other@gmail.com",
                tenantId = tenantId,
                reason = "Unauthorized account: 'other@gmail.com' is not permitted by Firebase Security Rules."
            ),
            targetAppId = appId,
            targetTenantId = tenantId
        )
        assertTrue(unauthMsg.contains("Unauthorized", ignoreCase = true))
        assertFalse(unauthMsg.contains("syncSuperAdminClaims", ignoreCase = true))

        val connMsg = AdminFirebaseAuthManager.formatUserFriendlyAuthError(
            result = AdminAuthVerificationResult.ConnectivityError(
                message = "Unable to verify Admin authorization with Firebase (UNAVAILABLE).",
                errorCode = "UNAVAILABLE"
            ),
            targetAppId = appId,
            targetTenantId = tenantId
        )
        assertTrue(connMsg.contains("UNAVAILABLE", ignoreCase = true))
    }
}
