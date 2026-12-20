package com.example.voice

import android.content.Context
import android.content.Intent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.Question
import com.example.model.SupportedLanguage
import com.example.model.SupportedLanguageCatalog
import com.example.model.normalizeTranslationLanguageCode
import com.example.util.LanguagePolicyEngine
import com.example.voice.model.VoiceLanguageCapability
import java.util.Locale

/**
 * Resolves the configured language set across all Voice Learning TTS, STT,
 * AI Tutor, Current Affairs, and MCQ experiences.
 */
object VoiceLanguageManager {

    private val bcp47Map = mapOf(
        "en" to "en-IN",
        "hi" to "hi-IN",
        "te" to "te-IN",
        "ta" to "ta-IN",
        "kn" to "kn-IN",
        "ml" to "ml-IN",
        "mr" to "mr-IN",
        "bn" to "bn-IN",
        "or" to "or-IN",
        "gu" to "gu-IN",
        "pa" to "pa-IN",
        "as" to "as-IN",
        "mni" to "mni-IN"
    )

    fun getPermittedLanguagesForApp(appId: String): List<SupportedLanguage> {
        val app = SampleData.appsListState.firstOrNull {
            it.id.equals(appId, ignoreCase = true) ||
                it.legacyAppIds.any { legacy -> legacy.equals(appId, ignoreCase = true) }
        }
        val configuredCodes = app?.supportedLanguages.orEmpty()
            .ifEmpty { app?.allowedLanguages.orEmpty().takeIf { it.size > 1 }.orEmpty() }
            .mapNotNull { LanguagePolicyEngine.normalizeSupportedCodeOrNull(it) }
            .map { normalizeTranslationLanguageCode(it) }
            .distinct()
            .filter { SupportedLanguageCatalog.isKnownCode(it) }
        if (configuredCodes.isNotEmpty()) {
            return configuredCodes.map { SupportedLanguageCatalog.findByCode(it) }
        }
        return LanguagePolicyEngine.resolveTwoSupportedLanguages(appId)
    }

    fun getSecondaryLanguageForApp(appId: String): SupportedLanguage {
        val code = LanguagePolicyEngine.resolveSecondaryLanguageCode(appId)
        return SupportedLanguageCatalog.findByCode(code)
    }

    fun sanitizeRequestedLanguage(appId: String, requestedCode: String?): String {
        val raw = requestedCode.orEmpty().trim().lowercase(Locale.ROOT)
        if (LanguagePolicyEngine.isRemovedLegacyLanguage(raw)) return "en"
        val normalized = normalizeTranslationLanguageCode(raw)
        if (normalized == "en") return "en"
        val permitted = getPermittedLanguagesForApp(appId).map { it.code }.toSet()
        return if (normalized in permitted) normalized else "en"
    }

    fun isLanguagePermittedForApp(appId: String, languageCode: String): Boolean {
        val raw = languageCode.trim().lowercase(Locale.ROOT)
        if (LanguagePolicyEngine.isRemovedLegacyLanguage(raw)) return false
        val normalized = normalizeTranslationLanguageCode(raw)
        return getPermittedLanguagesForApp(appId).any { it.code == normalized }
    }

    fun toBcp47Tag(languageCode: String): String {
        val norm = normalizeTranslationLanguageCode(languageCode)
        return bcp47Map[norm] ?: "en-IN"
    }

    fun toLocale(languageCode: String): Locale {
        return Locale.forLanguageTag(toBcp47Tag(languageCode))
    }

    /**
     * Checks whether a Current Affairs article may be spoken in the requested language.
     * Never reads unapproved, rejected, or failed translations aloud.
     */
    fun resolveSpeakableArticleLanguage(
        article: CurrentAffair,
        appId: String,
        requestedLanguageCode: String
    ): String {
        val sanitized = sanitizeRequestedLanguage(appId, requestedLanguageCode)
        if (sanitized == "en") return "en"
        return article.resolveStudentLanguageCode(
            requestedLanguageCode = sanitized,
            appIdOverride = appId,
            enforceVisibility = true
        ).let { sanitizeRequestedLanguage(appId, it) }
    }

    /**
     * Checks whether an MCQ question has an approved localized version in the requested language.
     */
    fun resolveSpeakableQuestionLanguage(
        question: Question,
        appId: String,
        requestedLanguageCode: String
    ): String {
        val sanitized = sanitizeRequestedLanguage(appId, requestedLanguageCode)
        if (sanitized == "en") return "en"
        val localized = question.getLocalizedContent(sanitized)
        return if (localized != null &&
            localized.question.isNotBlank() &&
            localized.resolvedStatus() == com.example.model.TranslationWorkflowStatus.APPROVED
        ) {
            sanitized
        } else {
            "en"
        }
    }

    fun inspectCapabilities(
        context: Context,
        appId: String,
        tts: TextToSpeech?
    ): List<VoiceLanguageCapability> {
        val sttAvailable = runCatching {
            SpeechRecognizer.isRecognitionAvailable(context.applicationContext)
        }.getOrDefault(false)

        return getPermittedLanguagesForApp(appId).map { lang ->
            val locale = toLocale(lang.code)
            val bcp47 = toBcp47Tag(lang.code)
            val ttsAvailability = runCatching {
                tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_MISSING_DATA
            }.getOrDefault(TextToSpeech.LANG_MISSING_DATA)

            val isTtsOk = ttsAvailability == TextToSpeech.LANG_AVAILABLE ||
                ttsAvailability == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                ttsAvailability == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE

            val offlineSupported = if (isTtsOk) {
                runCatching {
                    tts?.voices?.any { voice ->
                        voice.locale.language.equals(locale.language, ignoreCase = true) &&
                            !voice.isNetworkConnectionRequired
                    } ?: true
                }.getOrDefault(true)
            } else {
                false
            }

            val guidance = when {
                !isTtsOk -> "Install ${lang.englishName} (${lang.nativeLabel}) speech voice pack in Android TTS settings for optimal audio."
                !sttAvailable -> "Device speech recognition service is unavailable. Text-input fallback stays active."
                else -> null
            }

            VoiceLanguageCapability(
                code = lang.code,
                displayName = lang.englishName,
                nativeName = lang.nativeLabel,
                bcp47Tag = bcp47,
                isTtsAvailable = isTtsOk,
                isSttAvailable = sttAvailable,
                isOfflineTtsSupported = offlineSupported,
                guidanceMessage = guidance
            )
        }
    }

    fun createInstallTtsDataIntent(): Intent {
        return Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun getLanguageDisplayName(code: String): String {
        val norm = normalizeTranslationLanguageCode(code)
        val info = SupportedLanguageCatalog.findByCode(norm)
        return "${info.englishName} (${info.nativeLabel})"
    }
}
