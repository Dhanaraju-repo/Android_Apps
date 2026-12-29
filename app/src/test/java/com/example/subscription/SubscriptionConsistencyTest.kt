package com.example.subscription

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.data.SubscriptionRepository
import com.example.model.AdminUserModel
import com.example.model.PaymentMethod
import com.example.model.PaymentStatus
import com.example.model.PlanStatus
import com.example.model.SubscriptionPlan
import com.example.model.TransactionModel
import com.example.model.UserAccountStatus
import com.example.ui.screens.PaymentGatewayResolver
import com.example.util.GatewayConfig
import com.example.util.TenantAuthManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class SubscriptionConsistencyTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        TenantAuthManager.resetForTests(context)
        SampleData.initializeWithContext(context)
        SampleData.loadAppsConfigJson(context)
        TenantAuthManager.ensureInitialized(context)
        SubscriptionRepository.initialize(context)
        SubscriptionRepository.resetToAuthoritativeDefaultsForTesting()
    }

    @After
    fun tearDown() {
        SubscriptionRepository.resetToAuthoritativeDefaultsForTesting()
    }

    @Test
    fun `all 264 apps resolve identical authoritative plan ids, prices, currencies, and canonical durations across student UI and checkout`() {
        val apps = SampleData.appsListState.toList()
        assertEquals("Expected 264 apps loaded from apps_config.json", 264, apps.size)

        val expectedDurations = mapOf(
            "1_month" to 30,
            "3_months" to 90,
            "6_months" to 180,
            "12_months" to 360
        )

        val gateway = GatewayConfig(
            gatewayId = "google_play",
            displayName = "Google Play Billing",
            isEnabled = true,
            oneDayPassEnabled = false,
            oneDayPassPriceInr = 15
        )

        apps.forEach { app ->
            val repoPlans = SubscriptionRepository.getAuthoritativePlansForApp(
                appId = app.id,
                includeInactive = false,
                includeOneDayPass = false,
                gatewayConfig = gateway
            )
            assertEquals("Expected 4 authoritative plans for ${app.id}", 4, repoPlans.map { it.id }.size)
            assertEquals(listOf("1_month", "3_months", "6_months", "12_months"), repoPlans.map { it.id })

            val sampleDataPlans = SampleData.getSubscriptionPlansForApp(app.id)
            assertEquals(repoPlans.size, sampleDataPlans.size)

            repoPlans.forEach { plan ->
                assertEquals("INR", plan.currency)
                assertEquals("₹", plan.currencySymbol)
                assertEquals(expectedDurations[plan.id], plan.durationDays)

                val summary = PaymentGatewayResolver.resolvePlanSummary(
                    planId = plan.id,
                    isOneDayPass = false,
                    plans = repoPlans,
                    activeGatewayConfig = gateway
                )
                assertTrue("Checkout summary must be valid for ${app.id}/${plan.id}", summary.isValid)
                assertEquals(plan.id, summary.planId)
                assertEquals(plan.price, summary.payableAmount)
                assertEquals(plan.durationDays * 24L, summary.durationHours)

                val mirrored = sampleDataPlans.find { it.id == plan.id }
                assertNotNull(mirrored)
                assertEquals(plan.price.toDouble(), mirrored!!.price, 0.001)
                assertEquals(plan.name, mirrored.name)
            }
        }
    }

    @Test
    fun `app-specific admin plan update overrides ALL for that app only without leaking to other apps`() {
        val dscApp = "andhra-pradesh-ap-dsc"
        val tetApp = "andhra-pradesh-ap-tet"

        val basePlan = SubscriptionRepository.getAuthoritativePlan(dscApp, "6_months")!!
        val updated = SubscriptionRepository.addOrUpdatePlan(
            basePlan.copy(
                price = 549,
                originalPrice = 1099,
                discountText = SubscriptionRepository.computeDiscountText(549, 1099),
                effectiveMonthly = SubscriptionRepository.computeEffectiveMonthly(549, 180),
                targetAppIds = listOf(dscApp)
            ),
            syncToFirestore = false
        )

        assertEquals("Canonical ID must stay identical on edit", "6_months", updated.id)

        // APPSC Group 2 keeps preserved 1M/3M/6M + proposed 12M (₹2,499, NOT_CONFIGURED)
        val appscPlans = SubscriptionRepository.getAuthoritativePlansForApp("andhra-pradesh-appsc-group-2")
        assertEquals(4, appscPlans.size)
        assertEquals(listOf(299, 799, 1499, 2499), appscPlans.map { it.price })
        assertEquals(
            listOf("CONFIGURED", "CONFIGURED", "CONFIGURED", "NOT_CONFIGURED"),
            appscPlans.map { it.configurationStatus }
        )
        assertEquals(listOf("P1M", "P3M", "P6M", "P1Y"), appscPlans.map { it.billingPeriod })
        assertTrue(appscPlans.all { it.planType == "PREPAID" && !it.autoRenewal && it.countryAvailability == "IN" })
        // AP TET uses Specialist tier from CSV catalog
        val tetCatalogPlans = SubscriptionRepository.getAuthoritativePlansForApp("andhra-pradesh-ap-tet")
        assertEquals(listOf(229, 649, 1199, 1999), tetCatalogPlans.map { it.price })

        // AP DSC sees 549 everywhere (Repository, SampleData, Checkout Resolver)
        val dscPlans = SubscriptionRepository.getAuthoritativePlansForApp(dscApp)
        assertEquals(4, dscPlans.size)
        val dscSixMonths = dscPlans.find { it.id == "6_months" }!!
        assertEquals(549, dscSixMonths.price)
        assertEquals(180, dscSixMonths.durationDays)
        assertEquals(549.0, SampleData.getSubscriptionPlansForApp(dscApp).find { it.id == "6_months" }?.price ?: 0.0, 0.001)

        val dscSummary = PaymentGatewayResolver.resolvePlanSummary(
            planId = "6_months",
            isOneDayPass = false,
            plans = dscPlans,
            activeGatewayConfig = null
        )
        assertEquals(549, dscSummary.payableAmount)
        assertEquals(180 * 24L, dscSummary.durationHours)

        // AP TET keeps Specialist catalog price (1,199) untouched
        val tetPlans = SubscriptionRepository.getAuthoritativePlansForApp(tetApp)
        val tetSixMonths = tetPlans.find { it.id == "6_months" }!!
        assertEquals(1199, tetSixMonths.price)
        assertEquals(1199.0, SampleData.getSubscriptionPlansForApp(tetApp).find { it.id == "6_months" }?.price ?: 0.0, 0.001)
    }

    @Test
    fun `inactive app override masks active global plan without affecting another app`() {
        val dscApp = "andhra-pradesh-ap-dsc"
        val tetApp = "andhra-pradesh-ap-tet"
        val dscMonthly = SubscriptionRepository.getAuthoritativePlan(dscApp, "1_month")!!

        SubscriptionRepository.addOrUpdatePlan(
            dscMonthly.copy(
                status = PlanStatus.INACTIVE,
                targetAppIds = listOf(dscApp)
            ),
            syncToFirestore = false
        )

        assertFalse(
            SubscriptionRepository.getAuthoritativePlansForApp(dscApp)
                .any { it.id == "1_month" }
        )
        assertEquals(
            PlanStatus.INACTIVE,
            SubscriptionRepository.getAuthoritativePlan(dscApp, "1_month", includeInactive = true)?.status
        )
        assertTrue(
            SubscriptionRepository.getAuthoritativePlansForApp(tetApp)
                .any { it.id == "1_month" }
        )
    }

    @Test
    fun `one-day VIP pass remains disabled across all apps`() {
        val dscApp = "andhra-pradesh-ap-dsc"
        val tetApp = "andhra-pradesh-ap-tet"

        SubscriptionRepository.setOneDayPassPrice(dscApp, 29)
        val dscGateway = GatewayConfig(
            gatewayId = "google_play",
            displayName = "Google Play Billing",
            isEnabled = true,
            oneDayPassEnabled = false,
            oneDayPassPriceInr = 29
        )

        val repoPass = SubscriptionRepository.getOneDayPassPlan(dscApp, dscGateway)
        assertEquals(PlanStatus.INACTIVE, repoPass.status)
        assertEquals(1, repoPass.durationDays)

        val activePlans = SubscriptionRepository.getAuthoritativePlansForApp(
            tetApp,
            includeInactive = false,
            includeOneDayPass = true,
            gatewayConfig = null
        )
        assertTrue(activePlans.none { it.id == "1_day_pass" })
    }

    @Test
    fun `manual assignment binds exact appId and plan metadata without cross-app leakage`() {
        val dscApp = "andhra-pradesh-ap-dsc"
        val tetApp = "andhra-pradesh-ap-tet"
        val uid = "uid_central_student_1"
        val email = "student.parity@example.com"
        val now = System.currentTimeMillis()

        SampleData.ensureAdminUser(
            AdminUserModel(
                id = uid,
                appId = dscApp,
                name = "Parity Student",
                email = email,
                phone = "",
                registeredAt = now,
                lastActiveAt = now,
                isPremium = false,
                subscriptionPlan = null,
                status = UserAccountStatus.ACTIVE,
                totalMcqsAttempted = 0,
                totalMockTestsAttempted = 0,
                averageAccuracy = 0.0
            )
        )
        SampleData.ensureAdminUser(
            AdminUserModel(
                id = uid,
                appId = tetApp,
                name = "Parity Student",
                email = email,
                phone = "",
                registeredAt = now,
                lastActiveAt = now,
                isPremium = false,
                subscriptionPlan = null,
                status = UserAccountStatus.ACTIVE,
                totalMcqsAttempted = 0,
                totalMockTestsAttempted = 0,
                averageAccuracy = 0.0
            )
        )

        val chosenPlan = SubscriptionRepository.getAuthoritativePlan(dscApp, "3_months")!!
        SampleData.assignOrUpdateUserSubscription(
            userId = uid,
            userEmail = email,
            planTitle = chosenPlan.name,
            durationDays = chosenPlan.durationDays,
            adminEmail = "admin@example.com",
            action = "ASSIGN",
            appId = dscApp,
            planId = chosenPlan.id,
            amountRupees = chosenPlan.price
        )

        val dscUser = SampleData.adminUsersState.find { it.id == uid && it.appId == dscApp }!!
        val tetUser = SampleData.adminUsersState.find { it.id == uid && it.appId == tetApp }!!

        assertTrue(dscUser.isPremium)
        assertEquals(chosenPlan.name, dscUser.subscriptionPlan)
        assertFalse("TET subscription must remain inactive", tetUser.isPremium)
        assertNull(tetUser.subscriptionPlan)

        val adminTxn = SampleData.transactionsState.firstOrNull {
            it.userId == uid && it.appId == dscApp && it.planId == "3_months"
        }
        assertNotNull("Expected ledger transaction with canonical planId", adminTxn)
        assertEquals(chosenPlan.price.toDouble(), adminTxn!!.amount, 0.001)
    }

    @Test
    fun `auditAndMigrateAuthoritativeData repairs drifted durations non-destructively and preserves historical records`() {
        val dscApp = "andhra-pradesh-ap-dsc"
        val now = System.currentTimeMillis()
        // Inject a drifted 12_months plan (365 instead of canonical 360)
        SubscriptionRepository.addOrUpdatePlan(
            SubscriptionPlan(
                id = "12_months",
                name = "12 Months",
                subtitle = "Drifted Copy",
                price = 799,
                originalPrice = 1999,
                effectiveMonthly = "₹66 / month",
                discountText = "60% OFF",
                iconEmoji = "👑",
                features = listOf("All Subjects Unlocked"),
                durationDays = 365,
                status = PlanStatus.ACTIVE,
                targetAppIds = listOf(dscApp)
            ),
            syncToFirestore = false
        )

        // Preserve historical legacy transaction & active user
        SampleData.transactionsState.add(
            TransactionModel(
                id = "txn_legacy_keep",
                appId = dscApp,
                userId = "uid_legacy_hist",
                userName = "Historical Buyer",
                planId = "admin_custom",
                planName = "Old Annual Pack",
                amount = 650.0,
                discountAmount = 0.0,
                paymentMethod = PaymentMethod.UPI,
                status = PaymentStatus.SUCCESS,
                timestamp = now - 86_400_000L
            )
        )

        val report = SubscriptionRepository.auditAndMigrateAuthoritativeData()
        assertEquals(360, SubscriptionRepository.getAuthoritativePlan(dscApp, "12_months")!!.durationDays)
        assertTrue(report.issues.any { it.type == "LEGACY_ADMIN_PLAN_ID" && it.entityId == "txn_legacy_keep" })

        val preservedTxn = SampleData.transactionsState.find { it.id == "txn_legacy_keep" }
        assertNotNull(preservedTxn)
        assertEquals(650.0, preservedTxn!!.amount, 0.001)
    }
}
