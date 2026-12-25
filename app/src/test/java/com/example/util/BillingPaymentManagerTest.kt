package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Test

class BillingPaymentManagerTest {
    @Test
    fun `play product IDs are app scoped and reversible`() {
        val appId = "andhra-pradesh-appsc-group-2-en"
        val expected = mapOf(
            "1_month" to "andhra_pradesh_appsc_group_2_en_sub_1month",
            "3_months" to "andhra_pradesh_appsc_group_2_en_sub_3months",
            "6_months" to "andhra_pradesh_appsc_group_2_en_sub_6months",
            "12_months" to "andhra_pradesh_appsc_group_2_en_sub_12months",
            "1_day_pass" to "andhra_pradesh_appsc_group_2_en_pass_1day"
        )
        expected.forEach { (planId, productId) ->
            assertEquals(productId, BillingPaymentManager.getPlayStoreProductId(planId, appId))
            assertEquals(
                planId,
                BillingPaymentManager.getPlanIdForPlayStoreProductId(productId, appId)
            )
        }
    }
}
