package com.example.voice

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.MonthlyCurrentAffairsModel
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TranslationWorkflowStatus
import com.example.model.UnitModel
import com.example.model.TopicModel
import com.example.util.OfflineSyncManager
import com.example.util.TenantAuthManager
import com.example.voice.model.PronunciationExercise
import com.example.voice.model.PronunciationResult
import com.example.voice.model.VoiceAppAdminConfig
import com.example.voice.model.VoiceAudioDevice
import com.example.voice.model.VoiceAudioOutputType
import com.example.voice.model.VoiceAudioProfile
import com.example.voice.model.VoiceCommandIntent
import com.example.voice.model.VoiceCommandType
import com.example.voice.model.VoiceConstants
import com.example.voice.model.VoiceErrorLogEntry
import com.example.voice.model.VoiceEqualizerPreset
import com.example.voice.model.VoiceHighlightPosition
import com.example.voice.model.VoiceHighlightAnimation
import com.example.voice.model.VoiceHighlightType
import com.example.voice.model.VoiceLanguageCapability
import com.example.voice.model.VoiceLearningMode
import com.example.voice.model.VoiceModuleType
import com.example.voice.model.VoicePersonalNote
import com.example.voice.model.VoicePlaybackState
import com.example.voice.model.VoicePlaybackStatus
import com.example.voice.model.VoicePlaylistItem
import com.example.voice.model.VoiceRecognitionStatus
import com.example.voice.model.VoiceRecognitionUiState
import com.example.voice.model.VoiceRevisionItem
import com.example.voice.model.VoiceStudioProgress
import com.example.voice.model.VoiceStudioSettings
import com.example.voice.model.VoiceTutorMessage
import com.example.voice.model.VoiceTutorRequest
import com.example.voice.model.VoiceUsageMetrics
import com.example.voice.model.storageKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Shared, reusable Learning Academy Voice Engine coordinator.
 * Single source of truth used across all exam apps (APPSC, DSC, Panchayat, RRB, SSC, Police).
 */
object VoiceLearningManager {

    private var initialized = false
    private lateinit var appContext: Context
    private lateinit var ttsManager: TextToSpeechManager
    private lateinit var speechRecognizer: SpeechRecognitionManager
    private lateinit var progressRepository: VoiceProgressRepository
    private lateinit var equalizerSettingsStore: VoiceEqualizerSettingsStore
    private lateinit var tutorRepository: VoiceTutorRepository
    private lateinit var adminConfigRepository: VoiceAdminConfigRepository
    private lateinit var noteRecorder: VoiceNoteAudioRecorder

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    private val _recognitionState = MutableStateFlow(VoiceRecognitionUiState())
    val recognitionState: StateFlow<VoiceRecognitionUiState> = _recognitionState.asStateFlow()

    private val _languageCapabilities = MutableStateFlow<List<VoiceLanguageCapability>>(emptyList())
    val languageCapabilities: StateFlow<List<VoiceLanguageCapability>> = _languageCapabilities.asStateFlow()

    private val _adminConfig = MutableStateFlow(
        VoiceAppAdminConfig(appId = "andhra-pradesh-appsc-group-2")
    )
    val adminConfig: StateFlow<VoiceAppAdminConfig> = _adminConfig.asStateFlow()

    // Voice MCQ Practice state (with explicit confirmation + duplicate submission guard)
    data class VoiceMcqUiState(
        val questions: List<Question> = emptyList(),
        val currentIndex: Int = 0,
        val pendingSpokenOption: String? = null,
        val pendingRecognizedTranscript: String = "",
        val submittedAnswers: Map<String, String> = emptyMap(),
        val ambiguityPrompt: String? = null,
        val lastCommandFeedback: String? = null,
        val showExplanation: Boolean = false
    ) {
        val currentQuestion: Question? get() = questions.getOrNull(currentIndex)
        val isCurrentSubmitted: Boolean
            get() = currentQuestion?.id?.let { submittedAnswers.containsKey(it) } == true
    }

    private val _voiceMcqState = MutableStateFlow(VoiceMcqUiState())
    val voiceMcqState: StateFlow<VoiceMcqUiState> = _voiceMcqState.asStateFlow()

    // AI Voice Tutor conversation state
    private val _tutorMessages = MutableStateFlow<List<VoiceTutorMessage>>(emptyList())
    val tutorMessages: StateFlow<List<VoiceTutorMessage>> = _tutorMessages.asStateFlow()

    private val _isTutorLoading = MutableStateFlow(false)
    val isTutorLoading: StateFlow<Boolean> = _isTutorLoading.asStateFlow()

    private val _tutorContextLabel = MutableStateFlow("General Exam Preparation")
    val tutorContextLabel: StateFlow<String> = _tutorContextLabel.asStateFlow()
    private var tutorSubjectId: String = ""
    private var tutorSubjectName: String = ""
    private var tutorUnitName: String = ""
    private var tutorTopicName: String = ""
    private var tutorQuestionId: String = ""
    private var tutorQuestionContext: String = ""

    // Smart Audio Revision
    private val _revisionItems = MutableStateFlow<List<VoiceRevisionItem>>(emptyList())
    val revisionItems: StateFlow<List<VoiceRevisionItem>> = _revisionItems.asStateFlow()

    // Pronunciation Practice
    private val _pronunciationExercises = MutableStateFlow<List<PronunciationExercise>>(emptyList())
    val pronunciationExercises: StateFlow<List<PronunciationExercise>> = _pronunciationExercises.asStateFlow()
    private val _pronunciationIndex = MutableStateFlow(0)
    val pronunciationIndex: StateFlow<Int> = _pronunciationIndex.asStateFlow()
    private val _lastPronunciationResult = MutableStateFlow<PronunciationResult?>(null)
    val lastPronunciationResult: StateFlow<PronunciationResult?> = _lastPronunciationResult.asStateFlow()

    // Personal Voice Notes & Error Logs
    private val _personalNotes = MutableStateFlow<List<VoicePersonalNote>>(emptyList())
    val personalNotes: StateFlow<List<VoicePersonalNote>> = _personalNotes.asStateFlow()
    private val _isRecordingNote = MutableStateFlow(false)
    val isRecordingNote: StateFlow<Boolean> = _isRecordingNote.asStateFlow()
    private val _playingNoteId = MutableStateFlow<String?>(null)
    val playingNoteId: StateFlow<String?> = _playingNoteId.asStateFlow()

    private val _errorLogs = MutableStateFlow<List<VoiceErrorLogEntry>>(emptyList())
    val errorLogs: StateFlow<List<VoiceErrorLogEntry>> = _errorLogs.asStateFlow()

    private val _resumeSummary = MutableStateFlow<String?>(null)
    val resumeSummary: StateFlow<String?> = _resumeSummary.asStateFlow()

    // ========================================================================================
    // VOICE STUDIO STATE
    // ========================================================================================

    private val _voiceStudioSettings = MutableStateFlow(VoiceStudioSettings())
    val voiceStudioSettings: StateFlow<VoiceStudioSettings> = _voiceStudioSettings.asStateFlow()

    private val _voiceAudioProfile = MutableStateFlow(VoiceAudioProfile())
    val voiceAudioProfile: StateFlow<VoiceAudioProfile> = _voiceAudioProfile.asStateFlow()

    private val _voiceAudioDevice = MutableStateFlow(VoiceAudioDevice())
    val voiceAudioDevice: StateFlow<VoiceAudioDevice> = _voiceAudioDevice.asStateFlow()

    private val _voiceAudioSpectrum = MutableStateFlow(List(10) { 0f })
    val voiceAudioSpectrum: StateFlow<List<Float>> = _voiceAudioSpectrum.asStateFlow()

    private val _voiceAudioProcessingWarning = MutableStateFlow<String?>(null)
    val voiceAudioProcessingWarning: StateFlow<String?> = _voiceAudioProcessingWarning.asStateFlow()

    private val _voiceHighlightPosition = MutableStateFlow(VoiceHighlightPosition())
    val voiceHighlightPosition: StateFlow<VoiceHighlightPosition> = _voiceHighlightPosition.asStateFlow()

    // Correct answer celebration trigger - auto-resets after 1.4s (matching Celebration animation duration)
    private val _correctAnswerTrigger = MutableStateFlow(false)
    val correctAnswerTrigger: StateFlow<Boolean> = _correctAnswerTrigger.asStateFlow()

    private var studioProgressJob: Job? = null
    private var voiceStudioSessionActive = false
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var audioPreviewInProgress = false
    private var resumeAfterAudioPreview = false

    private var activeSessionId: String = UUID.randomUUID().toString()
    private var sessionStartMs: Long = System.currentTimeMillis()
    private var sessionCorrectVoiceAnswers: Int = 0
    private var sessionAiQueries: Int = 0
    private var progressTickJob: Job? = null
    private var notesCollectJob: Job? = null
    private var errorsCollectJob: Job? = null

    fun ensureInitialized(context: Context) {
        if (initialized) {
            refreshForActiveAppAndUser()
            return
        }
        synchronized(this) {
            if (initialized) return
            appContext = context.applicationContext
            ttsManager = TextToSpeechManager(appContext)
            speechRecognizer = SpeechRecognitionManager(appContext)
            progressRepository = VoiceProgressRepository(appContext)
            equalizerSettingsStore = VoiceEqualizerSettingsStore(appContext)
            tutorRepository = VoiceTutorRepository(appContext)
            adminConfigRepository = VoiceAdminConfigRepository(appContext)
            noteRecorder = VoiceNoteAudioRecorder(appContext)

            ttsManager.setListener(object : TextToSpeechManager.Listener {
                override fun onChunkStarted(chunkIndex: Int, totalChunks: Int, chunkText: String) {
                    val state = _playbackState.value
                    _playbackState.value = state.copy(
                        status = VoicePlaybackStatus.PLAYING,
                        currentChunkIndex = chunkIndex,
                        totalChunksInItem = totalChunks.coerceAtLeast(1),
                        activeSpokenPreview = chunkText,
                        usingCachedAudio = ttsManager.usingCachedAudio.value,
                        errorMessage = null
                    )
                    if (state.currentItem?.contentType == "STUDIO_MCQ") {
                        persistCurrentStudioQuestion()
                    }
                    updateNotificationService()
                }

                override fun onAllChunksCompleted() {
                    if (isVoiceStudioInteractiveSession()) {
                        _playbackState.update {
                            it.copy(
                                status = VoicePlaybackStatus.PAUSED,
                                activeSubtitle = if (_voiceMcqState.value.isCurrentSubmitted) {
                                    "Answer explanation complete"
                                } else {
                                    "Waiting for your answer"
                                }
                            )
                        }
                        updateNotificationService()
                        return
                    }
                    handleCurrentItemCompleted()
                }

                override fun onError(errorCode: String, message: String) {
                    _playbackState.update {
                        it.copy(status = VoicePlaybackStatus.ERROR, errorMessage = message)
                    }
                    recordError(
                        module = _playbackState.value.activeModule.id,
                        errorType = errorCode,
                        errorMessage = message
                    )
                }
            })

            // Forward TTS highlight position to Voice Studio UI state
            scope.launch {
                ttsManager.highlightPosition.collect { pos ->
                    _voiceHighlightPosition.value = pos
                }
            }
            scope.launch {
                ttsManager.spectrumLevels.collect { levels ->
                    _voiceAudioSpectrum.value = levels
                }
            }
            scope.launch {
                ttsManager.processingWarning.collect { warning ->
                    _voiceAudioProcessingWarning.value = warning
                }
            }

            scope.launch {
                speechRecognizer.uiState.collect { st ->
                    _recognitionState.value = st
                }
            }
            scope.launch {
                noteRecorder.isRecording.collect { _isRecordingNote.value = it }
            }
            scope.launch {
                noteRecorder.playingNoteId.collect { _playingNoteId.value = it }
            }
            initialized = true
            refreshAudioDeviceProfile()
            registerAudioDeviceCallback()
        }
        refreshForActiveAppAndUser()
    }

    fun currentAppId(): String = TenantAuthManager.normalizeInternalAppId(SampleData.currentActiveAppId.value)

    fun currentUserIdentity(): Pair<String, String> {
        val appId = currentAppId()
        val identity = TenantAuthManager.currentAccountIdentity(appId, appContext)
        val uid = identity?.uid ?: SampleData.userProfileState.value.firebaseUid.ifBlank { "guest" }
        val tenantId = identity?.firebaseAuthTenantId ?: TenantAuthManager.resolveBindingForAppId(appId).firebaseAuthTenantId
        return uid to tenantId
    }

    fun isOnline(): Boolean = if (initialized) progressRepository.isDeviceOnline() else true

