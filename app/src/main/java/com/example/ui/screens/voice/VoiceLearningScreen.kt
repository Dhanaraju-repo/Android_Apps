package com.example.ui.screens.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SampleData
import com.example.ui.components.AnimatedVoiceMicOrb
import com.example.ui.components.LightStatusBarIcons
import com.example.ui.components.MicrophonePermissionBanner
import com.example.ui.components.TwoLanguageVoicePillSwitcher
import com.example.ui.components.UnifiedLuxuryScreenTopBar
import com.example.ui.components.VoiceOfflineOnlineBadge
import com.example.ui.components.VoicePastelColors
import com.example.ui.components.VoicePlayerTransportCard
import com.example.voice.VoiceLanguageManager
import com.example.voice.VoiceLearningManager
import com.example.voice.model.VoiceModuleType
import com.example.voice.model.VoicePlaybackStatus
import com.example.voice.model.VoiceRecognitionStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceLearningScreen(
    initialModule: VoiceModuleType = VoiceModuleType.AUDIO_LESSONS,
    initialSubjectId: String? = null,
    initialTopicId: String? = null,
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToSubscription: () -> Unit
) {
    LightStatusBarIcons()
    BackHandler { onBack() }

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        VoiceLearningManager.ensureInitialized(context)
    }

    val playbackState by VoiceLearningManager.playbackState.collectAsStateWithLifecycle()
    val highlightPosition by VoiceLearningManager.voiceHighlightPosition.collectAsStateWithLifecycle()
    val highlightSettings by VoiceLearningManager.voiceStudioSettings.collectAsStateWithLifecycle()
    val recognitionState by VoiceLearningManager.recognitionState.collectAsStateWithLifecycle()
    val capabilities by VoiceLearningManager.languageCapabilities.collectAsStateWithLifecycle()
    val adminConfig by VoiceLearningManager.adminConfig.collectAsStateWithLifecycle()
    val mcqState by VoiceLearningManager.voiceMcqState.collectAsStateWithLifecycle()
    val tutorMessages by VoiceLearningManager.tutorMessages.collectAsStateWithLifecycle()
    val isTutorLoading by VoiceLearningManager.isTutorLoading.collectAsStateWithLifecycle()
    val tutorContextLabel by VoiceLearningManager.tutorContextLabel.collectAsStateWithLifecycle()
    val resumeSummary by VoiceLearningManager.resumeSummary.collectAsStateWithLifecycle()

    val activeAppId by SampleData.currentActiveAppId
    val appSubjects = remember(activeAppId, SampleData.subjectsState.size) {
        SampleData.getSubjectsForApp(activeAppId)
    }
    val permittedLanguages = remember(activeAppId) {
        VoiceLanguageManager.getPermittedLanguagesForApp(activeAppId)
    }

    val allowedVoiceModules = remember {
        setOf(
            VoiceModuleType.AUDIO_LESSONS,
            VoiceModuleType.VOICE_MCQ_PRACTICE,
            VoiceModuleType.AI_VOICE_TUTOR
        )
    }
    var selectedModuleName by rememberSaveable {
        val initial = runCatching { VoiceModuleType.valueOf(initialModule.name) }.getOrNull()
        mutableStateOf(
            if (initial in allowedVoiceModules) initial!!.name else VoiceModuleType.AUDIO_LESSONS.name
        )
    }
    val selectedModule = runCatching { VoiceModuleType.valueOf(selectedModuleName) }
        .getOrNull()
        ?.takeIf { it in allowedVoiceModules }
        ?: VoiceModuleType.AUDIO_LESSONS
    var showFullListeningSheet by remember { mutableStateOf(false) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
    }

    // Seed Voice MCQ practice if empty so users can immediately practice
    LaunchedEffect(activeAppId, initialSubjectId, initialTopicId) {
        if (VoiceLearningManager.voiceMcqState.value.questions.isEmpty()) {
            val filtered = SampleData.questionsState.filter { q ->
                (q.appId == activeAppId || q.appId == "ALL") &&
                    (initialSubjectId.isNullOrBlank() || q.subjectId == initialSubjectId) &&
                    (initialTopicId.isNullOrBlank() || q.topicId == initialTopicId) &&
                    SampleData.hasAccessToSubject(q.subjectId, activeAppId)
            }
            if (filtered.isNotEmpty()) {
                VoiceLearningManager.loadVoiceMcqPractice(filtered.take(25))
            }
        }
    }

    if (showFullListeningSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFullListeningSheet = false },
            containerColor = Color(0xFFF5F3FF)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Listening Mode",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = VoicePastelColors.InkPrimary
                )
                VoicePlayerTransportCard(
                    playbackState = playbackState,
                    recognitionStatus = recognitionState.status,
                    recognitionLevel = recognitionState.normalizedLevel,
                    onPlayPause = {
                        if (playbackState.status == VoicePlaybackStatus.PLAYING) VoiceLearningManager.pausePlayback()
                        else VoiceLearningManager.resumePlayback()
                    },
                    onPrevious = { VoiceLearningManager.previousItem() },
                    onNext = { VoiceLearningManager.nextItem() },
                    onRepeat = { VoiceLearningManager.repeatCurrentItem() },
                    onStop = {
                        VoiceLearningManager.stopPlayback()
                        showFullListeningSheet = false
                    },
                    onSpeedSelected = { VoiceLearningManager.setSpeechSpeed(it) }
                )
                AnimatedVoiceMicOrb(
                    isListening = recognitionState.status == VoiceRecognitionStatus.LISTENING,
                    normalizedLevel = recognitionState.normalizedLevel,
                    onClick = {
                        if (hasMicPermission) VoiceLearningManager.triggerGlobalVoiceCommandListening()
                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    label = "Speak Voice Command (Next / Pause / Explain)"
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoicePastelColors.ScreenGradient)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                UnifiedLuxuryScreenTopBar(
                    title = stringResource(R.string.voice_learning_title),
                    subtitle = stringResource(R.string.voice_learning_subtitle),
                    emblemIcon = Icons.Default.Headphones,
                    emblemBgColor = Color(0xFFEDE9FE),
                    emblemBorderColor = Color(0xFFC4B5FD),
                    emblemTintColor = Color(0xFF6D28D9),
                    titleColor = Color(0xFF2B1E28),
                    subtitleColor = Color(0xFF6B5363),
                    topBarBgColor = Color(0xFFFFF6EC),
                    topBarBorderColor = Color(0xFFEBD7C2),
                    onBack = onBack,
                    onNavigateToHome = onNavigateToHome,
                    modifier = Modifier.testTag("voice_learning_top_bar"),
                    trailingContent = {
                        if (playbackState.queue.isNotEmpty() && playbackState.status != VoicePlaybackStatus.IDLE) {
                            IconButton(
                                onClick = { showFullListeningSheet = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("voice_open_listening_sheet")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fullscreen,
                                    contentDescription = "Full-screen Listening Mode",
                                    tint = VoicePastelColors.LavenderAccent
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                val maxContainerWidth = if (maxWidth > 840.dp) 820.dp else maxWidth
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = maxContainerWidth)
                        .fillMaxSize()
                        .testTag("voice_learning_lazy_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!adminConfig.voiceEnabled) {
                        item(key = "voice_disabled_notice") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0xFFFFFBEB),
                                border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Voice Learning is currently paused for this exam app by the Administrator.",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF92400E),
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }

                    // Status Row: Offline/Online Badge + Two-Language Switcher + Global Mic Command
                    item(key = "status_language_row") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VoiceOfflineOnlineBadge(
                                    isOffline = !VoiceLearningManager.isOnline(),
                                    isOfflineContentReady = appSubjects.isNotEmpty()
                                )
                                OutlinedButton(
                                    onClick = {
                                        if (hasMicPermission) {
                                            VoiceLearningManager.triggerGlobalVoiceCommandListening()
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    modifier = Modifier.height(48.dp).testTag("voice_global_command_button")
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp), tint = VoicePastelColors.LavenderAccent)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Voice Command", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            TwoLanguageVoicePillSwitcher(
                                permittedLanguages = permittedLanguages,
                                selectedLanguageCode = playbackState.activeLanguageCode,
                                onSelectLanguage = { VoiceLearningManager.setPlaybackLanguage(it) }
                            )
                        }
                    }

                    // Device Language Voice Pack Warning if secondary language TTS isn't installed locally
                    val missingCap = capabilities.firstOrNull { !it.isTtsAvailable && it.guidanceMessage != null }
                    if (missingCap != null) {
                        item(key = "tts_pack_guidance") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFFF0F9FF),
                                border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${missingCap.displayName} Speech Pack Missing",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = VoicePastelColors.SkyAccent
                                        )
                                        Text(
                                            text = missingCap.guidanceMessage.orEmpty(),
                                            fontSize = 11.5.sp,
                                            color = VoicePastelColors.InkSecondary
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            runCatching { context.startActivity(VoiceLanguageManager.createInstallTtsDataIntent()) }
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = "Install Voice Pack", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (!hasMicPermission) {
                        item(key = "mic_permission_banner") {
                            MicrophonePermissionBanner(
                                onRequestPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                            )
                        }
                    }

                    // Active Media Transport Card
                    item(key = "voice_transport_card") {
                        VoicePlayerTransportCard(
                            playbackState = playbackState,
                            recognitionStatus = recognitionState.status,
                            recognitionLevel = recognitionState.normalizedLevel,
                            onPlayPause = {
                                if (playbackState.status == VoicePlaybackStatus.PLAYING) {
                                    VoiceLearningManager.pausePlayback()
                                } else {
                                    VoiceLearningManager.resumePlayback()
                                }
                            },
                            onPrevious = { VoiceLearningManager.previousItem() },
                            onNext = { VoiceLearningManager.nextItem() },
                            onRepeat = { VoiceLearningManager.repeatCurrentItem() },
                            onStop = { VoiceLearningManager.stopPlayback() },
                            onSpeedSelected = { VoiceLearningManager.setSpeechSpeed(it) }
                        )
                    }

                    if (!resumeSummary.isNullOrBlank() && playbackState.status == VoicePlaybackStatus.IDLE) {
                        item(key = "resume_chip") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.95f),
                                border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_resume_chip")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Previous Learning Session",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = VoicePastelColors.LavenderAccent
                                        )
                                        Text(
                                            text = resumeSummary!!,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = VoicePastelColors.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = { VoiceLearningManager.resumeLastSavedPlayback() },
                                        colors = ButtonDefaults.buttonColors(containerColor = VoicePastelColors.LavenderAccent),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("voice_resume_playback_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Resume", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    playbackState.errorMessage?.let { errMsg ->
                        item(key = "playback_error") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFEF2F2),
                                border = BorderStroke(1.dp, Color(0xFFFECACA)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errMsg,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFFB91C1C),
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    // Module Tabs Strip
                    item(key = "module_selector_strip") {
                        val tabs = listOf(
                            Triple(VoiceModuleType.AUDIO_LESSONS, "Lessons", Icons.Default.Headphones),
                            Triple(VoiceModuleType.VOICE_MCQ_PRACTICE, "Voice MCQ", Icons.Default.Quiz),
                            Triple(VoiceModuleType.AI_VOICE_TUTOR, "AI Tutor", Icons.Default.AutoAwesome)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("voice_module_tabs_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tabs.forEach { (mod, label, icon) ->
                                val active = selectedModule == mod
                                Surface(
                                    onClick = { selectedModuleName = mod.name },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (active) VoicePastelColors.LavenderAccent else Color.White.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, if (active) VoicePastelColors.LavenderAccent else VoicePastelColors.PastelBorder),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("voice_tab_${mod.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = if (active) Color.White else VoicePastelColors.LavenderAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = label,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) Color.White else VoicePastelColors.InkPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Active Sub-Module Content
                    item(key = "active_module_body") {
                        when (selectedModule) {
                            VoiceModuleType.AUDIO_LESSONS -> AudioLessonsPane(
                                appId = activeAppId,
                                subjects = appSubjects,
                                hasAccess = { subjId -> SampleData.hasAccessToSubject(subjId, activeAppId) },
                                onStartSubjectAudio = { subj -> VoiceLearningManager.startAudioLesson(subj) },
                                onShowUpgrade = onNavigateToSubscription
                            )
                            VoiceModuleType.VOICE_MCQ_PRACTICE -> VoiceMcqPracticePane(
                                state = mcqState,
                                recognitionState = recognitionState,
                                languageCode = playbackState.activeLanguageCode,
                                spokenText = playbackState.currentItem
                                    ?.resolveSpeakableText(playbackState.activeLanguageCode)
                                    .orEmpty(),
                                highlightPosition = highlightPosition,
                                highlightSettings = highlightSettings,
                                hasMicPermission = hasMicPermission,
                                onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                onReadQuestion = { VoiceLearningManager.readCurrentMcqQuestionAloud() },
                                onReadOptions = { VoiceLearningManager.readCurrentMcqOptionsOnly() },
                                onSpeakAnswer = { VoiceLearningManager.listenForMcqVoiceAnswer() },
                                onSelectManualOption = { VoiceLearningManager.selectMcqOptionManually(it) },
                                onConfirmAnswer = { VoiceLearningManager.confirmPendingMcqAnswer() },
                                onCancelPending = { VoiceLearningManager.cancelPendingMcqSelection() },
                                onNext = { VoiceLearningManager.nextMcqQuestion() },
                                onPrevious = { VoiceLearningManager.previousMcqQuestion() },
                                onAskTutorAboutQuestion = {
                                    mcqState.currentQuestion?.let { q ->
                                        VoiceLearningManager.updateTutorContext(
                                            subjectId = q.subjectId,
                                            subjectName = q.subjectId,
                                            topicName = q.subtopic.ifBlank { q.topicId },
                                            questionId = q.id,
                                            questionContext = VoiceLearningManager.buildQuestionSpeechText(q, playbackState.activeLanguageCode, false)
                                        )
                                    }
                                    selectedModuleName = VoiceModuleType.AI_VOICE_TUTOR.name
                                }
                            )
                            VoiceModuleType.AI_VOICE_TUTOR -> AiVoiceTutorPane(
                                contextLabel = tutorContextLabel,
                                messages = tutorMessages,
                                isLoading = isTutorLoading,
                                recognitionState = recognitionState,
                                hasMicPermission = hasMicPermission,
                                isOnline = VoiceLearningManager.isOnline(),
                                onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                onTapSpeakTutor = { VoiceLearningManager.listenAndAskAiTutor() },
                                onSendTextPrompt = { VoiceLearningManager.sendAiTutorPrompt(it, speakReply = true) },
                                onClearChat = { VoiceLearningManager.clearTutorConversation() }
                            )
                            else -> AudioLessonsPane(
                                appId = activeAppId,
                                subjects = appSubjects,
                                hasAccess = { subjId -> SampleData.hasAccessToSubject(subjId, activeAppId) },
                                onStartSubjectAudio = { subj -> VoiceLearningManager.startAudioLesson(subj) },
                                onShowUpgrade = onNavigateToSubscription
                            )
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}
