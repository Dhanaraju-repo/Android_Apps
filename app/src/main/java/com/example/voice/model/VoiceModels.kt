package com.example.voice.model

import java.io.Serializable

enum class VoiceModuleType(val title: String, val subtitle: String) {
    AUDIO_LESSONS("Audio Lessons", "Subjects, units, topics & notes"),
    VOICE_MCQS("Voice MCQs", "Hands-free bilingual quiz practice"),
    DAILY_REVISION("Daily Revision", "Key headings, points & quick recap"),
    AI_VOICE_TUTOR("Guided Teacher", "Step-by-step explanations & reading")
}

enum class VoicePlaybackStatus {
    IDLE,
    PREPARING,
    PLAYING,
    PAUSED,
    COMPLETED,
    ERROR
}

enum class HighlightingMode(val label: String) {
    WORD_BY_WORD("Word"),
    SENTENCE_BY_SENTENCE("Sentence"),
    LINE_BY_LINE("Line"),
    PARAGRAPH_BY_PARAGRAPH("Paragraph")
}

enum class VoiceLanguageMode(val label: String) {
    ENGLISH_ONLY("English"),
    SECOND_LANGUAGE_ONLY("Second Lang"),
    BILINGUAL("Bilingual")
}

enum class BilingualSequenceMode(val label: String, val description: String) {
    COMPLETE_THEN_TRANSLATED(
        "Complete → Translation",
        "Complete English section followed by complete translation"
    ),
    SENTENCE_BY_SENTENCE(
        "Sentence by Sentence",
        "Each English sentence followed immediately by its translation"
    )
}

enum class VoiceGenderFilter(val label: String) {
    ALL("All"),
    FEMALE("Female"),
    MALE("Male")
}

enum class VoiceContentSourceType {
    SUBJECT,
    UNIT,
    TOPIC,
    URL_ARTICLE,
    MCQ_SET,
    CURATED_LESSON
}

enum class VoiceSegmentKind {
    MAIN_HEADING,
    SECTION_HEADING,
    SUBHEADING,
    PARAGRAPH,
    KEY_POINT,
    QUESTION,
    OPTION_A,
    OPTION_B,
    OPTION_C,
    OPTION_D,
    CORRECT_ANSWER,
    EXPLANATION;

    val isHeading: Boolean
        get() = this == MAIN_HEADING || this == SECTION_HEADING || this == SUBHEADING
}

data class VoiceOptionInfo(
    val name: String,
    val displayName: String,
    val localeTag: String,
    val languageCode: String,
    val gender: VoiceGenderFilter,
    val quality: Int = 300,
    val isNetworkRequired: Boolean = false
) : Serializable {
    val qualityBadge: String
        get() = when {
            quality >= 500 -> "Studio HD"
            quality >= 400 -> "Natural+"
            quality >= 300 -> "Clear"
            else -> "Standard"
        }
}

data class VoiceSpeechSegment(
    val id: String,
    val kind: VoiceSegmentKind,
    val languageCode: String,
    val text: String,
    val pairedEnglishText: String = "",
    val pairedTranslatedText: String = "",
    val isTranslatedPass: Boolean = false,
    val paragraphGroupIndex: Int = 0
) : Serializable

data class VoiceQueueItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val textToSpeech: String,
    val questionText: String? = null,
    val options: List<String> = emptyList(),
    val correctAnswer: String? = null,
    val explanation: String? = null,
    val sourceType: VoiceContentSourceType = VoiceContentSourceType.CURATED_LESSON,
    val subjectName: String = "",
    val unitName: String = "",
    val topicName: String = "",
    val sourceUrl: String = "",
    val translatedTitle: String = "",
    val translatedSubtitle: String = "",
    val englishSegments: List<VoiceSpeechSegment> = emptyList(),
    val translatedSegments: List<VoiceSpeechSegment> = emptyList(),
    val translatedQuestionText: String = "",
    val translatedOptions: List<String> = emptyList(),
    val translatedCorrectAnswer: String = "",
    val translatedExplanation: String = "",
    val isTranslationVerified: Boolean = false,
    val secondaryLanguageCode: String = ""
) : Serializable

data class VoiceStudioSettings(
    val selectedVoiceName: String = "",
    val selectedVoiceByLang: Map<String, String> = emptyMap(),
    val speechSpeed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val highlightingMode: HighlightingMode = HighlightingMode.SENTENCE_BY_SENTENCE,
    val highlightColorHex: Long = 0xFFFEF08A, // Butter Yellow pastel
    val highlightTextColorHex: Long = 0xFF0F172A,
    val languageMode: VoiceLanguageMode = VoiceLanguageMode.ENGLISH_ONLY,
    val bilingualSequenceMode: BilingualSequenceMode = BilingualSequenceMode.SENTENCE_BY_SENTENCE,
    val autoProceedContinuous: Boolean = true,
    val skipAnswerHeading: Boolean = true,
    val pauseOnHeadphoneDisconnect: Boolean = true,
    val preferredLanguageCode: String = "en"
) : Serializable

data class VoiceHighlightPosition(
    val isSpeaking: Boolean = false,
    val segmentId: String = "",
    val languageCode: String = "en",
    val isTranslatedPass: Boolean = false,
    val wordIndex: Int = 0,
    val currentWord: String = "",
    val sentenceIndex: Int = 0,
    val lineIndex: Int = 0,
    val paragraphIndex: Int = 0,
    val charStart: Int = 0,
    val charEnd: Int = 0
) : Serializable

data class VoicePlaybackState(
    val status: VoicePlaybackStatus = VoicePlaybackStatus.IDLE,
    val activeTitle: String = "",
    val activeSubtitle: String = "",
    val activeText: String = "",
    val activeSubjectName: String = "",
    val activeUnitName: String = "",
    val activeTopicName: String = "",
    val queue: List<VoiceQueueItem> = emptyList(),
    val currentIndex: Int = 0,
    val activeSegments: List<VoiceSpeechSegment> = emptyList(),
    val currentSegmentIndex: Int = 0,
    val progressRatio: Float = 0f,
    val speechSpeed: Float = 1.0f,
    val activeLanguageCode: String = "en",
    val secondaryLanguageCode: String = "hi",
    val secondaryLanguageName: String = "Hindi",
    val appDisplayName: String = "Learning Academy",
    val languageMode: VoiceLanguageMode = VoiceLanguageMode.ENGLISH_ONLY,
    val bilingualSequenceMode: BilingualSequenceMode = BilingualSequenceMode.SENTENCE_BY_SENTENCE,
    val audioOutputLabel: String = "Device Speaker",
    val isExtractionLoading: Boolean = false,
    val availableVoices: List<VoiceOptionInfo> = emptyList(),
    val errorMessage: String? = null,
    val warningMessage: String? = null
) : Serializable