    fun refreshForActiveAppAndUser() {
        if (!initialized) return
        val appId = currentAppId()
        val (uid, _) = currentUserIdentity()
        val cfg = adminConfigRepository.getConfigForApp(appId)
        _adminConfig.value = cfg
        _playbackState.update {
            it.copy(
                activeLanguageCode = VoiceLanguageManager.sanitizeRequestedLanguage(appId, it.activeLanguageCode),
                speechSpeed = if (it.status == VoicePlaybackStatus.IDLE) cfg.defaultSpeechSpeed else it.speechSpeed,
                isOfflineMode = !isOnline()
            )
        }
        _languageCapabilities.value = VoiceLanguageManager.inspectCapabilities(
            context = appContext,
            appId = appId,
            tts = ttsManager.getRawTtsInstance()
        )
        notesCollectJob?.cancel()
        notesCollectJob = scope.launch {
            progressRepository.observeNotesForCurrentUser(appId, uid).collect { notes ->
                _personalNotes.value = notes
            }
        }
        errorsCollectJob?.cancel()
        errorsCollectJob = scope.launch {
            progressRepository.observeErrorLogs(appId).collect { logs ->
                _errorLogs.value = logs
            }
        }
        scope.launch {
            val remoteCfg = adminConfigRepository.fetchConfigFromFirestore(appId)
            _adminConfig.value = remoteCfg
            val latest = progressRepository.getLatestResumeProgress(appId, uid)
            _resumeSummary.value = latest?.takeIf { !it.isCompleted && it.title.isNotBlank() }?.let {
                "${it.title} • Item ${it.lastItemIndex + 1}/${it.totalItems.coerceAtLeast(1)}"
            }
            refreshSmartRevisionQueue()
            loadPronunciationExercises(appId)
            progressRepository.syncPendingVoiceData(appId, uid)
            loadVoiceStudioSettings()
        }
    }

    fun computeSentenceAlignedChunkIndex(
        oldText: String,
        currentChunkIndex: Int,
        newText: String
    ): Int {
        val oldChunks = TextToSpeechManager.splitIntoChunks(oldText)
        val newChunks = TextToSpeechManager.splitIntoChunks(newText)
        if (newChunks.isEmpty()) return 0
        if (oldChunks.isEmpty()) return 0
        val safeOldChunk = currentChunkIndex.coerceIn(0, oldChunks.lastIndex)
        if (oldChunks.size == newChunks.size) {
            return safeOldChunk
        }
        val progressRatio = safeOldChunk.toFloat() / (oldChunks.size - 1).coerceAtLeast(1).toFloat()
        return kotlin.math.round(progressRatio * (newChunks.size - 1)).toInt().coerceIn(0, newChunks.lastIndex)
    }

    private fun computeAlignedWordIndex(
        oldText: String,
        newText: String,
        currentWordIndex: Int
    ): Int {
        val oldWordCount = Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(oldText).count()
        val newWordCount = Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(newText).count()
        if (oldWordCount == 0 || newWordCount == 0) return 0
        val oldLastIndex = (oldWordCount - 1).coerceAtLeast(1)
        val progress = currentWordIndex.coerceIn(0, oldLastIndex).toFloat() / oldLastIndex
        return kotlin.math.round(progress * (newWordCount - 1)).toInt().coerceIn(0, newWordCount - 1)
    }

    fun setPlaybackLanguage(requestedCode: String) {
        val appId = currentAppId()
        val safe = VoiceLanguageManager.sanitizeRequestedLanguage(appId, requestedCode)
        val prevState = _playbackState.value
        if (prevState.activeLanguageCode == safe) return

        _playbackState.update { it.copy(activeLanguageCode = safe) }
        ttsManager.setLanguage(safe)
        val preferredVoiceGender = _adminConfig.value.preferredVoiceGender
        val studioSettings = _voiceStudioSettings.value
        ttsManager.setVoice(
            safe,
            studioSettings.voiceName,
            studioSettings.voiceGender.ifBlank { preferredVoiceGender }
        )
        ttsManager.setSpeed(prevState.speechSpeed)

        if (isVoiceStudioSession()) {
            _voiceStudioSettings.update { it.copy(languageCode = safe) }
            persistStudioSettings(_voiceStudioSettings.value)
            val questions = _voiceMcqState.value.questions
            val currentQuestion = _voiceMcqState.value.currentQuestion
            if (questions.isEmpty() || currentQuestion == null) return

            if (_voiceStudioSettings.value.learningMode == VoiceLearningMode.INTERACTIVE) {
                val oldLang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(
                    currentQuestion,
                    appId,
                    prevState.activeLanguageCode
                )
                val newLang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(
                    currentQuestion,
                    appId,
                    safe
                )
                val oldText = studioInteractiveSpeech(currentQuestion, oldLang)
                val newText = studioInteractiveSpeech(currentQuestion, newLang)
                val alignedWord = computeAlignedWordIndex(
                    oldText,
                    newText,
                    _voiceHighlightPosition.value.wordIndex
                )
                val waitingForAnswer = prevState.status == VoicePlaybackStatus.PAUSED &&
                    prevState.activeSubtitle == "Waiting for your answer"
                if (!waitingForAnswer &&
                    prevState.status in setOf(VoicePlaybackStatus.PLAYING, VoicePlaybackStatus.PAUSED)
                ) {
                    readCurrentStudioQuestionWithHighlight(startWordIndex = alignedWord)
                    if (prevState.status == VoicePlaybackStatus.PAUSED) pausePlayback()
                } else {
                    updateNotificationService()
                }
            } else {
                val rebuiltQueue = buildStudioMcqPlaylist(questions, appId, safe)
                val currentIndex = _voiceMcqState.value.currentIndex.coerceIn(0, rebuiltQueue.lastIndex)
                val oldText = prevState.currentItem?.resolveSpeakableText(prevState.activeLanguageCode).orEmpty()
                val newText = rebuiltQueue[currentIndex].resolveSpeakableText(safe)
                val alignedWord = computeAlignedWordIndex(
                    oldText,
                    newText,
                    _voiceHighlightPosition.value.wordIndex
                )
                val alignedChunk = computeSentenceAlignedChunkIndex(oldText, prevState.currentChunkIndex, newText)
                _playbackState.update {
                    it.copy(
                        queue = rebuiltQueue,
                        currentIndex = currentIndex,
                        currentChunkIndex = alignedChunk,
                        totalChunksInItem = TextToSpeechManager.splitIntoChunks(newText).size.coerceAtLeast(1),
                        activeSpokenPreview = TextToSpeechManager.splitIntoChunks(newText).getOrNull(alignedChunk).orEmpty()
                    )
                }
                if (prevState.status in setOf(VoicePlaybackStatus.PLAYING, VoicePlaybackStatus.PAUSED)) {
                    speakItemAt(currentIndex, alignedChunk, startWordIndex = alignedWord)
                    if (prevState.status == VoicePlaybackStatus.PAUSED) pausePlayback()
                } else {
                    updateNotificationService()
                    persistCurrentStudioQuestion()
                }
            }
            return
        }

        // 1. Queue-based playback (Audio Lessons, Current Affairs, Revision)
        val currentItem = prevState.currentItem
        if (currentItem != null && prevState.queue.isNotEmpty()) {
            val oldText = currentItem.resolveSpeakableText(prevState.activeLanguageCode)
            val newText = currentItem.resolveSpeakableText(safe)
            val alignedChunk = computeSentenceAlignedChunkIndex(
                oldText = oldText,
                currentChunkIndex = prevState.currentChunkIndex,
                newText = newText
            )
            val newChunks = TextToSpeechManager.splitIntoChunks(newText)

            _playbackState.update {
                it.copy(
                    currentChunkIndex = alignedChunk,
                    totalChunksInItem = newChunks.size.coerceAtLeast(1),
                    activeSpokenPreview = newChunks.getOrNull(alignedChunk).orEmpty()
                )
            }

            if (prevState.status == VoicePlaybackStatus.PLAYING) {
                speakItemAt(prevState.currentIndex, chunkIndex = alignedChunk)
            } else {
                updateNotificationService()
                persistCurrentProgress(currentItem.id, isCompleted = false)
            }
            return
        }

        // 2. Voice MCQ Practice playback
        val currentMcq = _voiceMcqState.value.currentQuestion
        if (currentMcq != null && prevState.activeModule == VoiceModuleType.VOICE_MCQ_PRACTICE) {
            val oldLang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(currentMcq, appId, prevState.activeLanguageCode)
            val newLang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(currentMcq, appId, safe)
            val oldSpeech = buildQuestionSpeechText(currentMcq, oldLang, includeAnswer = false)
            val newSpeech = buildQuestionSpeechText(currentMcq, newLang, includeAnswer = false)
            val alignedChunk = computeSentenceAlignedChunkIndex(
                oldText = oldSpeech,
                currentChunkIndex = prevState.currentChunkIndex,
                newText = newSpeech
            )
            val newChunks = TextToSpeechManager.splitIntoChunks(newSpeech)
            _playbackState.update {
                it.copy(
                    currentChunkIndex = alignedChunk,
                    totalChunksInItem = newChunks.size.coerceAtLeast(1),
                    activeSpokenPreview = newChunks.getOrNull(alignedChunk).orEmpty()
                )
            }
            if (prevState.status == VoicePlaybackStatus.PLAYING) {
                ttsManager.speakText(
                    text = newSpeech,
                    languageCode = newLang,
                    startChunkIndex = alignedChunk
                )
                updateNotificationService()
            }
            return
        }

        if (prevState.status == VoicePlaybackStatus.PLAYING && currentItem != null) {
            speakItemAt(prevState.currentIndex, chunkIndex = 0)
        }
    }

    fun setSpeechSpeed(speed: Float) {
        val safeSpeed = VoiceConstants.SUPPORTED_SPEEDS.minByOrNull { kotlin.math.abs(it - speed) } ?: 1.0f
        _playbackState.update { it.copy(speechSpeed = safeSpeed) }
        ttsManager.setSpeed(safeSpeed)
        updateNotificationService()
    }

    fun toggleAutoAdvance() {
        _playbackState.update { it.copy(autoAdvance = !it.autoAdvance) }
    }

    // =========================================================================
    // AUDIO LESSONS / PDF NOTES / TOPIC MCQs PLAYBACK
    // =========================================================================

    fun buildLessonQueueForSubject(
        subject: Subject,
        unit: UnitModel? = null,
        topic: TopicModel? = null
    ): List<VoicePlaylistItem> {
        val appId = currentAppId()
        val secondaryLang = VoiceLanguageManager.getSecondaryLanguageForApp(appId).code
        val isFreeSubject = SampleData.isSubjectCompletelyFree(subject.id, appId)
        val isOfflineReady = progressRepository.isContentOfflineAvailable(
            appId = appId,
            subjectId = subject.id,
            unitId = unit?.id.orEmpty(),
            topicId = topic?.id.orEmpty()
        )
        val items = mutableListOf<VoicePlaylistItem>()

        // 1. Topic / Unit Study Notes
        if (topic != null && !topic.notesContent.isNullOrBlank()) {
            items.add(
                VoicePlaylistItem(
                    id = "note_${topic.id}",
                    contentType = "STUDY_NOTE",
                    appId = appId,
                    subjectId = subject.id,
                    unitId = unit?.id.orEmpty(),
                    topicId = topic.id,
                    title = "${topic.name} — Study Notes",
                    subtitle = "${subject.name} • ${unit?.name ?: "Overview"}",
                    englishText = topic.notesContent,
                    isFreeTierEligible = isFreeSubject,
                    isOfflineAvailable = isOfflineReady
                )
            )
        }

        // 2. Subject/Unit/Topic PDF learning materials summaries (extracted readable metadata & associated study notes)
        val pdfs = SampleData.pdfDocumentsState.filter { pdf ->
            pdf.isPublished &&
                (pdf.appId == appId || pdf.appId == "ALL") &&
                pdf.subjectId == subject.id &&
                (unit == null || pdf.unitId.isBlank() || pdf.unitId == unit.id) &&
                (topic == null || pdf.topicId.isBlank() || pdf.topicId == topic.id)
        }
        pdfs.forEach { pdf ->
            items.add(
                VoicePlaylistItem(
                    id = "pdf_${pdf.id}",
                    contentType = "PDF_TEXT",
                    appId = appId,
                    subjectId = subject.id,
                    unitId = pdf.unitId,
                    topicId = pdf.topicId,
                    title = pdf.title.ifBlank { pdf.fileName },
                    subtitle = "PDF Study Guide • ${pdf.formattedFileSize}",
                    englishText = buildString {
                        append("PDF Study Module: ${pdf.title.ifBlank { pdf.fileName }}. ")
                        append("Subject: ${subject.name}. ")
                        if (!topic?.description.isNullOrBlank()) append(topic?.description)
                    },
                    isFreeTierEligible = isFreeSubject,
                    isOfflineAvailable = OfflineSyncManager.isSubjectDownloaded(subject.id)
                )
            )
        }

        // 3. Matching MCQs + options + explanations
        val mcqs = SampleData.questionsState.filter { q ->
            (q.appId == appId || q.appId == "ALL") &&
                q.subjectId == subject.id &&
                (unit == null || q.unitId == unit.id) &&
                (topic == null || q.topicId == topic.id)
        }
        mcqs.forEachIndexed { idx, q ->
            items.add(
                questionToPlaylistItem(
                    question = q,
                    index = idx,
                    appId = appId,
                    secondaryLang = secondaryLang,
                    subjectName = subject.name,
                    isFreeSubject = isFreeSubject,
                    isOfflineReady = isOfflineReady
                )
            )
        }

        return items
    }

