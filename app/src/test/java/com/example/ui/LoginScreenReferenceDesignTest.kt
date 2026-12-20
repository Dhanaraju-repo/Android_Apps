package com.example.ui

import android.content.Context
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.ui.components.loginScreenCarouselHeight
import com.example.ui.components.loginScreenCarouselWidth
import com.example.ui.screens.CandidateGmailLoginContent
import com.example.ui.screens.LoginScreen
import com.example.util.GoogleOneTapAuthManager
import com.example.util.TenantAuthManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class, qualifiers = "w412dp-h915dp")
class LoginScreenReferenceDesignTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        TenantAuthManager.ensureInitialized(context)
        GoogleOneTapAuthManager.initialize(context)
        GoogleOneTapAuthManager.setGloballyEnabled(context, true)
    }

    @After
    fun tearDown() {
        composeTestRule.mainClock.autoAdvance = true
    }

    private fun pumpUi(ms: Long = 200L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `carousel preview uses the same responsive dimensions as the login screen`() {
        assertEquals(212.dp, loginScreenCarouselHeight(412.dp, 650.dp))
        assertEquals(246.dp, loginScreenCarouselHeight(412.dp, 915.dp))
        assertEquals(284.dp, loginScreenCarouselHeight(800.dp, 915.dp))
        assertEquals(300.dp, loginScreenCarouselHeight(1000.dp, 915.dp))

        assertEquals(328.dp, loginScreenCarouselWidth(360.dp))
        assertEquals(500.dp, loginScreenCarouselWidth(800.dp))
    }

    @Test
    fun `login screen reproduces reference hierarchy, uses Email Address placeholder, and omits mobile login`() {
        composeTestRule.setContent {
            CandidateGmailLoginContent(
                appId = "andhra-pradesh-appsc-group-2",
                appName = "APPSC Group-2",
                isSigningIn = false,
                onGoogleLogin = {},
                onStandardGoogleLogin = {},
                onEmailLoginSuccess = {}
            )
        }
        pumpUi(300L)

        // 1. Exact title without decorative symbols
        composeTestRule.onNodeWithTag("login_brand_title")
            .assertExists()
            .assertTextEquals("Learning Academy")

        // 2. APPSC GROUP-2 badge below title
        composeTestRule.onNodeWithTag("login_exam_badge").assertExists()
        composeTestRule.onNodeWithText("APPSC GROUP-2").assertExists()

        // 3. Top-right Login Help icon only
        composeTestRule.onNodeWithTag("login_help_button").assertExists()
        composeTestRule.onNodeWithContentDescription("Login Help").assertExists()

        // 4. Prominent student image carousel with indicator dots
        composeTestRule.onNodeWithTag("andhra_cultural_carousel").assertExists()
        composeTestRule.onNodeWithTag("carousel_page_indicators").assertExists()

        // 5. Continue with Google button
        composeTestRule.onNodeWithTag("google_one_tap_button").assertExists()
        composeTestRule.onNodeWithText("Continue with Google").assertExists()

        // 6. Centered "or" separator
        composeTestRule.onNodeWithTag("login_or_separator").assertExists()
        composeTestRule.onNodeWithText("or").assertExists()

        // 7. Email Address placeholder (NOT "Email or Mobile Number")
        composeTestRule.onNodeWithTag("login_email_card").assertExists()
        composeTestRule.onNodeWithTag("login_email_input").assertExists()
        composeTestRule.onNodeWithText("Email Address").assertExists()
        composeTestRule.onNodeWithText("Email or Mobile Number").assertDoesNotExist()
        composeTestRule.onNodeWithText("Mobile Number", substring = true).assertDoesNotExist()

        // 8. Password input with visibility toggle, Sign In button, and bottom-right links
        composeTestRule.onNodeWithTag("login_password_input").assertExists()
        composeTestRule.onNodeWithText("Password").assertExists()
        composeTestRule.onNodeWithTag("login_password_visibility_toggle").assertExists()
        composeTestRule.onNodeWithTag("email_login_button").assertExists()
        composeTestRule.onNodeWithText("Sign In").assertExists()
        composeTestRule.onNodeWithTag("create_account_button").assertExists()
        composeTestRule.onNodeWithText("Create an Account").assertExists()
        composeTestRule.onNodeWithTag("forgot_password_link").assertExists()
        composeTestRule.onNodeWithText("Forgot Password?").assertExists()
    }

    @Test
    fun `email sign-in rejects mobile numbers and short passwords while preserving password visibility toggle`() {
        var lastEmail = ""
        composeTestRule.setContent {
            CandidateGmailLoginContent(
                appId = "andhra-pradesh-appsc-group-2",
                appName = "APPSC Group-2",
                onEmailChanged = { lastEmail = it },
                onGoogleLogin = {},
                onStandardGoogleLogin = {},
                onEmailLoginSuccess = {}
            )
        }
        pumpUi(300L)

        // Password visibility toggle switches between Show password and Hide password
        composeTestRule.onNodeWithContentDescription("Show password").assertExists()
        composeTestRule.onNodeWithTag("login_password_visibility_toggle").performClick()
        pumpUi(100L)
        composeTestRule.onNodeWithContentDescription("Hide password").assertExists()
        composeTestRule.onNodeWithTag("login_password_visibility_toggle").performClick()
        pumpUi(100L)
        composeTestRule.onNodeWithContentDescription("Show password").assertExists()

        // Entering a mobile number must fail email validation (no mobile login supported)
        composeTestRule.onNodeWithTag("login_email_input").performTextReplacement("9876543210")
        composeTestRule.onNodeWithTag("login_password_input").performTextReplacement("Secret123")
        composeTestRule.onNodeWithTag("email_login_button").performClick()
        pumpUi(150L)

        composeTestRule.onNodeWithTag("login_email_error_banner").assertExists()
        composeTestRule.onNodeWithText("Please enter a valid email address.").assertExists()

        // Entering a valid email with short password must fail password validation
        composeTestRule.onNodeWithTag("login_email_input").performTextReplacement("student@example.com")
        composeTestRule.onNodeWithTag("login_password_input").performTextReplacement("123")
        composeTestRule.onNodeWithTag("email_login_button").performClick()
        pumpUi(150L)

        assertEquals("student@example.com", lastEmail)
        composeTestRule.onNodeWithText("Please enter your password (at least 6 characters).").assertExists()
    }

    @Test
    fun `loading state disables buttons and shows Google loading indicator cleanly`() {
        var googleClicks = 0
        var emailClicks = 0
        var signUpClicks = 0

        composeTestRule.setContent {
            CandidateGmailLoginContent(
                appId = "andhra-pradesh-appsc-group-2",
                appName = "APPSC Group-2",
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

        composeTestRule.onNodeWithTag("google_sign_in_button").performClick()
        composeTestRule.onNodeWithTag("email_login_button").performClick()
        composeTestRule.onNodeWithTag("create_account_button").performClick()
        pumpUi(100L)

        assertEquals(0, googleClicks)
        assertEquals(0, emailClicks)
        assertEquals(0, signUpClicks)
    }

    @Test
    fun `top-right Login Help icon opens existing LoginHelpDialog and auth links navigate cleanly`() {
        composeTestRule.setContent {
            LoginScreen(
                onLoginSuccess = {},
                onBack = {},
                onNavigateToAdminDashboard = {}
            )
        }
        pumpUi(350L)

        // Click top-right Login Help icon -> opens existing LoginHelpDialog
        composeTestRule.onNodeWithTag("login_help_button").performClick()
        pumpUi(200L)
        composeTestRule.onNodeWithText("Login & Account Help").assertExists()

        // Close help dialog
        composeTestRule.onNodeWithText("Close").performClick()
        pumpUi(200L)

        // Pre-fill email and navigate to Create an Account
        composeTestRule.onNodeWithTag("login_email_input").performTextReplacement("aspirant@example.com")
        composeTestRule.onNodeWithTag("create_account_button").performClick()
        pumpUi(300L)
        composeTestRule.onNodeWithTag("signup_submit_button").assertExists()

        // Return to main login screen and navigate to Forgot Password
        composeTestRule.onNodeWithTag("signup_back_to_login_button").performClick()
        pumpUi(300L)
        composeTestRule.onNodeWithTag("forgot_password_link").performClick()
        pumpUi(300L)
        composeTestRule.onNodeWithTag("forgot_password_send_button").assertExists()

        // Return to main login screen cleanly
        composeTestRule.onNodeWithTag("forgot_password_back_to_login_button").performClick()
        pumpUi(300L)
        composeTestRule.onNodeWithTag("candidate_login_screen").assertExists()
    }

    @Test
    fun `login screen renders consistently across mobile, tablet, and desktop viewports`() {
        var viewportWidth by mutableStateOf(360.dp)
        var viewportHeight by mutableStateOf(640.dp)
        var googleClicks = 0
        var helpClicks = 0

        composeTestRule.setContent {
            Box(modifier = Modifier.size(viewportWidth, viewportHeight)) {
                CandidateGmailLoginContent(
                    appId = "andhra-pradesh-appsc-group-2",
                    appName = "APPSC Group-2",
                    onGoogleLogin = { googleClicks++ },
                    onStandardGoogleLogin = { googleClicks++ },
                    onSupportClick = { helpClicks++ },
                    onEmailLoginSuccess = {}
                )
            }
        }

        // Mobile compact (360 x 640)
        pumpUi(250L)
        composeTestRule.onNodeWithTag("login_brand_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_help_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("andhra_cultural_carousel").assertExists()
        composeTestRule.onNodeWithTag("google_one_tap_button").assertExists()
        composeTestRule.onNodeWithTag("email_login_button").assertExists()

        // Tablet (768 x 1024)
        viewportWidth = 768.dp
        viewportHeight = 1024.dp
        pumpUi(250L)
        composeTestRule.onNodeWithTag("login_brand_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_exam_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_one_tap_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_login_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_account_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("forgot_password_link").assertIsDisplayed()

        // Desktop (1280 x 800)
        viewportWidth = 1280.dp
        viewportHeight = 800.dp
        pumpUi(250L)
        composeTestRule.onNodeWithTag("login_brand_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_help_button").performClick()
        composeTestRule.onNodeWithTag("google_one_tap_button").performClick()
        pumpUi(150L)

        assertTrue("Google Sign-In must respond on desktop layout", googleClicks == 1)
        assertTrue("Login Help icon must respond on desktop layout", helpClicks == 1)
    }

    @Test
    fun `create account and forgot password screens match Sign In reference design hierarchy across mobile and desktop viewports`() {
        var activeMode by mutableStateOf("SIGN_UP")
        var viewportWidth by mutableStateOf(412.dp)
        var viewportHeight by mutableStateOf(915.dp)

        composeTestRule.setContent {
            Box(modifier = Modifier.size(viewportWidth, viewportHeight)) {
                if (activeMode == "SIGN_UP") {
                    com.example.ui.screens.CandidateEmailSignUpScreen(
                        appName = "APPSC Group-2",
                        appId = "andhra-pradesh-appsc-group-2",
                        initialEmail = "aspirant@example.com",
                        onSignUpComplete = {},
                        onBackToLogin = {},
                        onSupportClick = {}
                    )
                } else {
                    com.example.ui.screens.CandidateForgotPasswordScreen(
                        appId = "andhra-pradesh-appsc-group-2",
                        appName = "APPSC Group-2",
                        initialEmail = "aspirant@example.com",
                        onBackToLogin = {},
                        onSupportClick = {}
                    )
                }
            }
        }
        pumpUi(300L)

        // Create an Account screen shares Sign In header, exam badge, carousel with indicator dots, and cream card
        composeTestRule.onNodeWithTag("email_signup_screen").assertExists()
        composeTestRule.onNodeWithTag("login_brand_title").assertTextEquals("Learning Academy")
        composeTestRule.onNodeWithTag("login_exam_badge").assertExists()
        composeTestRule.onNodeWithText("APPSC GROUP-2").assertExists()
        composeTestRule.onNodeWithTag("login_help_button").assertExists()
        composeTestRule.onNodeWithTag("andhra_cultural_carousel").assertExists()
        composeTestRule.onNodeWithTag("carousel_page_indicators").assertExists()
        composeTestRule.onNodeWithTag("email_signup_card").assertExists()
        composeTestRule.onNodeWithTag("signup_full_name_input").assertExists()
        composeTestRule.onNodeWithTag("signup_email_input").assertExists()
        composeTestRule.onNodeWithTag("signup_password_input").assertExists()
        composeTestRule.onNodeWithTag("signup_confirm_password_input").assertExists()
        composeTestRule.onNodeWithTag("signup_submit_button").assertExists()

        // Desktop viewport on Create an Account
        viewportWidth = 1280.dp
        viewportHeight = 800.dp
        pumpUi(250L)
        composeTestRule.onNodeWithTag("login_brand_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("signup_submit_button").assertExists()

        // Switch to Forgot Password screen and verify shared Sign In design hierarchy
        activeMode = "FORGOT_PASSWORD"
        viewportWidth = 412.dp
        viewportHeight = 915.dp
        pumpUi(300L)

        composeTestRule.onNodeWithTag("forgot_password_screen").assertExists()
        composeTestRule.onNodeWithTag("login_brand_title").assertTextEquals("Learning Academy")
        composeTestRule.onNodeWithTag("login_exam_badge").assertExists()
        composeTestRule.onNodeWithText("APPSC GROUP-2").assertExists()
        composeTestRule.onNodeWithTag("login_help_button").assertExists()
        composeTestRule.onNodeWithTag("andhra_cultural_carousel").assertExists()
        composeTestRule.onNodeWithTag("carousel_page_indicators").assertExists()
        composeTestRule.onNodeWithTag("forgot_password_card").assertExists()
        composeTestRule.onNodeWithTag("forgot_password_email_input").assertExists()
        composeTestRule.onNodeWithTag("forgot_password_send_button").assertExists()
        composeTestRule.onNodeWithTag("forgot_password_back_to_login_button").assertExists()
    }

    @Test
    fun `carousel dimensions, aspect ratio, and image bounds match identically across Sign In, Create an Account, and Forgot Password on mobile and tablet`() {
        var screenMode by mutableStateOf("SIGN_IN")
        var viewportWidth by mutableStateOf(360.dp)
        var viewportHeight by mutableStateOf(640.dp)

        composeTestRule.setContent {
            Box(modifier = Modifier.size(viewportWidth, viewportHeight)) {
                when (screenMode) {
                    "SIGN_IN" -> CandidateGmailLoginContent(
                        appId = "andhra-pradesh-appsc-group-2",
                        appName = "APPSC Group-2",
                        onGoogleLogin = {},
                        onStandardGoogleLogin = {},
                        onEmailLoginSuccess = {}
                    )
                    "SIGN_UP" -> com.example.ui.screens.CandidateEmailSignUpScreen(
                        appName = "APPSC Group-2",
                        appId = "andhra-pradesh-appsc-group-2",
                        onSignUpComplete = {},
                        onBackToLogin = {},
                        onSupportClick = {}
                    )
                    else -> com.example.ui.screens.CandidateForgotPasswordScreen(
                        appId = "andhra-pradesh-appsc-group-2",
                        appName = "APPSC Group-2",
                        onBackToLogin = {},
                        onSupportClick = {}
                    )
                }
            }
        }

        val viewports = listOf(
            360.dp to 640.dp,  // Compact mobile
            412.dp to 915.dp,  // Standard mobile
            800.dp to 1280.dp  // Tablet
        )

        for ((w, h) in viewports) {
            viewportWidth = w
            viewportHeight = h

            screenMode = "SIGN_IN"
            pumpUi(250L)
            val signInCardBounds = composeTestRule.onNodeWithTag("carousel_card_surface")
                .fetchSemanticsNode().boundsInRoot
            val signInImageBounds = composeTestRule.onNodeWithTag("carousel_slide_image_0", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot

            for (targetMode in listOf("SIGN_UP", "FORGOT_PASSWORD")) {
                screenMode = targetMode
                pumpUi(250L)
                val targetCardBounds = composeTestRule.onNodeWithTag("carousel_card_surface")
                    .fetchSemanticsNode().boundsInRoot
                val targetImageBounds = composeTestRule.onNodeWithTag("carousel_slide_image_0", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot

                assertEquals("Card width mismatch for $targetMode at ${w}x$h", signInCardBounds.width, targetCardBounds.width, 0.5f)
                assertEquals("Card height mismatch for $targetMode at ${w}x$h", signInCardBounds.height, targetCardBounds.height, 0.5f)
                assertEquals("Card left X mismatch for $targetMode at ${w}x$h", signInCardBounds.left, targetCardBounds.left, 0.5f)

                assertEquals("Image width mismatch for $targetMode at ${w}x$h", signInImageBounds.width, targetImageBounds.width, 0.5f)
                assertEquals("Image height mismatch for $targetMode at ${w}x$h", signInImageBounds.height, targetImageBounds.height, 0.5f)
                assertEquals("Image left X mismatch for $targetMode at ${w}x$h", signInImageBounds.left, targetImageBounds.left, 0.5f)

                val signInAspect = signInImageBounds.width / signInImageBounds.height
                val targetAspect = targetImageBounds.width / targetImageBounds.height
                assertEquals("Aspect ratio mismatch for $targetMode at ${w}x$h", signInAspect, targetAspect, 0.005f)
            }
        }
    }
}
