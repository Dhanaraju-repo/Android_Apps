package com.example.voice.model

import java.util.UUID

/**
 * Core feature modules inside the shared Learning Academy Voice Learning Engine.
 */
enum class VoiceModuleType(
    val id: String,
    val title: String,
    val subtitle: String
) {
    AUDIO_LESSONS(
        id = "audio_lessons",
        title = "Audio Lessons",
        subtitle = "Hands-free subjects, units, topics & MCQs"
    ),
    VOICE_MCQ_PRACTICE(
        id = "voice_mcq_practice",
        title = "Voice MCQ Practice",
        subtitle = "Speak A–D answers & hear explanations"
    ),
    AI_VOICE_TUTOR(
        id = "ai_voice_tutor",
        title = "AI Voice Tutor",
        subtitle = "Ask doubts by voice with exam context"
    ),
    AUDIO_CURRENT_AFFAIRS(
        id = "audio_current_affairs",
        title = "Audio Current Affairs",
        subtitle = "Daily news & monthly bilingual digests"
    ),
    SMART_AUDIO_REVISION(
        id = "smart_audio_revision",
        title = "Smart Audio Revision",
        subtitle = "Bookmarks & previous mistakes on repeat"
    ),
    PRONUNCIATION_PRACTICE(
        id = "pronunciation_practice",
        title = "Pronunciation Practice",
        subtitle = "Listen & repeat key exam terms"
    ),
    VOICE_NOTES(
        id = "voice_notes",
        title = "Voice Notes",
        subtitle = "Private local study voice memos"
    )
}

enum class VoicePlaybackStatus {
    IDLE,
    PREPARING,
    PLAYING,
    PAUSED,
    COMPLETED,
    ERROR
}

enum class VoiceRecognitionStatus {
    IDLE,
    REQUESTING_PERMISSION,
    LISTENING,
    PROCESSING,
    RECOGNIZED,
    SILENCE_TIMEOUT,
    AMBIGUOUS,
    ERROR
}

enum class VoiceCommandType {
    NEXT_QUESTION,
    PREVIOUS_QUESTION,
    REPEAT_QUESTION,
    READ_OPTIONS,
    SELECT_OPTION_A,
    SELECT_OPTION_B,
    SELECT_OPTION_C,
    SELECT_OPTION_D,
    CONFIRM_ANSWER,
    CANCEL_SELECTION,
    EXPLAIN_ANSWER,
    REPEAT_EXPLANATION,
    PAUSE_AUDIO,
    RESUME_AUDIO,
    STOP_AUDIO,
    SWITCH_LANGUAGE_PRIMARY,
    SWITCH_LANGUAGE_SECONDARY,
    INCREASE_SPEED,
    DECREASE_SPEED,
    START_SMART_REVISION,
    RECORD_VOICE_NOTE,
    ASK_AI_TUTOR,
    EXIT_VOICE_MODE,
    UNKNOWN
}

data class VoiceCommandIntent(
    val type: VoiceCommandType,
    val rawTranscript: String,
    val confidence: Float = 1.0f,
    val requiresConfirmation: Boolean = false,
    val extractedOptionLetter: String? = null,
    val ambiguityReason: String? = null
)

data class VoiceAnswerParseResult(
    val matchedOptionLetter: String? = null,
    val matchedOptionText: String? = null,
    val isAmbiguous: Boolean = false,
    val candidateLetters: List<String> = emptyList(),
    val confidence: Float = 0f,
    val rawTranscript: String = ""
)

/**
 * Represents a speakable segment or track inside the Voice Queue.
 */
data class VoicePlaylistItem(
    val id: String,
    val contentType: String, // "MCQ", "STUDY_NOTE", "PDF_TEXT", "CURRENT_AFFAIRS", "REVISION"
    val appId: String,
    val subjectId: String = "",
    val unitId: String = "",
    val topicId: String = "",
    val title: String,
    val subtitle: String = "",
    val englishText: String,
    val secondaryLanguageCode: String = "",
    val secondaryLanguageText: String = "",
    val secondaryLanguageApproved: Boolean = false,
    val explanationEnglish: String = "",
    val explanationSecondary: String = "",
    val localizedTexts: Map<String, String> = emptyMap(),
    val isFreeTierEligible: Boolean = false,
    val isOfflineAvailable: Boolean = false,
    val cachedAudioUrl: String? = null,
    val sourceQuestionId: String? = null,
    val sourceArticleId: String? = null
) {
    fun resolveSpeakableText(requestedLanguageCode: String): String {
        val norm = com.example.model.normalizeTranslationLanguageCode(requestedLanguageCode)
        localizedTexts[norm]?.takeIf { it.isNotBlank() }?.let { return it }
        if (norm == "en" || !secondaryLanguageApproved || secondaryLanguageText.isBlank() || norm != secondaryLanguageCode) {
            return englishText
        }
        return secondaryLanguageText
    }
}

