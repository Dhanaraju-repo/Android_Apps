package com.example.ui

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.ui.screens.AuthActionableAlertDialog
import com.example.ui.screens.CandidateEmailLoginScreen
import com.example.ui.screens.CandidateEmailSignUpScreen
import com.example.ui.screens.CandidateForgotPasswordScreen
import com.example.ui.screens.CandidateGmailLoginContent
import com.example.util.FirebaseAuthErrorHandler
import com.example.util.TenantAuthManager
import com.example.util.UserMetadataManager
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class, qualifiers = "w412dp-h915dp")
class EmailLoginRecoveryRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        TenantAuthManager.ensureInitialized(context)
        UserMetadataManager.resetSyncState()
    }

    @After
    fun tearDown() {
        composeTestRule.mainClock.autoAdvance = true
        UserMetadataManager.resetSyncState()
    }

    private fun pumpUi(ms: Long = 200L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `FirebaseAuthErrorHandler classifies specific Firebase Auth codes into actionable Google guidance`() {
        val collisionEx = FirebaseAuthUserCollisionException(
            "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL",
            "An account already exists with the same email address but different sign-in credentials."
        )
        val collisionAlert = FirebaseAuthErrorHandler.classifyAuthException(
            exception = collisionEx,
            email = "candidate@gmail.com",
            appName = "APPSC Group 2"
        )
        assertEquals("ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL", collisionAlert.errorCode)
        assertTrue(collisionAlert.isGoogleAccountConflict)
        assertTrue(collisionAlert.showGoogleSignInAction)
        assertTrue(collisionAlert.showResetPasswordAction)
        assertTrue(collisionAlert.message.contains("Google Sign-In"))

        // Also test REST/web-style hyphenated message tokens
        val restException = RuntimeException("Firebase: Error (auth/account-exists-with-different-credential).")
        val restAlert = FirebaseAuthErrorHandler.classifyAuthException(
            exception = restException,
            email = "workspace@example.org",
            appName = "AP DSC"
        )
        assertEquals("ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL", restAlert.errorCode)
        assertTrue(restAlert.isGoogleAccountConflict)
        assertTrue(restAlert.showGoogleSignInAction)

        // Email collision during sign-up
        val emailInUseEx = FirebaseAuthUserCollisionException(
            "ERROR_EMAIL_ALREADY_IN_USE",
            "The email address is already in use by another account."
        )
        val signUpCollision = FirebaseAuthErrorHandler.classifyAuthException(
            exception = emailInUseEx,
            email = "candidate@gmail.com",
            appName = "APPSC Group 2",
            isSignUpFlow = true
        )
        assertEquals("ERROR_EMAIL_ALREADY_IN_USE", signUpCollision.errorCode)
        assertTrue(signUpCollision.showGoogleSignInAction)
        assertTrue(signUpCollision.isGoogleAccountConflict)

        // Invalid login credentials when account is known to be Google-linked in tenant
        val invalidCredEx = FirebaseAuthInvalidCredentialsException(
            "ERROR_INVALID_LOGIN_CREDENTIALS",
            "The supplied auth credential is incorrect, malformed or has expired."
        )
        val knownGoogleAlert = FirebaseAuthErrorHandler.classifyAuthException(
            exception = invalidCredEx,
            email = "googleuser@gmail.com",
            appName = "AP DSC",
            isGoogleAccountKnownInTenant = true
        )
        assertEquals("ERROR_INVALID_LOGIN_CREDENTIALS", knownGoogleAlert.errorCode)
        assertTrue(knownGoogleAlert.isGoogleAccountConflict)
        assertTrue(knownGoogleAlert.showGoogleSignInAction)
        assertTrue(knownGoogleAlert.showResetPasswordAction)

        // User not found offers Google Sign-In and Create Account
        val userNotFoundEx = FirebaseAuthInvalidUserException(
            "ERROR_USER_NOT_FOUND",
            "There is no user record corresponding to this identifier."
        )
        val notFoundAlert = FirebaseAuthErrorHandler.classifyAuthException(
            exception = userNotFoundEx,
            email = "newuser@gmail.com",
            appName = "APPSC Group 2"
        )
        assertEquals("ERROR_USER_NOT_FOUND", notFoundAlert.errorCode)
        assertTrue(notFoundAlert.showGoogleSignInAction)
        assertTrue(notFoundAlert.showCreateAccountAction)

        // Disabled user must NOT offer Google Sign-In bypass
        val disabledEx = FirebaseAuthException("ERROR_USER_DISABLED", "The user account has been disabled.")
        val disabledAlert = FirebaseAuthErrorHandler.classifyAuthException(
            exception = disabledEx,
            email = "blocked@gmail.com",
            appName = "APPSC Group 2"
        )
        assertEquals("ERROR_USER_DISABLED", disabledAlert.errorCode)
        assertFalse(disabledAlert.showGoogleSignInAction)
        assertFalse(disabledAlert.showResetPasswordAction)

        // Operation not allowed during Google Sign-In must report Google IdP disabled on tenant (not Email/Password)
        val opNotAllowedEx = FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", "The given sign-in provider is disabled for this Firebase project.")
        val googleOpAlert = FirebaseAuthErrorHandler.classifyAuthException(
            exception = opNotAllowedEx,
            email = "sobhadhanaraju2@gmail.com",
            appName = "APPSC Group 2",
            isGoogleSignInFlow = true
        )
        assertEquals("ERROR_OPERATION_NOT_ALLOWED", googleOpAlert.errorCode)
        assertTrue(googleOpAlert.title.contains("Google Sign-In", ignoreCase = true))
        assertTrue(googleOpAlert.message.contains("google.com", ignoreCase = true))
        assertFalse(googleOpAlert.showGoogleSignInAction)

        val emailOpAlert = FirebaseAuthErrorHandler.classifyAuthException(
            exception = opNotAllowedEx,
            email = "candidate@gmail.com",
            appName = "APPSC Group 2",
            isGoogleSignInFlow = false
        )
        assertEquals("ERROR_OPERATION_NOT_ALLOWED", emailOpAlert.errorCode)
        assertTrue(emailOpAlert.title.contains("Email Sign-In", ignoreCase = true))
        assertTrue(emailOpAlert.showGoogleSignInAction)
    }

    @Test
    fun `actionable alert dialog triggers Sign in with Google and Reset Password callbacks cleanly`() {
        val alert = FirebaseAuthErrorHandler.classifyAuthException(
            exception = FirebaseAuthUserCollisionException(
                "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL",
                "Account exists with different credential."
            ),
            email = "previously.google@gmail.com",
            appName = "APPSC Group 2"
        )
        var googleTriggeredEmail: String? = null
        var resetTriggeredEmail: String? = null
        var dismissed = false

        composeTestRule.setContent {
            AuthActionableAlertDialog(
                alert = alert,
                onDismiss = { dismissed = true },
                onSignInWithGoogle = { googleTriggeredEmail = it },
                onResetPassword = { resetTriggeredEmail = it }
            )
        }
        pumpUi(200L)

        composeTestRule.onNodeWithTag("auth_actionable_alert_dialog").assertExists()
        composeTestRule.onNodeWithText("Code: ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL").assertExists()
        composeTestRule.onNodeWithTag("alert_sign_in_with_google_button").performClick()
        pumpUi(100L)
        assertEquals("previously.google@gmail.com", googleTriggeredEmail)

        composeTestRule.onNodeWithTag("alert_reset_password_button").performClick()
        pumpUi(100L)
        assertEquals("previously.google@gmail.com", resetTriggeredEmail)

        composeTestRule.onNodeWithTag("alert_dismiss_button").performClick()
        pumpUi(100L)
        assertTrue(dismissed)
    }

    @Test
    fun `email login validates blank email and short password without starting spinner`() {
        composeTestRule.setContent {
            CandidateEmailLoginScreen(
                appName = "APPSC Group 2 (English)",
                appId = "andhra-pradesh-appsc-group-2-en",
                onLoginSuccess = {},
                onNavigateToSignUp = {},
                onNavigateToForgotPassword = {},
                onBackToMainLogin = {}
            )
        }
        pumpUi(300L)

        composeTestRule.onNodeWithTag("email_login_submit_button").performScrollTo().performClick()
        pumpUi(150L)
        composeTestRule.onNodeWithText("Please enter a valid email address.").assertExists()

        composeTestRule.onNodeWithTag("email_login_input").performScrollTo().performTextReplacement("googleuser@gmail.com")
        composeTestRule.onNodeWithTag("email_login_password_input").performScrollTo().performTextReplacement("123")
        composeTestRule.onNodeWithTag("email_login_submit_button").performScrollTo().performClick()
        pumpUi(150L)
        composeTestRule.onNodeWithText("Please enter your password (at least 6 characters).").assertExists()
    }

    @Test
    fun `login screen displays loading spinner and disables login buttons during active authentication to prevent multiple clicks`() {
        var googleClicks = 0
        var emailClicks = 0
        var signUpClicks = 0

        composeTestRule.setContent {
            CandidateGmailLoginContent(
                appId = "andhra-pradesh-appsc-group-2-en",
                isSigningIn = true,
                isOneTapEnabled = false,
                onGoogleLogin = { googleClicks++ },
                onStandardGoogleLogin = { googleClicks++ },
                onEmailLoginClick = { emailClicks++ },
                onCreateAccountClick = { signUpClicks++ }
            )
        }
        pumpUi(250L)

        composeTestRule.onNodeWithTag("google_login_loading_spinner", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithText("Authenticating with Google...").assertExists()
        composeTestRule.onNodeWithTag("google_sign_in_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("email_login_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("create_account_button").assertIsNotEnabled()

        // Attempt clicks while signing in; callbacks must remain 0
        composeTestRule.onNodeWithTag("google_sign_in_button").performClick()
        composeTestRule.onNodeWithTag("email_login_button").performClick()
        composeTestRule.onNodeWithTag("create_account_button").performClick()
        pumpUi(100L)

        assertEquals(0, googleClicks)
        assertEquals(0, emailClicks)
        assertEquals(0, signUpClicks)
    }

    @Test
    fun `stalled or failed email login clears spinner and surfaces actionable Google alert and guidance card across tenants`() {
        var continueGoogleEmail: String? = null
        var forgotPasswordEmail: String? = null

        composeTestRule.setContent {
            CandidateEmailLoginScreen(
                appName = "AP DSC (English)",
                appId = "andhra-pradesh-ap-dsc-en",
                initialEmail = "previously.google@gmail.com",
                onLoginSuccess = {},
                onNavigateToSignUp = {},
                onNavigateToForgotPassword = { forgotPasswordEmail = it },
                onBackToMainLogin = {},
                onContinueWithGoogle = { continueGoogleEmail = it }
            )
        }
        pumpUi(300L)

        composeTestRule.onNodeWithTag("email_login_password_input")
            .performScrollTo()
            .performTextReplacement("Secret123")
        composeTestRule.onNodeWithTag("email_login_submit_button")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()

        // Step clock past the 15s watchdog in case the Firebase network task remains pending in offline JVM test
        repeat(16) {
            pumpUi(1_000L)
        }

        // Actionable AlertDialog must appear and guide user to Sign in with Google
        composeTestRule.onNodeWithTag("auth_actionable_alert_dialog").assertExists()
        composeTestRule.onNodeWithTag("alert_sign_in_with_google_button").performClick()
        pumpUi(150L)
        assertEquals("previously.google@gmail.com", continueGoogleEmail)
        composeTestRule.onNodeWithTag("email_login_submit_button").performScrollTo().assertIsEnabled()

        // Inline guidance card remains visible on screen even after alert closes
        composeTestRule.onAllNodesWithTag("google_linked_guidance_card").fetchSemanticsNodes().let { nodes ->
            assertTrue("Expected Google-linked guidance card to stay visible after dismissing alert", nodes.isNotEmpty())
        }
        composeTestRule.onNodeWithTag("guidance_continue_google_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("guidance_reset_password_button").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("guidance_reset_password_button").performClick()
        pumpUi(150L)
        assertEquals("previously.google@gmail.com", forgotPasswordEmail)
    }

    @Test
    fun `forgot password and signup screens render and validate inputs cleanly across tenants`() {
        var backFromForgotEmail: String? = null
        composeTestRule.setContent {
            CandidateForgotPasswordScreen(
                appId = "andhra-pradesh-appsc-group-2-en",
                initialEmail = "invalid-email",
                onBackToLogin = { backFromForgotEmail = it }
            )
        }
        pumpUi(300L)

        composeTestRule.onNodeWithTag("forgot_password_send_button").performScrollTo().performClick()
        pumpUi(150L)
        composeTestRule.onNodeWithText("Please enter a valid email address.").assertExists()

        composeTestRule.onNodeWithTag("forgot_password_back_to_login_button").performScrollTo().performClick()
        pumpUi(150L)
        assertEquals("invalid-email", backFromForgotEmail)
    }

    @Test
    fun `signup screen validates mismatched password cleanly`() {
        composeTestRule.setContent {
            CandidateEmailSignUpScreen(
                appName = "APPSC Group 2 (English)",
                appId = "andhra-pradesh-appsc-group-2-en",
                initialEmail = "candidate@gmail.com",
                onSignUpComplete = {},
                onBackToLogin = {}
            )
        }
        pumpUi(300L)

        composeTestRule.onNodeWithTag("signup_full_name_input").performScrollTo().performTextReplacement("Candidate Test")
        composeTestRule.onNodeWithTag("signup_password_input").performScrollTo().performTextReplacement("Password123")
        composeTestRule.onNodeWithTag("signup_confirm_password_input").performScrollTo().performTextReplacement("Mismatch123")
        composeTestRule.onNodeWithTag("signup_submit_button").performScrollTo().performClick()
        pumpUi(150L)

        composeTestRule.onNodeWithText("Passwords do not match. Please re-check your confirmation password.").assertExists()
    }

    @Test
    fun `UserMetadataManager recovers cleanly from incomplete sessions across repeated tenant calls`() {
        val firstFailure = AtomicReference<String?>(null)
        val firstLatch = CountDownLatch(1)

        UserMetadataManager.orchestrateAuthAndFirestoreSync(
            firebaseUser = null,
            fallbackEmail = "",
            fallbackName = "",
            appId = "andhra-pradesh-appsc-group-2-en",
            appName = "APPSC Group 2 (English)",
            onComplete = { firstLatch.countDown() },
            onTenantValidationFailed = { err ->
                firstFailure.set(err)
                firstLatch.countDown()
            }
        )

        var waited = 0
        while (firstLatch.count > 0 && waited < 40) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
            waited++
        }
        assertTrue("First sync call must terminate instead of hanging", firstLatch.await(1, TimeUnit.SECONDS))
        assertFalse(firstFailure.get().isNullOrBlank())

        val secondFailure = AtomicReference<String?>(null)
        val secondLatch = CountDownLatch(1)
        UserMetadataManager.orchestrateAuthAndFirestoreSync(
            firebaseUser = null,
            fallbackEmail = "candidate@gmail.com",
            fallbackName = "Candidate",
            appId = "andhra-pradesh-ap-dsc-en",
            appName = "AP DSC (English)",
            onComplete = { secondLatch.countDown() },
            onTenantValidationFailed = { err ->
                secondFailure.set(err)
                secondLatch.countDown()
            }
        )

        waited = 0
        while (secondLatch.count > 0 && waited < 40) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
            waited++
        }
        assertTrue("Second sync call must also complete (scope not cancelled)", secondLatch.await(1, TimeUnit.SECONDS))
        assertFalse(secondFailure.get().isNullOrBlank())

        val appscBinding = TenantAuthManager.resolveActiveTenantBinding(appIdOverride = "andhra-pradesh-appsc-group-2-en")
        val dscBinding = TenantAuthManager.resolveActiveTenantBinding(appIdOverride = "andhra-pradesh-ap-dsc-en")
        assertNotEquals(appscBinding.firebaseAuthTenantId, dscBinding.firebaseAuthTenantId)
    }
}
