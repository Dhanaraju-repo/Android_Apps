package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.DiscoveredSubLink
import com.example.model.WebUrlContentModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class MainAndSubLinkExtractionTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        TenantAuthManager.resetForTests(context)
        SampleData.initializeWithContext(context)
        SampleData.loadAppsConfigJson(context)
        TenantAuthManager.ensureInitialized(context)
        UrlArticleContentEngine.clearCachesForTesting(context)
        SampleData.webUrlContentsState.clear()
    }

    @After
    fun tearDown() {
        UrlArticleContentEngine.htmlFetcherOverride = null
        UrlArticleContentEngine.clearCachesForTesting(context)
        SampleData.webUrlContentsState.clear()
    }

    @Test
    fun `extractArticleFromHtml discovers deduplicated same-host internal sub-links and blocks noise`() {
        val html = """
            <html>
              <head>
                <title>Indian Polity Guide</title>
                <meta property="og:title" content="Indian Polity Complete Guide" />
                <meta property="og:description" content="Structured guide covering Constitution topics." />
              </head>
              <body>
                <nav><a href="/menu-item">Menu</a></nav>
                <article>
                  <h1>Indian Polity Complete Guide</h1>
                  <p>Read the detailed notes below for exam preparation.</p>
                  <p>Start with foundational chapters and constitutional remedies.</p>
                  <a href="/polity/fundamental-rights?utm_source=app#sec1">Fundamental Rights</a>
                  <a href="https://www.clearias.com/polity/fundamental-rights/">Fundamental Rights Dup</a>
                  <a href="/polity/directive-principles">Directive Principles</a>
                  <a href="/polity/main-guide">Self Link</a>
                  <a href="https://other-site.example.org/phish">External Site</a>
                  <a href="http://127.0.0.1/internal">SSRF Loopback</a>
                  <a href="http://169.254.169.254/latest/meta-data">Cloud Metadata</a>
                  <a href="/login">Login</a>
                  <a href="/privacy-policy">Privacy</a>
                  <a href="/files/notes.pdf">Download PDF</a>
                  <a href="mailto:admin@clearias.com">Email</a>
                </article>
                <footer><a href="/about-us">About</a></footer>
              </body>
            </html>
        """.trimIndent()

        val snap = UrlArticleContentEngine.extractArticleFromHtml(
            rawHtml = html,
            sourceUrl = "https://clearias.com/polity/main-guide"
        )

        assertEquals("Indian Polity Complete Guide", snap.title)
        assertEquals(2, snap.internalSubLinks.size)
        assertEquals(
            listOf("/polity/fundamental-rights", "/polity/directive-principles"),
            snap.internalSubLinks.map { it.path }
        )
        assertTrue(snap.internalSubLinks.all { it.extractionStatus == "DISCOVERED" && it.isSelected })
    }

    @Test
    fun `extractSingleSubLink enforces same-host ownership and SSRF safety`() = runBlocking {
        val externalSub = DiscoveredSubLink(
            url = "https://evil.example.com/article",
            normalizedUrl = "https://evil.example.com/article",
            title = "External"
        )
        val crossHostRes = UrlArticleContentEngine.extractSingleSubLink(
            context = context,
            parentUrl = "https://clearias.com/polity/main-guide",
            subLink = externalSub
        )
        assertTrue(crossHostRes.isFailure)

        val ssrfSub = DiscoveredSubLink(
            url = "http://127.0.0.1/admin",
            normalizedUrl = "http://127.0.0.1/admin",
            title = "Loopback"
        )
        val ssrfRes = UrlArticleContentEngine.extractSingleSubLink(
            context = context,
            parentUrl = "https://clearias.com/polity/main-guide",
            subLink = ssrfSub
        )
        assertTrue(ssrfRes.isFailure)

        UrlArticleContentEngine.htmlFetcherOverride = { url ->
            Result.success(
                """
                <html>
                  <head><title>Fundamental Rights Notes</title></head>
                  <body><article>
                    <h1>Fundamental Rights Notes</h1>
                    <p>Articles 12 to 35 of the Indian Constitution guarantee six fundamental rights.</p>
                    <p>These rights are enforceable by courts under Article 32 and Article 226.</p>
                  </article></body>
                </html>
                """.trimIndent()
            )
        }

        val validSub = DiscoveredSubLink(
            url = "https://clearias.com/polity/fundamental-rights",
            normalizedUrl = "https://clearias.com/polity/fundamental-rights",
            title = "Fundamental Rights"
        )
        val okRes = UrlArticleContentEngine.extractSingleSubLink(
            context = context,
            parentUrl = "https://clearias.com/polity/main-guide",
            subLink = validSub
        )
        assertTrue(okRes.isSuccess)
        assertEquals("Fundamental Rights Notes", okRes.getOrThrow().title)
        assertTrue(okRes.getOrThrow().markdownContent.contains("Articles 12 to 35"))
    }

    @Test
    fun `theory crawl discovers and extracts inherited links`() = runBlocking {
        val main = "https://clearias.com/polity/main-guide"
        val child = "https://clearias.com/polity/rights"
        val nested = "https://clearias.com/polity/article-21"
        val pages = mapOf(
            main to """<article><h1>Main Guide</h1><p>Read the full guide to constitutional rights.</p><a href="/polity/rights">Fundamental Rights</a></article>""",
            child to """<article><h1>Fundamental Rights</h1><p>Read the detailed notes on fundamental rights.</p><a href="/polity/article-21">Article 21</a></article>""",
            nested to """<article><h1>Article 21</h1><p>Protection of life and personal liberty.</p></article>"""
        )
        UrlArticleContentEngine.htmlFetcherOverride = { url ->
            pages[url]?.let { Result.success(it) }
                ?: Result.failure(IllegalArgumentException("Unexpected URL: $url"))
        }

        val report = UrlArticleContentEngine.extractTheoryUrlWithInheritedSubLinks(context, main).getOrThrow()
        assertEquals(listOf(1, 2), report.discoveredLinks.map { it.depth })
        assertEquals(child, report.discoveredLinks.last().discoveredFromUrl)
        assertEquals(setOf(child, nested), report.extractedSnapshotsByNormUrl.keys)
        assertTrue(report.failedLinkErrors.isEmpty())
    }

    @Test
    fun `parent-child persistence preserves parent main URL, isolates apps, and controls independent publishing`() {
        val appscId = "andhra-pradesh-appsc-group-2"
        val dscId = "andhra-pradesh-ap-dsc"

        val parentRes = SampleData.saveWebUrlContent(
            WebUrlContentModel(
                id = "url_parent_polity",
                appId = appscId,
                subjectId = "subj_polity",
                unitId = "unit_1",
                topicId = "topic_1",
                title = "Indian Polity Main",
                url = "https://clearias.com/polity/main-guide",
                content = "Parent overview content",
                isPublished = true,
                reviewStatus = "APPROVED"
            ),
            syncToCloud = false
        )
        assertTrue(parentRes.isSuccess)
        val parent = parentRes.getOrThrow()

        val snap1 = ExtractedUrlArticleSnapshot(
            normalizedUrl = "https://clearias.com/polity/fundamental-rights",
            sourceUrl = "https://clearias.com/polity/fundamental-rights",
            title = "Fundamental Rights",
            summary = "Articles 12-35 overview",
            markdownContent = "Detailed notes on Fundamental Rights.",
            imageUrls = emptyList()
        )
        val snap2 = ExtractedUrlArticleSnapshot(
            normalizedUrl = "https://clearias.com/polity/directive-principles",
            sourceUrl = "https://clearias.com/polity/directive-principles",
            title = "Directive Principles",
            summary = "Part IV overview",
            markdownContent = "Detailed notes on DPSP.",
            imageUrls = emptyList()
        )

        // Sub-link 1 published, sub-link 2 draft
        val child1 = SampleData.saveSubLinkArticle(
            appId = appscId,
            parentId = parent.id,
            parentUrl = parent.url,
            subjectId = parent.subjectId,
            unitId = parent.unitId,
            topicId = parent.topicId,
            snapshot = snap1,
            isPublished = true,
            syncToCloud = false
        )
        val child2 = SampleData.saveSubLinkArticle(
            appId = appscId,
            parentId = parent.id,
            parentUrl = parent.url,
            subjectId = parent.subjectId,
            unitId = parent.unitId,
            topicId = parent.topicId,
            snapshot = snap2,
            isPublished = false,
            syncToCloud = false
        )

        // Duplicate save with identical normalizedUrl updates same deterministic ID (no duplicate!)
        val child1Dup = SampleData.saveSubLinkArticle(
            appId = appscId,
            parentId = parent.id,
            parentUrl = parent.url,
            subjectId = parent.subjectId,
            unitId = parent.unitId,
            topicId = parent.topicId,
            snapshot = snap1.copy(title = "Fundamental Rights (Updated)"),
            isPublished = true,
            syncToCloud = false
        )
        assertEquals(child1.id, child1Dup.id)

        // Parent Main URL is untouched and NOT overwritten by sub-links sharing subject/unit/topic
        val reloadedParent = SampleData.webUrlContentsState.firstOrNull { it.id == parent.id }
        assertEquals("Indian Polity Main", reloadedParent?.title)
        assertFalse(reloadedParent!!.isSubLink)

        // Admin sees both child sub-links; Student sees only published child1
        assertEquals(2, SampleData.getChildSubLinksForParent(appscId, parent.id, includeUnpublished = true).size)
        val studentChildren = SampleData.getChildSubLinksForParent(appscId, parent.id, includeUnpublished = false)
        assertEquals(1, studentChildren.size)
        assertEquals("Fundamental Rights (Updated)", studentChildren.single().title)
        assertEquals(parent.id, studentChildren.single().parentUrlId)

        // Strict app isolation: AP DSC sees 0 sub-links from APPSC Group 2
        assertTrue(SampleData.getChildSubLinksForParent(dscId, parent.id, includeUnpublished = true).isEmpty())

        // Delete child2 without affecting parent or child1
        SampleData.deleteSubLinkArticle(child2.id, parent.id, syncToCloud = false)
        assertEquals(1, SampleData.getChildSubLinksForParent(appscId, parent.id, includeUnpublished = true).size)
        assertEquals(parent.id, SampleData.webUrlContentsState.first { it.id == parent.id }.id)
    }
}
