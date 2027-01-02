package com.example.ui

import android.content.Context
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.DynamicThemeConfigModel
import com.example.model.GlobalAppConfigSystem
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.model.parseHexColor
import com.example.ui.screens.CompactGridSubtopicCard
import com.example.ui.screens.SetSubtopicsScreen
import com.example.ui.screens.TopicSetsScreen
import com.example.ui.theme.SyllabusProTheme
import com.example.util.PracticeSession
import com.example.util.PracticeSessionManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class SubtopicCardColorParityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var originalActiveAppId: String
    private lateinit var originalQuestions: List<Question>

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        originalActiveAppId = SampleData.currentActiveAppId.value
        originalQuestions = SampleData.questionsState.toList()
        SampleData.appDynamicThemeConfigsState.clear()
        SampleData.setActiveApp(originalActiveAppId, preserveAdminSession = false)
    }

    @After
    fun tearDown() {
        composeTestRule.mainClock.autoAdvance = true
        PracticeSessionManager.clearAllSessions(context)
        SampleData.questionsState.clear()
        SampleData.questionsState.addAll(originalQuestions)
        SampleData.appDynamicThemeConfigsState.clear()
        SampleData.setActiveApp(originalActiveAppId, preserveAdminSession = false)
    }

    private fun pumpUi(ms: Long = 200L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(ms)
    }

    @Test
    fun `subtopics default theme colors match sets cards default colors exactly`() {
        val defaults = DynamicThemeConfigModel()

        // Background, border, title/subtitle text, status badge, progress bar, and button parity
        assertEquals(defaults.setsBgColorHex, defaults.subtopicsBgColorHex)
        assertEquals("#FFC000", defaults.subtopicsBgColorHex)

        assertEquals(defaults.setsBorderColorHex, defaults.subtopicsBorderColorHex)
        assertEquals("#D4AF37", defaults.subtopicsBorderColorHex)

        assertEquals(defaults.setsTextColorHex, defaults.subtopicsTitleColorHex)
        assertEquals(defaults.setsTextColorHex, defaults.subtopicsSubtitleColorHex)
        assertEquals("#0F172A", defaults.subtopicsTitleColorHex)

        assertEquals(defaults.setsBadgeBgColorHex, defaults.subtopicsStatusBadgeColorHex)
        assertEquals("#F59E0B", defaults.subtopicsStatusBadgeColorHex)

        // Sets Cards PremiumProgressBar uses Ivory Track (#FFFDF5) and Emerald Fill (#2E7D32) + White button (#FFFFFF)
        assertEquals("#FFFDF5", defaults.subtopicsProgressBarTrackColorHex)
        assertEquals("#2E7D32", defaults.subtopicsProgressBarFillColorHex)
        assertEquals("#FFFFFF", defaults.subtopicsButtonColorHex)

        // GlobalAppConfigSystem & SampleData runtime state parity
        val globalSystem = GlobalAppConfigSystem()
        assertEquals(globalSystem.globalSetsCardBgColorHex, globalSystem.globalSubtopicsCardBgColorHex)
        assertEquals(0xFFFFC000L, globalSystem.globalSubtopicsCardBgColorHex)
        assertEquals(SampleData.setsCardBgColorState.value, SampleData.subtopicsCardBgColorState.value)
        assertEquals(Color(0xFFFFC000), SampleData.subtopicsCardBgColorState.value)
    }

    @Test
    fun `subtopics default colors remain consistent after simulated app restart and tenant switch`() {
        val secondaryAppId = SampleData.appsListState.getOrNull(1)?.id ?: "andhra-pradesh-ap-dsc-en"

        SampleData.appDynamicThemeConfigsState.clear()
        SampleData.setActiveApp(secondaryAppId, preserveAdminSession = false)
        SampleData.initializeWithContext(context)

        val resolvedConfig = SampleData.getDynamicThemeConfigForApp(secondaryAppId)
        assertEquals(resolvedConfig.setsBgColorHex, resolvedConfig.subtopicsBgColorHex)
        assertEquals(resolvedConfig.setsBorderColorHex, resolvedConfig.subtopicsBorderColorHex)
        assertEquals(resolvedConfig.setsTextColorHex, resolvedConfig.subtopicsTitleColorHex)
        assertEquals(resolvedConfig.setsTextColorHex, resolvedConfig.subtopicsSubtitleColorHex)
        assertEquals(resolvedConfig.setsBadgeBgColorHex, resolvedConfig.subtopicsStatusBadgeColorHex)
        assertEquals("#FFFDF5", resolvedConfig.subtopicsProgressBarTrackColorHex)
        assertEquals("#2E7D32", resolvedConfig.subtopicsProgressBarFillColorHex)
        assertEquals("#FFFFFF", resolvedConfig.subtopicsButtonColorHex)
        assertEquals(
            parseHexColor(resolvedConfig.setsBgColorHex, Color(0xFFFFC000)),
            SampleData.subtopicsCardBgColorState.value
        )
    }

    @Test
    fun `compactGridSubtopicCard renders all three status states cleanly without changing 176dp card height`() {
        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.testTag("subtopic_state_completed")
                    ) {
                        CompactGridSubtopicCard(
                            code = "S01",
                            title = "Preamble",
                            questionsCount = 10,
                            status = "Completed",
                            onClick = {}
                        )
                    }
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.testTag("subtopic_state_in_progress")
                    ) {
                        CompactGridSubtopicCard(
                            code = "S02",
                            title = "Fundamental Rights",
                            questionsCount = 12,
                            status = "In Progress",
                            onClick = {}
                        )
                    }
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.testTag("subtopic_state_not_started")
                    ) {
                        CompactGridSubtopicCard(
                            code = "S03",
                            title = "Directive Principles",
                            questionsCount = 8,
                            status = "Not Started",
                            onClick = {}
                        )
                    }
                }
            }
        }
        pumpUi()

        composeTestRule.onNodeWithTag("subtopic_state_completed").assertHeightIsEqualTo(176.dp)
        composeTestRule.onNodeWithTag("subtopic_state_in_progress").assertHeightIsEqualTo(176.dp)
        composeTestRule.onNodeWithTag("subtopic_state_not_started").assertHeightIsEqualTo(176.dp)

        composeTestRule.onNodeWithText("• Completed").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Review").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("• In Progress").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Continue").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("• Not Started").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Start").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `topicSetsScreen subtopics tab and setSubtopicsScreen render subtopic cards cleanly`() {
        val activeAppId = SampleData.currentActiveAppId.value
        val subQuestions = listOf(
            Question(
                id = "q_sub_1",
                appId = activeAppId,
                subjectId = "subj-test-sub",
                unitId = "unit-test-sub",
                topicId = "topic-test-sub",
                subtopic = "Lok Sabha",
                questionText = "Total strength of Lok Sabha?",
                options = mapOf("A" to "543", "B" to "550", "C" to "250", "D" to "245"),
                correctOption = "A"
            ),
            Question(
                id = "q_sub_2",
                appId = activeAppId,
                subjectId = "subj-test-sub",
                unitId = "unit-test-sub",
                topicId = "topic-test-sub",
                subtopic = "Rajya Sabha",
                questionText = "Maximum strength of Rajya Sabha?",
                options = mapOf("A" to "245", "B" to "250", "C" to "543", "D" to "552"),
                correctOption = "B"
            )
        )
        SampleData.questionsState.addAll(subQuestions)

        val topic = TopicModel(
            id = "topic-test-sub",
            appId = activeAppId,
            name = "Parliament",
            subtopics = listOf("Lok Sabha", "Rajya Sabha")
        )
        val unit = UnitModel(
            id = "unit-test-sub",
            appId = activeAppId,
            unitNumber = 1,
            name = "Legislature",
            topics = listOf(topic)
        )
        val subject = Subject(
            id = "subj-test-sub",
            appId = activeAppId,
            name = "Indian Polity",
            units = listOf(unit)
        )

        PracticeSessionManager.saveSession(
            context,
            PracticeSession(
                sessionId = "subtopic-default-Lok Sabha",
                startTimestamp = 1000L,
                elapsedTime = 30L,
                questionIdsOrder = listOf("q_sub_1"),
                currentQuestionIndex = 0,
                userAnswers = mapOf("q_sub_1" to "A"),
                markedForReviewIds = emptySet(),
                completedTimestamp = 2000L,
                isCompleted = true
            )
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                TopicSetsScreen(
                    subjectId = subject.id,
                    unitId = unit.id,
                    topicId = topic.id,
                    fallbackSubject = subject,
                    fallbackUnit = unit,
                    fallbackTopic = topic,
                    onBack = {},
                    onSelectSet = { _, _ -> },
                    onSelectSubtopic = { _, _ -> }
                )
            }
        }
        pumpUi()

        // Switch to Subtopics tab and confirm subtopic cards appear
        composeTestRule.onNodeWithText("SUBTOPICS").performClick()
        pumpUi()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Lok Sabha"))
        composeTestRule.onNodeWithText("Lok Sabha").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Rajya Sabha"))
        composeTestRule.onNodeWithText("Rajya Sabha").assertIsDisplayed()
    }

    @Test
    fun `setSubtopicsScreen displays subtopics with synchronized theme defaults`() {
        val activeAppId = SampleData.currentActiveAppId.value
        val subQuestions = listOf(
            Question(
                id = "q_set_sub_1",
                appId = activeAppId,
                subjectId = "subj-set-sub",
                unitId = "unit-set-sub",
                topicId = "topic-set-sub",
                subtopic = "Supreme Court",
                questionText = "Article for Supreme Court?",
                options = mapOf("A" to "124", "B" to "214", "C" to "32", "D" to "226"),
                correctOption = "A"
            )
        )
        SampleData.questionsState.addAll(subQuestions)

        val topic = TopicModel(
            id = "topic-set-sub",
            appId = activeAppId,
            name = "Judiciary",
            subtopics = listOf("Supreme Court")
        )
        val unit = UnitModel(
            id = "unit-set-sub",
            appId = activeAppId,
            unitNumber = 1,
            name = "Courts",
            topics = listOf(topic)
        )
        val subject = Subject(
            id = "subj-set-sub",
            appId = activeAppId,
            name = "Polity",
            units = listOf(unit)
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                SetSubtopicsScreen(
                    subjectId = subject.id,
                    unitId = unit.id,
                    topicId = topic.id,
                    setId = "set-1",
                    setNumber = 1,
                    setTitle = "Set 01",
                    fallbackSubject = subject,
                    fallbackUnit = unit,
                    fallbackTopic = topic,
                    onBack = {},
                    onSelectSubtopic = { _, _ -> }
                )
            }
        }
        pumpUi()

        composeTestRule.onNodeWithText("Supreme Court").assertIsDisplayed()
        composeTestRule.onNodeWithText("• Not Started").assertIsDisplayed()
        composeTestRule.onNodeWithText("Start").assertIsDisplayed()
    }
}
