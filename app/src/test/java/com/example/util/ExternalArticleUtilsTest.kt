package com.example.util

import com.example.data.SampleData
import com.example.model.CurrentAffair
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
@Config(sdk = [34])
class ExternalArticleUtilsTest {

    private val appA = "andhra-pradesh-appsc-group-2-en"
    private val appB = "andhra-pradesh-ap-dsc-en"

    @Before
    fun setUp() {
        SampleData.currentAffairsState.clear()
        SampleData.currentActiveAppId.value = appA
    }

    @After
    fun tearDown() {
        SampleData.currentAffairsState.clear()
    }

    @Test
    fun isValidHttpUrl_acceptsHttpAndHttps_andRejectsUnsafeSchemes() {
        assertTrue(ExternalArticleUtils.isValidHttpUrl("https://www.clearias.com/mauryan-empire/"))
        assertTrue(ExternalArticleUtils.isValidHttpUrl("http://pib.gov.in/PressReleasePage.aspx?PRID=12345"))

        assertFalse(ExternalArticleUtils.isValidHttpUrl(""))
        assertFalse(ExternalArticleUtils.isValidHttpUrl("www.clearias.com/mauryan-empire"))
        assertFalse(ExternalArticleUtils.isValidHttpUrl("javascript:alert(1)"))
        assertFalse(ExternalArticleUtils.isValidHttpUrl("file:///etc/passwd"))
        assertFalse(ExternalArticleUtils.isValidHttpUrl("data:text/html,<script>alert(1)</script>"))
    }

    @Test
    fun normalizeExternalArticleUrl_canonicalizesWwwSchemeTrailingSlashFragmentsAndTrackingParams() {
        val url1 = "https://www.ClearIAS.com/mauryan-empire/?utm_source=newsletter&b=2&a=1#section2"
        val url2 = "http://clearias.com:80/mauryan-empire?a=1&b=2&fbclid=xyz"
        val url3 = "https://clearias.com:443/mauryan-empire/?gclid=999&a=1&b=2"

        val n1 = ExternalArticleUtils.normalizeExternalArticleUrl(url1)
        val n2 = ExternalArticleUtils.normalizeExternalArticleUrl(url2)
        val n3 = ExternalArticleUtils.normalizeExternalArticleUrl(url3)

        assertEquals("clearias.com/mauryan-empire?a=1&b=2", n1)
        assertEquals(n1, n2)
        assertEquals(n1, n3)
    }

    @Test
    fun duplicateDetection_blocksWithinSameAppTenant_allowsAcrossDifferentTenants_andIgnoresSelfOnEdit() {
        val existingInAppA = ExternalArticleUtils.buildExternalArticleRecord(
            id = "ext-1",
            appId = appA,
            title = "Mauryan Empire Notes",
            externalUrl = "https://www.clearias.com/mauryan-empire/",
            sourceWebsiteName = "ClearIAS",
            category = "Ancient History",
            language = "English",
            month = "November",
            year = "2026",
            publishedDate = "2026-11-18",
            status = "PUBLISHED"
        )

        // Duplicate URL variation in same tenant must be detected
        val dupSameTenant = ExternalArticleUtils.findDuplicateExternalUrlInTenant(
            candidateUrl = "http://clearias.com/mauryan-empire?utm_medium=social",
            appId = appA,
            existingArticles = listOf(existingInAppA),
            excludeArticleId = null
        )
        assertTrue(dupSameTenant.hasDuplicates)
        assertEquals(listOf("ext-1"), dupSameTenant.matchingIds)

        // Same URL in a different tenant must be allowed
        val sameUrlOtherTenant = ExternalArticleUtils.findDuplicateExternalUrlInTenant(
            candidateUrl = "https://www.clearias.com/mauryan-empire/",
            appId = appB,
            existingArticles = listOf(existingInAppA),
            excludeArticleId = null
        )
        assertFalse(sameUrlOtherTenant.hasDuplicates)

        // Editing the same record must not flag itself as duplicate
        val editingSelf = ExternalArticleUtils.findDuplicateExternalUrlInTenant(
            candidateUrl = "https://clearias.com/mauryan-empire",
            appId = appA,
            existingArticles = listOf(existingInAppA),
            excludeArticleId = "ext-1"
        )
        assertFalse(editingSelf.hasDuplicates)
    }

    @Test
    fun validateExternalArticle_enforcesRequiredFieldsAndZeroCopiedContent() {
        val valid = ExternalArticleUtils.buildExternalArticleRecord(
            id = "ext-valid",
            appId = appA,
            title = "Indian Polity Fundamental Rights",
            externalUrl = "https://www.clearias.com/fundamental-rights/",
            sourceWebsiteName = "ClearIAS",
            category = "Polity",
            language = "English",
            month = "November",
            year = "2026",
            publishedDate = "2026-11-18",
            status = "PUBLISHED",
            summary = "Concise overview of Articles 12 to 35."
        )
        assertEquals("", valid.content)
        assertTrue(ExternalArticleUtils.validateExternalArticle(valid).isValid)

        // Copying third-party article content must fail validation
        val withCopiedContent = valid.copy(content = "Copied full text from third party site.")
        val copiedCheck = ExternalArticleUtils.validateExternalArticle(withCopiedContent)
        assertFalse(copiedCheck.isValid)

        // Missing source website name must fail validation
        val missingSource = valid.copy(sourceWebsiteName = "")
        assertFalse(ExternalArticleUtils.validateExternalArticle(missingSource).isValid)
    }

