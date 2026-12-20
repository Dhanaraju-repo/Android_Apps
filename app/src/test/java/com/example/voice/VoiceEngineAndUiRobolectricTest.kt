package com.example.voice

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.db.BookmarkEntity
import com.example.db.TestResultEntity
import com.example.db.VoiceErrorLogEntity
import com.example.db.VoiceNoteEntity
import com.example.db.VoiceProgressEntity
import com.example.db.VoiceSessionHistoryEntity
import com.example.model.Question
import com.example.model.Subject
import com.example.ui.components.VoiceMiniPlayerBar
import com.example.ui.screens.AdminVoiceConfigTab
import com.example.ui.screens.voice.VoiceLearningScreen
import com.example.util.AdminSessionManager
import com.example.util.TenantLocalDataIsolation
import com.example.voice.model.VoiceAppAdminConfig
import com.example.voice.model.VoiceModuleType
import com.example.voice.model.VoicePlaybackState
import com.example.voice.model.VoicePlaybackStatus
import com.example.voice.model.VoicePlaylistItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class VoiceEngineAndUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private val testSubjectId = "VOICE_TEST_SUBJ_1"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.currentActiveAppId.value = "andhra-pradesh-appsc-group-2"
        SampleData.initializeWithContext(context)
        runBlocking {
            // Allow initializeWithContext background TenantLocalDataIsolation coroutine to finish
            delay(250)
            TenantLocalDataIsolation.prepareForIdentity(
                context = context,
                appId = "andhra-pradesh-appsc-group-2",
                identity = null,
                forceClear = false
            )
        }
        SampleData.subjectsState.removeAll { it.id == testSubjectId }
        SampleData.subjectsState.add(
            0,
            Subject(
                id = testSubjectId,
                appId = "andhra-pradesh-appsc-group-2",
                name = "Indian Polity (Voice Test)",
                displayOrder = -1
            )
        )
        VoiceLearningManager.ensureInitialized(context)
        VoiceLearningManager.onUserLoggedOut()
    }

    @After
    fun tearDown() {
        VoiceLearningManager.onUserLoggedOut()
        SampleData.questionsState.removeAll { it.id.startsWith("VOICE_TEST_Q_") }
        SampleData.subjectsState.removeAll { it.id == testSubjectId }
    }

    @Test
    fun voiceMcqPractice_requiresExplicitConfirmationAndBlocksDuplicateSubmissions() {
        val q1 = Question(
            id = "VOICE_TEST_Q_1",
            appId = "andhra-pradesh-appsc-group-2",
            subjectId = testSubjectId,
            unitId = "u1",
            topicId = "t1",
            questionText = "Who is known as the Father of the Indian Constitution?",
            options = mapOf(
                "A" to "Dr B R Ambedkar",
                "B" to "Mahatma Gandhi",
                "C" to "Jawaharlal Nehru",
                "D" to "B N Rau"
            ),
            correctOption = "A",
            explanation = "Dr B R Ambedkar chaired the Drafting Committee."
        )
        VoiceLearningManager.loadVoiceMcqPractice(listOf(q1), startIndex = 0)

        // Spoken answer should go into pending state, never submitted immediately
        VoiceLearningManager.processMcqSpokenTranscript("Option A", q1)
        val pendingState = VoiceLearningManager.voiceMcqState.value
        assertEquals("A", pendingState.pendingSpokenOption)
        assertFalse(pendingState.isCurrentSubmitted)

        // Explicit confirmation locks submission
        VoiceLearningManager.confirmPendingMcqAnswer()
        val confirmedState = VoiceLearningManager.voiceMcqState.value
        assertTrue(confirmedState.isCurrentSubmitted)
        assertEquals("A", confirmedState.submittedAnswers[q1.id])
        assertNull(confirmedState.pendingSpokenOption)

        // Subsequent spoken attempt on the same question must NOT overwrite or duplicate submit
        VoiceLearningManager.processMcqSpokenTranscript("Option B", q1)
        assertEquals("A", VoiceLearningManager.voiceMcqState.value.submittedAnswers[q1.id])
        assertTrue(
            VoiceLearningManager.voiceMcqState.value.lastCommandFeedback
                ?.contains("already confirmed", ignoreCase = true) == true
        )
    }

    @Test
    fun smartRevision_aggregatesBookmarksAndMissedAnswersRespectingIsolation() = runBlocking {
        val db = AppDatabase.getDatabase(context)

        val missedQuestion = Question(
            id = "VOICE_TEST_Q_MISSED",
            appId = "andhra-pradesh-appsc-group-2",
            subjectId = testSubjectId,
            questionText = "Which schedule lists official languages of India?",
            options = mapOf("A" to "Seventh", "B" to "Eighth", "C" to "Ninth", "D" to "Tenth"),
            correctOption = "B",
            explanation = "The Eighth Schedule lists 22 recognized languages."
        )
        SampleData.questionsState.add(missedQuestion)

        db.bookmarkDao().insertBookmark(
            BookmarkEntity(
                id = "VOICE_TEST_Q_BM",
                appId = "andhra-pradesh-appsc-group-2",
                subjectId = testSubjectId,
                questionText = "Fundamental Duties are under which Part?",
                optionA = "Part III",
                optionB = "Part IV",
                optionC = "Part IVA",
                optionD = "Part V",
                correctOption = "C",
                explanation = "Part IVA (Article 51A) covers Fundamental Duties."
            )
        )
        db.testResultDao().insertResult(
            TestResultEntity(
                appId = "andhra-pradesh-appsc-group-2",
                testTitle = "Polity Drill",
                totalQuestions = 1,
                correctAnswers = 0,
                wrongAnswers = 1,
                unanswered = 0,
                scorePercentage = 0f,
                accuracy = "0%",
                timeTakenSeconds = 20,
                userAnswers = mapOf("VOICE_TEST_Q_MISSED" to "A")
            )
        )

        val repo = VoiceProgressRepository(context)
        val queue = repo.buildSmartRevisionQueue("andhra-pradesh-appsc-group-2")
        val ids = queue.map { it.question.id }.toSet()
        assertTrue("VOICE_TEST_Q_BM" in ids)
        assertTrue("VOICE_TEST_Q_MISSED" in ids)

        // TenantLocalDataIsolation must wipe user-scoped bookmarks, results, and voice data
        TenantLocalDataIsolation.clearUserScopedData(db)
        assertTrue(repo.buildSmartRevisionQueue("andhra-pradesh-appsc-group-2").isEmpty())
    }

    @Test
    fun roomVoiceTablesAndAdminConfigSanitization_persistAndBlockUrdu() = runBlocking {
        val db = AppDatabase.getDatabase(context)
        val dao = db.voiceLearningDao()

        dao.upsertProgress(
            VoiceProgressEntity(
                progressKey = "appsc_u1_LESSON_sub1",
                appId = "andhra-pradesh-appsc-group-2",
                userId = "u1",
                tenantId = "APPSC-Group-2-ll5o9",
                contentType = "LESSON",
                contentId = "sub1",
                title = "Indian History",
                lastItemIndex = 2,
                totalItems = 10,
                speechSpeed = 1.25f,
                languageCode = "te"
            )
        )
        val loaded = dao.getLatestProgress("andhra-pradesh-appsc-group-2", "u1")
        assertNotNull(loaded)
        assertEquals(2, loaded?.lastItemIndex)
        assertEquals(1.25f, loaded?.speechSpeed)

        dao.insertNote(
            VoiceNoteEntity(
                id = "vn_1",
                appId = "andhra-pradesh-appsc-group-2",
                userId = "u1",
                tenantId = "APPSC-Group-2-ll5o9",
                title = "Preamble Summary",
                localAudioFilePath = "/tmp/nonexistent.m4a",
                durationMs = 4500L
            )
        )
        assertEquals(1, dao.getNotesForUserDirect("andhra-pradesh-appsc-group-2", "u1").size)

        dao.upsertSessionHistory(
            VoiceSessionHistoryEntity(
                id = "vs_1",
                appId = "andhra-pradesh-appsc-group-2",
                userId = "u1",
                tenantId = "APPSC-Group-2-ll5o9",
                moduleId = "voice_mcq_practice",
                correctVoiceAnswers = 3,
                durationSeconds = 95
            )
        )
        dao.clearErrorLogsForApp("andhra-pradesh-appsc-group-2")
        dao.insertErrorLog(
            VoiceErrorLogEntity(
                id = "verr_1",
                appId = "andhra-pradesh-appsc-group-2",
                userId = "u1",
                module = "voice_mcq_practice",
                errorType = "NO_SPEECH",
                errorMessage = "No speech detected"
            )
        )
        assertEquals(1, dao.getErrorLogsForAppFlow("andhra-pradesh-appsc-group-2").first().size)

        // Admin Config Repo must sanitize Urdu and enforce valid bounds
        val adminRepo = VoiceAdminConfigRepository(context)
        val unsafeConfig = VoiceAppAdminConfig(
            appId = "andhra-pradesh-appsc-group-2",
            secondaryLanguageCode = "ur",
            defaultSpeechSpeed = 9.0f,
            dailyAiTutorQueriesFree = 999
        )
        adminRepo.saveAdminConfig(unsafeConfig)
        val saved = adminRepo.getConfigForApp("andhra-pradesh-appsc-group-2")
        assertEquals("te", saved.secondaryLanguageCode)
        assertEquals("en", saved.primaryLanguageCode)
        assertEquals(2.0f, saved.defaultSpeechSpeed)
        assertEquals(50, saved.dailyAiTutorQueriesFree)

        TenantLocalDataIsolation.clearUserScopedData(db)
        assertTrue(dao.getNotesForUserDirect("andhra-pradesh-appsc-group-2", "u1").isEmpty())
    }

    @Test
    fun voiceLearningScreenAndMiniPlayer_renderPastelUiWithoutUrdu() {
        composeTestRule.setContent {
            MaterialTheme {
                VoiceLearningScreen(
                    initialModule = VoiceModuleType.VOICE_MCQ_PRACTICE,
                    onBack = {},
                    onNavigateToSubscription = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Voice Learning Studio").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_learning_lazy_list")
            .performScrollToNode(hasTestTag("voice_two_language_switcher"))
        composeTestRule.onNodeWithTag("voice_two_language_switcher").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_learning_lazy_list")
            .performScrollToNode(hasTestTag("voice_player_transport_card"))
        composeTestRule.onNodeWithTag("voice_player_transport_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_learning_lazy_list")
            .performScrollToNode(hasTestTag("voice_module_tabs_row"))
        composeTestRule.onNodeWithTag("voice_module_tabs_row").assertIsDisplayed()

        // Ensure Urdu never appears in the UI
        assertEquals(
            0,
            composeTestRule.onAllNodes(hasText("Urdu", substring = true, ignoreCase = true)).fetchSemanticsNodes().size
        )
    }

    @Test
    fun voiceMiniPlayerBar_rendersControlsAndExpandsOnClick() {
        var expandedClicked = false
        val samplePlayback = VoicePlaybackState(
            activeModule = VoiceModuleType.AUDIO_LESSONS,
            queue = listOf(
                VoicePlaylistItem(
                    id = "item_1",
                    contentType = "STUDY_NOTE",
                    appId = "andhra-pradesh-appsc-group-2",
                    title = "Fundamental Rights Overview",
                    subtitle = "Indian Polity • Lesson 1",
                    englishText = "Articles 12 to 35 guarantee fundamental rights."
                )
            ),
            currentIndex = 0,
            activeTitle = "Fundamental Rights Overview",
            activeSubtitle = "Indian Polity • Lesson 1",
            status = VoicePlaybackStatus.PAUSED,
            speechSpeed = 1.25f
        )

        composeTestRule.setContent {
            MaterialTheme {
                VoiceMiniPlayerBar(
                    playbackState = samplePlayback,
                    onPlayPause = {},
                    onNext = {},
                    onStop = {},
                    onExpand = { expandedClicked = true }
                )
            }
        }
        composeTestRule.onNodeWithTag("voice_mini_player_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mini_player_play_pause").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mini_player_stop").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_mini_player_bar").performClick()
        assertTrue(expandedClicked)
    }

    @Test
    fun adminVoiceConfigTab_isAdminLockedAndExposesNoApiSecrets() {
        assertTrue(AdminSessionManager.ADMIN_ONLY_TABS.contains(24))

        composeTestRule.setContent {
            MaterialTheme {
                AdminVoiceConfigTab(selectedAppId = "andhra-pradesh-appsc-group-2")
            }
        }

        composeTestRule.onNodeWithTag("admin_voice_config_tab").assertIsDisplayed()
        composeTestRule.onNodeWithText("Voice Learning Admin Control").assertIsDisplayed()
        composeTestRule.onNodeWithText("Urdu is permanently blocked across TTS, STT, AI Tutor, and Current Affairs.").assertIsDisplayed()

        val voiceTab = composeTestRule.onNodeWithTag("admin_voice_config_tab")
        voiceTab.performScrollToNode(hasTestTag("admin_voice_usage_section"))
        composeTestRule.onNodeWithText("Usage overview").assertIsDisplayed()
        composeTestRule.onNodeWithText("AI Tutor Qs").assertIsDisplayed()

        voiceTab.performScrollToNode(hasTestTag("admin_voice_features_section"))
        composeTestRule.onNodeWithText("Enable Voice Learning for This App").assertIsDisplayed()
        composeTestRule.onNodeWithText("Enable Voice MCQ Practice").assertIsDisplayed()

        voiceTab.performScrollToNode(hasTestTag("admin_voice_playback_section"))
        composeTestRule.onNodeWithText("Playback & caching").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_voice_free_limit").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_voice_pro_limit").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_voice_cache_days").assertIsDisplayed()

        voiceTab.performScrollToNode(hasTestTag("admin_voice_security_notice"))
        composeTestRule.onNodeWithTag("admin_voice_security_notice").assertIsDisplayed()
        voiceTab.performScrollToNode(hasTestTag("admin_save_voice_config"))
        composeTestRule.onNodeWithTag("admin_save_voice_config").assertIsDisplayed()

        voiceTab.performScrollToNode(hasTestTag("admin_voice_logs_section"))
        composeTestRule.onNodeWithTag("admin_voice_logs_section").assertIsDisplayed()
        composeTestRule.onNodeWithText("No recent speech recognition or playback issues logged.").assertIsDisplayed()

        // Must never expose Gemini API keys in Admin UI
        assertEquals(
            0,
            composeTestRule.onAllNodes(hasText("AIza", substring = true)).fetchSemanticsNodes().size
        )
    }
}
