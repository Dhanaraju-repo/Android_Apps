package com.example.ui.components

import com.example.model.AppWallpaperModel
import com.example.model.PosterBottomHeadlineModel
import com.example.model.PromotionalPosterModel
import com.example.ui.theme.resolveActiveWallpaperForScreen
import com.example.util.FirebaseSyncManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterDimensionsAndWallpaperSyncTest {

    @Test
    fun `HomePosterDesignTokens uses wide balanced rectangular proportions shorter than SubjectCard`() {
        assertEquals(2.4f, HomePosterDesignTokens.WIDE_ASPECT_RATIO, 0.001f)
        assertEquals(90, HomePosterDesignTokens.IMAGE_HEIGHT_DP)
        assertEquals(32, HomePosterDesignTokens.FOOTER_HEIGHT_DP)
        assertEquals(122, HomePosterDesignTokens.TOTAL_HEIGHT_DP)
        assertTrue(HomePosterDesignTokens.TOTAL_HEIGHT_DP < SubjectCardDesignTokens.TOTAL_HEIGHT_DP)
    }

    @Test
    fun `none redirect cannot be overridden by stale destination or headline routes`() {
        val noRedirectPoster = PromotionalPosterModel(
            id = "poster_no_redirect",
            title = "Display only",
            imageUrl = "https://cdn.example.com/poster.jpg",
            promotionalText = "",
            destinationPage = "subscription",
            redirectEnabled = false,
            showBottomHeadlines = true,
            bottomHeadlines = listOf(
                PosterBottomHeadlineModel(text = "Plans", destination = "subscription")
            )
        )

        assertFalse(noRedirectPoster.hasRedirect)
        assertEquals(emptyList<HomePosterRedirectionOption>(), buildPosterRedirectionOptions(noRedirectPoster))

        val savedNone = noRedirectPoster.copy(destinationPage = "None / No Redirect", redirectEnabled = false)
        val firestorePayload = FirebaseSyncManager.posterToMap(savedNone)
        assertEquals("None / No Redirect", firestorePayload["destinationPage"])
        assertEquals(false, firestorePayload["redirectEnabled"])
        assertFalse(savedNone.hasRedirect)
    }

    @Test
    fun `AppWallpaperModel firestore round-trip preserves metadata and targeting`() {
        val original = AppWallpaperModel(
            id = "wp_home_01",
            url = "https://app-cdn.learning-academy.in/apps/andhra-pradesh-appsc-group-2/media_assets/wp_1.jpg",
            screenName = "Home Screen",
            isEnabled = true,
            order = 0,
            mappedAppIds = listOf("andhra-pradesh-appsc-group-2"),
            updatedAt = 1_800_000_000_000L
        )
        val map = original.toFirestoreMap()
        val parsed = AppWallpaperModel.fromFirestoreMap("wp_home_01", map)
        assertNotNull(parsed)
        assertEquals(original.url, parsed?.url)
        assertEquals("Home Screen", parsed?.screenName)
        assertEquals(true, parsed?.isEnabled)
        assertEquals(0, parsed?.order)
        assertEquals(listOf("andhra-pradesh-appsc-group-2"), parsed?.mappedAppIds)
        assertEquals(1_800_000_000_000L, parsed?.updatedAt)
    }

    @Test
    fun `resolveActiveWallpaperForScreen honors screen priority, app isolation, and enabled state`() {
        val appA = "andhra-pradesh-appsc-group-2"
        val appB = "telangana-tspsc-group-2"
        val globalDefault = AppWallpaperModel(
            id = "wp_global",
            url = "https://app-cdn.learning-academy.in/global.jpg",
            screenName = "Global Default",
            isEnabled = true,
            order = 1,
            mappedAppIds = emptyList(),
            updatedAt = 100L
        )
        val appAHome = AppWallpaperModel(
            id = "wp_appa_home",
            url = "https://app-cdn.learning-academy.in/appa_home.jpg",
            screenName = "Home Screen",
            isEnabled = true,
            order = 0,
            mappedAppIds = listOf(appA),
            updatedAt = 200L
        )
        val appADisabled = AppWallpaperModel(
            id = "wp_appa_disabled",
            url = "https://app-cdn.learning-academy.in/appa_disabled.jpg",
            screenName = "Mock Test Series",
            isEnabled = false,
            order = 0,
            mappedAppIds = listOf(appA),
            updatedAt = 300L
        )
        val list = listOf(globalDefault, appAHome, appADisabled)

        // App A Home Screen gets its specific wallpaper
        assertEquals("wp_appa_home", resolveActiveWallpaperForScreen(list, appA, "Home Screen")?.id)
        // App B Home Screen must NEVER receive App A's wallpaper (falls back to global default)
        assertEquals("wp_global", resolveActiveWallpaperForScreen(list, appB, "Home Screen")?.id)
        // Disabled specific wallpaper falls back to global default
        assertEquals("wp_global", resolveActiveWallpaperForScreen(list, appA, "Mock Test Series")?.id)
        // Blank list returns null
        assertNull(resolveActiveWallpaperForScreen(emptyList(), appA, "Home Screen"))
    }
}
