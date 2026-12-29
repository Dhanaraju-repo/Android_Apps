package com.example.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.AppApplication
import com.example.data.SubscriptionRepository
import com.example.model.PlanStatus
import com.example.model.SubscriptionPlan
import com.example.util.GatewayConfig
import com.example.util.PaymentCheckoutStatus
import com.example.util.PaymentGatewayManagementManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi", application = AppApplication::class)
class PaymentGatewayScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun defaultGateways(
        razorpayEnabled: Boolean = true,
        cashfreeEnabled: Boolean = true,
        playBillingEnabled: Boolean = true,
        globalMaintenance: Boolean = false
    ): List<ResolvedGatewayItem> {
        val rzp = PaymentGatewayManagementManager.getDefaultGatewayConfig("razorpay")
            .copy(isEnabled = razorpayEnabled, maintenanceMode = false)
        val cf = PaymentGatewayManagementManager.getDefaultGatewayConfig("cashfree")
            .copy(isEnabled = cashfreeEnabled, maintenanceMode = false)
        val gp = PaymentGatewayManagementManager.getDefaultGatewayConfig("google_play")
            .copy(isEnabled = playBillingEnabled, maintenanceMode = false)
        return PaymentGatewayResolver.resolveAvailableGateways(
            globalMaintenance = globalMaintenance,
            razorpayConfig = rzp,
            cashfreeConfig = cf,
            playBillingConfig = gp
        )
    }

    private fun testPlans(): List<SubscriptionPlan> = SubscriptionRepository.plans.value + SubscriptionPlan(
        id = "24_months_pro",
        name = "24 Months",
        subtitle = "Ultimate Pro Plan",
        price = 999,
        originalPrice = 2499,
        effectiveMonthly = "₹41 / month",
        discountText = "60% OFF",
        iconEmoji = "👑",
        features = listOf("All Subjects Unlocked", "Offline Downloads & Reading", "Full Length Mock Tests"),
        isBestValue = true,
        status = PlanStatus.ACTIVE
    )

    @Test
    fun dynamicPlanPricing_displays199PlanCorrectly_neverHardcoded499() {
        val gateways = defaultGateways()
        val playBilling = gateways.first { it.selectionKey == "play_billing" }
        val summary = PaymentGatewayResolver.resolvePlanSummary(
            planId = "1_month",
            isOneDayPass = false,
            plans = testPlans(),
            activeGatewayConfig = playBilling.config
        )

        composeTestRule.setContent {
            PaymentGatewayScreenContent(
                planSummary = summary,
                availableGateways = gateways,
                selectedGatewayKey = "play_billing",
                checkoutStatus = PaymentCheckoutStatus.Idle,
                onSelectGateway = {},
                onDismissStatus = {},
                onBack = {},
                onProceedClick = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_gateway_heading").assertTextContains("Google Play Billing")
        composeTestRule.onNodeWithTag("payment_gateway_subtitle").assertTextContains("Your Android subscription is purchased through Google Play")
        composeTestRule.onNodeWithTag("security_benefits_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("selected_plan_price").assertTextContains("₹ 199")
        composeTestRule.onNodeWithTag("selected_plan_original_price").assertTextContains("₹399")
        composeTestRule.onNodeWithTag("selected_plan_discount").assertTextContains("50% OFF")
        composeTestRule.onNodeWithTag("selected_plan_validity").assertTextContains("1 Month", substring = true)
        composeTestRule.onNodeWithTag("pay_with_confidence_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("proceed_to_pay_amount_text", useUnmergedTree = true).assertTextContains("Proceed to Pay ₹ 199")
        composeTestRule.onNodeWithTag("proceed_to_pay_button").assertIsEnabled()
    }

    @Test
    fun dynamicPlanPricing_displays499_799_999_andOneDayPassAccurately() {
        val gateways = defaultGateways()
        val plans = testPlans()

        val planCases = listOf(
            Triple("6_months", false, Triple(499, 999, 50)),
            Triple("12_months", false, Triple(799, 1999, 60)),
            Triple("24_months_pro", false, Triple(999, 2499, 60)),
            Triple("1_day_pass", true, Triple(15, 0, 0))
        )

        var activeSummary by mutableStateOf(
            PaymentGatewayResolver.resolvePlanSummary(
                "6_months",
                false,
                plans,
                gateways.first { it.selectionKey == "play_billing" }.config
            )
        )

        composeTestRule.setContent {
            PaymentGatewayScreenContent(
                planSummary = activeSummary,
                availableGateways = gateways,
                selectedGatewayKey = "play_billing",
                checkoutStatus = PaymentCheckoutStatus.Idle,
                onSelectGateway = {},
                onDismissStatus = {},
                onBack = {},
                onProceedClick = {}
            )
        }

        for ((planId, isOneDay, expected) in planCases) {
            val (expectedPrice, expectedOriginal, expectedDiscount) = expected
            composeTestRule.runOnIdle {
                activeSummary = PaymentGatewayResolver.resolvePlanSummary(
                    planId = planId,
                    isOneDayPass = isOneDay,
                    plans = plans,
                    activeGatewayConfig = gateways.first { it.selectionKey == "play_billing" }.config
                )
            }
            composeTestRule.waitForIdle()

            assertTrue("Plan $planId should be valid", activeSummary.isValid)
            assertEquals(expectedPrice, activeSummary.payableAmount)
            assertEquals(expectedOriginal, activeSummary.originalPrice)
            assertEquals(expectedDiscount, activeSummary.discountPercentage)

            composeTestRule.onNodeWithTag("selected_plan_price").assertTextContains("₹ $expectedPrice")
            composeTestRule.onNodeWithTag("proceed_to_pay_amount_text", useUnmergedTree = true)
                .assertTextContains("Proceed to Pay ₹ $expectedPrice")

            if (expectedOriginal > expectedPrice) {
                composeTestRule.onNodeWithTag("selected_plan_original_price").assertTextContains("₹$expectedOriginal")
                composeTestRule.onNodeWithTag("selected_plan_discount").assertTextContains("$expectedDiscount% OFF")
            }
        }
    }

    @Test
    fun invalidOrMissingPlan_showsUnavailableAndDisablesProceedButton() {
        val gateways = defaultGateways()
        val invalidSummary = PaymentGatewayResolver.resolvePlanSummary(
            planId = "non_existent_plan",
            isOneDayPass = false,
            plans = testPlans(),
            activeGatewayConfig = gateways.first { it.selectionKey == "play_billing" }.config
        )

        assertFalse(invalidSummary.isValid)
        assertEquals(0, invalidSummary.payableAmount)

        composeTestRule.setContent {
            PaymentGatewayScreenContent(
                planSummary = invalidSummary,
                availableGateways = gateways,
                selectedGatewayKey = "play_billing",
                checkoutStatus = PaymentCheckoutStatus.Idle,
                onSelectGateway = {},
                onDismissStatus = {},
                onBack = {},
                onProceedClick = {}
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("selected_plan_unavailable").assertIsDisplayed()
        composeTestRule.onNodeWithTag("proceed_to_pay_button").assertIsNotEnabled()
    }

    @Test
    fun subscriptionCheckoutOnlyDisplaysGooglePlay_whenOtherGatewaysAreConfigured() {
        val allGateways = defaultGateways(
            razorpayEnabled = true,
            cashfreeEnabled = true,
            playBillingEnabled = true
        )
        val playBilling = allGateways.first { it.selectionKey == "play_billing" }
        val summary = PaymentGatewayResolver.resolvePlanSummary("12_months", false, testPlans(), playBilling.config)
        var selectedKey by mutableStateOf<String?>("play_billing")
        var currentGateways by mutableStateOf(allGateways)
        var proceedClicks = 0

        composeTestRule.setContent {
            PaymentGatewayScreenContent(
                planSummary = summary,
                availableGateways = currentGateways,
                selectedGatewayKey = selectedKey,
                checkoutStatus = PaymentCheckoutStatus.Idle,
                onSelectGateway = { selectedKey = it },
                onDismissStatus = {},
                onBack = {},
                onProceedClick = { proceedClicks++ }
            )
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("gateway_card_google_play").assertIsSelected()
        composeTestRule.onNodeWithTag("gateway_card_razorpay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("gateway_card_cashfree").assertDoesNotExist()

        // Proceed click works with selected gateway
        composeTestRule.onNodeWithTag("proceed_to_pay_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, proceedClicks)

        // If Google Play Billing is unavailable, the checkout offers no alternative gateway.
        composeTestRule.runOnIdle {
            currentGateways = defaultGateways(razorpayEnabled = true, cashfreeEnabled = true, playBillingEnabled = false)
            selectedKey = null
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gateway_card_razorpay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("gateway_card_cashfree").assertDoesNotExist()
        composeTestRule.onNodeWithTag("gateway_card_google_play").assertDoesNotExist()
        composeTestRule.onNodeWithTag("no_gateways_available_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("proceed_to_pay_button").assertIsNotEnabled()

        // Global maintenance hides all gateways and disables Proceed
        composeTestRule.runOnIdle {
            currentGateways = defaultGateways(globalMaintenance = true)
            selectedKey = null
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("no_gateways_available_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("proceed_to_pay_button").assertIsNotEnabled()
    }

    @Test
    fun defaultGatewayConfiguration_exposesOnlyGooglePlayAndAdminCanEnableAlternatives() {
        val razorpay = PaymentGatewayManagementManager.getDefaultGatewayConfig("razorpay")
        val cashfree = PaymentGatewayManagementManager.getDefaultGatewayConfig("cashfree")
        val playBilling = PaymentGatewayManagementManager.getDefaultGatewayConfig("google_play")

        assertFalse(razorpay.isEnabled)
        assertFalse(cashfree.isEnabled)
        assertTrue(playBilling.isEnabled)
        assertEquals(
            listOf("play_billing"),
            PaymentGatewayResolver.resolveAvailableGateways(
                globalMaintenance = false,
                razorpayConfig = razorpay,
                cashfreeConfig = cashfree,
                playBillingConfig = playBilling
            ).map { it.selectionKey }
        )

        assertEquals(
            listOf("play_billing"),
            PaymentGatewayResolver.resolveAvailableGateways(
                globalMaintenance = false,
                razorpayConfig = razorpay.copy(isEnabled = true),
                cashfreeConfig = cashfree.copy(isEnabled = true),
                playBillingConfig = playBilling
            ).map { it.selectionKey }
        )
    }

    @Test
    fun paymentCheckoutStatuses_renderFeedbackAndRecoverProceedButton() {
        val gateways = defaultGateways()
        val summary = PaymentGatewayResolver.resolvePlanSummary(
            "1_month",
            false,
            testPlans(),
            gateways.first { it.selectionKey == "play_billing" }.config
        )
        var status by mutableStateOf<PaymentCheckoutStatus>(PaymentCheckoutStatus.Idle)
        var backClicked = false

        composeTestRule.setContent {
            PaymentGatewayScreenContent(
                planSummary = summary,
                availableGateways = gateways,
                selectedGatewayKey = "play_billing",
                checkoutStatus = status,
                onSelectGateway = {},
                onDismissStatus = { status = PaymentCheckoutStatus.Idle },
                onBack = { backClicked = true },
                onProceedClick = {}
            )
        }
        composeTestRule.waitForIdle()

        // Verifying disables Proceed button and shows banner
        composeTestRule.runOnIdle { status = PaymentCheckoutStatus.Verifying }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_status_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Verifying Payment Securely").assertIsDisplayed()
        composeTestRule.onNodeWithTag("proceed_to_pay_button").assertIsNotEnabled()

        // Cancelled recovers Proceed button so user can retry
        composeTestRule.runOnIdle { status = PaymentCheckoutStatus.Cancelled("Payment was cancelled by user.") }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Payment Cancelled").assertIsDisplayed()
        composeTestRule.onNodeWithTag("proceed_to_pay_button").assertIsEnabled()

        // Failed shows error and keeps Proceed enabled for retry
        composeTestRule.runOnIdle { status = PaymentCheckoutStatus.Failed("Bank declined the transaction.") }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Payment Could Not Be Completed").assertIsDisplayed()
        composeTestRule.onNodeWithTag("proceed_to_pay_button").assertIsEnabled()

        // Pending shows pending confirmation message
        composeTestRule.runOnIdle { status = PaymentCheckoutStatus.Pending("Awaiting bank confirmation.") }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Payment Pending Confirmation").assertIsDisplayed()

        // Duplicate shows already recorded state
        composeTestRule.runOnIdle { status = PaymentCheckoutStatus.Duplicate("Order already processed.") }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Transaction Already Recorded").assertIsDisplayed()

        // Success shows activated state
        composeTestRule.runOnIdle { status = PaymentCheckoutStatus.Success("txn_123", "Subscription active.") }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Subscription Activated").assertIsDisplayed()

        // Back button callback works
        composeTestRule.onNodeWithTag("payment_back_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(backClicked)
    }

    @Test
    fun gatewayPriceOverride_updatesPayableAndDiscountDynamically() {
        val customRzp = GatewayConfig(
            gatewayId = "razorpay",
            displayName = "Razorpay",
            isEnabled = true,
            planPriceOverrides = mapOf("6_months" to 399)
        )
        val summary = PaymentGatewayResolver.resolvePlanSummary(
            planId = "6_months",
            isOneDayPass = false,
            plans = testPlans(),
            activeGatewayConfig = customRzp
        )

        assertTrue(summary.isValid)
        assertEquals(399, summary.payableAmount)
        assertEquals(999, summary.originalPrice)
        assertEquals(60, summary.discountPercentage)
    }
}
