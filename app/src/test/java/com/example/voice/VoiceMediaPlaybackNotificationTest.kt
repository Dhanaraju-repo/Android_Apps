package com.example.voice

import com.example.voice.model.VoicePlaybackState
import com.example.voice.model.VoicePlaybackStatus
import com.example.voice.model.VoiceQueueItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceMediaPlaybackNotificationTest {

    @Test
    fun `notification never exposes full theory content or MCQ text`() {
        val secretTheoryBody = "FULL_THEORY_PARAGRAPH_UNIQUE_MARKER_987654: The Indus Valley Civilization flourished around 2600 BCE..."
        val state = VoicePlaybackState(
            status = VoicePlaybackStatus.PLAYING,
            activeTitle = "Indus Valley Civilization Notes",
            activeText = secretTheoryBody,
            activeLanguageCode = "en",
            speechSpeed = 1.2f,
            currentIndex = 1,
            queue = listOf(
                VoiceQueueItem(id = "1", title = "Intro", subtitle = "Lesson 1", textToSpeech = "Intro text"),
                VoiceQueueItem(id = "2", title = "IVC", subtitle = "Lesson 2", textToSpeech = secretTheoryBody),
                VoiceQueueItem(id = "3", title = "Decline", subtitle = "Lesson 3", textToSpeech = "Decline text")
            )
        )

        val (title, subtitle) = VoiceMediaPlaybackService.buildSafeMediaNotificationCopy(state)
        assertFalse(title.contains("FULL_THEORY_PARAGRAPH_UNIQUE_MARKER_987654"))
        assertFalse(subtitle.contains("FULL_THEORY_PARAGRAPH_UNIQUE_MARKER_987654"))
        assertFalse(subtitle.contains("2600 BCE"))
        assertEquals("Playing • 2/3 • EN • 1.2x", subtitle)
    }

    @Test
    fun `paused notification detaches from foreground so user can swipe dismiss without stopping`() {
        assertTrue(VoiceMediaPlaybackService.shouldRunAsForeground(VoicePlaybackStatus.PLAYING))
        assertTrue(VoiceMediaPlaybackService.shouldRunAsForeground(VoicePlaybackStatus.PREPARING))
        assertFalse(VoiceMediaPlaybackService.shouldRunAsForeground(VoicePlaybackStatus.PAUSED))
        assertFalse(VoiceMediaPlaybackService.shouldRunAsForeground(VoicePlaybackStatus.IDLE))
        assertFalse(VoiceMediaPlaybackService.shouldRunAsForeground(VoicePlaybackStatus.COMPLETED))
    }

    @Test
    fun `long MCQ titles are sanitized and truncated cleanly for compact media header`() {
        val longTitle = "Question 42:\nWhich of the following statements regarding the Harappan urban drainage system and citadel planning is completely correct?"
        val state = VoicePlaybackState(
            status = VoicePlaybackStatus.PAUSED,
            activeTitle = longTitle,
            activeText = "Option A: Great Bath. Option B: Dockyard. Correct answer: Option A.",
            activeLanguageCode = "te",
            speechSpeed = 1.0f
        )

        val (title, subtitle) = VoiceMediaPlaybackService.buildSafeMediaNotificationCopy(state)
        assertFalse(title.contains('\n'))
        assertTrue(title.length <= 48)
        assertTrue(title.endsWith("…"))
        assertFalse(subtitle.contains("Option A"))
        assertEquals("Paused • TE", subtitle)
    }
}
