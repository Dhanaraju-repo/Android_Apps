package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.SampleData
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.util.MultilingualExamManager
import com.example.voice.model.*
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

object VoiceLearningManager {
    private const val TAG = "VoiceLearningManager"
    private const val PREFS_NAME = "voice_studio_prefs_v2"
    private const val KEY_SETTINGS = "settings_json"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gson = Gson()
    private val utteranceEpoch = AtomicLong(0L)

    private var appContextRef: Context? = null
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var prefsLoaded = false
    private var rawVoices: List<Voice> = emptyList()
    private var activeRangeStartSeen = false
    private var highlightFallbackJob: Job? = null

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var pausedByTransientFocusLoss = false
    private var pendingStartAfterInit: (() -> Unit)? = null

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    private val _voiceHighlightPosition = MutableStateFlow(VoiceHighlightPosition())
    val voiceHighlightPosition: StateFlow<VoiceHighlightPosition> = _voiceHighlightPosition.asStateFlow()

    private val _voiceStudioSettings = MutableStateFlow(VoiceStudioSettings())
    val voiceStudioSettings: StateFlow<VoiceStudioSettings> = _voiceStudioSettings.asStateFlow()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedByTransientFocusLoss = false
                if (_playbackState.value.status == VoicePlaybackStatus.PLAYING) {
                    pause(abandonFocus = true)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_playbackState.value.status == VoicePlaybackStatus.PLAYING) {
                    pausedByTransientFocusLoss = true
                    pause(abandonFocus = false)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Keep playing cleanly; TTS utterances pause briefly only on full transient loss
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (pausedByTransientFocusLoss && _playbackState.value.status == VoicePlaybackStatus.PAUSED) {
                    pausedByTransientFocusLoss = false
                    appContextRef?.let { resume(it) }
                }
            }
        }
    }

    fun ensureInitialized(context: Context) {
        val ctx = context.applicationContext ?: context
        appContextRef = ctx
        if (audioManager == null) {
            audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }
        if (!prefsLoaded) {
            loadPersistedSettings(ctx)
            prefsLoaded = true
        }
        refreshAppLanguageIdentity()
        refreshAudioOutputLabel()

        if (tts != null) {
            if (isInitialized && rawVoices.isNotEmpty()) {
                refreshFilteredVoices()
            }
            return
        }

        tts = TextToSpeech(ctx) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    isInitialized = true
                    try {
                        tts?.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                    } catch (_: Exception) {}

                    try {
                        rawVoices = tts?.voices.orEmpty().toList()
                    } catch (_: Exception) {
                        rawVoices = emptyList()
                    }
                    refreshFilteredVoices()
                    applySettingsToEngine(_voiceStudioSettings.value)
                    attachUtteranceListener()

                    val pending = pendingStartAfterInit
                    pendingStartAfterInit = null
                    pending?.invoke()
                } else {
                    Log.e(TAG, "TTS init failed with status=$status")
                    _playbackState.value = _playbackState.value.copy(
                        status = VoicePlaybackStatus.ERROR,
                        errorMessage = "Text-to-Speech engine is unavailable on this device."
                    )
                }
            }
        }
    }

    private fun refreshAppLanguageIdentity() {
        val activeApp = try { SampleData.getActiveApp() } catch (_: Exception) { null }
        val activeAppId = activeApp?.id.orEmpty()
        val readerLangs = try {
            MultilingualExamManager.getReaderLanguagesForExam(activeAppId, respectStudentVisibility = false)
        } catch (_: Exception) {
            emptyList()
        }
        val secondary = readerLangs.firstOrNull { !it.code.equals("en", ignoreCase = true) }
        val secCode = secondary?.code ?: activeApp?.languageCode?.takeIf { !it.equals("en", true) } ?: "hi"
        val secName = secondary?.englishName ?: when (secCode.lowercase(Locale.ROOT)) {
            "te" -> "Telugu"
            "ta" -> "Tamil"
            "kn" -> "Kannada"
            "ml" -> "Malayalam"
            "bn" -> "Bengali"
            "mr" -> "Marathi"
            "gu" -> "Gujarati"
            "or" -> "Odia"
            "pa" -> "Punjabi"
            else -> "Hindi"
        }
        val displayName = try {
            SampleData.getActiveAppDisplayName().ifBlank { activeApp?.name ?: "Learning Academy" }
        } catch (_: Exception) {
            "Learning Academy"
        }

        val current = _playbackState.value
        val s = _voiceStudioSettings.value
        _playbackState.value = current.copy(
            appDisplayName = displayName,
            secondaryLanguageCode = secCode,
            secondaryLanguageName = secName,
            languageMode = s.languageMode,
            bilingualSequenceMode = s.bilingualSequenceMode,
            speechSpeed = s.speechSpeed
        )
    }

    private fun refreshAudioOutputLabel() {
        val am = audioManager ?: return
        val label = try {
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            when {
                devices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET } -> "Bluetooth Audio"
                devices.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_HEADSET } -> "Headphones"
                else -> "Device Speaker"
            }
        } catch (_: Exception) {
            "Device Speaker"
        }
        if (_playbackState.value.audioOutputLabel != label) {
            _playbackState.value = _playbackState.value.copy(audioOutputLabel = label)
        }
    }

    private fun refreshFilteredVoices() {
        val secCode = _playbackState.value.secondaryLanguageCode.lowercase(Locale.ROOT)
        val allowedCodes = setOf("en", secCode)
        val infos = rawVoices
            .filter { it.locale.language.lowercase(Locale.ROOT) in allowedCodes }
            .map { v ->
                val lang = v.locale.language.lowercase(Locale.ROOT)
                val country = v.locale.country.uppercase(Locale.ROOT)
                val lowerName = v.name.lowercase(Locale.ROOT)
                val gender = inferVoiceGender(lowerName)
                val regionLabel = when {
                    lang == "en" && country == "IN" -> "Indian English"
                    lang == "en" -> "English ($country)"
                    else -> _playbackState.value.secondaryLanguageName.ifBlank { v.locale.displayLanguage }
                }
                val genderTag = when (gender) {
                    VoiceGenderFilter.FEMALE -> "Female"
                    VoiceGenderFilter.MALE -> "Male"
                    VoiceGenderFilter.ALL -> "Voice"
                }
                VoiceOptionInfo(
                    name = v.name,
                    displayName = "$regionLabel $genderTag",
                    localeTag = v.locale.toLanguageTag(),
                    languageCode = lang,
                    gender = gender,
                    quality = v.quality,
                    isNetworkRequired = v.isNetworkConnectionRequired
                )
            }
            .sortedWith(
                compareByDescending<VoiceOptionInfo> { it.localeTag.endsWith("-IN", ignoreCase = true) }
                    .thenByDescending { it.quality }
                    .thenBy { it.isNetworkRequired }
                    .thenBy { it.displayName }
            )
            .distinctBy { it.name }

        _playbackState.value = _playbackState.value.copy(availableVoices = infos)
    }

    private fun inferVoiceGender(lowerVoiceName: String): VoiceGenderFilter {
        val femaleHints = listOf("female", "woman", "-ene-", "-enc-", "-hia-", "-hic-", "-tea-", "-taa-", "rhea", "kavya", "priya", "ananya", "sfb", "sfg", "ene", "end")
        val maleHints = listOf("male", "man", "-enm-", "-enb-", "-hid-", "-hie-", "-teb-", "-tab-", "arjun", "ravi", "vikram", "smn", "emd", "emc")
        return when {
            femaleHints.any { lowerVoiceName.contains(it) } -> VoiceGenderFilter.FEMALE
            maleHints.any { lowerVoiceName.contains(it) } -> VoiceGenderFilter.MALE
            else -> VoiceGenderFilter.ALL
        }
    }

    private fun attachUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (!matchesCurrentEpoch(utteranceId)) return
                activeRangeStartSeen = false
                mainHandler.post {
                    val state = _playbackState.value
                    val seg = state.activeSegments.getOrNull(state.currentSegmentIndex)
                    _playbackState.value = state.copy(
                        status = VoicePlaybackStatus.PLAYING,
                        errorMessage = null
                    )
                    if (seg != null) {
                        _voiceHighlightPosition.value = VoiceHighlightPosition(
                            isSpeaking = true,
                            segmentId = seg.id,
                            languageCode = seg.languageCode,
                            isTranslatedPass = seg.isTranslatedPass,
                            wordIndex = 0,
                            sentenceIndex = state.currentSegmentIndex,
                            paragraphIndex = seg.paragraphGroupIndex,
                            charStart = 0,
                            charEnd = seg.text.length
                        )
                        startHighlightFallbackTimer(seg, utteranceEpoch.get())
                    }
                    syncMediaService()
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId?.startsWith("preview_") == true) return
                if (!matchesCurrentEpoch(utteranceId)) return
                mainHandler.post {
                    cancelHighlightFallback()
                    advanceAfterSegmentComplete()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (!matchesCurrentEpoch(utteranceId)) return
                mainHandler.post {
                    cancelHighlightFallback()
                    Log.w(TAG, "TTS utterance error for $utteranceId")
                    _playbackState.value = _playbackState.value.copy(
                        status = VoicePlaybackStatus.ERROR,
                        errorMessage = "Voice playback unavailable for this language. Please install the voice pack in Android TTS settings."
                    )
                    _voiceHighlightPosition.value = VoiceHighlightPosition(isSpeaking = false)
                    syncMediaService()
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                super.onRangeStart(utteranceId, start, end, frame)
                if (!matchesCurrentEpoch(utteranceId)) return
                activeRangeStartSeen = true
                cancelHighlightFallback()
                mainHandler.post {
                    val state = _playbackState.value
                    val seg = state.activeSegments.getOrNull(state.currentSegmentIndex) ?: return@post
                    val text = seg.text
                    val safeStart = start.coerceIn(0, text.length)
                    val safeEnd = end.coerceIn(safeStart, text.length)
                    if (safeStart < safeEnd) {
                        val word = text.substring(safeStart, safeEnd).trim()
                        val wordIdx = if (safeStart == 0) 0 else text.substring(0, safeStart).trim().split(Regex("""\s+""")).size
                        _voiceHighlightPosition.value = VoiceHighlightPosition(
                            isSpeaking = true,
                            segmentId = seg.id,
                            languageCode = seg.languageCode,
                            isTranslatedPass = seg.isTranslatedPass,
                            wordIndex = wordIdx,
                            currentWord = word,
                            sentenceIndex = state.currentSegmentIndex,
                            paragraphIndex = seg.paragraphGroupIndex,
                            charStart = safeStart,
                            charEnd = safeEnd
                        )
                    }
                }
            }
        })
    }

    private fun startHighlightFallbackTimer(seg: VoiceSpeechSegment, epoch: Long) {
        cancelHighlightFallback()
        val words = seg.text.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (words.isEmpty()) return
        val speed = _voiceStudioSettings.value.speechSpeed.coerceIn(0.5f, 2.5f)
        val msPerWord = (340f / speed).toLong().coerceIn(130L, 650L)

        highlightFallbackJob = scope.launch {
            delay(450L)
            if (activeRangeStartSeen || utteranceEpoch.get() != epoch) return@launch
            var cursor = 0
            words.forEachIndexed { idx, w ->
                if (activeRangeStartSeen || utteranceEpoch.get() != epoch) return@launch
                if (_playbackState.value.status != VoicePlaybackStatus.PLAYING) return@launch
                val pos = seg.text.indexOf(w, cursor)
                val start = if (pos >= 0) pos else cursor.coerceAtMost(seg.text.length)
                val end = (start + w.length).coerceAtMost(seg.text.length)
                cursor = end
                _voiceHighlightPosition.value = VoiceHighlightPosition(
                    isSpeaking = true,
                    segmentId = seg.id,
                    languageCode = seg.languageCode,
                    isTranslatedPass = seg.isTranslatedPass,
                    wordIndex = idx,
                    currentWord = w,
                    sentenceIndex = _playbackState.value.currentSegmentIndex,
                    paragraphIndex = seg.paragraphGroupIndex,
                    charStart = start,
                    charEnd = end
                )
                delay(msPerWord)
            }
        }
    }

    private fun cancelHighlightFallback() {
        highlightFallbackJob?.cancel()
        highlightFallbackJob = null
    }

    private fun matchesCurrentEpoch(utteranceId: String?): Boolean {
        if (utteranceId == null) return false
        return utteranceId.startsWith("utt_${utteranceEpoch.get()}_")
    }

    private fun loadPersistedSettings(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_SETTINGS, null) ?: return
            val restored = gson.fromJson(json, VoiceStudioSettings::class.java)
            if (restored != null) {
                _voiceStudioSettings.value = restored
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to restore voice preferences: ${e.message}")
        }
    }

    private fun persistSettings(context: Context?, settings: VoiceStudioSettings) {
        val ctx = context ?: appContextRef ?: return
        try {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SETTINGS, gson.toJson(settings))
                .apply()
        } catch (_: Exception) {}
    }

    fun updateSettings(context: Context, settings: VoiceStudioSettings) {
        ensureInitialized(context)
        val prevMode = _voiceStudioSettings.value.languageMode
        val prevSeq = _voiceStudioSettings.value.bilingualSequenceMode
        _voiceStudioSettings.value = settings
        persistSettings(context, settings)
        applySettingsToEngine(settings)

        val current = _playbackState.value
        _playbackState.value = current.copy(
            speechSpeed = settings.speechSpeed,
            languageMode = settings.languageMode,
            bilingualSequenceMode = settings.bilingualSequenceMode
        )

        if (prevMode != settings.languageMode || prevSeq != settings.bilingualSequenceMode) {
            rebuildActiveSegmentsKeepingPosition(autoResume = current.status == VoicePlaybackStatus.PLAYING)
        }
    }

    fun setLanguageMode(context: Context, mode: VoiceLanguageMode) {
        updateSettings(context, _voiceStudioSettings.value.copy(languageMode = mode))
    }

    fun setBilingualSequenceMode(context: Context, seqMode: BilingualSequenceMode) {
        updateSettings(context, _voiceStudioSettings.value.copy(bilingualSequenceMode = seqMode))
    }

    fun selectVoiceForLanguage(context: Context, languageCode: String, voiceName: String) {
        val norm = languageCode.lowercase(Locale.ROOT)
        val updatedMap = _voiceStudioSettings.value.selectedVoiceByLang.toMutableMap().apply {
            put(norm, voiceName)
        }
        updateSettings(
            context,
            _voiceStudioSettings.value.copy(
                selectedVoiceName = voiceName,
                selectedVoiceByLang = updatedMap
            )
        )
    }

    fun previewVoice(context: Context, voiceName: String, languageCode: String) {
        ensureInitialized(context)
        val engine = tts ?: return
        val wasPlaying = _playbackState.value.status == VoicePlaybackStatus.PLAYING
        if (wasPlaying) {
            pause(abandonFocus = false)
        }
        applyVoiceForLanguage(languageCode, overrideVoiceName = voiceName)
        val sample = when (languageCode.lowercase(Locale.ROOT)) {
            "hi" -> "नमस्ते, मैं लर्निंग एकेडमी में आपकी आवाज़ शिक्षिका हूँ। आपकी तैयारी शुभ हो।"
            "te" -> "నమస్కారం, నేను లెర్నింగ్ అకాడమీ వాయిస్ టీచర్ ని. మీ పోటీ పరీక్షల సన్నద్ధత శుభమగుగాక."
            "ta" -> "வணக்கம், நான் லேர்னிங் அகாடமியின் குரல் ஆசிரியர். உங்கள் தேர்வு தயாரிப்பு சிறப்பாக அமைய வாழ்த்துக்கள்."
            "kn" -> "ನಮಸ್ಕಾರ, ನಾನು ಲರ್ನಿಂಗ್ ಅಕಾಡೆಮಿ ಧ್ವನಿ ಶಿಕ್ಷಕಿ."
            "ml" -> "നമസ്കാരം, ഞാൻ ലേണിംഗ് അക്കാദമി വോയ്‌സ് ടീച്ചർ ആണ്."
            "bn" -> "নমস্কার, আমি লার্নিং একাডেমির ভয়েস শিক্ষক।"
            else -> "Hello! Welcome to Learning Academy Voice Learning Studio. Let us master today's lesson together."
        }
        engine.speak(sample, TextToSpeech.QUEUE_FLUSH, Bundle(), "preview_${System.currentTimeMillis()}")
    }

    private fun applySettingsToEngine(settings: VoiceStudioSettings) {
        val engine = tts ?: return
        try {
            engine.setSpeechRate(settings.speechSpeed.coerceIn(0.5f, 2.2f))
            engine.setPitch(settings.pitch.coerceIn(0.6f, 1.5f))
        } catch (_: Exception) {}
    }

    private fun applyVoiceForLanguage(languageCode: String, overrideVoiceName: String? = null): Boolean {
        val engine = tts ?: return false
        val norm = languageCode.lowercase(Locale.ROOT)
        val preferredVoiceName = overrideVoiceName
            ?: _voiceStudioSettings.value.selectedVoiceByLang[norm]
            ?: if (norm == "en") _voiceStudioSettings.value.selectedVoiceName else null

        val targetLocale = Locale(norm, "IN")
        val matchedVoice = rawVoices.firstOrNull {
            !preferredVoiceName.isNullOrBlank() && it.name == preferredVoiceName
        } ?: rawVoices
            .filter { it.locale.language.equals(norm, ignoreCase = true) }
            .sortedWith(
                compareByDescending<Voice> { it.locale.country.equals("IN", ignoreCase = true) }
                    .thenByDescending { it.quality }
                    .thenBy { it.isNetworkConnectionRequired }
            )
            .firstOrNull()

        return try {
            if (matchedVoice != null) {
                engine.voice = matchedVoice
                true
            } else {
                val res = engine.setLanguage(targetLocale)
                res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed setting voice for $norm: ${e.message}")
            false
        }
    }

    private fun rebuildActiveSegmentsKeepingPosition(autoResume: Boolean) {
        val state = _playbackState.value
        val item = state.queue.getOrNull(state.currentIndex) ?: return
        val newSegments = VoiceContentExtractor.buildPlaybackSegments(
            item = item,
            languageMode = _voiceStudioSettings.value.languageMode,
            sequenceMode = _voiceStudioSettings.value.bilingualSequenceMode
        )
        val warning = if (_voiceStudioSettings.value.languageMode == VoiceLanguageMode.SECOND_LANGUAGE_ONLY && newSegments.isEmpty()) {
            "Verified ${_playbackState.value.secondaryLanguageName} translation is not yet available for this item."
        } else null

        val approxIdx = if (state.activeSegments.isNotEmpty() && newSegments.isNotEmpty()) {
            val ratio = state.currentSegmentIndex.toFloat() / state.activeSegments.size.coerceAtLeast(1)
            (ratio * newSegments.size).toInt().coerceIn(0, newSegments.lastIndex)
        } else 0

        _playbackState.value = state.copy(
            activeSegments = newSegments,
            currentSegmentIndex = approxIdx,
            warningMessage = warning,
            activeText = newSegments.getOrNull(approxIdx)?.text.orEmpty()
        )
        if (autoResume && newSegments.isNotEmpty()) {
            speakCurrentSegment()
        } else if (newSegments.isEmpty() && autoResume) {
            pause(abandonFocus = false)
        }
    }

    fun startQueue(
        context: Context,
        title: String,
        subtitle: String,
        items: List<VoiceQueueItem>,
        languageCode: String = "en",
        startIndex: Int = 0
    ) {
        ensureInitialized(context)
        if (items.isEmpty()) return

        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        val item = items[safeIndex]
        val mode = _voiceStudioSettings.value.languageMode
        val seqMode = _voiceStudioSettings.value.bilingualSequenceMode
        val segments = VoiceContentExtractor.buildPlaybackSegments(item, mode, seqMode)
        val warning = if (mode == VoiceLanguageMode.SECOND_LANGUAGE_ONLY && segments.isEmpty()) {
            "Verified ${_playbackState.value.secondaryLanguageName} translation is not yet available for this item."
        } else null

        _playbackState.value = _playbackState.value.copy(
            status = VoicePlaybackStatus.PREPARING,
            activeTitle = item.title.ifBlank { title },
            activeSubtitle = item.subtitle.ifBlank { subtitle },
            activeSubjectName = item.subjectName,
            activeUnitName = item.unitName,
            activeTopicName = item.topicName,
            activeText = segments.firstOrNull()?.text ?: item.textToSpeech,
            queue = items,
            currentIndex = safeIndex,
            activeSegments = segments,
            currentSegmentIndex = 0,
            progressRatio = 0f,
            activeLanguageCode = segments.firstOrNull()?.languageCode ?: languageCode,
            languageMode = mode,
            bilingualSequenceMode = seqMode,
            speechSpeed = _voiceStudioSettings.value.speechSpeed,
            errorMessage = null,
            warningMessage = warning
        )

        val starter = { speakCurrentSegment() }
        if (isInitialized) {
            starter()
        } else {
            pendingStartAfterInit = starter
        }
    }

    fun startSubjectLesson(context: Context, subject: Subject, appId: String) {
        ensureInitialized(context)
        val secCode = _playbackState.value.secondaryLanguageCode
        val items = VoiceContentExtractor.buildSubjectQueue(subject, appId, secCode)
        startQueue(context, subject.name, "Subject Audio Lesson", items, "en")
    }

    fun startUnitLesson(context: Context, subject: Subject, unit: UnitModel, appId: String) {
        ensureInitialized(context)
        val secCode = _playbackState.value.secondaryLanguageCode
        val items = VoiceContentExtractor.buildUnitQueue(subject, unit, appId, secCode)
        startQueue(context, unit.name, subject.name, items, "en")
    }

    fun startTopicLesson(
        context: Context,
        subject: Subject,
        unit: UnitModel?,
        topic: TopicModel,
        appId: String
    ) {
        ensureInitialized(context)
        val secCode = _playbackState.value.secondaryLanguageCode
        val questions = try {
            SampleData.getQuestionsForTopicFast(topic.id, subject.id, appId)
        } catch (_: Exception) {
            emptyList()
        }
        val items = VoiceContentExtractor.buildTopicQueue(subject, unit, topic, appId, secCode, questions)
        startQueue(context, topic.name, listOfNotNull(subject.name, unit?.name).joinToString(" • "), items, "en")
    }

    fun enrichCurrentItemWithUrl(context: Context, url: String) {
        if (url.isBlank() || !VoiceContentExtractor.isTrustedUrl(url)) return
        scope.launch {
            _playbackState.value = _playbackState.value.copy(isExtractionLoading = true, warningMessage = null)
            val result = VoiceContentExtractor.fetchAndExtractFromUrl(url, "en")
            result.onSuccess { extracted ->
                if (extracted.isNotEmpty()) {
                    val state = _playbackState.value
                    val item = state.queue.getOrNull(state.currentIndex)
                    if (item != null) {
                        val updatedItem = item.copy(
                            englishSegments = extracted,
                            textToSpeech = extracted.joinToString(". ") { it.text }
                        )
                        val updatedQueue = state.queue.toMutableList().apply { set(state.currentIndex, updatedItem) }
                        val newSegs = VoiceContentExtractor.buildPlaybackSegments(
                            updatedItem,
                            _voiceStudioSettings.value.languageMode,
                            _voiceStudioSettings.value.bilingualSequenceMode
                        )
                        _playbackState.value = state.copy(
                            queue = updatedQueue,
                            activeSegments = newSegs,
                            currentSegmentIndex = 0,
                            activeText = newSegs.firstOrNull()?.text.orEmpty(),
                            isExtractionLoading = false
                        )
                        speakCurrentSegment()
                        return@onSuccess
                    }
                }
                _playbackState.value = _playbackState.value.copy(isExtractionLoading = false)
            }.onFailure { err ->
                _playbackState.value = _playbackState.value.copy(
                    isExtractionLoading = false,
                    warningMessage = err.message
                )
            }
        }
    }

    private fun speakCurrentSegment() {
        val state = _playbackState.value
        val item = state.queue.getOrNull(state.currentIndex) ?: return
        val segments = state.activeSegments.ifEmpty {
            VoiceContentExtractor.buildPlaybackSegments(
                item,
                _voiceStudioSettings.value.languageMode,
                _voiceStudioSettings.value.bilingualSequenceMode
            )
        }
        if (segments.isEmpty()) {
            _playbackState.value = state.copy(
                status = VoicePlaybackStatus.PAUSED,
                warningMessage = "No verified ${_playbackState.value.secondaryLanguageName} content found for this item. Switch to English or Bilingual mode."
            )
            return
        }
        val segIdx = state.currentSegmentIndex.coerceIn(0, segments.lastIndex)
        val seg = segments[segIdx]

        if (!requestAudioFocus()) {
            _playbackState.value = state.copy(
                status = VoicePlaybackStatus.PAUSED,
                warningMessage = "Audio focus is currently held by another app."
            )
            return
        }

        refreshAudioOutputLabel()
        applySettingsToEngine(_voiceStudioSettings.value)
        val voiceOk = applyVoiceForLanguage(seg.languageCode)

        val totalProgress = computeOverallProgress(state.queue.size, state.currentIndex, segments.size, segIdx)
        val epoch = utteranceEpoch.incrementAndGet()
        val utteranceId = "utt_${epoch}_${seg.id}"

        _playbackState.value = state.copy(
            status = VoicePlaybackStatus.PLAYING,
            activeTitle = item.title,
            activeSubtitle = item.subtitle,
            activeSubjectName = item.subjectName,
            activeUnitName = item.unitName,
            activeTopicName = item.topicName,
            activeSegments = segments,
            currentSegmentIndex = segIdx,
            activeText = seg.text,
            activeLanguageCode = seg.languageCode,
            progressRatio = totalProgress,
            errorMessage = null,
            warningMessage = if (!voiceOk) {
                "Device TTS voice for '${seg.languageCode.uppercase(Locale.ROOT)}' may be missing. Using closest available voice."
            } else null
        )

        val speechText = VoiceContentExtractor.normalizeForNaturalSpeech(seg.text)
        tts?.speak(speechText, TextToSpeech.QUEUE_FLUSH, Bundle(), utteranceId)
        syncMediaService()
    }

    private fun advanceAfterSegmentComplete() {
        val state = _playbackState.value
        if (state.status != VoicePlaybackStatus.PLAYING && state.status != VoicePlaybackStatus.PREPARING) return
        if (state.currentSegmentIndex + 1 < state.activeSegments.size) {
            _playbackState.value = state.copy(currentSegmentIndex = state.currentSegmentIndex + 1)
            speakCurrentSegment()
        } else if (_voiceStudioSettings.value.autoProceedContinuous && state.currentIndex + 1 < state.queue.size) {
            jumpToItem(state.currentIndex + 1, autoPlay = true)
        } else {
            abandonAudioFocus()
            _playbackState.value = state.copy(
                status = VoicePlaybackStatus.COMPLETED,
                progressRatio = 1f
            )
            _voiceHighlightPosition.value = VoiceHighlightPosition(isSpeaking = false)
            syncMediaService()
        }
    }

    fun jumpToItem(index: Int, autoPlay: Boolean = true) {
        val state = _playbackState.value
        if (index !in state.queue.indices) return
        val item = state.queue[index]
        val segments = VoiceContentExtractor.buildPlaybackSegments(
            item,
            _voiceStudioSettings.value.languageMode,
            _voiceStudioSettings.value.bilingualSequenceMode
        )
        _playbackState.value = state.copy(
            currentIndex = index,
            activeTitle = item.title,
            activeSubtitle = item.subtitle,
            activeSubjectName = item.subjectName,
            activeUnitName = item.unitName,
            activeTopicName = item.topicName,
            activeSegments = segments,
            currentSegmentIndex = 0,
            activeText = segments.firstOrNull()?.text.orEmpty(),
            progressRatio = computeOverallProgress(state.queue.size, index, segments.size.coerceAtLeast(1), 0)
        )
        if (autoPlay) {
            speakCurrentSegment()
        } else {
            pause(abandonFocus = false)
        }
    }

    fun jumpToSegment(segmentIndex: Int, autoPlay: Boolean = true) {
        val state = _playbackState.value
        if (segmentIndex !in state.activeSegments.indices) return
        _playbackState.value = state.copy(currentSegmentIndex = segmentIndex)
        if (autoPlay) speakCurrentSegment()
    }

    fun replayCurrentSegment() {
        speakCurrentSegment()
    }

    fun replayCurrentParagraph() {
        val state = _playbackState.value
        val curSeg = state.activeSegments.getOrNull(state.currentSegmentIndex) ?: return
        val paraIdx = state.activeSegments.indexOfFirst { it.paragraphGroupIndex == curSeg.paragraphGroupIndex && it.isTranslatedPass == curSeg.isTranslatedPass }
            .takeIf { it >= 0 } ?: state.currentSegmentIndex
        _playbackState.value = state.copy(currentSegmentIndex = paraIdx)
        speakCurrentSegment()
    }

    fun nextSegment() {
        val state = _playbackState.value
        if (state.currentSegmentIndex + 1 < state.activeSegments.size) {
            jumpToSegment(state.currentSegmentIndex + 1, autoPlay = true)
        } else {
            next()
        }
    }

    fun previousSegment() {
        val state = _playbackState.value
        if (state.currentSegmentIndex > 0) {
            jumpToSegment(state.currentSegmentIndex - 1, autoPlay = true)
        } else {
            previous()
        }
    }

    fun pause(abandonFocus: Boolean = false) {
        utteranceEpoch.incrementAndGet()
        cancelHighlightFallback()
        try { tts?.stop() } catch (_: Exception) {}
        if (abandonFocus) abandonAudioFocus()
        _playbackState.value = _playbackState.value.copy(status = VoicePlaybackStatus.PAUSED)
        _voiceHighlightPosition.value = _voiceHighlightPosition.value.copy(isSpeaking = false)
        syncMediaService()
    }

    fun resume(context: Context) {
        ensureInitialized(context)
        pausedByTransientFocusLoss = false
        val current = _playbackState.value
        if (current.queue.isNotEmpty() && current.currentIndex in current.queue.indices) {
            if (current.status == VoicePlaybackStatus.COMPLETED) {
                jumpToItem(0, autoPlay = true)
            } else {
                speakCurrentSegment()
            }
        }
    }

    fun stop() {
        utteranceEpoch.incrementAndGet()
        pausedByTransientFocusLoss = false
        cancelHighlightFallback()
        try { tts?.stop() } catch (_: Exception) {}
        abandonAudioFocus()
        _playbackState.value = _playbackState.value.copy(
            status = VoicePlaybackStatus.IDLE,
            currentSegmentIndex = 0,
            progressRatio = 0f
        )
        _voiceHighlightPosition.value = VoiceHighlightPosition(isSpeaking = false)
        stopMediaService()
    }

    fun next() {
        val current = _playbackState.value
        if (current.currentIndex + 1 < current.queue.size) {
            jumpToItem(current.currentIndex + 1, autoPlay = true)
        }
    }

    fun previous() {
        val current = _playbackState.value
        if (current.currentIndex > 0) {
            jumpToItem(current.currentIndex - 1, autoPlay = true)
        } else if (current.queue.isNotEmpty()) {
            jumpToSegment(0, autoPlay = true)
        }
    }

    fun onHeadphonesDisconnected() {
        if (_voiceStudioSettings.value.pauseOnHeadphoneDisconnect &&
            _playbackState.value.status == VoicePlaybackStatus.PLAYING
        ) {
            pause(abandonFocus = false)
            _playbackState.value = _playbackState.value.copy(
                warningMessage = "Playback paused because headphones were disconnected."
            )
        }
        refreshAudioOutputLabel()
    }

    fun speakSingleEphemeral(
        context: Context,
        module: VoiceModuleType,
        title: String,
        subtitle: String,
        text: String,
        languageCode: String = "en",
        highlightEnabled: Boolean = true
    ) {
        ensureInitialized(context)
        val cleanedSegments = VoiceContentExtractor.extractEducationalSegmentsFromText(
            rawText = text,
            languageCode = languageCode.lowercase(Locale.ROOT),
            idPrefix = "eph"
        )
        val cleanText = if (cleanedSegments.isNotEmpty()) {
            cleanedSegments.joinToString(". ") { it.text }
        } else {
            VoiceContentExtractor.cleanTextForSpeech(text, languageCode)
        }
        val item = VoiceQueueItem(
            id = "ephemeral_${System.currentTimeMillis()}",
            title = title,
            subtitle = subtitle,
            textToSpeech = cleanText,
            sourceType = VoiceContentSourceType.URL_ARTICLE,
            englishSegments = if (languageCode.equals("en", true)) cleanedSegments else emptyList(),
            translatedSegments = if (!languageCode.equals("en", true)) cleanedSegments.map { it.copy(isTranslatedPass = true) } else emptyList(),
            isTranslationVerified = !languageCode.equals("en", true),
            secondaryLanguageCode = if (!languageCode.equals("en", true)) languageCode else _playbackState.value.secondaryLanguageCode
        )
        startQueue(context, title, subtitle, listOf(item), languageCode)
    }

    fun buildQuestionSpeechText(
        questionText: String,
        options: List<String>,
        correctAnswer: String,
        explanation: String,
        skipAnswerHeading: Boolean = true
    ): String {
        val sb = StringBuilder()
        sb.append(VoiceContentExtractor.normalizeForNaturalSpeech(questionText)).append(". ")
        val optionLabels = listOf("Option A", "Option B", "Option C", "Option D")
        options.forEachIndexed { idx, opt ->
            val label = optionLabels.getOrElse(idx) { "Option ${idx + 1}" }
            sb.append(label).append(": ").append(VoiceContentExtractor.normalizeForNaturalSpeech(opt)).append(". ")
        }
        // Never read the word "Answer" aloud as a heading when skipAnswerHeading is true
        if (skipAnswerHeading) {
            sb.append(VoiceContentExtractor.normalizeForNaturalSpeech(correctAnswer)).append(". ")
        } else {
            sb.append("Answer: ").append(VoiceContentExtractor.normalizeForNaturalSpeech(correctAnswer)).append(". ")
        }
        if (explanation.isNotBlank()) {
            sb.append(VoiceContentExtractor.normalizeForNaturalSpeech(explanation))
        }
        return sb.toString()
    }

    fun findSpeechWordRange(visibleText: String, speechText: String, wordIndex: Int): IntRange? {
        val words = visibleText.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (words.isEmpty() || wordIndex < 0 || wordIndex >= words.size) return null
        var cursor = 0
        for (i in 0 until wordIndex) {
            val found = visibleText.indexOf(words[i], cursor)
            cursor = if (found >= 0) found + words[i].length else cursor + words[i].length
        }
        val targetWord = words[wordIndex]
        val start = visibleText.indexOf(targetWord, cursor).takeIf { it >= 0 } ?: return null
        val end = (start + targetWord.length).coerceAtMost(visibleText.length)
        return if (start < end) start until end else null
    }

    private fun computeOverallProgress(queueSize: Int, itemIdx: Int, segSize: Int, segIdx: Int): Float {
        if (queueSize <= 0) return 0f
        val itemFrac = if (segSize > 0) (segIdx + 1).toFloat() / segSize.toFloat() else 0f
        return ((itemIdx + itemFrac) / queueSize.toFloat()).coerceIn(0f, 1f)
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(focusChangeListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (_: Exception) {
            true
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        } catch (_: Exception) {}
    }

    private fun syncMediaService() {
        val ctx = appContextRef ?: return
        val status = _playbackState.value.status
        if (status == VoicePlaybackStatus.IDLE) return
        try {
            val intent = Intent(ctx, VoiceMediaPlaybackService::class.java).apply {
                action = VoiceMediaPlaybackService.ACTION_SYNC
            }
            if (status == VoicePlaybackStatus.PLAYING) {
                ContextCompat.startForegroundService(ctx, intent)
            } else {
                ctx.startService(intent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to sync media service: ${e.message}")
        }
    }

    private fun stopMediaService() {
        val ctx = appContextRef ?: return
        try {
            ctx.stopService(Intent(ctx, VoiceMediaPlaybackService::class.java))
        } catch (_: Exception) {}
    }
}
