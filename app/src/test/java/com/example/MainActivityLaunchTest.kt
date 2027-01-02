package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.SampleData
import com.example.ui.components.AppFhdImage
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.AppLuminousBackground
import com.example.ui.theme.SyllabusProTheme
import com.example.util.CardAssetRegistry
import com.example.util.CentralIdentityAuthManager
import com.example.util.FirebaseAuthErrorHandler
import com.example.util.FirebaseSyncManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class MainActivityLaunchTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testMainActivityLaunchesWithoutCrashing() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                shadowOf(Looper.getMainLooper()).idle()
                assert(!activity.isFinishing)
                assert(!activity.isDestroyed)
            }
        }
    }

    @Test
    fun testRepeatedColdStartsDoNotCrashOrFreeze() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        repeat(3) {
            SampleData.logout()
            assertFalse(SampleData.hasValidSession(context))
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    shadowOf(Looper.getMainLooper()).idle()
                    assertFalse(activity.isFinishing)
                    assertFalse(activity.isDestroyed)
                }
            }
        }
    }

    @Test
    fun testPostLoginHomeScreenAndSubjectDrawablesRenderWithoutCrashing() {
        SampleData.sampleUserProfile = SampleData.sampleUserProfile.copy(
            name = "Candidate Test",
            email = "candidate@example.com",
            isLoggedIn = true,
            activeSessionId = "uid_test_post_login",
            firebaseUid = "uid_test_post_login"
        )

        val subjectDrawables = listOf(
            "history",
            "polity",
            "geography",
            "economy",
            "science",
            "mental",
            "society",
            "current"
        ).map { key -> CardAssetRegistry.getSubjectDrawable(key, key) }.distinct()

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                AppLuminousBackground(screenName = "Home Screen") {
                    subjectDrawables.forEach { resId ->
                        AppFhdImage(
                            imageUrl = "",
                            imageRes = resId,
                            contentDescription = "Subject $resId"
                        )
                    }
                    HomeScreen(
                        onNavigateToSubject = {},
                        onNavigateToCurrentAffairs = {},
                        onNavigateToPerformance = {},
                        onNavigateToSubscription = {},
                        onNavigateToPrivacy = {},
                        onNavigateToMockTests = {},
                        onNavigateToDailyQuiz = {},
                        onNavigateToProfile = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun testCentralIdentityWebClientIdAndCredentialErrorClassification() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val centralClientId = CentralIdentityAuthManager.resolveCentralWebClientId(context)
        val googleSignInClientId = CentralIdentityAuthManager.resolveGoogleSignInWebClientId(context)

        assertTrue(
            "Central Web Client ID must be configured",
            centralClientId.endsWith(".apps.googleusercontent.com", ignoreCase = true)
        )
        assertTrue(
            "Google Sign-In Web Client ID must resolve cleanly",
            googleSignInClientId.endsWith(".apps.googleusercontent.com", ignoreCase = true)
        )
        assertEquals(
            "Google Sign-In must use the central identity Web Client ID",
            centralClientId,
            googleSignInClientId
        )

        val centralAuth = FirebaseSyncManager.getCentralAuth(context)
        assertEquals(
            "Central authentication must use the shared Firebase app",
            CentralIdentityAuthManager.APP_NAME,
            centralAuth.app.name
        )
        assertNull(
            "Central authentication must never use an Identity Platform tenant",
            centralAuth.tenantId
        )

        assertEquals(
            "GOOGLE_DEVELOPER_ERROR_10",
            FirebaseAuthErrorHandler.extractCredentialErrorCode(
                GetCredentialUnknownException("[28444] Developer console is not set up correctly with SHA-1.")
            )
        )
        assertEquals(
            "GOOGLE_REAUTH_FAILED_16",
            FirebaseAuthErrorHandler.extractCredentialErrorCode(
                GetCredentialCancellationException("[16] Cannot find a matching credential / reauth failed")
            )
        )
        assertEquals(
            "NO_GOOGLE_CREDENTIAL",
            FirebaseAuthErrorHandler.extractCredentialErrorCode(NoCredentialException("No credentials available"))
        )
        assertEquals(
            "CREDENTIAL_PROVIDER_CONFIGURATION_ERROR",
            FirebaseAuthErrorHandler.extractCredentialErrorCode(
                GetCredentialProviderConfigurationException("Provider unavailable")
            )
        )
    }
}
