package com.example.ui.screens.voice

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SampleData
import com.example.model.SupportedLanguage
import com.example.ui.components.AnimatedVoiceMicOrb
import com.example.ui.components.CorrectAnswerCelebration
import com.example.ui.components.LightStatusBarIcons
import com.example.ui.components.MicrophonePermissionBanner
import com.example.ui.components.VoicePastelColors
import com.example.voice.VoiceLearningManager
import com.example.voice.VoiceLanguageManager
import com.example.voice.model.VoiceHighlightPosition
import com.example.voice.model.VoiceHighlightTarget
import com.example.voice.model.VoiceHighlightType
import com.example.voice.model.VoiceHighlightAnimation
import com.example.voice.model.VoiceConstants
import com.example.voice.model.VoiceLearningMode
import com.example.voice.model.VoicePlaybackStatus
import com.example.voice.model.VoiceStudioSettings
import com.example.voice.model.VoiceAudioDevice
import com.example.voice.model.VoiceAudioOutputType
import com.example.voice.model.VoiceAudioProfile
import com.example.voice.model.VoiceAudioEnhancements
import com.example.voice.model.VoiceEqualizerBands
import com.example.voice.model.VoiceEqualizerPreset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceStudioScreen(
    initialSubjectId: String? = null,
    initialTopicId: String? = null,
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
) {
    LightStatusBarIcons()
    BackHandler { onBack() }

    val context = LocalContext.current

    val playbackState by VoiceLearningManager.playbackState.collectAsStateWithLifecycle()
    val highlightPosition by VoiceLearningManager.voiceHighlightPosition.collectAsStateWithLifecycle()
    val studioSettings by VoiceLearningManager.voiceStudioSettings.collectAsStateWithLifecycle()
    val mcqState by VoiceLearningManager.voiceMcqState.collectAsStateWithLifecycle()
    val audioProfile by VoiceLearningManager.voiceAudioProfile.collectAsStateWithLifecycle()
    val audioDevice by VoiceLearningManager.voiceAudioDevice.collectAsStateWithLifecycle()
    val spectrumLevels by VoiceLearningManager.voiceAudioSpectrum.collectAsStateWithLifecycle()
    val audioProcessingWarning by VoiceLearningManager.voiceAudioProcessingWarning.collectAsStateWithLifecycle()

    val activeAppId = SampleData.currentActiveAppId.value
    val permittedLanguages = remember(activeAppId) {
        VoiceLanguageManager.getPermittedLanguagesForApp(activeAppId)
    }
    LaunchedEffect(activeAppId) {
        VoiceLearningManager.ensureInitialized(context)
        VoiceLearningManager.resumeVoiceStudioProgressIfAvailable()
    }
    val appSubjects = remember(activeAppId) {
        SampleData.getSubjectsForApp(activeAppId)
    }

    var selectedSubjectId by remember { mutableStateOf(initialSubjectId ?: appSubjects.firstOrNull()?.id ?: "") }
    var selectedTopicId by remember { mutableStateOf(initialTopicId ?: "") }
    var showSettings by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasMicPermission = granted }

    val isContinuous = studioSettings.learningMode == VoiceLearningMode.CONTINUOUS
    val isPlaying = playbackState.status == VoicePlaybackStatus.PLAYING
    val isIdle = playbackState.status == VoicePlaybackStatus.IDLE
    val currentQuestion = mcqState.currentQuestion
    val isAnswered = mcqState.isCurrentSubmitted
    val isInteractive = studioSettings.learningMode == VoiceLearningMode.INTERACTIVE
    val showCelebration by VoiceLearningManager.correctAnswerTrigger.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoicePastelColors.ScreenGradient)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    modifier = Modifier.testTag("voice_studio_top_bar"),
                    title = {
                        Column {
                            Text(
                                text = "Voice Studio",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = VoicePastelColors.InkPrimary
                            )
                            Text(
                                text = "Learn by voice — ${if (isContinuous) "Continuous Mode" else "Interactive Mode"}",
                                fontSize = 12.sp,
                                color = VoicePastelColors.InkSecondary
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("voice_studio_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = VoicePastelColors.InkPrimary
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showEqualizer = true },
                            modifier = Modifier.testTag("voice_studio_equalizer")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Equalizer,
                                contentDescription = "Audio equalizer",
                                tint = VoicePastelColors.MintAccent
                            )
                        }
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier.testTag("voice_studio_settings")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = VoicePastelColors.LavenderAccent
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFFFFF6EC)
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
                        modifier = Modifier
                            .widthIn(min = 140.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = appSubjects.find { it.id == selectedSubjectId }?.name ?: "Select Subject",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = VoicePastelColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
                        modifier = Modifier
                            .widthIn(min = 140.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = if (selectedTopicId.isNotBlank()) "Topic Selected" else "All Topics",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = VoicePastelColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(VoiceLearningMode.CONTINUOUS, VoiceLearningMode.INTERACTIVE).forEach { mode ->
                        val selected = studioSettings.learningMode == mode
                        Surface(
                            onClick = {
                                VoiceLearningManager.setVoiceStudioLearningMode(mode)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) VoicePastelColors.LavenderAccent else Color.White.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, if (selected) VoicePastelColors.LavenderAccent else VoicePastelColors.PastelBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("voice_studio_mode_${mode.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = if (mode == VoiceLearningMode.CONTINUOUS)
                                        Icons.Default.PlayArrow else Icons.Default.Mic,
                                    contentDescription = mode.title,
                                    tint = if (selected) Color.White else VoicePastelColors.LavenderAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = mode.title,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else VoicePastelColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = mode.subtitle,
                                    fontSize = 9.5.sp,
                                    color = if (selected) Color.White.copy(alpha = 0.9f) else VoicePastelColors.InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                when {
                    !playbackState.errorMessage.isNullOrBlank() -> {
                        ErrorState(
                            message = playbackState.errorMessage.orEmpty(),
                            onRetry = {
                                VoiceLearningManager.stopVoiceStudio()
                            }
                        )
                    }
                    isIdle -> {
                        StudioEmptyState(
                            subjects = appSubjects,
                            selectedSubjectId = selectedSubjectId,
                            selectedTopicId = selectedTopicId,
                            onSelectSubject = { selectedSubjectId = it },
                            onSelectTopic = { selectedTopicId = it },
                            onStartContinuous = {
                                VoiceLearningManager.startVoiceStudioContinuous(
                                    subjectId = selectedSubjectId,
                                    topicId = if (selectedTopicId.isBlank()) null else selectedTopicId
                                )
                            },
                            onStartInteractive = {
                                VoiceLearningManager.startVoiceStudioInteractive(
                                    subjectId = selectedSubjectId,
                                    topicId = if (selectedTopicId.isBlank()) null else selectedTopicId
                                )
                            },
                            hasMicPermission = hasMicPermission,
                            onRequestMic = { micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO) }
                        )
                    }
                    else -> {
                        StudioActiveContent(
                            playbackState = playbackState,
                            highlightPosition = highlightPosition,
                            studioSettings = studioSettings,
                            mcqState = mcqState,
                            currentQuestion = currentQuestion,
                            isAnswered = isAnswered,
                            isPlaying = isPlaying,
                            isContinuous = isContinuous,
                            isInteractive = isInteractive,
                            showCelebration = showCelebration,
                            onPlayPause = {
                                if (isPlaying) VoiceLearningManager.pausePlayback()
                                else VoiceLearningManager.resumePlayback()
                            },
                            onStop = {
                                VoiceLearningManager.stopVoiceStudio()
                            },
                            onNext = {
                                if (isInteractive) VoiceLearningManager.nextStudioInteractiveQuestion()
                                else VoiceLearningManager.nextItem()
                            },
                            onPrevious = {
                                if (isInteractive) VoiceLearningManager.previousStudioInteractiveQuestion()
                                else VoiceLearningManager.previousItem()
                            },
                            onSelectOption = { option ->
                                if (isInteractive) {
                                    VoiceLearningManager.submitStudioInteractiveAnswer(option)
                                }
                            },
                            onSpeedSelected = { VoiceLearningManager.setSpeechSpeed(it) },
                            hasMicPermission = hasMicPermission,
                            onRequestMic = { micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO) },
                            onAnswerVoice = {
                                if (hasMicPermission) {
                                    VoiceLearningManager.listenForMcqVoiceAnswer()
                                } else {
                                    micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }

        if (showSettings) {
            ModalBottomSheet(
                onDismissRequest = { showSettings = false },
                containerColor = Color.White.copy(alpha = 0.98f)
            ) {
                VoiceStudioSettingsBottomSheet(
                    settings = studioSettings,
                    permittedLanguages = permittedLanguages,
                    onSettingsChanged = { VoiceLearningManager.updateVoiceStudioSettings(it) },
                    onPreviewVoice = { VoiceLearningManager.previewTtsVoice(it) },
                    onDismiss = { showSettings = false }
                )
            }
        }

        if (showEqualizer) {
            ModalBottomSheet(
                onDismissRequest = { showEqualizer = false },
                containerColor = Color(0xFFFFF6EC)
            ) {
                VoiceEqualizerBottomSheet(
                    profile = audioProfile,
                    device = audioDevice,
                    spectrumLevels = spectrumLevels,
                    processingWarning = audioProcessingWarning,
                    onProfileChanged = { profile, persist ->
                        VoiceLearningManager.setVoiceAudioProfile(profile, persist)
                    },
                    onPreview = { profile ->
                        VoiceLearningManager.previewVoiceAudioProfile(profile)
                    }
                )
            }
        }
    }
}

// ========================================================================================
// SUB-COMPOSABLES
// ========================================================================================

@Composable
private fun StudioEmptyState(
    subjects: List<com.example.model.Subject>,
    selectedSubjectId: String,
    selectedTopicId: String,
    onSelectSubject: (String) -> Unit,
    onSelectTopic: (String) -> Unit,
    onStartContinuous: () -> Unit,
    onStartInteractive: () -> Unit,
    hasMicPermission: Boolean,
    onRequestMic: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(100.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = VoicePastelColors.LavenderAccent.copy(alpha = 0.12f),
                modifier = Modifier.size(80.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Headphones,
                    contentDescription = "Voice Studio",
                    tint = VoicePastelColors.LavenderAccent,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Voice Studio",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = VoicePastelColors.InkPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Choose a subject and learning mode to begin voice-guided study.",
            fontSize = 14.sp,
            color = VoicePastelColors.InkSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExpandedButton(
                onClick = onStartContinuous,
                label = "Start Continuous",
                icon = Icons.Default.PlayArrow,
                tint = VoicePastelColors.MintAccent
            )
            ExpandedButton(
                onClick = onStartInteractive,
                label = "Start Interactive",
                icon = Icons.Default.Mic,
                tint = VoicePastelColors.SkyAccent
            )
        }

        if (!hasMicPermission) {
            Spacer(modifier = Modifier.height(16.dp))
            MicrophonePermissionBanner(onRequestPermission = onRequestMic)
        }
    }
}

@Composable
private fun RowScope.ExpandedButton(
    onClick: () -> Unit,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = tint,
        modifier = Modifier
            .weight(1f)
            .height(56.dp)
            .testTag("voice_studio_btn_${label.lowercase().replace(" ", "_")}")
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ErrorState(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFFEF2F2),
            border = BorderStroke(1.dp, Color(0xFFFECACA)),
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .padding(20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = Color(0xFFB91C1C),
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = message,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFB91C1C),
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text("Try Again", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StudioActiveContent(
    playbackState: com.example.voice.model.VoicePlaybackState,
    highlightPosition: VoiceHighlightPosition,
    studioSettings: VoiceStudioSettings,
    mcqState: VoiceLearningManager.VoiceMcqUiState,
    currentQuestion: com.example.model.Question?,
    isAnswered: Boolean,
    isPlaying: Boolean,
    isContinuous: Boolean,
    isInteractive: Boolean,
    showCelebration: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSelectOption: (String) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    hasMicPermission: Boolean,
    onRequestMic: () -> Unit,
    onAnswerVoice: () -> Unit
) {
    val localizedQuestion = currentQuestion?.let { question ->
        if (studioSettings.languageCode == "en") null
        else question.getLocalizedContent(studioSettings.languageCode)
            ?.takeIf { it.resolvedStatus() == com.example.model.TranslationWorkflowStatus.APPROVED }
    }
    val displayOptions = localizedQuestion?.options?.takeIf { it.isNotEmpty() }
        ?: currentQuestion?.options
        ?: emptyMap()
    val activeExplanationText = localizedQuestion?.explanation
        ?.takeIf { it.isNotBlank() }
        ?: currentQuestion?.explanation.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (currentQuestion != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Question ${mcqState.currentIndex + 1} / ${mcqState.questions.size}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = VoicePastelColors.LavenderAccent
                        )
                        Text(
                            text = currentQuestion.difficulty,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = VoicePastelColors.InkSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                .background(VoicePastelColors.LavenderAccent.copy(alpha = 0.10f))
                                .clip(RoundedCornerShape(6.dp))
                        )
                    }
                    Text(
                        text = highlightedVoiceText(
                            text = localizedQuestion?.question?.takeIf { it.isNotBlank() }
                                ?: currentQuestion.questionText,
                            highlightPosition = highlightPosition,
                            settings = studioSettings,
                            target = VoiceHighlightTarget.QUESTION,
                            spokenText = playbackState.activeSpokenPreview
                        ),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = VoicePastelColors.InkPrimary,
                        lineHeight = 24.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (currentQuestion != null) {
            listOf("A", "B", "C", "D").forEach { key ->
                val text = displayOptions[key] ?: return@forEach
                val isSubmitted = mcqState.submittedAnswers[currentQuestion.id]
                val isSelected = isSubmitted != null && isSubmitted.equals(key, ignoreCase = true)
                val isCorrect = isAnswered && key.equals(currentQuestion.correctOption, ignoreCase = true)
                val isWrong = isSubmitted != null && isSelected && !isCorrect

                val bg = when {
                    isCorrect -> Color(0xFFD1FAE5)
                    isWrong -> Color(0xFFFEE2E2)
                    isAnswered && isSelected -> Color(0xFFFEE2E2)
                    else -> Color.White.copy(alpha = 0.88f)
                }
                val border = when {
                    isCorrect -> Color(0xFF059669)
                    isWrong -> Color(0xFFDC2626)
                    else -> VoicePastelColors.PastelBorder
                }

                Surface(
                    onClick = {
                        if (isInteractive && !isAnswered) onSelectOption(key)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = bg,
                    border = BorderStroke(1.5.dp, border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("voice_studio_option_$key")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isCorrect) Color(0xFF059669) else if (isWrong) Color(0xFFDC2626) else VoicePastelColors.LavenderAccent.copy(alpha = 0.14f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = key,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = if (isCorrect || isWrong) Color.White else VoicePastelColors.InkPrimary
                                )
                            }
                        }
                        Text(
                            text = highlightedVoiceText(
                                text = text,
                                highlightPosition = highlightPosition,
                                settings = studioSettings,
                                target = VoiceHighlightTarget.OPTION,
                                spokenText = playbackState.activeSpokenPreview
                            ),
                            fontSize = 14.sp,
                            color = VoicePastelColors.InkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (isCorrect) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF059669),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        if (isAnswered && currentQuestion != null) {
            val isCorrect = mcqState.submittedAnswers[currentQuestion.id]
                ?.equals(currentQuestion.correctOption, ignoreCase = true) == true
            val exp = activeExplanationText
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isCorrect) Color(0xFFECFDF5) else Color(0xFFFEF2F2),
                border = BorderStroke(1.dp, if (isCorrect) Color(0xFFBBF7D0) else Color(0xFFFECACA)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isCorrect) Icons.Default.CheckCircle else Icons.Default.Close,
                            contentDescription = null,
                            tint = if (isCorrect) Color(0xFF059669) else Color(0xFFDC2626),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isCorrect) "Correct!" else "Incorrect",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isCorrect) Color(0xFF059669) else Color(0xFFDC2626)
                        )
                    }
                    Text(
                        text = mcqState.lastCommandFeedback.orEmpty(),
                        fontSize = 13.sp,
                        color = VoicePastelColors.InkSecondary,
                        lineHeight = 19.sp
                    )
                    if (exp.isNotBlank()) {
                        androidx.compose.material3.Text(
                            text = highlightedVoiceText(
                                text = exp,
                                highlightPosition = highlightPosition,
                                settings = studioSettings,
                                target = VoiceHighlightTarget.EXPLANATION,
                                spokenText = playbackState.activeSpokenPreview
                            ),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = VoicePastelColors.InkPrimary,
                            lineHeight = 19.sp
                        )
                    }
                    // Celebration animation for correct answers
                    CorrectAnswerCelebration(
                        trigger = showCelebration,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (playbackState.activeSpokenPreview.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = highlightedVoiceText(
                        text = playbackState.activeSpokenPreview,
                        highlightPosition = highlightPosition,
                        settings = studioSettings,
                        target = activePreviewHighlightTarget(
                            spokenText = playbackState.activeSpokenPreview,
                            questionText = localizedQuestion?.question?.takeIf { it.isNotBlank() }
                                ?: currentQuestion?.questionText.orEmpty(),
                            optionTexts = displayOptions.values,
                            explanationText = activeExplanationText
                        ),
                        spokenText = playbackState.activeSpokenPreview
                    ),
                    fontSize = 12.5.sp,
                    color = VoicePastelColors.InkSecondary,
                    lineHeight = 18.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.background(VoicePastelColors.LavenderCardBrush).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = playbackState.activeTitle.ifBlank { "Voice Studio" },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = VoicePastelColors.InkPrimary,
                        maxLines = 1
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${playbackState.currentIndex + 1}/${playbackState.queue.size}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = VoicePastelColors.LavenderAccent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                androidx.compose.material3.LinearProgressIndicator(
                    progress = { playbackState.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = VoicePastelColors.LavenderAccent,
                    trackColor = Color.White.copy(alpha = 0.5f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onPrevious,
                        enabled = playbackState.currentIndex > 0,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = VoicePastelColors.InkPrimary
                        )
                    }
                    Surface(
                        onClick = onPlayPause,
                        shape = CircleShape,
                        color = VoicePastelColors.LavenderAccent,
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onNext,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = VoicePastelColors.InkPrimary
                        )
                    }
                    IconButton(
                        onClick = onStop,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop",
                            tint = VoicePastelColors.PinkAccent
                        )
                    }
                }

                if (isInteractive && !isAnswered && currentQuestion != null && hasMicPermission) {
                    AnimatedVoiceMicOrb(
                        isListening = false,
                        normalizedLevel = 0f,
                        onClick = onAnswerVoice,
                        label = "Speak Answer (A/B/C/D)",
                        modifier = Modifier.align(alignment = Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

private fun activePreviewHighlightTarget(
    spokenText: String,
    questionText: String,
    optionTexts: Collection<String>,
    explanationText: String
): VoiceHighlightTarget = when {
    explanationText.isNotBlank() && spokenText.contains(explanationText, ignoreCase = true) ->
        VoiceHighlightTarget.EXPLANATION
    optionTexts.any { it.isNotBlank() && spokenText.contains(it, ignoreCase = true) } ->
        VoiceHighlightTarget.OPTION
    questionText.isNotBlank() && spokenText.contains(questionText, ignoreCase = true) ->
        VoiceHighlightTarget.QUESTION
    else -> VoiceHighlightTarget.QUESTION
}

@Composable
private fun highlightedVoiceText(
    text: String,
    highlightPosition: VoiceHighlightPosition,
    settings: VoiceStudioSettings,
    target: VoiceHighlightTarget,
    spokenText: String
): AnnotatedString {
    if (!settings.wordHighlightEnabled) return buildAnnotatedString { append(text) }
    val activeWord = Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*")
        .find(highlightPosition.currentWord)
        ?.value
        .orEmpty()
    val wordMatch = if (
        highlightPosition.isSpeaking &&
        activeWord.isNotBlank() &&
        spokenText.contains(activeWord, ignoreCase = true)
    ) {
        Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*")
            .findAll(text)
            .firstOrNull { it.value.equals(activeWord, ignoreCase = true) }
    } else {
        null
    }

    val highlightRange = wordMatch?.let { match ->
        when (settings.highlightType) {
            VoiceHighlightType.WORD -> match.range.first to match.range.last + 1
            VoiceHighlightType.SENTENCE -> {
                val left = listOf('.', '!', '?', '।', '॥', '\n')
                    .map { text.lastIndexOf(it, match.range.first) }
                    .maxOrNull() ?: -1
                val right = listOf('.', '!', '?', '।', '॥', '\n')
                    .mapNotNull { delimiter -> text.indexOf(delimiter, match.range.last + 1).takeIf { it >= 0 } }
                    .minOrNull() ?: text.lastIndex
                (left + 1).coerceAtMost(match.range.first) to (right + 1).coerceAtLeast(match.range.last + 1)
            }
            VoiceHighlightType.LINE -> {
                val left = text.lastIndexOf('\n', match.range.first).let { if (it < 0) 0 else it + 1 }
                val right = text.indexOf('\n', match.range.last + 1).let { if (it < 0) text.length else it }
                left to right
            }
            VoiceHighlightType.PARAGRAPH -> {
                val left = text.lastIndexOf("\n\n", match.range.first).let { if (it < 0) 0 else it + 2 }
                val right = text.indexOf("\n\n", match.range.last + 1).let { if (it < 0) text.length else it }
                left to right
            }
        }
    }

    val pulse = rememberInfiniteTransition(label = "voice_highlight_pulse")
        .animateFloat(
            initialValue = 0.62f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 560),
                repeatMode = RepeatMode.Reverse
            ),
            label = "voice_highlight_alpha"
        )
    val targetBackground = if (highlightRange != null) {
        Color(settings.backgroundColorFor(target)).copy(
            alpha = if (settings.highlightAnimation == VoiceHighlightAnimation.PULSE) pulse.value else 1f
        )
    } else {
        Color.Transparent
    }
    val animatedBackground by animateColorAsState(
        targetValue = targetBackground,
        animationSpec = tween(durationMillis = if (settings.highlightAnimation == VoiceHighlightAnimation.FADE) 280 else 0),
        label = "voice_highlight_color"
    )
    val start = highlightRange?.first?.coerceIn(0, text.length)
    val end = highlightRange?.second?.coerceIn(start ?: 0, text.length)
    return buildAnnotatedString {
        append(text)
        if (start != null && end != null && end > start) {
            addStyle(
                SpanStyle(
                    background = if (settings.highlightAnimation == VoiceHighlightAnimation.NONE) {
                        targetBackground
                    } else {
                        animatedBackground
                    },
                    color = Color(settings.highlightTextColorHex),
                    fontWeight = FontWeight.Bold
                ),
                start,
                end
            )
        }
    }
}

@Composable
private fun VoiceEqualizerBottomSheet(
    profile: VoiceAudioProfile,
    device: VoiceAudioDevice,
    spectrumLevels: List<Float>,
    processingWarning: String?,
    onProfileChanged: (VoiceAudioProfile, Boolean) -> Unit,
    onPreview: (VoiceAudioProfile) -> Unit
) {
    var draft by remember { mutableStateOf(profile) }
    var comparingNatural by remember { mutableStateOf(false) }

    fun applyDraft(updated: VoiceAudioProfile, persist: Boolean = true) {
        draft = updated.normalized()
        comparingNatural = false
        onProfileChanged(draft, persist)
    }

    fun updateEnhancement(update: (VoiceAudioEnhancements) -> VoiceAudioEnhancements) {
        applyDraft(
            draft.copy(
                preset = VoiceEqualizerPreset.CUSTOM_STUDIO,
                enhancements = update(draft.enhancements)
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Adaptive Audio Equalizer",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = VoicePastelColors.InkPrimary
        )
        Text(
            text = "${draft.preset.title} · ${if (draft.requiresDsp) "Software DSP active" else "Natural Voice passthrough"}",
            fontSize = 12.sp,
            color = VoicePastelColors.InkSecondary
        )
        if (!processingWarning.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFFE6CC),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = processingWarning,
                    color = VoicePastelColors.InkPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        EqualizerSectionTitle(
            title = "1 · Equalizer",
            subtitle = "Ten center frequencies · each band from −12 dB to +12 dB"
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFFFE9DF))
        ) {
            val colors = listOf(
                Color(0xFFF9738F), Color(0xFFFB923C), Color(0xFFFACC15),
                Color(0xFF4ADE80), Color(0xFF2DD4BF), Color(0xFF38BDF8),
                Color(0xFF818CF8), Color(0xFFA78BFA), Color(0xFFE879F9), Color(0xFFFB7185)
            )
            val gap = size.width * 0.012f
            val barWidth = (size.width - gap * (spectrumLevels.size + 1)) / spectrumLevels.size.coerceAtLeast(1)
            spectrumLevels.forEachIndexed { index, level ->
                val height = (size.height * level.coerceIn(0f, 1f)).coerceAtLeast(size.height * 0.05f)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(colors[index % colors.size].copy(alpha = 0.55f), colors[index % colors.size]),
                        startY = size.height - height,
                        endY = size.height
                    ),
                    topLeft = Offset(gap + index * (barWidth + gap), size.height - height),
                    size = Size(barWidth, height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
                )
            }
        }
        VoiceEqualizerBands.forEachIndexed { index, frequency ->
            val savedGain = draft.bandGainsDb.getOrElse(index) { 0f }
            var pendingGain by remember(savedGain) { mutableStateOf(savedGain) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (frequency >= 1_000) "${frequency / 1_000}k" else "$frequency",
                    fontSize = 11.sp,
                    color = VoicePastelColors.InkSecondary,
                    modifier = Modifier.width(42.dp)
                )
                Slider(
                    value = pendingGain,
                    onValueChange = { pendingGain = it },
                    onValueChangeFinished = {
                        val gains = draft.bandGainsDb.toMutableList()
                        gains[index] = pendingGain
                        applyDraft(draft.copy(preset = VoiceEqualizerPreset.CUSTOM_STUDIO, bandGainsDb = gains))
                    },
                    valueRange = -12f..12f,
                    steps = 23,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${pendingGain.toInt()} dB",
                    fontSize = 10.sp,
                    color = VoicePastelColors.InkPrimary,
                    modifier = Modifier.width(42.dp),
                    textAlign = TextAlign.End
                )
            }
        }

        EqualizerSectionTitle("2 · Enhancement", "Each option can be enabled independently")
        AudioGainControl("Bass", draft.enhancements.bassDb) { gain ->
            updateEnhancement { it.copy(bassDb = gain) }
        }
        AudioGainControl("Treble", draft.enhancements.trebleDb) { gain ->
            updateEnhancement { it.copy(trebleDb = gain) }
        }
        AudioEnhancementToggle("Speech Clarity", draft.enhancements.speechClarity) { enabled ->
            updateEnhancement { it.copy(speechClarity = enabled) }
        }
        AudioEnhancementToggle("Dynamic Range Compression", draft.enhancements.dynamicRangeCompression) { enabled ->
            updateEnhancement { it.copy(dynamicRangeCompression = enabled) }
        }
        AudioEnhancementToggle("Output Noise Reduction", draft.enhancements.noiseReduction) { enabled ->
            updateEnhancement { it.copy(noiseReduction = enabled) }
        }
        AudioEnhancementToggle("Automatic Gain Control", draft.enhancements.automaticGainControl) { enabled ->
            updateEnhancement { it.copy(automaticGainControl = enabled) }
        }
        AudioEnhancementToggle("Stereo Enhancement", draft.enhancements.stereoEnhancement) { enabled ->
            updateEnhancement { it.copy(stereoEnhancement = enabled) }
        }
        AudioEnhancementToggle("Clipping Protection", draft.enhancements.clippingProtection) { enabled ->
            updateEnhancement { it.copy(clippingProtection = enabled) }
        }
        Text(
            text = "Clipping is always limited for safety. Stereo widening applies only to stereo source audio.",
            fontSize = 11.sp,
            color = VoicePastelColors.InkSecondary
        )

        EqualizerSectionTitle("3 · Presets", "Choose a profile, then use Preview to listen")
        VoiceEqualizerPreset.values().toList().chunked(2).forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowPresets.forEach { preset ->
                    val selected = draft.preset == preset && !comparingNatural
                    Surface(
                        onClick = { applyDraft(VoiceAudioProfile.forPreset(preset)) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) Color(0xFFDCD6FF) else Color(0xFFFFEFE3),
                        border = BorderStroke(
                            1.dp,
                            if (selected) VoicePastelColors.LavenderAccent else VoicePastelColors.PastelBorder
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = preset.title,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VoicePastelColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                        )
                    }
                }
                if (rowPresets.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        EqualizerSectionTitle("4 · Device Audio", "Profiles are saved by app, language, voice and output device")
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFE6F7F1),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    text = when (device.type) {
                        VoiceAudioOutputType.PHONE_SPEAKER -> "Phone speaker"
                        VoiceAudioOutputType.WIRED_HEADPHONES -> "Wired headphones"
                        VoiceAudioOutputType.BLUETOOTH -> "Bluetooth audio"
                        VoiceAudioOutputType.OTHER -> "Audio output"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = VoicePastelColors.InkPrimary
                )
                Text(
                    text = "${device.displayName} · ${device.profileKey}",
                    fontSize = 11.sp,
                    color = VoicePastelColors.InkSecondary
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    comparingNatural = true
                    onProfileChanged(VoiceAudioProfile.forPreset(VoiceEqualizerPreset.NATURAL_VOICE), false)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (comparingNatural) Color(0xFFE2E8F0) else Color(0xFFFFE9DF)
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("A · Natural", color = VoicePastelColors.InkPrimary, fontSize = 12.sp)
            }
            Button(
                onClick = {
                    comparingNatural = false
                    onProfileChanged(draft, false)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDCD6FF)),
                modifier = Modifier.weight(1f)
            ) {
                Text("B · Selected", color = VoicePastelColors.InkPrimary, fontSize = 12.sp)
            }
        }
        Button(
            onClick = { onPreview(if (comparingNatural) VoiceAudioProfile.forPreset(VoiceEqualizerPreset.NATURAL_VOICE) else draft) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB7E4D7)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Preview selected audio profile", color = VoicePastelColors.InkPrimary)
        }
    }
}

@Composable
private fun EqualizerSectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = VoicePastelColors.InkPrimary)
        Text(subtitle, fontSize = 11.sp, color = VoicePastelColors.InkSecondary)
    }
}

