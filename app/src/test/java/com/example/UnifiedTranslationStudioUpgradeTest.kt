package com.example

import com.example.data.SampleData
import com.example.model.AppTenantModel
import com.example.model.LocalizedQuestionContent
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMcqSetModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TerminologyGlossaryEntry
import com.example.model.TopicModel
import com.example.model.TranslationContentType
import com.example.model.TranslationJobItem
import com.example.model.TranslationJobStatus
import com.example.model.TranslationWorkflowStatus
import com.example.model.UnitModel
import com.example.model.WebUrlContentModel
import com.example.ui.screens.TranslationPaginationHelper
import com.example.util.CurrentAffairsTranslationManager
import com.example.util.EducationalTranslationEngine
import com.example.util.LanguagePolicyEngine
import com.example.util.MultilingualExamManager
import com.example.util.TranslationHistoryManager
import com.example.util.TranslationJobQueueManager
import com.example.util.TranslationMemoryAndGlossaryManager
import com.example.util.UrlArticleContentEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pure JVM end-to-end verification tests for the Learning Academy Unified AI Translation Studio Upgrade.
 */
class UnifiedTranslationStudioUpgradeTest {

    @Before
    fun setUp() {
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = null
        UrlArticleContentEngine.htmlFetcherOverride = null
        TranslationJobQueueManager.customItemExecutorOverride = null
        TranslationJobQueueManager.retryBackoffDelaysMs = listOf(0L, 0L)
        TranslationJobQueueManager.clearForTesting()
        TranslationMemoryAndGlossaryManager.clearForTesting(keepSeeds = false)
        TranslationHistoryManager.clearForTesting()
        MultilingualExamManager.replaceUnifiedExams(null, MultilingualExamManager.defaultUnifiedExams())
        MultilingualExamManager.setActiveExam(null, "APPSC_GROUP_2")
        SampleData.currentActiveAppId.value = "APPSC_GROUP_2"
    }

    @After
    fun tearDown() {
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = null
        UrlArticleContentEngine.htmlFetcherOverride = null
        TranslationJobQueueManager.customItemExecutorOverride = null
        TranslationJobQueueManager.clearForTesting()
        TranslationMemoryAndGlossaryManager.clearForTesting(keepSeeds = true)
        TranslationHistoryManager.clearForTesting()
        SampleData.questionsState.removeAll { it.id.startsWith("UTSU_") }
        SampleData.subjectsState.removeAll { it.id.startsWith("utsu_subj_") }
        SampleData.currentAffairsState.removeAll { it.id.startsWith("utsu_ca_") }
        SampleData.monthlyCurrentAffairsState.removeAll { it.id.startsWith("utsu_ca_ed_") }
        SampleData.webUrlContentsState.removeAll { it.id.startsWith("utsu_url_") }
    }

    @Test
    fun examWiseLanguagePolicy_strictTwoLanguagesStateAndCentralZeroUrdu() {
        assertTrue(LanguagePolicyEngine.isRemovedLegacyLanguage("ur"))
        assertEquals(listOf("en", "te"), LanguagePolicyEngine.resolveTwoLanguageCodes("APPSC_GROUP_2"))
        assertEquals(listOf("en", "te"), LanguagePolicyEngine.resolveTwoLanguageCodes("TSPSC_GROUP_2"))
        assertEquals(listOf("en", "hi"), LanguagePolicyEngine.resolveTwoLanguageCodes("SSC_CGL"))
        assertEquals(listOf("en", "hi"), LanguagePolicyEngine.resolveTwoLanguageCodes("RRB_NTPC"))

        val kaTenant = AppTenantModel(
            id = "kpsc-kas-custom",
            name = "KPSC KAS",
            shortName = "KPSC",
            category = "State Govt",
            examName = "KPSC KAS",
            region = "Karnataka"
        )
        assertEquals(listOf("en", "kn"), LanguagePolicyEngine.resolveTwoLanguageCodes(kaTenant.id, app = kaTenant))
    }

