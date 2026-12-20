package com.example.ui.screens.voice

import com.example.voice.model.VoiceHighlightPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceHighlightTextTest {
    @Test
    fun synchronizedHighlightRangeTargetsTheSpokenOccurrence() {
        val spokenText = "Repeat the word, then repeat."
        val position = VoiceHighlightPosition(
            wordIndex = 4,
            totalWords = 5,
            currentWord = "repeat",
            isSpeaking = true
        )

        assertEquals(0..5, synchronizedHighlightRange("repeat", spokenText, position))
    }

    @Test
    fun synchronizedHighlightRangeDoesNotHighlightUnspokenText() {
        val position = VoiceHighlightPosition(
            wordIndex = 1,
            totalWords = 3,
            currentWord = "question",
            isSpeaking = true
        )

        assertNull(synchronizedHighlightRange("Option A", "Option A: Apples.", position))
    }
}