@Composable
private fun AudioEnhancementToggle(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFF0E7), RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 12.sp, color = VoicePastelColors.InkPrimary, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = VoicePastelColors.LavenderAccent,
                checkedTrackColor = Color(0xFFDCD6FF),
                uncheckedThumbColor = VoicePastelColors.PastelBorder
            )
        )
    }
}

@Composable
private fun AudioGainControl(label: String, value: Float, onCommit: (Float) -> Unit) {
    var pending by remember(value) { mutableStateOf(value) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, color = VoicePastelColors.InkPrimary, modifier = Modifier.width(48.dp))
        Slider(
            value = pending,
            onValueChange = { pending = it },
            onValueChangeFinished = { onCommit(pending) },
            valueRange = -12f..12f,
            steps = 23,
            modifier = Modifier.weight(1f)
        )
        Text("${pending.toInt()} dB", fontSize = 10.sp, color = VoicePastelColors.InkSecondary, modifier = Modifier.width(42.dp))
    }
}

@Composable
private fun VoiceStudioSettingsBottomSheet(
    settings: VoiceStudioSettings,
    permittedLanguages: List<SupportedLanguage>,
    onSettingsChanged: (VoiceStudioSettings) -> Unit,
    onPreviewVoice: (VoiceStudioSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var s by remember { mutableStateOf(settings) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Voice Studio Settings",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = VoicePastelColors.InkPrimary
        )

        SectionHeader(text = "Language & Voice")
        LanguageSelector(
            selectedCode = s.languageCode,
            permittedLanguages = permittedLanguages,
            onSelect = { s = s.copy(languageCode = it, voiceName = "") }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("FEMALE" to "Female", "MALE" to "Male").forEach { (gender, label) ->
                val selected = s.voiceGender == gender
                Surface(
                    onClick = { s = s.copy(voiceGender = gender, voiceName = "") },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) VoicePastelColors.LavenderAccent else Color.White,
                    border = BorderStroke(1.dp, VoicePastelColors.PastelBorder)
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else VoicePastelColors.InkPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }

        val availableVoices = remember(s.languageCode, s.voiceGender) {
            VoiceLearningManager.availableTtsVoices(s.languageCode)
                .filter { it.gender == "UNKNOWN" || it.gender == s.voiceGender }
        }
        SectionHeader(text = "Available device voices")
        if (availableVoices.isEmpty()) {
            Text(
                text = "No matching device voice is installed. Android will use its best available voice.",
                fontSize = 12.sp,
                color = VoicePastelColors.InkSecondary
            )
        } else {
            LazyColumn(modifier = Modifier.heightIn(max = 144.dp)) {
                itemsIndexed(availableVoices, key = { _, voice -> voice.name }) { _, voice ->
                    val selected = voice.name == s.voiceName
                    Surface(
                        onClick = { s = s.copy(voiceName = voice.name) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) Color(0xFFEDE9FE) else Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${voice.displayName} · ${voice.qualityLabel}${if (voice.requiresNetwork) " · Online" else " · Offline"}",
                                fontSize = 12.sp,
                                color = VoicePastelColors.InkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected voice",
                                    tint = VoicePastelColors.LavenderAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        Button(
            onClick = { onPreviewVoice(s) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E))
        ) {
            Icon(Icons.Default.VolumeUp, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(6.dp))
            Text("Preview voice", color = Color.White)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactSlider(
                label = "Speed",
                value = s.speechSpeed,
                onValueChange = { s = s.copy(speechSpeed = it) },
                items = VoiceConstants.SUPPORTED_SPEEDS,
                format = { VoiceConstants.formatSpeedLabel(it) }
            )
            CompactSlider(
                label = "Pitch",
                value = s.speechPitch,
                onValueChange = { s = s.copy(speechPitch = it) },
                items = VoiceConstants.SUPPORTED_PITCHES,
                format = { VoiceConstants.formatPitchLabel(it) }
            )
            CompactSlider(
                label = "Volume",
                value = s.volume,
                onValueChange = { s = s.copy(volume = it) },
                items = VoiceConstants.SUPPORTED_VOLUMES,
                format = { VoiceConstants.formatVolumeLabel(it) }
            )
        }

        SectionHeader(text = "Highlighting")
        HighlightTypeSelector(
            selected = s.highlightType,
            onSelect = { s = s.copy(highlightType = it) }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Word Highlight",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = VoicePastelColors.InkPrimary
                )
                Text(
                    text = "Highlight the spoken word in real time",
                    fontSize = 11.sp,
                    color = VoicePastelColors.InkSecondary
                )
            }
            androidx.compose.material3.Switch(
                checked = s.wordHighlightEnabled,
                onCheckedChange = { s = s.copy(wordHighlightEnabled = it) },
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = VoicePastelColors.LavenderAccent,
                    uncheckedThumbColor = VoicePastelColors.PastelBorder
                )
            )
        }

        if (s.wordHighlightEnabled) {
            Text(
                text = "Premium highlight colours",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = VoicePastelColors.InkSecondary
            )
            HighlightTargetPalette(
                label = "Question",
                selectedColor = s.backgroundColorFor(VoiceHighlightTarget.QUESTION),
                onSelect = { color ->
                    s = s.copy(
                        highlightColorHex = color,
                        questionHighlightColorHex = color
                    )
                }
            )
            HighlightTargetPalette(
                label = "Options",
                selectedColor = s.backgroundColorFor(VoiceHighlightTarget.OPTION),
                onSelect = { color -> s = s.copy(optionHighlightColorHex = color) }
            )
            HighlightTargetPalette(
                label = "Explanation",
                selectedColor = s.backgroundColorFor(VoiceHighlightTarget.EXPLANATION),
                onSelect = { color -> s = s.copy(explanationHighlightColorHex = color) }
            )

            Text(
                text = "Highlight text colour",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = VoicePastelColors.InkSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    0xFF854D0E,
                    0xFF1E3A8A,
                    0xFF065F46,
                    0xFF9D174D,
                    0xFF5B21B6,
                    0xFF111827
                ).forEach { textColor ->
                    val selected = s.highlightTextColorHex == textColor
                    Surface(
                        onClick = { s = s.copy(highlightTextColorHex = textColor) },
                        shape = CircleShape,
                        color = Color(textColor),
                        border = BorderStroke(
                            if (selected) 3.dp else 1.dp,
                            if (selected) VoicePastelColors.InkPrimary else VoicePastelColors.PastelBorder
                        ),
                        modifier = Modifier.size(32.dp)
                    ) {}
                }
            }

            SectionHeader(text = "Highlight preview")
            HighlightStylePreview(settings = s)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceHighlightAnimation.values().forEach { animation ->
                val selected = s.highlightAnimation == animation
                Surface(
                    onClick = { s = s.copy(highlightAnimation = animation) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) VoicePastelColors.LavenderAccent else Color.White,
                    border = BorderStroke(1.dp, VoicePastelColors.PastelBorder)
                ) {
                    Text(
                        text = animation.title,
                        fontSize = 11.sp,
                        color = if (selected) Color.White else VoicePastelColors.InkPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }

            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Success Animation (Confetti)",
                fontSize = 13.sp,
                color = VoicePastelColors.InkPrimary
            )
            androidx.compose.material3.Switch(
                checked = s.successAnimationEnabled,
                onCheckedChange = { s = s.copy(successAnimationEnabled = it) },
                colors = androidx.compose.material3.SwitchDefaults.colors(
                            checkedThumbColor = VoicePastelColors.LavenderAccent,
                            uncheckedThumbColor = VoicePastelColors.PastelBorder
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Button(
                onClick = { onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = VoicePastelColors.PastelBorder),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Cancel", fontWeight = FontWeight.Bold, color = VoicePastelColors.InkPrimary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    onSettingsChanged(s)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = VoicePastelColors.LavenderAccent),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Apply", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun HighlightTargetPalette(
    label: String,
    selectedColor: Long,
    onSelect: (Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = VoicePastelColors.InkPrimary,
            modifier = Modifier.width(72.dp)
        )
        listOf(
            0xFFFEF08A,
            0xFFBFDBFE,
            0xFFA7F3D0,
            0xFFFBCFE8,
            0xFFDDD6FE,
            0xFFFFD8A8
        ).forEach { backgroundColor ->
            val selected = selectedColor == backgroundColor
            Surface(
                onClick = { onSelect(backgroundColor) },
                shape = CircleShape,
                color = Color(backgroundColor),
                border = BorderStroke(
                    if (selected) 3.dp else 1.dp,
                    if (selected) VoicePastelColors.InkPrimary else VoicePastelColors.PastelBorder
                ),
                modifier = Modifier.size(30.dp)
            ) {}
        }
    }
}

@Composable
private fun HighlightStylePreview(settings: VoiceStudioSettings) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                VoiceHighlightTarget.QUESTION to "Question preview",
                VoiceHighlightTarget.OPTION to "Option preview",
                VoiceHighlightTarget.EXPLANATION to "Explanation preview"
            ).forEach { (target, label) ->
                val previewText = buildAnnotatedString {
                    append("$label: ")
                    val highlightedStart = length
                    append("spoken word")
                    addStyle(
                        SpanStyle(
                            background = Color(settings.backgroundColorFor(target)),
                            color = Color(settings.highlightTextColorHex),
                            fontWeight = FontWeight.Bold
                        ),
                        highlightedStart,
                        length
                    )
                }
                Text(
                    text = previewText,
                    fontSize = 12.sp,
                    color = VoicePastelColors.InkPrimary
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = VoicePastelColors.InkSecondary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun LanguageSelector(
    selectedCode: String,
    permittedLanguages: List<SupportedLanguage>,
    onSelect: (String) -> Unit
) {
    LazyColumn(modifier = Modifier.height(120.dp)) {
        itemsIndexed(
            items = permittedLanguages,
            key = { _, language -> language.code }
        ) { _, language ->
            val code = language.code
            val name = "${language.englishName} (${language.nativeLabel})"
            val selected = code == selectedCode
            Surface(
                onClick = { onSelect(code) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) VoicePastelColors.LavenderAccent else Color.Transparent,
                modifier = Modifier.fillMaxWidth().height(40.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.White else VoicePastelColors.InkPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp).weight(1f)
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp).padding(end = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.CompactSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    items: List<Float>,
    format: (Float) -> String
) {
    Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = VoicePastelColors.InkSecondary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            items.forEach { item ->
                val selected = kotlin.math.abs(value - item) < 0.001f
                Surface(
                    onClick = { onValueChange(item) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) VoicePastelColors.MintAccent else Color.White.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, if (selected) VoicePastelColors.MintAccent else Color(0xFFBAE6FD)),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = format(item),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else VoicePastelColors.InkPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightTypeSelector(
    selected: VoiceHighlightType,
    onSelect: (VoiceHighlightType) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        VoiceHighlightType.values().forEach { type ->
            val sel = type == selected
            Surface(
                onClick = { onSelect(type) },
                shape = RoundedCornerShape(10.dp),
                color = if (sel) VoicePastelColors.SkyAccent else Color.White.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, if (sel) VoicePastelColors.SkyAccent else VoicePastelColors.PastelBorder),
                modifier = Modifier.weight(1f).height(44.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = type.title.split(" ").first(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sel) Color.White else VoicePastelColors.InkPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = type.title.split(" ").lastOrNull() ?: "",
                        fontSize = 8.5.sp,
                        color = if (sel) Color.White.copy(alpha = 0.9f) else VoicePastelColors.InkSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
