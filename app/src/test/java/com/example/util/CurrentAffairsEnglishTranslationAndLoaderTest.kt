package com.example.util

import androidx.compose.ui.geometry.Offset
import com.example.AppApplication
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.TranslationWorkflowStatus
import com.example.ui.components.RAINBOW_LOADER_DOT_COUNT
import com.example.ui.components.RainbowLoaderSize
import com.example.ui.components.computeRainbowLoaderDots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class CurrentAffairsEnglishTranslationAndLoaderTest {

    @Test
    fun testRainbowLoaderDotComputation() {
        assertEquals(12, RAINBOW_LOADER_DOT_COUNT)
        val center = Offset(100f, 100f)
        val dots = computeRainbowLoaderDots(
            center = center,
            orbitRadius = 30f,
            baseDotRadius = 5f,
            rotationDegrees = 0f,
            pulseWavePhase = 0f
        )
        assertEquals(12, dots.size)
        // Verify dots have unique indices 0 to 11 and valid coordinates & colors
        dots.forEachIndexed { idx, dot ->
            assertEquals(idx, dot.index)
            assertTrue(dot.dotRadius > 0f)
            assertTrue(dot.glowRadius > dot.dotRadius)
        }
    }

    @Test
    fun testRainbowLoaderSizes() {
        assertEquals(24, RainbowLoaderSize.SMALL.containerSize.value.toInt())
        assertEquals(44, RainbowLoaderSize.MEDIUM.containerSize.value.toInt())
        assertEquals(68, RainbowLoaderSize.LARGE.containerSize.value.toInt())
    }

    @Test
    fun testLegacyMultiLanguageJsonRejection() {
        val legacyJson = """
            {
              "document_type": "universal_monthly_current_affairs",
              "schema_version": "2.0",
              "languages": ["en", "te", "hi", "ur"]
            }
        """.trimIndent()

        val reason = CurrentAffairsTranslationManager.detectLegacyMultiLanguageJsonReason(legacyJson)
        assertNotNull(reason)
        assertTrue(reason!!.contains("13-language universal JSON upload has been retired"))

        val validationRes = CurrentAffairsTranslationManager.validateAndParseEnglishCaJson(legacyJson, "October", "2026")
        assertTrue(validationRes.isFailure)
    }

    @Test
    fun testEnglishCaJsonParsingAndValidation() {
        val sampleJson = CurrentAffairsTranslationManager.getSampleEnglishCaJson("October", "2026")
        val parsedRes = CurrentAffairsTranslationManager.validateAndParseEnglishCaJson(sampleJson, "October", "2026")
        assertTrue(parsedRes.isSuccess)
        val preview = parsedRes.getOrNull()
        assertNotNull(preview)
        assertEquals("October", preview!!.month)
        assertEquals("2026", preview.year)
        assertTrue(preview.questions.isNotEmpty())

        val firstQ = preview.questions.first()
        assertEquals("English", firstQ.language)
        assertTrue(firstQ.isVerified)
        assertNotNull(firstQ.languages["en"])
        assertEquals(TranslationWorkflowStatus.APPROVED.code, firstQ.languages["en"]?.translationStatus)
    }

    @Test
    fun testStudentVisibilityGatingForCaTranslations() {
        val q = Question(
            id = "ca-test-q1",
            appId = "andhra-pradesh-appsc-group-2",
            subjectId = "subj-current-affairs",
            questionText = "Which state launched the digital skill passport?",
            options = mapOf("A" to "Andhra Pradesh", "B" to "Karnataka"),
            correctOption = "A",
            isVerified = true,
            languages = mapOf(
                "en" to LocalizedQuestionContent(
                    question = "Which state launched the digital skill passport?",
                    options = mapOf("A" to "Andhra Pradesh", "B" to "Karnataka"),
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code
                ),
                "te" to LocalizedQuestionContent(
                    question = "డిజిటల్ స్కిల్ పాస్‌పోర్ట్ ఏ రాష్ట్రం ప్రారంభించింది?",
                    options = mapOf("A" to "ఆంధ్రప్రదేశ్", "B" to "కర్ణాటక"),
                    isVerified = false,
                    translationStatus = TranslationWorkflowStatus.PENDING.code
                ),
                "ur" to LocalizedQuestionContent(
                    question = "rejected translation",
                    options = mapOf("A" to "a", "B" to "b"),
                    isVerified = false,
                    translationStatus = TranslationWorkflowStatus.REJECTED.code,
                    rejectionReason = "Incorrect translation"
                )
            )
        )

        // English is always approved for students
        assertTrue(CurrentAffairsTranslationManager.isTranslationApprovedForStudent(q, "en"))

        // Pending Telugu translation without admin verification must be hidden from students
        assertFalse(CurrentAffairsTranslationManager.isTranslationApprovedForStudent(q, "te"))

        // Rejected Urdu translation must be hidden from students
        assertFalse(CurrentAffairsTranslationManager.isTranslationApprovedForStudent(q, "ur"))

        // After Admin approves Telugu translation
        val verifiedQ = q.copy(
            languages = q.languages + ("te" to q.languages["te"]!!.copy(
                isVerified = true,
                translationStatus = TranslationWorkflowStatus.APPROVED.code
            ))
        )
        assertTrue(CurrentAffairsTranslationManager.isTranslationApprovedForStudent(verifiedQ, "te"))
    }

    @Test
    fun testUserProvidedArrayJsonStructure() {
        val userJson = """
            [
              {
                "question": "What is the total budgetary outlay approved for the Sagarmala 2.0 Scheme?",
                "options": {
                  "A": "₹5,400 crore",
                  "B": "₹8,872.85 crore",
                  "C": "₹10,000 crore",
                  "D": "₹12,500 crore"
                },
                "correct_answer": "B",
                "explanation": "The Union Cabinet approved Sagarmala 2.0 with a total budgetary outlay of ₹8,872.85 crore."
              },
              {
                "question": "India and which country formally launched the Energy Security Partnership in December 2026?",
                "options": {
                  "A": "France",
                  "B": "Japan",
                  "C": "United States",
                  "D": "Australia"
                },
                "correct_answer": "C",
                "explanation": "India and the United States formally launched the Energy Security Partnership."
              }
            ]
        """.trimIndent()

        val parsedRes = CurrentAffairsTranslationManager.validateAndParseEnglishCaJson(userJson, "December", "2026")
        assertTrue(parsedRes.isSuccess)
        val preview = parsedRes.getOrNull()
        assertNotNull(preview)
        assertEquals("December", preview!!.month)
        assertEquals("2026", preview.year)
        assertEquals(2, preview.questions.size)
        assertEquals("B", preview.questions[0].correctOption)
        assertEquals("C", preview.questions[1].correctOption)
        assertEquals("₹8,872.85 crore", preview.questions[0].options["B"])
    }
}
