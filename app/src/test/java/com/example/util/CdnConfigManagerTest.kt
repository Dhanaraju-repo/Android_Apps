package com.example.util

import com.example.model.CdnStorageConfig
import com.example.model.CdnUrlValidationResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CdnConfigManagerTest {

    @Before
    fun setUp() {
        CdnConfigManager.resetForTesting()
    }

    @After
    fun tearDown() {
        CdnConfigManager.resetForTesting()
    }

    @Test
    fun `default fallback uses active Cloudflare custom CDN URL`() {
        assertEquals(
            "https://app-cdn.learning-academy.in",
            CdnConfigManager.getActiveCdnBaseUrl()
        )
        assertEquals(
            "https://app-cdn.learning-academy.in/apps/app-id/images/poster.png",
            CdnConfigManager.buildAssetUrl("apps/app-id/images/poster.png")
        )
        // Legacy r2.dev URLs automatically rewrite to active custom CDN while keeping fallback candidate
        val legacyUrl = "https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev/apps/app-id/card_artwork/subject.jpg"
        assertEquals(
            "https://app-cdn.learning-academy.in/apps/app-id/card_artwork/subject.jpg",
            CdnConfigManager.resolveImageUrl(legacyUrl)
        )
        val candidates = CdnConfigManager.buildFallbackCandidateUrls(legacyUrl)
        assertEquals(
            "https://app-cdn.learning-academy.in/apps/app-id/card_artwork/subject.jpg",
            candidates.first()
        )
        assertTrue(candidates.contains(legacyUrl))
    }

    @Test
    fun `validates HTTPS URLs only and trims trailing slashes automatically`() {
        val r2Valid = CdnConfigManager.validateAndNormalizeCdnBaseUrl(
            "  https://app-cdn.learning-academy.in///  "
        )
        assertTrue(r2Valid is CdnUrlValidationResult.Valid)
        assertEquals(
            "https://app-cdn.learning-academy.in",
            (r2Valid as CdnUrlValidationResult.Valid).normalizedUrl
        )

        val customValid = CdnConfigManager.validateAndNormalizeCdnBaseUrl("HTTPS://CDN.MyExamApp.in/assets/")
        assertTrue(customValid is CdnUrlValidationResult.Valid)
        assertEquals(
            "https://cdn.myexamapp.in/assets",
            (customValid as CdnUrlValidationResult.Valid).normalizedUrl
        )

        val invalidInputs = listOf(
            "",
            "   ",
            "http://cdn.example.com",
            "ftp://cdn.example.com",
            "javascript:alert(1)",
            "https://localhost",
            "https://127.0.0.1",
            "https://192.168.1.10",
            "https://10.0.0.1",
            "https://169.254.169.254",
            "https://user:pass@cdn.example.com",
            "https://cdn.example.com?token=abc",
            "https://cdn.example.com#section",
            "https://cdn.example.com/../secret",
            "https://cdn.example.com/with space"
        )
        invalidInputs.forEach { bad ->
            val result = CdnConfigManager.validateAndNormalizeCdnBaseUrl(bad)
            assertTrue("Expected invalid URL for '$bad'", result is CdnUrlValidationResult.Invalid)
        }
    }

    @Test
    fun `resolveImageUrl rewrites stored R2 URLs and relative paths to active CDN while preserving object paths`() {
        CdnConfigManager.resetForTesting(
            CdnStorageConfig(
                cdnBaseUrl = "https://cdn.myexamapp.in",
                configVersion = 2L,
                enabled = true,
                isFromRemote = true
            )
        )

        val oldR2Url = "https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev/apps/app-id/images/poster.png"
        val resolvedFromOld = CdnConfigManager.resolveImageUrl(oldR2Url)
        assertEquals("https://cdn.myexamapp.in/apps/app-id/images/poster.png", resolvedFromOld)

        // New CDN URL is distinct from old CDN URL so Coil cache recognizes it as a distinct image source
        assertTrue(resolvedFromOld != oldR2Url)

        // Relative asset path resolution (including card_artwork)
        val relativeResolved = CdnConfigManager.resolveImageUrl("apps/app-id/media_assets/banner_01.jpg")
        assertEquals("https://cdn.myexamapp.in/apps/app-id/media_assets/banner_01.jpg", relativeResolved)

        val cardArtworkResolved = CdnConfigManager.resolveImageUrl("apps/app-id/card_artwork/unit_01.jpg")
        assertEquals("https://cdn.myexamapp.in/apps/app-id/card_artwork/unit_01.jpg", cardArtworkResolved)

        // CloudflareR2Client delegates to CdnConfigManager
        assertEquals(
            "https://cdn.myexamapp.in/apps/app-id/media_assets/card.jpg",
            CloudflareR2Client.buildPublicAssetUrl("/apps/app-id/media_assets/card.jpg")
        )
        assertTrue(CloudflareR2Client.isCloudflarePublicAssetUrl(oldR2Url))
        assertTrue(CloudflareR2Client.isCloudflarePublicAssetUrl(resolvedFromOld))
    }

    @Test
    fun `disabled remote override safely falls back to default R2 URL`() {
        CdnConfigManager.resetForTesting(
            CdnStorageConfig(
                cdnBaseUrl = "https://cdn.myexamapp.in",
                configVersion = 3L,
                enabled = false,
                isFromRemote = true
            )
        )

        assertEquals(
            CdnStorageConfig.DEFAULT_CDN_BASE_URL,
            CdnConfigManager.getActiveCdnBaseUrl()
        )
        assertEquals(
            "${CdnStorageConfig.DEFAULT_CDN_BASE_URL}/apps/app-id/media_assets/poster.jpg",
            CdnConfigManager.resolveImageUrl("https://cdn.myexamapp.in/apps/app-id/media_assets/poster.jpg")
        )
    }

    @Test
    fun `private Worker URLs, external CDNs, and local URIs are never rewritten`() {
        CdnConfigManager.resetForTesting(
            CdnStorageConfig(
                cdnBaseUrl = "https://cdn.myexamapp.in",
                configVersion = 4L,
                enabled = true,
                isFromRemote = true
            )
        )

        val privatePdfUrl = "${CloudflareR2Client.WORKER_BASE_URL}/documents/apps/app-id/pdfs/notes.pdf"
        val mcqContentUrl = "${CloudflareR2Client.WORKER_BASE_URL}/content/json_packages/app-id/set1.json"
        val unsplashUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=1200"
        val googleAvatarUrl = "https://lh3.googleusercontent.com/a/ACg8ocSampleAvatar=s96-c"
        val localFileUrl = "file:///data/user/0/com.example/cache/img.jpg"
        val drawableName = "cropped_poster_only"

        assertEquals(privatePdfUrl, CdnConfigManager.resolveImageUrl(privatePdfUrl))
        assertEquals(mcqContentUrl, CdnConfigManager.resolveImageUrl(mcqContentUrl))
        assertEquals(unsplashUrl, CdnConfigManager.resolveImageUrl(unsplashUrl))
        assertEquals(googleAvatarUrl, CdnConfigManager.resolveImageUrl(googleAvatarUrl))
        assertEquals(localFileUrl, CdnConfigManager.resolveImageUrl(localFileUrl))
        assertEquals(drawableName, CdnConfigManager.resolveImageUrl(drawableName))

        assertFalse(CdnConfigManager.isManagedCdnUrl(privatePdfUrl))
        assertFalse(CdnConfigManager.isManagedCdnUrl(mcqContentUrl))
        assertFalse(CdnConfigManager.isManagedCdnUrl(unsplashUrl))
    }
}
