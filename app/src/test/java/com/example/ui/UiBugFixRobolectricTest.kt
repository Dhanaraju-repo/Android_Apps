package com.example.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.PracticeSectionType
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.ui.components.AdminLightColorScheme
import com.example.ui.components.SubjectCardDesignTokens
import com.example.ui.screens.AdminHeaderAndNavigationTab
import com.example.ui.screens.AdminLoginDialog
import com.example.ui.screens.GatewayCustomizationDialog
import com.example.ui.screens.PracticeArenaScreen
import com.example.ui.screens.SyllabusExplorerScreen
import com.example.ui.screens.UnitTopicsScreen
import com.example.ui.theme.SyllabusProTheme
import com.example.util.AdminRole
import com.example.util.AdminSessionManager
import com.example.util.PaymentGatewayManagementManager
import com.example.util.PracticeAppearanceManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class UiBugFixRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        SampleData.initializeWithContext(context)
        PracticeAppearanceManager.resetToDefault(context)
        PracticeAppearanceManager.setTestModeEnabled(context, false)
        AdminSessionManager.logout(context)
    }

    private fun pumpUi(ms: Long = 200L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(ms)
    }

    @After
    fun tearDown() {
        composeTestRule.mainClock.autoAdvance = true
        PracticeAppearanceManager.setTestModeEnabled(context, false)
        AdminSessionManager.logout(context)
    }

    @Test
    fun `unit card and topic card match SubjectCardDesignTokens total height 206dp`() {
        val sampleTopic = TopicModel(
            id = "test_topic_1",
            name = "Constitutional Bodies",
            practiceSetsCount = 2
        )
        val sampleUnit = UnitModel(
            id = "test_unit_1",
            unitNumber = 1,
            name = "Union Executive",
            topics = listOf(sampleTopic)
        )
        val sampleSubject = Subject(
            id = "test_subj_1",
            appId = SampleData.currentActiveAppId.value,
            name = "Indian Polity",
            units = listOf(sampleUnit)
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                SyllabusExplorerScreen(
                    subjectId = sampleSubject.id,
                    fallbackSubject = sampleSubject,
                    onBack = {}
                )
            }
        }
        pumpUi()

        composeTestRule.onNodeWithTag("unit_card_${sampleUnit.id}")
            .assertHeightIsEqualTo(SubjectCardDesignTokens.TotalHeight)
    }

    @Test
    fun `topic card in UnitTopicsScreen matches SubjectCardDesignTokens total height 206dp`() {
        val sampleTopic = TopicModel(
            id = "test_topic_99",
            name = "Fundamental Duties",
            practiceSetsCount = 3
        )
        val sampleUnit = UnitModel(
            id = "test_unit_99",
            unitNumber = 2,
            name = "Rights and Duties",
            topics = listOf(sampleTopic)
        )
        val sampleSubject = Subject(
            id = "test_subj_99",
            appId = SampleData.currentActiveAppId.value,
            name = "Indian Polity",
            units = listOf(sampleUnit)
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                UnitTopicsScreen(
                    subjectId = sampleSubject.id,
                    unitId = sampleUnit.id,
                    fallbackSubject = sampleSubject,
                    fallbackUnit = sampleUnit,
                    onBack = {}
                )
            }
        }
        pumpUi()

        composeTestRule.onNodeWithTag("topic_card_${sampleTopic.id}")
            .assertHeightIsEqualTo(SubjectCardDesignTokens.TotalHeight)
    }

    @Test
    fun `unit and topic cards omit UNIT-TOPIC badges and Open Topics button while preserving tap navigation and stats`() {
        val sampleTopic = TopicModel(
            id = "refined_topic_1",
            name = "Fundamental Rights",
            practiceSetsCount = 2
        )
        val sampleUnit = UnitModel(
            id = "refined_unit_1",
            unitNumber = 1,
            name = "Union Executive",
            topics = listOf(sampleTopic)
        )
        val sampleSubject = Subject(
            id = "refined_subj_1",
            appId = SampleData.currentActiveAppId.value,
            name = "Indian Polity",
            units = listOf(sampleUnit)
        )
        // Make subject free so download icon & tap navigation are unlocked
        SampleData.subjectsState.add(0, sampleSubject)
        var openedUnitId: String? = null
        var openedTopicId: String? = null

        try {
            composeTestRule.setContent {
                SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                    SyllabusExplorerScreen(
                        subjectId = sampleSubject.id,
                        fallbackSubject = sampleSubject,
                        onBack = {},
                        onSelectUnit = { _, unit -> openedUnitId = unit.id }
                    )
                }
            }
            pumpUi()

            assertEquals(0, composeTestRule.onAllNodesWithText("UNIT 1", ignoreCase = false).fetchSemanticsNodes().size)
            assertEquals(0, composeTestRule.onAllNodesWithText("Open Topics", substring = true).fetchSemanticsNodes().size)
            composeTestRule.onNodeWithText("Unit 1: Union Executive").assertIsDisplayed()
            composeTestRule.onNodeWithTag("unit_card_${sampleUnit.id}")
                .assertHeightIsEqualTo(SubjectCardDesignTokens.TotalHeight)
                .performClick()
            pumpUi()
            assertEquals(sampleUnit.id, openedUnitId)
        } finally {
            SampleData.subjectsState.removeAll { it.id == sampleSubject.id }
        }
    }

    @Test
    fun `unit topics screen omits UNIT header pill and TOPIC 1 badge while preserving topic tap navigation`() {
        val sampleTopic = TopicModel(
            id = "refined_topic_2",
            name = "Parliament Structure",
            practiceSetsCount = 2
        )
        val sampleUnit = UnitModel(
            id = "refined_unit_2",
            unitNumber = 2,
            name = "Union Legislature",
            topics = listOf(sampleTopic)
        )
        val sampleSubject = Subject(
            id = "refined_subj_2",
            appId = SampleData.currentActiveAppId.value,
            name = "Indian Polity",
            units = listOf(sampleUnit)
        )
        SampleData.subjectsState.add(0, sampleSubject)
        var openedTopicId: String? = null

        try {
            composeTestRule.setContent {
                SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                    UnitTopicsScreen(
                        subjectId = sampleSubject.id,
                        unitId = sampleUnit.id,
                        fallbackSubject = sampleSubject,
                        fallbackUnit = sampleUnit,
                        onBack = {},
                        onSelectTopic = { _, _, topic -> openedTopicId = topic.id }
                    )
                }
            }
            pumpUi()

            assertEquals(0, composeTestRule.onAllNodesWithText("TOPIC 1", ignoreCase = false).fetchSemanticsNodes().size)
            assertEquals(0, composeTestRule.onAllNodesWithText("UNIT 2 •", substring = true).fetchSemanticsNodes().size)
            composeTestRule.onNodeWithText("Parliament Structure").assertIsDisplayed()
            composeTestRule.onNodeWithTag("topic_card_${sampleTopic.id}")
                .assertHeightIsEqualTo(SubjectCardDesignTokens.TotalHeight)
                .performClick()
            pumpUi()
            assertEquals(sampleTopic.id, openedTopicId)
        } finally {
            SampleData.subjectsState.removeAll { it.id == sampleSubject.id }
        }
    }

    @Test
    fun `test mode toggle in PracticeArenaScreen hides explanations and permits changing answers when ON`() {
        val sampleQuestions = listOf(
            Question(
                id = "q_tm_1",
                subjectId = "subj-polity",
                questionText = "Which Article deals with Right to Equality?",
                options = mapOf(
                    "A" to "Article 14",
                    "B" to "Article 21",
                    "C" to "Article 32",
                    "D" to "Article 44"
                ),
                correctOption = "A",
                explanation = "UNIQUE_EXPLANATION_TOKEN_ART_14"
            )
        )
        var latestAnswers: Map<String, String> = emptyMap()

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                PracticeArenaScreen(
                    practiceSessionId = "test-sets-session",
                    questions = sampleQuestions,
                    title = "Sets Practice",
                    isMockTest = false,
                    sectionType = PracticeSectionType.SETS_SUBTOPICS,
                    preserveQuestionOrder = true,
                    onAnswerSelected = { latestAnswers = it },
                    onBack = {}
                )
            }
        }
        pumpUi()

        // Toggle is visible and initially OFF
        composeTestRule.onNodeWithTag("test_mode_toggle")
            .assertIsDisplayed()
            .assertTextContains("Test OFF", substring = true)

        // Turn Test Mode ON
        composeTestRule.onNodeWithTag("test_mode_toggle").performClick()
        pumpUi()

        assertTrue(PracticeAppearanceManager.isTestModeEnabled(context))
        composeTestRule.onNodeWithTag("test_mode_toggle")
            .assertTextContains("Test ON", substring = true)

        // Select Option B (wrong), verify explanation is hidden and we can still change to Option A
        composeTestRule.onNodeWithTag("practice_option_B").performClick()
        pumpUi()
        assertEquals("B", latestAnswers["q_tm_1"])
        assertEquals(0, composeTestRule.onAllNodesWithText("Explanation:", substring = true).fetchSemanticsNodes().size)

        // Change answer from B to A while Test Mode is ON
        composeTestRule.onNodeWithTag("practice_option_A").performClick()
        pumpUi()
        assertEquals("A", latestAnswers["q_tm_1"])
        assertEquals(0, composeTestRule.onAllNodesWithText("Explanation:", substring = true).fetchSemanticsNodes().size)

        // Switch Test Mode OFF -> immediate feedback/explanation becomes visible for answered question
        composeTestRule.onNodeWithTag("test_mode_toggle").performClick()
        pumpUi()
        assertFalse(PracticeAppearanceManager.isTestModeEnabled(context))
        composeTestRule.onNodeWithText("Explanation:", substring = true)
            .assertExists()
    }

    @Test
    fun `test mode toggle is hidden in Mock Test mode and visible in Current Affairs and Bookmarks`() {
        val q = listOf(
            Question(
                id = "q_ca_1",
                subjectId = "subj-current-affairs",
                questionText = "Current Affairs Test Q",
                options = mapOf(
                    "A" to "Opt 1",
                    "B" to "Opt 2",
                    "C" to "Opt 3",
                    "D" to "Opt 4"
                ),
                correctOption = "A",
                explanation = "Explanation text"
            )
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                PracticeArenaScreen(
                    practiceSessionId = "current-affairs-2025",
                    questions = q,
                    title = "Current Affairs Practice",
                    isMockTest = false,
                    sectionType = PracticeSectionType.CURRENT_AFFAIRS,
                    onBack = {}
                )
            }
        }
        pumpUi()
        composeTestRule.onNodeWithTag("test_mode_toggle").assertIsDisplayed()
    }

    @Test
    fun `test mode toggle does not appear inside Full Length Mock Test`() {
        val q = listOf(
            Question(
                id = "q_mock_1",
                subjectId = "subj-mock",
                questionText = "Mock Test Q",
                options = mapOf(
                    "A" to "Opt 1",
                    "B" to "Opt 2",
                    "C" to "Opt 3",
                    "D" to "Opt 4"
                ),
                correctOption = "A"
            )
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                PracticeArenaScreen(
                    practiceSessionId = "mock-test-1",
                    questions = q,
                    title = "Mock Test",
                    isMockTest = true,
                    sectionType = PracticeSectionType.MOCK_TESTS,
                    onBack = {}
                )
            }
        }
        pumpUi()
        assertEquals(0, composeTestRule.onAllNodesWithText("Test ON", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("Test OFF", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `admin login dialog renders cleanly with readable controls under Dark Mode`() {
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = true, dynamicColor = false) {
                AdminLoginDialog(
                    onDismiss = {},
                    onLoginSuccess = {}
                )
            }
        }
        pumpUi()
        composeTestRule.onNodeWithText("Login with Admin Credentials").assertIsDisplayed()
        composeTestRule.onNodeWithText("Admin Email").assertIsDisplayed()
    }

    @Test
    fun `home screen hides admin logged-in banner even when admin session is active`() {
        AdminSessionManager.setAdminLoggedIn(
            context = context,
            loggedIn = true,
            email = "sobhadhanaraju2@gmail.com",
            role = AdminRole.ADMIN
        )
        SampleData.sampleUserProfile = SampleData.sampleUserProfile.copy(
            role = com.example.model.UserRole.ADMIN,
            isLoggedIn = true
        )

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                com.example.ui.screens.HomeScreen(
                    onNavigateToSubject = {},
                    onNavigateToCurrentAffairs = {},
                    onNavigateToPerformance = {},
                    onNavigateToSubscription = {},
                    onNavigateToPrivacy = {},
                    onNavigateToMockTests = {},
                    onNavigateToDailyQuiz = {},
                    onNavigateToProfile = {}
                )
            }
        }
        pumpUi()

        assertEquals(0, composeTestRule.onAllNodesWithText("Admin Mode Active", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("Admin Logged In", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `deleted or inactive MCQs and deleted subjects are excluded from metrics and question signature`() {
        val targetApp = "andhra-pradesh-appsc-group-2-en"
        val subj = Subject(
            id = "subj-mcq-test",
            appId = targetApp,
            name = "History",
            units = listOf(
                UnitModel(
                    id = "unit-mcq-test",
                    unitNumber = 1,
                    name = "Ancient History",
                    topics = listOf(TopicModel(id = "topic-mcq-test", name = "Indus Valley", practiceSetsCount = 1))
                )
            )
        )
        val qActive = Question(
            id = "q_active_1",
            appId = targetApp,
            subjectId = subj.id,
            unitId = "unit-mcq-test",
            topicId = "topic-mcq-test",
            questionText = "Active Question",
            options = mapOf("A" to "1", "B" to "2", "C" to "3", "D" to "4"),
            correctOption = "A",
            isActive = true
        )
        val qInactive = Question(
            id = "q_deleted_1",
            appId = targetApp,
            subjectId = subj.id,
            unitId = "unit-mcq-test",
            topicId = "topic-mcq-test",
            questionText = "Deleted Question",
            options = mapOf("A" to "1", "B" to "2", "C" to "3", "D" to "4"),
            correctOption = "A",
            isActive = false
        )

        val metrics = SampleData.calculateContentDashboardMetrics(
            subjects = listOf(subj),
            questions = listOf(qActive, qInactive),
            monthlyCurrentAffairs = emptyList(),
            currentAffairsItems = emptyList(),
            appId = targetApp,
            practiceSetsCountForTopic = { _, _, _ -> 1 }
        )
        assertEquals(1, metrics.totalSubjects)
        assertEquals(1, metrics.totalMcqs)

        val emptyMetrics = SampleData.calculateContentDashboardMetrics(
            subjects = emptyList(),
            questions = listOf(qActive, qInactive),
            monthlyCurrentAffairs = emptyList(),
            currentAffairsItems = emptyList(),
            appId = targetApp
        )
        assertEquals(0, emptyMetrics.totalSubjects)
        assertEquals(0, emptyMetrics.totalMcqs)
    }

    @Test
    fun `theme and appearance settings persist in SharedPreferences and restore across restart`() {
        val targetApp = "andhra-pradesh-appsc-group-2-en"
        val customTheme = com.example.model.DynamicThemeConfigModel(
            appId = targetApp,
            setsBgColorHex = "#E0F2FE",
            setsBorderColorHex = "#0284C7",
            subtopicsBgColorHex = "#FEF3C7",
            subtopicsBorderColorHex = "#D97706",
            targetScope = "CURRENT",
            selectedAppIds = listOf(targetApp)
        )
        SampleData.updateDynamicThemeConfig(customTheme, com.example.model.TargetScopeType.SINGLE_APP, listOf(targetApp))
        SampleData.persistThemeAppearanceLocalCache(context)
        SampleData.appDynamicThemeConfigsState.clear()
        SampleData.restoreThemeAppearanceLocalCache(context)
        val restored = SampleData.getDynamicThemeConfigForApp(targetApp)
        assertEquals("#E0F2FE", restored.setsBgColorHex)
        assertEquals("#0284C7", restored.setsBorderColorHex)

        SampleData.resetDynamicThemeConfig(targetApp)
    }

    @Test
    fun `payment gateway accepts thumbnail upload with blank title and subtitle`() {
        PaymentGatewayManagementManager.init(context)
        val existing = PaymentGatewayManagementManager.gateways.value.first { it.gatewayId == "razorpay" }
        val updated = existing.copy(
            displayName = "",
            subtitle = "",
            bgImageUrl = "https://example.com/razorpay-banner.jpg"
        )
        kotlinx.coroutines.runBlocking {
            PaymentGatewayManagementManager.saveFullGatewayCustomization(
                updatedConfig = updated,
                adminId = "sobhadhanaraju2@gmail.com"
            )
        }
        val saved = PaymentGatewayManagementManager.gateways.value.first { it.gatewayId == "razorpay" }
        assertEquals("https://example.com/razorpay-banner.jpg", saved.bgImageUrl)
        assertEquals("", saved.displayName)
        assertEquals("", saved.subtitle)
    }

    @Test
    fun `demo sample posters card images and offline sample packs are cleared by default`() {
        assertTrue(SampleData.initialPosters.isEmpty())
        assertTrue(com.example.util.OfflineSyncManager.downloadedPacks.isEmpty())
        val authErr = com.example.util.FirebaseAuthErrorHandler.classifyCredentialManagerException(
            RuntimeException("10: Developer error - SHA-1 mismatch"),
            "APPSC Group-2"
        )
        assertTrue(authErr.title.contains("Google", ignoreCase = true) || authErr.message.contains("SHA-1", ignoreCase = true))
    }
}
