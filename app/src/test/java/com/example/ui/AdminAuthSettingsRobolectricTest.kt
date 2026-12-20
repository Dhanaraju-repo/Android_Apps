package com.example.ui

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.ui.screens.AdminAuthenticationSettingsTab
import com.example.ui.screens.CandidateGmailLoginContent
import com.example.util.AdminRole
import com.example.util.AdminSessionManager
import com.example.util.GoogleOneTapAuthManager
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class, qualifiers = "w412dp-h915dp")
class AdminAuthSettingsRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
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
            uid = "uid_single_admin_settings_test",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en",
            appId = "andhra-pradesh-appsc-group-2-en"
        )
        GoogleOneTapAuthManager.initialize(context)
        GoogleOneTapAuthManager.resetToDefaults(context)
    }

    @After
    fun tearDown() {
        composeTestRule.mainClock.autoAdvance = true
        AdminSessionManager.logout(context)
    }

    private fun pumpUi(ms: Long = 200L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(ms)
    }

    @Test
    fun `admin authentication settings tab renders all controls and buttons cleanly`() {
        var scrollIndex by mutableIntStateOf(0)
        composeTestRule.setContent {
            val listState = rememberLazyListState()
            LaunchedEffect(scrollIndex) {
                listState.scrollToItem(scrollIndex)
            }
            AdminAuthenticationSettingsTab(listState = listState)
        }
        pumpUi(300L)

        // Verify Title and Subtitle exist (items 0, 1)
        composeTestRule.onNodeWithText("Google One Tap Authentication Control").assertExists()
        composeTestRule.onNodeWithText("Current Configuration Status").assertExists()
        composeTestRule.onNodeWithText("google_one_tap_enabled").assertExists()

        // Scroll to Central Toggle Controls (item 3)
        scrollIndex = 3
        pumpUi(200L)
        composeTestRule.onNodeWithTag("google_one_tap_switch").assertExists()
        composeTestRule.onNodeWithText("Show Google One Tap login option").assertExists()
        composeTestRule.onNodeWithTag("enable_one_tap_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("disable_one_tap_button").assertDoesNotExist()

        // Verify the setting has one immutable global scope (item 4)
        scrollIndex = 4
        pumpUi(200L)
        composeTestRule.onNodeWithTag("scope_all_apps").assertExists()
        composeTestRule.onNodeWithText("Global Application Scope").assertExists()
        composeTestRule.onNodeWithTag("scope_app_override").assertDoesNotExist()

        // Scroll to Publishing and action buttons (item 5)
        scrollIndex = 5
        pumpUi(200L)
        composeTestRule.onNodeWithTag("apply_auth_settings_button").assertExists()
        composeTestRule.onNodeWithTag("refresh_auth_settings_button").assertExists()
        composeTestRule.onNodeWithTag("reset_auth_settings_button").assertDoesNotExist()
    }

    @Test
    fun `super admin can toggle enable and apply settings directly from Admin UI`() {
        var scrollIndex by mutableIntStateOf(0)
        composeTestRule.setContent {
            val listState = rememberLazyListState()
            LaunchedEffect(scrollIndex) {
                listState.scrollToItem(scrollIndex)
            }
            AdminAuthenticationSettingsTab(listState = listState)
        }
        pumpUi(300L)

        // Initially enabled by default
        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))

        // Disable One Tap with the single switch (item 3), then publish (item 5)
        scrollIndex = 3
        pumpUi(200L)
        composeTestRule.onNodeWithTag("google_one_tap_switch").performClick()
        pumpUi(100L)
        assertFalse("Disabling One Tap should hide it immediately", GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))

        scrollIndex = 5
        pumpUi(200L)
        composeTestRule.onNodeWithTag("apply_auth_settings_button").performClick()
        pumpUi(200L)

        assertFalse(GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))
        assertFalse(GoogleOneTapAuthManager.getCurrentConfig().isGloballyEnabled)

        // Enable One Tap with the same switch (item 3)
        scrollIndex = 3
        pumpUi(200L)
        composeTestRule.onNodeWithTag("google_one_tap_switch").performClick()
        pumpUi(100L)
        assertTrue("Enabling One Tap should show it immediately", GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))

        // Click Apply & Publish (item 5)
        scrollIndex = 5
        pumpUi(200L)
        composeTestRule.onNodeWithTag("apply_auth_settings_button").performClick()
        pumpUi(200L)

        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))
        assertTrue(GoogleOneTapAuthManager.getCurrentConfig().isGloballyEnabled)

        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("appsc-group2-english"))
        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("tspsc-group1-telugu"))
    }

    @Test
    fun `login screen hides One Tap when globally disabled and keeps standard Google Sign-In`() {
        // Guarantee One Tap is disabled
        GoogleOneTapAuthManager.setGloballyEnabled(context, false)
        assertFalse(GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))

        var standardGoogleLoginTriggered = false
        var emailLoginTriggered = false
        var forgotPasswordTriggered = false
        composeTestRule.setContent {
            CandidateGmailLoginContent(
                appId = "andhra-pradesh-appsc-group-2",
                isSigningIn = false,
                onGoogleLogin = {},
                onStandardGoogleLogin = { standardGoogleLoginTriggered = true },
                onEmailLoginClick = { emailLoginTriggered = true },
                onForgotPasswordClick = { forgotPasswordTriggered = true }
            )
        }
        pumpUi(300L)

        // Removed texts must not appear on the Login Screen
        composeTestRule.onNodeWithText("Access all syllabus, tests & subscriptions with your account").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sign in with Google").assertDoesNotExist()

        // Button should display clean "Continue with Google" with google_sign_in_button testTag
        composeTestRule.onNodeWithTag("google_sign_in_button").assertExists()
        composeTestRule.onNodeWithText("Continue with Google").assertExists()

        composeTestRule.onNodeWithTag("google_one_tap_button").assertDoesNotExist()

        // Clicking Google button invokes standard Google Sign-In cleanly
        composeTestRule.onNodeWithTag("google_sign_in_button").performClick()
        pumpUi(100L)
        assertTrue("Standard Google Sign-In must be triggered", standardGoogleLoginTriggered)

        // Email login, sign up, and password reset remain intact
        composeTestRule.onNodeWithTag("email_login_button").performClick()
        composeTestRule.onNodeWithTag("forgot_password_link").performClick()
        pumpUi(100L)
        assertTrue("Email login must remain functional", emailLoginTriggered)
        assertTrue("Forgot password must remain functional", forgotPasswordTriggered)
    }

    @Test
    fun `login screen renders Continue with Google One Tap and FAST badge when One Tap is enabled`() {
        // Enable One Tap
        GoogleOneTapAuthManager.setGloballyEnabled(context, true)
        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))

        var oneTapTriggered = false
        var createAccountTriggered = false
        composeTestRule.setContent {
            CandidateGmailLoginContent(
                appId = "andhra-pradesh-appsc-group-2",
                isSigningIn = false,
                onGoogleLogin = { oneTapTriggered = true },
                onStandardGoogleLogin = {},
                onCreateAccountClick = { createAccountTriggered = true }
            )
        }
        pumpUi(300L)

        // Removed texts must not appear on the Login Screen
        composeTestRule.onNodeWithText("Access all syllabus, tests & subscriptions with your account").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sign in with Google").assertDoesNotExist()

        // Primary button should display clean "Continue with Google" wired to One Tap
        composeTestRule.onNodeWithTag("google_one_tap_button").assertExists()
        composeTestRule.onNodeWithText("Continue with Google").assertExists()

        // Duplicate secondary Google pill is removed while One Tap is active
        composeTestRule.onNodeWithTag("google_sign_in_button").assertDoesNotExist()

        // Clicking One Tap invokes One Tap login
        composeTestRule.onNodeWithTag("google_one_tap_button").performClick()
        pumpUi(100L)
        assertTrue("One Tap login must be triggered", oneTapTriggered)

        // Remaining login options stay positioned and interactive
        composeTestRule.onNodeWithTag("email_login_button").assertExists()
        composeTestRule.onNodeWithTag("create_account_button").performClick()
        composeTestRule.onNodeWithTag("forgot_password_link").assertExists()
        composeTestRule.onNodeWithTag("login_help_button").assertExists()
        pumpUi(100L)
        assertTrue("Create New Account must remain functional", createAccountTriggered)
    }

    @Test
    fun `login screen adapts cleanly across compact phone and tablet viewport sizes without removed texts`() {
        GoogleOneTapAuthManager.setGloballyEnabled(context, true)

        var tabletMode by androidx.compose.runtime.mutableStateOf(false)
        composeTestRule.setContent {
            androidx.compose.foundation.layout.Box(
                modifier = if (tabletMode) {
                    androidx.compose.ui.Modifier.size(800.dp, 1024.dp)
                } else {
                    androidx.compose.ui.Modifier.size(360.dp, 640.dp)
                }
            ) {
                CandidateGmailLoginContent(
                    appId = "andhra-pradesh-appsc-group-2",
                    isSigningIn = false,
                    onGoogleLogin = {},
                    onStandardGoogleLogin = {}
                )
            }
        }
        pumpUi(300L)

        // Compact phone verification
        composeTestRule.onNodeWithText("Access all syllabus, tests & subscriptions with your account").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sign in with Google").assertDoesNotExist()
        composeTestRule.onNodeWithTag("google_one_tap_button").assertExists()
        composeTestRule.onNodeWithTag("email_login_button").assertExists()
        composeTestRule.onNodeWithTag("create_account_button").assertExists()
        composeTestRule.onNodeWithTag("forgot_password_link").assertExists()

        // Switch to tablet dimensions
        tabletMode = true
        pumpUi(300L)
        composeTestRule.onNodeWithText("Access all syllabus, tests & subscriptions with your account").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sign in with Google").assertDoesNotExist()
        composeTestRule.onNodeWithTag("google_one_tap_button").assertExists()
        composeTestRule.onNodeWithTag("email_login_button").assertExists()
        composeTestRule.onNodeWithTag("create_account_button").assertExists()
        composeTestRule.onNodeWithTag("forgot_password_link").assertExists()
        composeTestRule.onNodeWithTag("login_help_button").assertExists()
    }
}
