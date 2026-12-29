package com.example.repository

import com.example.util.GooglePlayPlanConfiguration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GooglePlayBillingAdminRepositoryTest {
    private val appId = "test-learning-app"
    private val packageName = "com.example.learningapp"

    private fun app(
        plans: List<GooglePlayPlanConfiguration> = plans(),
        published: Boolean = true
    ) = GooglePlayBillingAppAdminModel(
        appId = appId,
        appName = "Test Learning App",
        packageName = packageName,
        plans = plans,
        isPublished = published,
        publishedVersion = if (published) 1 else 0,
        draftVersion = 1
    )

    private fun plans(
        productVerified: Boolean = true,
        basePlanVerified: Boolean = true
    ) = listOf(
        "1_month",
        "3_months",
        "6_months",
        "12_months"
    ).map { planId ->
        GooglePlayPlanConfiguration(
            appId = appId,
            packageName = packageName,
            planId = planId,
            productId = "test_product_$planId",
            basePlanId = "test_base_$planId",
            productIdVerified = productVerified,
            basePlanIdVerified = basePlanVerified,
            offerIdVerified = true
        )
    }

    @Test
    fun `publish validation reports missing app scoped identifiers`() {
        val incomplete = app(
            plans().map { plan ->
                if (plan.planId == "3_months") {
                    plan.copy(productId = "", basePlanId = "")
                } else {
                    plan
                }
            }
        )

        val errors = GooglePlayBillingAdminRepository.validateForPublish(incomplete)

        assertTrue(errors.any { it.contains("3_months: Product ID is required") })
        assertTrue(errors.any { it.contains("3_months: Base Plan ID is required") })
    }

    @Test
    fun `publish validation rejects duplicate products and malformed offer ids`() {
        val invalidPlans = plans().map { plan ->
            when (plan.planId) {
                "3_months" -> plan.copy(productId = "test_product_1_month")
                "6_months" -> plan.copy(offerId = "invalid offer")
                else -> plan
            }
        }

        val errors = GooglePlayBillingAdminRepository.validateDraft(app(invalidPlans))

        assertTrue(errors.any { it.contains("assigned to both") })
        assertTrue(errors.any { it.contains("Offer ID contains unsupported characters") })
    }

    @Test
    fun `build config exports only a published fully verified app mapping`() {
        val validApp = app(
            plans().map { plan ->
                plan.copy(
                    offerId = if (plan.planId == "1_month") "verified-offer" else "",
                    offerIdVerified = true
                )
            }
        )
        val exported = GooglePlayBillingAdminRepository.exportVerifiedBuildConfig(validApp)

        assertTrue("Unexpected export failure: ${exported.exceptionOrNull()}", exported.isSuccess)
        val json = exported.getOrThrow()
        assertTrue(json.contains("\"appId\":\"$appId\""))
        assertTrue(json.contains("\"packageName\":\"$packageName\""))
        assertTrue(json.contains("\"basePlanId\":\"test_base_1_month\""))
        assertFalse(
            GooglePlayBillingAdminRepository.exportVerifiedBuildConfig(
                app(plans(productVerified = false))
            ).isSuccess
        )
        assertFalse(
            GooglePlayBillingAdminRepository.exportVerifiedBuildConfig(
                validApp.copy(
                    plans = validApp.plans.map {
                        if (it.planId == "1_month") it.copy(offerIdVerified = false) else it
                    }
                )
            ).isSuccess
        )
        assertFalse(
            GooglePlayBillingAdminRepository.exportVerifiedBuildConfig(
                app(published = false)
            ).isSuccess
        )
    }

    @Test
    fun `optional offer ids may be blank`() {
        assertEquals(emptyList<String>(), GooglePlayBillingAdminRepository.validateDraft(app()))
    }
}
