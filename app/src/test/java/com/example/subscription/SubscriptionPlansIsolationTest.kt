package com.example.subscription

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.data.SubscriptionRepository
import com.example.model.PlanStatus
import com.example.model.SubscriptionPlan
import com.example.util.FirebaseSyncManager
import com.example.util.TenantAuthManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class SubscriptionPlansIsolationTest {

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
    fun `appsc group 2 strict query excludes ALL templates and preserves exact play ids and prices`() {
        val appscId = "andhra-pradesh-appsc-group-2"
        val plans = SubscriptionRepository.getStrictPlansForApp(appscId)

        assertEquals(4, plans.size)
        assertEquals(listOf("1_month", "3_months", "6_months", "12_months"), plans.map { it.id })
        assertEquals(listOf(299, 799, 1499, 2499), plans.map { it.price })
        assertEquals(
            listOf("appsc_g2_sub_1m", "appsc_g2_sub_3m", "appsc_g2_sub_6m", "appsc_g2_sub_12m"),
            plans.map { it.productIdReference }
        )
        assertEquals(
            listOf("monthly-plan", "quarterly-plan", "half-yearly-plan", "appsc-g2-annual-plan"),
            plans.map { it.basePlanIdReference }
        )
        assertTrue(plans.all { it.targetAppIds == listOf(appscId) })
        assertTrue(plans.none { it.id == "1_day_pass" })
    }

    @Test
    fun `unconfigured apps return empty strict list with zero leakage from appsc group 2 or ALL`() {
        val apps = SampleData.appsListState.toList()
        assertEquals(264, apps.size)

        val appscId = "andhra-pradesh-appsc-group-2"
        apps.filter { it.id != appscId }.forEach { otherApp ->
            val strictPlans = SubscriptionRepository.getStrictPlansForApp(otherApp.id)
            assertTrue(
                "Expected no leaked plans for ${otherApp.id}, but found: ${strictPlans.map { "${it.id}@${it.price}" }}",
                strictPlans.isEmpty()
            )
        }
        assertTrue(SubscriptionRepository.getStrictPlansForApp("ALL").isEmpty())
        assertTrue(SubscriptionRepository.getStrictPlansForApp("").isEmpty())
    }

    @Test
    fun `create edit toggle deactivate and price update on AP DSC never leaks to APPSC Group 2 or AP TET`() {
        val appscId = "andhra-pradesh-appsc-group-2"
        val dscId = "andhra-pradesh-ap-dsc"
        val tetId = "andhra-pradesh-ap-tet"

        // Create plan strictly for AP DSC
        SubscriptionRepository.addOrUpdatePlan(
            SubscriptionPlan(
                id = "3_months",
                name = "3 Months",
                subtitle = "DSC Booster",
                price = 599,
                originalPrice = 999,
                effectiveMonthly = "₹200 / month",
                discountText = "40% OFF",
                iconEmoji = "🚀",
                features = listOf("DSC Mock Tests"),
                durationDays = 90,
                targetAppIds = listOf(dscId)
            ),
            syncToFirestore = false
        )

        // AP DSC sees only its own 1 plan
        val dscAfterCreate = SubscriptionRepository.getStrictPlansForApp(dscId)
        assertEquals(1, dscAfterCreate.size)
        assertEquals(599, dscAfterCreate.single().price)
        assertEquals(listOf(dscId), dscAfterCreate.single().targetAppIds)

        // APPSC Group 2 & AP TET remain completely isolated
        assertEquals(listOf(299, 799, 1499, 2499), SubscriptionRepository.getStrictPlansForApp(appscId).map { it.price })
        assertTrue(SubscriptionRepository.getStrictPlansForApp(tetId).isEmpty())

        // Disable AP DSC plan
        SubscriptionRepository.togglePlanStatus("3_months", isEnabled = false, appId = dscId, targetAppIds = listOf(dscId))
        assertEquals(PlanStatus.INACTIVE, SubscriptionRepository.getStrictPlansForApp(dscId).single().status)
        assertEquals(PlanStatus.ACTIVE, SubscriptionRepository.getStrictPlansForApp(appscId).first { it.id == "3_months" }.status)

        // Re-enable then deactivate via deletePlan
        SubscriptionRepository.togglePlanStatus("3_months", isEnabled = true, appId = dscId, targetAppIds = listOf(dscId))
        val dscPlan = SubscriptionRepository.getStrictPlansForApp(dscId).single()
        SubscriptionRepository.deletePlan(dscPlan, dscId)
        assertEquals(PlanStatus.INACTIVE, SubscriptionRepository.getStrictPlansForApp(dscId).single().status)
        assertEquals(PlanStatus.ACTIVE, SubscriptionRepository.getStrictPlansForApp(appscId).first { it.id == "3_months" }.status)
    }

    @Test
    fun `firestore parser rejects mismatched appId and forces strict single-app ownership`() {
        val dscId = "andhra-pradesh-ap-dsc"
        val appscId = "andhra-pradesh-appsc-group-2"

        val leakedDoc = mapOf<String, Any?>(
            "appId" to appscId,
            "planId" to "1_month",
            "name" to "1 Month",
            "priceRupees" to 299,
            "isActive" to true,
            "targetAppIds" to listOf(appscId)
        )
        assertNull(FirebaseSyncManager.parseFirestoreSubscriptionPlan("1_month", leakedDoc, dscId))

        val crossScopedDoc = mapOf<String, Any?>(
            "appId" to dscId,
            "planId" to "6_months",
            "name" to "6 Months",
            "priceRupees" to 699,
            "isActive" to true,
            "targetAppIds" to listOf("ALL", appscId, dscId)
        )
        val parsed = FirebaseSyncManager.parseFirestoreSubscriptionPlan("6_months", crossScopedDoc, dscId)
        assertNotNull(parsed)
        assertEquals(listOf(dscId), parsed!!.targetAppIds)
        assertEquals(699, parsed.price)

        val oneDayPass = mapOf<String, Any?>(
            "appId" to dscId,
            "planId" to "1_day_pass",
            "name" to "1-Day VIP Pass",
            "priceRupees" to 15,
            "isActive" to true
        )
        assertNull(FirebaseSyncManager.parseFirestoreSubscriptionPlan("1_day_pass", oneDayPass, dscId))
    }

    @Test
    fun `replaceRemoteAppPlans clears stale remote plans for that app only without touching other apps`() {
        val appscId = "andhra-pradesh-appsc-group-2"
        val dscId = "andhra-pradesh-ap-dsc"
        val tetId = "andhra-pradesh-ap-tet"

        val dscInitial = listOf(
            SubscriptionPlan(
                id = "1_month",
                name = "1 Month",
                subtitle = "DSC Monthly",
                price = 249,
                originalPrice = 499,
                effectiveMonthly = "₹249 / month",
                discountText = "50% OFF",
                iconEmoji = "⚡",
                features = listOf("DSC"),
                targetAppIds = listOf("ALL", appscId)
            ),
            SubscriptionPlan(
                id = "6_months",
                name = "6 Months",
                subtitle = "DSC Half Yearly",
                price = 899,
                originalPrice = 1499,
                effectiveMonthly = "₹150 / month",
                discountText = "40% OFF",
                iconEmoji = "🎯",
                features = listOf("DSC"),
                targetAppIds = listOf(dscId)
            )
        )
        SubscriptionRepository.replaceRemoteAppPlans(dscId, dscInitial)
        assertEquals(listOf("1_month", "6_months"), SubscriptionRepository.getStrictPlansForApp(dscId).map { it.id })
        assertTrue(SubscriptionRepository.getStrictPlansForApp(dscId).all { it.targetAppIds == listOf(dscId) })

        // Remote snapshot drops 6_months for AP DSC only
        SubscriptionRepository.replaceRemoteAppPlans(dscId, listOf(dscInitial.first()))
        assertEquals(listOf("1_month"), SubscriptionRepository.getStrictPlansForApp(dscId).map { it.id })
        // APPSC Group 2's 6_months plan (₹1,499) is untouched
        assertEquals(1499, SubscriptionRepository.getStrictPlansForApp(appscId).first { it.id == "6_months" }.price)
        // AP TET stays empty
        assertTrue(SubscriptionRepository.getStrictPlansForApp(tetId).isEmpty())

        // Empty remote snapshot for APPSC Group 2 does not wipe local preserved defaults
        SubscriptionRepository.replaceRemoteAppPlans(appscId, emptyList())
        assertEquals(listOf(299, 799, 1499, 2499), SubscriptionRepository.getStrictPlansForApp(appscId).map { it.price })
        assertFalse(SubscriptionRepository.getStrictPlansForApp(appscId).any { it.id == "1_day_pass" })
    }

    @Test
    fun `storageKey keeps multi-app plans distinct from ALL`() {
        val base = SubscriptionPlan(
            id = "3_months",
            name = "3 Months",
            subtitle = "Test",
            price = 499,
            originalPrice = 999,
            effectiveMonthly = "₹166 / month",
            discountText = "50% OFF",
            iconEmoji = "🚀",
            features = emptyList(),
            targetAppIds = listOf("ALL")
        )
        val multi = base.copy(targetAppIds = listOf("andhra-pradesh-ap-tet", "andhra-pradesh-ap-dsc"))
        val multiReversed = base.copy(targetAppIds = listOf("andhra-pradesh-ap-dsc", "andhra-pradesh-ap-tet"))

        assertNotEquals(base.storageKey(), multi.storageKey())
        assertEquals(multi.storageKey(), multiReversed.storageKey())
        assertEquals("3_months::ALL", base.storageKey())
    }
}
