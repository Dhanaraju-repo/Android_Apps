package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrivacyPolicyUrlsTest {
    @Test
    fun createsTheCanonicalAppSpecificPolicyUrl() {
        assertEquals(
            "https://privacy.learning-academy.in/privacy/andhra-pradesh-ap-dsc",
            PrivacyPolicyUrls.forApp("andhra-pradesh-ap-dsc")
        )
    }

    @Test
    fun rejectsMalformedAppIdsInsteadOfBuildingUnsafeUrls() {
        listOf("", "../private", "App Name", "app_id", "app/other").forEach { appId ->
            assertNull(PrivacyPolicyUrls.forApp(appId))
        }
    }
}
