package com.example.animation

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.*
import com.example.ui.components.AdminMotionStudioDialog
import com.example.ui.components.AnimatedScoreCounter
import com.example.ui.components.LeftNavigationDrawerContent
import com.example.ui.screens.PracticeArenaScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.screens.SyllabusExplorerScreen
import com.example.ui.screens.TopicSetsScreen
import com.example.ui.screens.UnitTopicsScreen
import com.example.ui.theme.SyllabusProTheme
import com.example.util.AnimationConfigManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class AnimationEnginePipelineTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var originalActiveAppId: String

    @Before
    fun setup() {
        composeTestRule.mainClock.autoAdvance = false
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("appsc_premium_animation_engine_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AnimationConfigManager.resetInMemoryForRestartSimulation()
        SampleData.initializeWithContext(context)
        originalActiveAppId = SampleData.currentActiveAppId.value
        AnimationConfigManager.initialize(context)
    }

    @After
    fun tearDown() {
        composeTestRule.mainClock.autoAdvance = true
        AnimationConfigManager.isPreviewModeActive.value = false
        AnimationConfigManager.sandboxSlowMoFactor.value = 1.0f
        AnimationConfigManager.draftConfigState.value = null
        SampleData.setActiveApp(originalActiveAppId, preserveAdminSession = false)
        context.getSharedPreferences("appsc_premium_animation_engine_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AnimationConfigManager.resetInMemoryForRestartSimulation()
        AnimationConfigManager.initialize(context)
    }

    private fun pumpUi(ms: Long = 220L) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(ms)
    }

    @Test
    fun `custom physics properties are preserved without artificial clamping at normal speed`() {
        val appId = SampleData.appsListState.firstOrNull()?.id ?: "andhra-pradesh-appsc-group-2-en"
        val base = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.ULTRA_PREMIUM)
        val balancedMaster = base.masterConfig.copy(
            intensityLevel = AnimationIntensityLevel.BALANCED
        )
        val customUnitSpec = ComponentAnimationSpec(
            target = AnimatableTarget.UNIT_CARDS,
            enabled = true,
            entranceType = EntranceAnimationType.FLIP_3D_Y,
            exitType = ExitAnimationType.SMOOTH_DISMISS,
            interactionType = CardInteractionAnimationType.GENTLE_TILT,
            hierarchyType = HierarchyDrillDownAnimationType.CASCADE_DROP_DOWN,
            direction = AnimationDirection.RIGHT,
            durationMs = 420,
            exitDurationMs = 240,
            startDelayMs = 45,
            staggerDelayMs = 85,
            maxStaggerItems = 9,
            dampingRatio = 0.45f,
            stiffness = 310f,
            initialScale = 0.82f,
            pressScale = 0.92f,
            translationDistanceDp = 28f,
            rotationDegrees = 24f,
            initialAlpha = 0.1f,
            easingCurve = AnimationEasingCurve.BOUNCE
        )
        val specs = base.componentSpecs.toMutableMap().apply {
            put(AnimatableTarget.UNIT_CARDS.name, customUnitSpec)
        }

        AnimationConfigManager.publishConfig(
            context = context,
            config = base.copy(masterConfig = balancedMaster, componentSpecs = specs),
            scope = "CURRENT",
            targetAppId = appId,
            syncToCloud = false
        )

        val resolved = AnimationConfigManager.resolveSpec(
            target = AnimatableTarget.UNIT_CARDS,
            appId = appId
        )

        assertTrue(resolved.enabled)
        assertEquals(420, resolved.durationMs)
        assertEquals(240, resolved.exitDurationMs)
        assertEquals(45, resolved.startDelayMs)
        assertEquals(85, resolved.staggerDelayMs)
        assertEquals(9, resolved.maxStaggerItems)
        assertEquals(310f, resolved.stiffness, 1f)
        assertEquals(0.45f, resolved.dampingRatio, 0.01f)
        assertEquals(0.82f, resolved.initialScale, 0.01f)
        assertEquals(0.92f, resolved.pressScale, 0.01f)
        assertEquals(28f, resolved.translationDistanceDp, 0.5f)
        assertEquals(24f, resolved.rotationDegrees, 0.5f)
        assertEquals(0.1f, resolved.initialAlpha, 0.01f)
        assertEquals(AnimationDirection.RIGHT, resolved.direction)
        assertEquals(AnimationEasingCurve.BOUNCE, resolved.easingCurve)
    }

    @Test
    fun `app-wise isolation keeps CURRENT and SELECTED changes isolated and ALL broadcasts cleanly`() {
        val apps = SampleData.appsListState.map { it.id }
        val appA = apps.getOrElse(0) { "andhra-pradesh-appsc-group-2-en" }
        val appB = apps.getOrElse(1) { "andhra-pradesh-ap-dsc-en" }

        // Ensure baseline global is CASCADE_ACCORDION_PRO
        AnimationConfigManager.publishConfig(
            context = context,
            config = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.CASCADE_ACCORDION_PRO),
            scope = "ALL",
            targetAppId = appA,
            syncToCloud = false
        )
        assertEquals(AnimationPresetId.CASCADE_ACCORDION_PRO, AnimationConfigManager.getActiveEngineConfig(appB).masterConfig.activePresetId)

        // Publish 3D_CARD_SHOWCASE only to appA ("CURRENT")
        AnimationConfigManager.publishConfig(
            context = context,
            config = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.CARD_3D_SHOWCASE),
            scope = "CURRENT",
            targetAppId = appA,
            syncToCloud = false
        )

        assertEquals(AnimationPresetId.CARD_3D_SHOWCASE, AnimationConfigManager.getActiveEngineConfig(appA).masterConfig.activePresetId)
        assertTrue(AnimationConfigManager.hasAppSpecificConfig(appA))
        assertEquals(AnimationPresetId.CASCADE_ACCORDION_PRO, AnimationConfigManager.getActiveEngineConfig(appB).masterConfig.activePresetId)

        // Publish BOUNCY_MODERN to "SELECTED" containing only appA
        AnimationConfigManager.publishConfig(
            context = context,
            config = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.BOUNCY_MODERN),
            scope = "SELECTED",
            selectedAppIds = listOf(appA),
            targetAppId = appA,
            syncToCloud = false
        )
        assertEquals(AnimationPresetId.BOUNCY_MODERN, AnimationConfigManager.getActiveEngineConfig(appA).masterConfig.activePresetId)
        assertEquals(AnimationPresetId.CASCADE_ACCORDION_PRO, AnimationConfigManager.getActiveEngineConfig(appB).masterConfig.activePresetId)

        // Publish ROYAL_GOLD_EDITION to "ALL" -> clears stale overrides & applies globally
        AnimationConfigManager.publishConfig(
            context = context,
            config = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.ROYAL_GOLD_EDITION),
            scope = "ALL",
            targetAppId = appA,
            syncToCloud = false
        )
        assertEquals(AnimationPresetId.ROYAL_GOLD_EDITION, AnimationConfigManager.getActiveEngineConfig(appA).masterConfig.activePresetId)
        assertEquals(AnimationPresetId.ROYAL_GOLD_EDITION, AnimationConfigManager.getActiveEngineConfig(appB).masterConfig.activePresetId)
    }

    @Test
    fun `cold restart preserves per-app overrides, global preset, and version rollback history`() {
        val apps = SampleData.appsListState.map { it.id }
        val appA = apps.getOrElse(0) { "andhra-pradesh-appsc-group-2-en" }
        val appB = apps.getOrElse(1) { "andhra-pradesh-ap-dsc-en" }

        // Publish global MINIMAL_CLEAN
        AnimationConfigManager.publishConfig(
            context = context,
            config = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.MINIMAL_CLEAN),
            scope = "ALL",
            targetAppId = appB,
            syncToCloud = false
        )

        // Publish appA v1: ULTRA_PREMIUM, then v2: PLAYFUL_SPRING_STUDIO
        AnimationConfigManager.publishConfig(
            context = context,
            config = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.ULTRA_PREMIUM),
            scope = "CURRENT",
            targetAppId = appA,
            syncToCloud = false
        )
        AnimationConfigManager.publishConfig(
            context = context,
            config = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.PLAYFUL_SPRING_STUDIO),
            scope = "CURRENT",
            targetAppId = appA,
            syncToCloud = false
        )

        // Simulate complete cold process restart
        AnimationConfigManager.resetInMemoryForRestartSimulation()
        AnimationConfigManager.initialize(context)
        SampleData.setActiveApp(appA, preserveAdminSession = false)

        // AppA must still have PLAYFUL_SPRING_STUDIO, AppB must still have MINIMAL_CLEAN
        assertEquals(AnimationPresetId.PLAYFUL_SPRING_STUDIO, AnimationConfigManager.getActiveEngineConfig(appA).masterConfig.activePresetId)
        assertEquals(AnimationPresetId.MINIMAL_CLEAN, AnimationConfigManager.getActiveEngineConfig(appB).masterConfig.activePresetId)

        // Version history must survive restart for AppA -> rollback restores ULTRA_PREMIUM without touching AppB
        val history = AnimationConfigManager.getVersionHistoryForApp(appA)
        assertTrue(history.isNotEmpty())
        val rolledBack = AnimationConfigManager.rollbackToPreviousVersion(context, appId = appA, historyIndex = 0)
        assertNotNull(rolledBack)
        assertEquals(AnimationPresetId.ULTRA_PREMIUM, AnimationConfigManager.getActiveEngineConfig(appA).masterConfig.activePresetId)
        assertEquals(AnimationPresetId.MINIMAL_CLEAN, AnimationConfigManager.getActiveEngineConfig(appB).masterConfig.activePresetId)
    }

    @Test
    fun `remote sync observer respects updatedAt timestamp and sets Active status`() {
        val appA = SampleData.appsListState.firstOrNull()?.id ?: "andhra-pradesh-appsc-group-2-en"
        val newerTime = System.currentTimeMillis() + 50_000L
        val remoteNewer = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.CINEMATIC_DEPTH)
            .copy(versionNumber = 9, updatedAt = newerTime, targetScope = "CURRENT")

        AnimationConfigManager.applyRemoteSyncedConfig(
            appId = appA,
            remoteConfig = remoteNewer,
            isFromGlobalDoc = false,
            context = context
        )
        assertEquals(AnimationPresetId.CINEMATIC_DEPTH, AnimationConfigManager.getActiveEngineConfig(appA).masterConfig.activePresetId)
        assertEquals(AnimationSyncStatus.ACTIVE, AnimationConfigManager.getPublishState(appA).syncStatus)

        // Stale older snapshot must be ignored
        val olderSnapshot = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.NO_ANIMATION_INSTANT)
            .copy(versionNumber = 2, updatedAt = newerTime - 20_000L, targetScope = "CURRENT")
        AnimationConfigManager.applyRemoteSyncedConfig(
            appId = appA,
            remoteConfig = olderSnapshot,
            isFromGlobalDoc = false,
            context = context
        )
        assertEquals(AnimationPresetId.CINEMATIC_DEPTH, AnimationConfigManager.getActiveEngineConfig(appA).masterConfig.activePresetId)
    }

    @Test
    fun `motion studio workflow selects preset, previews, applies, and updates runtime config`() {
        val appA = SampleData.currentActiveAppId.value

        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                AdminMotionStudioDialog(onDismiss = {})
            }
        }
        pumpUi(300L)

        // Collapse preview sandbox so presets & scope card have generous room in viewport
        composeTestRule.onNodeWithText("Hide Preview").performClick()
        pumpUi(150L)

        // Scroll to & switch to BOUNCY_MODERN preset
        composeTestRule.onNodeWithTag("motion_studio_lazy_list")
            .performScrollToKey("preset_BOUNCY_MODERN")
        pumpUi(150L)
        composeTestRule.onNodeWithTag("motion_preset_BOUNCY_MODERN")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        pumpUi(200L)

        // Draft config must update immediately for live preview
        assertEquals(
            AnimationPresetId.BOUNCY_MODERN,
            AnimationConfigManager.draftConfigState.value?.masterConfig?.activePresetId
        )

        // Show preview sandbox again and trigger live Replay
        composeTestRule.onNodeWithTag("motion_studio_lazy_list")
            .performScrollToKey("preview_sandbox")
        pumpUi(100L)
        composeTestRule.onNodeWithText("Show Preview").performClick()
        pumpUi(150L)
        composeTestRule.onNodeWithTag("motion_studio_replay_button")
            .performClick()
        pumpUi(200L)

        // Switch scope to CURRENT and open Per-Component tab to verify all target chips
        composeTestRule.onNodeWithTag("motion_studio_lazy_list")
            .performScrollToKey("app_scope_selector")
        pumpUi(100L)
        composeTestRule.onNodeWithTag("motion_scope_CURRENT")
            .performClick()
        pumpUi(100L)

        composeTestRule.onNodeWithTag("motion_studio_tab_1").performClick()
        pumpUi(150L)
        composeTestRule.onNodeWithTag("motion_studio_lazy_list")
            .performScrollToKey("component_editor")
        pumpUi(150L)
        composeTestRule.onNodeWithTag("motion_target_chip_MCQ_QUESTION_CARDS").assertExists()
        composeTestRule.onNodeWithTag("motion_target_chip_UNIT_CARDS").assertExists()
        composeTestRule.onNodeWithTag("motion_target_chip_NAVIGATION_DRAWER").assertExists()
        composeTestRule.onNodeWithTag("motion_target_chip_RESULT_SUMMARY_SCORE").assertExists()

        // Click Apply button
        composeTestRule.onNodeWithTag("motion_studio_apply_button").performClick()
        composeTestRule.waitForIdle()
        pumpUi(250L)

        // Published active config MUST now be BOUNCY_MODERN
        val activeAfterApply = AnimationConfigManager.appConfigsState[appA]
        assertNotNull(activeAfterApply)
        assertEquals(AnimationPresetId.BOUNCY_MODERN, activeAfterApply?.masterConfig?.activePresetId)
        val statusState = AnimationConfigManager.getPublishState(appA)
        assertTrue(statusState.isActiveInApp)
        assertFalse(statusState.statusMessage.isBlank())
        composeTestRule.onNodeWithTag("motion_studio_status_banner").assertIsDisplayed()
    }

    @Test
    fun `runtime hierarchy screens play published animations for units, topics, and sets`() {
        val appId = SampleData.currentActiveAppId.value
        val sampleTopic = TopicModel(
            id = "anim_test_topic_1",
            name = "Fundamental Rights",
            practiceSetsCount = 2,
            subtopics = listOf("Right to Equality", "Right to Freedom")
        )
        val sampleUnit = UnitModel(
            id = "anim_test_unit_1",
            unitNumber = 1,
            name = "Constitutional Framework",
            topics = listOf(sampleTopic)
        )
        val sampleSubject = Subject(
            id = "anim_test_subj_1",
            appId = appId,
            name = "Indian Polity",
            units = listOf(sampleUnit)
        )

        val publishedConfig = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.ULTRA_PREMIUM)
        AnimationConfigManager.publishConfig(
            context = context,
            config = publishedConfig,
            scope = "ALL",
            targetAppId = appId,
            syncToCloud = false
        )

        var screenMode by mutableIntStateOf(0)
        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                when (screenMode) {
                    0 -> SyllabusExplorerScreen(
                        subjectId = sampleSubject.id,
                        fallbackSubject = sampleSubject,
                        onBack = {}
                    )
                    1 -> UnitTopicsScreen(
                        subjectId = sampleSubject.id,
                        unitId = sampleUnit.id,
                        fallbackSubject = sampleSubject,
                        fallbackUnit = sampleUnit,
                        onBack = {}
                    )
                    else -> TopicSetsScreen(
                        subjectId = sampleSubject.id,
                        unitId = sampleUnit.id,
                        topicId = sampleTopic.id,
                        fallbackSubject = sampleSubject,
                        fallbackUnit = sampleUnit,
                        fallbackTopic = sampleTopic,
                        onBack = {},
                        onSelectSet = { _, _ -> }
                    )
                }
            }
        }

        // Subjects -> Units
        pumpUi(450L)
        composeTestRule.onNodeWithTag("unit_card_${sampleUnit.id}").assertExists()

        // Units -> Topics
        screenMode = 1
        composeTestRule.waitForIdle()
        pumpUi(450L)
        composeTestRule.onNodeWithTag("unit_topics_lazy_list")
            .performScrollToKey(sampleTopic.id)
        pumpUi(200L)
        composeTestRule.onNodeWithTag("topic_card_${sampleTopic.id}").assertExists()

        // Topics -> Sets
        screenMode = 2
        composeTestRule.waitForIdle()
        pumpUi(450L)
    }

    @Test
    fun `runtime practice arena plays quiz transition, option feedback, drawer, and result animations`() {
        val appId = SampleData.currentActiveAppId.value
        val sampleQuestions = listOf(
            Question(
                id = "q_anim_1",
                appId = appId,
                subjectId = "anim_test_subj_1",
                unitId = "anim_test_unit_1",
                topicId = "anim_test_topic_1",
                questionText = "Which Article deals with Equality before Law?",
                options = mapOf("A" to "Article 12", "B" to "Article 14", "C" to "Article 16", "D" to "Article 19"),
                correctOption = "B",
                explanation = "Article 14 guarantees equality before the law."
            ),
            Question(
                id = "q_anim_2",
                appId = appId,
                subjectId = "anim_test_subj_1",
                unitId = "anim_test_unit_1",
                topicId = "anim_test_topic_1",
                questionText = "Which Article abolishes Untouchability?",
                options = mapOf("A" to "Article 15", "B" to "Article 16", "C" to "Article 17", "D" to "Article 18"),
                correctOption = "C",
                explanation = "Article 17 abolishes untouchability."
            )
        )

        val publishedConfig = AnimationConfigManager.applyPreset(AnimationEngineConfig(), AnimationPresetId.BOUNCY_MODERN)
        AnimationConfigManager.publishConfig(
            context = context,
            config = publishedConfig,
            scope = "ALL",
            targetAppId = appId,
            syncToCloud = false
        )

        var screenMode by mutableIntStateOf(0)
        composeTestRule.setContent {
            SyllabusProTheme(darkTheme = false, dynamicColor = false) {
                when (screenMode) {
                    0 -> PracticeArenaScreen(
                        practiceSessionId = "anim-test-session",
                        questions = sampleQuestions,
                        title = "Fundamental Rights",
                        preserveQuestionOrder = true,
                        onBack = {}
                    )
                    1 -> LeftNavigationDrawerContent(
                        isOpen = true,
                        onCloseDrawer = {},
                        onNavigateToProfile = {},
                        onNavigateToHome = {},
                        onNavigateToMockTestGenerator = {},
                        onNavigateToAvailableMockTests = {},
                        onNavigateToCurrentAffairs = {},
                        onNavigateToPerformance = {},
                        onNavigateToLeaderboard = {},
                        onNavigateToOfflineManager = {},
                        onNavigateToSubscription = {},
                        onNavigateToPrivacySection = {},
                        onNavigateToLogin = {},
                        onNavigateToAdminPanel = {},
                        onShareApp = {}
                    )
                    else -> {
                        ResultScreen(
                            questions = sampleQuestions,
                            userAnswers = mapOf("q_anim_1" to "B", "q_anim_2" to "C"),
                            correctCount = 2,
                            wrongCount = 0,
                            score = 2.0,
                            onPracticeAgain = {},
                            onBackToHome = {}
                        )
                        AnimatedScoreCounter(targetValue = 100, suffix = "%")
                    }
                }
            }
        }

        // PracticeArenaScreen (tap option + Save & Next MCQ transition)
        pumpUi(450L)
        composeTestRule.onNodeWithTag("practice_option_B").performClick()
        pumpUi(350L)
        composeTestRule.onNodeWithText("Save & Next").performClick()
        pumpUi(400L)
        composeTestRule.onNodeWithText("Which Article abolishes Untouchability?").assertIsDisplayed()

        // LeftNavigationDrawerContent cascade
        screenMode = 1
        composeTestRule.waitForIdle()
        pumpUi(450L)

        // ResultScreen + AnimatedScoreCounter
        screenMode = 2
        composeTestRule.waitForIdle()
        pumpUi(1200L)
        assertTrue(
            composeTestRule.onAllNodesWithText("100%").fetchSemanticsNodes().isNotEmpty()
        )
    }
}