    @Test
    fun englishOnlyJsonUpload_andAutoTranslateQueue_preservesEnglishAndGatesStudentsUntilApproved() = runBlocking {
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = { text, targetLang ->
            if (targetLang == "te") Result.success("తెలుగు: $text") else Result.success("हिंदी: $text")
        }

        val json = """
            [
              {
                "id": "UTSU_Q1",
                "subjectId": "polity",
                "unitId": "u1",
                "topicId": "t1",
                "questionText": "Which Article guarantees Fundamental Rights in India?",
                "options": {
                  "A": "Part III",
                  "B": "Part IV",
                  "C": "Part V",
                  "D": "Part IX"
                },
                "correctOption": "A",
                "explanation": "Fundamental Rights are enshrined in Part III."
              }
            ]
        """.trimIndent()

        val examCfg = MultilingualExamManager.getActiveExam()
        val summary = MultilingualExamManager.importQuestionsFromMultilingualJson(json, examConfig = examCfg)
        assertEquals(1, summary.importedQuestions.size)
        val imported = summary.importedQuestions.first()
        SampleData.questionsState.add(imported)

        // Student should fall back cleanly to English while Telugu is not yet approved
        val studentBeforeApproval = MultilingualExamManager.resolveLocalizedMcq(
            question = imported,
            requestedLanguageCode = "te",
            requireVerified = true,
            bypassVisibilityCheck = true
        )
        assertEquals("en", studentBeforeApproval.resolvedLanguageCode)
        assertFalse(studentBeforeApproval.isVerified)

        // Enqueue and process background queue job
        val outcome = TranslationJobQueueManager.enqueueTranslationJob(
            examAppId = "APPSC_GROUP_2",
            contentType = TranslationContentType.MCQ,
            targetLang = "te",
            items = listOf(
                TranslationJobItem(
                    itemId = "UTSU_Q1",
                    contentType = TranslationContentType.MCQ.code,
                    titlePreview = imported.questionText
                )
            ),
            batchSize = 25,
            startImmediately = false
        )
        val doneJob = TranslationJobQueueManager.processJobSynchronously(outcome.job.jobId)
        assertNotNull(doneJob)
        assertEquals(TranslationJobStatus.COMPLETED.code, doneJob?.status)
        assertTrue(TranslationJobQueueManager.canPublishJobResults(outcome.job.jobId).first)

        val drafted = SampleData.questionsState.first { it.id == "UTSU_Q1" }
        assertEquals(TranslationWorkflowStatus.PENDING_VERIFICATION, drafted.languages["te"]?.resolvedStatus())

        // Still hidden from student until explicit Admin approval!
        val studentWhilePending = MultilingualExamManager.resolveLocalizedMcq(
            question = drafted,
            requestedLanguageCode = "te",
            requireVerified = true,
            bypassVisibilityCheck = true
        )
        assertEquals("en", studentWhilePending.resolvedLanguageCode)

        // Admin approves
        val approved = MultilingualExamManager.verifyTranslationForQuestion("UTSU_Q1", "te", verified = true)
        assertNotNull(approved)
        assertEquals(TranslationWorkflowStatus.APPROVED, approved?.languages?.get("te")?.resolvedStatus())

        val studentAfterApproval = MultilingualExamManager.resolveLocalizedMcq(
            question = approved!!,
            requestedLanguageCode = "te",
            requireVerified = true,
            bypassVisibilityCheck = true
        )
        assertEquals("te", studentAfterApproval.resolvedLanguageCode)
        assertTrue(studentAfterApproval.isVerified)
        assertEquals("A", approved.correctOption)
    }

    @Test
    fun translationMemoryAndGlossary_preserveFormulasMarkdownTablesAndEnforceTerms() = runBlocking {
        TranslationMemoryAndGlossaryManager.upsertGlossaryEntry(
            TerminologyGlossaryEntry(
                sourceTerm = "Supreme Court",
                targetLanguageCode = "te",
                targetTerm = "సుప్రీంకోర్టు",
                subjectScope = "POLITY"
            )
        )

        var remoteCalls = 0
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = { text, targetLang ->
            remoteCalls++
            if (targetLang == "te") {
                Result.success("అనువాదం: $text")
            } else {
                Result.success("अनुवाद: $text")
            }
        }

        val input = "What is the formula for water H2O?\n\n| Ion | Charge |\n|---|---|\n| Na+ | +1 |"
        val first = EducationalTranslationEngine.translateTextCheckedAsync(input, "te", subjectScope = "SCIENCE")
        assertTrue(first.isSuccess)
        assertTrue(first.translatedText.contains("H2O"))
        assertTrue(first.translatedText.contains("| Ion | Charge |"))
        assertTrue(first.translatedText.contains("| Na+ | +1 |"))
        val callsAfterFirst = remoteCalls

        // Second call with identical text hits Translation Memory without remote calls
        val second = EducationalTranslationEngine.translateTextCheckedAsync(input, "te", subjectScope = "SCIENCE")
        assertTrue(second.isSuccess)
        assertEquals(first.translatedText, second.translatedText)
        assertEquals(callsAfterFirst, remoteCalls)

        // Glossary post-enforcement replaces leftover English phrase deterministically
        val glossaryOut = TranslationMemoryAndGlossaryManager.applyGlossaryEnforcement(
            sourceText = "Power of Supreme Court",
            translatedText = "అధికారం Supreme Court ఉంది",
            targetLanguageCode = "te",
            subjectScope = "POLITY"
        )
        assertTrue(glossaryOut.contains("సుప్రీంకోర్టు"))
    }

