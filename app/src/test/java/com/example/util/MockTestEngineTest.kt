package com.example.util

import com.example.model.MockTestMode
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMcqSetModel
import com.example.model.CustomMockTestSection
import com.example.model.Question
import com.example.model.SubjectQuestionConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assert.assertThrows

class MockTestEngineTest {
    @Test
    fun `fresh paper rejects insufficient unused questions`() {
        val questions = listOf(
            Question(id="q1", subjectId="subject-polity", questionText="1?", options=mapOf("A" to "A"), correctOption="A"),
            Question(id="q2", subjectId="subject-polity", questionText="2?", options=mapOf("A" to "A"), correctOption="A")
        )
        val past = MockTestEngine.generateTest(
            appId="appsc-group2",
            title="Past",
            configs=listOf(SubjectQuestionConfig("subject-polity","Polity",2)),
            totalQuestions=2,
            allQuestions=questions
        )

        assertThrows(IllegalArgumentException::class.java) {
            MockTestEngine.generateTest(
                appId="appsc-group2",
                title="Fresh",
                configs=listOf(SubjectQuestionConfig("subject-polity","Polity",2)),
                totalQuestions=2,
                allQuestions=questions,
                pastTests=listOf(past),
                excludePreviouslyUsedQuestions=true
            )
        }
    }

    @Test
    fun `generateTest respects requested unique count when sources overlap`() {
        val questionOne = Question(
            id = "q-1",
            subjectId = "subject-polity",
            questionText = "Which article is about Parliament?",
            options = mapOf("A" to "Article 51", "B" to "Article 74", "C" to "Article 52", "D" to "Article 32"),
            correctOption = "B"
        )
        val questionTwo = Question(
            id = "q-2",
            subjectId = "subject-polity",
            questionText = "Which article is about Federalism?",
            options = mapOf("A" to "Article 51", "B" to "Article 356", "C" to "Article 52", "D" to "Article 32"),
            correctOption = "B"
        )
        val overlapQuestion = Question(
            id = "q-1",
            subjectId = "subject-history",
            questionText = "Same ID in overlapping source",
            options = mapOf("A" to "alpha", "B" to "beta", "C" to "gamma", "D" to "delta"),
            correctOption = "C"
        )

        val generated = MockTestEngine.generateTest(
            appId = "appsc-group2",
            title = "Overlap test",
            examType = "Prelims",
            testMode = MockTestMode.SUBJECT_WISE,
            configs = listOf(
                SubjectQuestionConfig(subjectId = "subject-polity", subjectName = "Polity", requestedCount = 2),
                SubjectQuestionConfig(subjectId = "subject-history", subjectName = "History", requestedCount = 2)
            ),
            totalQuestions = 2,
            allQuestions = listOf(questionOne, questionTwo, overlapQuestion)
        )

        assertEquals(2, generated.totalQuestions)
        assertEquals(2, generated.questions.distinctBy { it.id }.size)
        assertTrue(generated.questions.all { it.id in setOf("q-1", "q-2") })
    }

    @Test
    fun `generateTest stores randomization metadata for the paper`() {
        val questions = (1..4).map { index ->
            Question(
                id = "random-q$index",
                subjectId = "subject-polity",
                questionText = "Question $index?",
                options = mapOf("A" to "Alpha $index", "B" to "Beta $index", "C" to "Gamma $index", "D" to "Delta $index"),
                correctOption = "A"
            )
        }

        val generated = MockTestEngine.generateTest(
            appId = "appsc-group2",
            title = "Randomization test",
            configs = listOf(SubjectQuestionConfig(subjectId = "subject-polity", subjectName = "Polity", requestedCount = 4)),
            totalQuestions = 4,
            examMode = "PRACTICE",
            randomizeQuestionOrder = true,
            randomizeAnswerOptions = true,
            allQuestions = questions
        )

        assertEquals("PRACTICE", generated.examMode)
        assertTrue(generated.questionOrderRandomized)
        assertTrue(generated.answerOptionRandomized)
        assertEquals(4, generated.questions.size)
    }