data class VoicePlaybackState(
    val status: VoicePlaybackStatus = VoicePlaybackStatus.IDLE,
    val activeModule: VoiceModuleType = VoiceModuleType.AUDIO_LESSONS,
    val queue: List<VoicePlaylistItem> = emptyList(),
    val currentIndex: Int = 0,
    val currentChunkIndex: Int = 0,
    val totalChunksInItem: Int = 1,
    val speechSpeed: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val activeLanguageCode: String = "en",
    val autoAdvance: Boolean = true,
    val isBackgroundServiceActive: Boolean = false,
    val usingCachedAudio: Boolean = false,
    val isOfflineMode: Boolean = false,
    val activeTitle: String = "",
    val activeSubtitle: String = "",
    val activeSpokenPreview: String = "",
    val errorMessage: String? = null
) {
    val currentItem: VoicePlaylistItem?
        get() = queue.getOrNull(currentIndex)

    val progressFraction: Float
        get() {
            if (queue.isEmpty()) return 0f
            val itemStep = 1f / queue.size.toFloat()
            val chunkFrac = if (totalChunksInItem > 0) {
                (currentChunkIndex.toFloat() / totalChunksInItem.toFloat()).coerceIn(0f, 1f)
            } else 0f
            return ((currentIndex * itemStep) + (chunkFrac * itemStep)).coerceIn(0f, 1f)
        }
}

data class VoiceRecognitionUiState(
    val status: VoiceRecognitionStatus = VoiceRecognitionStatus.IDLE,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val rmsDb: Float = 0f,
    val normalizedLevel: Float = 0f,
    val confidence: Float = 0f,
    val languageCode: String = "en",
    val isOfflineRecognition: Boolean = false,
    val errorMessage: String? = null,
    val hasMicPermission: Boolean = false
)

data class VoiceLanguageCapability(
    val code: String,
    val displayName: String,
    val nativeName: String,
    val bcp47Tag: String,
    val isTtsAvailable: Boolean,
    val isSttAvailable: Boolean,
    val isOfflineTtsSupported: Boolean,
    val guidanceMessage: String? = null
)

data class VoiceTutorMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" | "assistant" | "system"
    val text: String,
    val languageCode: String = "en",
    val timestampMs: Long = System.currentTimeMillis(),
    val contextLabel: String = "",
    val isError: Boolean = false
)

data class VoiceTutorRequest(
    val appId: String,
    val prompt: String,
    val languageCode: String = "en",
    val subjectId: String = "",
    val subjectName: String = "",
    val unitName: String = "",
    val topicName: String = "",
    val questionId: String = "",
    val questionContext: String = "",
    val conversationHistory: List<VoiceTutorMessage> = emptyList()
)

data class VoiceTutorResponse(
    val replyText: String,
    val languageCode: String,
    val remainingDailyQuota: Int = -1,
    val modelUsed: String = "",
    val cachedAudioUrl: String? = null
)

