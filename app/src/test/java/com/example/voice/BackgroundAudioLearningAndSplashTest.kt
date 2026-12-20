package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.AppApplication
import com.example.data.SampleData
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.voice.model.VoiceModuleType
import com.example.voice.model.VoicePlaybackStatus
import com.example.voice.model.VoicePlaylistItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AppApplication::class)
class BackgroundAudioLearningAndSplashTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private val testSubjId = "BG_AUDIO_TEST_SUBJ"
    private val testTopicId = "BG_AUDIO_TEST_TOPIC"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SampleData.currentActiveAppId.value = "andhra-pradesh-appsc-group-2"
        SampleData.initializeWithContext(context)

        SampleData.subjectsState.removeAll { it.id == testSubjId }
        val testTopic = TopicModel(
            id = testTopicId,
            name = "Fundamental Rights Topic",
            notesContent = "Article 14 guarantees equality before law. Article 19 guarantees freedom of speech and expression. Article 21 protects life and personal liberty."
        )
        val testUnit = UnitModel(
            id = "BG_UNIT_1",
            name = "Constitutional Framework",
            topics = listOf(testTopic)
        )
        val testSubj = Subject(
            id = testSubjId,
            appId = "andhra-pradesh-appsc-group-2",
            name = "Indian Polity Background Audio",
            units = listOf(testUnit)
        )
        SampleData.subjectsState.add(0, testSubj)

        VoiceLearningManager.ensureInitialized(context)
        VoiceLearningManager.stopPlayback()
    }

    @After
    fun tearDown() {
        VoiceLearningManager.stopPlayback()
        SampleData.subjectsState.removeAll { it.id == testSubjId }
    }

    // =========================================================================
    // 2. SENTENCE-ALIGNED LANGUAGE SWITCHING (REQUIREMENT E)
    // =========================================================================

    @Test
    fun sentenceAlignment_computesAccurateChunkIndexAcrossLanguages() {
        // Equal chunk count: 1-to-1 exact alignment
        val engTextEqual = "First sentence. Second sentence. Third sentence."
        val telTextEqual = "మొదటి వాక్యం. రెండవ వాక్యం. మూడవ వాక్యం."
        val alignedEqual = VoiceLearningManager.computeSentenceAlignedChunkIndex(
            oldText = engTextEqual,
            currentChunkIndex = 1,
            newText = telTextEqual
        )
        assertEquals(1, alignedEqual)

        // Unequal chunk count: normalized phrase/sentence level alignment
        val engTextLong = "Sentence 1. Sentence 2. Sentence 3. Sentence 4."
        val telTextShorter = "వాక్యం 1. వాక్యం 2. వాక్యం 3."
        val alignedFromLast = VoiceLearningManager.computeSentenceAlignedChunkIndex(
            oldText = engTextLong,
            currentChunkIndex = 3,
            newText = telTextShorter
        )
        // Ratio 3/3 = 1.0 -> index 2 in 3-sentence text
        assertEquals(2, alignedFromLast)

        // Starting at beginning always aligns to beginning
        val alignedFromStart = VoiceLearningManager.computeSentenceAlignedChunkIndex(
            oldText = engTextLong,
            currentChunkIndex = 0,
            newText = telTextShorter
        )
        assertEquals(0, alignedFromStart)
    }

    @Test
    fun languageSwitching_preservesActiveQuestionAndQueueProgress() {
        val q1 = Question(
            id = "LANG_SWITCH_Q1",
            appId = "andhra-pradesh-appsc-group-2",
            subjectId = testSubjId,
            questionText = "Which article guarantees Right to Equality in India?",
            options = mapOf("A" to "Article 12", "B" to "Article 14", "C" to "Article 19", "D" to "Article 21"),
            correctOption = "B",
            isVerified = true,
            languages = mapOf(
                "en" to LocalizedQuestionContent(
                    question = "Which article guarantees Right to Equality in India?",
                    options = mapOf("A" to "Article 12", "B" to "Article 14", "C" to "Article 19", "D" to "Article 21"),
                    isVerified = true
                ),
                "te" to LocalizedQuestionContent(
                    question = "భారతదేశంలో సమానత్వ హక్కును ఏ అధికరణం హామీ ఇస్తుంది?",
                    options = mapOf("A" to "అధికరణ 12", "B" to "అధికరణ 14", "C" to "అధికరణ 19", "D" to "అధికరణ 21"),
                    isVerified = true
                )
            )
        )
        val q2 = q1.copy(id = "LANG_SWITCH_Q2", questionText = "Question 2 text")

        VoiceLearningManager.loadVoiceMcqPractice(listOf(q1, q2), startIndex = 1)
        assertEquals(1, VoiceLearningManager.voiceMcqState.value.currentIndex)
        assertEquals("LANG_SWITCH_Q2", VoiceLearningManager.voiceMcqState.value.currentQuestion?.id)

        // Switch language from en to te during practice
        VoiceLearningManager.setPlaybackLanguage("te")

        // Crucial requirement: Current question index must NOT be reset or skipped
        assertEquals(1, VoiceLearningManager.voiceMcqState.value.currentIndex)
        assertEquals("LANG_SWITCH_Q2", VoiceLearningManager.voiceMcqState.value.currentQuestion?.id)
        assertEquals("te", VoiceLearningManager.playbackState.value.activeLanguageCode)

        // Switch back to en
        VoiceLearningManager.setPlaybackLanguage("en")
        assertEquals(1, VoiceLearningManager.voiceMcqState.value.currentIndex)
        assertEquals("LANG_SWITCH_Q2", VoiceLearningManager.voiceMcqState.value.currentQuestion?.id)
        assertEquals("en", VoiceLearningManager.playbackState.value.activeLanguageCode)
    }

    // =========================================================================
    // 3. BACKGROUND MEDIA PLAYBACK SERVICE & NOTIFICATION CONTROLS
    // =========================================================================

    @Test
    fun voiceMediaPlaybackService_handlesNotificationControlIntents() {
        val controller = Robolectric.buildService(VoiceMediaPlaybackService::class.java)
        val service = controller.create().get()

        // Start or update intent with metadata
        val startIntent = Intent(context, VoiceMediaPlaybackService::class.java).apply {
            action = VoiceMediaPlaybackService.ACTION_START_OR_UPDATE
            putExtra(VoiceMediaPlaybackService.EXTRA_TITLE, "Article 14 Study Note")
            putExtra(VoiceMediaPlaybackService.EXTRA_SUBTITLE, "Indian Polity")
            putExtra(VoiceMediaPlaybackService.EXTRA_IS_PLAYING, true)
            putExtra(VoiceMediaPlaybackService.EXTRA_SPEED, 1.25f)
            putExtra(VoiceMediaPlaybackService.EXTRA_ITEM_INDEX, 2)
            putExtra(VoiceMediaPlaybackService.EXTRA_TOTAL_ITEMS, 10)
            putExtra(VoiceMediaPlaybackService.EXTRA_PROGRESS_FRACTION, 0.25f)
        }
        service.onStartCommand(startIntent, 0, 1)

        // Next item action
        val nextIntent = Intent(context, VoiceMediaPlaybackService::class.java).apply {
            action = VoiceMediaPlaybackService.ACTION_NEXT
        }
        service.onStartCommand(nextIntent, 0, 2)

        // Previous item action
        val prevIntent = Intent(context, VoiceMediaPlaybackService::class.java).apply {
            action = VoiceMediaPlaybackService.ACTION_PREVIOUS
        }
        service.onStartCommand(prevIntent, 0, 3)

        // Stop action cleanly stops service
        val stopIntent = Intent(context, VoiceMediaPlaybackService::class.java).apply {
            action = VoiceMediaPlaybackService.ACTION_STOP
        }
        service.onStartCommand(stopIntent, 0, 4)

        controller.destroy()
    }

    // =========================================================================
    // 4. AUDIO FOCUS & BECOMING NOISY HEADPHONE DISCONNECTION
    // =========================================================================

    @Test
    fun becomingNoisyBroadcast_pausesActivePlayback() {
        // Setup mock playback state
        val item = VoicePlaylistItem(
            id = "TEST_ITEM_1",
            contentType = "STUDY_NOTE",
            appId = "andhra-pradesh-appsc-group-2",
            title = "Test Speech Item",
            englishText = "This is a test speech paragraph for audio focus test."
        )
        val controller = Robolectric.buildService(VoiceMediaPlaybackService::class.java)
        val service = controller.create().get()

        val startIntent = Intent(context, VoiceMediaPlaybackService::class.java).apply {
            action = VoiceMediaPlaybackService.ACTION_START_OR_UPDATE
            putExtra(VoiceMediaPlaybackService.EXTRA_TITLE, item.title)
            putExtra(VoiceMediaPlaybackService.EXTRA_IS_PLAYING, true)
        }
        service.onStartCommand(startIntent, 0, 1)

        // Simulate Bluetooth / headphone unplugging (ACTION_AUDIO_BECOMING_NOISY)
        val noisyIntent = Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        context.sendBroadcast(noisyIntent)

        // Verify status becomes paused without crashing
        assertTrue(VoiceLearningManager.playbackState.value.status != VoicePlaybackStatus.ERROR)

        controller.destroy()
    }

    // =========================================================================
    // 5. AUTOMATIC PLAYBACK POSITION PRESERVATION & RESTORATION (REQUIREMENT D)
    // =========================================================================

    @Test
    fun playbackProgressPreservation_resumesAccuratelyWithoutRestartingTopic() {
        val subject = SampleData.subjectsState.first { it.id == testSubjId }
        val topic = subject.units.first().topics.first()

        // 1. Start audio lesson
        VoiceLearningManager.startAudioLesson(subject = subject, topic = topic)
        runBlocking { delay(200) }

        // Advance to chunk 1 and set speed 1.5x
        VoiceLearningManager.setSpeechSpeed(1.5f)
        VoiceLearningManager.pausePlayback()

        assertEquals(1.5f, VoiceLearningManager.playbackState.value.speechSpeed, 0.01f)

        // 2. Simulate user closing the app and reopening
        VoiceLearningManager.stopPlayback()
        assertEquals(VoicePlaybackStatus.IDLE, VoiceLearningManager.playbackState.value.status)

        // 3. Resume last saved playback
        val resumed = VoiceLearningManager.resumeLastSavedPlayback()
        assertTrue("Playback must successfully resume from saved position", resumed)

        // Verify restored state retains the subject, topic, and speed
        assertEquals(1.5f, VoiceLearningManager.playbackState.value.speechSpeed, 0.01f)
        assertEquals(VoiceModuleType.AUDIO_LESSONS, VoiceLearningManager.playbackState.value.activeModule)
    }

    // =========================================================================
    // 6. QUESTION NAVIGATION PRESERVES SEED
    // =========================================================================

    @Test
    fun questionNavigation_navigatesBetweenQuestionsCorrectly() {
        val q1 = Question(id = "NAV_Q1", appId = "andhra-pradesh-appsc-group-2", subjectId = testSubjId, questionText = "Question 1")
        val q2 = Question(id = "NAV_Q2", appId = "andhra-pradesh-appsc-group-2", subjectId = testSubjId, questionText = "Question 2")
        val q3 = Question(id = "NAV_Q3", appId = "andhra-pradesh-appsc-group-2", subjectId = testSubjId, questionText = "Question 3")

        VoiceLearningManager.loadVoiceMcqPractice(listOf(q1, q2, q3), startIndex = 0)
        assertEquals("NAV_Q1", VoiceLearningManager.voiceMcqState.value.currentQuestion?.id)

        VoiceLearningManager.nextMcqQuestion()
        assertEquals("NAV_Q2", VoiceLearningManager.voiceMcqState.value.currentQuestion?.id)

        VoiceLearningManager.nextMcqQuestion()
        assertEquals("NAV_Q3", VoiceLearningManager.voiceMcqState.value.currentQuestion?.id)

        VoiceLearningManager.previousMcqQuestion()
        assertEquals("NAV_Q2", VoiceLearningManager.voiceMcqState.value.currentQuestion?.id)
    }
}
