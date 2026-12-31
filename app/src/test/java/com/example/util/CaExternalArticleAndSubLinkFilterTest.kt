package com.example.util

import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.DiscoveredSubLink
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CaExternalArticleAndSubLinkFilterTest {

    private val appId = "andhra-pradesh-appsc-group-2"

    @Before
    fun setUp() {
        SampleData.currentAffairsState.clear()
        SampleData.currentActiveAppId.value = appId
    }

    @Test
    fun `extractInternalSubLinks excludes ads, sponsored, promos, brands, social, navigation, and noisy CTAs`() {
        val html = """
            <html><body>
              <nav><a href="/nav-home">Navigation Link</a></nav>
              <article>
                <p>Study the <a href="/notes/preamble-of-india">Preamble of India</a> carefully.</p>
                <div class="sponsored-banner">
                  <a href="/promo/buy-course">Buy Our Crash Course</a>
                </div>
                <div class="ad-box">
                  <a href="/ads/discount-offer">Sponsored Offer</a>
                </div>
                <div class="related-posts">
                  <a href="/notes/unrelated-sidebar">Related Item</a>
                </div>
                <p>Also read <a href="/notes/fundamental-duties">Fundamental Duties</a>.</p>
                <a href="/subscribe/newsletter">Subscribe Now</a>
                <a href="/notes/click-here-test">Click Here</a>
                <a href="/notes/read-more-test">Read More</a>
                <a href="/social/telegram">Join Telegram</a>
                <a href="https://other-brand.com/ad">External Brand</a>
                <a href="/notes/preamble-of-india?utm_source=fb">Duplicate Tracked</a>
              </article>
              <footer><a href="/privacy-policy">Privacy Policy</a></footer>
            </body></html>
        """.trimIndent()

        val links = UrlArticleContentEngine.extractInternalSubLinks(
            rawHtml = html,
            mainUrl = "https://example.edu/notes/constitution"
        )
        assertEquals(
            listOf("Preamble of India", "Fundamental Duties"),
            links.map { it.title }
        )
    }

    @Test
    fun `saveExternalArticleConfirmed preserves authorName, discoveredSubLinks, ALL mapping, and allows edited fetched articles`() = runBlocking {
        var savedToCloud: CurrentAffair? = null
        val subLinks = listOf(
            DiscoveredSubLink(
                url = "https://example.edu/notes/preamble",
                normalizedUrl = "https://example.edu/notes/preamble",
                title = "Preamble",
                extractionStatus = "PUBLISHED"
            )
        )
        val input = CurrentAffair(
            id = "ext-test-preserve-01",
            appId = "ALL",
            mappedAppIds = listOf("ALL"),
            isExternalArticle = true,
            title = "Constitutional Reforms 2026",
            externalUrl = "https://example.edu/notes/reforms-2026",
            sourceWebsiteName = "Example Edu",
            authorName = "Dr. Sharma",
            category = "Polity",
            language = "English",
            month = "December",
            year = "2026",
            publishedDate = "2026-12-30",
            status = "PUBLISHED",
            summary = "Key exam highlights.",
            content = "Full article with [Preamble](https://example.edu/notes/preamble) inline.",
            discoveredSubLinks = subLinks,
            fetchedAt = 0L,
            sourceContentHash = ""
        )

        val result = CurrentAffairsDepartmentEngine.saveExternalArticleConfirmed(
            article = input,
            duplicateChecker = { _, _, _ -> false },
            cloudWriter = { doc ->
                savedToCloud = doc
                Result.success(Unit)
            }
        )

        assertTrue("Expected publish to succeed: ${result.exceptionOrNull()?.message}", result.isSuccess)
        val committed = savedToCloud!!
        assertEquals("ALL", committed.appId)
        assertEquals(listOf("ALL"), committed.mappedAppIds)
        assertEquals("Dr. Sharma", committed.authorName)
        assertEquals(1, committed.discoveredSubLinks.size)
        assertEquals("Preamble", committed.discoveredSubLinks.first().title)
        assertTrue(committed.content.contains("[Preamble](https://example.edu/notes/preamble)"))
        assertTrue(committed.fetchedAt > 0L)
        assertTrue(committed.sourceContentHash.isNotBlank())
    }
}
