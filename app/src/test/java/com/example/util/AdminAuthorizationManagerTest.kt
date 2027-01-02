package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.PdfCardDesignAuthGuard
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdminAuthorizationManagerTest {

    private lateinit var context: Context

    private val testTenantId = "tn-andhra-pradesh-appsc-group-2-en"
    private val testAppId = "andhra-pradesh-appsc-group-2-en"
    private val testProjectId = "test-firebase-project"
    private val authorizedUid = "uid_authorized_single_admin"
    private val authorizedEmail = "admin@example.com"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AdminSessionManager.setAdminLoggedIn(context, false)
        AdminAuthorizationManager.resetBackendToDefault()
        AdminFirebaseAuthManager.protectedSessionPersistOverride = null
        AdminFirebaseAuthManager.protectedSessionFetchOverride = null
    }

    @After
    fun tearDown() {
        AdminAuthorizationManager.resetBackendToDefault()
        AdminFirebaseAuthManager.protectedSessionPersistOverride = null
        AdminFirebaseAuthManager.protectedSessionFetchOverride = null
        AdminSessionManager.setAdminLoggedIn(context, false)
    }

    private fun sampleRequest(
        uid: String = authorizedUid,
        email: String = authorizedEmail
    ): AdminAuthorizationRequest = AdminAuthorizationRequest(
        uid = uid,
        email = email,
        displayName = "Single Admin",
        authAppId = testAppId,
        firebaseAuthTenantId = testTenantId,
        firebaseProjectId = testProjectId,
        authMethod = AdminAuthSessionRecord.AUTH_METHOD_GOOGLE,
        sessionExpiresAtMs = System.currentTimeMillis() + 60_000L,
        tokenExpiryMillis = System.currentTimeMillis() + 300_000L
    )

    private fun sampleIdentity(
        uid: String = authorizedUid,
        email: String = authorizedEmail
    ): AdminAuthVerificationResult.Authorized = AdminAuthVerificationResult.Authorized(
        uid = uid,
        email = email,
        tenantId = testTenantId,
        appId = testAppId,
        isAdmin = true,
        tokenExpiryMillis = System.currentTimeMillis() + 300_000L
    )

    @Test
    fun authorizedUid_succeedsAgainstSparkRulesBackend_withoutUnnecessaryTokenRefresh() = runBlocking {
        assertEquals("FIREBASE_SECURITY_RULES", AdminAuthorizationManager.getActiveBackendName())

        val allowedUids = setOf(authorizedUid)
        var persistCalls = 0
        var refreshCalls = 0
        AdminFirebaseAuthManager.protectedSessionPersistOverride = { _, _, uid, _, _, _, _, _, _, _, verifyFromServer ->
            persistCalls++
            assertTrue("Login verification must enforce Source.SERVER readback", verifyFromServer)
            if (uid in allowedUids) {
                Result.success(Unit)
            } else {
                Result.failure(
                    FirebaseFirestoreException(
                        "Missing or insufficient permissions.",
                        FirebaseFirestoreException.Code.PERMISSION_DENIED
                    )
                )
            }
        }

        val decision = AdminAuthorizationManager.verifyLoginAuthorization(
            appContext = context,
            request = sampleRequest(uid = authorizedUid),
            identity = sampleIdentity(uid = authorizedUid),
            refreshIdToken = {
                refreshCalls++
                Result.success(System.currentTimeMillis() + 600_000L)
            }
        )

        assertTrue(decision is AdminAuthorizationDecision.Authorized)
        val authorized = decision as AdminAuthorizationDecision.Authorized
        assertEquals(authorizedUid, authorized.identity.uid)
        assertEquals("FIREBASE_SECURITY_RULES", authorized.backendName)
        assertFalse(authorized.tokenRefreshed)
        assertEquals(1, persistCalls)
        assertEquals(0, refreshCalls)
    }

    @Test
    fun unauthorizedUid_notInAuthorizedList_isDeniedSafelyWithoutCrashing() = runBlocking {
        val allowedUids = setOf(authorizedUid)
        var persistCalls = 0
        var refreshCalls = 0
        AdminFirebaseAuthManager.protectedSessionPersistOverride = { _, _, uid, _, _, _, _, _, _, _, _ ->
            persistCalls++
            if (uid in allowedUids) {
                Result.success(Unit)
            } else {
                Result.failure(
                    FirebaseFirestoreException(
                        "Missing or insufficient permissions.",
                        FirebaseFirestoreException.Code.PERMISSION_DENIED
                    )
                )
            }
        }

        val intruderUid = "uid_not_in_authorized_list"
        val decision = AdminAuthorizationManager.verifyLoginAuthorization(
            appContext = context,
            request = sampleRequest(uid = intruderUid, email = "intruder@example.com"),
            identity = sampleIdentity(uid = intruderUid, email = "intruder@example.com"),
            refreshIdToken = {
                refreshCalls++
                Result.success(System.currentTimeMillis() + 600_000L)
            }
        )

        assertTrue(decision is AdminAuthorizationDecision.Denied)
        val denied = decision as AdminAuthorizationDecision.Denied
        assertTrue(denied.result is AdminAuthVerificationResult.UnauthorizedAccount)
        assertEquals(intruderUid, (denied.result as AdminAuthVerificationResult.UnauthorizedAccount).uid)
        assertTrue(denied.shouldClearLocalSession)
        assertTrue(denied.shouldSignOutFirebase)
        assertEquals("Must retry at most once after single token refresh", 2, persistCalls)
        assertEquals("Must invoke forced token refresh at most once", 1, refreshCalls)
    }

    @Test
    fun nullUser_nullContext_andBlankOrMismatchedUid_failClosedWithoutCrashing() = runBlocking {
        // 1. Null user & null context checks must never throw
        assertFalse(AdminAuthorizationManager.isAuthorizedUser(context = null, user = null))
        assertFalse(AdminAuthorizationManager.isAuthorizedUser(context = context, user = null))
        assertFalse(AdminAuthorizationManager.isAuthorizedAdminSession(context = null))
        assertFalse(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context = null, currentFirebaseUid = null))
        assertFalse(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context = context, currentFirebaseUid = null))
        assertFalse(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context = context, currentFirebaseUid = ""))
        assertFalse(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context = context, currentFirebaseUid = "   "))
        assertFalse(AdminAuthorizationManager.canModifyProductionData(context = null))
        assertFalse(AdminAuthorizationManager.canAccessAdminTab(context = null, tabIndex = 15))
        assertFalse(AdminAuthorizationManager.canSwitchToApp(context = null, targetAppId = testAppId))

        // Even with a verified session stored locally, null/blank/wrong UIDs must be rejected safely
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = authorizedEmail,
            role = AdminRole.ADMIN,
            sessionAppId = testAppId
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = authorizedUid,
            tenantId = testTenantId,
            appId = testAppId
        )
        assertFalse(AdminAuthorizationManager.isAuthorizedUser(context = context, user = null))
        assertFalse(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context, currentFirebaseUid = null))
        assertFalse(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context, currentFirebaseUid = ""))
        assertFalse(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context, currentFirebaseUid = "   "))
        assertFalse(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context, currentFirebaseUid = "uid_unlisted_user"))
        assertTrue(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context, currentFirebaseUid = authorizedUid))

        // 2. Blank or mismatched UIDs passed to async verification fail closed without invoking backend
        var backendInvoked = false
        AdminFirebaseAuthManager.protectedSessionPersistOverride = { _, _, _, _, _, _, _, _, _, _, _ ->
            backendInvoked = true
            Result.success(Unit)
        }
        AdminFirebaseAuthManager.protectedSessionFetchOverride = { _, _, _, _ ->
            backendInvoked = true
            FirestoreAuthStateResult.Missing
        }

        val blankLogin = AdminAuthorizationManager.verifyLoginAuthorization(
            appContext = context,
            request = sampleRequest(uid = "   "),
            identity = sampleIdentity(uid = "   ")
        )
        assertTrue(blankLogin is AdminAuthorizationDecision.Denied)
        assertTrue((blankLogin as AdminAuthorizationDecision.Denied).result is AdminAuthVerificationResult.Unauthenticated)

        val mismatchedLogin = AdminAuthorizationManager.verifyLoginAuthorization(
            appContext = context,
            request = sampleRequest(uid = authorizedUid),
            identity = sampleIdentity(uid = "uid_other")
        )
        assertTrue(mismatchedLogin is AdminAuthorizationDecision.Denied)
        assertTrue((mismatchedLogin as AdminAuthorizationDecision.Denied).result is AdminAuthVerificationResult.Unauthenticated)

        val blankRestore = AdminAuthorizationManager.verifyRestoredSessionAuthorization(
            appContext = context,
            request = sampleRequest(uid = ""),
            identity = sampleIdentity(uid = "")
        )
        assertTrue(blankRestore is AdminAuthorizationDecision.Denied)
        assertTrue((blankRestore as AdminAuthorizationDecision.Denied).result is AdminAuthVerificationResult.Unauthenticated)

        val blankCloudWrite = AdminAuthorizationManager.verifyCloudWriteAuthorization(
            appContext = context,
            authAppId = testAppId,
            identity = sampleIdentity(uid = " ")
        )
        assertTrue(blankCloudWrite.isFailure)
        assertFalse("Backend must never be called for blank or mismatched UIDs", backendInvoked)
    }

    @Test
    fun futureBlazeReadiness_succeedsAfterSingleForcedTokenRefresh_whenServerClaimsPropagate() = runBlocking {
        var persistCalls = 0
        var refreshCalls = 0
        val newExpiry = System.currentTimeMillis() + 900_000L

        AdminFirebaseAuthManager.protectedSessionPersistOverride = { _, _, _, _, _, _, _, _, _, _, _ ->
            persistCalls++
            if (persistCalls == 1) {
                Result.failure(
                    FirebaseFirestoreException(
                        "Missing or insufficient permissions.",
                        FirebaseFirestoreException.Code.PERMISSION_DENIED
                    )
                )
            } else {
                Result.success(Unit)
            }
        }

        val decision = AdminAuthorizationManager.verifyLoginAuthorization(
            appContext = context,
            request = sampleRequest(),
            identity = sampleIdentity(),
            refreshIdToken = {
                refreshCalls++
                Result.success(newExpiry)
            }
        )

        assertTrue(decision is AdminAuthorizationDecision.Authorized)
        val authorized = decision as AdminAuthorizationDecision.Authorized
        assertTrue(authorized.tokenRefreshed)
        assertEquals(newExpiry, authorized.identity.tokenExpiryMillis)
        assertEquals(2, persistCalls)
        assertEquals(1, refreshCalls)
    }

    @Test
    fun sparkBackend_mapsNetworkAndConnectivityErrorsWithoutRetryingTokenRefresh() = runBlocking {
        var refreshCalls = 0
        AdminFirebaseAuthManager.protectedSessionPersistOverride = { _, _, _, _, _, _, _, _, _, _, _ ->
            Result.failure(IOException("No internet connection"))
        }

        val decision = AdminAuthorizationManager.verifyLoginAuthorization(
            appContext = context,
            request = sampleRequest(),
            identity = sampleIdentity(),
            refreshIdToken = {
                refreshCalls++
                Result.success(System.currentTimeMillis() + 600_000L)
            }
        )

        assertTrue(decision is AdminAuthorizationDecision.Denied)
        val denied = decision as AdminAuthorizationDecision.Denied
        assertTrue(denied.result is AdminAuthVerificationResult.ConnectivityError)
        assertEquals(0, refreshCalls)
    }

    @Test
    fun restoreSession_handlesActiveUnauthorizedRevokedAndUnavailableCleanly() = runBlocking {
        // 1. Active session for authorized UID
        AdminFirebaseAuthManager.protectedSessionFetchOverride = { _, _, _, _ ->
            FirestoreAuthStateResult.Active(
                AdminAuthSessionRecord(
                    uid = authorizedUid,
                    email = authorizedEmail,
                    role = AdminAuthSessionRecord.ROLE_ADMIN,
                    appId = testAppId,
                    firebaseAuthTenantId = testTenantId,
                    firebaseProjectId = testProjectId,
                    status = AdminAuthSessionRecord.STATUS_ACTIVE
                )
            )
        }
        val activeDecision = AdminAuthorizationManager.verifyRestoredSessionAuthorization(
            appContext = context,
            request = sampleRequest(),
            identity = sampleIdentity()
        )
        assertTrue(activeDecision is AdminAuthorizationDecision.Authorized)

        // 2. Unavailable -> ConnectivityError without wiping local session
        AdminFirebaseAuthManager.protectedSessionFetchOverride = { _, _, _, _ ->
            FirestoreAuthStateResult.Unavailable(errorCode = "UNAVAILABLE", message = "Offline")
        }
        val offlineDecision = AdminAuthorizationManager.verifyRestoredSessionAuthorization(
            appContext = context,
            request = sampleRequest(),
            identity = sampleIdentity()
        )
        assertTrue(offlineDecision is AdminAuthorizationDecision.Denied)
        val offlineDenied = offlineDecision as AdminAuthorizationDecision.Denied
        assertTrue(offlineDenied.result is AdminAuthVerificationResult.ConnectivityError)
        assertFalse(offlineDenied.shouldClearLocalSession)
        assertFalse(offlineDenied.shouldSignOutFirebase)

        // 3. Unauthorized UID -> fails closed and forces sign-out without crashing
        AdminFirebaseAuthManager.protectedSessionFetchOverride = { _, _, _, _ ->
            FirestoreAuthStateResult.Unauthorized(
                errorCode = "PERMISSION_DENIED",
                message = "Denied by Security Rules"
            )
        }
        val deniedDecision = AdminAuthorizationManager.verifyRestoredSessionAuthorization(
            appContext = context,
            request = sampleRequest(uid = "uid_non_admin"),
            identity = sampleIdentity(uid = "uid_non_admin")
        )
        assertTrue(deniedDecision is AdminAuthorizationDecision.Denied)
        val unauthDenied = deniedDecision as AdminAuthorizationDecision.Denied
        assertTrue(unauthDenied.result is AdminAuthVerificationResult.UnauthorizedAccount)
        assertTrue(unauthDenied.shouldClearLocalSession)
        assertTrue(unauthDenied.shouldSignOutFirebase)
    }

    @Test
    fun customAuthorizationBackend_canBeSwappedWithoutChangingCallers() = runBlocking {
        val allowedUids = setOf(authorizedUid)
        val fakeBlazeBackend = object : AdminAuthorizationBackend {
            override val backendName: String = "CUSTOM_SERVER_POLICY_BACKEND"

            override suspend fun verifyLoginAccess(
                appContext: Context,
                request: AdminAuthorizationRequest,
                identity: AdminAuthVerificationResult.Authorized
            ): AdminAuthorizationDecision = if (request.uid in allowedUids) {
                AdminAuthorizationDecision.Authorized(identity = identity, backendName = backendName)
            } else {
                AdminAuthorizationDecision.Denied(
                    result = AdminAuthVerificationResult.UnauthorizedAccount(
                        uid = request.uid,
                        email = request.email,
                        tenantId = request.firebaseAuthTenantId,
                        reason = "UID not in authorized list"
                    ),
                    shouldClearLocalSession = true,
                    shouldSignOutFirebase = true
                )
            }

            override suspend fun verifyRestoredSessionAccess(
                appContext: Context,
                request: AdminAuthorizationRequest,
                identity: AdminAuthVerificationResult.Authorized
            ): AdminAuthorizationDecision = verifyLoginAccess(appContext, request, identity)

            override suspend fun verifyCloudWriteAccess(
                appContext: Context,
                authAppId: String,
                identity: AdminAuthVerificationResult.Authorized
            ): Result<AdminAuthVerificationResult.Authorized> = if (identity.uid in allowedUids) {
                Result.success(identity)
            } else {
                Result.failure(SecurityException("Unauthorized UID"))
            }

            override fun classifyFailure(
                throwable: Throwable?,
                uid: String,
                email: String,
                tenantId: String
            ): AdminAuthVerificationResult = AdminAuthVerificationResult.Error("custom")
        }

        AdminAuthorizationManager.setBackendForTesting(fakeBlazeBackend)
        assertEquals("CUSTOM_SERVER_POLICY_BACKEND", AdminAuthorizationManager.getActiveBackendName())

        // Authorized UID passes
        val okDecision = AdminAuthorizationManager.verifyLoginAuthorization(
            appContext = context,
            request = sampleRequest(uid = authorizedUid),
            identity = sampleIdentity(uid = authorizedUid)
        )
        assertTrue(okDecision is AdminAuthorizationDecision.Authorized)
        assertEquals(
            "CUSTOM_SERVER_POLICY_BACKEND",
            (okDecision as AdminAuthorizationDecision.Authorized).backendName
        )

        // Unauthorized UID fails closed without crashing
        val deniedDecision = AdminAuthorizationManager.verifyLoginAuthorization(
            appContext = context,
            request = sampleRequest(uid = "uid_unlisted"),
            identity = sampleIdentity(uid = "uid_unlisted")
        )
        assertTrue(deniedDecision is AdminAuthorizationDecision.Denied)
        assertTrue((deniedDecision as AdminAuthorizationDecision.Denied).result is AdminAuthVerificationResult.UnauthorizedAccount)

        assertTrue(
            AdminAuthorizationManager.verifyCloudWriteAuthorization(
                appContext = context,
                authAppId = testAppId,
                identity = sampleIdentity(uid = authorizedUid)
            ).isSuccess
        )
        assertTrue(
            AdminAuthorizationManager.verifyCloudWriteAuthorization(
                appContext = context,
                authAppId = testAppId,
                identity = sampleIdentity(uid = "uid_unlisted")
            ).isFailure
        )
    }

    @Test
    fun localSessionGuards_rejectUnverifiedReviewerAndExpired_andAgreeAcrossAllManagers() {
        // Logged out
        assertFalse(AdminAuthorizationManager.isAuthorizedAdminSession(null))
        assertFalse(AdminAuthorizationManager.isAuthorizedAdminSession(context))
        assertFalse(GoogleOneTapAuthManager.isAuthorizedAdmin(context))
        assertFalse(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))

        // Email-only login without Firebase UID verification must NEVER grant admin authorization
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = authorizedEmail,
            role = AdminRole.ADMIN,
            sessionAppId = testAppId
        )
        assertFalse(AdminAuthorizationManager.isAuthorizedAdminSession(context))
        assertFalse(GoogleOneTapAuthManager.isAuthorizedAdmin(context))
        assertFalse(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))
        assertFalse(AdminAuthorizationManager.canAccessAdminTab(context, 15))

        // Reviewer session must NEVER be authorized for Admin mutations
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "reviewer@example.com",
            role = AdminRole.REVIEWER,
            sessionAppId = testAppId
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = "uid_reviewer",
            tenantId = testTenantId,
            appId = testAppId
        )
        assertFalse(AdminAuthorizationManager.isAuthorizedAdminSession(context))
        assertFalse(AdminAuthorizationManager.canModifyProductionData(context))
        assertFalse(AdminAuthorizationManager.canAccessAdminTab(context, 15))

        // Verified Single Admin session with non-blank Firebase UID succeeds consistently everywhere
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = authorizedEmail,
            role = AdminRole.ADMIN,
            sessionAppId = testAppId
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = authorizedUid,
            tenantId = testTenantId,
            appId = testAppId
        )
        assertTrue(AdminAuthorizationManager.isAuthorizedAdminSession(context))
        assertTrue(AdminAuthorizationManager.canModifyProductionData(context))
        assertTrue(AdminAuthorizationManager.canAccessAdminTab(context, 15))
        assertTrue(GoogleOneTapAuthManager.isAuthorizedAdmin(context))
        assertTrue(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))
        assertTrue(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context, authorizedUid))
        assertFalse(AdminAuthorizationManager.hasActiveVerifiedAdminSession(context, "uid_different"))
    }
}
