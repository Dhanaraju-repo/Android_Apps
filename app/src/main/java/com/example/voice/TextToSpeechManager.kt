package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.voice.model.VoiceConstants
import com.example.voice.model.VoiceAudioProfile
import com.example.voice.model.VoiceEqualizerPreset
import com.example.voice.model.VoiceHighlightPosition
import com.example.voice.model.VoiceHighlightType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class TtsVoiceOption(
    val name: String,
    val displayName: String,
    val gender: String,
    val quality: Int,
    val requiresNetwork: Boolean
) {
    val qualityLabel: String
        get() = if (quality >= Voice.QUALITY_VERY_HIGH) "Enhanced" else "Standard"
}

/**
 * Converts article/UI text into safe spoken text.
 * Markdown links and visible HTML are reduced to their meaningful labels; URL destinations
 * and raw website addresses are never sent to the TTS engine.
 */
object VoiceSpeechSanitizer {
    fun sanitize(text: String): String {
        if (text.isBlank()) return ""
        var out = text
            .replace(Regex("<script\\b[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<(?:style|nav|header|footer|aside|iframe|form)\\b[^>]*>[\\s\\S]*?</(?:style|nav|header|footer|aside|iframe|form)>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\[([^\\]]+)\\]\\((?:learning://article/|https?://)[^)\\s]+\\)", RegexOption.IGNORE_CASE), "$1")
            .replace(Regex("!\\[([^\\]]*)\\]\\((?:https?://[^)\\s]+|learning://[^)\\s]+)\\)", RegexOption.IGNORE_CASE), "$1")
            .replace(Regex("(?i)\\b(?:https?://|www\\.)[^\\s,;]+"), " ")
            .replace(Regex("(?i)\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)+/[A-Za-z0-9._~:/?#@!$&'()*+,;=%-]*"), " ")
            .replace(Regex("[*_`#>|]"), " ")
            .replace(Regex("\\b(?:www\\.)?[a-z0-9-]+\\.(?:com|org|net|in|gov\\.in|co\\.in|edu)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return out
    }
}

/**
 * Manages Text-to-Speech synthesis with sentence/paragraph chunking, playback speeds
 * (0.75x..2.0x), pitch control, pause/resume/repeat/chunk stepping, and optional R2 cached
 * audio playback with seamless fallback to native Android TTS.
 *
 * Supports synchronized word-level highlighting by speaking words in sequence with
 * utterance-id tracking, and publishes a [VoiceHighlightPosition] state flow for UI binding.
 */
class TextToSpeechManager(
    context: Context
) {
    companion object {
        private const val TAG = "TextToSpeechManager"
        private const val DEFAULT_CHUNK_MAX_CHARS = 320
        // Estimated milliseconds per word at 1.0x speed for fallback timing
        private const val ESTIMATED_MS_PER_WORD = 450L

        fun splitIntoChunks(rawText: String, maxChars: Int = DEFAULT_CHUNK_MAX_CHARS): List<String> {
            val clean = VoiceSpeechSanitizer.sanitize(rawText)
                .replace(Regex("\\s+"), " ")
                .trim()
            if (clean.isBlank()) return emptyList()
            if (clean.length <= maxChars) return listOf(clean)

            val sentences = clean.split(Regex("(?<=[.!?।॥\\n])\\s+"))
            val chunks = mutableListOf<String>()
            val current = StringBuilder()

            for (sentence in sentences) {
                val trimmed = sentence.trim()
                if (trimmed.isBlank()) continue
                if (trimmed.length > maxChars) {
                    if (current.isNotEmpty()) {
                        chunks.add(current.toString().trim())
                        current.clear()
                    }
                    // Hard-split exceptionally long clauses at word boundaries
                    val words = trimmed.split(" ")
                    val piece = StringBuilder()
                    for (word in words) {
                        if (piece.length + word.length + 1 > maxChars && piece.isNotEmpty()) {
                            chunks.add(piece.toString().trim())
                            piece.clear()
                        }
                        if (piece.isNotEmpty()) piece.append(' ')
                        piece.append(word)
                    }
                    if (piece.isNotEmpty()) chunks.add(piece.toString().trim())
                } else if (current.length + trimmed.length + 1 > maxChars) {
                    if (current.isNotEmpty()) {
                        chunks.add(current.toString().trim())
                        current.clear()
                    }
                    current.append(trimmed)
                } else {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(trimmed)
                }
            }
            if (current.isNotEmpty()) {
                chunks.add(current.toString().trim())
            }
            return chunks
        }
    }

    interface Listener {
        fun onChunkStarted(chunkIndex: Int, totalChunks: Int, chunkText: String)
        fun onAllChunksCompleted()
        fun onError(errorCode: String, message: String)
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var previewEngine: TextToSpeech? = null
    private var previewPlayer: MediaPlayer? = null
    private var previewSourceFile: File? = null
    private var previewProcessedFile: File? = null
    private var previewCompletion: (() -> Unit)? = null

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _usingCachedAudio = MutableStateFlow(false)
    val usingCachedAudio: StateFlow<Boolean> = _usingCachedAudio.asStateFlow()
    private val _spectrumLevels = MutableStateFlow(List(10) { 0f })
    val spectrumLevels: StateFlow<List<Float>> = _spectrumLevels.asStateFlow()
    private val _processingWarning = MutableStateFlow<String?>(null)
    val processingWarning: StateFlow<String?> = _processingWarning.asStateFlow()

    private var currentLocale: Locale = VoiceLanguageManager.toLocale("en")
    private var currentSpeed: Float = 1.0f
    private var currentPitch: Float = 1.0f
    private var preferredVoiceName: String = ""
    private var preferredVoiceGender: String = "FEMALE"

    private var chunks: List<String> = emptyList()
    private var currentChunkIndex: Int = 0
    private var isPaused: Boolean = false
    private var activeUtteranceId: String = ""
    private var listener: Listener? = null

    // Word-level highlighting state
    private var highlightWords: List<String> = emptyList()
    private var highlightWordIndex: Int = 0
    private var highlightBaseWordIndex: Int = 0
    private var highlightedFullText: String = ""
    @Volatile
    private var hasReceivedRangeStart = false
    private var activeHighlightType: VoiceHighlightType = VoiceHighlightType.SENTENCE
    private var onWordHighlightCallback: ((Int, Int, String) -> Unit)? = null
    private var onHighlightComplete: (() -> Unit)? = null
    private var highlightJob: kotlinx.coroutines.Job? = null
    private var spectrumPlaybackJob: kotlinx.coroutines.Job? = null
    private val _highlightPosition = MutableStateFlow(VoiceHighlightPosition())
    val highlightPosition: StateFlow<VoiceHighlightPosition> = _highlightPosition.asStateFlow()

    private val highlightWordMap = ConcurrentHashMap<String, Int>() // utteranceId -> word index

    private var currentVolume: Float = 1.0f
    private var audioProfile: VoiceAudioProfile =
        VoiceAudioProfile.forPreset(VoiceEqualizerPreset.NATURAL_VOICE)
    @Volatile
    private var activeSynthesisId: String = ""
    private var sourceAudioFile: File? = null
    private var processedAudioFile: File? = null
    private var spectrumFrames: List<FloatArray> = emptyList()

    init {
        initTtsEngine()
    }

    private fun initTtsEngine() {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    _isInitialized.value = true
                    tts?.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    applyLanguageInternal(currentLocale)
                    applyPreferredVoice()
                    tts?.setSpeechRate(currentSpeed)
                    tts?.setPitch(currentPitch)
                    attachProgressListener()
                } else {
                    _isInitialized.value = false
                    listener?.onError("TTS_INIT_FAILED", "Text-to-Speech engine failed to initialize (code $status).")
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Unable to create TextToSpeech engine: ${err.message}")
            _isInitialized.value = false
        }
    }

    private fun attachProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId != activeUtteranceId) return
                scope.launch {
                    _isSpeaking.value = true
                    val text = chunks.getOrNull(currentChunkIndex).orEmpty()
                    listener?.onChunkStarted(currentChunkIndex, chunks.size, text)
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == activeSynthesisId) {
                    processSynthesizedChunk(utteranceId.orEmpty())
                    return
                }
                if (utteranceId != activeUtteranceId) return
                scope.launch {
                    if (isPaused) return@launch
                    finishCurrentChunk()
                }
            }

