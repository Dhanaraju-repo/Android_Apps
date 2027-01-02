package com.example.util

import com.example.data.ExamAppsData
import com.example.data.SampleData
import com.example.model.CardImageConfigModel
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import org.junit.Assert.*
import org.junit.Test

/**
 * Verifies:
 * 1. Image-only Subject, Unit, Topic, and Image Cards statistics tracking & reactive revisions.
 * 2. English primary language + respective mother tongue secondary language across all exams/apps.
 * 3. Admin translation persistence, signature bump, bilingual resolution, and Google Translate JSON parser.
 */
class AdminUpdatesVerificationTest {

    @Test
    fun allUnifiedExamsAndAllAppsHaveEnglishPrimaryAndMotherTongueSecondary() {
        val unifiedExams = MultilingualExamManager.defaultUnifiedExams()
        assertTrue("Unified exam list should not be empty", unifiedExams.isNotEmpty())
        unifiedExams.forEach { exam ->
            assertEquals(
                "Exam ${exam.examId} must have English as defaultLanguage",
                "en",
                exam.defaultLanguage
            )
            assertEquals(
                "Exam ${exam.examId} must list English first",
                "en",
                exam.supportedLanguages.firstOrNull()
            )
            assertTrue(
                "Exam ${exam.examId} must include a secondary mother tongue",
                exam.supportedLanguages.size >= 2 && exam.supportedLanguages[1] != "en"
            )
        }

        val allApps = ExamAppsData.allExams
        assertTrue("ExamAppsData should have generated apps", allApps.isNotEmpty())
        allApps.forEach { app ->
            assertEquals("App ${app.id} primaryLanguage must be English", "English", app.primaryLanguage)
            assertEquals("App ${app.id} languageCode must be en", "en", app.languageCode)
            assertEquals("App ${app.id} supportedLanguages must start with en", "en", app.supportedLanguages.firstOrNull())
            assertTrue(
                "App ${app.id} must pair English with its mother tongue",
                app.supportedLanguages.size >= 2 && app.supportedLanguages[1] != "en"
            )
        }
    }

    @Test
    fun imageOnlySubjectAndHierarchyImagesAreCountedInStatistics() {
        val appId = "test-stats-app-${System.currentTimeMillis()}"
        val imgTopic = TopicModel(
            id = "t_img_1",
            name = "Image Topic",
            imageUrl = "https://cdn.example.com/topic1.png"
        )
        val imgUnit = UnitModel(
            id = "u_img_1",
            name = "Image Unit",
            imageUrl = "https://cdn.example.com/unit1.png",
            topics = listOf(imgTopic)
        )
        val imageOnlySubject = Subject(
            id = "s_img_only",
            appId = appId,
            name = "", // image-only subject card!
            imageUrl = "https://cdn.example.com/subject1.png",
            units = listOf(imgUnit)
        )

        assertFalse(
            "Image-only subject card must NOT be excluded from subject count",
            SampleData.isExcludedFromSubjectCount(imageOnlySubject)
        )

        val promoCard = CardImageConfigModel(
            id = "ci_stats_test_${System.currentTimeMillis()}",
            cardType = "CURRENT_AFFAIRS",
            cardTitle = "CA Banner",
            imageUrl = "https://cdn.example.com/ca_banner.png",
            mappedAppIds = listOf(appId)
        )
        SampleData.addCardImage(promoCard)
        try {
            val metrics = SampleData.calculateContentDashboardMetrics(
                subjects = listOf(imageOnlySubject),
                questions = emptyList(),
                monthlyCurrentAffairs = emptyList(),
                currentAffairsItems = emptyList(),
                appId = appId
            )

            assertEquals(1, metrics.totalSubjects)
            assertEquals(1, metrics.totalUnits)
            assertEquals(1, metrics.totalTopics)
            assertEquals(1, metrics.subjectsWithImages)
            assertEquals(1, metrics.unitsWithImages)
            assertEquals(1, metrics.topicsWithImages)
            assertTrue("totalImageCards should count uploaded promo card images", metrics.totalImageCards >= 1)
            val combinedImageCards = metrics.totalImageCards + metrics.subjectsWithImages + metrics.unitsWithImages + metrics.topicsWithImages
            assertTrue("Combined image cards should include subject, unit, topic, and promo images", combinedImageCards >= 4)
        } finally {
            SampleData.deleteCardImage(promoCard.id)
        }
    }

