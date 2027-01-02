package com.example.util

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.ui.screens.AdminLoginDialog
import com.example.ui.theme.SyllabusProTheme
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
 * End-to-end JVM + Robolectric test suite verifying the Admin Password Reset flow:
 * 1. Invalid, empty, and mismatched confirmation emails are rejected cleanly.
 * 2. Unauthorized emails, Reviewer accounts, and cross-account resets are blocked.
 * 3. Authorized Admin password reset binds the exact Firebase Auth tenant ID, dispatches
 *    the reset email, traces PASSWORD_RESET diagnostics, and NEVER grants Admin/Super Admin roles.
 * 4. Firebase error codes map to clear, actionable user-facing messages.
 * 5. Complete AdminLoginDialog UI journey from "Forgot / Reset Password?" -> verification email sent
 *    -> "Back to Sign In" ready for login with the new password.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class, qualifiers = "w412dp-h915dp")
class AdminPasswordResetFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        AdminSessionManager.logout(context)
        AdminAuthDebugLogger.clear(context)
    }

    @After
    fun tearDown() {
        composeTestRule.mainClock.autoAdvance = true
        AdminSessionManager.logout(context)
        AdminAuthDebugLogger.clear(context)
    }

    @Test
    fun invalidAndMismatchedEmailRequestsAreRejectedWithoutCallingFirebase() = runBlocking {
        var firebaseCalled = false

        val emptyResult = AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
            context = context,
            email = "",
            confirmEmail = "",
            resetEmailSender = { _, _ -> firebaseCalled = true }
        )
        assertTrue(emptyResult is AdminPasswordResetResult.InvalidEmail)
        assertEquals("ERROR_EMPTY_EMAIL", (emptyResult as AdminPasswordResetResult.InvalidEmail).errorCode)

        val malformedResult = AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
            context = context,
            email = "invalid-email-format",
            confirmEmail = "invalid-email-format",
            resetEmailSender = { _, _ -> firebaseCalled = true }
        )
        assertTrue(malformedResult is AdminPasswordResetResult.InvalidEmail)
        assertEquals("ERROR_INVALID_EMAIL", (malformedResult as AdminPasswordResetResult.InvalidEmail).errorCode)

        val mismatchResult = AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
            context = context,
            email = "sobhadhanaraju2@gmail.com",
            confirmEmail = "mismatched@gmail.com",
            resetEmailSender = { _, _ -> firebaseCalled = true }
        )
        assertTrue(mismatchResult is AdminPasswordResetResult.InvalidEmail)
        assertEquals("ERROR_EMAIL_MISMATCH", (mismatchResult as AdminPasswordResetResult.InvalidEmail).errorCode)

        assertFalse("Firebase must never be called for invalid email inputs", firebaseCalled)
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
    }

    @Test
    fun unauthorizedReviewerAndCrossAccountResetRequestsAreBlocked() = runBlocking {
        var firebaseCalled = false

        // 1. Unauthorized non-admin email
        val unauthorizedResult = AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
            context = context,
            email = "random.student@gmail.com",
            confirmEmail = "random.student@gmail.com",
            resetEmailSender = { _, _ -> firebaseCalled = true }
        )
        assertTrue(unauthorizedResult is AdminPasswordResetResult.UnauthorizedEmail)
        assertEquals(
            "ERROR_UNAUTHORIZED_ADMIN_EMAIL",
            (unauthorizedResult as AdminPasswordResetResult.UnauthorizedEmail).errorCode
        )

        // 2. Reviewer account cannot reset password
        val reviewerResult = AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
            context = context,
            email = AdminSessionManager.DEFAULT_REVIEWER_EMAIL,
            confirmEmail = AdminSessionManager.DEFAULT_REVIEWER_EMAIL,
            resetEmailSender = { _, _ -> firebaseCalled = true }
        )
        assertTrue(reviewerResult is AdminPasswordResetResult.UnauthorizedEmail)
        assertEquals(
            "ERROR_REVIEWER_RESET_BLOCKED",
            (reviewerResult as AdminPasswordResetResult.UnauthorizedEmail).errorCode
        )

        // 3. Signed-in verified Admin cannot trigger reset for another Admin account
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
            uid = "uid_admin_01",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en",
            appId = "andhra-pradesh-appsc-group-2-en"
        )
        val crossAccountResult = AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
            context = context,
            email = "other.admin@example.com",
            confirmEmail = "other.admin@example.com",
            resetEmailSender = { _, _ -> firebaseCalled = true }
        )
        assertTrue(crossAccountResult is AdminPasswordResetResult.UnauthorizedEmail)
        assertEquals(
            "ERROR_CROSS_ACCOUNT_RESET_BLOCKED",
            (crossAccountResult as AdminPasswordResetResult.UnauthorizedEmail).errorCode
        )

        assertFalse("Firebase must never be called for blocked reset requests", firebaseCalled)
    }

    @Test
    fun authorizedAdminResetBindsTenantDispatchesEmailAndNeverGrantsAdminAccess() = runBlocking {
        var dispatchedEmail = ""
        var boundTenantId = ""

        // A. Default app (APPSC Group 2 English -> tn-andhra-pradesh-appsc-group-2-en)
        val result = AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
            context = context,
            appId = "andhra-pradesh-appsc-group-2-en",
            email = "sobhadhanaraju2@gmail.com",
            confirmEmail = "sobhadhanaraju2@gmail.com",
            resetEmailSender = { auth, email ->
                boundTenantId = auth.tenantId.orEmpty()
                dispatchedEmail = email
            }
        )

        assertTrue("Expected EmailSent, got $result", result is AdminPasswordResetResult.EmailSent)
        val sent = result as AdminPasswordResetResult.EmailSent
        assertEquals("sobhadhanaraju2@gmail.com", dispatchedEmail)
        val expectedTenant = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-appsc-group-2-en").firebaseAuthTenantId
        assertEquals(expectedTenant, boundTenantId)
        assertEquals(expectedTenant, sent.tenantId)
        assertTrue(sent.maskedEmail.contains("***"))

        // Debug logger records PASSWORD_RESET SUCCESS without leaking raw email
        assertTrue(
            AdminAuthDebugLogger.entries.value.any {
                it.stage == AdminAuthStage.PASSWORD_RESET && it.status == AdminAuthStepStatus.SUCCESS
            }
        )

        // CRITICAL SECURITY INVARIANT: Resetting password NEVER grants Admin access
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
        assertFalse(AdminSessionManager.isFirebaseAdminVerified(context))
        assertFalse(AdminSessionManager.isSingleAdminSession(context))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 0))
        assertFalse(AdminSessionManager.canAccessAdminTab(context, 15))
        assertFalse(GoogleOneTapAuthManager.isAuthorizedAdmin(context))

        // B. Multi-tenant isolation check: AP DSC English binds its own isolated tenant ID
        var dscTenantId = ""
        val dscResult = AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
            context = context,
            appId = "andhra-pradesh-ap-dsc-en",
            email = "sobhadhanaraju2@gmail.com",
            confirmEmail = "sobhadhanaraju2@gmail.com",
            resetEmailSender = { auth, _ ->
                dscTenantId = auth.tenantId.orEmpty()
            }
        )
        assertTrue(dscResult is AdminPasswordResetResult.EmailSent)
        val dscExpectedTenant = TenantAuthManager.resolveBindingForAppId("andhra-pradesh-ap-dsc-en").firebaseAuthTenantId
        assertEquals(dscExpectedTenant, dscTenantId)
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
    }

    @Test
    fun passwordResetErrorMappingAndFailurePropagationWorkCleanly() = runBlocking {
        assertTrue(
            AdminFirebaseAuthManager.mapPasswordResetErrorCode("ERROR_TOO_MANY_REQUESTS")
                .contains("Too many", ignoreCase = true)
        )
        assertTrue(
            AdminFirebaseAuthManager.mapPasswordResetErrorCode("ERROR_NETWORK_REQUEST_FAILED")
                .contains("Network error", ignoreCase = true)
        )
        assertTrue(
            AdminFirebaseAuthManager.mapPasswordResetErrorCode("ERROR_OPERATION_NOT_ALLOWED")
                .contains("disabled", ignoreCase = true)
        )
        assertTrue(
            AdminFirebaseAuthManager.mapPasswordResetErrorCode("ERROR_USER_NOT_FOUND")
                .contains("No Email/Password Admin account", ignoreCase = true)
        )
        assertTrue(
            AdminFirebaseAuthManager.mapPasswordResetErrorCode("ERROR_AUTH_TIMEOUT")
                .contains("timed out", ignoreCase = true)
        )

        // Exception thrown by Firebase Auth returns Error without crashing or granting access
        val failureResult = AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
            context = context,
            appId = "andhra-pradesh-appsc-group-2-en",
            email = "sobhadhanaraju2@gmail.com",
            confirmEmail = "sobhadhanaraju2@gmail.com",
            resetEmailSender = { _, _ ->
                throw IllegalStateException("Simulated network failure")
            }
        )
        assertTrue(failureResult is AdminPasswordResetResult.Error)
        assertEquals(AdminAuthStage.PASSWORD_RESET, AdminAuthDebugLogger.lastFailure.value?.stage)
        assertFalse(AdminSessionManager.isAdminLoggedIn(context))
    }

    private fun pumpUi(advanceMillis: Long = 200L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(advanceMillis)
    }

    @Test
    fun uiFlow_forgotPasswordResetShowsValidationSuccessAndReturnsToLogin() {
        var loginSucceeded = false
        var dispatchedResetEmail = ""

        composeTestRule.setContent {
            SyllabusProTheme {
                AdminLoginDialog(
                    onDismiss = {},
                    onLoginSuccess = { loginSucceeded = true },
                    onSendPasswordReset = { email, confirmEmail ->
                        AdminFirebaseAuthManager.sendAdminPasswordResetEmail(
                            context = context,
                            appId = "andhra-pradesh-appsc-group-2-en",
                            email = email,
                            confirmEmail = confirmEmail,
                            resetEmailSender = { _, verifiedEmail ->
                                dispatchedResetEmail = verifiedEmail
                            }
                        )
                    }
                )
            }
        }
        pumpUi()

        // 1. Pre-enter email on Login screen and tap "Forgot / Reset Password?"
        composeTestRule.onNodeWithTag("admin_email_input").performScrollTo().performTextInput("sobhadhanaraju2@gmail.com")
        pumpUi()
        composeTestRule.onNodeWithTag("admin_forgot_password_button").performScrollTo().performClick()
        pumpUi()

        // 2. Submitting without confirming email shows clear validation error
        composeTestRule.onNodeWithTag("admin_reset_submit_button").performClick()
        pumpUi()
        composeTestRule.onNodeWithTag("admin_reset_error_text")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("confirm", substring = true, ignoreCase = true)

        // 3. Unauthorized email shows unauthorized error
        composeTestRule.onNodeWithTag("admin_reset_email_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("admin_reset_email_input").performTextInput("attacker@evil.com")
        composeTestRule.onNodeWithTag("admin_reset_confirm_email_input").performScrollTo().performTextInput("attacker@evil.com")
        pumpUi()
        composeTestRule.onNodeWithTag("admin_reset_submit_button").performClick()
        pumpUi()
        composeTestRule.onNodeWithTag("admin_reset_error_text")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Unauthorized", substring = true, ignoreCase = true)
        assertEquals("", dispatchedResetEmail)

        // 4. Valid registered Admin email + matching confirmation succeeds
        composeTestRule.onNodeWithTag("admin_reset_email_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("admin_reset_email_input").performTextInput("sobhadhanaraju2@gmail.com")
        composeTestRule.onNodeWithTag("admin_reset_confirm_email_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("admin_reset_confirm_email_input").performTextInput("sobhadhanaraju2@gmail.com")
        pumpUi()
        composeTestRule.onNodeWithTag("admin_reset_submit_button").performClick()
        pumpUi()

        assertEquals("sobhadhanaraju2@gmail.com", dispatchedResetEmail)
        composeTestRule.onNodeWithTag("admin_reset_success_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_reset_resend_button").performScrollTo().assertIsDisplayed()
        assertFalse("Password reset must never trigger onLoginSuccess", loginSucceeded)
        assertFalse("Password reset must never grant Admin session", AdminSessionManager.isAdminLoggedIn(context))

        // 5. Return to Sign In preserves email, shows post-reset banner, and allows logging in with new password
        composeTestRule.onNodeWithTag("admin_reset_return_login_button").performClick()
        pumpUi()

        composeTestRule.onNodeWithTag("admin_post_reset_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_email_input")
            .performScrollTo()
            .assertTextContains("sobhadhanaraju2@gmail.com", substring = true)
        composeTestRule.onNodeWithTag("admin_password_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_login_submit_button").assertIsDisplayed()
    }
}