    @Test
    fun `custom sections filter by source and receive unique exact allocations`() {
        val questions = listOf(
            Question(
                id = "topic-a-1",
                subjectId = "subject-polity",
                unitId = "unit-a",
                topicId = "topic-a",
                questionText = "Topic A question?",
                options = mapOf("A" to "Answer"),
                correctOption = "A"
            ),
            Question(
                id = "topic-b-1",
                subjectId = "subject-polity",
                unitId = "unit-b",
                topicId = "topic-b",
                questionText = "Topic B question?",
                options = mapOf("A" to "Answer"),
                correctOption = "A"
            ),
            Question(
                id = "topic-b-2",
                subjectId = "subject-polity",
                unitId = "unit-b",
                topicId = "topic-b",
                questionText = "Another topic B question?",
                options = mapOf("A" to "Answer"),
                correctOption = "A"
            )
        )
        val sections = listOf(
            CustomMockTestSection(
                id = "section-a",
                name = "Topic A",
                requestedQuestions = 1,
                durationMinutes = 10,
                subjectIds = listOf("subject-polity"),
                topicIds = listOf("topic-a")
            ),
            CustomMockTestSection(
                id = "section-whole",
                name = "Whole subject",
                requestedQuestions = 2,
                durationMinutes = 20,
                subjectIds = listOf("subject-polity"),
                entireSubjectIds = listOf("subject-polity")
            )
        )

        val generated = MockTestEngine.generateTest(
            appId = "appsc-group2",
            title = "Custom sections",
            configs = emptyList(),
            totalQuestions = 3,
            randomizeQuestionOrder = false,
            allQuestions = questions,
            customSections = sections
        )

        val topicAIds = generated.sectionQuestionIds.getValue("section-a")
        val wholeSubjectIds = generated.sectionQuestionIds.getValue("section-whole")
        assertEquals(listOf("topic-a-1"), topicAIds)
        assertEquals(2, wholeSubjectIds.size)
        assertTrue(wholeSubjectIds.all { it.startsWith("topic-b-") })
        assertTrue((topicAIds + wholeSubjectIds).distinct().size == generated.questions.size)
        assertEquals(3, generated.questions.size)
    }

    @Test
    fun `custom section validation rejects a source with insufficient questions`() {
        val onlyQuestion = Question(
            id = "only-question",
            subjectId = "subject-polity",
            unitId = "unit-a",
            questionText = "Only question?",
            options = mapOf("A" to "Answer"),
            correctOption = "A"
        )
        val validation = MockTestEngine.validateCustomSections(
            appId = "appsc-group2",
            sections = listOf(
                CustomMockTestSection(
                    id = "section-a",
                    name = "Section A",
                    requestedQuestions = 2,
                    durationMinutes = 10,
                    subjectIds = listOf("subject-polity"),
                    entireSubjectIds = listOf("subject-polity")
                )
            ),
            allQuestions = listOf(onlyQuestion)
        )

        assertTrue(!validation.isValid)
        assertEquals(1, validation.issues.size)
        assertEquals(1, validation.issues.single().available)
        assertEquals(1, validation.issues.single().shortage)
    }