data class VoicePersonalNote(
    val id: String,
    val appId: String,
    val userId: String,
    val tenantId: String,
    val subjectId: String = "",
    val unitId: String = "",
    val topicId: String = "",
    val questionId: String = "",
    val title: String,
    val transcript: String = "",
    val localAudioFilePath: String,
    val durationMs: Long = 0L,
    val languageCode: String = "en",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class PronunciationExercise(
    val id: String,
    val term: String,
    val phoneticHint: String,
    val definition: String,
    val subjectName: String,
    val languageCode: String = "en"
)

data class PronunciationResult(
    val targetTerm: String,
    val spokenTranscript: String,
    val similarityScorePercent: Int,
    val isMatch: Boolean,
    val feedback: String
)

data class VoiceRevisionItem(
    val question: com.example.model.Question,
    val sourceReason: String, // "Bookmarked", "Incorrect Answer", "Weak Topic"
    val attemptCount: Int = 1,
    val lastMissedAtMs: Long = 0L
)

/**
 * Admin-configurable per-app Voice Learning settings stored at /apps/{appId}/configs/voice_learning.
 * Never holds API secrets or private credentials.
 */
data class VoiceAppAdminConfig(
    val appId: String,
    val voiceEnabled: Boolean = true,
    val primaryLanguageCode: String = "en",
    val secondaryLanguageCode: String = "",
    val defaultSpeechSpeed: Float = 1.0f,
    val preferredVoiceGender: String = "FEMALE",
    val aiTutorEnabled: Boolean = true,
    val audioLessonsEnabled: Boolean = true,
    val voiceMcqEnabled: Boolean = true,
    val audioCurrentAffairsEnabled: Boolean = true,
    val smartRevisionEnabled: Boolean = true,
    val pronunciationEnabled: Boolean = true,
    val voiceNotesEnabled: Boolean = true,
    val r2AudioCacheEnabled: Boolean = true,
    val cacheRetentionDays: Int = 30,
    val dailyAiTutorQueriesFree: Int = 5,
    val dailyAiTutorQueriesPro: Int = 60,
    val dailyMinutesCapFree: Int = 20,
    val dailyMinutesCapPro: Int = 300,
    val requireSubscriptionForPremiumSubjects: Boolean = true,
    val requireApprovedTranslationsOnly: Boolean = true,
    val voiceServiceMode: String = "NATIVE_TTS_WITH_R2_CACHE", // "NATIVE_TTS_ONLY" | "NATIVE_TTS_WITH_R2_CACHE"
    // Indian AI voice selection (male/female) for TTS
    val preferredIndianVoiceGender: String = "FEMALE", // "MALE" | "FEMALE"
    val indianVoiceVariant: String = "standard", // "standard" | "premium" | "neural"
    val voicePreviewEnabled: Boolean = true,
    // Word highlighting customization
    val wordHighlightingEnabled: Boolean = true,
    val wordHighlightColorHex: String = "#FFB300", // Amber highlight color
    val wordHighlightOpacity: Float = 0.4f,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val updatedBy: String = ""
)

data class VoiceErrorLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val appId: String,
    val userId: String = "",
    val module: String,
    val errorType: String, // "STT_TIMEOUT", "STT_NO_MATCH", "TTS_UNAVAILABLE", "AI_TUTOR_NETWORK", "SUBSCRIPTION_BLOCKED"
    val errorMessage: String,
    val languageCode: String = "en",
    val isOffline: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class VoiceUsageMetrics(
    val appId: String,
    val totalListeningMinutes: Int = 0,
    val totalSessionsCount: Int = 0,
    val totalVoiceMcqsAnswered: Int = 0,
    val totalAiTutorQueries: Int = 0,
    val totalRevisionSessions: Int = 0,
    val totalRecognitionErrors: Int = 0,
    val lastSyncedAtMs: Long = 0L
)

/** ========================================================================================
 * VOICE STUDIO MODELS
 * ======================================================================================== */

/** Two learning modes offered by Voice Studio. */
enum class VoiceLearningMode(
    val id: String,
    val title: String,
    val subtitle: String
) {
    CONTINUOUS(
        id = "continuous",
        title = "Continuous Learning",
        subtitle = "Auto-reads questions, options, answers & explanations"
    ),
    INTERACTIVE(
        id = "interactive",
        title = "Interactive Learning",
        subtitle = "Reads question & options, waits for your answer"
    )
}

/** Highlight granularity for synchronized text highlighting. */
enum class VoiceHighlightType(
    val id: String,
    val title: String
) {
    WORD(id = "word", title = "Word-by-Word"),
    SENTENCE(id = "sentence", title = "Sentence-by-Sentence"),
    LINE(id = "line", title = "Line-by-Line"),
    PARAGRAPH(id = "paragraph", title = "Paragraph")
}

enum class VoiceHighlightAnimation(val title: String) {
    NONE("None"),
    FADE("Fade"),
    PULSE("Pulse")
}

enum class VoiceHighlightTarget {
    QUESTION,
    OPTION,
    EXPLANATION
}

/** User-configurable Voice Studio playback & appearance settings. */
data class VoiceStudioSettings(
    val languageCode: String = "en",
    val voiceName: String = "",
    val voiceGender: String = "FEMALE",
    val speechSpeed: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val volume: Float = 1.0f,
    val highlightType: VoiceHighlightType = VoiceHighlightType.WORD,
    val highlightColorHex: Long = 0xFFFEF08A, // Soft Amber
    val highlightTextColorHex: Long = 0xFF854D0E,
    val wordHighlightEnabled: Boolean = true,
    val questionHighlightColorHex: Long = 0xFFFEF08A,
    val optionHighlightColorHex: Long = 0xFFBFDBFE,
    val explanationHighlightColorHex: Long = 0xFFA7F3D0,
    val highlightAnimation: VoiceHighlightAnimation = VoiceHighlightAnimation.FADE,
    val successAnimationEnabled: Boolean = true,
    val autoAdvanceDelayMs: Long = 1500,
    val learningMode: VoiceLearningMode = VoiceLearningMode.CONTINUOUS
) {
    fun copyWith(
        languageCode: String = this.languageCode,
        voiceName: String = this.voiceName,
        voiceGender: String = this.voiceGender,
        speechSpeed: Float = this.speechSpeed,
        speechPitch: Float = this.speechPitch,
        volume: Float = this.volume,
        highlightType: VoiceHighlightType = this.highlightType,
        highlightColorHex: Long = this.highlightColorHex,
        highlightTextColorHex: Long = this.highlightTextColorHex,
        wordHighlightEnabled: Boolean = this.wordHighlightEnabled,
        questionHighlightColorHex: Long = this.questionHighlightColorHex,
        optionHighlightColorHex: Long = this.optionHighlightColorHex,
        explanationHighlightColorHex: Long = this.explanationHighlightColorHex,
        highlightAnimation: VoiceHighlightAnimation = this.highlightAnimation,
        successAnimationEnabled: Boolean = this.successAnimationEnabled,
        autoAdvanceDelayMs: Long = this.autoAdvanceDelayMs,
        learningMode: VoiceLearningMode = this.learningMode
    ): VoiceStudioSettings = copy(
        languageCode = languageCode,
        voiceName = voiceName,
        voiceGender = voiceGender,
        speechSpeed = speechSpeed,
        speechPitch = speechPitch,
        volume = volume,
        highlightType = highlightType,
        highlightColorHex = highlightColorHex,
        highlightTextColorHex = highlightTextColorHex,
        wordHighlightEnabled = wordHighlightEnabled,
        questionHighlightColorHex = questionHighlightColorHex,
        optionHighlightColorHex = optionHighlightColorHex,
        explanationHighlightColorHex = explanationHighlightColorHex,
        highlightAnimation = highlightAnimation,
        successAnimationEnabled = successAnimationEnabled,
        autoAdvanceDelayMs = autoAdvanceDelayMs,
        learningMode = learningMode
    )

    fun backgroundColorFor(target: VoiceHighlightTarget): Long = when (target) {
        VoiceHighlightTarget.QUESTION -> questionHighlightColorHex.takeIf { it != 0L } ?: highlightColorHex
        VoiceHighlightTarget.OPTION -> optionHighlightColorHex.takeIf { it != 0L } ?: highlightColorHex
        VoiceHighlightTarget.EXPLANATION -> explanationHighlightColorHex.takeIf { it != 0L } ?: highlightColorHex
    }
}

/** Progress snapshot for Voice Studio resume across sessions. */
data class VoiceStudioProgress(
    val appId: String = "",
    val subjectId: String = "",
    val topicId: String = "",
    val questionIndex: Int = 0,
    val learningMode: VoiceLearningMode = VoiceLearningMode.CONTINUOUS,
    val languageCode: String = "en",
    val speechSpeed: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val playbackChunkIndex: Int = 0,
    val playbackWordIndex: Int = 0,
    val isCompleted: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/** Current word-level highlight position for synchronized UI. */
data class VoiceHighlightPosition(
    val wordIndex: Int = 0,
    val totalWords: Int = 0,
    val currentWord: String = "",
    val highlightType: VoiceHighlightType = VoiceHighlightType.SENTENCE,
    val isSpeaking: Boolean = false
)

object VoiceConstants {
    val SUPPORTED_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    val SUPPORTED_PITCHES = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    val SUPPORTED_VOLUMES = listOf(0.25f, 0.5f, 0.75f, 1.0f)

    fun formatSpeedLabel(speed: Float): String {
        return when (speed) {
            0.75f -> "0.75x"
            1.0f -> "1x"
            1.25f -> "1.25x"
            1.5f -> "1.5x"
            2.0f -> "2x"
            else -> "${String.format(java.util.Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')}x"
        }
    }

    fun formatPitchLabel(pitch: Float): String {
        return when (pitch) {
            0.75f -> "Low"
            1.0f -> "Normal"
            1.25f -> "High"
            1.5f -> "Higher"
            2.0f -> "Max"
            else -> "${String.format(java.util.Locale.US, "%.2f", pitch).trimEnd('0').trimEnd('.')}"
        }
    }

    fun formatVolumeLabel(volume: Float): String {
        return when (volume) {
            0.25f -> "25%"
            0.5f -> "50%"
            0.75f -> "75%"
            1.0f -> "100%"
            else -> "${(volume * 100).toInt()}%"
        }
    }
}
