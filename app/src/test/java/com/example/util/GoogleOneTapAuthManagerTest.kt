package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.model.GoogleOneTapConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class GoogleOneTapAuthManagerTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        AdminSessionManager.logout(context)
        // Establish verified Single-Admin session (UID + Firebase Security Rules verification)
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
            uid = "uid_single_admin_test",
            tenantId = "tn-andhra-pradesh-appsc-group-2-en",
            appId = "andhra-pradesh-appsc-group-2-en"
        )
        GoogleOneTapAuthManager.initialize(context)
        GoogleOneTapAuthManager.resetToDefaults(context)
    }

    @After
    fun tearDown() {
        AdminSessionManager.logout(context)
    }

    @Test
    fun `default state is globally enabled by default with correct parameter name`() {
        val config = GoogleOneTapAuthManager.getCurrentConfig()
        assertTrue("Default state must be globally enabled", config.isGloballyEnabled)
        assertEquals("google_one_tap_enabled", config.parameterName)
        assertEquals(GoogleOneTapConfig.SCOPE_ALL, config.targetScope)
        assertTrue(config.appOverrides.isEmpty())

        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))
        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("telangana-tspsc-group-1"))
        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("upsc-civil-services"))
    }

    @Test
    fun `verified single admin can enable Google One Tap globally across all apps`() {
        val result = GoogleOneTapAuthManager.setGloballyEnabled(context, true)
        assertTrue("Enabling One Tap globally by verified Admin must succeed", result.isSuccess)

        val updated = GoogleOneTapAuthManager.getCurrentConfig()
        assertTrue("Global state must be enabled", updated.isGloballyEnabled)

        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))
        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("telangana-tspsc-group-1"))
        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("upsc-civil-services"))
    }

    @Test
    fun `verified single admin can disable Google One Tap globally across all apps`() {
        GoogleOneTapAuthManager.setGloballyEnabled(context, true)
        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))

        val result = GoogleOneTapAuthManager.setGloballyEnabled(context, false)
        assertTrue("Disabling One Tap globally by verified Admin must succeed", result.isSuccess)

        val updated = GoogleOneTapAuthManager.getCurrentConfig()
        assertFalse("Global state must be disabled", updated.isGloballyEnabled)

        assertFalse(GoogleOneTapAuthManager.isGoogleOneTapEnabled("andhra-pradesh-appsc-group-2"))
        assertFalse(GoogleOneTapAuthManager.isGoogleOneTapEnabled("telangana-tspsc-group-1"))
    }

    @Test
    fun `global setting applies uniformly regardless of legacy per app overrides`() {
        val legacyConfig = GoogleOneTapConfig(
            isGloballyEnabled = true,
            targetScope = GoogleOneTapConfig.SCOPE_OVERRIDE,
            appOverrides = mapOf("appsc-group2-english" to false)
        )
        assertTrue(legacyConfig.isOneTapEnabledForApp("appsc-group2-english"))
        assertTrue(legacyConfig.isOneTapEnabledForApp("tspsc-group1-telugu"))

        GoogleOneTapAuthManager.updateConfig(context, legacyConfig)
        val saved = GoogleOneTapAuthManager.getCurrentConfig()
        assertEquals(GoogleOneTapConfig.SCOPE_ALL, saved.targetScope)
        assertTrue(saved.appOverrides.isEmpty())
        assertTrue(GoogleOneTapAuthManager.isGoogleOneTapEnabled("appsc-group2-english"))

        GoogleOneTapAuthManager.setGloballyEnabled(context, false)
        assertFalse(GoogleOneTapAuthManager.isGoogleOneTapEnabled("appsc-group2-english"))
        assertFalse(GoogleOneTapAuthManager.isGoogleOneTapEnabled("tspsc-group1-telugu"))
    }

    @Test
    fun `settings persist in SharedPreferences across app re-initialization`() {
        val testConfig = GoogleOneTapConfig(
            isGloballyEnabled = true,
            targetScope = GoogleOneTapConfig.SCOPE_OVERRIDE,
            appOverrides = mapOf("test-app-1" to false, "test-app-2" to true),
            lastUpdatedTimestamp = 1731580000000L,
            lastUpdatedByEmail = "sobhadhanaraju2@gmail.com",
            lastUpdatedRole = GoogleOneTapConfig.ROLE_ADMIN
        )
        val result = GoogleOneTapAuthManager.updateConfig(context, testConfig)
        assertTrue(result.isSuccess)

        GoogleOneTapAuthManager.initialize(context)

        val restoredConfig = GoogleOneTapAuthManager.getCurrentConfig()
        assertTrue("Restored config must retain globally enabled state", restoredConfig.isGloballyEnabled)
        assertEquals(GoogleOneTapConfig.SCOPE_ALL, restoredConfig.targetScope)
        assertTrue(restoredConfig.appOverrides.isEmpty())
        assertEquals("sobhadhanaraju2@gmail.com", restoredConfig.lastUpdatedByEmail)
        assertEquals(GoogleOneTapConfig.ROLE_ADMIN, restoredConfig.lastUpdatedRole)
    }

    @Test
    fun `unauthorized user, reviewer, and email-only unverified session are blocked from updating configuration`() {
        // 1. Reviewer session
        AdminSessionManager.logout(context)
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "google.reviewer@appscprep.internal",
            role = AdminRole.REVIEWER
        )
        val attemptConfig = GoogleOneTapConfig(isGloballyEnabled = true)
        val result = GoogleOneTapAuthManager.updateConfig(context, attemptConfig)
        assertTrue("Reviewer attempt must fail", result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)

        // 2. Logged out / regular user
        AdminSessionManager.logout(context)
        val regularUserResult = GoogleOneTapAuthManager.updateConfig(context, attemptConfig)
        assertTrue("Regular user attempt must fail", regularUserResult.isFailure)
        assertTrue(regularUserResult.exceptionOrNull() is SecurityException)

        // 3. Email-only session WITHOUT Firebase UID / Security Rules verification must be rejected
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN
        )
        assertFalse(GoogleOneTapAuthManager.isAuthorizedAdmin(context))
        val unverifiedEmailOnlyResult = GoogleOneTapAuthManager.updateConfig(context, attemptConfig)
        assertTrue("Email-only unverified session must fail", unverifiedEmailOnlyResult.isFailure)
        assertTrue(unverifiedEmailOnlyResult.exceptionOrNull() is SecurityException)
    }

    @Test
    fun `applyToAllApps clears overrides and sets universal policy`() {
        GoogleOneTapAuthManager.updateConfig(
            context,
            GoogleOneTapConfig(
                isGloballyEnabled = true,
                targetScope = GoogleOneTapConfig.SCOPE_OVERRIDE,
                appOverrides = mapOf("app-1" to true, "app-2" to false)
            )
        )
        assertTrue(GoogleOneTapAuthManager.getCurrentConfig().appOverrides.isEmpty())

        val result = GoogleOneTapAuthManager.applyToAllApps(context, false)
        assertTrue(result.isSuccess)

        val current = GoogleOneTapAuthManager.getCurrentConfig()
        assertFalse(current.isGloballyEnabled)
        assertEquals(GoogleOneTapConfig.SCOPE_ALL, current.targetScope)
        assertTrue("Overrides must be cleared on apply to all apps", current.appOverrides.isEmpty())
        assertFalse(GoogleOneTapAuthManager.isGoogleOneTapEnabled("app-1"))
        assertFalse(GoogleOneTapAuthManager.isGoogleOneTapEnabled("app-2"))
    }
}