    @Test
    fun `custom sections independently combine Subjects, Units, Topics, and All Current Affairs`() {
        val allQuestions = listOf(
            Question(
                id = "arith-u1-1",
                subjectId = "subj-arithmetic",
                unitId = "unit-percent",
                topicId = "topic-pct-basics",
                questionText = "Percentage Q1?",
                options = mapOf("A" to "10%"),
                correctOption = "A"
            ),
            Question(
                id = "arith-u2-1",
                subjectId = "subj-arithmetic",
                unitId = "unit-ratio",
                topicId = "topic-ratio-mix",
                questionText = "Ratio Q1?",
                options = mapOf("A" to "2:3"),
                correctOption = "A"
            ),
            Question(
                id = "reason-1",
                subjectId = "subj-reasoning",
                unitId = "unit-puzzles",
                topicId = "topic-seating",
                questionText = "Reasoning Q1?",
                options = mapOf("A" to "North"),
                correctOption = "A"
            ),
            Question(
                id = "reason-2",
                subjectId = "subj-reasoning",
                unitId = "unit-syllogism",
                topicId = "topic-statements",
                questionText = "Reasoning Q2?",
                options = mapOf("A" to "Only I"),
                correctOption = "A"
            )
        )
        val janCaQ = Question(
            id = "ca-jan-1",
            subjectId = "subj-current-affairs",
            questionText = "Jan CA Q1?",
            options = mapOf("A" to "India"),
            correctOption = "A"
        )
        val febCaQ = Question(
            id = "ca-feb-1",
            subjectId = "subj-current-affairs",
            questionText = "Feb CA Q1?",
            options = mapOf("A" to "ISRO"),
            correctOption = "A"
        )
        val months = listOf(
            MonthlyCurrentAffairsModel(
                id = "jan-2026",
                month = "January",
                year = "2026",
                title = "January 2026",
                sets = listOf(MonthlyMcqSetModel(title = "Set 1", month = "January", year = "2026", questions = listOf(janCaQ)))
            ),
            MonthlyCurrentAffairsModel(
                id = "feb-2026",
                month = "February",
                year = "2026",
                title = "February 2026",
                questions = listOf(febCaQ)
            )
        )

        val sections = listOf(
            // Section 1: Arithmetic configured by Unit + Topic only
            CustomMockTestSection(
                id = "sec-arith",
                name = "Arithmetic",
                requestedQuestions = 2,
                durationMinutes = 20,
                subjectIds = listOf("subj-arithmetic"),
                unitIds = listOf("unit-percent"),
                topicIds = listOf("topic-ratio-mix")
            ),
            // Section 2: Reasoning configured by Entire Subject
            CustomMockTestSection(
                id = "sec-reason",
                name = "Reasoning",
                requestedQuestions = 2,
                durationMinutes = 20,
                subjectIds = listOf("subj-reasoning"),
                entireSubjectIds = listOf("subj-reasoning")
            ),
            // Section 3: Current Affairs configured with All Months (questions stored only inside MonthlyCurrentAffairsModel)
            CustomMockTestSection(
                id = "sec-ca",
                name = "Current Affairs",
                requestedQuestions = 2,
                durationMinutes = 10,
                currentAffairsSelectedAll = true
            )
        )

        val validation = MockTestEngine.validateCustomSections(
            appId = "appsc-group2",
            sections = sections,
            allQuestions = allQuestions,
            monthlyCurrentAffairs = months
        )
        assertTrue(validation.isValid)
        assertEquals(6, validation.totalRequested)
        assertEquals(6, validation.totalAvailable)

        val generated = MockTestEngine.generateTest(
            appId = "appsc-group2",
            title = "Independent Custom Sections Test",
            configs = emptyList(),
            totalQuestions = 6,
            randomizeQuestionOrder = false,
            allQuestions = allQuestions,
            customSections = sections,
            monthlyCurrentAffairs = months
        )

        assertEquals(6, generated.questions.size)
        assertEquals(setOf("arith-u1-1", "arith-u2-1"), generated.sectionQuestionIds.getValue("sec-arith").toSet())
        assertEquals(setOf("reason-1", "reason-2"), generated.sectionQuestionIds.getValue("sec-reason").toSet())
        assertEquals(setOf("ca-jan-1", "ca-feb-1"), generated.sectionQuestionIds.getValue("sec-ca").toSet())
        assertEquals(6, generated.questions.distinctBy { it.id }.size)
    }

    @Test
    fun `custom sections filter specific Current Affairs months independently`() {
        val janQ = Question(
            id = "ca-jan-only",
            subjectId = "subj-current-affairs",
            questionText = "Jan?",
            options = mapOf("A" to "A"),
            correctOption = "A"
        )
        val febQ = Question(
            id = "ca-feb-only",
            subjectId = "subj-current-affairs",
            questionText = "Feb?",
            options = mapOf("A" to "A"),
            correctOption = "A"
        )
        val months = listOf(
            MonthlyCurrentAffairsModel(id = "jan-2026", month = "January", year = "2026", title = "January 2026", questions = listOf(janQ)),
            MonthlyCurrentAffairsModel(id = "feb-2026", month = "February", year = "2026", title = "February 2026", questions = listOf(febQ))
        )
        val sections = listOf(
            CustomMockTestSection(
                id = "sec-jan",
                name = "Jan CA",
                requestedQuestions = 1,
                durationMinutes = 5,
                currentAffairsMonths = listOf("ca-month-jan-2026")
            ),
            CustomMockTestSection(
                id = "sec-feb",
                name = "Feb CA",
                requestedQuestions = 1,
                durationMinutes = 5,
                currentAffairsMonths = listOf("feb-2026")
            )
        )

        val generated = MockTestEngine.generateTest(
            appId = "appsc-group2",
            title = "Month Split CA",
            configs = emptyList(),
            totalQuestions = 2,
            randomizeQuestionOrder = false,
            allQuestions = emptyList(),
            customSections = sections,
            monthlyCurrentAffairs = months
        )

        assertEquals(listOf("ca-jan-only"), generated.sectionQuestionIds.getValue("sec-jan"))
        assertEquals(listOf("ca-feb-only"), generated.sectionQuestionIds.getValue("sec-feb"))
    }
}