    @Test
    fun paginationAndPageApproval_max25ItemsPerPageAcrossSyllabusAndCaMcqs() = runBlocking {
        val questions = (1..60).map { i ->
            Question(
                id = "UTSU_PG_$i",
                appId = "APPSC_GROUP_2",
                subjectId = "polity",
                unitId = "u1",
                topicId = "t1",
                questionText = "Question $i text",
                options = mapOf("A" to "Opt A$i", "B" to "Opt B$i", "C" to "Opt C$i", "D" to "Opt D$i"),
                correctOption = "A",
                explanation = "Explanation $i",
                languages = mapOf(
                    "en" to LocalizedQuestionContent(
                        question = "Question $i text",
                        options = mapOf("A" to "Opt A$i", "B" to "Opt B$i", "C" to "Opt C$i", "D" to "Opt D$i"),
                        explanation = "Explanation $i",
                        isVerified = true,
                        translationStatus = TranslationWorkflowStatus.APPROVED.code
                    ),
                    "te" to LocalizedQuestionContent(
                        question = "తెలుగు ప్రశ్న $i",
                        options = mapOf("A" to "ఎ$i", "B" to "బి$i", "C" to "సి$i", "D" to "డి$i"),
                        explanation = "వివరణ $i",
                        isVerified = false,
                        translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION.code
                    )
                )
            )
        }
        SampleData.questionsState.addAll(questions)

        assertEquals(3, TranslationPaginationHelper.totalPagesFor(questions.size))
        val page1 = TranslationPaginationHelper.slicePage(questions, 1)
        val page2 = TranslationPaginationHelper.slicePage(questions, 2)
        val page3 = TranslationPaginationHelper.slicePage(questions, 3)
        assertEquals(25, page1.size)
        assertEquals(25, page2.size)
        assertEquals(10, page3.size)

        // Approve only Page 1 (<=25)
        val approvedCount = MultilingualExamManager.approveQuestionsPage(page1.map { it.id }, "te")
        assertEquals(25, approvedCount)
        assertEquals(TranslationWorkflowStatus.APPROVED, SampleData.questionsState.first { it.id == "UTSU_PG_1" }.languages["te"]?.resolvedStatus())
        assertEquals(TranslationWorkflowStatus.PENDING_VERIFICATION, SampleData.questionsState.first { it.id == "UTSU_PG_26" }.languages["te"]?.resolvedStatus())
    }

    @Test
    fun syllabusNodes_translationApprovalAndStudentFallbackGate() = runBlocking {
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = { text, lang ->
            if (lang == "te") Result.success("తెలుగు: $text") else Result.success("हिंदी: $text")
        }

        val topic = TopicModel(id = "utsu_topic_1", name = "Preamble", subtitle = "Core values")
        val unit = UnitModel(id = "utsu_unit_1", unitNumber = 1, name = "Indian Constitution", topics = listOf(topic))
        val subject = Subject(id = "utsu_subj_1", appId = "APPSC_GROUP_2", name = "Indian Polity", units = listOf(unit))
        SampleData.subjectsState.add(subject)

        assertTrue(MultilingualExamManager.autoTranslateSyllabusNodeAndSave(TranslationContentType.SUBJECT, subject.id, "APPSC_GROUP_2", "te").isSuccess)
        assertTrue(MultilingualExamManager.autoTranslateSyllabusNodeAndSave(TranslationContentType.UNIT, unit.id, "APPSC_GROUP_2", "te").isSuccess)
        assertTrue(MultilingualExamManager.autoTranslateSyllabusNodeAndSave(TranslationContentType.TOPIC, topic.id, "APPSC_GROUP_2", "te").isSuccess)

        // Student sees English until Admin approves
        val draftSubject = SampleData.subjectsState.first { it.id == subject.id }
        assertEquals("Indian Polity", draftSubject.resolveLocalizedName("te", enforceApproval = true))

        assertTrue(MultilingualExamManager.approveSyllabusNodeTranslation(TranslationContentType.SUBJECT, subject.id, "APPSC_GROUP_2", "te").isSuccess)
        val approvedSubject = SampleData.subjectsState.first { it.id == subject.id }
        assertTrue(approvedSubject.resolveLocalizedName("te", enforceApproval = true).startsWith("తెలుగు:"))

        // Reject falls back to English
        assertTrue(MultilingualExamManager.rejectSyllabusNodeTranslation(TranslationContentType.SUBJECT, subject.id, "APPSC_GROUP_2", "te", "Fix term"))
        val rejectedSubject = SampleData.subjectsState.first { it.id == subject.id }
        assertEquals("Indian Polity", rejectedSubject.resolveLocalizedName("te", enforceApproval = true))
    }

