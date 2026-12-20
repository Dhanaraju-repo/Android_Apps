package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.voice.model.VoiceRecognitionStatus
import com.example.voice.model.VoiceRecognitionUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Wraps Android's native SpeechRecognizer for explicit user-triggered voice capture.
 * Strict privacy & Play Policy boundary: never runs silently in background and only starts
 * when the user taps a microphone action with RECORD_AUDIO permission granted.
 */
class SpeechRecognitionManager(
    context: Context
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var activeSessionId: String = ""

    private val _uiState = MutableStateFlow(VoiceRecognitionUiState())
    val uiState: StateFlow<VoiceRecognitionUiState> = _uiState.asStateFlow()

    private var onFinalTranscriptCallback: ((String, Float) -> Unit)? = null
    private var onErrorCallback: ((String, String) -> Unit)? = null

    fun isRecognitionAvailable(): Boolean {
        return runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)
    }

    fun updatePermissionState(granted: Boolean) {
        _uiState.update { it.copy(hasMicPermission = granted) }
    }

    fun startListening(
        languageCode: String,
        preferOffline: Boolean = false,
        onFinalTranscript: (transcript: String, confidence: Float) -> Unit = { _, _ -> },
        onError: (errorType: String, message: String) -> Unit = { _, _ -> }
    ) {
        if (!isRecognitionAvailable()) {
            val msg = "Speech recognition service is unavailable on this device. Use quick buttons or text input."
            _uiState.update {
                it.copy(
                    status = VoiceRecognitionStatus.ERROR,
                    errorMessage = msg
                )
            }
            onError("STT_UNAVAILABLE", msg)
            return
        }

        stopAndDestroyRecognizer()
        activeSessionId = UUID.randomUUID().toString()
        val sessionId = activeSessionId
        onFinalTranscriptCallback = onFinalTranscript
        onErrorCallback = onError

        val bcp47 = VoiceLanguageManager.toBcp47Tag(languageCode)

        runCatching {
            val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (sessionId != activeSessionId) return
                    _uiState.update {
                        it.copy(
                            status = VoiceRecognitionStatus.LISTENING,
                            partialTranscript = "",
                            finalTranscript = "",
                            errorMessage = null,
                            languageCode = languageCode,
                            isOfflineRecognition = preferOffline
                        )
                    }
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    if (sessionId != activeSessionId) return
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _uiState.update { it.copy(rmsDb = rmsdB, normalizedLevel = normalized) }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    if (sessionId != activeSessionId) return
                    _uiState.update {
                        it.copy(
                            status = VoiceRecognitionStatus.PROCESSING,
                            normalizedLevel = 0.1f
                        )
                    }
                }

                override fun onError(error: Int) {
                    if (sessionId != activeSessionId) return
                    val (code, status, friendly) = mapSpeechError(error)
                    _uiState.update {
                        it.copy(
                            status = status,
                            normalizedLevel = 0f,
                            errorMessage = friendly
                        )
                    }
                    onErrorCallback?.invoke(code, friendly)
                }

                override fun onResults(results: Bundle?) {
                    if (sessionId != activeSessionId) return
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                    val topText = matches.firstOrNull().orEmpty().trim()
                    val topScore = scores?.firstOrNull()?.takeIf { it >= 0f } ?: if (topText.isNotBlank()) 0.85f else 0f

                    if (topText.isBlank()) {
                        val msg = "Didn't catch that clearly. Tap Speak to try again."
                        _uiState.update {
                            it.copy(
                                status = VoiceRecognitionStatus.SILENCE_TIMEOUT,
                                normalizedLevel = 0f,
                                errorMessage = msg
                            )
                        }
                        onErrorCallback?.invoke("STT_EMPTY_RESULT", msg)
                    } else {
                        _uiState.update {
                            it.copy(
                                status = VoiceRecognitionStatus.RECOGNIZED,
                                finalTranscript = topText,
                                partialTranscript = topText,
                                confidence = topScore,
                                normalizedLevel = 0f,
                                errorMessage = null
                            )
                        }
                        onFinalTranscriptCallback?.invoke(topText, topScore)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (sessionId != activeSessionId) return
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .trim()
                    if (partial.isNotBlank()) {
                        _uiState.update { it.copy(partialTranscript = partial) }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, bcp47)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                if (preferOffline && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            sr.startListening(intent)
        }.onFailure { err ->
            val msg = err.message ?: "Unable to start microphone recognition."
            _uiState.update {
                it.copy(
                    status = VoiceRecognitionStatus.ERROR,
                    errorMessage = msg
                )
            }
            onError("STT_START_FAILED", msg)
        }
    }

    fun stopListening() {
        runCatching { recognizer?.stopListening() }
        _uiState.update {
            if (it.status == VoiceRecognitionStatus.LISTENING) {
                it.copy(status = VoiceRecognitionStatus.PROCESSING, normalizedLevel = 0f)
            } else {
                it
            }
        }
    }

    fun resetToIdle() {
        activeSessionId = ""
        stopAndDestroyRecognizer()
        _uiState.update {
            VoiceRecognitionUiState(
                status = VoiceRecognitionStatus.IDLE,
                hasMicPermission = it.hasMicPermission,
                languageCode = it.languageCode
            )
        }
    }

    private fun stopAndDestroyRecognizer() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    fun release() {
        activeSessionId = ""
        onFinalTranscriptCallback = null
        onErrorCallback = null
        stopAndDestroyRecognizer()
    }

    private fun mapSpeechError(error: Int): Triple<String, VoiceRecognitionStatus, String> {
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO ->
                Triple("STT_AUDIO", VoiceRecognitionStatus.ERROR, "Microphone audio capture error. Check device audio input.")
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                Triple("STT_PERMISSION", VoiceRecognitionStatus.ERROR, "Microphone permission is required for voice input.")
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                Triple("STT_NETWORK", VoiceRecognitionStatus.ERROR, "Network unavailable for cloud speech recognition. Try offline mode or tap buttons.")
            SpeechRecognizer.ERROR_NO_MATCH ->
                Triple("STT_NO_MATCH", VoiceRecognitionStatus.AMBIGUOUS, "Could not match speech clearly. Speak slowly or use tap controls.")
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                Triple("STT_TIMEOUT", VoiceRecognitionStatus.SILENCE_TIMEOUT, "Listening timed out due to silence. Tap Speak to try again.")
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                Triple("STT_BUSY", VoiceRecognitionStatus.ERROR, "Speech recognizer is busy. Wait a moment and tap Speak again.")
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                Triple("STT_LANG_UNAVAILABLE", VoiceRecognitionStatus.ERROR, "Selected speech language pack is unavailable on device; switch to English or install offline voice.")
            else ->
                Triple("STT_ERROR_$error", VoiceRecognitionStatus.ERROR, "Speech recognition interrupted ($error). Tap Speak to retry.")
        }
    }
}
