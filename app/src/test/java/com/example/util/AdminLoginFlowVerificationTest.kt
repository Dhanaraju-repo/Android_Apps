package com.example.util

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.PdfCardDesignAuthGuard
import com.example.model.TenantAccountIdentity
import com.example.model.TenantAuthBinding
import com.example.model.UserRole
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AdminLoginDialog
import com.example.ui.theme.SyllabusProTheme
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end JVM + Robolectric verification suite covering the Single-Admin Firebase Spark architecture:
 * 1. Successful Single-Admin identity verification + read-only Reviewer restrictions
 * 2. Incorrect password / invalid credentials (validation, error mapping, no infinite loading)
 * 3. Unauthorized account (PERMISSION_DENIED protected check, email-only bypass rejected, project mismatch)
 * 4. Connectivity / timeout failures surfaced cleanly without granting access
 * 5. Session expiry (TTL expiry, token expiry, AdminDashboardScreen expired guard)
 * 6. Logout (full session cleanup, UserRole.USER reset, permission revocation)
 * 7. App restart (verified active Single-Admin session survives restart; expired/mismatched fails closed)
 * 8. Firestore auth state persistence evaluation (`role == "ADMIN"` only, active/revoked/expired/scope checks)
 * 9. Auth debug logging redaction, failure pinpointing, and diagnostics panel
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class, qualifiers = "w412dp-h915dp")
class AdminLoginFlowVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        AdminSessionManager.logout(context)
        AdminFirebaseAuthManager.protectedSessionPersistOverride = null
        AdminFirebaseAuthManager.protectedSessionFetchOverride = null
    }

    private fun pumpUi(ms: Long = 250L) {
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(ms)
        composeTestRule.waitForIdle()
    }

    @After
    fun tearDown() {
        AdminFirebaseAuthManager.protectedSessionPersistOverride = null
        AdminFirebaseAuthManager.protectedSessionFetchOverride = null
        AdminSessionManager.logout(context)
    }

    // -------------------------------------------------------------------------
    // 1. SUCCESSFUL SINGLE-ADMIN VERIFICATION & REVIEWER RESTRICTIONS
    // -------------------------------------------------------------------------

    @Test
    fun scenario1_singleAdminVerificationAndReviewerRestrictions() {
        val appId = "andhra-pradesh-appsc-group-2-en"
        val tenantId = TenantAuthBinding.DEFAULT_FIREBASE_TENANT_ID
        val otherAppId = "andhra-pradesh-ap-dsc-en"
        val otherTenantId = "tn-andhra-pradesh-ap-dsc-en"

        // A. Reviewer session is strictly read-only and cannot access admin-only tabs or switch tenants
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = AdminSessionManager.DEFAULT_REVIEWER_EMAIL,
            role = AdminRole.REVIEWER,
            sessionAppId = appId
        )
        assertTrue(AdminSessionManager.isReviewerSession(context))
        assertFalse(AdminSessionManager.isSingleAdminSession(context))
        assertFalse(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))
        assertFalse(GoogleOneTapAuthManager.isAuthorizedAdmin(context))
        assertTrue(AdminSessionManager.canAccessAdminTab(context, 0))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 15))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 16))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 17))
        assertTrue(AdminSessionManager.canSwitchToApp(context, appId, tenantId))
        assertFalse(AdminSessionManager.canSwitchToApp(context, otherAppId, otherTenantId))

        // B. Email alone without Firebase UID/Security-Rules verification must NOT authorize privileged guards
        AdminSessionManager.logout(context)
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN,
            sessionAppId = appId
        )
        assertFalse(GoogleOneTapAuthManager.isAuthorizedAdmin(context))
        assertFalse(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))

        // C. Verified Single-Admin identity (no custom claims required)
        val identityEval = AdminFirebaseAuthManager.evaluateTokenIdentity(
            uid = "uid_single_admin_01",
            email = "sobhadhanaraju2@gmail.com",
            userTenantId = tenantId,
            claims = mapOf<String, Any?>("firebase" to mapOf<String, Any?>("tenant" to tenantId)),
            expectedAppId = otherAppId,
            expectedTenantId = otherTenantId,
            allowSingleAdminCrossApp = true
        )
        assertTrue(identityEval is AdminAuthVerificationResult.Authorized)
        val authAdmin = identityEval as AdminAuthVerificationResult.Authorized
        assertTrue(authAdmin.isAdmin)

        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = authAdmin.uid,
            tenantId = authAdmin.tenantId,
            appId = appId
        )

        assertTrue(AdminSessionManager.hasActiveVerifiedAdminSession(context, authAdmin.uid))
        assertTrue(AdminSessionManager.isSingleAdminSession(context))
        assertTrue(GoogleOneTapAuthManager.isAuthorizedAdmin(context))
        assertTrue(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))
        assertTrue(AdminSessionManager.canAccessAdminTab(context, 15))
        assertTrue(AdminSessionManager.canAccessAdminTab(context, 16))
        assertTrue(AdminSessionManager.canAccessAdminTab(context, 17))
        assertTrue(AdminSessionManager.canSwitchToApp(context, otherAppId, otherTenantId))
    }

    // -------------------------------------------------------------------------
    // 2. INCORRECT PASSWORD / INVALID CREDENTIALS
    // -------------------------------------------------------------------------

    @Test
    fun scenario2_incorrectPasswordAndEmptyCredentialsProduceClearErrorsWithoutSessionCreation() {
        runBlocking {
            val emptyResult = AdminFirebaseAuthManager.signInAdminWithEmailPassword(
                context = context,
                email = "",
                password = ""
            )
            assertTrue(emptyResult is AdminAuthVerificationResult.Error)
            assertEquals("ERROR_EMPTY_CREDENTIALS", (emptyResult as AdminAuthVerificationResult.Error).errorCode)
            assertFalse(AdminSessionManager.isAdminLoggedIn(context))

            val invalidEmailResult = AdminFirebaseAuthManager.signInAdminWithEmailPassword(
                context = context,
                email = "not-an-email",
                password = "wrong-password"
            )
            assertTrue(invalidEmailResult is AdminAuthVerificationResult.Error)
            assertEquals("ERROR_INVALID_EMAIL", (invalidEmailResult as AdminAuthVerificationResult.Error).errorCode)
            assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        }

        val mappedInvalidCreds = AdminFirebaseAuthManager.mapNormalizedAuthErrorCode("ERROR_INVALID_LOGIN_CREDENTIALS")
        assertTrue(mappedInvalidCreds.contains("Incorrect email or password", ignoreCase = true))
        val mappedWrongPassword = AdminFirebaseAuthManager.mapNormalizedAuthErrorCode("ERROR_WRONG_PASSWORD")
        assertTrue(mappedWrongPassword.contains("Incorrect email or password", ignoreCase = true))

        var loginSucceeded = false
        composeTestRule.setContent {
            SyllabusProTheme {
                AdminLoginDialog(
                    onDismiss = {},
                    onLoginSuccess = { loginSucceeded = true }
                )
            }
        }
        pumpUi()
        composeTestRule.onNodeWithTag("admin_email_input").performTextInput("sobhadhanaraju2@gmail.com")
        pumpUi()
        composeTestRule.onNodeWithTag("admin_login_submit_button").performClick()
        pumpUi(400L)

        assertFalse(loginSucceeded)
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        composeTestRule.onNodeWithTag("admin_login_error_text")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("password", substring = true, ignoreCase = true)
    }

    // -------------------------------------------------------------------------
    // 3. UNAUTHORIZED ACCOUNT & CONNECTIVITY FAILURES
    // -------------------------------------------------------------------------

    @Test
    fun scenario3_unauthorizedAccountsAndConnectivityErrorsHandledCleanlyWithoutGrantingAccess() {
        val appId = "andhra-pradesh-appsc-group-2-en"
        val tenantId = "tn-andhra-pradesh-appsc-group-2-en"

        // Protected Firestore operation returns PERMISSION_DENIED for non-admin UID
        val permissionDeniedResult = AdminFirebaseAuthManager.classifyProtectedVerificationFailure(
            throwable = FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            ),
            uid = "uid_student_99",
            email = "student@gmail.com",
            tenantId = tenantId
        )
        assertTrue(permissionDeniedResult is AdminAuthVerificationResult.UnauthorizedAccount)
        val friendlyMsg = AdminFirebaseAuthManager.formatUserFriendlyAuthError(permissionDeniedResult, appId, tenantId)
        assertTrue(friendlyMsg.contains("Unauthorized account", ignoreCase = true))

        // Protected Firestore operation returns UNAVAILABLE when offline
        val connectivityResult = AdminFirebaseAuthManager.classifyProtectedVerificationFailure(
            throwable = FirebaseFirestoreException(
                "Backend unavailable",
                FirebaseFirestoreException.Code.UNAVAILABLE
            ),
            uid = "uid_admin_01",
            email = "sobhadhanaraju2@gmail.com",
            tenantId = tenantId
        )
        assertTrue(connectivityResult is AdminAuthVerificationResult.ConnectivityError)
        val connMsg = AdminFirebaseAuthManager.formatUserFriendlyAuthError(connectivityResult, appId, tenantId)
        assertTrue(connMsg.contains("UNAVAILABLE", ignoreCase = true))

        // Project mismatch error formatting
        val projectMismatch = AdminAuthVerificationResult.ProjectMismatch(
            expectedProjectId = "test-firebase-project",
            actualProjectId = "other-firebase-project",
            reason = "Firebase project mismatch: app '$appId' requires project 'test-firebase-project', but APK is configured for 'other-firebase-project'."
        )
        assertTrue(
            AdminFirebaseAuthManager.formatUserFriendlyAuthError(projectMismatch, appId, tenantId)
                .contains("Firebase project mismatch", ignoreCase = true)
        )

        // Ensure no session was established and no admin privileges granted
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 0))
        assertFalse(GoogleOneTapAuthManager.isAuthorizedAdmin(context))
        assertFalse(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))
    }

    // -------------------------------------------------------------------------
    // 4. SESSION EXPIRY
    // -------------------------------------------------------------------------

    @Test
    fun scenario4_sessionExpiryRevokesAccessAndShowsDashboardExpiryGuard() {
        val pastLoginTime = System.currentTimeMillis() - (AdminSessionManager.DEFAULT_SESSION_TTL_MS + 60_000L)
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN,
            sessionTtlMs = AdminSessionManager.DEFAULT_SESSION_TTL_MS,
            nowMs = pastLoginTime
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = "uid_expired_admin",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en"
        )

        assertTrue(AdminSessionManager.isSessionExpired(context))
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        assertFalse(AdminSessionManager.hasActiveVerifiedAdminSession(context, "uid_expired_admin"))
        assertFalse(GoogleOneTapAuthManager.isAuthorizedAdmin(context))
        assertFalse(PdfCardDesignAuthGuard.isAuthorizedAdmin(context))

        val cloudCheck = runBlocking {
            AdminFirebaseAuthManager.requireAuthorizedCloudAdmin(context)
        }
        assertTrue(cloudCheck.isFailure)
        assertTrue(cloudCheck.exceptionOrNull()?.message.orEmpty().contains("expired", ignoreCase = true))

        composeTestRule.setContent {
            SyllabusProTheme {
                AdminDashboardScreen(onSwitchToUserPage = {}, onLogout = {})
            }
        }
        pumpUi(400L)
        composeTestRule.onNodeWithTag("admin_login_submit_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        pumpUi(300L)
        composeTestRule.onNodeWithTag("admin_session_expired_guard").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_reauth_button").performScrollTo().assertIsDisplayed()
    }

    // -------------------------------------------------------------------------
    // 5. LOGOUT
    // -------------------------------------------------------------------------

    @Test
    fun scenario5_logoutRevokesAllAdminPermissionsAndProfileState() {
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN,
            sessionAppId = "andhra-pradesh-appsc-group-2-en"
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = "uid_active_admin",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en",
            appId = "andhra-pradesh-appsc-group-2-en"
        )
        SampleData.syncAuthenticatedAdminProfile(
            context = context,
            uid = "uid_active_admin",
            email = "sobhadhanaraju2@gmail.com",
            displayName = "Learning Academy",
            appId = "andhra-pradesh-appsc-group-2-en",
            firebaseAuthTenantId = "tn-andhra-pradesh-appsc-group-2-en",
            firebaseProjectId = "test-firebase-project"
        )
        SampleData.isInAdminPortalState.value = true

        assertTrue(AdminSessionManager.isAdminLoggedIn(context))
        assertEquals(UserRole.ADMIN, SampleData.userProfileState.value.role)

        AdminSessionManager.logout(context)

        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        assertFalse(AdminSessionManager.isFirebaseAdminVerified(context))
        assertFalse(AdminSessionManager.isSingleAdminSession(context))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 0))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 15))
        assertFalse(SampleData.isInAdminPortalState.value)
        assertEquals(UserRole.USER, SampleData.userProfileState.value.role)
        assertFalse(SampleData.userProfileState.value.isLoggedIn)
        assertEquals("", SampleData.userProfileState.value.firebaseUid)
    }

    // -------------------------------------------------------------------------
    // 6. APP RESTART (Session Persistence & Fail-Closed on Stale Session)
    // -------------------------------------------------------------------------

    @Test
    fun scenario6_appRestartPreservesValidVerifiedAdminSessionAndFailsClosedWhenExpiredOrMismatched() {
        val appId = "andhra-pradesh-appsc-group-2-en"
        val binding = TenantAuthManager.resolveActiveTenantBinding(appIdOverride = appId, context = context)
        val uid = "uid_persisted_admin_01"

        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN,
            sessionAppId = appId
        )
        AdminSessionManager.setFirebaseAdminClaims(
            context = context,
            verified = true,
            uid = uid,
            tenantId = binding.firebaseAuthTenantId,
            appId = appId
        )
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        runBlocking {
            TenantLocalDataIsolation.prepareForIdentity(
                context = context,
                appId = appId,
                identity = TenantAccountIdentity(
                    firebaseProjectId = binding.firebaseProjectId,
                    firebaseAuthTenantId = binding.firebaseAuthTenantId,
                    appId = normalizedAppId,
                    uid = uid
                ),
                forceClear = false
            )
        }
        SampleData.syncAuthenticatedAdminProfile(
            context = context,
            uid = uid,
            email = "sobhadhanaraju2@gmail.com",
            displayName = "Learning Academy",
            appId = appId,
            firebaseAuthTenantId = binding.firebaseAuthTenantId,
            firebaseProjectId = binding.firebaseProjectId
        )

        // Simulate cold App Restart
        SampleData.initializeWithContext(context)

        assertTrue(AdminSessionManager.isAdminLoggedIn(context))
        assertTrue(AdminSessionManager.hasActiveVerifiedAdminSession(context, uid))
        assertTrue(AdminSessionManager.isSingleAdminSession(context))
        assertFalse(AdminSessionManager.hasActiveVerifiedAdminSession(context, "different_uid_999"))
        assertFalse(AdminSessionManager.hasActiveVerifiedAdminSession(context, null))

        // Simulate restart when session has expired in the meantime -> fails closed
        AdminSessionManager.expireSessionNow(context)
        SampleData.initializeWithContext(context)
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        assertFalse(AdminSessionManager.hasActiveVerifiedAdminSession(context, uid))

        val restoreResult = runBlocking {
            AdminFirebaseAuthManager.restoreAndValidatePersistedAdminSession(context, appId)
        }
        assertTrue(restoreResult is AdminAuthVerificationResult.SessionExpired)
    }

    // -------------------------------------------------------------------------
    // 7. FIRESTORE AUTH STATE PERSISTENCE EVALUATION (SINGLE-ADMIN ROLE ONLY)
    // -------------------------------------------------------------------------

    @Test
    fun scenario7_firestoreAuthStateEvaluatorEnforcesSingleAdminRoleActiveRevokedExpiredAndScopeChecks() {
        val now = 1_800_000_000_000L
        val appId = "andhra-pradesh-appsc-group-2-en"
        val uid = "uid_admin_firestore_01"

        assertEquals(
            "apps/${TenantAuthManager.normalizeInternalAppId(appId)}/admin_auth_sessions/uid_admin_firestore_01",
            AdminAuthStateRepository.sessionDocumentPath(appId, uid)
        )

        val activeRecord = AdminAuthSessionRecord(
            uid = uid,
            appId = appId,
            firebaseAuthTenantId = "tn-andhra-pradesh-appsc-group-2-en",
            firebaseProjectId = "test-firebase-project",
            email = "sobhadhanaraju2@gmail.com",
            displayName = "Learning Academy",
            role = AdminAuthSessionRecord.ROLE_ADMIN,
            status = AdminAuthSessionRecord.STATUS_ACTIVE,
            authMethod = AdminAuthSessionRecord.AUTH_METHOD_GOOGLE,
            sessionExpiresAtMs = now + 3_600_000L
        )
        assertTrue(
            AdminAuthStateRepository.evaluateRemoteSessionRecord(activeRecord, uid, appId, now)
                is FirestoreAuthStateResult.Active
        )

        // Legacy or forged role values are rejected under Single-Admin policy
        val invalidRole = AdminAuthStateRepository.evaluateRemoteSessionRecord(
            activeRecord.copy(role = "SUPER_ADMIN"),
            uid,
            appId,
            now
        )
        assertTrue(invalidRole is FirestoreAuthStateResult.Revoked)

        // Remotely revoked session fails closed
        val revoked = AdminAuthStateRepository.evaluateRemoteSessionRecord(
            activeRecord.copy(status = AdminAuthSessionRecord.STATUS_REVOKED),
            uid,
            appId,
            now
        )
        assertTrue(revoked is FirestoreAuthStateResult.Revoked)

        // Remotely signed-out session fails closed
        val signedOut = AdminAuthStateRepository.evaluateRemoteSessionRecord(
            activeRecord.copy(status = AdminAuthSessionRecord.STATUS_SIGNED_OUT),
            uid,
            appId,
            now
        )
        assertTrue(signedOut is FirestoreAuthStateResult.Revoked)

        // Expired TTL in Firestore record fails closed
        val expired = AdminAuthStateRepository.evaluateRemoteSessionRecord(
            activeRecord.copy(sessionExpiresAtMs = now - 1_000L),
            uid,
            appId,
            now
        )
        assertTrue(expired is FirestoreAuthStateResult.Expired)

        // Cross-UID or cross-app document fails closed
        assertTrue(
            AdminAuthStateRepository.evaluateRemoteSessionRecord(activeRecord, "other_uid", appId, now)
                is FirestoreAuthStateResult.Revoked
        )
        assertTrue(
            AdminAuthStateRepository.evaluateRemoteSessionRecord(activeRecord, uid, "andhra-pradesh-ap-dsc-en", now)
                is FirestoreAuthStateResult.Revoked
        )
        assertTrue(
            AdminAuthStateRepository.evaluateRemoteSessionRecord(null, uid, appId, now)
                is FirestoreAuthStateResult.Missing
        )
    }

    // -------------------------------------------------------------------------
    // 8. AUTH DEBUG LOGGING MECHANISM (REDACTION, FAILURE PINPOINTING & UI)
    // -------------------------------------------------------------------------

    @Test
    fun scenario8_authDebugLoggerRedactsSecretsPinpointsFailureAndRendersDiagnosticsPanel() {
        AdminAuthDebugLogger.clear(context)

        val sanitized = AdminAuthDebugLogger.sanitizeDetails(
            mapOf(
                "password" to "SuperSecret123!",
                "idToken" to "eyJhbGciOiJSUzI1NiJ9.payload.sig",
                "apiKey" to "AIzaSyFakeKey",
                "tenantId" to "tn-andhra-pradesh-appsc-group-2-en"
            )
        )
        assertEquals("[REDACTED]", sanitized["password"])
        assertEquals("[REDACTED]", sanitized["idToken"])
        assertEquals("[REDACTED]", sanitized["apiKey"])
        assertEquals("tn-andhra-pradesh-appsc-group-2-en", sanitized["tenantId"])
        assertTrue(AdminAuthDebugLogger.maskEmail("sobhadhanaraju2@gmail.com").contains("***"))

        composeTestRule.setContent {
            SyllabusProTheme {
                AdminLoginDialog(
                    onDismiss = {},
                    onLoginSuccess = {}
                )
            }
        }
        pumpUi()
        composeTestRule.onNodeWithTag("admin_email_input").performTextInput("sobhadhanaraju2@gmail.com")
        pumpUi()
        composeTestRule.onNodeWithTag("admin_login_submit_button").performClick()
        pumpUi(400L)

        composeTestRule.onNodeWithTag("admin_auth_failed_stage_badge")
            .performScrollTo()
            .assertIsDisplayed()
        assertEquals(AdminAuthStage.INPUT_VALIDATION, AdminAuthDebugLogger.lastFailure.value?.stage)
        assertEquals("ERROR_EMPTY_CREDENTIALS", AdminAuthDebugLogger.lastFailure.value?.errorCode)

        val persistedSummary = AdminAuthDebugLogger.getPersistedLastFailureSummary(context)
        assertTrue(persistedSummary.orEmpty().contains("INPUT_VALIDATION"))
        val report = AdminAuthDebugLogger.exportDiagnosticReport()
        assertTrue(report.contains("Exact Failure Point: INPUT_VALIDATION"))
        assertTrue(report.contains("ERROR_EMPTY_CREDENTIALS"))

        composeTestRule.onNodeWithTag("admin_auth_debug_toggle").performScrollTo().performClick()
        pumpUi(300L)
        composeTestRule.onNodeWithTag("admin_auth_debug_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_auth_copy_diagnostics_button").performScrollTo().assertIsDisplayed()
    }
}