    @Test
    fun caMcqsAndUrlArticles_isolatedPerExamApp_andPartialHtmlExtractionFlaggedExplicitly() = runBlocking {
        val qA = Question(
            id = "UTSU_CA_Q1",
            appId = "APPSC_GROUP_2",
            subjectId = "ca",
            unitId = "u1",
            topicId = "t1",
            questionText = "Which space mission launched?",
            options = mapOf("A" to "M1", "B" to "M2", "C" to "M3", "D" to "M4"),
            correctOption = "B",
            languages = mapOf(
                "en" to LocalizedQuestionContent(
                    question = "Which space mission launched?",
                    options = mapOf("A" to "M1", "B" to "M2", "C" to "M3", "D" to "M4"),
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code
                ),
                "te" to LocalizedQuestionContent(
                    question = "ఏ అంతరిక్ష ప్రయోగం జరిగింది?",
                    options = mapOf("A" to "ఎ1", "B" to "బి2", "C" to "సి3", "D" to "డి4"),
                    isVerified = false,
                    translationStatus = TranslationWorkflowStatus.PENDING_VERIFICATION.code
                )
            )
        )
        val editionA = MonthlyCurrentAffairsModel(
            id = "utsu_ca_ed_appsc",
            appId = "APPSC_GROUP_2",
            month = "January",
            year = "2026",
            title = "January 2026 Current Affairs",
            sets = listOf(MonthlyMcqSetModel(id = "s1", title = "Set 1", month = "January", year = "2026", questions = listOf(qA)))
        )
        val editionB = editionA.copy(id = "utsu_ca_ed_tspsc", appId = "TSPSC_GROUP_2")
        SampleData.monthlyCurrentAffairsState.addAll(listOf(editionA, editionB))

        val res = CurrentAffairsTranslationManager.approveQuestionTranslationForApp(
            appId = "APPSC_GROUP_2",
            editionId = "utsu_ca_ed_appsc",
            setId = "s1",
            questionId = "UTSU_CA_Q1",
            languageCode = "te",
            syncToCloud = false
        )
        assertTrue(res.isSuccess)
        val reloadedA = SampleData.monthlyCurrentAffairsState.first { it.id == "utsu_ca_ed_appsc" }.sets.first().questions.first()
        val reloadedB = SampleData.monthlyCurrentAffairsState.first { it.id == "utsu_ca_ed_tspsc" }.sets.first().questions.first()
        assertTrue(CurrentAffairsTranslationManager.isTranslationApprovedForStudent(reloadedA, "te"))
        assertFalse(CurrentAffairsTranslationManager.isTranslationApprovedForStudent(reloadedB, "te"))

        // HTML table & partial SPA extraction detection
        val htmlWithTable = """
            <html><head><title>RBI Monetary Report</title></head>
            <body><article>
            <h1>RBI Policy Summary</h1>
            <p>The committee kept rates steady.</p>
            <table><tr><th>Rate</th><th>Value</th></tr><tr><td>Repo</td><td>6.50%</td></tr></table>
            </article></body></html>
        """.trimIndent()
        val snap = UrlArticleContentEngine.extractArticleFromHtml("https://rbi.org.in/report", htmlWithTable)
        assertTrue(snap.markdownContent.contains("| Rate | Value |"))
        assertTrue(snap.markdownContent.contains("| Repo | 6.50% |"))
        assertFalse(snap.isPartialExtraction)

        val spaHtml = """<html><head><title>JS Portal</title></head><body><div id="root"></div><noscript>Please enable JavaScript</noscript></body></html>"""
        val spaSnap = UrlArticleContentEngine.extractArticleFromHtml("https://example.org/spa", spaHtml)
        assertTrue(spaSnap.isPartialExtraction)
        assertTrue(spaSnap.extractionWarning.isNotBlank())
    }