    fun startAudioLesson(
        subject: Subject,
        unit: UnitModel? = null,
        topic: TopicModel? = null
    ): Boolean {
        val appId = currentAppId()
        if (!SampleData.hasAccessToSubject(subject.id, appId)) {
            recordError(VoiceModuleType.AUDIO_LESSONS.id, "SUBSCRIPTION_BLOCKED", "Pro subscription required for ${subject.name}")
            _playbackState.update {
                it.copy(
                    status = VoicePlaybackStatus.ERROR,
                    errorMessage = "Pro subscription required for ${subject.name}. First subject is completely free."
                )
            }
            return false
        }
        val queue = buildLessonQueueForSubject(subject, unit, topic)
        if (queue.isEmpty()) {
            _playbackState.update {
                it.copy(
                    status = VoicePlaybackStatus.ERROR,
                    errorMessage = "No spoken study content available yet for ${topic?.name ?: subject.name}."
                )
            }
            return false
        }
        val contentId = topic?.id ?: unit?.id ?: subject.id
        scope.launch {
            val (uid, _) = currentUserIdentity()
            val saved = progressRepository.getProgressForContent(appId, uid, "LESSON", contentId)
            val resumeIdx = saved?.takeIf { !it.isCompleted }?.lastItemIndex?.coerceIn(0, queue.lastIndex) ?: 0
            val resumeChunk = saved?.takeIf { !it.isCompleted }?.lastChunkIndex?.coerceAtLeast(0) ?: 0
            startQueuePlayback(
                module = VoiceModuleType.AUDIO_LESSONS,
                queue = queue,
                startIndex = resumeIdx,
                startChunk = resumeChunk,
                contentId = contentId
            )
        }
        return true
    }

    // =========================================================================
    // AUDIO CURRENT AFFAIRS
    // =========================================================================

    fun startCurrentAffairsPlayback(
        articles: List<CurrentAffair>,
        startIndex: Int = 0
    ): Boolean {
        val appId = currentAppId()
        val secondaryLang = VoiceLanguageManager.getSecondaryLanguageForApp(appId).code
        val eligible = articles.filter {
            it.status.equals("PUBLISHED", ignoreCase = true) &&
                (it.appId == appId || appId in it.mappedAppIds || it.isSharedMultiApp)
        }
        if (eligible.isEmpty()) {
            _playbackState.update {
                it.copy(
                    status = VoicePlaybackStatus.ERROR,
                    errorMessage = "No published Current Affairs articles available to play."
                )
            }
            return false
        }
        val queue = eligible.map { article ->
            val enText = buildString {
                append(article.resolveLocalizedTitle("en", enforceApproval = true))
                append(". ")
                val sum = article.resolveLocalizedSummary("en", enforceApproval = true)
                if (sum.isNotBlank()) append("$sum. ")
                val body = article.resolveLocalizedContent("en", enforceApproval = true)
                if (body.isNotBlank()) append(body)
                val pts = article.resolveLocalizedKeyPoints("en", enforceApproval = true)
                if (pts.isNotEmpty()) append(" Key takeaways: ${pts.joinToString(". ")}.")
            }
            val secApproved = article.isTranslationApproved(secondaryLang) &&
                article.isTranslationVisibleToStudent(appId)
            val secText = if (secApproved) {
                buildString {
                    append(article.resolveLocalizedTitle(secondaryLang, enforceApproval = true))
                    append(". ")
                    val sum = article.resolveLocalizedSummary(secondaryLang, enforceApproval = true)
                    if (sum.isNotBlank()) append("$sum. ")
                    val body = article.resolveLocalizedContent(secondaryLang, enforceApproval = true)
                    if (body.isNotBlank()) append(body)
                }
            } else ""

            VoicePlaylistItem(
                id = "ca_${article.id}",
                contentType = "CURRENT_AFFAIRS",
                appId = appId,
                subjectId = "subj-current-affairs",
                title = article.title,
                subtitle = "${article.category} • ${article.publishedDate.ifBlank { article.month }}",
                englishText = enText,
                secondaryLanguageCode = secondaryLang,
                secondaryLanguageText = secText,
                secondaryLanguageApproved = secApproved,
                isFreeTierEligible = true,
                isOfflineAvailable = true,
                sourceArticleId = article.id
            )
        }
        startQueuePlayback(
            module = VoiceModuleType.AUDIO_CURRENT_AFFAIRS,
            queue = queue,
            startIndex = startIndex.coerceIn(0, queue.lastIndex),
            startChunk = 0,
            contentId = "ca_digest_${eligible.first().id}"
        )
        return true
    }

    fun startMonthlyDigestPlayback(monthly: MonthlyCurrentAffairsModel): Boolean {
        val articles = monthly.articles
        if (articles.isNotEmpty()) {
            return startCurrentAffairsPlayback(articles, 0)
        }
        val appId = currentAppId()
        val digestText = buildString {
            append("${monthly.title}. ")
            if (monthly.quickStudySummary.isNotBlank()) append("${monthly.quickStudySummary}. ")
            if (monthly.importantFacts.isNotEmpty()) {
                append("Important facts: ${monthly.importantFacts.joinToString(". ")}. ")
            }
            if (monthly.quickStudyNotes.isNotEmpty()) {
                append("Quick notes: ${monthly.quickStudyNotes.joinToString(". ")}.")
            }
        }
        if (digestText.isBlank()) return false
        val item = VoicePlaylistItem(
            id = "monthly_${monthly.id}",
            contentType = "CURRENT_AFFAIRS",
            appId = appId,
            title = monthly.title,
            subtitle = "Monthly Digest • ${monthly.month} ${monthly.year}",
            englishText = digestText,
            isFreeTierEligible = true,
            isOfflineAvailable = true
        )
        startQueuePlayback(
            module = VoiceModuleType.AUDIO_CURRENT_AFFAIRS,
            queue = listOf(item),
            startIndex = 0,
            startChunk = 0,
            contentId = monthly.id
        )
        return true
    }

    // =========================================================================
    // SMART AUDIO REVISION (Bookmarks + Incorrect Questions)
    // =========================================================================

    fun refreshSmartRevisionQueue() {
        if (!initialized) return
        scope.launch {
            _revisionItems.value = progressRepository.buildSmartRevisionQueue(currentAppId())
        }
    }

    fun startSmartRevisionPlayback(startIndex: Int = 0): Boolean {
        val items = _revisionItems.value
        val appId = currentAppId()
        val secondaryLang = VoiceLanguageManager.getSecondaryLanguageForApp(appId).code
        if (items.isEmpty()) {
            _playbackState.update {
                it.copy(
                    status = VoicePlaybackStatus.ERROR,
                    errorMessage = "No bookmarked or missed questions yet. Practice or bookmark questions to build your revision playlist."
                )
            }
            return false
        }
        val queue = items.mapIndexed { idx, rev ->
            questionToPlaylistItem(
                question = rev.question,
                index = idx,
                appId = appId,
                secondaryLang = secondaryLang,
                subjectName = "${rev.sourceReason} • Revision",
                isFreeSubject = true,
                isOfflineReady = true
            )
        }
        startQueuePlayback(
            module = VoiceModuleType.SMART_AUDIO_REVISION,
            queue = queue,
            startIndex = startIndex.coerceIn(0, queue.lastIndex),
            startChunk = 0,
            contentId = "smart_revision"
        )
        return true
    }

    // =========================================================================
    // VOICE MCQ PRACTICE (Speak Answer + Confirmation + Explanation)
    // =========================================================================

    fun loadVoiceMcqPractice(questions: List<Question>, startIndex: Int = 0) {
        val appId = currentAppId()
        val accessible = questions.filter { SampleData.hasAccessToSubject(it.subjectId, appId) }
        _voiceMcqState.value = VoiceMcqUiState(
            questions = accessible,
            currentIndex = startIndex.coerceIn(0, (accessible.size - 1).coerceAtLeast(0))
        )
        accessible.getOrNull(startIndex)?.let { q ->
            updateTutorContext(
                subjectId = q.subjectId,
                subjectName = q.subjectId,
                unitName = q.unitId,
                topicName = q.subtopic.ifBlank { q.topicId },
                questionId = q.id,
                questionContext = buildQuestionSpeechText(q, _playbackState.value.activeLanguageCode, includeAnswer = false)
            )
        }
    }

    fun readCurrentMcqQuestionAloud() {
        val q = _voiceMcqState.value.currentQuestion ?: return
        val lang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(q, currentAppId(), _playbackState.value.activeLanguageCode)
        val speech = buildQuestionSpeechText(q, lang, includeAnswer = false)
        speakSingleEphemeral(
            module = VoiceModuleType.VOICE_MCQ_PRACTICE,
            title = "Voice MCQ ${_voiceMcqState.value.currentIndex + 1}/${_voiceMcqState.value.questions.size}",
            subtitle = q.subtopic.ifBlank { q.subjectId },
            text = speech,
            languageCode = lang,
            highlightEnabled = true
        )
    }

    fun readCurrentMcqOptionsOnly() {
        val q = _voiceMcqState.value.currentQuestion ?: return
        val lang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(q, currentAppId(), _playbackState.value.activeLanguageCode)
        val loc = if (lang != "en") q.getLocalizedContent(lang) else null
        val opts = loc?.options?.takeIf { it.isNotEmpty() } ?: q.options
        val text = listOf("A", "B", "C", "D")
            .mapNotNull { k -> opts[k]?.let { "Option $k: $it." } }
            .joinToString(" ")
        speakSingleEphemeral(
            module = VoiceModuleType.VOICE_MCQ_PRACTICE,
            title = "MCQ Options",
            subtitle = "Speak A, B, C, or D",
            text = text,
            languageCode = lang,
            highlightEnabled = true
        )
    }

    fun listenForMcqVoiceAnswer() {
        val mcq = _voiceMcqState.value.currentQuestion ?: return
        pausePlayback() // Strict separation: never speak over mic capture
        val appId = currentAppId()
        val lang = _playbackState.value.activeLanguageCode
        speechRecognizer.startListening(
            languageCode = lang,
            preferOffline = !isOnline(),
            onFinalTranscript = { transcript, _ ->
                processMcqSpokenTranscript(transcript, mcq)
            },
            onError = { code, message ->
                recordError(VoiceModuleType.VOICE_MCQ_PRACTICE.id, code, message)
                _voiceMcqState.update { it.copy(ambiguityPrompt = message) }
            }
        )
    }

    fun processMcqSpokenTranscript(transcript: String, question: Question? = _voiceMcqState.value.currentQuestion) {
        val q = question ?: return
        // First check if user spoke a navigation/control command (next, repeat, explain, pause...)
        val cmd = VoiceCommandProcessor.parseCommand(transcript)
        if (cmd.type != VoiceCommandType.UNKNOWN &&
            cmd.type !in setOf(
                VoiceCommandType.SELECT_OPTION_A,
                VoiceCommandType.SELECT_OPTION_B,
                VoiceCommandType.SELECT_OPTION_C,
                VoiceCommandType.SELECT_OPTION_D
            )
        ) {
            executeVoiceCommand(cmd)
            return
        }

        // Prevent duplicate submissions
        if (_voiceMcqState.value.submittedAnswers.containsKey(q.id)) {
            _voiceMcqState.update {
                it.copy(lastCommandFeedback = "Answer already confirmed for this question. Say 'Next' to continue.")
            }
            return
        }

        val languageCode = VoiceLanguageManager.resolveSpeakableQuestionLanguage(
            q,
            currentAppId(),
            _playbackState.value.activeLanguageCode
        )
        val localizedOptions = if (languageCode == "en") {
            null
        } else {
            q.getLocalizedContent(languageCode)?.options
        }
        val parse = VoiceCommandProcessor.parseMcqAnswer(transcript, localizedOptions ?: q.options)
        if (parse.isAmbiguous || parse.matchedOptionLetter == null) {
            val hint = if (parse.candidateLetters.isNotEmpty()) {
                "Ambiguous between options ${parse.candidateLetters.joinToString(" & ")}. Please say 'Option A/B/C/D' clearly."
            } else {
                "Heard \"$transcript\" — didn't match an option clearly. Say 'Option A', 'B', 'C', or 'D'."
            }
            _voiceMcqState.update {
                it.copy(
                    pendingSpokenOption = null,
                    pendingRecognizedTranscript = transcript,
                    ambiguityPrompt = hint
                )
            }
        } else {
            if (isVoiceStudioInteractiveSession()) {
                submitStudioInteractiveAnswer(parse.matchedOptionLetter)
                return
            }
            _voiceMcqState.update {
                it.copy(
                    pendingSpokenOption = parse.matchedOptionLetter,
                    pendingRecognizedTranscript = transcript,
                    ambiguityPrompt = null,
                    lastCommandFeedback = "Recognized Option ${parse.matchedOptionLetter}. Tap Confirm or say 'Confirm'."
                )
            }
        }
    }

    fun selectMcqOptionManually(optionLetter: String) {
        val q = _voiceMcqState.value.currentQuestion ?: return
        if (_voiceMcqState.value.submittedAnswers.containsKey(q.id)) return
        _voiceMcqState.update {
            it.copy(
                pendingSpokenOption = optionLetter.uppercase(),
                pendingRecognizedTranscript = "Selected Option ${optionLetter.uppercase()}",
                ambiguityPrompt = null
            )
        }
    }

