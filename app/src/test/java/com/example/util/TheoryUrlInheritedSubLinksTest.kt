package com.example.util

import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.DiscoveredSubLink
import com.example.model.WebUrlContentModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class TheoryUrlInheritedSubLinksTest {

    private val appA = "andhra-pradesh-appsc-group-2"
    private val appB = "telangana-tspsc-group-2"

    @Before
    fun setUp() {
        SampleData.webUrlContentsState.clear()
        // Keep test initialized with Robolectric context
        ApplicationProvider.getApplicationContext<AppApplication>()
    }

    @Test
    fun `resolveOrCreateTheoryUrlDoc reuses existing syllabus doc for matching app and creates in-app fallback otherwise`() {
        val existing = WebUrlContentModel(
            id = "syl_theory_main_1",
            appId = appA,
            subjectId = "subj_history",
            unitId = "unit_ancient",
            topicId = "topic_ivc",
            title = "IVC Main Notes",
            url = "https://example.edu/ivc/main",
            normalizedUrl = "https://example.edu/ivc/main",
            content = "Full Indus Valley theory content.",
            isPublished = true,
            reviewStatus = "APPROVED"
        )
        SampleData.webUrlContentsState.add(existing)

        // Matching app resolves existing doc with full content
        val resolvedA = SampleData.resolveOrCreateTheoryUrlDoc(
            appId = appA,
            subjectId = "subj_history",
            unitId = "unit_ancient",
            topicId = "topic_ivc",
            title = "Fallback Title",
            theoryUrl = "https://example.edu/ivc/main/"
        )
        assertEquals("syl_theory_main_1", resolvedA.id)
        assertEquals("Full Indus Valley theory content.", resolvedA.content)

        // Different app must NEVER receive appA's document
        val resolvedB = SampleData.resolveOrCreateTheoryUrlDoc(
            appId = appB,
            subjectId = "subj_history",
            unitId = "unit_ancient",
            topicId = "topic_ivc",
            title = "App B Theory",
            theoryUrl = "https://example.edu/ivc/main",
            theoryContent = "App B own theory"
        )
        assertNotEquals("syl_theory_main_1", resolvedB.id)
        assertEquals(appB, resolvedB.appId)
        assertEquals("App B own theory", resolvedB.content)
    }

    @Test
    fun `saveSubLinkArticle preserves depth-1 and depth-2 inherited hierarchy and isolates apps`() {
        val parentUrl = "https://example.edu/polity/constitution"
        val parentId = "theory_parent_polity"

        val d1 = SampleData.saveSubLinkArticle(
            appId = appA,
            parentId = parentId,
            parentUrl = parentUrl,
            subjectId = "subj_polity",
            snapshot = ExtractedUrlArticleSnapshot(
                normalizedUrl = "https://example.edu/polity/fundamental-rights",
                sourceUrl = "https://example.edu/polity/fundamental-rights",
                title = "Fundamental Rights",
                summary = "Articles 12 to 35 overview.",
                markdownContent = "Detailed content on Fundamental Rights.",
                imageUrls = emptyList(),
                contentHash = "hash_d1",
                fetchedAt = 1000L
            ),
            isPublished = true,
            syncToCloud = false,
            depth = 1,
            discoveredFromUrl = parentUrl,
            discoveredFromTitle = "Indian Constitution"
        )

        val d2 = SampleData.saveSubLinkArticle(
            appId = appA,
            parentId = parentId,
            parentUrl = parentUrl,
            subjectId = "subj_polity",
            snapshot = ExtractedUrlArticleSnapshot(
                normalizedUrl = "https://example.edu/polity/article-21",
                sourceUrl = "https://example.edu/polity/article-21",
                title = "Article 21 - Right to Life",
                summary = "Protection of life and personal liberty.",
                markdownContent = "Detailed analysis of Article 21 and Supreme Court judgments.",
                imageUrls = emptyList(),
                contentHash = "hash_d2",
                fetchedAt = 2000L
            ),
            isPublished = true,
            syncToCloud = false,
            depth = 2,
            discoveredFromUrl = d1.url,
            discoveredFromTitle = d1.title
        )

        val appAChildren = SampleData.getChildSubLinksForParent(appA, parentId, includeUnpublished = false)
        assertEquals(2, appAChildren.size)
        assertEquals(1, appAChildren[0].parentSubLinkDepth)
        assertEquals(2, appAChildren[1].parentSubLinkDepth)
        assertEquals(d1.url, appAChildren[1].discoveredFromUrl)
        assertEquals("Fundamental Rights", appAChildren[1].discoveredFromTitle)

        // Strict app isolation: appB sees ZERO children from appA
        val appBChildren = SampleData.getChildSubLinksForParent(appB, parentId, includeUnpublished = true)
        assertTrue(appBChildren.isEmpty())
    }

    @Test
    fun `extractInternalSubLinks deduplicates URLs blocks external hosts and preserves titles`() {
        val html = """
            <html><body>
              <article>
                <a href="/polity/article-14">Article 14 Equality</a>
                <a href="/polity/article-14?utm_source=twitter">Duplicate Tracked</a>
                <a href="https://evil.example.org/phish">External Site</a>
                <a href="/login">Login</a>
                <a href="/polity/directive-principles">Directive Principles</a>
              </article>
            </body></html>
        """.trimIndent()

        val links = UrlArticleContentEngine.extractInternalSubLinks(
            rawHtml = html,
            mainUrl = "https://example.edu/polity/main"
        )
        assertEquals(2, links.size)
        assertEquals(listOf("Article 14 Equality", "Directive Principles"), links.map { it.title })
        assertTrue(links.all { it.depth == 1 })
    }

    @Test
    fun `manual DiscoveredSubLink metadata defaults remain backward compatible`() {
        val legacy = DiscoveredSubLink(
            url = "https://example.edu/history/mauryas",
            normalizedUrl = "https://example.edu/history/mauryas",
            title = "Mauryan Empire"
        )
        assertEquals(1, legacy.depth)
        assertEquals("", legacy.discoveredFromUrl)
        assertEquals("", legacy.discoveredFromTitle)
    }
}
