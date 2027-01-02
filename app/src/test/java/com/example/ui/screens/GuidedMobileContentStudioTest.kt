package com.example.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidedMobileContentStudioTest {

    private val allApps = listOf("app-1", "app-2", "app-3")

    @Test
    fun `syllabus theory mode strictly forbids All Apps and multi-app publishing`() {
        assertEquals(
            listOf(GuidedPublishScope.SINGLE_APP),
            GuidedContentStudioPolicy.allowedScopesFor(GuidedStudioMode.SYLLABUS_THEORY)
        )
        assertEquals(
            listOf("app-1"),
            GuidedContentStudioPolicy.resolveTargetAppIds(
                mode = GuidedStudioMode.SYLLABUS_THEORY,
                requestedScope = GuidedPublishScope.ALL_APPS,
                primaryAppId = "app-1",
                selectedAppIds = listOf("app-1", "app-2", "app-3"),
                allRegisteredAppIds = allApps
            )
        )
        assertEquals(
            listOf("app-1"),
            GuidedContentStudioPolicy.resolveTargetAppIds(
                mode = GuidedStudioMode.SYLLABUS_THEORY,
                requestedScope = GuidedPublishScope.SELECTIVE_APPS,
                primaryAppId = "app-1",
                selectedAppIds = listOf("app-2", "app-3"),
                allRegisteredAppIds = allApps
            )
        )
    }

    @Test
    fun `current affairs mode supports Single App, Selective Apps, and All Apps`() {
        assertEquals(
            listOf(GuidedPublishScope.SINGLE_APP, GuidedPublishScope.SELECTIVE_APPS, GuidedPublishScope.ALL_APPS),
            GuidedContentStudioPolicy.allowedScopesFor(GuidedStudioMode.CURRENT_AFFAIRS)
        )
        assertEquals(
            listOf("app-1"),
            GuidedContentStudioPolicy.resolveTargetAppIds(
                mode = GuidedStudioMode.CURRENT_AFFAIRS,
                requestedScope = GuidedPublishScope.SINGLE_APP,
                primaryAppId = "app-1",
                selectedAppIds = listOf("app-2"),
                allRegisteredAppIds = allApps
            )
        )
        assertEquals(
            listOf("app-2", "app-3"),
            GuidedContentStudioPolicy.resolveTargetAppIds(
                mode = GuidedStudioMode.CURRENT_AFFAIRS,
                requestedScope = GuidedPublishScope.SELECTIVE_APPS,
                primaryAppId = "app-1",
                selectedAppIds = listOf("app-2", "app-3", "app-2"),
                allRegisteredAppIds = allApps
            )
        )
        assertEquals(
            allApps,
            GuidedContentStudioPolicy.resolveTargetAppIds(
                mode = GuidedStudioMode.CURRENT_AFFAIRS,
                requestedScope = GuidedPublishScope.ALL_APPS,
                primaryAppId = "app-1",
                selectedAppIds = emptyList(),
                allRegisteredAppIds = allApps
            )
        )
    }

    @Test
    fun `failed or incomplete secondary translation blocks silent publishing`() {
        assertTrue(GuidedContentStudioPolicy.isTranslationBlockedForPublish("FAILED", true))
        assertTrue(GuidedContentStudioPolicy.isTranslationBlockedForPublish("INCOMPLETE", true))
        assertFalse(GuidedContentStudioPolicy.isTranslationBlockedForPublish("APPROVED", true))
        assertFalse(GuidedContentStudioPolicy.isTranslationBlockedForPublish("FAILED", false))
    }

    @Test
    fun `guided step validation enforces required inputs cleanly`() {
        assertFalse(GuidedContentStudioPolicy.canAdvanceFromStep(GuidedStudioStep.SELECT_APP, "", GuidedStudioMode.SYLLABUS_THEORY, "", "", "", ""))
        assertFalse(GuidedContentStudioPolicy.canAdvanceFromStep(GuidedStudioStep.SELECT_LOCATION, "app-1", GuidedStudioMode.SYLLABUS_THEORY, "", "", "", ""))
        assertTrue(GuidedContentStudioPolicy.canAdvanceFromStep(GuidedStudioStep.SELECT_LOCATION, "app-1", GuidedStudioMode.CURRENT_AFFAIRS, "", "", "", ""))
        assertTrue(GuidedContentStudioPolicy.canAdvanceFromStep(GuidedStudioStep.FETCH_URL, "app-1", GuidedStudioMode.SYLLABUS_THEORY, "s1", "https://example.edu/note", "", ""))
        assertFalse(GuidedContentStudioPolicy.canAdvanceFromStep(GuidedStudioStep.FETCH_URL, "app-1", GuidedStudioMode.SYLLABUS_THEORY, "s1", "not-a-url", "", ""))
    }
}
