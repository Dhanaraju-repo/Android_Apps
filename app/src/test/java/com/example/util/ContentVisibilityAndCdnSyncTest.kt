package com.example.util

import com.example.data.SampleData
import com.example.model.CdnUrlValidationResult
import com.example.model.PdfDocumentModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.model.WebUrlContentModel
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
class ContentVisibilityAndCdnSyncTest {

    @Before
    fun setUp() {
        CdnConfigManager.resetForTesting()
    }

    @After
    fun tearDown() {
        CdnConfigManager.resetForTesting()
        SampleData.subjectsState.removeAll { it.id.startsWith("test-vis-") }
        SampleData.questionsState.removeAll { it.id.startsWith("test-vis-") }
        SampleData.pdfDocumentsState.removeAll { it.id.startsWith("test-vis-") }
        SampleData.webUrlContentsState.removeAll { it.id.startsWith("test-vis-") }
        SampleData.invalidateQuestionIndex()
    }

    @Test
    fun cdnConfigRejectsSpaHostAndRewritesLegacyLearningAcademyAssetUrls() {
        val validation = CdnConfigManager.validateAndNormalizeCdnBaseUrl("https://learning-academy.in")
        assertTrue(validation is CdnUrlValidationResult.Invalid)

        val brokenUrl = "https://learning-academy.in/apps/andhra-pradesh-appsc-group-2/media_assets/poster_123.jpg"
        val resolved = CdnConfigManager.resolveImageUrl(brokenUrl)
        assertEquals(
            "https://app-cdn.learning-academy.in/apps/andhra-pradesh-appsc-group-2/media_assets/poster_123.jpg",
            resolved
        )

        val fallbacks = CdnConfigManager.buildFallbackCandidateUrls(brokenUrl)
        assertTrue(fallbacks.contains("https://app-cdn.learning-academy.in/apps/andhra-pradesh-appsc-group-2/media_assets/poster_123.jpg"))
        assertTrue(fallbacks.contains("https://pub-ee05aad5ae274a19848aa435db1bd1c7.r2.dev/apps/andhra-pradesh-appsc-group-2/media_assets/poster_123.jpg"))
    }

    @Test
    fun mergeRemoteSubjectsEnablesQuestionIndexingForNewlySyncedSubject() {
        val subjectId = "test-vis-subj-te"
        val unitId = "test-vis-unit-1"
        val topicId = "test-vis-topic-1"
        val qId = "test-vis-q-1"
        val appId = "andhra-pradesh-appsc-group-2"

        SampleData.questionsState.add(
            Question(
                id = qId,
                appId = appId,
                subjectId = subjectId,
                unitId = unitId,
                topicId = topicId,
                questionText = "Sample Indian History question?",
                options = mapOf("A" to "1", "B" to "2"),
                correctOption = "A",
                isActive = true,
                status = "published"
            )
        )
        SampleData.invalidateQuestionIndex()

        val remoteSubject = Subject(
            id = subjectId,
            appId = appId,
            name = "ఇండియన్ హిస్టరీ",
            units = listOf(
                UnitModel(
                    id = unitId,
                    appId = appId,
                    name = "Ancient History",
                    unitNumber = 1,
                    topics = listOf(TopicModel(id = topicId, appId = appId, name = "Indus Valley"))
                )
            )
        )
        SampleData.mergeRemoteSubjectsForApp(appId = appId, remoteSubjects = listOf(remoteSubject), preserveLocalDirty = true)
        SampleData.invalidateQuestionIndex()

        assertEquals(1, SampleData.getQuestionsCountForSubject(subjectId, appId))
        assertEquals(1, SampleData.getQuestionsCountForUnit(subjectId, unitId, appId))
        assertEquals(1, SampleData.getQuestionsCountForTopic(subjectId, unitId, topicId, appId))
    }

    @Test
    fun pdfAndUrlQueriesNormalizeAppIdAliases() {
        val canonical = "andhra-pradesh-appsc-group-2"
        val alias = "appsc-group2"
        val subjId = "test-vis-subj-alias"

        SampleData.pdfDocumentsState.add(
            PdfDocumentModel(
                id = "test-vis-pdf-1",
                appId = alias,
                subjectId = subjId,
                title = "History Notes",
                pdfUrl = "https://app-api.learning-academy.in/documents/pdf_documents/test.pdf",
                isPublished = true
            )
        )
        SampleData.webUrlContentsState.add(
            WebUrlContentModel(
                id = "test-vis-url-1",
                appId = alias,
                subjectId = subjId,
                title = "History Article",
                url = "https://example.com/history",
                isPublished = true
            )
        )

        assertEquals(1, SampleData.getPdfsForSubject(canonical, subjId).size)
        assertEquals(1, SampleData.getUrlsForSubject(canonical, subjId).size)
    }
}
