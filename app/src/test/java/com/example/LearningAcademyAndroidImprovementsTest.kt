package com.example

import com.example.model.CardTypeAppearanceConfig
import com.example.model.CurrentAffair
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.MonthlyMcqSetModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.TranslationWorkflowStatus
import com.example.model.UnitModel
import com.example.ui.components.SubjectCardDesignTokens
import com.example.util.CurrentAffairsDepartmentEngine
import com.example.util.EducationalTranslationEngine
import com.example.util.FontCustomizationCategory
import com.example.util.PracticeNextNavigationInput
import com.example.util.PracticeNextNavigationResolver
import com.example.util.UrlArticleContentEngine
import com.example.voice.VoiceCommandProcessor
import com.example.voice.model.VoiceCommandType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningAcademyAndroidImprovementsTest {

    @After
    fun tearDown() {
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = null
    }

    private fun buildQuestion(
        id: String,
        appId: String = "APPSC_GROUP_2",
        subjectId: String = "subj-1",
        unitId: String = "unit-1",
        topicId: String = "topic-1",
        subtopic: String = ""
    ) = Question(
        id = id,
        appId = appId,
        subjectId = subjectId,
        unitId = unitId,
        topicId = topicId,
        subtopic = subtopic,
        questionText = "Question $id?",
        options = mapOf("A" to "Opt A", "B" to "Opt B", "C" to "Opt C", "D" to "Opt D"),
        correctOption = "A",
        explanation = "Explanation $id",
        isActive = true
    )

    @Test
    fun nextSetProgression_advancesAcrossGeneratedSetsPreservingHierarchyAndStopsAtAllCompleted() {
        val topic = TopicModel(id = "topic-1", name = "Fundamental Rights")
        val unit = UnitModel(id = "unit-1", name = "Indian Constitution", topics = listOf(topic))
        val subject = Subject(
            id = "subj-1",
            appId = "APPSC_GROUP_2",
            name = "Indian Polity",
            units = listOf(unit)
        )
        val questions = (1..25).map { idx ->
            buildQuestion(id = "q-$idx")
        }

        val step1 = PracticeNextNavigationResolver.resolve(
            input = PracticeNextNavigationInput(
                subjectId = "subj-1",
                unitId = "unit-1",
                topicId = "topic-1",
                setName = "Set 01",
                setId = "set-subj-1-unit-1-topic-1-all_set_1",
                currentQuestions = questions.take(10)
            ),
            activeAppId = "APPSC_GROUP_2",
            subjects = listOf(subject),
            allQuestions = questions
        )
        assertTrue(step1.hasNextItem)
        assertEquals("Next Set →", step1.nextButtonTitle)
        assertEquals("Set 2", step1.setName)
        assertEquals("subj-1", step1.subjectId)
        assertEquals("unit-1", step1.unitId)
        assertEquals("topic-1", step1.topicId)
        assertEquals(10, step1.questions.size)
        assertEquals("q-11", step1.questions.first().id)

        val step2 = PracticeNextNavigationResolver.resolve(
            input = PracticeNextNavigationInput(
                subjectId = step1.subjectId,
                unitId = step1.unitId,
                topicId = step1.topicId,
                setName = step1.setName,
                setId = step1.setId,
                currentQuestions = step1.questions
            ),
            activeAppId = "APPSC_GROUP_2",
            subjects = listOf(subject),
            allQuestions = questions
        )
        assertTrue(step2.hasNextItem)
        assertEquals("Set 3", step2.setName)
        assertEquals(5, step2.questions.size)
        assertEquals("q-21", step2.questions.first().id)

        val step3 = PracticeNextNavigationResolver.resolve(
            input = PracticeNextNavigationInput(
                subjectId = step2.subjectId,
                unitId = step2.unitId,
                topicId = step2.topicId,
                setName = step2.setName,
                setId = step2.setId,
                currentQuestions = step2.questions
            ),
            activeAppId = "APPSC_GROUP_2",
            subjects = listOf(subject),
            allQuestions = questions
        )
        assertFalse(step3.hasNextItem)
    }

    @Test
    fun nextSubtopicProgression_advancesTopicAndSetSubtopicsUntilLastSubtopic() {
        val topic = TopicModel(
            id = "topic-1",
            name = "Union Executive",
            subtopics = listOf("President", "Prime Minister", "Council of Ministers")
        )
        val unit = UnitModel(id = "unit-1", name = "Polity", topics = listOf(topic))
        val subject = Subject(
            id = "subj-1",
            appId = "APPSC_GROUP_2",
            name = "Indian Polity",
            units = listOf(unit)
        )
        val questions = listOf(
            buildQuestion("q1", subtopic = "President"),
            buildQuestion("q2", subtopic = "Prime Minister"),
            buildQuestion("q3", subtopic = "Council of Ministers")
        )

        val nextFromFirst = PracticeNextNavigationResolver.resolve(
            input = PracticeNextNavigationInput(
                subjectId = "subj-1",
                unitId = "unit-1",
                topicId = "topic-1",
                setName = "President",
                setId = "set-subj-1-unit-1-topic-1-all_set_1",
                subtopicId = "subtopic-set-subj-1-unit-1-topic-1-all_set_1-1-0",
                subtopicTitle = "President",
                currentQuestions = listOf(questions[0])
            ),
            activeAppId = "APPSC_GROUP_2",
            subjects = listOf(subject),
            allQuestions = questions
        )
        assertTrue(nextFromFirst.hasNextItem)
        assertEquals("Next Subtopic →", nextFromFirst.nextButtonTitle)
        assertEquals("Prime Minister", nextFromFirst.subtopicTitle)
        assertEquals("subj-1", nextFromFirst.subjectId)
        assertEquals("unit-1", nextFromFirst.unitId)
        assertEquals("topic-1", nextFromFirst.topicId)
        assertEquals(listOf("q2"), nextFromFirst.questions.map { it.id })

        val nextFromLast = PracticeNextNavigationResolver.resolve(
            input = PracticeNextNavigationInput(
                subjectId = "subj-1",
                unitId = "unit-1",
                topicId = "topic-1",
                setName = "Council of Ministers",
                setId = "set-subj-1-unit-1-topic-1-all_set_1",
                subtopicId = "subtopic-set-subj-1-unit-1-topic-1-all_set_1-3-0",
                subtopicTitle = "Council of Ministers",
                currentQuestions = listOf(questions[2])
            ),
            activeAppId = "APPSC_GROUP_2",
            subjects = listOf(subject),
            allQuestions = questions
        )
        assertFalse(nextFromLast.hasNextItem)
    }

    @Test
    fun nextNavigation_supportsCurrentAffairsMonthAndSetProgression() {
        val m1 = MonthlyCurrentAffairsModel(
            id = "ca-aug-2026",
            month = "August",
            year = "2026",
            title = "August 2026 CA",
            sets = listOf(
                MonthlyMcqSetModel(id = "aug-s1", title = "Set 1", month = "August", year = "2026", questions = listOf(buildQuestion("ca1"))),
                MonthlyMcqSetModel(id = "aug-s2", title = "Set 2", month = "August", year = "2026", questions = listOf(buildQuestion("ca2")))
            )
        )
        val m2 = MonthlyCurrentAffairsModel(
            id = "ca-sep-2026",
            month = "September",
            year = "2026",
            title = "September 2026 CA",
            sets = listOf(
                MonthlyMcqSetModel(id = "sep-s1", title = "Set 1", month = "September", year = "2026", questions = listOf(buildQuestion("ca3")))
            )
        )

        val toSet2 = PracticeNextNavigationResolver.resolve(
            input = PracticeNextNavigationInput(
                subjectId = "subj-current-affairs",
                unitId = "ca-aug-2026",
                topicId = "aug-s1",
                setName = "Set 1",
                setId = "aug-s1"
            ),
            activeAppId = "APPSC_GROUP_2",
            subjects = emptyList(),
            allQuestions = emptyList(),
            monthlyCurrentAffairs = listOf(m1, m2)
        )
        assertTrue(toSet2.hasNextItem)
        assertEquals("aug-s2", toSet2.setId)
        assertEquals("ca-aug-2026", toSet2.unitId)

        val toNextMonth = PracticeNextNavigationResolver.resolve(
            input = PracticeNextNavigationInput(
                subjectId = "subj-current-affairs",
                unitId = "ca-aug-2026",
                topicId = "aug-s2",
                setName = "Set 2",
                setId = "aug-s2"
            ),
            activeAppId = "APPSC_GROUP_2",
            subjects = emptyList(),
            allQuestions = emptyList(),
            monthlyCurrentAffairs = listOf(m1, m2)
        )
        assertTrue(toNextMonth.hasNextItem)
        assertEquals("ca-sep-2026", toNextMonth.unitId)
        assertEquals("sep-s1", toNextMonth.setId)

        val atEnd = PracticeNextNavigationResolver.resolve(
            input = PracticeNextNavigationInput(
                subjectId = "subj-current-affairs",
                unitId = "ca-sep-2026",
                topicId = "sep-s1",
                setName = "Set 1",
                setId = "sep-s1"
            ),
            activeAppId = "APPSC_GROUP_2",
            subjects = emptyList(),
            allQuestions = emptyList(),
            monthlyCurrentAffairs = listOf(m1, m2)
        )
        assertFalse(atEnd.hasNextItem)
    }

    @Test
    fun urlArticleHtmlExtraction_preservesArticleHeaderFormattingAndJsonLdBodyFallback() {
        val htmlWithArticleHeader = """
            <html>
              <head>
                <title>Monetary Policy Update</title>
                <meta property="og:description" content="RBI maintains repo rate steady." />
              </head>
              <body>
                <nav><a href="/home">Home</a></nav>
                <article>
                  <header>
                    <h1>Monetary Policy Update</h1>
                    <p>The Reserve Bank retained the <strong>repo rate</strong> at 6.5%.</p>
                  </header>
                  <ul>
                    <li>Inflation projected at 4.5%</li>
                    <li>See <a href="https://rbi.org.in/bulletin">RBI Bulletin</a></li>
                  </ul>
                </article>
                <footer>Copyright Notice</footer>
              </body>
            </html>
        """.trimIndent()

        val snap = UrlArticleContentEngine.extractArticleFromHtml(
            rawHtml = htmlWithArticleHeader,
            sourceUrl = "https://example.com/news/rbi-policy"
        )
        assertEquals("Monetary Policy Update", snap.title)
        assertTrue(snap.markdownContent.contains("**repo rate**"))
        assertTrue(snap.markdownContent.contains("• Inflation projected at 4.5%"))
        assertTrue(snap.markdownContent.contains("[RBI Bulletin](https://rbi.org.in/bulletin)"))
        assertFalse(snap.markdownContent.contains("Copyright Notice"))

        val jsonLdHtml = """
            <html>
              <head>
                <script type="application/ld+json">
                  {
                    "@type": "NewsArticle",
                    "headline": "Green Hydrogen Mission",
                    "description": "India expands clean hydrogen hubs.",
                    "articleBody": "India announced three coastal hydrogen corridors today.\nProduction incentives will begin next quarter."
                  }
                </script>
              </head>
              <body><div id="app">Loading...</div></body>
            </html>
        """.trimIndent()

        val jsonLdSnap = UrlArticleContentEngine.extractArticleFromHtml(
            rawHtml = jsonLdHtml,
            sourceUrl = "https://example.com/news/hydrogen"
        )
        assertEquals("Green Hydrogen Mission", jsonLdSnap.title)
        assertTrue(jsonLdSnap.markdownContent.contains("India announced three coastal hydrogen corridors today."))
        assertTrue(jsonLdSnap.markdownContent.contains("Production incentives will begin next quarter."))
    }

    @Test
    fun educationalTranslation_preservesMarkdownAndRejectsEmptyBodyFailures() = runBlocking {
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = { segment, _ ->
            // Simulate translator adding stray whitespace inside ** bold ** markers and before link paren
            val translated = segment
                .replace("Polavaram Project", "పోలవరం ప్రాజెక్ట్")
                .replace("Union Cabinet approved", "కేంద్ర మంత్రివర్గం ఆమోదించింది")
                .replace("** Key Update **", "** ముఖ్య అప్డేట్ **")
                .replace("Key Update", "ముఖ్య అప్డేట్")
                .replace("Read Brief", "వివరాలు చదవండి")
                .replace("](LNKTOK0END)", "] (LNKTOK0END)")
            Result.success(translated)
        }

        val outcome = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
            title = "Polavaram Project",
            summary = "Union Cabinet approved funding.",
            content = "## Key Update\n- **Key Update** approved. [Read Brief](https://pib.gov.in/release/123)",
            targetLanguageCode = "te"
        )
        assertTrue(outcome.isSuccess)
        assertTrue(outcome.content.startsWith("## "))
        assertTrue(outcome.content.contains("- **ముఖ్య అప్డేట్**"))
        assertTrue(outcome.content.contains("[వివరాలు చదవండి](https://pib.gov.in/release/123)"))

        // Now verify title succeeds while body fails -> MUST fail overall (no blank-body cache corruption)
        EducationalTranslationEngine.remoteSegmentTranslatorOverride = { segment, _ ->
            if (segment.contains("Polavaram")) {
                Result.success("పోలవరం ప్రాజెక్ట్")
            } else {
                Result.failure(IllegalStateException("Body translation timeout"))
            }
        }
        val partialFailure = EducationalTranslationEngine.translateArticleIntoLanguageAsync(
            title = "Polavaram Project",
            summary = "",
            content = "Detailed multi-paragraph body content about irrigation canals.",
            targetLanguageCode = "te"
        )
        assertFalse(partialFailure.isSuccess)
        assertEquals(TranslationWorkflowStatus.FAILED, partialFailure.status)
    }

    @Test
    fun linkedAndExternalArticles_areExcludedFromStudentArticleListings() {
        val mainArticle = CurrentAffair(
            id = "main-1",
            title = "Main Exam Editorial",
            summary = "Summary",
            content = "Full main body with [reference](https://pib.gov.in/note)",
            articleType = "NORMAL",
            status = "PUBLISHED",
            publishedDate = "2026-12-01"
        )
        val externalStandalone = CurrentAffair(
            id = "ext-1",
            title = "External Linked News",
            summary = "Summary",
            content = "External body",
            articleType = "EXTERNAL",
            externalUrl = "https://pib.gov.in/note",
            status = "PUBLISHED",
            publishedDate = "2026-12-02"
        )
        val linkedPrefixed = CurrentAffair(
            id = "linked_article_991",
            title = "Inline Linked Article",
            summary = "Summary",
            content = "Linked body",
            articleType = "NORMAL",
            status = "PUBLISHED",
            publishedDate = "2026-12-02"
        )
        val edition = MonthlyCurrentAffairsModel(
            id = "ed-dec-2026",
            month = "December",
            year = "2026",
            title = "December 2026",
            isActive = true,
            articles = listOf(externalStandalone)
        )

        val publishedForUsers = CurrentAffairsDepartmentEngine.resolvePublishedArticlesForUsers(
            standaloneArticles = listOf(mainArticle, externalStandalone, linkedPrefixed),
            editions = listOf(edition)
        )
        assertEquals(listOf("main-1"), publishedForUsers.map { it.id })

        val filtered = CurrentAffairsDepartmentEngine.filterStandaloneArticlesForStudents(
            listOf(mainArticle, externalStandalone, linkedPrefixed)
        )
        assertEquals(listOf("main-1"), filtered.map { it.id })
    }

    @Test
    fun entityCardDimensionsTypographyAndVoiceCleanup_meetUpdatedSpecs() {
        assertEquals(212, SubjectCardDesignTokens.IMAGE_HEIGHT_DP)
        assertEquals(252, SubjectCardDesignTokens.TOTAL_HEIGHT_DP)
        assertEquals(17.5f, CardTypeAppearanceConfig().fontSizeSp, 0.01f)
        assertEquals(20.5f, FontCustomizationCategory.SUBJECTS.defaultFontSizeSp, 0.01f)
        assertEquals(19.2f, FontCustomizationCategory.UNITS.defaultFontSizeSp, 0.01f)
        assertEquals(18.0f, FontCustomizationCategory.TOPICS.defaultFontSizeSp, 0.01f)

        val revisionIntent = VoiceCommandProcessor.parseCommand("start smart revision")
        assertNotEquals(VoiceCommandType.START_SMART_REVISION, revisionIntent.type)
        val noteIntent = VoiceCommandProcessor.parseCommand("record voice note")
        assertNotEquals(VoiceCommandType.RECORD_VOICE_NOTE, noteIntent.type)
    }
}