    @Test
    fun publishedExternalArticles_appearAlongsideNativeArticles_whileDraftsStayHidden() {
        val nativePublished = CurrentAffair(
            id = "nat-1",
            appId = appA,
            month = "November",
            year = "2026",
            category = "Polity",
            title = "Native Study Note",
            content = "Original in-app study content authored by admin.",
            publishedDate = "2026-11-10",
            status = "PUBLISHED"
        )
        val extPublished = ExternalArticleUtils.buildExternalArticleRecord(
            id = "ext-pub",
            appId = appA,
            title = "Modern History Spectrum Link",
            externalUrl = "https://www.clearias.com/modern-indian-history/",
            sourceWebsiteName = "ClearIAS",
            category = "Modern History",
            language = "English",
            month = "November",
            year = "2026",
            publishedDate = "2026-11-18",
            status = "PUBLISHED"
        )
        val extDraft = ExternalArticleUtils.buildExternalArticleRecord(
            id = "ext-draft",
            appId = appA,
            title = "Draft Economy Link",
            externalUrl = "https://www.clearias.com/indian-economy/",
            sourceWebsiteName = "ClearIAS",
            category = "Economy",
            language = "English",
            month = "November",
            year = "2026",
            publishedDate = "2026-11-19",
            status = "DRAFT"
        )

        val visible = CurrentAffairsDepartmentEngine.resolvePublishedArticlesForUsers(
            standaloneArticles = listOf(nativePublished, extPublished, extDraft),
            editions = emptyList()
        )
        assertEquals(2, visible.size)
        assertTrue(visible.any { it.id == "nat-1" && !it.isExternalArticle })
        assertTrue(visible.any { it.id == "ext-pub" && it.isExternalArticle && it.sourceWebsiteName == "ClearIAS" })
        assertFalse(visible.any { it.id == "ext-draft" })
    }

    @Test
    fun evaluateEmbeddingHeaders_detectsRestrictedVsPermittedPolicies() {
        assertTrue(
            ExternalArticleUtils.evaluateEmbeddingHeaders("DENY", null)
                is ExternalArticleUtils.EmbeddingPolicyResult.Disallowed
        )
        assertTrue(
            ExternalArticleUtils.evaluateEmbeddingHeaders("SAMEORIGIN", null)
                is ExternalArticleUtils.EmbeddingPolicyResult.Disallowed
        )
        assertTrue(
            ExternalArticleUtils.evaluateEmbeddingHeaders(null, "default-src 'self'; frame-ancestors 'none'")
                is ExternalArticleUtils.EmbeddingPolicyResult.Disallowed
        )
        assertTrue(
            ExternalArticleUtils.evaluateEmbeddingHeaders(null, "frame-ancestors 'self' https://example.com")
                is ExternalArticleUtils.EmbeddingPolicyResult.Disallowed
        )
        assertTrue(
            ExternalArticleUtils.evaluateEmbeddingHeaders(null, "frame-ancestors *")
                is ExternalArticleUtils.EmbeddingPolicyResult.Allowed
        )
        assertTrue(
            ExternalArticleUtils.evaluateEmbeddingHeaders(null, null)
                is ExternalArticleUtils.EmbeddingPolicyResult.Allowed
        )
    }

    @Test
    fun saveExternalArticleConfirmed_preventsDuplicateUrlInCloudAndLocalCache() = runBlocking {
        val first = ExternalArticleUtils.buildExternalArticleRecord(
            id = "ext-a",
            appId = appA,
            title = "Medieval India Bhakti Movement",
            externalUrl = "https://www.clearias.com/bhakti-movement/",
            sourceWebsiteName = "ClearIAS",
            category = "Medieval History",
            language = "English",
            month = "November",
            year = "2026",
            publishedDate = "2026-11-18",
            status = "PUBLISHED"
        )

        val saveFirst = CurrentAffairsDepartmentEngine.saveExternalArticleConfirmed(
            article = first,
            duplicateChecker = { _, _, _ -> false },
            cloudWriter = { Result.success(Unit) }
        )
        assertTrue(saveFirst.isSuccess)
        assertEquals(1, SampleData.currentAffairsState.size)

        // Second article with same canonical URL in same tenant must fail locally before writing
        val secondDup = first.copy(
            id = "ext-b",
            title = "Duplicate Bhakti Link",
            externalUrl = "http://clearias.com/bhakti-movement?utm_source=test"
        )
        var writerCalled = false
        val saveDup = CurrentAffairsDepartmentEngine.saveExternalArticleConfirmed(
            article = secondDup,
            duplicateChecker = { _, _, _ -> false },
            cloudWriter = {
                writerCalled = true
                Result.success(Unit)
            }
        )
        assertTrue(saveDup.isFailure)
        assertFalse(writerCalled)

        // Remote Firestore duplicate check must also block write
        val remoteDupCandidate = first.copy(
            id = "ext-c",
            title = "Remote Dup Link",
            externalUrl = "https://www.clearias.com/gupta-empire/"
        )
        val saveRemoteDup = CurrentAffairsDepartmentEngine.saveExternalArticleConfirmed(
            article = remoteDupCandidate,
            duplicateChecker = { _, _, _ -> true },
            cloudWriter = {
                writerCalled = true
                Result.success(Unit)
            }
        )
        assertTrue(saveRemoteDup.isFailure)
        assertFalse(writerCalled)
    }
}