    @Test
    fun translationVersionHistory_restoreNonDestructiveAndQueuePauseResumeRetry() = runBlocking {
        val urlModel = WebUrlContentModel(
            id = "utsu_url_1",
            appId = "APPSC_GROUP_2",
            title = "Original English Headline",
            summary = "Short English summary.",
            content = "Full English body paragraph.",
            url = "https://example.org/news",
            normalizedUrl = "https://example.org/news",
            localizedTitles = mapOf("en" to "Original English Headline", "te" to "పాత తెలుగు శీర్షిక"),
            localizedContents = mapOf("en" to "Full English body paragraph.", "te" to "పాత తెలుగు వ్యాసం"),
            translationStatuses = mapOf("en" to "APPROVED", "te" to "PENDING_VERIFICATION")
        )
        SampleData.webUrlContentsState.add(urlModel)

        val v1 = TranslationHistoryManager.recordVersion(
            contentId = urlModel.id,
            contentType = TranslationContentType.URL_ARTICLE,
            examAppId = "APPSC_GROUP_2",
            targetLang = "te",
            titleOrQuestion = "పాత తెలుగు శీర్షిక",
            bodyContent = "పాత తెలుగు వ్యాసం",
            translationStatus = TranslationWorkflowStatus.APPROVED,
            approvalStatus = "APPROVED",
            changeSummary = "Initial approved version"
        )
        UrlArticleContentEngine.saveManualTranslationEditForWebUrl(
            context = null,
            urlModel = urlModel,
            languageCode = "te",
            title = "కొత్త సవరణ శీర్షిక",
            summary = "సారాంశం",
            content = "కొత్త వ్యాసం",
            isUniversalCa = false
        )
        assertTrue(TranslationHistoryManager.restoreVersion(v1).isSuccess)
        val restored = SampleData.webUrlContentsState.first { it.id == urlModel.id }
        assertEquals("Original English Headline", restored.title) // English intact!
        assertEquals("పాత తెలుగు శీర్షిక", restored.localizedTitles["te"])
        assertEquals(TranslationWorkflowStatus.PENDING_VERIFICATION, restored.resolvedTranslationStatus("te"))

        // Queue pause, duplicate guard, retry failed & publish guard
        var attempts = 0
        TranslationJobQueueManager.customItemExecutorOverride = { _, item ->
            attempts++
            if (attempts == 1 && item.itemId == "Q_RETRY") {
                Result.failure(IllegalStateException("Transient network error"))
            } else {
                Result.success(Unit)
            }
        }
        val retryItems = listOf(
            TranslationJobItem(
                itemId = "Q_RETRY",
                contentType = TranslationContentType.MCQ.code,
                titlePreview = "Retry test"
            )
        )
        val qOutcome = TranslationJobQueueManager.enqueueTranslationJob(
            examAppId = "APPSC_GROUP_2",
            contentType = TranslationContentType.MCQ,
            targetLang = "te",
            items = retryItems,
            batchSize = 10,
            startImmediately = false
        )
        // Duplicate active job returns existing job instead of duplicating
        val dupOutcome = TranslationJobQueueManager.enqueueTranslationJob(
            examAppId = "APPSC_GROUP_2",
            contentType = TranslationContentType.MCQ,
            targetLang = "te",
            items = retryItems,
            batchSize = 10,
            startImmediately = false
        )
        assertEquals(qOutcome.job.jobId, dupOutcome.job.jobId)
        assertTrue(dupOutcome.wasDuplicatePrevented)

        TranslationJobQueueManager.pauseJob(qOutcome.job.jobId)
        assertFalse(TranslationJobQueueManager.canPublishJobResults(qOutcome.job.jobId).first)
        TranslationJobQueueManager.resumeJob(qOutcome.job.jobId, startRunner = false)
        val finished = TranslationJobQueueManager.processJobSynchronously(qOutcome.job.jobId)
        assertEquals(TranslationJobStatus.COMPLETED.code, finished?.status)
        assertTrue(TranslationJobQueueManager.canPublishJobResults(qOutcome.job.jobId).first)
        assertTrue(attempts >= 2)
    }
}