    fun confirmPendingMcqAnswer() {
        val state = _voiceMcqState.value
        val q = state.currentQuestion ?: return
        val chosen = state.pendingSpokenOption ?: return
        // Duplicate submission prevention
        if (state.submittedAnswers.containsKey(q.id)) return

        val updatedMap = state.submittedAnswers + (q.id to chosen)
        val isCorrect = chosen.equals(q.correctOption, ignoreCase = true)
        if (isCorrect) sessionCorrectVoiceAnswers += 1

        _voiceMcqState.update {
            it.copy(
                submittedAnswers = updatedMap,
                pendingSpokenOption = null,
                ambiguityPrompt = null,
                showExplanation = true,
                lastCommandFeedback = if (isCorrect) "Correct! Option $chosen." else "Incorrect. Correct answer is Option ${q.correctOption}."
            )
        }

        // Read result + explanation aloud
        val lang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(q, currentAppId(), _playbackState.value.activeLanguageCode)
        val loc = if (lang != "en") q.getLocalizedContent(lang) else null
        val correctText = (loc?.options?.get(q.correctOption) ?: q.options[q.correctOption]).orEmpty()
        val exp = (loc?.explanation?.takeIf { it.isNotBlank() } ?: q.explanation.orEmpty())
        val feedbackSpeech = buildString {
            if (isCorrect) {
                append("Correct! Option $chosen, $correctText. ")
            } else {
                append("Incorrect. You selected Option $chosen. The correct answer is Option ${q.correctOption}, $correctText. ")
            }
            if (exp.isNotBlank()) append("Explanation: $exp")
        }
        speakSingleEphemeral(
            module = VoiceModuleType.VOICE_MCQ_PRACTICE,
            title = if (isCorrect) "Correct Answer" else "Answer Review",
            subtitle = "Correct Option ${q.correctOption}",
            text = feedbackSpeech,
            languageCode = lang,
            highlightEnabled = true
        )
        persistSessionAsync()
    }

    fun cancelPendingMcqSelection() {
        _voiceMcqState.update {
            it.copy(pendingSpokenOption = null, pendingRecognizedTranscript = "", ambiguityPrompt = null)
        }
    }

    fun nextMcqQuestion() {
        val state = _voiceMcqState.value
        if (state.currentIndex + 1 < state.questions.size) {
            val nextIdx = state.currentIndex + 1
            _voiceMcqState.update {
                it.copy(
                    currentIndex = nextIdx,
                    pendingSpokenOption = null,
                    pendingRecognizedTranscript = "",
                    ambiguityPrompt = null,
                    showExplanation = false
                )
            }
            readCurrentMcqQuestionAloud()
        }
    }

    fun previousMcqQuestion() {
        val state = _voiceMcqState.value
        if (state.currentIndex > 0) {
            _voiceMcqState.update {
                it.copy(
                    currentIndex = state.currentIndex - 1,
                    pendingSpokenOption = null,
                    pendingRecognizedTranscript = "",
                    ambiguityPrompt = null,
                    showExplanation = false
                )
            }
            readCurrentMcqQuestionAloud()
        }
    }

    // =========================================================================
    // VOICE STUDIO - SETTINGS & PERSISTENCE
    // =========================================================================

    fun updateVoiceStudioSettings(settings: VoiceStudioSettings) {
        val previousSettings = _voiceStudioSettings.value
        val safeLang = VoiceLanguageManager.sanitizeRequestedLanguage(currentAppId(), settings.languageCode)
        val updated = settings.copy(languageCode = safeLang)
        _voiceStudioSettings.value = updated
        if (!updated.wordHighlightEnabled) {
            _voiceHighlightPosition.value = _voiceHighlightPosition.value.copy(
                currentWord = "",
                isSpeaking = false
            )
        }
        ttsManager.setSpeed(updated.speechSpeed)
        ttsManager.setPitch(updated.speechPitch)
        ttsManager.setVolume(updated.volume)
        ttsManager.setVoice(safeLang, updated.voiceName, updated.voiceGender)
        if (_playbackState.value.activeLanguageCode != safeLang && isVoiceStudioSession()) {
            setPlaybackLanguage(safeLang)
        } else if (isVoiceStudioSession() &&
            (previousSettings.voiceName != updated.voiceName ||
                previousSettings.voiceGender != updated.voiceGender ||
                previousSettings.highlightType != updated.highlightType)
        ) {
            val state = _playbackState.value
            val waitingForAnswer = isVoiceStudioInteractiveSession() &&
                state.status == VoicePlaybackStatus.PAUSED &&
                state.activeSubtitle == "Waiting for your answer"
            if (!waitingForAnswer &&
                state.status in setOf(VoicePlaybackStatus.PLAYING, VoicePlaybackStatus.PAUSED)
            ) {
                if (isVoiceStudioInteractiveSession()) {
                    readCurrentStudioQuestionWithHighlight(
                        startWordIndex = _voiceHighlightPosition.value.wordIndex
                    )
                } else {
                    speakItemAt(
                        index = state.currentIndex,
                        startWordIndex = _voiceHighlightPosition.value.wordIndex
                    )
                }
                if (state.status == VoicePlaybackStatus.PAUSED) pausePlayback()
            }
        }
        persistStudioSettings(updated)
        if (previousSettings.languageCode != updated.languageCode ||
            previousSettings.voiceName != updated.voiceName
        ) {
            scope.launch { loadCurrentAudioProfile() }
        }
    }

    fun setVoiceAudioProfile(profile: VoiceAudioProfile, persist: Boolean = true) {
        val normalized = profile.normalized()
        _voiceAudioProfile.value = normalized
        if (!initialized) return
        ttsManager.setAudioProfile(normalized)
        if (persist) {
            val key = currentAudioProfileKey()
            scope.launch { equalizerSettingsStore.saveProfile(key, normalized) }
        }
    }

    fun applyVoiceEqualizerPreset(preset: VoiceEqualizerPreset) {
        setVoiceAudioProfile(VoiceAudioProfile.forPreset(preset))
    }

    fun previewVoiceAudioProfile(
        profile: VoiceAudioProfile,
        settingsOverride: VoiceStudioSettings = _voiceStudioSettings.value
    ) {
        if (!initialized) return
        if (audioPreviewInProgress) ttsManager.stopVoicePreview()
        val wasPlaying = _playbackState.value.status == VoicePlaybackStatus.PLAYING
        if (wasPlaying) pausePlayback()
        audioPreviewInProgress = true
        resumeAfterAudioPreview = wasPlaying
        val settings = settingsOverride
        val language = VoiceLanguageManager.sanitizeRequestedLanguage(currentAppId(), settings.languageCode)
        val sample = sampleTextForLanguage(language)
        ttsManager.previewVoice(
            languageCode = language,
            voiceName = settings.voiceName,
            gender = settings.voiceGender,
            text = sample,
            speed = settings.speechSpeed,
            volume = settings.volume,
            profile = profile,
            onComplete = {
                audioPreviewInProgress = false
                if (resumeAfterAudioPreview && _playbackState.value.status == VoicePlaybackStatus.PAUSED) {
                    resumePlayback()
                }
                resumeAfterAudioPreview = false
            }
        )
    }

    private fun sampleTextForLanguage(language: String): String = when (language) {
        "hi" -> "यह आवाज़ और ऑडियो प्रोफ़ाइल का नमूना है।"
        "te" -> "ఇది స్వరం మరియు ఆడియో ప్రొఫైల్ నమూనా."
        "ta" -> "இது குரல் மற்றும் ஒலி சுயவிவர மாதிரி."
        "kn" -> "ಇದು ಧ್ವನಿ ಮತ್ತು ಆಡಿಯೊ ಪ್ರೊಫೈಲ್ ಮಾದರಿ."
        "ml" -> "ഇത് ശബ്ദത്തിന്റെയും ഓഡിയോ പ്രൊഫൈലിന്റെയും മാതൃകയാണ്."
        "mr" -> "हा आवाज आणि ऑडिओ प्रोफाइलचा नमुना आहे."
        "bn" -> "এটি কণ্ঠ এবং অডিও প্রোফাইলের নমুনা।"
        "or" -> "ଏହା ସ୍ୱର ଏବଂ ଅଡିଓ ପ୍ରୋଫାଇଲର ନମୁନା।"
        "gu" -> "આ અવાજ અને ઓડિયો પ્રોફાઇલનો નમૂનો છે."
        "pa" -> "ਇਹ ਆਵਾਜ਼ ਅਤੇ ਆਡੀਓ ਪ੍ਰੋਫਾਈਲ ਦਾ ਨਮੂਨਾ ਹੈ।"
        "as" -> "এইটো কণ্ঠ আৰু অডিঅ' প্ৰ'ফাইলৰ নমুনা।"
        else -> "This is a sample of the selected voice and audio profile."
    }

    private fun currentAudioProfileKey(): String = VoiceAudioProfile().storageKey(
        appId = currentAppId(),
        languageCode = _voiceStudioSettings.value.languageCode,
        voiceName = _voiceStudioSettings.value.voiceName,
        deviceProfileKey = _voiceAudioDevice.value.profileKey
    )

    private suspend fun loadCurrentAudioProfile() {
        if (!initialized) return
        val profile = equalizerSettingsStore.getProfile(currentAudioProfileKey())
        _voiceAudioProfile.value = profile
        ttsManager.setAudioProfile(profile)
    }

