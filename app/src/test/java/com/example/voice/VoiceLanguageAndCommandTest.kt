package com.example.voice

import com.example.model.Question
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLanguageAndCommandTest {

    @Test
    fun voiceStudioSpeechKeepsInteractiveAndContinuousPayloadsSeparate() {
        val question = Question(
            id = "studio-speech-mode",
            appId = "andhra-pradesh-appsc-group-2",
            subjectId = "polity",
            questionText = "Which article guarantees equality?",
            options = mapOf("A" to "Article 14", "B" to "Article 19", "C" to "Article 21", "D" to "Article 32"),
            correctOption = "A",
            explanation = "Article 14 guarantees equality before the law."
        )

        val interactiveSpeech = VoiceLearningManager.buildQuestionSpeechText(
            questionText = question.questionText,
            options = question.options.values.toList(),
            correctAnswer = question.correctOption,
            explanation = question.explanation.orEmpty(),
            skipAnswerHeading = true
        )
        val continuousSpeech = VoiceLearningManager.buildQuestionSpeechText(
            questionText = question.questionText,
            options = question.options.values.toList(),
            correctAnswer = question.correctOption,
            explanation = question.explanation.orEmpty(),
            skipAnswerHeading = false
        )

        assertTrue(interactiveSpeech.contains("Option A"))
        assertTrue(interactiveSpeech.contains("Option D"))
        assertFalse(interactiveSpeech.contains("The correct answer is"))
        assertFalse(interactiveSpeech.contains(question.explanation.orEmpty()))
        assertTrue(continuousSpeech.contains("Answer: A"))
        assertTrue(continuousSpeech.contains(question.explanation.orEmpty()))
    }
}
