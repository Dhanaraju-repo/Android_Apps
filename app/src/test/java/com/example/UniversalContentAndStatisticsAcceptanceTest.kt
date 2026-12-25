package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.SampleData
import com.example.model.ContentLevel
import com.example.model.ExamContentSourceModel
import com.example.model.PdfDocumentModel
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.util.AdminSessionManager
import com.example.util.ContentStatisticsEngine
import com.example.util.DirectStudentNavigationTarget
import com.example.util.UnifiedFileDetector
import com.example.util.UnifiedUploadCoordinator
import com.example.util.UniversalCurrentAffairsManager
import com.example.util.UploadDestinationTarget
import com.example.util.UploadHistoryStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class UniversalContentAndStatisticsAcceptanceTest {

    private lateinit var context: Context

    private val testApp1Json = "test_app_1_json_model"
    private val testApp2Pdf = "test_app_2_pdf_model"
    private val testApp3Url = "test_app_3_url_model"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AdminSessionManager.setAdminLoggedIn(context, true)
        UploadHistoryStore.clear(context)
        cleanupAllTestApps()
    }

    @After
    fun tearDown() {
        cleanupAllTestApps()
        UploadHistoryStore.clear(context)
        AdminSessionManager.setAdminLoggedIn(context, false)
    }

    private fun cleanupAllTestApps() {
        val testApps = setOf(testApp1Json, testApp2Pdf, testApp3Url)
        SampleData.subjectsState.removeAll { it.appId in testApps }
        SampleData.questionsState.removeAll { it.appId in testApps }
        SampleData.pdfDocumentsState.removeAll { it.appId in testApps }
        SampleData.webUrlContentsState.removeAll { it.appId in testApps }
        testApps.forEach { appId ->
            SampleData.clearExamContentSourceModel(appId)
        }
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.removeAll {
            it.unitId == "oct_2026_test"
        }
        UniversalCurrentAffairsManager.currentAffairsPdfDocsState.removeAll {
            it.unitId == "oct_2026_test"
        }
        SampleData.invalidateQuestionIndex()
    }

    private fun seedHierarchyForApp(appId: String, prefix: String): Triple<Subject, UnitModel, TopicModel> {
        val topic1 = TopicModel(
            id = "${prefix}_topic_1",
            appId = appId,
            name = "Constitutional Framework",
            subtopics = listOf("Preamble", "Historical Background"),
            displayOrder = 1
        )
        val topic2 = TopicModel(
            id = "${prefix}_topic_2",
            appId = appId,
            name = "Fundamental Rights",
            subtopics = listOf("Right to Equality"),
            displayOrder = 2
        )
        val unit1 = UnitModel(
            id = "${prefix}_unit_1",
            appId = appId,
            unitNumber = 1,
            name = "Indian Constitution",
            topics = listOf(topic1, topic2),
            displayOrder = 1
        )
        val subject = Subject(
            id = "${prefix}_subj_1",
            appId = appId,
            name = "Indian Polity",
            category = "prelims",
            categories = listOf("prelims"),
            units = listOf(unit1),
            displayOrder = 1
        )
        SampleData.subjectsState.add(subject)
        return Triple(subject, unit1, topic1)
    }

    // =========================================================================
    // TEST APP 1 – JSON MODEL
    // =========================================================================

    @Test
    fun `test app 1 json model validates schema identifies hierarchy calculates stats and blocks pdf or url mixing`() = runBlocking {
        val (subject, unit, topic1) = seedHierarchyForApp(testApp1Json, "json_app")
        SampleData.setExamContentSourceModel(testApp1Json, ExamContentSourceModel.JSON)

        val target = UploadDestinationTarget(
            appId = testApp1Json,
            appName = "Test App 1 JSON",
            level = ContentLevel.TOPIC,
            subjectId = subject.id,
            subjectName = subject.name,
            unitId = unit.id,
            unitName = unit.name,
            topicId = topic1.id,
            topicName = topic1.name
        )

        // Upload 12 MCQs across 2 Sets and 3 Subtopics
        val jsonPayload = buildString {
            append("[")
            for (i in 1..12) {
                if (i > 1) append(",")
                val setName = if (i <= 6) "Set 1" else "Set 2"
                val subtopic = when (i % 3) {
                    1 -> "Preamble"
                    2 -> "Historical Background"
                    else -> "Salient Features"
                }
                append(
                    """
                    {
                      "id": "json_app_q_$i",
                      "question": "JSON Model Question #$i on $subtopic?",
                      "options": {"A": "Option A$i", "B": "Option B$i", "C": "Option C$i", "D": "Option D$i"},
                      "correctAnswer": "A",
                      "explanation": "Detailed explanation #$i",
                      "topic": "${topic1.name}",
                      "subtopic": "$subtopic",
                      "setName": "$setName"
                    }
                    """.trimIndent()
                )
            }
            append("]")
        }

        val inspection = UnifiedFileDetector.inspectCandidate(
            uriString = "content://test/polity_mcqs.json",
            fileName = "polity_mcqs.json",
            mimeType = "application/json",
            sizeBytes = jsonPayload.toByteArray().size.toLong(),
            headerBytes = jsonPayload.toByteArray(),
            textPayload = jsonPayload,
            target = target,
            existingQuestions = SampleData.questionsState,
            subjects = SampleData.subjectsState
        )
        assertTrue(inspection.isValid)

        // Automatic detection of Topics, Sets, Subtopics, and MCQs
        val extraction = ContentStatisticsEngine.extractJsonHierarchySummary(inspection)
        assertEquals(1, extraction.topicsCount)
        assertEquals(2, extraction.setsCount)
        assertEquals(3, extraction.subtopicsCount)
        assertEquals(12, extraction.mcqsCount)

        // Import JSON
        val importResult = UnifiedUploadCoordinator.importValidatedJson(context, inspection, target)
        assertTrue(importResult.isSuccess)

        // Hierarchical statistics across Topic, Unit, and Subject
        val topicStats = ContentStatisticsEngine.calculateTopicStats(testApp1Json, subject.id, unit, topic1)
        assertEquals(ExamContentSourceModel.JSON, topicStats.contentSourceModel)
        assertEquals(2, topicStats.setsCount)
        assertEquals(3, topicStats.subtopicsCount)
        assertEquals(12, topicStats.mcqsCount)

        val unitStats = ContentStatisticsEngine.calculateUnitStats(testApp1Json, subject.id, unit)
        assertEquals(2, unitStats.topicsCount)
        assertEquals(2, unitStats.setsCount)
        assertEquals(12, unitStats.mcqsCount)

        val subjectStats = ContentStatisticsEngine.calculateSubjectStats(testApp1Json, subject)
        assertEquals(1, subjectStats.unitsCount)
        assertEquals(2, subjectStats.topicsCount)
        assertEquals(2, subjectStats.setsCount)
        assertEquals(12, subjectStats.mcqsCount)

        // Top Statistics Dashboards match Card statistics
        val subjectDashboard = ContentStatisticsEngine.buildSubjectDashboardStats(subject, testApp1Json)
        assertEquals(listOf("Units" to "1", "Topics" to "2", "Sets" to "2", "MCQs" to "12"), subjectDashboard.map { it.label to it.value })

        val unitDashboard = ContentStatisticsEngine.buildUnitDashboardStats(subject, unit, testApp1Json)
        assertEquals(listOf("Topics" to "2", "Sets" to "2", "MCQs" to "12"), unitDashboard.map { it.label to it.value })

        val topicDashboard = ContentStatisticsEngine.buildTopicDashboardStats(subject, unit, topic1, testApp1Json)
        assertEquals(listOf("Sets" to "2", "Subtopics" to "3", "MCQs" to "12"), topicDashboard.map { it.label to it.value })

        // Direct navigation in JSON Model: Subject -> Units -> Topics -> Sets & Subtopics
        assertTrue(ContentStatisticsEngine.resolveSubjectCardNavigation(subject, testApp1Json) is DirectStudentNavigationTarget.NavigateToUnitsScreen)
        assertTrue(ContentStatisticsEngine.resolveUnitCardNavigation(subject, unit, testApp1Json) is DirectStudentNavigationTarget.NavigateToTopicsScreen)
        assertTrue(ContentStatisticsEngine.resolveTopicCardNavigation(subject, unit, topic1, testApp1Json) is DirectStudentNavigationTarget.NavigateToSetsAndSubtopicsScreen)

        // Exam-Wise Content Source Consistency: block PDF and Website URL in JSON Exam App
        val pdfAttempt = ContentStatisticsEngine.validateContentSourceForExam(testApp1Json, ExamContentSourceModel.PDF)
        assertTrue(pdfAttempt.isFailure)

        val urlAttempt = UnifiedUploadCoordinator.saveValidatedWebsiteUrl(
            context = context,
            target = target,
            rawUrl = "https://india.gov.in/constitution",
            title = "Constitution Portal"
        )
        assertTrue(urlAttempt.isFailure)
    }

    // =========================================================================
    // TEST APP 2 – PDF MODEL
    // =========================================================================

    @Test
    fun `test app 2 pdf model opens pdfs directly shows pdf-appropriate stats and blocks json or url mixing`() {
        val (subject, unit, topic1) = seedHierarchyForApp(testApp2Pdf, "pdf_app")
        SampleData.setExamContentSourceModel(testApp2Pdf, ExamContentSourceModel.PDF)

        // Upload a Topic-level PDF first
        val topicPdf = PdfDocumentModel(
            id = "pdf_app_topic_doc_1",
            appId = testApp2Pdf,
            subjectId = subject.id,
            unitId = unit.id,
            topicId = topic1.id,
            title = "Constitutional Framework Study Notes",
            fileName = "constitutional_framework.pdf",
            pdfUrl = "https://cdn.example.com/constitutional_framework.pdf",
            fileSizeBytes = 245_000L,
            isPublished = true
        )
        SampleData.savePdfDocument(topicPdf)

        // Verify PDF model statistics: never treat PDF count as MCQ count
        val subjectDashboard = ContentStatisticsEngine.buildSubjectDashboardStats(subject, testApp2Pdf)
        assertEquals(listOf("Units" to "1", "Topics" to "2"), subjectDashboard.map { it.label to it.value })

        val unitDashboard = ContentStatisticsEngine.buildUnitDashboardStats(subject, unit, testApp2Pdf)
        assertEquals(listOf("Topics" to "2"), unitDashboard.map { it.label to it.value })

        val topicDashboard = ContentStatisticsEngine.buildTopicDashboardStats(subject, unit, topic1, testApp2Pdf)
        assertEquals(listOf("Document" to "Ready", "PDF" to "1"), topicDashboard.map { it.label to it.value })

        // Verify Direct Navigation:
        // Subject (no subject-level PDF) -> Units Screen
        // Unit (no unit-level PDF) -> Topics Screen
        // Topic (has topic-level PDF) -> OpenPdfDirectly
        assertTrue(ContentStatisticsEngine.resolveSubjectCardNavigation(subject, testApp2Pdf) is DirectStudentNavigationTarget.NavigateToUnitsScreen)
        assertTrue(ContentStatisticsEngine.resolveUnitCardNavigation(subject, unit, testApp2Pdf) is DirectStudentNavigationTarget.NavigateToTopicsScreen)
        val topicNav = ContentStatisticsEngine.resolveTopicCardNavigation(subject, unit, topic1, testApp2Pdf)
        assertTrue(topicNav is DirectStudentNavigationTarget.OpenPdfDirectly)
        assertEquals("https://cdn.example.com/constitutional_framework.pdf", (topicNav as DirectStudentNavigationTarget.OpenPdfDirectly).pdf.pdfUrl)

        // Now upload Unit-level PDF and Subject-level PDF and verify direct opening from Unit & Subject cards
        val unitPdf = PdfDocumentModel(
            id = "pdf_app_unit_doc_1",
            appId = testApp2Pdf,
            subjectId = subject.id,
            unitId = unit.id,
            topicId = "",
            title = "Unit 1 Complete Handbook",
            fileName = "unit1_handbook.pdf",
            pdfUrl = "https://cdn.example.com/unit1_handbook.pdf",
            isPublished = true
        )
        SampleData.savePdfDocument(unitPdf)
        val unitNav = ContentStatisticsEngine.resolveUnitCardNavigation(subject, unit, testApp2Pdf)
        assertTrue(unitNav is DirectStudentNavigationTarget.OpenPdfDirectly)
        assertEquals("https://cdn.example.com/unit1_handbook.pdf", (unitNav as DirectStudentNavigationTarget.OpenPdfDirectly).pdf.pdfUrl)

        val subjectPdf = PdfDocumentModel(
            id = "pdf_app_subj_doc_1",
            appId = testApp2Pdf,
            subjectId = subject.id,
            unitId = "",
            topicId = "",
            title = "Indian Polity Master Compendium",
            fileName = "polity_compendium.pdf",
            pdfUrl = "https://cdn.example.com/polity_compendium.pdf",
            isPublished = true
        )
        SampleData.savePdfDocument(subjectPdf)
        val subjectNav = ContentStatisticsEngine.resolveSubjectCardNavigation(subject, testApp2Pdf)
        assertTrue(subjectNav is DirectStudentNavigationTarget.OpenPdfDirectly)
        assertEquals("https://cdn.example.com/polity_compendium.pdf", (subjectNav as DirectStudentNavigationTarget.OpenPdfDirectly).pdf.pdfUrl)

        // Attempting JSON or Website URL in PDF Model is rejected
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(testApp2Pdf, ExamContentSourceModel.JSON).isFailure)
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(testApp2Pdf, ExamContentSourceModel.URL).isFailure)
    }

    // =========================================================================
    // TEST APP 3 – WEBSITE URL MODEL
    // =========================================================================

    @Test
    fun `test app 3 website url model validates urls opens directly updates stats and supports controlled migration`() = runBlocking {
        val (subject, unit, topic1) = seedHierarchyForApp(testApp3Url, "url_app")
        SampleData.setExamContentSourceModel(testApp3Url, ExamContentSourceModel.URL)

        // Malicious or invalid URLs must be rejected
        assertFalse(ContentStatisticsEngine.validateWebsiteUrl("javascript:alert(1)").isValid)
        assertFalse(ContentStatisticsEngine.validateWebsiteUrl("data:text/html,<script>alert(1)</script>").isValid)
        assertFalse(ContentStatisticsEngine.validateWebsiteUrl("file:///data/data/com.example/secrets.json").isValid)
        assertFalse(ContentStatisticsEngine.validateWebsiteUrl("https://admin:password@legislative.gov.in").isValid)

        // Valid HTTPS URL at Topic level
        val topicTarget = UploadDestinationTarget(
            appId = testApp3Url,
            appName = "Test App 3 URL",
            level = ContentLevel.TOPIC,
            subjectId = subject.id,
            subjectName = subject.name,
            unitId = unit.id,
            unitName = unit.name,
            topicId = topic1.id,
            topicName = topic1.name
        )
        val saveResult = UnifiedUploadCoordinator.saveValidatedWebsiteUrl(
            context = context,
            target = topicTarget,
            rawUrl = "https://legislative.gov.in/constitution-of-india/",
            title = "Official Constitution Portal"
        )
        assertTrue(saveResult.isSuccess)
        val savedTopicUrl = saveResult.getOrNull()
        assertNotNull(savedTopicUrl)
        assertEquals("legislative.gov.in", savedTopicUrl!!.sourceHost)

        // Verify URL Model statistics: never invent MCQs, Sets, or Subtopics
        val subjectDashboard = ContentStatisticsEngine.buildSubjectDashboardStats(subject, testApp3Url)
        assertEquals(listOf("Units" to "1", "Topics" to "2"), subjectDashboard.map { it.label to it.value })

        val unitDashboard = ContentStatisticsEngine.buildUnitDashboardStats(subject, unit, testApp3Url)
        assertEquals(listOf("Topics" to "2"), unitDashboard.map { it.label to it.value })

        val topicDashboard = ContentStatisticsEngine.buildTopicDashboardStats(subject, unit, topic1, testApp3Url)
        assertEquals("Web URL" to "Active", topicDashboard[0].label to topicDashboard[0].value)
        assertEquals("Resource", topicDashboard[1].label)

        // Direct navigation when clicking Topic card in URL Model
        val topicNav = ContentStatisticsEngine.resolveTopicCardNavigation(subject, unit, topic1, testApp3Url)
        assertTrue(topicNav is DirectStudentNavigationTarget.OpenWebsiteUrlDirectly)
        val urlTarget = (topicNav as DirectStudentNavigationTarget.OpenWebsiteUrlDirectly).urlContent
        assertEquals("https://legislative.gov.in/constitution-of-india/", urlTarget.url)

        // Verify safe external URL intent launch
        val opened = ContentStatisticsEngine.openExternalUrlSafely(context, urlTarget.url)
        assertTrue(opened)
        val startedIntent = shadowOf(ApplicationProvider.getApplicationContext<AppApplication>()).nextStartedActivity
        assertNotNull(startedIntent)
        assertEquals(Intent.ACTION_VIEW, startedIntent.action)
        assertEquals("https://legislative.gov.in/constitution-of-india/", startedIntent.dataString)

        // Verify Unit-level and Subject-level Website URL direct navigation
        val unitTarget = UploadDestinationTarget(
            appId = testApp3Url,
            appName = "Test App 3 URL",
            level = ContentLevel.UNIT,
            subjectId = subject.id,
            subjectName = subject.name,
            unitId = unit.id,
            unitName = unit.name
        )
        assertTrue(
            UnifiedUploadCoordinator.saveValidatedWebsiteUrl(
                context = context,
                target = unitTarget,
                rawUrl = "https://india.gov.in/my-government/constitution-india",
                title = "Unit 1 Portal"
            ).isSuccess
        )
        assertTrue(ContentStatisticsEngine.resolveUnitCardNavigation(subject, unit, testApp3Url) is DirectStudentNavigationTarget.OpenWebsiteUrlDirectly)

        val subjectTarget = UploadDestinationTarget(
            appId = testApp3Url,
            appName = "Test App 3 URL",
            level = ContentLevel.SUBJECT,
            subjectId = subject.id,
            subjectName = subject.name
        )
        assertTrue(
            UnifiedUploadCoordinator.saveValidatedWebsiteUrl(
                context = context,
                target = subjectTarget,
                rawUrl = "https://knowindia.india.gov.in/",
                title = "Subject Portal"
            ).isSuccess
        )
        assertTrue(ContentStatisticsEngine.resolveSubjectCardNavigation(subject, testApp3Url) is DirectStudentNavigationTarget.OpenWebsiteUrlDirectly)

        // Controlled migration: changing URL Model to JSON Model without confirmation is rejected
        val unconfirmedMigration = ContentStatisticsEngine.migrateExamContentSourceModel(
            appId = testApp3Url,
            targetModel = ExamContentSourceModel.JSON,
            confirmClearExistingContent = false
        )
        assertFalse(unconfirmedMigration.migratedSuccess)
        assertTrue(unconfirmedMigration.requiresConfirmation)
        assertEquals(3, unconfirmedMigration.existingUrlsCount)

        // Controlled migration with explicit confirmation clears old URLs and switches model to JSON
        val confirmedMigration = ContentStatisticsEngine.migrateExamContentSourceModel(
            appId = testApp3Url,
            targetModel = ExamContentSourceModel.JSON,
            confirmClearExistingContent = true
        )
        assertTrue(confirmedMigration.migratedSuccess)
        assertEquals(ExamContentSourceModel.JSON, ContentStatisticsEngine.getExamContentSourceModel(testApp3Url))
        assertEquals(0, SampleData.getUrlsForSubject(testApp3Url, subject.id, includeUnpublished = true).size)
    }

    // =========================================================================
    // TEST APP 4 – CURRENT AFFAIRS (INDEPENDENT JSON, PDF, AND URL ACROSS ALL APPS)
    // =========================================================================

    @Test
    fun `test app 4 current affairs independently supports json pdf and website urls regardless of exam app content model`() {
        // Lock Test App 1 to JSON, Test App 2 to PDF, Test App 3 to URL
        SampleData.setExamContentSourceModel(testApp1Json, ExamContentSourceModel.JSON)
        SampleData.setExamContentSourceModel(testApp2Pdf, ExamContentSourceModel.PDF)
        SampleData.setExamContentSourceModel(testApp3Url, ExamContentSourceModel.URL)

        // 1. Save a Current Affairs Website URL globally across all apps
        val caUrlResult = UniversalCurrentAffairsManager.saveCurrentAffairsWebsiteUrl(
            appId = "ALL",
            monthId = "oct_2026_test",
            title = "PIB Daily Releases",
            rawUrl = "https://pib.gov.in/indexd.aspx"
        )
        assertTrue(caUrlResult.isSuccess)
        val savedCaUrl = caUrlResult.getOrNull()!!

        // 2. Save a Current Affairs PDF globally across all apps
        val caPdfResult = UniversalCurrentAffairsManager.saveCurrentAffairsPdfDocument(
            appId = "ALL",
            monthId = "oct_2026_test",
            title = "Monthly Current Affairs Digest PDF",
            fileName = "ca_digest.pdf",
            pdfUrl = "https://cdn.example.com/ca_digest.pdf"
        )
        assertTrue(caPdfResult.isSuccess)
        val savedCaPdf = caPdfResult.getOrNull()!!

        // 3. Verify Current Affairs validation allows all 3 content types even on locked apps
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(testApp1Json, ExamContentSourceModel.PDF, isCurrentAffairs = true).isSuccess)
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(testApp1Json, ExamContentSourceModel.URL, isCurrentAffairs = true).isSuccess)
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(testApp2Pdf, ExamContentSourceModel.JSON, isCurrentAffairs = true).isSuccess)
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(testApp2Pdf, ExamContentSourceModel.URL, isCurrentAffairs = true).isSuccess)
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(testApp3Url, ExamContentSourceModel.JSON, isCurrentAffairs = true).isSuccess)
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(testApp3Url, ExamContentSourceModel.PDF, isCurrentAffairs = true).isSuccess)

        // 4. Verify all 3 Exam Apps receive the Current Affairs Website URL and PDF without changing their syllabus source models
        for (appId in listOf(testApp1Json, testApp2Pdf, testApp3Url)) {
            val urlsForApp = UniversalCurrentAffairsManager.getCurrentAffairsWebsiteUrlsForApp(appId)
            assertTrue(urlsForApp.any { it.id == savedCaUrl.id })

            val pdfsForApp = UniversalCurrentAffairsManager.getCurrentAffairsPdfsForApp(appId)
            assertTrue(pdfsForApp.any { it.id == savedCaPdf.id })
        }

        // Regular syllabus models remain strictly enforced
        assertEquals(ExamContentSourceModel.JSON, ContentStatisticsEngine.getExamContentSourceModel(testApp1Json))
        assertEquals(ExamContentSourceModel.PDF, ContentStatisticsEngine.getExamContentSourceModel(testApp2Pdf))
        assertEquals(ExamContentSourceModel.URL, ContentStatisticsEngine.getExamContentSourceModel(testApp3Url))
    }
}