    private fun refreshAudioDeviceProfile() {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        val bluetooth = outputs.firstOrNull { device ->
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        val wired = outputs.firstOrNull { device ->
            device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        val device = when {
            bluetooth != null -> {
                val name = bluetooth.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth audio"
                VoiceAudioDevice(
                    type = VoiceAudioOutputType.BLUETOOTH,
                    displayName = name,
                    profileKey = "bluetooth_${name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_")}"
                )
            }
            wired != null -> {
                val name = wired.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Wired headphones"
                VoiceAudioDevice(
                    type = VoiceAudioOutputType.WIRED_HEADPHONES,
                    displayName = name,
                    profileKey = "wired_${name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_")}"
                )
            }
            else -> VoiceAudioDevice()
        }
        if (_voiceAudioDevice.value != device) {
            _voiceAudioDevice.value = device
            if (initialized) scope.launch { loadCurrentAudioProfile() }
        }
    }

    private fun registerAudioDeviceCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioDeviceCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                refreshAudioDeviceProfile()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                refreshAudioDeviceProfile()
            }
        }.also { audioManager.registerAudioDeviceCallback(it, Handler(Looper.getMainLooper())) }
    }

    fun setVoiceStudioLearningMode(mode: VoiceLearningMode) {
        val activeQuestion = _voiceMcqState.value.currentQuestion
        val activeIndex = _voiceMcqState.value.currentIndex
        val activeStudioSession = isVoiceStudioSession()
        val previousMode = _voiceStudioSettings.value.learningMode
        _voiceStudioSettings.update { it.copy(learningMode = mode) }
        persistStudioSettings(_voiceStudioSettings.value)
        if (activeStudioSession && activeQuestion != null && mode != previousMode) {
            if (mode == VoiceLearningMode.CONTINUOUS) {
                startVoiceStudioContinuous(activeQuestion.subjectId, activeQuestion.topicId, activeIndex)
            } else {
                startVoiceStudioInteractive(activeQuestion.subjectId, activeQuestion.topicId, activeIndex)
            }
        }
    }

    fun updateVoiceStudioHighlightType(highlightType: VoiceHighlightType) {
        _voiceStudioSettings.update { it.copy(highlightType = highlightType) }
        persistStudioSettings(_voiceStudioSettings.value)
    }

    private fun persistStudioSettings(settings: VoiceStudioSettings) {
        if (!initialized) return
        val appId = currentAppId()
        val (uid, tenantId) = currentUserIdentity()
        scope.launch {
            progressRepository.saveVoiceStudioSettings(
                appId = appId,
                userId = uid,
                tenantId = tenantId,
                settings = settings
            )
        }
    }

    private fun loadVoiceStudioSettings() {
        if (!initialized) return
        val appId = currentAppId()
        val (uid, _) = currentUserIdentity()
        scope.launch {
            val saved = progressRepository.getVoiceStudioSettings(appId, uid)
            if (saved != null) {
                val safeLang = VoiceLanguageManager.sanitizeRequestedLanguage(appId, saved.languageCode)
                _voiceStudioSettings.value = saved.copy(languageCode = safeLang)
                ttsManager.setSpeed(saved.speechSpeed)
                ttsManager.setPitch(saved.speechPitch)
                ttsManager.setVolume(saved.volume)
                ttsManager.setVoice(safeLang, saved.voiceName, saved.voiceGender)
            }
            loadCurrentAudioProfile()
        }
    }

    fun availableTtsVoices(languageCode: String) = ttsManager.availableVoices(languageCode)

    fun previewTtsVoice(settings: VoiceStudioSettings) {
        if (audioPreviewInProgress) ttsManager.stopVoicePreview()
        val wasPlaying = _playbackState.value.status == VoicePlaybackStatus.PLAYING
        if (wasPlaying) pausePlayback()
        audioPreviewInProgress = true
        resumeAfterAudioPreview = wasPlaying
        val language = VoiceLanguageManager.sanitizeRequestedLanguage(currentAppId(), settings.languageCode)
        val sample = when (language) {
            "hi" -> "यह आवाज़ का एक नमूना है।"
            "te" -> "ఇది స్వరానికి ఒక నమూనా."
            "ta" -> "இது குரலுக்கான ஒரு மாதிரி."
            "kn" -> "ಇದು ಧ್ವನಿಯ ಮಾದರಿ."
            "ml" -> "ഇത് ശബ്ദത്തിന്റെ ഒരു മാതൃകയാണ്."
            "mr" -> "हा आवाजाचा नमुना आहे."
            "bn" -> "এটি কণ্ঠের একটি নমুনা।"
            "or" -> "ଏହା ଏକ ସ୍ୱର ନମୁନା।"
            "gu" -> "આ અવાજનો નમૂનો છે."
            "pa" -> "ਇਹ ਆਵਾਜ਼ ਦਾ ਨਮੂਨਾ ਹੈ।"
            "as" -> "এইটো এটা কণ্ঠৰ নমুনা।"
            else -> "This is a sample of the selected voice."
        }
        ttsManager.previewVoice(
            languageCode = language,
            voiceName = settings.voiceName,
            gender = settings.voiceGender,
            text = sample,
            speed = settings.speechSpeed,
            volume = settings.volume,
            profile = _voiceAudioProfile.value,
            onComplete = {
                audioPreviewInProgress = false
                if (resumeAfterAudioPreview && _playbackState.value.status == VoicePlaybackStatus.PAUSED) {
                    resumePlayback()
                }
                resumeAfterAudioPreview = false
            }
        )
    }

    // =========================================================================
    // VOICE STUDIO - QUEUE BUILDER
    // =========================================================================

    /** Build a queue of Voice MCQ questions for a given subject/topic. */
    private fun buildStudioMcqQueue(subjectId: String, topicId: String? = null): List<Question> {
        val appId = currentAppId()
        return SampleData.questionsState.filter { q ->
            (q.appId == appId || q.appId == "ALL") &&
                q.subjectId == subjectId &&
                (topicId.isNullOrBlank() || q.topicId == topicId) &&
                SampleData.hasAccessToSubject(q.subjectId, appId) &&
                q.isActive
        }.sortedWith(
            compareBy<Question> { q ->
                when (q.contentLevel) {
                    "SUBJECT" -> 0
                    "UNIT" -> 1
                    "TOPIC" -> 2
                    else -> 3
                }
            }.thenBy { it.id }
        )
    }

    private fun buildStudioMcqPlaylist(
        questions: List<Question>,
        appId: String,
        requestedLanguageCode: String,
        mode: VoiceLearningMode = VoiceLearningMode.CONTINUOUS
    ): List<VoicePlaylistItem> {
        return questions.mapIndexed { index, question ->
            val approvedTranslations = VoiceLanguageManager.getPermittedLanguagesForApp(appId)
                .mapNotNull { language ->
                    val code = language.code
                    if (code == "en") return@mapNotNull null
                    val localized = question.getLocalizedContent(code)
                    if (localized == null ||
                        localized.question.isBlank() ||
                        localized.resolvedStatus() != TranslationWorkflowStatus.APPROVED
                    ) {
                        null
                    } else {
                        code to buildQuestionSpeechText(question, code, includeAnswer = true)
                    }
                }.toMap()
            val secondaryCode = VoiceLanguageManager.resolveSpeakableQuestionLanguage(
                question,
                appId,
                requestedLanguageCode
            )
            VoicePlaylistItem(
                id = "studio_mcq_${question.id}",
                contentType = "STUDIO_MCQ",
                appId = appId,
                subjectId = question.subjectId,
                unitId = question.unitId,
                topicId = question.topicId,
                title = "Question ${index + 1} • ${question.subtopic.ifBlank { question.subjectId }}",
                subtitle = "${question.difficulty} • ${mode.title}",
                englishText = buildQuestionSpeechText(question, "en", includeAnswer = true),
                secondaryLanguageCode = secondaryCode,
                secondaryLanguageText = approvedTranslations[secondaryCode].orEmpty(),
                secondaryLanguageApproved = approvedTranslations.containsKey(secondaryCode),
                explanationEnglish = question.explanation.orEmpty(),
                explanationSecondary = question.getLocalizedContent(secondaryCode)?.explanation.orEmpty(),
                localizedTexts = approvedTranslations,
                sourceQuestionId = question.id
            )
        }
    }

    private fun isVoiceStudioSession(): Boolean =
        voiceStudioSessionActive &&
            _playbackState.value.activeModule == VoiceModuleType.VOICE_MCQ_PRACTICE

    fun hasActiveVoiceStudioSession(): Boolean = isVoiceStudioSession()

    private fun isVoiceStudioInteractiveSession(): Boolean =
        isVoiceStudioSession() &&
            _voiceStudioSettings.value.learningMode == VoiceLearningMode.INTERACTIVE

    private fun studioInteractiveSpeech(question: Question, languageCode: String): String {
        val language = VoiceLanguageManager.resolveSpeakableQuestionLanguage(
            question,
            currentAppId(),
            languageCode
        )
        return if (_voiceMcqState.value.isCurrentSubmitted) {
            val selected = _voiceMcqState.value.submittedAnswers[question.id].orEmpty()
            buildStudioAnswerSpeech(question, selected, language)
        } else {
            buildQuestionSpeechText(question, language, includeAnswer = false)
        }
    }

    // =========================================================================
    // VOICE STUDIO - CONTINUOUS LEARNING MODE
    // =========================================================================

    /**
     * Start Voice Studio Continuous Learning Mode.
     * Reads every question, all options, correct answer, and explanation sequentially.
     * No manual interaction required.
     */
    fun startVoiceStudioContinuous(
        subjectId: String,
        topicId: String? = null,
        startIndex: Int = 0,
        startChunkIndex: Int = 0,
        startWordIndex: Int = 0
    ) {
        voiceStudioSessionActive = true
        val appId = currentAppId()
        val questions = buildStudioMcqQueue(subjectId, topicId)
        if (questions.isEmpty()) {
            _playbackState.update {
                it.copy(
                    status = VoicePlaybackStatus.ERROR,
                    errorMessage = "No questions available for this subject/topic."
                )
            }
            return
        }

        val settings = _voiceStudioSettings.value.copy(learningMode = VoiceLearningMode.CONTINUOUS)
        _voiceStudioSettings.value = settings
        val safeIdx = startIndex.coerceIn(0, questions.lastIndex)
        _voiceMcqState.value = VoiceMcqUiState(questions = questions, currentIndex = safeIdx)
        val queue = buildStudioMcqPlaylist(questions, appId, settings.languageCode)
        _voiceHighlightPosition.value = VoiceHighlightPosition(
            wordIndex = 0, totalWords = 0, currentWord = "", isSpeaking = false
        )

        startQueuePlayback(
            module = VoiceModuleType.VOICE_MCQ_PRACTICE,
            queue = queue,
            startIndex = safeIdx,
            startChunk = startChunkIndex,
            contentId = "studio_continuous_${subjectId}_${topicId ?: "all"}",
            startWordIndex = startWordIndex
        )

        persistStudioProgress(subjectId, topicId, safeIdx)
    }

    // =========================================================================
    // VOICE STUDIO - INTERACTIVE LEARNING MODE
    // =========================================================================

    /**
     * Start Voice Studio Interactive Learning Mode.
     * Reads question + all options, pauses for user answer, shows feedback, auto-advances.
     */
    fun startVoiceStudioInteractive(
        subjectId: String,
        topicId: String? = null,
        startIndex: Int = 0,
        startChunkIndex: Int = 0,
        startWordIndex: Int = 0
    ) {
        voiceStudioSessionActive = true
        val appId = currentAppId()
        val questions = buildStudioMcqQueue(subjectId, topicId)
        if (questions.isEmpty()) {
            _playbackState.update {
                it.copy(
                    status = VoicePlaybackStatus.ERROR,
                    errorMessage = "No questions available for this subject/topic."
                )
            }
            return
        }

        val settings = _voiceStudioSettings.value
        val safeIdx = startIndex.coerceIn(0, questions.lastIndex)

        _voiceMcqState.value = VoiceLearningManager.VoiceMcqUiState(
            questions = questions,
            currentIndex = safeIdx
        )

        _voiceStudioSettings.update { it.copy(learningMode = VoiceLearningMode.INTERACTIVE) }
        _voiceHighlightPosition.value = VoiceHighlightPosition(
            wordIndex = 0, totalWords = 0, currentWord = "", isSpeaking = false
        )

        readCurrentStudioQuestionWithHighlight(
            startChunkIndex = startChunkIndex,
            startWordIndex = startWordIndex
        )

        persistStudioProgress(subjectId, topicId, safeIdx)
    }

    /** Read the current studio question with synchronized highlighting (Interactive mode). */
    fun readCurrentStudioQuestionWithHighlight(
        startChunkIndex: Int = 0,
        startWordIndex: Int = 0
    ) {
        val q = _voiceMcqState.value.currentQuestion ?: return
        val settings = _voiceStudioSettings.value
        val appId = currentAppId()
        val lang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(q, appId, settings.languageCode)
        val speech = buildQuestionSpeechText(q, lang, includeAnswer = false)
        val queue = buildStudioMcqPlaylist(
            questions = _voiceMcqState.value.questions,
            appId = appId,
            requestedLanguageCode = lang,
            mode = VoiceLearningMode.INTERACTIVE
        )

        _playbackState.update {
            it.copy(
                activeModule = VoiceModuleType.VOICE_MCQ_PRACTICE,
                queue = queue,
                currentIndex = _voiceMcqState.value.currentIndex,
                currentChunkIndex = startChunkIndex,
                status = VoicePlaybackStatus.PLAYING,
                errorMessage = null,
                activeTitle = "Voice Studio Interactive",
                activeSubtitle = "Question ${_voiceMcqState.value.currentIndex + 1}/${_voiceMcqState.value.questions.size}",
                activeLanguageCode = lang,
                speechSpeed = settings.speechSpeed
            )
        }

        ttsManager.setVoice(lang, settings.voiceName, settings.voiceGender)
        ttsManager.speakText(
            text = speech,
            languageCode = lang,
            startChunkIndex = startChunkIndex,
            highlightEnabled = true,
            highlightType = settings.highlightType,
            onWordHighlight = { _, _, _ -> persistCurrentStudioQuestion() },
            onComplete = { persistCurrentStudioQuestion() },
            startWordIndex = startWordIndex
        )

        updateNotificationService()
        persistStudioProgress(
            subjectId = q.subjectId,
            topicId = q.topicId,
            questionIndex = _voiceMcqState.value.currentIndex
        )
    }

    /** Submit an answer in Interactive mode, give feedback, and auto-advance. */
    fun submitStudioInteractiveAnswer(selectedOption: String) {
        val state = _voiceMcqState.value
        val q = state.currentQuestion ?: return
        if (_voiceStudioSettings.value.learningMode != VoiceLearningMode.INTERACTIVE) return
        if (selectedOption.uppercase() !in listOf("A", "B", "C", "D")) return
        if (state.submittedAnswers.containsKey(q.id)) return

        val settings = _voiceStudioSettings.value
        val appId = currentAppId()
        val lang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(q, appId, settings.languageCode)

        val isCorrect = selectedOption.equals(q.correctOption, ignoreCase = true)
        val updatedMap = state.submittedAnswers + (q.id to selectedOption)
        if (isCorrect) sessionCorrectVoiceAnswers += 1

        _voiceMcqState.update {
            it.copy(
                submittedAnswers = updatedMap,
                showExplanation = true,
                lastCommandFeedback = if (isCorrect) "Correct! Option $selectedOption." else "Incorrect. Correct answer is Option ${q.correctOption}."
            )
        }

        // Trigger celebration animation for correct answers in interactive mode
        if (isCorrect && settings.successAnimationEnabled) {
            _correctAnswerTrigger.value = true
            // Auto-reset after animation completes (1.4s)
            scope.launch {
                delay(1400L)
                _correctAnswerTrigger.value = false
            }
        }

        val feedbackSpeech = buildStudioAnswerSpeech(q, selectedOption, lang)

        _playbackState.update {
            it.copy(
                status = VoicePlaybackStatus.PLAYING,
                activeSubtitle = if (isCorrect) "Correct Answer" else "Answer Review",
                currentChunkIndex = 0
            )
        }

        ttsManager.setVoice(lang, settings.voiceName, settings.voiceGender)
        ttsManager.speakText(
            text = feedbackSpeech,
            languageCode = lang,
            startChunkIndex = 0,
            highlightEnabled = true,
            highlightType = settings.highlightType,
            onWordHighlight = { _, _, _ -> persistCurrentStudioQuestion() },
            onComplete = {
                scope.launch {
                    delay(settings.autoAdvanceDelayMs)
                    nextStudioInteractiveQuestion()
                }
            },
            startWordIndex = 0
        )

        updateNotificationService()
        persistCurrentStudioQuestion()
        persistSessionAsync()
    }

    private fun buildStudioAnswerSpeech(question: Question, selectedOption: String, languageCode: String): String {
        val loc = if (languageCode != "en") question.getLocalizedContent(languageCode) else null
        val correctText = (loc?.options?.get(question.correctOption) ?: question.options[question.correctOption])
            .orEmpty()
        val explanation = loc?.explanation?.takeIf { it.isNotBlank() } ?: question.explanation.orEmpty()
        val isCorrect = selectedOption.equals(question.correctOption, ignoreCase = true)
        return buildString {
            append(if (isCorrect) "Correct." else "Not quite.")
            if (correctText.isNotBlank()) {
                append(" ")
                append(if (isCorrect) correctText else "The correct answer is $correctText.")
            }
            if (explanation.isNotBlank()) {
                append(" ")
                append(explanation)
            }
        }
    }

    fun nextStudioInteractiveQuestion() {
        val state = _voiceMcqState.value
        if (state.currentIndex + 1 < state.questions.size) {
            val nextIdx = state.currentIndex + 1
            _voiceMcqState.update {
                it.copy(
                    currentIndex = nextIdx,
                    pendingSpokenOption = null,
                    pendingRecognizedTranscript = "",
                    ambiguityPrompt = null,
                    showExplanation = false
                )
            }
            readCurrentStudioQuestionWithHighlight()
        } else {
            _playbackState.update {
                it.copy(status = VoicePlaybackStatus.COMPLETED)
            }
            if (isVoiceStudioSession()) {
                val question = _voiceMcqState.value.currentQuestion
                if (question != null) {
                    persistStudioProgress(
                        subjectId = question.subjectId,
                        topicId = question.topicId,
                        questionIndex = _voiceMcqState.value.currentIndex,
                        playbackChunkIndex = _playbackState.value.totalChunksInItem,
                        playbackWordIndex = _voiceHighlightPosition.value.totalWords,
                        isCompleted = true
                    )
                }
            }
            updateNotificationService()
        }
    }

    fun previousStudioInteractiveQuestion() {
        val state = _voiceMcqState.value
        if (state.currentIndex > 0) {
            _voiceMcqState.update {
                it.copy(
                    currentIndex = state.currentIndex - 1,
                    pendingSpokenOption = null,
                    pendingRecognizedTranscript = "",
                    ambiguityPrompt = null,
                    showExplanation = false
                )
            }
            readCurrentStudioQuestionWithHighlight()
        }
    }

    fun stopVoiceStudio() {
        voiceStudioSessionActive = false
        stopPlayback()
        _voiceMcqState.value = VoiceLearningManager.VoiceMcqUiState()
        _voiceHighlightPosition.value = VoiceHighlightPosition()
        studioProgressJob?.cancel()
        if (initialized) {
            val (uid, _) = currentUserIdentity()
            scope.launch { progressRepository.clearVoiceStudioProgress(currentAppId(), uid) }
        }
    }

    private fun persistStudioProgress(
        subjectId: String,
        topicId: String?,
        questionIndex: Int,
        playbackChunkIndex: Int = _playbackState.value.currentChunkIndex,
        playbackWordIndex: Int = _voiceHighlightPosition.value.wordIndex,
        isCompleted: Boolean = false
    ) {
        if (!initialized) return
        val settings = _voiceStudioSettings.value
        val appId = currentAppId()
        val (uid, tenantId) = currentUserIdentity()
        studioProgressJob?.cancel()
        studioProgressJob = scope.launch {
            if (playbackWordIndex > 0) delay(250L)
            progressRepository.saveVoiceStudioProgress(
                appId = appId,
                userId = uid,
                tenantId = tenantId,
                subjectId = subjectId,
                topicId = topicId.orEmpty(),
                questionIndex = questionIndex,
                learningMode = settings.learningMode,
                languageCode = settings.languageCode,
                speechSpeed = settings.speechSpeed,
                speechPitch = settings.speechPitch,
                playbackChunkIndex = playbackChunkIndex,
                playbackWordIndex = playbackWordIndex,
                isCompleted = isCompleted
            )
        }
    }

    private fun persistCurrentStudioQuestion() {
        val question = _voiceMcqState.value.currentQuestion ?: return
        if (!isVoiceStudioSession()) return
        persistStudioProgress(
            subjectId = question.subjectId,
            topicId = question.topicId,
            questionIndex = _voiceMcqState.value.currentIndex
        )
    }

    fun resumeVoiceStudioProgressIfAvailable() {
        if (!initialized || _playbackState.value.status != VoicePlaybackStatus.IDLE) return
        scope.launch {
            val appId = currentAppId()
            val (uid, _) = currentUserIdentity()
            val saved = progressRepository.getVoiceStudioProgress(appId, uid)
                ?: return@launch
            if (saved.isCompleted || saved.appId != appId) return@launch
            val settings = progressRepository.getVoiceStudioSettings(appId, uid)
            if (settings != null) {
                val safeLanguage = VoiceLanguageManager.sanitizeRequestedLanguage(appId, saved.languageCode)
                _voiceStudioSettings.value = settings.copy(
                    languageCode = safeLanguage,
                    learningMode = saved.learningMode,
                    speechSpeed = saved.speechSpeed,
                    speechPitch = saved.speechPitch
                )
                ttsManager.setSpeed(saved.speechSpeed)
                ttsManager.setPitch(saved.speechPitch)
                ttsManager.setVoice(safeLanguage, settings.voiceName, settings.voiceGender)
            }
            val mode = saved.learningMode
            if (mode == VoiceLearningMode.CONTINUOUS) {
                startVoiceStudioContinuous(
                    subjectId = saved.subjectId,
                    topicId = saved.topicId.takeIf { it.isNotBlank() },
                    startIndex = saved.questionIndex,
                    startChunkIndex = saved.playbackChunkIndex,
                    startWordIndex = saved.playbackWordIndex
                )
            } else {
                startVoiceStudioInteractive(
                    subjectId = saved.subjectId,
                    topicId = saved.topicId.takeIf { it.isNotBlank() },
                    startIndex = saved.questionIndex,
                    startChunkIndex = saved.playbackChunkIndex,
                    startWordIndex = saved.playbackWordIndex
                )
            }
        }
    }

    fun updateTutorContext(
        subjectId: String = "",
        subjectName: String = "",
        unitName: String = "",
        topicName: String = "",
        questionId: String = "",
        questionContext: String = ""
    ) {
        tutorSubjectId = subjectId
        tutorSubjectName = subjectName
        tutorUnitName = unitName
        tutorTopicName = topicName
        tutorQuestionId = questionId
        tutorQuestionContext = questionContext
        val labelParts = listOf(subjectName, unitName, topicName).filter { it.isNotBlank() }
        _tutorContextLabel.value = labelParts.joinToString(" • ").ifBlank { "General Exam Preparation" }
    }

    fun listenAndAskAiTutor() {
        // Interrupt current TTS response when student taps mic to ask follow-up
        stopPlayback()
        val lang = _playbackState.value.activeLanguageCode
        speechRecognizer.startListening(
            languageCode = lang,
            preferOffline = !isOnline(),
            onFinalTranscript = { transcript, _ ->
                sendAiTutorPrompt(transcript, speakReply = true)
            },
            onError = { code, message ->
                recordError(VoiceModuleType.AI_VOICE_TUTOR.id, code, message)
            }
        )
    }

    fun sendAiTutorPrompt(promptText: String, speakReply: Boolean = true) {
        val cleanPrompt = promptText.trim()
        if (cleanPrompt.isBlank()) return
        if (!adminConfig.value.aiTutorEnabled) {
            _tutorMessages.update {
                it + VoiceTutorMessage(
                    role = "assistant",
                    text = "AI Voice Tutor is currently disabled by your Academy Administrator.",
                    isError = true
                )
            }
            return
        }
        val appId = currentAppId()
        val lang = VoiceLanguageManager.sanitizeRequestedLanguage(appId, _playbackState.value.activeLanguageCode)

        val userMsg = VoiceTutorMessage(
            role = "user",
            text = cleanPrompt,
            languageCode = lang,
            contextLabel = _tutorContextLabel.value
        )
        _tutorMessages.update { it + userMsg }

        if (!isOnline()) {
            val offlineMsg = VoiceTutorMessage(
                role = "assistant",
                text = "You are offline. AI Voice Tutor requires an internet connection, while Audio Lessons work offline.",
                languageCode = lang,
                isError = true
            )
            _tutorMessages.update { it + offlineMsg }
            if (speakReply) {
                speakSingleEphemeral(VoiceModuleType.AI_VOICE_TUTOR, "AI Tutor Offline", "Reconnect for AI answers", offlineMsg.text, "en")
            }
            return
        }

        _isTutorLoading.value = true
        sessionAiQueries += 1
        scope.launch {
            val req = VoiceTutorRequest(
                appId = appId,
                prompt = cleanPrompt,
                languageCode = lang,
                subjectId = tutorSubjectId,
                subjectName = tutorSubjectName,
                unitName = tutorUnitName,
                topicName = tutorTopicName,
                questionId = tutorQuestionId,
                questionContext = tutorQuestionContext,
                conversationHistory = _tutorMessages.value
            )
            val result = tutorRepository.askVoiceTutor(req)
            _isTutorLoading.value = false
            result.onSuccess { resp ->
                val assistantMsg = VoiceTutorMessage(
                    role = "assistant",
                    text = resp.replyText,
                    languageCode = resp.languageCode,
                    contextLabel = _tutorContextLabel.value
                )
                _tutorMessages.update { it + assistantMsg }
                if (speakReply) {
                    speakSingleEphemeral(
                        module = VoiceModuleType.AI_VOICE_TUTOR,
                        title = "AI Voice Tutor",
                        subtitle = _tutorContextLabel.value,
                        text = resp.replyText,
                        languageCode = resp.languageCode,
                        cachedAudioUrl = resp.cachedAudioUrl
                    )
                }
                persistSessionAsync()
            }.onFailure { err ->
                val msg = err.message ?: "Unable to reach AI Voice Tutor right now."
                recordError(VoiceModuleType.AI_VOICE_TUTOR.id, "AI_TUTOR_NETWORK", msg)
                _tutorMessages.update {
                    it + VoiceTutorMessage(
                        role = "assistant",
                        text = msg,
                        languageCode = lang,
                        isError = true
                    )
                }
            }
        }
    }

    fun clearTutorConversation() {
        _tutorMessages.value = emptyList()
    }

    // =========================================================================
    // GLOBAL VOICE COMMAND EXECUTION
    // =========================================================================

    fun executeVoiceCommand(intent: VoiceCommandIntent) {
        when (intent.type) {
            VoiceCommandType.NEXT_QUESTION -> {
                if (isVoiceStudioInteractiveSession()) {
                    nextStudioInteractiveQuestion()
                } else if (_playbackState.value.activeModule == VoiceModuleType.VOICE_MCQ_PRACTICE) {
                    nextMcqQuestion()
                } else {
                    nextItem()
                }
            }
            VoiceCommandType.PREVIOUS_QUESTION -> {
                if (isVoiceStudioInteractiveSession()) {
                    previousStudioInteractiveQuestion()
                } else if (_playbackState.value.activeModule == VoiceModuleType.VOICE_MCQ_PRACTICE) {
                    previousMcqQuestion()
                } else {
                    previousItem()
                }
            }
            VoiceCommandType.REPEAT_QUESTION -> {
                if (isVoiceStudioInteractiveSession()) {
                    readCurrentStudioQuestionWithHighlight()
                } else if (_playbackState.value.activeModule == VoiceModuleType.VOICE_MCQ_PRACTICE) {
                    readCurrentMcqQuestionAloud()
                } else {
                    ttsManager.repeatCurrentChunk()
                }
            }
            VoiceCommandType.READ_OPTIONS -> readCurrentMcqOptionsOnly()
            VoiceCommandType.SELECT_OPTION_A -> selectMcqOptionManually("A")
            VoiceCommandType.SELECT_OPTION_B -> selectMcqOptionManually("B")
            VoiceCommandType.SELECT_OPTION_C -> selectMcqOptionManually("C")
            VoiceCommandType.SELECT_OPTION_D -> selectMcqOptionManually("D")
            VoiceCommandType.CONFIRM_ANSWER -> confirmPendingMcqAnswer()
            VoiceCommandType.CANCEL_SELECTION -> cancelPendingMcqSelection()
            VoiceCommandType.EXPLAIN_ANSWER, VoiceCommandType.REPEAT_EXPLANATION -> {
                val q = _voiceMcqState.value.currentQuestion
                if (q != null && !q.explanation.isNullOrBlank()) {
                    val lang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(q, currentAppId(), _playbackState.value.activeLanguageCode)
                    val exp = q.getLocalizedContent(lang)?.explanation?.takeIf { it.isNotBlank() } ?: q.explanation.orEmpty()
                    speakSingleEphemeral(
                        VoiceModuleType.VOICE_MCQ_PRACTICE,
                        "Explanation",
                        q.subtopic,
                        exp,
                        lang,
                        highlightEnabled = true
                    )
                }
            }
            VoiceCommandType.PAUSE_AUDIO -> pausePlayback()
            VoiceCommandType.RESUME_AUDIO -> resumePlayback()
            VoiceCommandType.STOP_AUDIO -> {
                if (isVoiceStudioSession()) stopVoiceStudio() else stopPlayback()
            }
            VoiceCommandType.SWITCH_LANGUAGE_PRIMARY -> setPlaybackLanguage("en")
            VoiceCommandType.SWITCH_LANGUAGE_SECONDARY -> {
                setPlaybackLanguage(VoiceLanguageManager.getSecondaryLanguageForApp(currentAppId()).code)
            }
            VoiceCommandType.INCREASE_SPEED -> {
                val speeds = VoiceConstants.SUPPORTED_SPEEDS
                val idx = speeds.indexOfFirst { it >= _playbackState.value.speechSpeed }
                val next = speeds.getOrElse((idx + 1).coerceAtMost(speeds.lastIndex)) { 1.25f }
                setSpeechSpeed(next)
            }
            VoiceCommandType.DECREASE_SPEED -> {
                val speeds = VoiceConstants.SUPPORTED_SPEEDS
                val idx = speeds.indexOfFirst { it >= _playbackState.value.speechSpeed }
                val prev = speeds.getOrElse((idx - 1).coerceAtLeast(0)) { 1.0f }
                setSpeechSpeed(prev)
            }
            VoiceCommandType.EXIT_VOICE_MODE -> stopPlayback()
            else -> Unit
        }
    }

    // =========================================================================
    // PRONUNCIATION PRACTICE & PERSONAL VOICE NOTES
    // =========================================================================

    fun loadPronunciationExercises(appId: String = currentAppId()) {
        val binding = TenantAuthManager.resolveBindingForAppId(appId)
        val baseTerms = listOf(
            PronunciationExercise("p1", "Constitutionalism", "kon-sti-tyoo-shuh-nuh-liz-um", "Governance limited by constitutional law and fundamental rights.", "Indian Polity"),
            PronunciationExercise("p2", "Fiscal Consolidation", "fis-kul kun-sol-i-dey-shun", "Policies aimed at reducing government fiscal deficits and debt accumulation.", "Indian Economy"),
            PronunciationExercise("p3", "Bicameral Legislature", "bye-kam-er-ul lej-is-ley-chur", "Parliament or state legislature divided into two separate houses.", "Indian Polity"),
            PronunciationExercise("p4", "Sustainable Development", "suh-stey-nuh-bul di-vel-up-munt", "Meeting present needs without compromising future generations.", "Geography & Env"),
            PronunciationExercise("p5", "Microfinancing", "my-kroh-fy-nan-sing", "Small-scale financial services provided to low-income individuals.", "${binding.appName} Economy"),
            PronunciationExercise("p6", "Administrative Tribunal", "ad-min-i-strey-tiv try-byoo-nul", "Quasi-judicial body resolving service and administrative disputes.", "Governance")
        )
        _pronunciationExercises.value = baseTerms
    }

    fun speakCurrentPronunciationTerm() {
        val ex = _pronunciationExercises.value.getOrNull(_pronunciationIndex.value) ?: return
        speakSingleEphemeral(
            module = VoiceModuleType.PRONUNCIATION_PRACTICE,
            title = ex.term,
            subtitle = ex.phoneticHint,
            text = "${ex.term}. ${ex.definition}",
            languageCode = "en"
        )
    }

    fun listenForPronunciationAttempt() {
        val ex = _pronunciationExercises.value.getOrNull(_pronunciationIndex.value) ?: return
        pausePlayback()
        speechRecognizer.startListening(
            languageCode = "en",
            preferOffline = !isOnline(),
            onFinalTranscript = { spoken, _ ->
                _lastPronunciationResult.value = VoiceCommandProcessor.evaluatePronunciation(ex.term, spoken)
            },
            onError = { code, message ->
                recordError(VoiceModuleType.PRONUNCIATION_PRACTICE.id, code, message)
            }
        )
    }

    fun nextPronunciationExercise() {
        val list = _pronunciationExercises.value
        if (list.isEmpty()) return
        _pronunciationIndex.value = (_pronunciationIndex.value + 1) % list.size
        _lastPronunciationResult.value = null
    }

    fun startRecordingPersonalNote(): Boolean {
        val appId = currentAppId()
        val (uid, _) = currentUserIdentity()
        val dir = progressRepository.getVoiceNotesDirectory(appId, uid)
        val outFile = File(dir, "note_${System.currentTimeMillis()}.m4a")
        return noteRecorder.startRecording(outFile).isSuccess
    }

    fun stopAndSavePersonalNote(
        title: String,
        subjectId: String = "",
        topicId: String = "",
        questionId: String = "",
        transcript: String = ""
    ) {
        val (file, durationMs) = noteRecorder.stopRecording()
        if (file == null) return
        val appId = currentAppId()
        val (uid, tenantId) = currentUserIdentity()
        val note = VoicePersonalNote(
            id = UUID.randomUUID().toString(),
            appId = appId,
            userId = uid,
            tenantId = tenantId,
            subjectId = subjectId,
            topicId = topicId,
            questionId = questionId,
            title = title.trim().ifBlank { "Study Voice Note" },
            transcript = transcript,
            localAudioFilePath = file.absolutePath,
            durationMs = durationMs,
            languageCode = _playbackState.value.activeLanguageCode
        )
        scope.launch {
            progressRepository.savePersonalVoiceNote(note)
        }
    }

    fun playPersonalNote(note: VoicePersonalNote) {
        pausePlayback()
        noteRecorder.playNote(note.id, note.localAudioFilePath)
    }

    fun stopPlayingPersonalNote() {
        noteRecorder.stopPlayback()
    }

    fun deletePersonalNote(note: VoicePersonalNote) {
        if (_playingNoteId.value == note.id) {
            noteRecorder.stopPlayback()
        }
        scope.launch {
            progressRepository.deletePersonalVoiceNote(note)
        }
    }

    // =========================================================================
    // CORE PLAYBACK QUEUE CONTROLS & SERVICE LIFECYCLE
    // =========================================================================

    private fun startQueuePlayback(
        module: VoiceModuleType,
        queue: List<VoicePlaylistItem>,
        startIndex: Int,
        startChunk: Int,
        contentId: String,
        startWordIndex: Int = 0
    ) {
        _playbackState.update {
            it.copy(
                activeModule = module,
                queue = queue,
                currentIndex = startIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0)),
                currentChunkIndex = startChunk,
                status = VoicePlaybackStatus.PREPARING,
                isBackgroundServiceActive = true,
                isOfflineMode = !isOnline(),
                errorMessage = null
            )
        }
        speakItemAt(startIndex, startChunk, contentId, startWordIndex)
        startProgressTicker(contentId)
    }

    fun speakSingleEphemeral(
        module: VoiceModuleType,
        title: String,
        subtitle: String,
        text: String,
        languageCode: String,
        cachedAudioUrl: String? = null,
        highlightEnabled: Boolean = false
    ) {
        val appId = currentAppId()
        val item = VoicePlaylistItem(
            id = "ephemeral_${UUID.randomUUID()}",
            contentType = module.id,
            appId = appId,
            title = title,
            subtitle = subtitle,
            englishText = text,
            secondaryLanguageCode = languageCode,
            secondaryLanguageText = if (languageCode != "en") text else "",
            secondaryLanguageApproved = languageCode != "en",
            cachedAudioUrl = cachedAudioUrl
        )
        _playbackState.update {
            it.copy(
                activeModule = module,
                queue = listOf(item),
                currentIndex = 0,
                currentChunkIndex = 0,
                activeTitle = title,
                activeSubtitle = subtitle,
                activeLanguageCode = languageCode,
                status = VoicePlaybackStatus.PREPARING,
                isBackgroundServiceActive = true,
                errorMessage = null
            )
        }
        ttsManager.speakText(
            text = text,
            languageCode = languageCode,
            startChunkIndex = 0,
            cachedAudioUrl = cachedAudioUrl,
            highlightEnabled = highlightEnabled && _voiceStudioSettings.value.wordHighlightEnabled,
            highlightType = _voiceStudioSettings.value.highlightType
        )
        updateNotificationService()
    }

    fun speakItemAt(
        index: Int,
        chunkIndex: Int = 0,
        contentIdOverride: String? = null,
        startWordIndex: Int = 0
    ) {
        val state = _playbackState.value
        val item = state.queue.getOrNull(index) ?: return
        val requestedLang = state.activeLanguageCode
        val normalizedLanguage = com.example.model.normalizeTranslationLanguageCode(requestedLang)
        val hasLocalizedText = item.localizedTexts[normalizedLanguage]?.isNotBlank() == true
        val canSpeakSecondary = hasLocalizedText || (
            normalizedLanguage != "en" &&
                normalizedLanguage == item.secondaryLanguageCode &&
                item.secondaryLanguageApproved &&
                item.secondaryLanguageText.isNotBlank()
            )
        val effectiveLang = if (canSpeakSecondary) normalizedLanguage else "en"
        val spokenText = item.resolveSpeakableText(effectiveLang)

        _playbackState.update {
            it.copy(
                currentIndex = index,
                currentChunkIndex = chunkIndex,
                activeTitle = item.title,
                activeSubtitle = item.subtitle,
                status = VoicePlaybackStatus.PLAYING,
                errorMessage = null
            )
        }
        if (item.contentType == "STUDIO_MCQ") {
            _voiceMcqState.update { it.copy(currentIndex = index) }
            val settings = _voiceStudioSettings.value
            ttsManager.setVoice(effectiveLang, settings.voiceName, settings.voiceGender)
            ttsManager.speakText(
                text = spokenText,
                languageCode = effectiveLang,
                startChunkIndex = chunkIndex,
                highlightEnabled = true,
                highlightType = settings.highlightType,
                onWordHighlight = { _, _, _ -> persistCurrentStudioQuestion() },
                startWordIndex = startWordIndex
            )
        } else {
            ttsManager.speakText(
                text = spokenText,
                languageCode = effectiveLang,
                startChunkIndex = chunkIndex,
                cachedAudioUrl = item.cachedAudioUrl
            )
        }
        updateNotificationService()
        persistCurrentProgress(contentIdOverride ?: item.id, isCompleted = false)
    }

    private fun handleCurrentItemCompleted() {
        val state = _playbackState.value
        val current = state.currentItem
        if (current != null) {
            persistCurrentProgress(current.id, isCompleted = state.currentIndex >= state.queue.lastIndex)
        }
        val nextIndex = state.currentIndex + 1
        if (state.autoAdvance && nextIndex < state.queue.size) {
            speakItemAt(nextIndex, chunkIndex = 0)
        } else {
            _playbackState.update {
                it.copy(status = VoicePlaybackStatus.COMPLETED)
            }
            if (current?.contentType == "STUDIO_MCQ") {
                persistStudioProgress(
                    subjectId = current.subjectId,
                    topicId = current.topicId,
                    questionIndex = state.currentIndex,
                    playbackChunkIndex = state.totalChunksInItem,
                    playbackWordIndex = _voiceHighlightPosition.value.totalWords,
                    isCompleted = true
                )
            }
            updateNotificationService()
        }
    }

    fun pausePlayback() {
        if (audioPreviewInProgress) {
            ttsManager.stopVoicePreview()
            audioPreviewInProgress = false
            resumeAfterAudioPreview = false
        }
        ttsManager.pause()
        _playbackState.update {
            if (it.status == VoicePlaybackStatus.PLAYING || it.status == VoicePlaybackStatus.PREPARING) {
                it.copy(status = VoicePlaybackStatus.PAUSED)
            } else it
        }
        updateNotificationService()
        _playbackState.value.currentItem?.let { persistCurrentProgress(it.id, isCompleted = false) }
    }

    fun resumePlayback() {
        if (audioPreviewInProgress) {
            ttsManager.stopVoicePreview()
            audioPreviewInProgress = false
            resumeAfterAudioPreview = false
        }
        val state = _playbackState.value
        if (state.status == VoicePlaybackStatus.PAUSED) {
            if (isVoiceStudioInteractiveSession() &&
                state.activeSubtitle == "Waiting for your answer"
            ) {
                readCurrentStudioQuestionWithHighlight(startChunkIndex = 0, startWordIndex = 0)
                return
            }
            _playbackState.update { it.copy(status = VoicePlaybackStatus.PLAYING) }
            ttsManager.resume()
            updateNotificationService()
        } else if (state.queue.isNotEmpty()) {
            speakItemAt(state.currentIndex, state.currentChunkIndex)
        } else {
            resumeLastSavedPlayback()
        }
    }

    fun seekToProgressFraction(fraction: Float) {
        val state = _playbackState.value
        if (state.queue.isEmpty()) return
        val clamped = fraction.coerceIn(0f, 1f)
        val targetItem = (clamped * state.queue.size).toInt().coerceIn(0, state.queue.lastIndex)
        if (isVoiceStudioInteractiveSession()) {
            _voiceMcqState.update {
                it.copy(
                    currentIndex = targetItem,
                    pendingSpokenOption = null,
                    pendingRecognizedTranscript = "",
                    ambiguityPrompt = null,
                    showExplanation = false
                )
            }
            readCurrentStudioQuestionWithHighlight()
            return
        }
        val itemStep = 1f / state.queue.size.toFloat()
        val remainderInItem = if (itemStep > 0f) ((clamped - (targetItem * itemStep)) / itemStep).coerceIn(0f, 1f) else 0f
        val item = state.queue[targetItem]
        val speakText = item.resolveSpeakableText(state.activeLanguageCode)
        val chunks = TextToSpeechManager.splitIntoChunks(speakText)
        val targetChunk = if (chunks.size > 1) {
            (remainderInItem * chunks.size).toInt().coerceIn(0, chunks.lastIndex)
        } else 0

        speakItemAt(targetItem, targetChunk)
    }

    fun resumeLastSavedPlayback(): Boolean {
        if (!initialized) return false
        val state = _playbackState.value
        if (state.status == VoicePlaybackStatus.PAUSED) {
            resumePlayback()
            return true
        }
        val appId = currentAppId()
        val (uid, _) = currentUserIdentity()
        val latest = kotlinx.coroutines.runBlocking { progressRepository.getLatestResumeProgress(appId, uid) }
            ?: return false
        if (latest.isCompleted) return false

        val safeLang = VoiceLanguageManager.sanitizeRequestedLanguage(appId, latest.languageCode)
        _playbackState.update {
            it.copy(
                activeLanguageCode = safeLang,
                speechSpeed = latest.speechSpeed
            )
        }
        ttsManager.setLanguage(safeLang)
        ttsManager.setSpeed(latest.speechSpeed)
        ttsManager.setVoiceGender(safeLang, _adminConfig.value.preferredVoiceGender)

        return when (latest.contentType) {
            "LESSON", "STUDY_NOTE", "PDF_TEXT" -> {
                val subject = SampleData.subjectsState.firstOrNull { it.id == latest.subjectId }
                    ?: SampleData.getSubjectsForApp(appId).firstOrNull()
                if (subject != null) {
                    val unit = subject.units.firstOrNull { it.id == latest.unitId }
                    val topic = unit?.topics?.firstOrNull { it.id == latest.topicId }
                    val queue = buildLessonQueueForSubject(subject, unit, topic)
                    if (queue.isNotEmpty()) {
                        val safeItem = latest.lastItemIndex.coerceIn(0, queue.lastIndex)
                        val safeChunk = latest.lastChunkIndex.coerceAtLeast(0)
                        startQueuePlayback(
                            module = VoiceModuleType.AUDIO_LESSONS,
                            queue = queue,
                            startIndex = safeItem,
                            startChunk = safeChunk,
                            contentId = latest.contentId.ifBlank { topic?.id ?: unit?.id ?: subject.id }
                        )
                        true
                    } else false
                } else false
            }
            "CURRENT_AFFAIRS" -> {
                val eligible = SampleData.currentAffairsState.filter {
                    it.status.equals("PUBLISHED", ignoreCase = true) &&
                        (it.appId == appId || appId in it.mappedAppIds || it.isSharedMultiApp)
                }
                if (eligible.isNotEmpty()) {
                    startCurrentAffairsPlayback(eligible, startIndex = latest.lastItemIndex)
                } else false
            }
            "MCQ", "VOICE_MCQ_PRACTICE" -> {
                val accessible = SampleData.questionsState.filter {
                    (it.appId == appId || it.appId == "ALL") &&
                        (latest.subjectId.isBlank() || it.subjectId == latest.subjectId) &&
                        SampleData.hasAccessToSubject(it.subjectId, appId)
                }
                if (accessible.isNotEmpty()) {
                    loadVoiceMcqPractice(accessible, startIndex = latest.lastItemIndex)
                    readCurrentMcqQuestionAloud()
                    true
                } else false
            }
            "REVISION", "SMART_AUDIO_REVISION" -> {
                startSmartRevisionPlayback(startIndex = latest.lastItemIndex)
            }
            else -> {
                if (state.queue.isNotEmpty()) {
                    speakItemAt(latest.lastItemIndex.coerceIn(0, state.queue.lastIndex), latest.lastChunkIndex)
                    true
                } else false
            }
        }
    }

    fun nextItem() {
        if (isVoiceStudioInteractiveSession()) {
            nextStudioInteractiveQuestion()
            return
        }
        val state = _playbackState.value
        if (state.currentIndex + 1 < state.queue.size) {
            speakItemAt(state.currentIndex + 1, 0)
        }
    }

    fun previousItem() {
        if (isVoiceStudioInteractiveSession()) {
            previousStudioInteractiveQuestion()
            return
        }
        val state = _playbackState.value
        val prevIdx = (state.currentIndex - 1).coerceAtLeast(0)
        speakItemAt(prevIdx, 0)
    }

    fun repeatCurrentItem() {
        if (isVoiceStudioInteractiveSession()) {
            readCurrentStudioQuestionWithHighlight()
            return
        }
        val state = _playbackState.value
        if (state.queue.isNotEmpty()) {
            speakItemAt(state.currentIndex, 0)
        }
    }

    fun stopPlayback() {
        if (audioPreviewInProgress) {
            ttsManager.stopVoicePreview()
            audioPreviewInProgress = false
            resumeAfterAudioPreview = false
        }
        voiceStudioSessionActive = false
        progressTickJob?.cancel()
        if (initialized) {
            ttsManager.stop()
            speechRecognizer.resetToIdle()
            noteRecorder.stopPlayback()
            VoiceMediaPlaybackService.stopPlaybackService(appContext)
        }
        _playbackState.update {
            it.copy(
                status = VoicePlaybackStatus.IDLE,
                isBackgroundServiceActive = false,
                activeSpokenPreview = ""
            )
        }
    }

    /**
     * Stops all background media playback, recognition, and clears transient session state on logout.
     */
    fun onUserLoggedOut() {
        stopPlayback()
        _tutorMessages.value = emptyList()
        _voiceMcqState.value = VoiceMcqUiState()
        _revisionItems.value = emptyList()
        _personalNotes.value = emptyList()
        _resumeSummary.value = null
        activeSessionId = UUID.randomUUID().toString()
        sessionStartMs = System.currentTimeMillis()
        sessionCorrectVoiceAnswers = 0
        sessionAiQueries = 0
    }

    fun triggerGlobalVoiceCommandListening() {
        pausePlayback()
        val lang = _playbackState.value.activeLanguageCode
        speechRecognizer.startListening(
            languageCode = lang,
            preferOffline = !isOnline(),
            onFinalTranscript = { transcript, _ ->
                val intent = VoiceCommandProcessor.parseCommand(transcript)
                executeVoiceCommand(intent)
            },
            onError = { code, message ->
                recordError("global_voice_command", code, message)
            }
        )
    }

    private fun updateNotificationService() {
        if (!initialized) return
        val state = _playbackState.value
        if (state.status == VoicePlaybackStatus.IDLE ||
            state.status == VoicePlaybackStatus.COMPLETED ||
            state.queue.isEmpty()
        ) {
            VoiceMediaPlaybackService.stopPlaybackService(appContext)
            return
        }
        val item = state.currentItem
        val titleText = state.activeTitle.ifBlank { item?.title ?: state.activeModule.title }
        val subtitleText = state.activeSubtitle.ifBlank {
            item?.subtitle ?: "Speed ${VoiceConstants.formatSpeedLabel(state.speechSpeed)}"
        }
        val subTextInfo = if (state.queue.size > 1) {
            "Q ${state.currentIndex + 1} of ${state.queue.size} • ${state.activeModule.title}"
        } else {
            state.activeModule.title
        }

        VoiceMediaPlaybackService.startOrUpdate(
            context = appContext,
            title = titleText,
            subtitle = subtitleText,
            isPlaying = state.status == VoicePlaybackStatus.PLAYING,
            speed = state.speechSpeed,
            itemIndex = state.currentIndex,
            totalItems = state.queue.size,
            chunkIndex = state.currentChunkIndex,
            totalChunks = state.totalChunksInItem,
            progressFraction = state.progressFraction,
            subText = subTextInfo
        )
    }

    private fun startProgressTicker(contentId: String) {
        progressTickJob?.cancel()
        progressTickJob = scope.launch {
            while (true) {
                delay(15_000L)
                val st = _playbackState.value
                if (st.status == VoicePlaybackStatus.PLAYING) {
                    persistCurrentProgress(contentId, isCompleted = false, secondsDelta = 15)
                }
            }
        }
    }

    private fun persistCurrentProgress(contentId: String, isCompleted: Boolean, secondsDelta: Int = 0) {
        if (!initialized) return
        val st = _playbackState.value
        val item = st.currentItem ?: return
        val appId = currentAppId()
        val (uid, tenantId) = currentUserIdentity()
        scope.launch {
            progressRepository.savePlaybackProgress(
                appId = appId,
                userId = uid,
                tenantId = tenantId,
                contentType = item.contentType,
                contentId = contentId,
                subjectId = item.subjectId,
                unitId = item.unitId,
                topicId = item.topicId,
                title = item.title,
                itemIndex = st.currentIndex,
                chunkIndex = ttsManager.currentChunkIndex(),
                totalItems = st.queue.size,
                speechSpeed = st.speechSpeed,
                languageCode = st.activeLanguageCode,
                listeningSecondsDelta = secondsDelta,
                isCompleted = isCompleted
            )
        }
    }

    private fun persistSessionAsync() {
        if (!initialized) return
        val appId = currentAppId()
        val (uid, tenantId) = currentUserIdentity()
        val elapsedSec = ((System.currentTimeMillis() - sessionStartMs) / 1000L).toInt().coerceAtLeast(1)
        val st = _playbackState.value
        scope.launch {
            progressRepository.recordSessionStats(
                sessionId = activeSessionId,
                appId = appId,
                userId = uid,
                tenantId = tenantId,
                moduleId = st.activeModule.id,
                languageCode = st.activeLanguageCode,
                itemsCompleted = st.currentIndex + 1,
                correctVoiceAnswers = sessionCorrectVoiceAnswers,
                aiQueriesAsked = sessionAiQueries,
                durationSeconds = elapsedSec
            )
        }
    }

    private fun recordError(module: String, errorType: String, errorMessage: String) {
        if (!initialized) return
        val appId = currentAppId()
        val (uid, _) = currentUserIdentity()
        scope.launch {
            progressRepository.logVoiceError(
                VoiceErrorLogEntry(
                    appId = appId,
                    userId = uid,
                    module = module,
                    errorType = errorType,
                    errorMessage = errorMessage,
                    languageCode = _playbackState.value.activeLanguageCode,
                    isOffline = !isOnline()
                )
            )
        }
    }

    suspend fun saveAdminVoiceConfig(config: VoiceAppAdminConfig): Result<VoiceAppAdminConfig> {
        val res = adminConfigRepository.saveAdminConfig(config)
        res.onSuccess { saved ->
            if (saved.appId == currentAppId()) {
                _adminConfig.value = saved
            }
        }
        return res
    }

    fun getAdminVoiceConfigForApp(appId: String): VoiceAppAdminConfig {
        return if (initialized) adminConfigRepository.getConfigForApp(appId)
        else VoiceAppAdminConfig(appId = appId)
    }

    suspend fun getLocalUsageMetrics(appId: String): VoiceUsageMetrics {
        if (!initialized) return VoiceUsageMetrics(appId = appId)
        val (uid, _) = currentUserIdentity()
        return progressRepository.getLocalUsageMetrics(appId, uid)
    }

    private fun questionToPlaylistItem(
        question: Question,
        index: Int,
        appId: String,
        secondaryLang: String,
        subjectName: String,
        isFreeSubject: Boolean,
        isOfflineReady: Boolean
    ): VoicePlaylistItem {
        val enSpeech = buildQuestionSpeechText(question, "en", includeAnswer = true)
        val secLoc = question.getLocalizedContent(secondaryLang)
        val secApproved = secLoc != null &&
            secLoc.question.isNotBlank() &&
            secLoc.resolvedStatus() == TranslationWorkflowStatus.APPROVED
        val secSpeech = if (secApproved) {
            buildQuestionSpeechText(question, secondaryLang, includeAnswer = true)
        } else ""

        return VoicePlaylistItem(
            id = "mcq_${question.id}",
            contentType = "MCQ",
            appId = appId,
            subjectId = question.subjectId,
            unitId = question.unitId,
            topicId = question.topicId,
            title = "Question ${index + 1} • ${question.subtopic.ifBlank { subjectName }}",
            subtitle = "$subjectName • ${question.difficulty}",
            englishText = enSpeech,
            secondaryLanguageCode = secondaryLang,
            secondaryLanguageText = secSpeech,
            secondaryLanguageApproved = secApproved,
            explanationEnglish = question.explanation.orEmpty(),
            explanationSecondary = secLoc?.explanation.orEmpty(),
            isFreeTierEligible = isFreeSubject,
            isOfflineAvailable = isOfflineReady,
            sourceQuestionId = question.id
        )
    }

    fun buildQuestionSpeechText(
        question: Question,
        languageCode: String,
        includeAnswer: Boolean
    ): String {
        val loc = if (languageCode != "en") question.getLocalizedContent(languageCode) else null
        val qText = loc?.question?.takeIf { it.isNotBlank() } ?: question.questionText
        val opts = loc?.options?.takeIf { it.isNotEmpty() } ?: question.options
        val exp = loc?.explanation?.takeIf { it.isNotBlank() } ?: question.explanation.orEmpty()

        return buildString {
            append(qText.trim())
            if (!qText.trim().endsWith("?") && !qText.trim().endsWith(".")) append(".")
            listOf("A", "B", "C", "D").forEach { key ->
                val valText = opts[key]?.trim()
                if (!valText.isNullOrBlank()) {
                    append(" ${optionLeadIn(languageCode, key)} $valText.")
                }
            }
            if (includeAnswer) {
                val ansText = opts[question.correctOption]?.trim().orEmpty()
                val answerLeadIn = correctAnswerLeadIn(languageCode)
                append(" $answerLeadIn")
                if (ansText.isNotBlank()) append(" $ansText.")
                else append(" ${question.correctOption}.")
                if (exp.isNotBlank()) {
                    append(" $exp")
                }
            }
        }
    }

    private fun optionLeadIn(languageCode: String, option: String): String = when (languageCode) {
        "hi" -> "विकल्प $option."
        "te" -> "ఎంపిక $option."
        "ta" -> "விருப்பம் $option."
        "kn" -> "ಆಯ್ಕೆ $option."
        "ml" -> "ഓപ്ഷൻ $option."
        "mr" -> "पर्याय $option."
        "bn" -> "বিকল্প $option."
        "or" -> "ବିକଳ୍ପ $option."
        "gu" -> "વિકલ્પ $option."
        "pa" -> "ਵਿਕਲਪ $option."
        "as" -> "বিকল্প $option."
        else -> "Option $option."
    }

    private fun correctAnswerLeadIn(languageCode: String): String = when (languageCode) {
        "hi" -> "सही उत्तर है"
        "te" -> "సరైన సమాధానం"
        "ta" -> "சரியான பதில்"
        "kn" -> "ಸರಿಯಾದ ಉತ್ತರ"
        "ml" -> "ശരിയായ ഉത്തരം"
        "mr" -> "योग्य उत्तर"
        "bn" -> "সঠিক উত্তর"
        "or" -> "ସଠିକ ଉତ୍ତର"
        "gu" -> "સાચો જવાબ"
        "pa" -> "ਸਹੀ ਜਵਾਬ"
        "as" -> "শুদ্ধ উত্তৰ"
        else -> "The correct answer is"
    }
}
