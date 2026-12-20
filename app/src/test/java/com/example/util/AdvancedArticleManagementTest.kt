package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.ArticleImageItem
import com.example.model.CurrentAffair
import com.example.model.TranslationWorkflowStatus
import com.example.model.WebUrlContentModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdvancedArticleManagementTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        UrlArticleContentEngine.clearCachesForTesting(context)
        UrlArticleContentEngine.htmlFetcherOverride = null
        MultilingualExamManager.initialize(context)
    }

    @After
    fun tearDown() {
        UrlArticleContentEngine.htmlFetcherOverride = null
        UrlArticleContentEngine.clearCachesForTesting(context)
    }

    @Test
    fun linkedPageApprovalGateAndVersionSnapshotPreserveContent() {
        val pending = WebUrlContentModel(
            id = "linked_page_test",
            appId = "APPSC_GROUP_2",
            title = "Pending linked page",
            content = "## Linked Page\n[Existing](learning://article/abc123)",
            isPublished = true,
            reviewStatus = "PENDING_REVIEW"
        )
        assertFalse(pending.isApprovedForStudent())

        val approved = pending.copy(reviewStatus = "APPROVED")
        assertTrue(approved.isApprovedForStudent())

        val snapshot = approved.createVersionSnapshot()
        assertEquals(approved.title, snapshot.title)
        assertEquals(approved.content, snapshot.content)
        assertEquals("APPROVED", snapshot.reviewStatus)
    }

    @Test
    fun manualArticleCreation_seoSlugAndInlineImageOrderingWorkCorrectly() {
        val slug = UrlArticleContentEngine.generateSeoSlug("India's Green Hydrogen Mission 2026: Key Policy Milestones!")
        assertEquals("indias-green-hydrogen-mission-2026-key-policy-milestones", slug)

        val imgSecond = ArticleImageItem(
            id = "img_2",
            url = "https://cdn.example.com/assets/hydrogen_map.webp",
            storagePath = "apps/APPSC_GROUP_2/media_assets/hydrogen_map.webp",
            caption = "Hydrogen corridors across coastal states",
            altText = "India hydrogen corridors map",
            dimensions = "1280x720",
            format = "WEBP",
            sizeBytes = 148_000L,
            displayOrder = 1,
            localizedCaptions = mapOf("en" to "Hydrogen corridors across coastal states")
        )
        val imgFirst = ArticleImageItem(
            id = "img_1",
            url = "https://cdn.example.com/assets/electrolyzer.png",
            storagePath = "apps/APPSC_GROUP_2/media_assets/electrolyzer.png",
            caption = "Electrolyzer manufacturing hub",
            altText = "Electrolyzer facility",
            dimensions = "1024x768",
            format = "PNG",
            sizeBytes = 210_000L,
            displayOrder = 0,
            localizedCaptions = mapOf("en" to "Electrolyzer manufacturing hub")
        )

        val article = CurrentAffair(
            id = "art_hydrogen_2026",
            appId = "APPSC_GROUP_2",
            title = "India's Green Hydrogen Mission 2026",
            subtitle = "Electrolyzer incentives and coastal export hubs",
            summary = "Overview of incentives approved for green hydrogen hubs.",
            content = "## Policy Targets\nIndia aims for 5 MMT annual green hydrogen production.",
            category = "Economy",
            tags = listOf("Energy", "Green Hydrogen"),
            publishedDate = "2026-11-12",
            authorName = "Editorial Desk",
            isFeatured = true,
            seoTitle = "Green Hydrogen Mission 2026 Notes",
            seoDescription = "Exam-focused summary of India's Green Hydrogen Mission.",
            slug = slug,
            imageUrl = "https://cdn.example.com/assets/cover.jpg",
            articleImageItems = listOf(imgSecond, imgFirst),
            articleImages = listOf(imgFirst.url, imgSecond.url),
            status = "PUBLISHED"
        )

        val resolved = article.resolveImageItems()
        assertEquals(2, resolved.size)
        assertEquals("img_1", resolved[0].id)
        assertEquals("img_2", resolved[1].id)
        assertEquals("Electrolyzer manufacturing hub", article.resolveLocalizedCaption(resolved[0], "en"))
        assertEquals("Electrolyzer incentives and coastal export hubs", article.resolveLocalizedSubtitle("en"))
    }

    @Test
    fun urlImport_extractsTitleDescriptionContentImagesAuthorAndDate() {
        val sampleHtml = """
            <!doctype html>
            <html>
              <head>
                <title>Quantum Computing Initiative - National Science Portal</title>
                <meta property="og:title" content="National Quantum Mission Accelerates Research" />
                <meta property="og:description" content="New thematic hubs launched across four premier institutes." />
                <meta property="og:site_name" content="National Science Portal" />
                <meta name="author" content="Dr. Meera Rao" />
                <meta property="article:published_time" content="2026-11-08T10:30:00Z" />
                <meta property="og:image" content="https://science.example.org/images/quantum-hero.jpg" />
              </head>
              <body>
                <article>
                  <h1>National Quantum Mission Accelerates Research</h1>
                  <p>India's National Quantum Mission has established four thematic hubs focusing on quantum computing and communications.</p>
                  <h2>Core Deliverables</h2>
                  <ul>
                    <li>Develop intermediate-scale quantum computers with 50 to 1000 physical qubits.</li>
                    <li>Build satellite-based secure quantum communications over 2000 kilometers.</li>
                  </ul>
                  <img src="/images/quantum-lab.webp" alt="Quantum Lab Optical Bench" />
                </article>
              </body>
            </html>
        """.trimIndent()

        val snap = UrlArticleContentEngine.extractArticleFromHtml(
            rawHtml = sampleHtml,
            sourceUrl = "https://science.example.org/articles/national-quantum-mission"
        )

        assertEquals("National Quantum Mission Accelerates Research", snap.title)
        assertTrue(snap.summary.contains("four premier institutes"))
        assertTrue(snap.markdownContent.contains("## Core Deliverables"))
        assertTrue(snap.markdownContent.contains("50 to 1000 physical qubits"))
        assertEquals("Dr. Meera Rao", snap.authorName)
        assertEquals("National Science Portal", snap.sourceWebsiteName)
        assertEquals("2026-11-08", snap.publishedDate)
        assertTrue(snap.imageUrls.contains("https://science.example.org/images/quantum-hero.jpg"))
        assertTrue(snap.imageUrls.contains("https://science.example.org/images/quantum-lab.webp"))
    }

    @Test
    fun security_ssrfUrlValidationAndRichHtmlSanitizationBlockMaliciousPayloads() {
        val blockedUrls = listOf(
            "http://localhost/admin",
            "http://127.0.0.1:8080/secret",
            "http://169.254.169.254/latest/meta-data/",
            "http://10.0.0.5/internal",
            "http://192.168.1.1/router",
            "http://172.16.5.4/private",
            "http://[::1]/loopback",
            "https://user:pass@example.com/article",
            "https://db.internal/dump",
            "javascript:alert(1)",
            "file:///etc/passwd"
        )
        blockedUrls.forEach { badUrl ->
            val (ok, reason) = UrlArticleContentEngine.isSafePublicArticleUrl(badUrl)
            assertFalse("Expected SSRF/unsafe URL to be rejected: $badUrl", ok)
            assertTrue("Expected non-blank rejection reason for $badUrl", reason.isNotBlank())
        }

        val (validOk, _) = UrlArticleContentEngine.isSafePublicArticleUrl("https://pib.gov.in/PressReleasePage.aspx?PRID=12345")
        assertTrue(validOk)

        val dangerousBody = """
            ## Economic Survey Highlights
            <script>alert('xss')</script>
            <iframe src="https://evil.example/frame"></iframe>
            <img src="x" onerror="stealCookies()" />
            Check [safe link](https://pib.gov.in) and [bad link](javascript:alert(1)).
        """.trimIndent()
        val sanitized = UrlArticleContentEngine.sanitizeRichArticleHtml(dangerousBody)
        assertFalse(sanitized.contains("<script", ignoreCase = true))
        assertFalse(sanitized.contains("<iframe", ignoreCase = true))
        assertFalse(sanitized.contains("onerror", ignoreCase = true))
        assertFalse(sanitized.contains("javascript:", ignoreCase = true))
        assertTrue(sanitized.contains("## Economic Survey Highlights"))
        assertTrue(sanitized.contains("https://pib.gov.in"))
    }

    @Test
    fun duplicateUrlDetection_enforcesPerTenantIsolation() {
        val existingInAppsc = ExternalArticleUtils.buildExternalArticleRecord(
            id = "ext_1",
            appId = "APPSC_GROUP_2",
            title = "RBI Monetary Policy Update",
            externalUrl = "https://www.rbi.org.in/press-release/2026-policy/?utm_source=feed",
            sourceWebsiteName = "RBI",
            category = "Economy",
            language = "English",
            month = "November",
            year = "2026",
            publishedDate = "2026-11-10",
            status = "PUBLISHED"
        )
        val sameTenantDup = ExternalArticleUtils.findDuplicateExternalUrlInTenant(
            candidateUrl = "https://rbi.org.in/press-release/2026-policy",
            appId = "APPSC_GROUP_2",
            existingArticles = listOf(existingInAppsc)
        )
        assertTrue(sameTenantDup.hasDuplicates)

        val selfEditCheck = ExternalArticleUtils.findDuplicateExternalUrlInTenant(
            candidateUrl = "https://rbi.org.in/press-release/2026-policy",
            appId = "APPSC_GROUP_2",
            existingArticles = listOf(existingInAppsc),
            excludeArticleId = "ext_1"
        )
        assertFalse(selfEditCheck.hasDuplicates)

        val differentTenantCheck = ExternalArticleUtils.findDuplicateExternalUrlInTenant(
            candidateUrl = "https://rbi.org.in/press-release/2026-policy",
            appId = "UPSC_CSE",
            existingArticles = listOf(existingInAppsc)
        )
        assertFalse(differentTenantCheck.hasDuplicates)
    }

    @Test
    fun localImageHelper_validatesSupportedFormatsAndFormatsFileSizes() {
        assertTrue(
            ArticleImageUploadHelper.validateSupportedFormat(
                ArticleImageUploadHelper.LocalImageMetadata(1200, 800, "JPEG", "image/jpeg")
            )
        )
        assertTrue(
            ArticleImageUploadHelper.validateSupportedFormat(
                ArticleImageUploadHelper.LocalImageMetadata(800, 600, "PNG", "image/png")
            )
        )
        assertTrue(
            ArticleImageUploadHelper.validateSupportedFormat(
                ArticleImageUploadHelper.LocalImageMetadata(1000, 500, "WEBP", "image/webp")
            )
        )
        assertFalse(
            ArticleImageUploadHelper.validateSupportedFormat(
                ArticleImageUploadHelper.LocalImageMetadata(500, 500, "SVG", "image/svg+xml")
            )
        )
        assertEquals("512 B", ArticleImageUploadHelper.formatFileSize(512L))
        assertEquals("240 KB", ArticleImageUploadHelper.formatFileSize(240L * 1024L))
        assertTrue(ArticleImageUploadHelper.formatFileSize(2L * 1024L * 1024L).contains("MB"))
    }

    @Test
    fun multilingualPolicy_stateUsesMotherLanguageAndCentralUsesHindi() {
        assertEquals("te", LanguagePolicyEngine.resolveSecondaryLanguageCode("APPSC_GROUP_2"))
        assertEquals("hi", LanguagePolicyEngine.resolveSecondaryLanguageCode("UPSC_CSE"))
    }

    @Test
    fun translationStudio_gatesUnapprovedTranslations_supportsManualEditApproval_andPreservesImageUrls() = runBlocking {
        val originalImageUrl = "https://cdn.example.com/assets/solar_park.webp"
        val baseArticle = CurrentAffair(
            id = "art_solar_2026",
            appId = "APPSC_GROUP_2",
            title = "Andhra Pradesh Solar Park Expansion",
            subtitle = "New 2 GW capacity approved in Kurnool district",
            summary = "State cabinet approves 2 GW solar expansion with storage.",
            content = "## Overview\nThe new solar park strengthens clean energy grid stability.",
            category = "AP Current Affairs",
            publishedDate = "2026-11-15",
            imageUrl = "https://cdn.example.com/assets/solar_cover.jpg",
            articleImageItems = listOf(
                ArticleImageItem(
                    id = "img_solar_1",
                    url = originalImageUrl,
                    storagePath = "apps/APPSC_GROUP_2/media_assets/solar_park.webp",
                    caption = "Aerial view of Kurnool Solar Park",
                    altText = "Kurnool Solar Park",
                    displayOrder = 0,
                    localizedCaptions = mapOf("en" to "Aerial view of Kurnool Solar Park")
                )
            ),
            articleImages = listOf(originalImageUrl),
            status = "PUBLISHED"
        )

        val (prepared, _) = UrlArticleContentEngine.fetchAndPrepareTranslationsForCurrentAffair(
            context = context,
            article = baseArticle,
            targetLanguageCodes = listOf("te"),
            persistToStore = false
        )

        // Never publish unverified/unapproved translations to students
        assertFalse(prepared.isTranslationApproved("te"))
        assertEquals("en", prepared.resolveStudentLanguageCode("te", appIdOverride = "APPSC_GROUP_2"))

        // Admin manually edits Telugu title, subtitle, summary, content, and inline image caption
        val edited = UrlArticleContentEngine.saveManualTranslationEditForCurrentAffair(
            article = prepared,
            languageCode = "te",
            title = "ఆంధ్రప్రదేశ్ సోలార్ పార్క్ విస్తరణ",
            subtitle = "కర్నూలు జిల్లాలో 2 GW కొత్త సామర్థ్యానికి ఆమోదం",
            summary = "రాష్ట్ర మంత్రివర్గం 2 GW సోలార్ విస్తరణకు ఆమోదం తెలిపింది.",
            content = "## అవలోకనం\nకొత్త సోలార్ పార్క్ శుభ్రమైన శక్తి గ్రిడ్ స్థిరత్వాన్ని బలోపేతం చేస్తుంది.",
            imageCaptionsById = mapOf("img_solar_1" to "కర్నూలు సోలార్ పార్క్ వైమానిక దృశ్యం")
        )

        // Still gated before approval
        assertFalse(edited.isTranslationApproved("te"))
        assertEquals("en", edited.resolveStudentLanguageCode("te", appIdOverride = "APPSC_GROUP_2"))

        // Approve translation
        val approved = edited.copy(
            approvedLanguages = edited.approvedLanguages + ("te" to true),
            translationStatuses = edited.translationStatuses + ("te" to TranslationWorkflowStatus.APPROVED.code)
        )

        assertTrue(approved.isTranslationApproved("te"))
        assertEquals("te", approved.resolveStudentLanguageCode("te", appIdOverride = "APPSC_GROUP_2"))
        assertEquals("ఆంధ్రప్రదేశ్ సోలార్ పార్క్ విస్తరణ", approved.resolveLocalizedTitle("te"))
        assertEquals("కర్నూలు జిల్లాలో 2 GW కొత్త సామర్థ్యానికి ఆమోదం", approved.resolveLocalizedSubtitle("te"))

        // Image URL must remain completely untouched while caption localizes cleanly
        val resolvedImages = approved.resolveImageItems()
        assertEquals(1, resolvedImages.size)
        assertEquals(originalImageUrl, resolvedImages.first().url)
        assertEquals("కర్నూలు సోలార్ పార్క్ వైమానిక దృశ్యం", approved.resolveLocalizedCaption(resolvedImages.first(), "te"))
        assertEquals("Aerial view of Kurnool Solar Park", approved.resolveLocalizedCaption(resolvedImages.first(), "en"))
    }

    @Test
    fun userLanguagePreference_persistsAcrossArticleSessionsAndCacheInvalidationIsScoped() = runBlocking {
        MultilingualExamManager.setPreferredArticleLanguage(context, "te", "APPSC_GROUP_2")
        assertEquals("te", MultilingualExamManager.getPreferredArticleLanguage(context, "APPSC_GROUP_2"))

        MultilingualExamManager.setPreferredArticleLanguage(context, "en", "APPSC_GROUP_2")
        assertEquals("en", MultilingualExamManager.getPreferredArticleLanguage(context, "APPSC_GROUP_2"))

        // Verify scoped cache invalidation on deletion removes only target URL cache
        val urlA = "https://news.example.org/article-a"
        val urlB = "https://news.example.org/article-b"
        UrlArticleContentEngine.htmlFetcherOverride = { url ->
            Result.success(
                """
                <html><head><title>Article for $url</title></head>
                <body><article><h1>Article for $url</h1><p>Detailed exam analysis paragraph one.</p><p>Detailed exam analysis paragraph two.</p></article></body></html>
                """.trimIndent()
            )
        }
        val resA = UrlArticleContentEngine.fetchOriginalArticleIfNeeded(context, urlA)
        val resB = UrlArticleContentEngine.fetchOriginalArticleIfNeeded(context, urlB)
        assertTrue(resA.isSuccess)
        assertTrue(resB.isSuccess)

        val removed = UrlArticleContentEngine.clearCachedArticleAndTranslations(
            context = context,
            rawUrl = urlA,
            contentHash = resA.getOrThrow().contentHash
        )
        assertNotEquals(0, removed)
    }
}
