package com.example

import com.example.data.SampleData
import com.example.model.AppWallpaperModel
import com.example.model.CardImageConfigModel
import com.example.model.CurrentAffair
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.PdfDocumentModel
import com.example.model.PromotionStatus
import com.example.model.PromotionalPosterModel
import com.example.model.Question
import com.example.model.Subject
import com.example.util.CdnConfigManager
import com.example.util.CurrentAffairsDepartmentEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies permanent retention guarantees for all admin-uploaded content:
 * 1. No automatic expiration (endDate/TTL) on posters, banners, or monthly current affairs.
 * 2. Admin-uploaded catalogs survive cache clears / logouts.
 * 3. Permanent HTTPS CDN URLs cannot be accidentally overwritten by empty or local file:// / content:// URIs.
 * 4. Empty remote sync snapshots never wipe existing admin-uploaded documents.
 * 5. Cloudflare R2 CDN asset URLs are stable, permanent HTTPS URLs without expiring query tokens.
 */
class ContentPermanencePolicyTest {

    @Test
    fun promotionalPoster_neverExpiresAutomatically_evenWithPastEndDate() {
        val poster = PromotionalPosterModel(
            id = "poster-perm-1",
            title = "Permanent Study Banner",
            imageUrl = "https://app-cdn.learning-academy.in/apps/appsc-group2/media_assets/banner.jpg",
            promotionalText = "Available permanently",
            startDate = "2024-01-01",
            endDate = "2025-01-01",
            isActive = true
        )

        val statusFarFuture = poster.getStatus(currentDateStr = "2035-06-15", currentTimeStr = "12:00")
        assertEquals(PromotionStatus.ACTIVE, statusFarFuture)

        // Only explicit admin deactivation hides the poster
        val disabledByAdmin = poster.copy(isActive = false)
        assertEquals(PromotionStatus.INACTIVE, disabledByAdmin.getStatus("2035-06-15", "12:00"))
    }

    @Test
    fun monthlyCurrentAffairs_neverExpiresAutomatically_untilAdminDisablesOrArchives() {
        val edition = MonthlyCurrentAffairsModel(
            id = "ca-perm-1",
            month = "December",
            year = "2025",
            title = "December 2025 Current Affairs",
            startDate = "2025-12-01",
            endDate = "2025-12-31",
            isActive = true,
            isArchived = false,
            pdfUrl = "https://learning-app-api.learning-academy.in/documents/apps/appsc-group2/current_affairs/monthly/dec.pdf"
        )

        assertEquals(PromotionStatus.ACTIVE, edition.getStatus("2035-06-15", "12:00"))
        assertTrue(CurrentAffairsDepartmentEngine.isEditionVisibleToUsers(edition, "2035-06-15", "12:00"))
        assertTrue(CurrentAffairsDepartmentEngine.isMonthlyPdfVisibleToUsers(edition, "2035-06-15", "12:00"))

        val archivedByAdmin = edition.copy(isArchived = true)
        assertEquals(PromotionStatus.INACTIVE, archivedByAdmin.getStatus("2035-06-15", "12:00"))
        assertFalse(CurrentAffairsDepartmentEngine.isEditionVisibleToUsers(archivedByAdmin, "2035-06-15", "12:00"))
    }

