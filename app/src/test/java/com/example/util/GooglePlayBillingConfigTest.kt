package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GooglePlayBillingConfigTest {
    private val appId = "andhra-pradesh-appsc-group-2"
    private val packageName = "com.independent.examapps.andhrapradesh.appscgroup2"
    private val config = """
        {
          "appId": "$appId",
          "packageName": "$packageName",
          "plans": {
            "1_month": {
              "productId": "andhra_pradesh_appsc_group_2_sub_1month",
              "basePlanId": "test-only-monthly"
            },
            "3_months": {
              "productId": "andhra_pradesh_appsc_group_2_sub_3months",
              "basePlanId": "test-only-quarterly"
            },
            "6_months": {
              "productId": "andhra_pradesh_appsc_group_2_sub_6months",
              "basePlanId": "test-only-half-year"
            },
            "12_months": {
              "productId": "andhra_pradesh_appsc_group_2_sub_12months",
              "basePlanId": "test-only-annual"
            }
          }
        }
    """.trimIndent()

    @Test
    fun `Play price requires exact product base plan and offer and exposes configured price mismatches`() {
        val expectation = GooglePlayPriceExpectation(299, "INR")
        val offers = listOf(
            GooglePlayOfferPriceCandidate(
                basePlanId = "other-base-plan",
                offerId = "",
                offerToken = "other-token",
                formattedPrice = "₹299.00",
                priceAmountMicros = 299_000_000L,
                currencyCode = "INR"
            ),
            GooglePlayOfferPriceCandidate(
                basePlanId = "test-only-monthly",
                offerId = "",
                offerToken = "monthly-token",
                formattedPrice = "₹299.00",
                priceAmountMicros = 299_000_000L,
                currencyCode = "INR"
            )
        )

        val matching = resolveGooglePlayPlanPrice(
            expectedProductId = "expected-product",
            actualProductId = "expected-product",
            expectedBasePlanId = "test-only-monthly",
            expectedOfferId = "",
            expectation = expectation,
            offers = offers
        )
        val missing = resolveGooglePlayPlanPrice(
            expectedProductId = "expected-product",
            actualProductId = "expected-product",
            expectedBasePlanId = "missing-base-plan",
            expectedOfferId = "",
            expectation = expectation,
            offers = offers
        )
        val mismatchedProduct = resolveGooglePlayPlanPrice(
            expectedProductId = "expected-product",
            actualProductId = "another-product",
            expectedBasePlanId = "test-only-monthly",
            expectedOfferId = "",
            expectation = expectation,
            offers = offers
        )
        val mismatchedPrice = resolveGooglePlayPlanPrice(
            expectedProductId = "expected-product",
            actualProductId = "expected-product",
            expectedBasePlanId = "test-only-monthly",
            expectedOfferId = "",
            expectation = GooglePlayPriceExpectation(300, "INR"),
            offers = offers
        )

        assertEquals("₹299.00", matching?.formattedPrice)
        assertTrue(matching?.matchesConfiguredPrice == true)
        assertEquals(null, missing)
        assertEquals(null, mismatchedProduct)
        assertEquals("₹299.00", mismatchedPrice?.formattedPrice)
        assertFalse(mismatchedPrice?.matchesConfiguredPrice == true)
    }

    @Test
    fun `product and base plan mappings resolve only for the selected app`() {
        val result = GooglePlayBillingConfig.resolvePlanConfiguration(
            rawConfig = config,
            requestedAppId = appId,
            expectedAppId = appId,
            expectedPackageName = packageName,
            requestedPlanId = "1_month"
        )

        assertTrue(result.isSuccess)
        assertEquals(
            "andhra_pradesh_appsc_group_2_sub_1month",
            result.getOrThrow().productId
        )
        assertEquals("test-only-monthly", result.getOrThrow().basePlanId)
        assertEquals(
            "1_month",
            GooglePlayBillingConfig.resolvePlanIdForProductId(
                rawConfig = config,
                requestedAppId = appId,
                expectedAppId = appId,
                expectedPackageName = packageName,
                productId = "andhra_pradesh_appsc_group_2_sub_1month"
            ).getOrThrow()
        )
    }

    @Test
    fun `configuration cannot be requested by another app`() {
        val result = GooglePlayBillingConfig.resolvePlanConfiguration(
            rawConfig = config,
            requestedAppId = "another-learning-academy-app",
            expectedAppId = appId,
            expectedPackageName = packageName,
            requestedPlanId = "1_month"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("not requested app"))
    }

    @Test
    fun `configuration rejects a package mismatch`() {
        val result = GooglePlayBillingConfig.resolvePlanConfiguration(
            rawConfig = config.replace(packageName, "com.example.other"),
            requestedAppId = appId,
            expectedAppId = appId,
            expectedPackageName = packageName,
            requestedPlanId = "1_month"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("does not match APK package"))
    }

    @Test
    fun `unverified product and base plan placeholders fail with field-specific errors`() {
        val placeholderConfig = config
            .replace("andhra_pradesh_appsc_group_2_sub_1month", "<VERIFY_FROM_PLAY_CONSOLE>")
            .replace("test-only-monthly", "<VERIFY_FROM_PLAY_CONSOLE>")
        val productResult = GooglePlayBillingConfig.resolvePlanConfiguration(
            rawConfig = placeholderConfig,
            requestedAppId = appId,
            expectedAppId = appId,
            expectedPackageName = packageName,
            requestedPlanId = "1_month"
        )
        val basePlanResult = GooglePlayBillingConfig.resolvePlanConfiguration(
            rawConfig = config.replace("test-only-monthly", "<VERIFY_FROM_PLAY_CONSOLE>"),
            requestedAppId = appId,
            expectedAppId = appId,
            expectedPackageName = packageName,
            requestedPlanId = "1_month"
        )

        assertTrue(productResult.isFailure)
        assertTrue(productResult.exceptionOrNull()?.message.orEmpty().contains("Product ID"))
        assertTrue(basePlanResult.isFailure)
        assertTrue(basePlanResult.exceptionOrNull()?.message.orEmpty().contains("Base Plan ID"))

        val missingBasePlanResult = GooglePlayBillingConfig.resolvePlanConfiguration(
            rawConfig = config.replace("test-only-monthly", ""),
            requestedAppId = appId,
            expectedAppId = appId,
            expectedPackageName = packageName,
            requestedPlanId = "1_month"
        )
        assertTrue(missingBasePlanResult.isFailure)
        assertTrue(missingBasePlanResult.exceptionOrNull()?.message.orEmpty().contains("Base Plan ID"))
    }

    @Test
    fun `unknown plans do not fall back to a synthetic custom product`() {
        val result = GooglePlayBillingConfig.resolvePlanConfiguration(
            rawConfig = config,
            requestedAppId = appId,
            expectedAppId = appId,
            expectedPackageName = packageName,
            requestedPlanId = "custom_plan"
        )

        assertFalse(result.isSuccess)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("not configured"))
    }

    @Test
    fun `published configuration requires matching app package and server verification`() {
        val plan = mapOf(
            "productId" to "test_product_monthly",
            "basePlanId" to "test_base_monthly",
            "offerId" to "test_offer",
            "productIdVerified" to true,
            "basePlanIdVerified" to true,
            "offerIdVerified" to true
        )
        val publishedPlans = mapOf(
            "1_month" to plan,
            "3_months" to plan,
            "6_months" to plan,
            "12_months" to plan
        )
        val document = mapOf(
            "configType" to "google_play_billing",
            "appId" to appId,
            "packageName" to packageName,
            "isPublished" to true,
            "publishedPlans" to publishedPlans
        )

        val valid = GooglePlayBillingConfig.resolvePublishedPlanConfiguration(
            document,
            appId,
            packageName,
            "1_month"
        )
        val crossApp = GooglePlayBillingConfig.resolvePublishedPlanConfiguration(
            document,
            "another-app",
            packageName,
            "1_month"
        )
        val unverified = GooglePlayBillingConfig.resolvePublishedPlanConfiguration(
            document + (
                "publishedPlans" to (publishedPlans +
                    ("1_month" to (plan - "basePlanIdVerified")))
            ),
            appId,
            packageName,
            "1_month"
        )

        assertTrue(valid.isSuccess)
        assertEquals("test_base_monthly", valid.getOrThrow().basePlanId)
        assertEquals("test_offer", valid.getOrThrow().offerId)
        assertTrue(crossApp.isFailure)
        assertTrue(unverified.isFailure)
        assertTrue(unverified.exceptionOrNull()?.message.orEmpty().contains("not server-verified"))
    }

    @Test
    fun `invalid published plan does not prevent other verified plans from resolving`() {
        val validPlan = mapOf(
            "productId" to "test_product_monthly",
            "basePlanId" to "test_base_monthly",
            "productIdVerified" to true,
            "basePlanIdVerified" to true,
            "enabled" to true
        )
        val result = GooglePlayBillingConfig.resolvePublishedPlanConfiguration(
            document = mapOf(
                "configType" to "google_play_billing",
                "appId" to appId,
                "packageName" to packageName,
                "isPublished" to true,
                "publishedPlans" to mapOf(
                    "1_month" to validPlan,
                    "3_months" to (validPlan - "basePlanIdVerified")
                )
            ),
            expectedAppId = appId,
            expectedPackageName = packageName,
            planId = "1_month"
        )

        assertTrue(result.isSuccess)
        assertEquals("test_product_monthly", result.getOrThrow().productId)
    }

    @Test
    fun `disabled published durations are not resolved for checkout`() {
        val verifiedPlan = mapOf(
            "productId" to "test_product_monthly",
            "basePlanId" to "test_base_monthly",
            "productIdVerified" to true,
            "basePlanIdVerified" to true,
            "enabled" to true
        )
        val document = mapOf(
            "configType" to "google_play_billing",
            "appId" to appId,
            "packageName" to packageName,
            "isPublished" to true,
            "publishedPlans" to mapOf(
                "1_month" to verifiedPlan,
                "3_months" to (verifiedPlan + ("enabled" to false))
            )
        )

        assertTrue(
            GooglePlayBillingConfig.resolvePublishedPlanConfiguration(
                document,
                appId,
                packageName,
                "1_month"
            ).isSuccess
        )
        assertFalse(
            GooglePlayBillingConfig.resolvePublishedPlanConfiguration(
                document,
                appId,
                packageName,
                "3_months"
            ).isSuccess
        )
    }

    @Test
    fun `verified embedded fallback resolves only Play-Console-verified enabled plans`() {
        val verifiedConfig = """
            {
              "appId": "$appId",
              "packageName": "$packageName",
              "plans": {
                "1_month": {
                  "productId": "appsc_g2_sub_1m",
                  "basePlanId": "monthly-plan",
                  "offerId": "",
                  "configurationStatus": "VERIFIED AGAINST PLAY CONSOLE",
                  "productIdVerified": true,
                  "basePlanIdVerified": true,
                  "offerIdVerified": false,
                  "enabled": true
                },
                "3_months": {
                  "productId": "appsc_g2_sub_3m",
                  "basePlanId": "quarterly-plan",
                  "offerId": "",
                  "configurationStatus": "NOT_CONFIGURED",
                  "productIdVerified": false,
                  "basePlanIdVerified": false,
                  "offerIdVerified": false,
                  "enabled": false
                }
              }
            }
        """.trimIndent()

        val result = GooglePlayBillingConfig.resolveVerifiedFallbackConfiguration(
            rawConfig = verifiedConfig,
            requestedAppId = appId,
            expectedAppId = appId,
            expectedPackageName = packageName
        )

        assertTrue(result.isSuccess)
        val plans = result.getOrThrow()
        assertEquals(setOf("1_month"), plans.keys)
        assertEquals("appsc_g2_sub_1m", plans["1_month"]?.productId)
        assertEquals("monthly-plan", plans["1_month"]?.basePlanId)
    }
}
