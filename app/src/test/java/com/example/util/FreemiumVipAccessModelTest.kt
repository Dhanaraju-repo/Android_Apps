package com.example.util

import com.example.data.SampleData
import com.example.model.ContentSubscriptionAccess
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.ui.components.CurrentAffairsPaywallHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Automated verification of the Freemium + VIP Subscription access model across multiple apps:
 * - First Subject of each app is completely free independently (excluding Current Affairs)
 * - Remaining Subjects require active per-app VIP entitlement
 * - Strict cross-app isolation (no leakage between apps)
 * - Current Affairs preview gating and exact VIP unlock button text
 * - VIP activation unlocks everything; confirmed expiry restores Free restrictions
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreemiumVipAccessModelTest {

    private val appA = "andhra-pradesh-appsc-group-2"
    private val appB = "andhra-pradesh-ap-dsc"

    @Before
    fun setup() {
        SampleData.subjectsState.removeAll { it.id.startsWith("test-freemium-") }
        SampleData.userProfileState.value = SampleData.userProfileState.value.copy(
            isLoggedIn = true,
            isProSubscribed = false,
            proPlanName = "",
            expiresAt = 0L,
            isSubscriptionCancelled = false,
            firebaseUid = "",
            targetAppId = ""
        )
        SampleData.currentActiveAppId.value = appA

        // Register Current Affairs + 2 subjects for App A and 2 subjects for App B
        SampleData.subjectsState.addAll(
            listOf(
                Subject(id = "test-freemium-ca", appId = appA, name = "Current Affairs", displayOrder = 0),
                Subject(
                    id = "test-freemium-a-s1",
                    appId = appA,
                    name = "AP History",
                    displayOrder = 1,
                    units = listOf(UnitModel(id = "u1", name = "Unit 1", topics = listOf(TopicModel(id = "t1", name = "Topic 1"))))
                ),
                Subject(
                    id = "test-freemium-a-s2",
                    appId = appA,
                    name = "Indian Polity",
                    displayOrder = 2,
                    units = listOf(UnitModel(id = "u2", name = "Unit 2", topics = listOf(TopicModel(id = "t2", name = "Topic 2"))))
                ),
                Subject(
                    id = "test-freemium-b-s1",
                    appId = appB,
                    name = "Child Development",
                    displayOrder = 1
                ),
                Subject(
                    id = "test-freemium-b-s2",
                    appId = appB,
                    name = "Mathematics Pedagogy",
                    displayOrder = 2
                )
            )
        )
    }

    @After
    fun tearDown() {
        SampleData.subjectsState.removeAll { it.id.startsWith("test-freemium-") }
    }

    @Test
    fun firstSubjectIsFreePerAppIndependentlyAndRemainingSubjectsLockedForFreeUsers() {
        // Current Affairs is excluded; each app resolves its own first syllabus Subject by displayOrder
        assertEquals("test-freemium-a-s1", SampleData.getFirstSubjectForApp(appA)?.id)
        assertEquals("test-freemium-b-s1", SampleData.getFirstSubjectForApp(appB)?.id)

        // App A free user: 1st subject unlocked, 2nd locked
        assertTrue(SampleData.isSubjectCompletelyFree("test-freemium-a-s1", appA))
        assertFalse(SampleData.isSubjectCompletelyFree("test-freemium-a-s2", appA))
        assertTrue(SampleData.canAccessSubjectContent("test-freemium-a-s1", appA))
        assertFalse(SampleData.canAccessSubjectContent("test-freemium-a-s2", appA))

        // App B free user: 1st subject unlocked, 2nd locked; App A's subject ID is NOT free in App B
        assertTrue(SampleData.isSubjectCompletelyFree("test-freemium-b-s1", appB))
        assertFalse(SampleData.isSubjectCompletelyFree("test-freemium-b-s2", appB))
        assertFalse(SampleData.isSubjectCompletelyFree("test-freemium-a-s1", appB))
        assertTrue(SampleData.canAccessSubjectContent("test-freemium-b-s1", appB))
        assertFalse(SampleData.canAccessSubjectContent("test-freemium-b-s2", appB))

        // Subject browsing remains open (no locks on Subject/Unit cards)
        assertTrue(SampleData.hasAccessToSubject("test-freemium-a-s2", appA))
        assertTrue(SampleData.hasAccessToSubject("test-freemium-b-s2", appB))

        // hasAccessToContent honors INHERIT_SUBJECT -> First Subject free, second locked
        assertTrue(SampleData.hasAccessToContent("test-freemium-a-s1", importBatchId = null, appId = appA))
        assertFalse(SampleData.hasAccessToContent("test-freemium-a-s2", importBatchId = null, appId = appA))
    }

    @Test
    fun vipUnlockAndExpiryRestoreFreeRestrictionsStrictly() {
        val now = System.currentTimeMillis()
        // Activate VIP for App A only (simulate matching entitlement check via evaluateSubscriptionEntitlement)
        val vipValidA = SampleData.evaluateSubscriptionEntitlement(
            isProSubscribed = true,
            isSubscriptionCancelled = false,
            expiresAt = now + 30L * 24 * 3600 * 1000L,
            profileTargetAppId = appA,
            requestedAppId = appA,
            identityMatches = true,
            nowMillis = now
        )
        assertTrue("Active VIP must unlock App A", vipValidA)

        // VIP on App A must NOT unlock App B
        val vipValidB = SampleData.evaluateSubscriptionEntitlement(
            isProSubscribed = true,
            isSubscriptionCancelled = false,
            expiresAt = now + 30L * 24 * 3600 * 1000L,
            profileTargetAppId = appA,
            requestedAppId = appB,
            identityMatches = true,
            nowMillis = now
        )
        assertFalse("VIP on App A must not leak into App B", vipValidB)

        // Expired VIP must restore Free restrictions
        val expiredVip = SampleData.evaluateSubscriptionEntitlement(
            isProSubscribed = true,
            isSubscriptionCancelled = false,
            expiresAt = now - 5_000L,
            profileTargetAppId = appA,
            requestedAppId = appA,
            identityMatches = true,
            nowMillis = now
        )
        assertFalse("Expired VIP must restore Free restrictions", expiredVip)

        // Cancelled VIP must also restore Free restrictions
        val cancelledVip = SampleData.evaluateSubscriptionEntitlement(
            isProSubscribed = true,
            isSubscriptionCancelled = true,
            expiresAt = now + 30L * 24 * 3600 * 1000L,
            profileTargetAppId = appA,
            requestedAppId = appA,
            identityMatches = true,
            nowMillis = now
        )
        assertFalse("Cancelled VIP must restore Free restrictions", cancelledVip)
    }

    @Test
    fun currentAffairsPreviewGatesLongArticlesForFreeUsersAndUnlocksForVip() {
        val longArticle = """
            The Reserve Bank of India announced a comprehensive monetary policy framework update aimed at strengthening inflation targeting and improving liquidity transmission across scheduled commercial banks and regional rural institutions.

            In its bi-monthly review, the Monetary Policy Committee emphasized resilient domestic GDP growth supported by strong agricultural output, sustained infrastructure spending, and steady services exports. Analysts noted that calibrated liquidity operations will help maintain financial stability while supporting credit flow to MSMEs and priority sectors.

            Exam relevance includes understanding repo rate transmission, CPI headline versus core inflation components, and statutory liquidity ratios applicable to Indian banking institutions ahead of upcoming state and central public service examinations.
        """.trimIndent()

        assertEquals("Unlock Full Article – Go VIP", CurrentAffairsPaywallHelper.UNLOCK_CTA_TEXT)
        assertTrue("Free users must see preview gate on long articles", CurrentAffairsPaywallHelper.shouldGateArticle(isVip = false, fullContent = longArticle))
        assertFalse("VIP users must read full article without gate", CurrentAffairsPaywallHelper.shouldGateArticle(isVip = true, fullContent = longArticle))

        val preview = CurrentAffairsPaywallHelper.buildPreviewContent(longArticle)
        assertTrue("Preview must be non-empty", preview.length >= 120)
        assertTrue("Preview must be strictly shorter than full article", preview.length < longArticle.length)
        assertTrue("Preview must start with article opening", longArticle.startsWith(preview.removeSuffix("…")))

        // Short articles stay readable so previews aren't awkwardly cut
        val shortNote = "RBI kept the repo rate unchanged at the latest review meeting."
        assertFalse(CurrentAffairsPaywallHelper.shouldGateArticle(isVip = false, fullContent = shortNote))
        assertEquals(shortNote, CurrentAffairsPaywallHelper.buildPreviewContent(shortNote))
    }
}