            override fun onRangeStart(
                utteranceId: String?,
                charIndex: Int,
                charLength: Int,
                frame: Int
            ) {
                if (utteranceId != activeUtteranceId || highlightWords.isEmpty()) return
                hasReceivedRangeStart = true
                val chunk = chunks.getOrNull(currentChunkIndex).orEmpty()
                val wordsBeforeChunk = chunks.take(currentChunkIndex).sumOf { extractWords(it).size }
                val wordsBeforeRange = extractWords(chunk.take(charIndex.coerceIn(0, chunk.length))).size
                val wordIndex = (highlightBaseWordIndex + wordsBeforeChunk + wordsBeforeRange)
                    .coerceIn(0, (highlightWords.size - 1).coerceAtLeast(0))
                scope.launch { publishHighlightedWord(wordIndex) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == activeSynthesisId) {
                    fallBackToDirectTts(utteranceId.orEmpty(), "Speech synthesis to file failed.")
                    return
                }
                if (utteranceId != activeUtteranceId) return
                scope.launch {
                    _isSpeaking.value = false
                    listener?.onError("TTS_SPEAK_ERROR", "Speech synthesis failed for this segment.")
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId == activeSynthesisId) {
                    fallBackToDirectTts(utteranceId.orEmpty(), "Speech synthesis to file failed ($errorCode).")
                    return
                }
                if (utteranceId != activeUtteranceId) return
                scope.launch {
                    _isSpeaking.value = false
                    listener?.onError("TTS_ERROR_$errorCode", "Text-to-Speech playback error ($errorCode).")
                }
            }
        })
    }

    fun setListener(callback: Listener?) {
        listener = callback
    }

    fun getRawTtsInstance(): TextToSpeech? = tts

    fun setVoiceGender(languageCode: String, gender: String): Boolean {
        preferredVoiceName = ""
        preferredVoiceGender = gender
        return setLanguage(languageCode)
    }

    private fun applyPreferredVoice(): Boolean {
        val engine = tts ?: return false
        val locale = currentLocale
        val voices = runCatching { engine.voices }.getOrNull() ?: return false
        val matchingVoice = voices.firstOrNull {
            it.name == preferredVoiceName &&
                it.locale.language.equals(locale.language, ignoreCase = true)
        } ?: voices.firstOrNull { voice ->
            voice.locale.language.equals(locale.language, ignoreCase = true) &&
                when (preferredVoiceGender.uppercase(Locale.ROOT)) {
                    "MALE" -> voice.name.contains("male", ignoreCase = true) &&
                        !voice.name.contains("female", ignoreCase = true)
                    "FEMALE" -> voice.name.contains("female", ignoreCase = true)
                    else -> false
                }
        } ?: voices.filter { it.locale.language.equals(locale.language, ignoreCase = true) }
            .maxByOrNull { it.quality }
        if (matchingVoice == null) return false
        return runCatching {
            engine.voice = matchingVoice
            true
        }.getOrDefault(false)
    }

    fun availableVoices(languageCode: String): List<TtsVoiceOption> {
        val locale = VoiceLanguageManager.toLocale(languageCode)
        return runCatching { tts?.voices.orEmpty() }
            .getOrDefault(emptySet())
            .filter { it.locale.language.equals(locale.language, ignoreCase = true) }
            .map { voice ->
                val lowerName = voice.name.lowercase(Locale.ROOT)
                val gender = when {
                    "female" in lowerName || lowerName.contains("fem") -> "FEMALE"
                    "male" in lowerName && "female" !in lowerName -> "MALE"
                    else -> "UNKNOWN"
                }
                TtsVoiceOption(
                    name = voice.name,
                    displayName = voice.name.substringAfterLast('-').replace('_', ' ').ifBlank { voice.name },
                    gender = gender,
                    quality = voice.quality,
                    requiresNetwork = voice.isNetworkConnectionRequired
                )
            }
            .sortedWith(compareByDescending<TtsVoiceOption> { it.quality }.thenBy { it.requiresNetwork }.thenBy { it.displayName })
    }

    fun setVoice(languageCode: String, voiceName: String, gender: String): Boolean {
        preferredVoiceName = voiceName
        preferredVoiceGender = gender
        val locale = VoiceLanguageManager.toLocale(languageCode)
        currentLocale = locale
        applyLanguageInternal(locale)
        return applyPreferredVoice()
    }

    fun setLanguage(languageCode: String): Boolean {
        val locale = VoiceLanguageManager.toLocale(languageCode)
        currentLocale = locale
        val isSupported = applyLanguageInternal(locale)
        if (isSupported) applyPreferredVoice()
        return isSupported
    }

    fun previewVoice(
        languageCode: String,
        voiceName: String,
        gender: String,
        text: String,
        speed: Float = currentSpeed,
        volume: Float = currentVolume,
        profile: VoiceAudioProfile = VoiceAudioProfile.forPreset(VoiceEqualizerPreset.NATURAL_VOICE),
        onComplete: () -> Unit = {}
    ) {
        stopVoicePreview()
        previewCompletion = onComplete
        lateinit var engine: TextToSpeech
        engine = TextToSpeech(appContext) { status ->
            if (previewEngine !== engine) return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                finishVoicePreview(engine)
                return@TextToSpeech
            }
            val locale = VoiceLanguageManager.toLocale(languageCode)
            engine.setLanguage(locale)
            val selected = if (voiceName.isNotBlank()) {
                runCatching { engine.voices.firstOrNull { it.name == voiceName } }.getOrNull()
            } else {
                val candidates = runCatching { engine.voices }.getOrNull().orEmpty()
                    .filter { it.locale.language.equals(locale.language, ignoreCase = true) }
                candidates.firstOrNull { voice ->
                    val name = voice.name.lowercase(Locale.ROOT)
                    when (gender.uppercase(Locale.ROOT)) {
                        "MALE" -> "male" in name && "female" !in name
                        "FEMALE" -> "female" in name
                        else -> false
                    }
                } ?: candidates.maxByOrNull { it.quality }
            }
            if (selected != null) runCatching { engine.voice = selected }
            engine.setSpeechRate(if (profile.requiresDsp) 1.0f else speed.coerceIn(0.5f, 2.0f))
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (profile.requiresDsp && utteranceId == previewSourceFile?.nameWithoutExtension) {
                        processPreviewFile(engine, speed, volume, profile)
                    } else {
                        finishVoicePreview(engine)
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    finishVoicePreview(engine)
                }
            })
            if (profile.requiresDsp) {
                val id = "voice_preview_${UUID.randomUUID()}"
                val directory = File(appContext.cacheDir, "voice_equalizer").apply { mkdirs() }
                previewSourceFile = File(directory, "$id.wav")
                previewProcessedFile = File(directory, "$id-processed.wav")
                val result = engine.synthesizeToFile(
                    text,
                    Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id) },
                    previewSourceFile!!,
                    id
                )
                if (result == TextToSpeech.ERROR) finishVoicePreview(engine)
            } else {
                val id = "voice_preview_${UUID.randomUUID()}"
                val result = engine.speak(
                    text,
                    TextToSpeech.QUEUE_FLUSH,
                    Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id) },
                    id
                )
                if (result == TextToSpeech.ERROR) finishVoicePreview(engine)
            }
        }
        previewEngine = engine
    }

    private fun processPreviewFile(
        engine: TextToSpeech,
        speed: Float,
        volume: Float,
        profile: VoiceAudioProfile
    ) {
        val source = previewSourceFile ?: return finishVoicePreview(engine)
        val output = previewProcessedFile ?: return finishVoicePreview(engine)
        scope.launch {
            val audioFile = try {
                withContext(Dispatchers.IO) {
                    VoiceAudioDspProcessor.process(source, output, profile).file
                }
            } catch (error: Exception) {
                _processingWarning.value = "DSP preview unavailable; previewing standard voice (${error.message ?: "unknown format"})."
                source
            }
            withContext(Dispatchers.Main.immediate) {
                if (previewEngine !== engine) return@withContext
                runCatching {
                    previewPlayer = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        setDataSource(audioFile.absolutePath)
                        setOnPreparedListener { player ->
                            runCatching { player.playbackParams = player.playbackParams.setSpeed(speed.coerceIn(0.5f, 2.0f)) }
                            player.setVolume(volume.coerceIn(0f, 1f), volume.coerceIn(0f, 1f))
                            player.start()
                        }
                        setOnCompletionListener { finishVoicePreview(engine) }
                        setOnErrorListener { _, _, _ ->
                            finishVoicePreview(engine)
                            true
                        }
                        prepareAsync()
                    }
                }.onFailure {
                    _processingWarning.value = "Could not play the equalizer preview: ${it.message ?: "audio error"}"
                    finishVoicePreview(engine)
                }
            }
        }
    }

    private fun finishVoicePreview(engine: TextToSpeech) {
        if (previewEngine !== engine) return
        previewEngine = null
        runCatching { engine.stop() }
        runCatching { engine.shutdown() }
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        previewSourceFile?.delete()
        previewProcessedFile?.takeIf { it != previewSourceFile }?.delete()
        previewSourceFile = null
        previewProcessedFile = null
        val completion = previewCompletion
        previewCompletion = null
        completion?.invoke()
    }

    fun stopVoicePreview() {
        val engine = previewEngine
        if (engine != null) {
            previewCompletion = null
            previewEngine = null
            runCatching { engine.stop() }
            runCatching { engine.shutdown() }
        }
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        previewSourceFile?.delete()
        previewProcessedFile?.takeIf { it != previewSourceFile }?.delete()
        previewSourceFile = null
        previewProcessedFile = null
    }

    private fun applyLanguageInternal(locale: Locale): Boolean {
        val engine = tts ?: return false
        val res = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { engine.setLanguage(Locale.forLanguageTag("en-IN")) }
            return false
        }
        return true
    }

    fun setSpeed(speed: Float) {
        currentSpeed = VoiceConstants.SUPPORTED_SPEEDS.minByOrNull { kotlin.math.abs(it - speed) } ?: 1.0f
        runCatching { tts?.setSpeechRate(currentSpeed) }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            runCatching {
                mediaPlayer?.let { mp ->
                    if (mp.isPlaying) {
                        mp.playbackParams = mp.playbackParams.setSpeed(currentSpeed)
                    }
                }
            }
        }
        if (_isSpeaking.value && !isPaused && !_usingCachedAudio.value) {
            // Re-speak active chunk at new speed cleanly
            speakCurrentChunkInternal()
        }
    }

    fun setPitch(pitch: Float) {
        currentPitch = pitch.coerceIn(0.75f, 1.35f)
        runCatching { tts?.setPitch(currentPitch) }
    }

    fun setVolume(volume: Float) {
        currentVolume = volume.coerceIn(0.0f, 1.0f)
        // TTS doesn't have direct volume; we control via stream on MediaPlayer if cached
        runCatching {
            mediaPlayer?.let { mp ->
                mp.setVolume(currentVolume, currentVolume)
            }
        }
    }

    // ========================================================================================
    // WORD-LEVEL HIGHLIGHTING
    // ========================================================================================

    /**
     * Speaks text and synchronizes word-level highlighting.
     * Splits text into words, speaks each word via TTS with QUEUE_ADD so the engine
     * processes them sequentially, and publishes [VoiceHighlightPosition] updates.
     * Falls back to sentence-level timing when per-word utterance tracking is unavailable.
     */
    fun speakWithWordHighlight(
        text: String,
        languageCode: String,
        highlightType: VoiceHighlightType,
        onWordHighlight: ((Int, Int, String) -> Unit)? = null,
        onComplete: (() -> Unit)? = null,
        startWordIndex: Int = 0
    ) {
        highlightJob?.cancel()
        highlightJob = null
        setLanguage(languageCode)
        val spokenText = VoiceSpeechSanitizer.sanitize(text)

        val words = extractWords(spokenText)
        if (words.isEmpty()) {
            onComplete?.invoke()
            return
        }

        highlightWords = words
        hasReceivedRangeStart = false
        val safeStartWord = startWordIndex.coerceIn(0, words.lastIndex)
        highlightWordIndex = safeStartWord
        highlightBaseWordIndex = safeStartWord
        highlightedFullText = spokenText
        activeHighlightType = highlightType
        onWordHighlightCallback = onWordHighlight
        onHighlightComplete = onComplete
        _highlightPosition.value = VoiceHighlightPosition(
            wordIndex = safeStartWord,
            totalWords = words.size,
            currentWord = words[safeStartWord],
            highlightType = highlightType,
            isSpeaking = true
        )
        onWordHighlight?.invoke(safeStartWord, words.size, words[safeStartWord])

        val suffixText = spokenText.substringAfterWordIndex(safeStartWord)
        val chunksList = splitIntoChunks(suffixText)
        if (chunksList.isEmpty()) {
            finishHighlight()
            return
        }

        chunks = chunksList
        currentChunkIndex = 0
        isPaused = false
        _usingCachedAudio.value = false

        if (!audioProfile.requiresDsp) startEstimatedHighlightTicker(safeStartWord)

        speakCurrentChunkInternal()
    }

    private fun startEstimatedHighlightTicker(startWord: Int) {
        highlightJob?.cancel()
        highlightJob = scope.launch {
            val speedFactor = currentSpeed.coerceAtLeast(0.1f)
            var wordIndex = startWord
            while (wordIndex < highlightWords.size && !isPaused) {
                if (!hasReceivedRangeStart) publishHighlightedWord(wordIndex)
                delay((ESTIMATED_MS_PER_WORD / speedFactor).toLong().coerceAtLeast(100L))
                if (!hasReceivedRangeStart) wordIndex++
            }
        }
    }

    fun setAudioProfile(profile: VoiceAudioProfile) {
        val normalized = profile.normalized()
        if (audioProfile == normalized) return
        val wasSpeaking = _isSpeaking.value
        val wasPaused = isPaused
        val highlightedText = highlightedFullText
        val currentWord = highlightWordIndex
        val highlightType = activeHighlightType
        val highlightCallback = onWordHighlightCallback
        val completeCallback = onHighlightComplete
        val currentChunk = chunks.getOrNull(currentChunkIndex)
        audioProfile = normalized
        if (!wasSpeaking && !wasPaused) return

        stopInternal()
        if (highlightedText.isNotBlank() && highlightWords.isNotEmpty()) {
            speakWithWordHighlight(
                highlightedText,
                currentLocale.language,
                highlightType,
                highlightCallback,
                completeCallback,
                currentWord
            )
        } else if (!currentChunk.isNullOrBlank()) {
            isPaused = false
            speakCurrentChunkInternal()
        }
        if (wasPaused) pause()
    }

    private fun String.substringAfterWordIndex(wordIndex: Int): String {
        val wordMatches = Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*").findAll(this).toList()
        val start = wordMatches.getOrNull(wordIndex)?.range?.first ?: return ""
        return substring(start)
    }

    private fun publishHighlightedWord(wordIndex: Int) {
        val word = highlightWords.getOrNull(wordIndex) ?: return
        highlightWordIndex = wordIndex
        _highlightPosition.value = VoiceHighlightPosition(
            wordIndex = wordIndex,
            totalWords = highlightWords.size,
            currentWord = word,
            highlightType = activeHighlightType,
            isSpeaking = true
        )
        onWordHighlightCallback?.invoke(wordIndex, highlightWords.size, word)
    }

    private fun finishHighlight() {
        highlightJob?.cancel()
        highlightJob = null
        _highlightPosition.value = _highlightPosition.value.copy(
            wordIndex = highlightWords.size,
            totalWords = highlightWords.size,
            currentWord = "",
            isSpeaking = false
        )
        onHighlightComplete?.invoke()
        onHighlightComplete = null
        onWordHighlightCallback = null
        highlightedFullText = ""
    }

    private fun extractWords(text: String): List<String> {
        return Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*")
            .findAll(text)
            .map { it.value }
            .toList()
    }

    fun stopHighlightJob() {
        highlightJob?.cancel()
        highlightJob = null
        highlightWords = emptyList()
        highlightWordIndex = 0
        highlightBaseWordIndex = 0
        highlightedFullText = ""
        onWordHighlightCallback = null
        onHighlightComplete = null
        _highlightPosition.value = _highlightPosition.value.copy(
            wordIndex = 0,
            totalWords = 0,
            currentWord = "",
            isSpeaking = false
        )
    }

    fun pauseHighlight() {
        // Highlight job continues but pauses are handled by TTS pause
    }

    fun resumeHighlight() {
        // Resume handled by TTS resume
    }

    // Override speakText to also accept highlight callback
    fun speakText(
        text: String,
        languageCode: String,
        startChunkIndex: Int = 0,
        cachedAudioUrl: String? = null,
        highlightEnabled: Boolean = false,
        highlightType: VoiceHighlightType = VoiceHighlightType.SENTENCE,
        onWordHighlight: ((Int, Int, String) -> Unit)? = null,
        onComplete: (() -> Unit)? = null,
        startWordIndex: Int = 0
    ) {
        if (highlightEnabled) {
            speakWithWordHighlight(text, languageCode, highlightType, onWordHighlight, onComplete, startWordIndex)
            return
        }
        // Original behavior
        stopInternal()
        setLanguage(languageCode)
        chunks = splitIntoChunks(text)
        currentChunkIndex = startChunkIndex.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))
        isPaused = false

        if (!cachedAudioUrl.isNullOrBlank()) {
            val startedCached = tryPlayCachedAudio(cachedAudioUrl)
            if (startedCached) return
        }

        _usingCachedAudio.value = false
        if (chunks.isEmpty()) {
            _isSpeaking.value = false
            listener?.onAllChunksCompleted()
            return
        }
        speakCurrentChunkInternal()
    }

    fun speakText(
        text: String,
        languageCode: String,
        startChunkIndex: Int = 0,
        cachedAudioUrl: String? = null
    ) {
        stopInternal()
        setLanguage(languageCode)
        chunks = splitIntoChunks(text)
        currentChunkIndex = startChunkIndex.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))
        isPaused = false

        if (!cachedAudioUrl.isNullOrBlank()) {
            val startedCached = tryPlayCachedAudio(cachedAudioUrl)
            if (startedCached) return
        }

        _usingCachedAudio.value = false
        if (chunks.isEmpty()) {
            _isSpeaking.value = false
            listener?.onAllChunksCompleted()
            return
        }
        speakCurrentChunkInternal()
    }

    private fun tryPlayCachedAudio(url: String): Boolean {
        return runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { mp ->
                    _usingCachedAudio.value = true
                    _isSpeaking.value = true
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                        runCatching { mp.playbackParams = mp.playbackParams.setSpeed(currentSpeed) }
                    }
                    mp.start()
                    listener?.onChunkStarted(0, chunks.size.coerceAtLeast(1), chunks.firstOrNull().orEmpty())
                }
                setOnCompletionListener {
                    _usingCachedAudio.value = false
                    _isSpeaking.value = false
                    listener?.onAllChunksCompleted()
                }
                setOnErrorListener { _, _, _ ->
                    // Graceful fallback to native TTS
                    _usingCachedAudio.value = false
                    releaseMediaPlayer()
                    if (chunks.isNotEmpty()) {
                        speakCurrentChunkInternal()
                    } else {
                        listener?.onError("AUDIO_CACHE_FALLBACK", "Cached audio failed; switched to device TTS.")
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
            true
        }.getOrElse {
            releaseMediaPlayer()
            false
        }
    }

    private fun speakCurrentChunkInternal() {
        val text = chunks.getOrNull(currentChunkIndex).orEmpty()
        if (text.isBlank()) {
            _isSpeaking.value = false
            listener?.onAllChunksCompleted()
            return
        }
        val engine = tts
        if (engine == null || !_isInitialized.value) {
            listener?.onError("TTS_NOT_READY", "Text-to-Speech engine is initializing.")
            return
        }
        if (audioProfile.requiresDsp) {
            synthesizeCurrentChunkToFile(engine, text)
            return
        }
        speakDirect(text)
    }

    private fun speakDirect(text: String) {
        val engine = tts
        if (engine == null || !_isInitialized.value) {
            listener?.onError("TTS_NOT_READY", "Text-to-Speech engine is initializing.")
            return
        }
        _usingCachedAudio.value = false
        activeUtteranceId = UUID.randomUUID().toString()
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, activeUtteranceId)
        }
        runCatching { engine.setSpeechRate(currentSpeed) }
        runCatching { engine.setPitch(currentPitch) }
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, activeUtteranceId)
        if (result == TextToSpeech.ERROR) {
            _isSpeaking.value = false
            listener?.onError("TTS_SPEAK_ERROR", "Unable to start speech synthesis.")
        } else {
            _isSpeaking.value = true
            if (audioProfile.requiresDsp && highlightWords.isNotEmpty()) {
                startEstimatedHighlightTicker(highlightWordIndex)
            }
        }
    }

    private fun synthesizeCurrentChunkToFile(engine: TextToSpeech, text: String) {
        val id = "voice_dsp_${UUID.randomUUID()}"
        val directory = File(appContext.cacheDir, "voice_equalizer").apply { mkdirs() }
        cleanupDspFiles()
        sourceAudioFile = File(directory, "$id-source.wav")
        processedAudioFile = File(directory, "$id-processed.wav")
        activeSynthesisId = id
        activeUtteranceId = ""
        hasReceivedRangeStart = false
        _processingWarning.value = null
        engine.setSpeechRate(1.0f)
        engine.setPitch(currentPitch)
        val result = engine.synthesizeToFile(
            text,
            Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id) },
            sourceAudioFile!!,
            id
        )
        if (result == TextToSpeech.ERROR) {
            fallBackToDirectTts(id, "This speech engine cannot synthesize audio for equalizer processing.")
        }
    }

    private fun processSynthesizedChunk(id: String) {
        if (id != activeSynthesisId) return
        val input = sourceAudioFile ?: return
        val output = processedAudioFile ?: return
        val profile = audioProfile
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    VoiceAudioDspProcessor.process(input, output, profile)
                }
            } catch (error: Exception) {
                _processingWarning.value = "DSP format unsupported; playing unprocessed voice (${error.message ?: "unknown format"})."
                VoiceDspResult(input, 0L, emptyList())
            }
            withContext(Dispatchers.Main.immediate) {
                if (id != activeSynthesisId || isPaused) {
                    cleanupDspFiles()
                    return@withContext
                }
                activeSynthesisId = ""
                startProcessedPlayback(result)
            }
        }
    }

    private fun startProcessedPlayback(result: VoiceDspResult) {
        spectrumFrames = result.spectrumFrames
        releaseMediaPlayer()
        try {
            val player = MediaPlayer()
            mediaPlayer = player
            player.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(result.file.absolutePath)
                setOnPreparedListener { prepared ->
                    if (isPaused) {
                        releaseMediaPlayer()
                        cleanupDspFiles()
                        return@setOnPreparedListener
                    }
                    _usingCachedAudio.value = true
                    _isSpeaking.value = true
                    runCatching { prepared.playbackParams = prepared.playbackParams.setSpeed(currentSpeed) }
                    prepared.setVolume(currentVolume, currentVolume)
                    prepared.start()
                    listener?.onChunkStarted(currentChunkIndex, chunks.size, chunks.getOrNull(currentChunkIndex).orEmpty())
                    startSpectrumPlayback(prepared, result.spectrumFrames)
                    if (highlightWords.isNotEmpty()) startDspHighlightTicker(prepared, result.durationMs)
                }
                setOnCompletionListener {
                    _usingCachedAudio.value = false
                    _isSpeaking.value = false
                    stopSpectrumPlayback()
                    highlightJob?.cancel()
                    highlightJob = null
                    cleanupDspFiles()
                    finishCurrentChunk()
                }
                setOnErrorListener { _, _, _ ->
                    _usingCachedAudio.value = false
                    _isSpeaking.value = false
                    stopSpectrumPlayback()
                    _processingWarning.value = "Processed playback failed; using standard TTS for this segment."
                    releaseMediaPlayer()
                    cleanupDspFiles()
                    speakDirect(chunks.getOrNull(currentChunkIndex).orEmpty())
                    true
                }
                prepareAsync()
            }
        } catch (error: Exception) {
            _processingWarning.value = "Processed playback unavailable; using standard TTS (${error.message ?: "audio error"})."
            releaseMediaPlayer()
            cleanupDspFiles()
            speakDirect(chunks.getOrNull(currentChunkIndex).orEmpty())
        }
    }

    private fun startDspHighlightTicker(player: MediaPlayer, durationMs: Long) {
        val chunkWordCount = extractWords(chunks.getOrNull(currentChunkIndex).orEmpty()).size
        val firstWord = highlightBaseWordIndex +
            chunks.take(currentChunkIndex).sumOf { extractWords(it).size }
        if (chunkWordCount == 0) return
        highlightJob?.cancel()
        highlightJob = scope.launch {
            while (_usingCachedAudio.value && !isPaused) {
                val duration = durationMs.takeIf { it > 0 } ?: player.duration.toLong()
                val position = player.currentPosition.toLong()
                val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                val offset = (fraction * chunkWordCount).toInt().coerceIn(0, chunkWordCount - 1)
                publishHighlightedWord((firstWord + offset).coerceAtMost(highlightWords.lastIndex))
                delay(50L)
            }
        }
    }

    private fun startSpectrumPlayback(player: MediaPlayer, frames: List<FloatArray>) {
        spectrumPlaybackJob?.cancel()
        if (frames.isEmpty()) {
            _spectrumLevels.value = List(10) { 0f }
            return
        }
        spectrumPlaybackJob = scope.launch {
            while (_usingCachedAudio.value && player.isPlaying) {
                val frameIndex = (player.currentPosition / 50).coerceIn(0, frames.lastIndex)
                _spectrumLevels.value = frames[frameIndex].toList()
                delay(50L)
            }
        }
    }

    private fun stopSpectrumPlayback() {
        spectrumPlaybackJob?.cancel()
        spectrumPlaybackJob = null
        _spectrumLevels.value = List(10) { 0f }
    }

    private fun finishCurrentChunk() {
        val nextIndex = currentChunkIndex + 1
        if (nextIndex < chunks.size) {
            currentChunkIndex = nextIndex
            speakCurrentChunkInternal()
        } else {
            _isSpeaking.value = false
            finishHighlight()
            listener?.onAllChunksCompleted()
        }
    }

    private fun fallBackToDirectTts(id: String, message: String) {
        scope.launch {
            if (id != activeSynthesisId) return@launch
            activeSynthesisId = ""
            _processingWarning.value = "$message Using standard TTS for this segment."
            cleanupDspFiles()
            speakDirect(chunks.getOrNull(currentChunkIndex).orEmpty())
        }
    }

    private fun cleanupDspFiles() {
        sourceAudioFile?.takeIf { it.exists() }?.delete()
        processedAudioFile?.takeIf { it.exists() && it != sourceAudioFile }?.delete()
        sourceAudioFile = null
        processedAudioFile = null
    }

    fun pause() {
        isPaused = true
        _isSpeaking.value = false
        highlightJob?.cancel()
        highlightJob = null
        stopSpectrumPlayback()
        if (_usingCachedAudio.value) {
            runCatching { mediaPlayer?.takeIf { it.isPlaying }?.pause() }
        } else {
            activeSynthesisId = ""
            activeUtteranceId = ""
            runCatching { tts?.stop() }
            releaseMediaPlayer()
            cleanupDspFiles()
        }
    }

    fun resume() {
        if (!isPaused) return
        val resumeText = highlightedFullText
        val resumeWord = highlightWordIndex
        val resumeType = activeHighlightType
        val resumeCallback = onWordHighlightCallback
        val completeCallback = onHighlightComplete
        isPaused = false
        if (_usingCachedAudio.value && mediaPlayer != null) {
            runCatching {
                mediaPlayer?.start()
                _isSpeaking.value = true
                mediaPlayer?.let {
                    startSpectrumPlayback(it, spectrumFrames)
                    if (highlightWords.isNotEmpty()) startDspHighlightTicker(it, it.duration.toLong())
                }
            }
        } else if (resumeText.isNotBlank() && highlightWords.isNotEmpty()) {
            speakWithWordHighlight(
                text = resumeText,
                languageCode = currentLocale.language,
                highlightType = resumeType,
                onWordHighlight = resumeCallback,
                onComplete = completeCallback,
                startWordIndex = resumeWord
            )
        } else if (chunks.isNotEmpty()) {
            speakCurrentChunkInternal()
        }
    }

    fun repeatCurrentChunk() {
        isPaused = false
        if (_usingCachedAudio.value && mediaPlayer != null) {
            runCatching {
                mediaPlayer?.seekTo(0)
                mediaPlayer?.start()
                _isSpeaking.value = true
            }
        } else if (chunks.isNotEmpty()) {
            speakCurrentChunkInternal()
        }
    }

    fun nextChunk(): Boolean {
        if (currentChunkIndex + 1 >= chunks.size) return false
        currentChunkIndex += 1
        isPaused = false
        speakCurrentChunkInternal()
        return true
    }

    fun previousChunk(): Boolean {
        if (currentChunkIndex <= 0) {
            repeatCurrentChunk()
            return true
        }
        currentChunkIndex -= 1
        isPaused = false
        speakCurrentChunkInternal()
        return true
    }

    fun currentChunkIndex(): Int = currentChunkIndex
    fun totalChunks(): Int = chunks.size

    fun stop() {
        stopInternal()
    }

    private fun stopInternal() {
        isPaused = false
        activeUtteranceId = ""
        activeSynthesisId = ""
        _isSpeaking.value = false
        _usingCachedAudio.value = false
        stopHighlightJob()
        stopSpectrumPlayback()
        runCatching { tts?.stop() }
        releaseMediaPlayer()
        cleanupDspFiles()
    }

    private fun releaseMediaPlayer() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }

    fun release() {
        stopVoicePreview()
        stopInternal()
        runCatching { tts?.shutdown() }
        tts = null
        _isInitialized.value = false
    }
}
