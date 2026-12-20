package com.example.util

import com.example.data.MultilingualSampleContentSeeder
import com.example.model.ExamNotificationType
import com.example.model.LocalizedNotificationContent
import com.example.model.LocalizedQuestionContent
import com.example.model.MigrationLegacyAppRecord
import com.example.model.Question
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class MultilingualExamManagerTest {

    @Before
    fun setUp() {
        MultilingualExamManager.replaceUnifiedExams(null, MultilingualExamManager.defaultUnifiedExams())
        MultilingualExamManager.setActiveExam(null, "APPSC_GROUP_2")
        MultilingualExamManager.setSelectedLanguage(null, "te", "APPSC_GROUP_2")
    }

    @Test
    fun instantLanguageSwitchPreservesQuestionIdAndResolvesStoredContent() {
        val sampleQuestions = MultilingualSampleContentSeeder.buildVerifiedMultilingualQuestions("APPSC_GROUP_2")
        val q = sampleQuestions.first { it.id == "APPSC_G2_00001" }

        val teluguView = MultilingualExamManager.resolveLocalizedMcq(q, "te")
        assertTrue(teluguView.isExactLanguageMatch)
        assertEquals("APPSC_G2_00001", teluguView.questionId)
        assertTrue(teluguView.questionText.contains("భారత రాజ్యాంగం"))
        assertEquals("26 జనవరి 1950", teluguView.options["B"])

        MultilingualExamManager.setSelectedLanguage(null, "en", "APPSC_GROUP_2")
        assertEquals("en", MultilingualExamManager.selectedLanguageCode.value)

        val englishView = MultilingualExamManager.resolveLocalizedMcq(q, "en")
        assertTrue(englishView.isExactLanguageMatch)
        assertEquals(teluguView.questionId, englishView.questionId)
        assertTrue(englishView.questionText.contains("Constitution of India"))
        assertEquals("26 January 1950", englishView.options["B"])
    }

    @Test
    fun publishGateBlocksWhenMotherLanguageIsMissing() {
        val apDsc = MultilingualExamManager.getExamById("AP_DSC")!!
        val incompleteQuestion = Question(
            id = "AP_DSC_TEST_01",
            appId = "AP_DSC",
            subjectId = "PEDAGOGY",
            questionText = "Which psychologist proposed the Theory of Cognitive Development?",
            options = mapOf("A" to "Piaget", "B" to "Skinner", "C" to "Pavlov", "D" to "Thorndike"),
            correctOption = "A",
            explanation = "Jean Piaget proposed the four stages of cognitive development.",
            isVerified = true,
            status = "published",
            languages = mapOf(
                "en" to LocalizedQuestionContent(
                    question = "Which psychologist proposed the Theory of Cognitive Development?",
                    options = mapOf("A" to "Piaget", "B" to "Skinner", "C" to "Pavlov", "D" to "Thorndike"),
                    explanation = "Jean Piaget proposed the four stages of cognitive development.",
                    isVerified = true
                )
            )
        )

        val result = MultilingualExamManager.validateQuestion(incompleteQuestion, apDsc)
        assertFalse("Must block publication when Telugu version is missing", result.isPublishable)
        assertTrue(result.missingLanguages.contains("te"))
        assertEquals("Telugu: Missing", result.languageStatuses.first { it.languageCode == "te" }.badgeText)
        assertEquals("English: Completed", result.languageStatuses.first { it.languageCode == "en" }.badgeText)
    }

    @Test
    fun jsonImportExportRoundtripPreservesSharedIdentityAndFlagsDuplicates() {
        val sscMts = MultilingualExamManager.getExamById("SSC_MTS")!!
        val seed = MultilingualSampleContentSeeder.buildVerifiedMultilingualQuestions("SSC_MTS")
            .filter { it.id.startsWith("SSC_MTS") }

        val exportedJson = MultilingualExamManager.exportQuestionsToMultilingualJson(seed)
        assertTrue(exportedJson.contains("\"question_id\""))
        assertTrue(exportedJson.contains("\"languages\""))
        assertTrue(exportedJson.contains("\"hi\""))
        assertTrue(exportedJson.contains("\"en\""))

        val importSummary = MultilingualExamManager.importQuestionsFromMultilingualJson(
            jsonString = exportedJson,
            examConfig = sscMts,
            existingQuestions = emptyList()
        )
        assertTrue(importSummary.parseErrors.isEmpty())
        assertEquals(seed.size, importSummary.importedQuestions.size)
        assertEquals(0, importSummary.blockedFromPublishCount)

        // Importing the same payload again against existing questions flags duplicates
        val dupSummary = MultilingualExamManager.importQuestionsFromMultilingualJson(
            jsonString = exportedJson,
            examConfig = sscMts,
            existingQuestions = importSummary.importedQuestions.map { it.copy(id = "${it.id}_EXISTING") }
        )
        assertEquals(seed.size, dupSummary.duplicateQuestionIds.size)
    }

    @Test
    fun safeConsolidationPairsCanonicalAppsMergesMcqsAndSupportsRollback() {
        val legacyRecords = listOf(
            MigrationLegacyAppRecord("andhra-pradesh-ap-dsc-en", "AP DSC", "English", "en", "com.independent.examapps.andhrapradesh.apdsc.en"),
            MigrationLegacyAppRecord("andhra-pradesh-ap-dsc-te", "AP DSC (Telugu)", "Telugu", "te", "com.independent.examapps.andhrapradesh.apdsc.te"),
            MigrationLegacyAppRecord("ambiguous-entry", "Mystery Exam", "English", "en", "com.example.mismatch")
        )

        val legacyQuestions = listOf(
            Question(
                id = "DSC_001_EN",
                appId = "andhra-pradesh-ap-dsc-en",
                subjectId = "SCIENCE",
                questionText = "What is the chemical formula of water?",
                options = mapOf("A" to "H2O", "B" to "CO2", "C" to "O2", "D" to "NaCl"),
                correctOption = "A",
                explanation = "Water consists of two hydrogen atoms and one oxygen atom."
            ),
            Question(
                id = "DSC_001_TE",
                appId = "andhra-pradesh-ap-dsc-te",
                subjectId = "SCIENCE",
                questionText = "నీటి రసాయన సూత్రం ఏమిటి?",
                options = mapOf("A" to "H2O", "B" to "CO2", "C" to "O2", "D" to "NaCl"),
                correctOption = "A",
                explanation = "నీటిలో రెండు హైడ్రోజన్ పరమాణువులు మరియు ఒక ఆక్సిజన్ పరమాణువు ఉంటాయి."
            )
        )

        var mergedQuestionsOut: List<Question> = emptyList()
        val initialExamCount = MultilingualExamManager.unifiedExams.value.size

        val (report, _) = ExamConsolidationMigrationEngine.executeSafeConsolidation(
            context = null,
            legacyRecords = legacyRecords,
            currentQuestions = legacyQuestions,
            applyToRuntimeState = true,
            onConsolidatedQuestionsReady = { mergedQuestionsOut = it }
        )

        assertEquals(3, report.totalLegacyAppsScanned)
        assertEquals(1, report.totalPairsConsolidated)
        assertEquals(1, report.totalSkippedAmbiguous)
        assertEquals(0, report.legacyRecordsDeleted)
        assertEquals(1, report.totalQuestionsMerged)
        assertEquals(1, mergedQuestionsOut.size)
        assertTrue(mergedQuestionsOut.first().languages.containsKey("en"))
        assertTrue(mergedQuestionsOut.first().languages.containsKey("te"))

        // Verify 1-click Rollback restores exact pre-migration state
        var restoredQuestions: List<Question> = emptyList()
        val rolledBack = ExamConsolidationMigrationEngine.rollbackToBackup(
            context = null,
            backupId = report.backupId,
            onRestoreQuestions = { restoredQuestions = it }
        )
        assertTrue(rolledBack)
        assertEquals(initialExamCount, MultilingualExamManager.unifiedExams.value.size)
        assertEquals(2, restoredQuestions.size)
    }

    @Test
    fun localizedNotificationResolvesSelectedLanguageWithEnglishFallback() {
        val notif = MultilingualExamManager.createLocalizedNotification(
            examId = "AP_DSC",
            notificationType = ExamNotificationType.HALL_TICKET_RELEASED,
            localizedContent = mapOf(
                "en" to LocalizedNotificationContent("Hall Ticket Out", "Check exam center"),
                "te" to LocalizedNotificationContent("హాల్ టికెట్ విడుదలైంది", "పరీక్షా కేంద్రాన్ని తనిఖీ చేయండి")
            )
        )

        assertEquals("హాల్ టికెట్ విడుదలైంది", MultilingualExamManager.resolveNotificationTitle(notif, "te"))
        assertEquals("Hall Ticket Out", MultilingualExamManager.resolveNotificationTitle(notif, "en"))
        assertEquals("Hall Ticket Out", MultilingualExamManager.resolveNotificationTitle(notif, "hi"))
    }

    @Test
    fun unverifiedTranslationIsHiddenFromUsersUntilAdminVerifies() {
        val q = Question(
            id = "Q_UNVERIFIED_TEST",
            appId = "APPSC_GROUP_2",
            subjectId = "GENERAL_KNOWLEDGE",
            questionText = "What is the capital of Andhra Pradesh?",
            options = mapOf("A" to "Amaravati", "B" to "Hyderabad", "C" to "Visakhapatnam", "D" to "Kurnool"),
            correctOption = "A",
            explanation = "Amaravati is the capital city.",
            isVerified = true,
            languages = mapOf(
                "en" to LocalizedQuestionContent(
                    question = "What is the capital of Andhra Pradesh?",
                    options = mapOf("A" to "Amaravati", "B" to "Hyderabad", "C" to "Visakhapatnam", "D" to "Kurnool"),
                    explanation = "Amaravati is the capital city.",
                    isVerified = true
                ),
                "te" to LocalizedQuestionContent(
                    question = "ఆంధ్రప్రదేశ్ రాజధాని ఏది?",
                    options = mapOf("A" to "అమరావతి", "B" to "హైదరాబాద్", "C" to "విశాఖపట్నం", "D" to "కర్నూలు"),
                    explanation = "అమరావతి రాజధాని నగరము.",
                    isVerified = false // UNVERIFIED DRAFT
                )
            )
        )

        // User requests Telugu translation, but it is unverified!
        val userTeluguView = MultilingualExamManager.resolveLocalizedMcq(q, "te", requireVerified = true)
        assertFalse("Unverified translation must NOT be an exact match for students", userTeluguView.isExactLanguageMatch)
        assertTrue("Student must receive notification of pending verification", userTeluguView.isPendingAdminVerification)
        assertEquals("English fallback text must be shown to students", "What is the capital of Andhra Pradesh?", userTeluguView.questionText)

        // Now Admin verifies the translation
        val verifiedTeluguContent = q.languages["te"]!!.copy(isVerified = true)
        val verifiedQ = q.copy(languages = q.languages + ("te" to verifiedTeluguContent))

        // Now student requests Telugu translation: it is verified!
        val verifiedStudentView = MultilingualExamManager.resolveLocalizedMcq(verifiedQ, "te", requireVerified = true)
        assertTrue("Verified translation must be visible to students", verifiedStudentView.isExactLanguageMatch)
        assertEquals("ఆంధ్రప్రదేశ్ రాజధాని ఏది?", verifiedStudentView.questionText)
        assertEquals("అమరావతి", verifiedStudentView.options["A"])
    }

    @Test
    fun uploadedEnglishQuestionAutomaticallyDraftsTargetLanguageForAdminVerification() {
        val englishOnlyQ = Question(
            id = "Q_ENGLISH_UPLOAD",
            appId = "APPSC_GROUP_2",
            subjectId = "POLITY",
            questionText = "Who appoints the Governor of a State in India?",
            options = mapOf("A" to "Prime Minister", "B" to "President", "C" to "Chief Minister", "D" to "Chief Justice"),
            correctOption = "B",
            explanation = "The Governor is appointed by the President of India.",
            isVerified = true
        )

        val preparedQ = MultilingualExamManager.ensureMultilingualDraftForUploadedQuestion(englishOnlyQ)

        // English must be verified
        val enContent = preparedQ.languages["en"]
        assertNotNull(enContent)
        assertTrue(enContent!!.isVerified)

        // Target language (Telugu for APPSC Group 2) must be drafted but UNVERIFIED until Admin reviews it
        val teContent = preparedQ.languages["te"]
        assertNotNull(teContent)
        assertFalse("Uploaded translation draft must be unverified until Admin reviews it", teContent!!.isVerified)
        assertTrue("Draft question text must be generated", teContent.question.isNotBlank())
    }
}
