package com.example.voice

import com.example.model.CurrentAffair
import com.example.model.LocalizedQuestionContent
import com.example.model.Question
import com.example.model.TranslationWorkflowStatus
import com.example.voice.model.VoiceCommandType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLanguageAndCommandTest {

    @Test
    fun strictTwoLanguagePolicy_stateVsCentralAndBlocksUrduEverywhere() {
        val appscLangs = VoiceLanguageManager.getPermittedLanguagesForApp("andhra-pradesh-appsc-group-2").map { it.code }
        assertEquals(listOf("en", "te"), appscLangs)

        val tnpscLangs = VoiceLanguageManager.getPermittedLanguagesForApp("tamil-nadu-tnpsc-group-2-en").map { it.code }
        assertEquals(listOf("en", "ta"), tnpscLangs)

        val kpscLangs = VoiceLanguageManager.getPermittedLanguagesForApp("karnataka-kpsc-kas-en").map { it.code }
        assertEquals(listOf("en", "kn"), kpscLangs)

        val sscLangs = VoiceLanguageManager.getPermittedLanguagesForApp("SSC_MTS").map { it.code }
        assertEquals(listOf("en", "hi"), sscLangs)

        val rrbLangs = VoiceLanguageManager.getPermittedLanguagesForApp("central-rrb-ntpc-en").map { it.code }
        assertEquals(listOf("en", "hi"), rrbLangs)

        // Urdu blocked in every helper
        listOf("ur", "Urdu", "URDU", "اردو").forEach { legacy ->
            assertFalse(VoiceLanguageManager.isLanguagePermittedForApp("andhra-pradesh-appsc-group-2", legacy))
            assertFalse(VoiceLanguageManager.isLanguagePermittedForApp("SSC_MTS", legacy))
            assertEquals("en", VoiceLanguageManager.sanitizeRequestedLanguage("andhra-pradesh-appsc-group-2", legacy))
            assertEquals("en", VoiceLanguageManager.sanitizeRequestedLanguage("SSC_MTS", legacy))
        }

        // Cross-state unpermitted language falls back to "en"
        assertEquals("en", VoiceLanguageManager.sanitizeRequestedLanguage("andhra-pradesh-appsc-group-2", "hi"))
        assertEquals("te", VoiceLanguageManager.sanitizeRequestedLanguage("andhra-pradesh-appsc-group-2", "te"))
        assertEquals("en", VoiceLanguageManager.sanitizeRequestedLanguage("SSC_MTS", "te"))
        assertEquals("hi", VoiceLanguageManager.sanitizeRequestedLanguage("SSC_MTS", "hi"))
    }

    @Test
    fun approvedTranslationsOnlyGate_fallsBackToEnglishWhenPendingRejectedOrFailed() {
        val pendingMcq = Question(
            id = "q_pending",
            appId = "andhra-pradesh-appsc-group-2",
            subjectId = "subj-1",
            questionText = "Which Article guarantees Right to Equality?",
            options = mapOf("A" to "Article 14", "B" to "Article 19", "C" to "Article 21", "D" to "Article 32"),
            correctOption = "A",
            languages = mapOf(
                "te" to LocalizedQuestionContent(
                    question = "సమానత్వ హక్కు ఏ అధికరణం?",
                    options = mapOf("A" to "14", "B" to "19", "C" to "21", "D" to "32"),
                    explanation = "అధికరణం 14",
                    isVerified = false,
                    translationStatus = TranslationWorkflowStatus.PENDING.code
                )
            )
        )
        assertEquals(
            "en",
            VoiceLanguageManager.resolveSpeakableQuestionLanguage(pendingMcq, "andhra-pradesh-appsc-group-2", "te")
        )

        val approvedMcq = pendingMcq.copy(
            languages = mapOf(
                "te" to pendingMcq.languages["te"]!!.copy(
                    isVerified = true,
                    translationStatus = TranslationWorkflowStatus.APPROVED.code
                )
            )
        )
        assertEquals(
            "te",
            VoiceLanguageManager.resolveSpeakableQuestionLanguage(approvedMcq, "andhra-pradesh-appsc-group-2", "te")
        )

        val rejectedArticle = CurrentAffair(
            id = "ca_1",
            appId = "andhra-pradesh-appsc-group-2",
            mappedAppIds = listOf("andhra-pradesh-appsc-group-2"),
            title = "Union Budget",
            content = "Fiscal policy highlights.",
            localizedTitles = mapOf("te" to "బడ్జెట్"),
            localizedContents = mapOf("te" to "వివరాలు"),
            approvedLanguages = mapOf("en" to true, "te" to false),
            translationStatuses = mapOf("te" to "REJECTED")
        )
        assertEquals(
            "en",
            VoiceLanguageManager.resolveSpeakableArticleLanguage(rejectedArticle, "andhra-pradesh-appsc-group-2", "te")
        )

        val approvedArticle = rejectedArticle.copy(
            approvedLanguages = mapOf("en" to true, "te" to true),
            translationStatuses = mapOf("te" to "APPROVED")
        )
        assertEquals(
            "te",
            VoiceLanguageManager.resolveSpeakableArticleLanguage(approvedArticle, "andhra-pradesh-appsc-group-2", "te")
        )
    }

    @Test
    fun commandProcessor_recognizesAllGlobalAndMcqCommandsAndAmbiguity() {
        assertEquals(VoiceCommandType.NEXT_QUESTION, VoiceCommandProcessor.parseCommand("Next question please").type)
        assertEquals(VoiceCommandType.PREVIOUS_QUESTION, VoiceCommandProcessor.parseCommand("Previous question").type)
        assertEquals(VoiceCommandType.REPEAT_QUESTION, VoiceCommandProcessor.parseCommand("Repeat question").type)
        assertEquals(VoiceCommandType.READ_OPTIONS, VoiceCommandProcessor.parseCommand("Read options").type)
        assertEquals(VoiceCommandType.CONFIRM_ANSWER, VoiceCommandProcessor.parseCommand("Confirm answer").type)
        assertEquals(VoiceCommandType.CANCEL_SELECTION, VoiceCommandProcessor.parseCommand("Cancel selection").type)
        assertEquals(VoiceCommandType.EXPLAIN_ANSWER, VoiceCommandProcessor.parseCommand("Explain answer").type)
        assertEquals(VoiceCommandType.PAUSE_AUDIO, VoiceCommandProcessor.parseCommand("Pause audio").type)
        assertEquals(VoiceCommandType.RESUME_AUDIO, VoiceCommandProcessor.parseCommand("Resume reading").type)
        assertEquals(VoiceCommandType.STOP_AUDIO, VoiceCommandProcessor.parseCommand("Stop audio").type)
        assertEquals(VoiceCommandType.INCREASE_SPEED, VoiceCommandProcessor.parseCommand("Speak faster").type)
        assertEquals(VoiceCommandType.DECREASE_SPEED, VoiceCommandProcessor.parseCommand("Slow down").type)
        assertEquals(VoiceCommandType.SWITCH_LANGUAGE_PRIMARY, VoiceCommandProcessor.parseCommand("Switch to English").type)
        assertEquals(VoiceCommandType.SWITCH_LANGUAGE_SECONDARY, VoiceCommandProcessor.parseCommand("Switch language to Telugu").type)
        assertEquals(VoiceCommandType.START_SMART_REVISION, VoiceCommandProcessor.parseCommand("Start revision").type)
        assertEquals(VoiceCommandType.RECORD_VOICE_NOTE, VoiceCommandProcessor.parseCommand("Record voice note").type)
        assertEquals(VoiceCommandType.ASK_AI_TUTOR, VoiceCommandProcessor.parseCommand("Ask AI tutor").type)
        assertEquals(VoiceCommandType.EXIT_VOICE_MODE, VoiceCommandProcessor.parseCommand("Exit voice mode").type)

        val options = mapOf(
            "A" to "Dr B R Ambedkar",
            "B" to "Rajendra Prasad",
            "C" to "Jawaharlal Nehru",
            "D" to "Sardar Patel"
        )
        val letterPick = VoiceCommandProcessor.parseMcqAnswer("Option B", options)
        assertFalse(letterPick.isAmbiguous)
        assertEquals("B", letterPick.matchedOptionLetter)

        val spokenTextPick = VoiceCommandProcessor.parseMcqAnswer("Dr Ambedkar", options)
        assertFalse(spokenTextPick.isAmbiguous)
        assertEquals("A", spokenTextPick.matchedOptionLetter)

        val ambiguousOptions = mapOf(
            "A" to "Article 352 National Emergency",
            "B" to "Article 356 State Emergency",
            "C" to "Article 360 Financial",
            "D" to "Article 368 Amendment"
        )
        val ambiguous = VoiceCommandProcessor.parseMcqAnswer("Emergency", ambiguousOptions)
        assertTrue(ambiguous.isAmbiguous)
        assertNull(ambiguous.matchedOptionLetter)
    }

    @Test
    fun pronunciationAndTtsChunking_behaveDeterministically() {
        val exact = VoiceCommandProcessor.evaluatePronunciation("Constitutionalism", "Constitutionalism")
        assertTrue(exact.isMatch)
        assertEquals(100, exact.similarityScorePercent)

        val poor = VoiceCommandProcessor.evaluatePronunciation("Constitutionalism", "banana")
        assertFalse(poor.isMatch)
        assertTrue(poor.similarityScorePercent < 50)

        val longParagraph = buildString {
            repeat(12) { idx ->
                append("Sentence number $idx explains Indian Polity constitutional governance clearly. ")
            }
        }
        val chunks = TextToSpeechManager.splitIntoChunks(longParagraph, maxChars = 140)
        assertTrue(chunks.size >= 4)
        assertTrue(chunks.all { it.length <= 140 && it.isNotBlank() })
    }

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

        val interactiveSpeech = VoiceLearningManager.buildQuestionSpeechText(question, "en", includeAnswer = false)
        val continuousSpeech = VoiceLearningManager.buildQuestionSpeechText(question, "en", includeAnswer = true)

        assertTrue(interactiveSpeech.contains("Option A"))
        assertTrue(interactiveSpeech.contains("Option D"))
        assertFalse(interactiveSpeech.contains("The correct answer is"))
        assertFalse(interactiveSpeech.contains(question.explanation.orEmpty()))
        assertTrue(continuousSpeech.contains("The correct answer is Article 14"))
        assertTrue(continuousSpeech.contains(question.explanation.orEmpty()))
    }
}