    @Test
    fun clearAllCaches_preservesAllAdminUploadedContentAcrossLogouts() {
        val testSubjectId = "subj-perm-test"
        val testQuestionId = "q-perm-test"
        val testPosterId = "poster-perm-test"
        val testPdfId = "pdf-perm-test"
        val testArticleId = "article-perm-test"
        val testMonthlyId = "monthly-perm-test"
        val testCardId = "card-perm-test"
        val testWallpaperId = "wp-perm-test"

        try {
            SampleData.subjectsState.add(
                Subject(id = testSubjectId, appId = "appsc-group2", name = "Permanent Polity")
            )
            SampleData.questionsState.add(
                Question(
                    id = testQuestionId,
                    appId = "appsc-group2",
                    subjectId = testSubjectId,
                    questionText = "Which article deals with equality before law?",
                    options = mapOf("A" to "Article 14", "B" to "Article 19"),
                    correctOption = "A"
                )
            )
            SampleData.upsertPosterLocalOnly(
                PromotionalPosterModel(
                    id = testPosterId,
                    title = "Permanent Poster",
                    imageUrl = "https://app-cdn.learning-academy.in/apps/appsc-group2/media_assets/p1.jpg",
                    promotionalText = "Permanent"
                )
            )
            SampleData.syncPdfDocumentsFromRemote(
                listOf(
                    PdfDocumentModel(
                        id = testPdfId,
                        appId = "appsc-group2",
                        subjectId = testSubjectId,
                        title = "Permanent Notes PDF",
                        fileName = "notes.pdf",
                        pdfUrl = "https://learning-app-api.learning-academy.in/documents/pdf_documents/appsc-group2/notes.pdf",
                        storagePath = "pdf_documents/appsc-group2/notes.pdf"
                    )
                )
            )
            SampleData.upsertCurrentAffairLocalOnly(
                CurrentAffair(
                    id = testArticleId,
                    appId = "appsc-group2",
                    title = "Permanent External Article",
                    month = "November",
                    content = "Article content details",
                    publishedDate = "2026-11-01",
                    category = "National",
                    externalUrl = "https://pib.gov.in/example",
                    sourceWebsiteName = "PIB",
                    articleType = "EXTERNAL",
                    status = "PUBLISHED"
                )
            )
            SampleData.upsertMonthlyCurrentAffairsLocalOnly(
                MonthlyCurrentAffairsModel(
                    id = testMonthlyId,
                    appId = "appsc-group2",
                    month = "November",
                    year = "2026",
                    title = "November 2026 Edition"
                )
            )
            SampleData.upsertCardImageLocalOnly(
                CardImageConfigModel(
                    id = testCardId,
                    cardType = "CURRENT_AFFAIRS",
                    cardTitle = "CA Card",
                    imageUrl = "https://app-cdn.learning-academy.in/apps/appsc-group2/media_assets/c1.jpg"
                )
            )
            SampleData.upsertAppWallpaperLocalOnly(
                AppWallpaperModel(
                    id = testWallpaperId,
                    url = "https://app-cdn.learning-academy.in/apps/appsc-group2/media_assets/w1.jpg",
                    screenName = "Home Screen"
                )
            )

            // Trigger cache clear (called during Admin logout)
            SampleData.clearAllCaches()

            assertTrue(SampleData.subjectsState.any { it.id == testSubjectId })
            assertTrue(SampleData.questionsState.any { it.id == testQuestionId })
            assertTrue(SampleData.postersState.any { it.id == testPosterId })
            assertTrue(SampleData.pdfDocumentsState.any { it.id == testPdfId })
            assertTrue(SampleData.currentAffairsState.any { it.id == testArticleId })
            assertTrue(SampleData.monthlyCurrentAffairsState.any { it.id == testMonthlyId })
            assertTrue(SampleData.cardImagesState.any { it.id == testCardId })
            assertTrue(SampleData.appWallpapersState.any { it.id == testWallpaperId })
        } finally {
            SampleData.subjectsState.removeAll { it.id == testSubjectId }
            SampleData.questionsState.removeAll { it.id == testQuestionId }
            SampleData.removePosterLocalOnly(testPosterId)
            SampleData.removePdfDocumentFromLocalState(testPdfId)
            SampleData.deleteCurrentAffairLocalOnly(testArticleId)
            SampleData.deleteMonthlyCurrentAffairsLocalOnly(testMonthlyId)
            SampleData.deleteCardImage(testCardId)
            SampleData.removeAppWallpaperLocalOnly(testWallpaperId)
        }
    }

    @Test
    fun permanentCloudUrl_isNeverOverwrittenByBlankOrLocalUri() {
        val permanentCdnUrl = "https://app-cdn.learning-academy.in/apps/appsc-group2/media_assets/img_1.jpg"
        val updatedCdnUrl = "https://app-cdn.learning-academy.in/apps/appsc-group2/media_assets/img_2.jpg"

        assertEquals(permanentCdnUrl, SampleData.preservePermanentCloudUrl("", permanentCdnUrl))
        assertEquals(permanentCdnUrl, SampleData.preservePermanentCloudUrl("file:///data/user/0/app/tmp.jpg", permanentCdnUrl))
        assertEquals(permanentCdnUrl, SampleData.preservePermanentCloudUrl("content://media/picker/123", permanentCdnUrl))
        assertEquals(updatedCdnUrl, SampleData.preservePermanentCloudUrl(updatedCdnUrl, permanentCdnUrl))
    }

    @Test
    fun emptyRemotePdfSync_neverWipesExistingUploadedPdfs() {
        val pdfId = "pdf-keep-me"
        try {
            SampleData.syncPdfDocumentsFromRemote(
                listOf(
                    PdfDocumentModel(
                        id = pdfId,
                        appId = "appsc-group2",
                        subjectId = "s1",
                        title = "Keep Forever",
                        fileName = "keep.pdf",
                        pdfUrl = "https://learning-app-api.learning-academy.in/documents/pdf_documents/appsc-group2/keep.pdf",
                        storagePath = "pdf_documents/appsc-group2/keep.pdf"
                    )
                )
            )
            // Simulated transient empty sync
            SampleData.syncPdfDocumentsFromRemote(emptyList())
            assertTrue(SampleData.pdfDocumentsState.any { it.id == pdfId })
        } finally {
            SampleData.removePdfDocumentFromLocalState(pdfId)
        }
    }

    @Test
    fun cdnAssetUrl_isStablePermanentHttpsWithoutExpiringQueryParameters() {
        val url = CdnConfigManager.buildAssetUrl("apps/appsc-group2/media_assets/poster_12345.jpg")
        assertTrue(url.startsWith("https://"))
        assertTrue(url.endsWith("/apps/appsc-group2/media_assets/poster_12345.jpg"))
        assertFalse("CDN URL must not contain expiring signed query parameters", url.contains("?"))
    }
}
