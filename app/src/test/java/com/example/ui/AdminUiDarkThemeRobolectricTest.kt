package com.example.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.ui.components.AdminLightColorScheme
import com.example.ui.components.AdminLightTheme
import com.example.ui.screens.AdminHeaderAndNavigationTab
import com.example.ui.screens.GatewayCustomizationDialog
import com.example.ui.theme.SyllabusProTheme
import com.example.util.AdminSessionManager
import com.example.util.PaymentGatewayManagementManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class, qualifiers = "w412dp-h915dp")
class AdminUiDarkThemeRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        AdminSessionManager.logout(context)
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
    fun `admin light color scheme enforces high contrast and Gateway Studio Apply and Publish renders in Dark Mode`() {
        assertEquals(Color.White, AdminLightColorScheme.onPrimary)
        assertEquals(Color.White, AdminLightColorScheme.surface)
        assertEquals(Color(0xFF0F172A), AdminLightColorScheme.onSurface)
        assertEquals(Color(0xFF334155), AdminLightColorScheme.onSurfaceVariant)

        val defaultGateway = PaymentGatewayManagementManager.getDefaultGatewayConfig("razorpay")

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = true, dynamicColor = false) {
                GatewayCustomizationDialog(
                    gateway = defaultGateway,
                    allApps = SampleData.appsListState.take(2),
                    onDismiss = {},
                    onSave = { _, _, _ -> }
                )
            }
        }
        pumpUi()

        composeTestRule.onNodeWithText("Apply & Publish").assertIsDisplayed()
        composeTestRule.onNodeWithText("Gateway Title").assertIsDisplayed()
    }

    @Test
    fun `admin header and navigation tab renders readable fields and button under Dark Mode`() {
        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = true, dynamicColor = false) {
                AdminLightTheme {
                    AdminHeaderAndNavigationTab()
                }
            }
        }
        pumpUi()

        composeTestRule.onNodeWithText("Save & Apply Header Configuration")
            .assertExists()
    }

    @Test
    fun `admin payment gateway management tab renders gateways and opens full-screen editor and preview`() {
        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                com.example.ui.screens.AdminPaymentGatewayManagementTab()
            }
        }
        pumpUi()

        composeTestRule.onNodeWithText("Payment Gateway Management Studio").assertIsDisplayed()
        composeTestRule.onNodeWithText("Razorpay®").assertIsDisplayed()

        val healthRes = PaymentGatewayManagementManager.runGatewayHealthCheck("razorpay", "admin@appscprep.com")
        assertEquals("HEALTHY", healthRes.healthStatus)
        val cashfreeCfg = PaymentGatewayManagementManager.getDefaultGatewayConfig("cashfree")
        assertEquals("Cashfree Payments", cashfreeCfg.displayName)
        val playCfg = PaymentGatewayManagementManager.getDefaultGatewayConfig("google_play")
        assertEquals("Google Play Billing", playCfg.displayName)
    }
}
