package com.example.util

import com.example.model.ExamContentSourceModel
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiFormatContentVisibilityTest {

    @Test
    fun allEightCombinations_produceExactCodesVisibleFormatsAndTabs() {
        val expected = listOf(
            Triple(true, true, true) to ("111" to listOf(LearningContentFormat.MCQ, LearningContentFormat.THEORY, LearningContentFormat.PDF)),
            Triple(true, true, false) to ("110" to listOf(LearningContentFormat.MCQ, LearningContentFormat.THEORY)),
            Triple(true, false, true) to ("101" to listOf(LearningContentFormat.MCQ, LearningContentFormat.PDF)),
            Triple(false, true, true) to ("011" to listOf(LearningContentFormat.THEORY, LearningContentFormat.PDF)),
            Triple(true, false, false) to ("100" to listOf(LearningContentFormat.MCQ)),
            Triple(false, true, false) to ("010" to listOf(LearningContentFormat.THEORY)),
            Triple(false, false, true) to ("001" to listOf(LearningContentFormat.PDF)),
            Triple(false, false, false) to ("000" to emptyList())
        )

        assertEquals(expected.map { it.first }, ContentVisibilityResolver.allEightCombinations)

        for ((combo, expectation) in expected) {
            val (showMcq, showTheory, showPdf) = combo
            val (expectedCode, expectedFormats) = expectation

            val resolved = ContentVisibilityResolver.resolve(
                showMcq = showMcq,
                showTheory = showTheory,
                showPdf = showPdf,
                mcqPublished = true,
                theoryPublished = true,
                pdfPublished = true,
                mcqCount = 10,
                theoryCount = 2,
                pdfCount = 1
            )

            assertEquals("Code mismatch for $combo", expectedCode, resolved.combinationCode())
            assertEquals("Visible formats mismatch for $combo", expectedFormats, resolved.visibleFormats)
            assertEquals(expectedFormats.isNotEmpty(), resolved.hasAnyVisibleContent)
            assertEquals(expectedCode == "000", resolved.areAllFormatsDisabled)

            val tabs = resolved.visibleTabs(hasSubtopics = true)
            assertEquals(showMcq, "SETS" in tabs)
            assertEquals(showMcq, "SUBTOPICS" in tabs)
            assertEquals(showTheory, "THEORY" in tabs)
            assertEquals(showPdf, "PDF" in tabs)
            if (expectedCode == "000") {
                assertTrue("All-hidden state must never inject fallback tabs", tabs.isEmpty())
                assertTrue(resolved.unavailableMessage().contains("hidden", ignoreCase = true))
            }
        }
    }

    @Test
    fun visibilityPublishAndAvailability_areStrictlyDecoupled() {
        val enabledButDraft = ContentVisibilityResolver.resolve(
            showMcq = true,
            showTheory = true,
            showPdf = true,
            mcqPublished = false,
            theoryPublished = true,
            pdfPublished = true,
            mcqCount = 5,
            theoryCount = 1,
            pdfCount = 0
        )

        // MCQ: enabled + has content, but draft -> hidden
        assertTrue(enabledButDraft.mcq.isEnabled)
        assertFalse(enabledButDraft.mcq.isPublished)
        assertTrue(enabledButDraft.mcq.hasContent)
        assertFalse(enabledButDraft.mcq.isVisibleToStudents)

        // Theory: enabled + published + has content -> visible
        assertTrue(enabledButDraft.theory.isVisibleToStudents)

        // PDF: enabled + published, but empty -> hidden
        assertTrue(enabledButDraft.pdf.isEnabled)
        assertTrue(enabledButDraft.pdf.isPublished)
        assertFalse(enabledButDraft.pdf.hasContent)
        assertFalse(enabledButDraft.pdf.isVisibleToStudents)

        // Only THEORY tab should appear
        assertEquals(listOf("THEORY"), enabledButDraft.visibleTabs(hasSubtopics = false))

        // Disabled + published + has content -> hidden
        val disabledButPublished = ContentVisibilityResolver.resolve(
            showMcq = false,
            showTheory = false,
            showPdf = false,
            mcqPublished = true,
            theoryPublished = true,
            pdfPublished = true,
            mcqCount = 5,
            theoryCount = 2,
            pdfCount = 3
        )
        assertTrue(disabledButPublished.visibleFormats.isEmpty())
        assertTrue(disabledButPublished.visibleTabs(hasSubtopics = true).isEmpty())

        // All enabled, draft has content, nothing visible -> draft message
        val draftOnly = ContentVisibilityResolver.resolve(
            showMcq = true,
            showTheory = true,
            showPdf = true,
            mcqPublished = false,
            theoryPublished = true,
            pdfPublished = true,
            mcqCount = 5,
            theoryCount = 0,
            pdfCount = 0
        )
        assertTrue(draftOnly.unavailableMessage().contains("draft", ignoreCase = true))
    }

    @Test
    fun hierarchyInheritance_subjectAndUnitRestrictTopicWithoutMutatingTopicFlags() {
        val topic = TopicModel(
            id = "t1",
            name = "Polity Topic",
            showMcq = true,
            showTheory = true,
            showPdf = true,
            mcqPublished = true,
            theoryPublished = true,
            pdfPublished = true,
            theoryContent = "Structured Mains theory notes"
        )
        val unitHiddenTheory = UnitModel(
            id = "u1",
            name = "Unit 1",
            showTheory = false,
            topics = listOf(topic)
        )
        val subjectDraftPdf = Subject(
            id = "s1",
            name = "Indian Polity",
            pdfPublished = false,
            units = listOf(unitHiddenTheory)
        )

        val resolved = ContentVisibilityResolver.resolveForTopic(
            subject = subjectDraftPdf,
            unit = unitHiddenTheory,
            topic = topic,
            mcqCount = 12,
            theoryUrlCount = 1,
            pdfCount = 2
        )

        assertTrue(resolved.mcq.isVisibleToStudents)
        assertFalse(resolved.theory.isEnabled)
        assertFalse(resolved.theory.isVisibleToStudents)
        assertTrue(resolved.pdf.isEnabled)
        assertFalse(resolved.pdf.isPublished)
        assertFalse(resolved.pdf.isVisibleToStudents)
        assertEquals(listOf(LearningContentFormat.MCQ), resolved.visibleFormats)

        // Original topic flags remain untouched
        assertTrue(topic.showTheory)
        assertTrue(topic.pdfPublished)
    }

    @Test
    fun canAccessFormat_blocksStudentsForHiddenOrDraftAndAllowsAdmins() {
        val subject = Subject(
            id = "s1",
            name = "Economy",
            showPdf = false
        )
        val unit = UnitModel(
            id = "u1",
            name = "Unit 1",
            theoryPublished = false
        )
        val topic = TopicModel(
            id = "t1",
            name = "GDP",
            showMcq = true,
            mcqPublished = true
        )

        // Student blocked for hidden PDF, draft Theory unit, and draft item
        assertFalse(ContentVisibilityResolver.canAccessFormat(false, subject, unit, topic, LearningContentFormat.PDF, itemPublished = true))
        assertFalse(ContentVisibilityResolver.canAccessFormat(false, subject, unit, topic, LearningContentFormat.THEORY, itemPublished = true))
        assertFalse(ContentVisibilityResolver.canAccessFormat(false, subject, unit, topic, LearningContentFormat.MCQ, itemPublished = false))
        assertTrue(ContentVisibilityResolver.canAccessFormat(false, subject, unit, topic, LearningContentFormat.MCQ, itemPublished = true))

        // Admin can preview every format and draft state
        assertTrue(ContentVisibilityResolver.canAccessFormat(true, subject, unit, topic, LearningContentFormat.PDF, itemPublished = false))
        assertTrue(ContentVisibilityResolver.canAccessFormat(true, subject, unit, topic, LearningContentFormat.THEORY, itemPublished = false))
        assertTrue(ContentVisibilityResolver.canAccessFormat(true, subject, unit, topic, LearningContentFormat.MCQ, itemPublished = false))
    }

    @Test
    fun resolveLocalizedTheoryText_returnsMotherTongueOrFallsBackToEnglish() {
        val localized = mapOf("te" to "తెలుగు సిద్ధాంతం")

        assertEquals(
            "తెలుగు సిద్ధాంతం",
            ContentVisibilityResolver.resolveLocalizedTheoryText(
                languageCode = "te",
                englishContent = "English theory body",
                localizedContents = localized
            )
        )
        assertEquals(
            "English theory body",
            ContentVisibilityResolver.resolveLocalizedTheoryText(
                languageCode = "hi",
                englishContent = "English theory body",
                localizedContents = localized
            )
        )
        assertEquals(
            "Legacy notes fallback",
            ContentVisibilityResolver.resolveLocalizedTheoryText(
                languageCode = "en",
                englishContent = "",
                localizedContents = emptyMap(),
                notesFallback = "Legacy notes fallback"
            )
        )
    }

    @Test
    fun contentStatisticsEngine_allowsAllThreeFormatsSimultaneously() {
        val appId = "andhra-pradesh-appsc-group-2"
        assertNull(ContentStatisticsEngine.getEstablishedContentSourceLock(appId))
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(appId, ExamContentSourceModel.JSON).isSuccess)
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(appId, ExamContentSourceModel.PDF).isSuccess)
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(appId, ExamContentSourceModel.URL).isSuccess)
        assertTrue(ContentStatisticsEngine.validateContentSourceForExam(appId, ExamContentSourceModel.PDF, isCurrentAffairs = true).isSuccess)
    }
}