    @Test
    fun cardImageMutationsIncrementReactiveRevision() {
        val beforeCardRev = SampleData.cardImagesUpdateRevision.intValue
        val testImg = CardImageConfigModel(
            id = "ci_test_${System.currentTimeMillis()}",
            cardType = "CURRENT_AFFAIRS",
            cardTitle = "Banner",
            imageUrl = "https://cdn.example.com/banner.png",
            mappedAppIds = listOf("test-stats-app")
        )
        SampleData.addCardImage(testImg)
        assertTrue(
            "Adding CardImageConfigModel should bump cardImagesUpdateRevision",
            SampleData.cardImagesUpdateRevision.intValue > beforeCardRev
        )
        SampleData.deleteCardImage(testImg.id)
    }

    @Test
    fun adminManualTranslationSavesAndResolvesInBothLanguages() {
        val qId = "TEST_BILINGUAL_${System.currentTimeMillis()}"
        val englishQ = Question(
            id = qId,
            appId = "APPSC_GROUP_2",
            subjectId = "POLITY",
            questionText = "What is the capital of India?",
            options = mapOf("A" to "New Delhi", "B" to "Mumbai", "C" to "Chennai", "D" to "Kolkata"),
            correctOption = "A",
            explanation = "New Delhi is the capital of India.",
            languages = mapOf(
                "en" to LocalizedQuestionContent(
                    question = "What is the capital of India?",
                    options = mapOf("A" to "New Delhi", "B" to "Mumbai", "C" to "Chennai", "D" to "Kolkata"),
                    explanation = "New Delhi is the capital of India.",
                    isVerified = true
                )
            )
        )
        SampleData.updateQuestion(englishQ)
        val sigBefore = SampleData.activeQuestionSignature()

        val teluguContent = LocalizedQuestionContent(
            question = "భారతదేశ రాజధాని ఏది?",
            options = mapOf("A" to "న్యూఢిల్లీ", "B" to "ముంబై", "C" to "చెన్నై", "D" to "కోల్‌కతా"),
            explanation = "న్యూఢిల్లీ భారతదేశ రాజధాని.",
            isVerified = true
        )
        val saved = MultilingualExamManager.verifyTranslationForQuestion(
            questionId = qId,
            languageCode = "te",
            verified = true,
            updatedContent = teluguContent
        )
        assertNotNull("verifyTranslationForQuestion should return updated question", saved)
        assertTrue("Updating translation must bump activeQuestionSignature", SampleData.activeQuestionSignature() > sigBefore)

        val stored = SampleData.questionsState.first { it.id == qId }
        val enResolved = MultilingualExamManager.resolveLocalizedMcq(stored, "en")
        val teResolved = MultilingualExamManager.resolveLocalizedMcq(stored, "te")

        assertEquals("What is the capital of India?", enResolved.questionText)
        assertEquals("భారతదేశ రాజధాని ఏది?", teResolved.questionText)
        assertEquals("న్యూఢిల్లీ", teResolved.options["A"])

        // Cleanup
        SampleData.questionsState.removeAll { it.id == qId }
    }

    @Test
    fun googleTranslateJsonParserConcatenatesMultiSegmentResponses() {
        val samplePayload = """[[["భారతదేశ రాజధాని ఏది? ","What is the capital of India? ",null,null,1],["ఇది ముఖ్యమైన ప్రశ్న.","This is an important question.",null,null,1]],null,"en"]"""
        val parsed = EducationalTranslationEngine.parseGoogleTranslateResponse(samplePayload)
        assertEquals("భారతదేశ రాజధాని ఏది? ఇది ముఖ్యమైన ప్రశ్న.", parsed)
    }
}
