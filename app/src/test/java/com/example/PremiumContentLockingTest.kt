package com.example

import com.example.data.SampleData
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumContentLockingTest {

    private val now = 1_750_000_000_000L
    private val future = now + 86_400_000L
    private val past = now - 60_000L

    @Test
    fun entitlement_grantsAccessOnlyForActiveMatchingAppAndIdentity() {
        assertTrue(
            SampleData.evaluateSubscriptionEntitlement(
                isProSubscribed = true,
                isSubscriptionCancelled = false,
                expiresAt = future,
                profileTargetAppId = "APPSC_GROUP_2",
                requestedAppId = "APPSC_GROUP_2",
                identityMatches = true,
                nowMillis = now
            )
        )
    }

    @Test
    fun entitlement_deniesCrossAppAccess() {
        assertFalse(
            SampleData.evaluateSubscriptionEntitlement(
                isProSubscribed = true,
                isSubscriptionCancelled = false,
                expiresAt = future,
                profileTargetAppId = "APPSC_GROUP_2",
                requestedAppId = "TSPSC_GROUP_2",
                identityMatches = true,
                nowMillis = now
            )
        )
    }

    @Test
    fun entitlement_deniesCancelledOrExpiredOrMissingIdentity() {
        assertFalse(
            SampleData.evaluateSubscriptionEntitlement(
                isProSubscribed = true,
                isSubscriptionCancelled = true,
                expiresAt = future,
                profileTargetAppId = "APPSC_GROUP_2",
                requestedAppId = "APPSC_GROUP_2",
                identityMatches = true,
                nowMillis = now
            )
        )
        assertFalse(
            SampleData.evaluateSubscriptionEntitlement(
                isProSubscribed = true,
                isSubscriptionCancelled = false,
                expiresAt = past,
                profileTargetAppId = "APPSC_GROUP_2",
                requestedAppId = "APPSC_GROUP_2",
                identityMatches = true,
                nowMillis = now
            )
        )
        assertFalse(
            SampleData.evaluateSubscriptionEntitlement(
                isProSubscribed = true,
                isSubscriptionCancelled = false,
                expiresAt = future,
                profileTargetAppId = "APPSC_GROUP_2",
                requestedAppId = "APPSC_GROUP_2",
                identityMatches = false,
                nowMillis = now
            )
        )
        assertFalse(
            SampleData.evaluateSubscriptionEntitlement(
                isProSubscribed = false,
                isSubscriptionCancelled = false,
                expiresAt = future,
                profileTargetAppId = "APPSC_GROUP_2",
                requestedAppId = "APPSC_GROUP_2",
                identityMatches = true,
                nowMillis = now
            )
        )
    }

    @Test
    fun topicProtectedContent_locksOnlyWhenPdfOrUrlPresent() {
        assertFalse(
            SampleData.evaluateTopicHasProtectedContent(
                hasTopicPdfs = false,
                hasTopicUrls = false,
                theoryUrl = ""
            )
        )
        assertFalse(
            SampleData.evaluateTopicHasProtectedContent(
                hasTopicPdfs = false,
                hasTopicUrls = false,
                theoryUrl = "   "
            )
        )
        assertTrue(
            SampleData.evaluateTopicHasProtectedContent(
                hasTopicPdfs = true,
                hasTopicUrls = false,
                theoryUrl = ""
            )
        )
        assertTrue(
            SampleData.evaluateTopicHasProtectedContent(
                hasTopicPdfs = false,
                hasTopicUrls = true,
                theoryUrl = ""
            )
        )
        assertTrue(
            SampleData.evaluateTopicHasProtectedContent(
                hasTopicPdfs = false,
                hasTopicUrls = false,
                theoryUrl = "https://example.com/notes"
            )
        )
    }

    @Test
    fun subjects_remainBrowsableWithoutSubscription() {
        assertTrue(SampleData.hasAccessToSubject("subj-polity", "APPSC_GROUP_2"))
        assertTrue(SampleData.hasAccessToSubject("subj-history", "TSPSC_GROUP_2"))
    }
}
