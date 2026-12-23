package com.example.ui.screens.voice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.ui.components.LightStatusBarIcons
import com.example.voice.VoiceContentExtractor
import com.example.voice.VoiceLearningManager
import com.example.voice.model.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceLearningScreen(
    initialModule: VoiceModuleType = VoiceModuleType.AUDIO_LESSONS,
    initialSubjectId: String? = null,
    initialUnitId: String? = null,
    initialTopicId: String? = null,
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToSubscription: () -> Unit = {}
) {
    LightStatusBarIcons()
    val context = LocalContext.current
    val playbackState by VoiceLearningManager.playbackState.collectAsState()
    val highlightPos by VoiceLearningManager.voiceHighlightPosition.collectAsState()
    val settings by VoiceLearningManager.voiceStudioSettings.collectAsState()

    var selectedModule by remember { mutableStateOf(initialModule) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSyllabusSheet by remember { mutableStateOf(false) }

    val activeApp = remember { try { SampleData.getActiveApp() } catch (_: Exception) { null } }
    val activeAppId = activeApp?.id.orEmpty()
    val subjects = remember(SampleData.subjectsState.size) { SampleData.subjectsState.toList() }

    LaunchedEffect(initialSubjectId, initialUnitId, initialTopicId) {
        VoiceLearningManager.ensureInitialized(context)

        val matchedSubject = initialSubjectId?.let { sid -> subjects.firstOrNull { it.id == sid } }
        val matchedUnit = if (matchedSubject != null && !initialUnitId.isNullOrBlank()) {
            matchedSubject.units.firstOrNull { it.id == initialUnitId }
        } else if (matchedSubject != null && !initialTopicId.isNullOrBlank()) {
            matchedSubject.units.firstOrNull { u -> u.topics.any { it.id == initialTopicId } }
        } else null
        val matchedTopic = if (matchedUnit != null && !initialTopicId.isNullOrBlank()) {
            matchedUnit.topics.firstOrNull { it.id == initialTopicId }
        } else null

        when {
            matchedSubject != null && matchedTopic != null -> {
                VoiceLearningManager.startTopicLesson(context, matchedSubject, matchedUnit, matchedTopic, activeAppId)
            }
            matchedSubject != null && matchedUnit != null -> {
                VoiceLearningManager.startUnitLesson(context, matchedSubject, matchedUnit, activeAppId)
            }
            matchedSubject != null -> {
                VoiceLearningManager.startSubjectLesson(context, matchedSubject, activeAppId)
            }
            playbackState.queue.isEmpty() -> {
                val firstSubject = subjects.firstOrNull()
                if (firstSubject != null) {
                    VoiceLearningManager.startSubjectLesson(context, firstSubject, activeAppId)
                } else {
                    VoiceLearningManager.startQueue(
                        context = context,
                        title = selectedModule.title,
                        subtitle = playbackState.appDisplayName,
                        items = buildDefaultWelcomeQueue(playbackState.appDisplayName, playbackState.secondaryLanguageCode),
                        languageCode = "en"
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoiceStudioPalette.BackgroundBrush)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                val voiceTheme = com.example.ui.components.PremiumHeaderThemes.VoiceLearning
                com.example.ui.components.PremiumPastelHeaderSurface(
                    theme = voiceTheme,
                    modifier = Modifier.testTag("voice_learning_top_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("voice_back_btn")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = voiceTheme.buttonBgColor,
                                    border = BorderStroke(1.dp, voiceTheme.buttonBorderColor),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = voiceTheme.inkColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                                Text(
                                    text = "Voice Learning Studio",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = voiceTheme.inkColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${playbackState.appDisplayName} • ${playbackState.audioOutputLabel}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = voiceTheme.subtitleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { showSyllabusSheet = true }, modifier = Modifier.size(48.dp).testTag("voice_syllabus_btn")) {
                                Icon(Icons.Default.MenuBook, contentDescription = "Browse Subjects Units Topics", tint = voiceTheme.accentColor)
                            }
                            IconButton(onClick = { showSettingsSheet = true }, modifier = Modifier.size(48.dp).testTag("voice_settings_btn")) {
                                Icon(Icons.Default.Tune, contentDescription = "Voice & Highlight Settings", tint = voiceTheme.inkColor)
                            }
                            IconButton(onClick = onNavigateToHome, modifier = Modifier.size(48.dp).testTag("voice_home_btn")) {
                                Icon(Icons.Default.Home, contentDescription = "Home", tint = voiceTheme.accentColor)
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val isWide = maxWidth >= 700.dp

                val headerAndLanguageSection: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Module Switcher Pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val pillGradients = listOf(
                                VoiceStudioPalette.Peach to Color(0xFFEA580C),
                                VoiceStudioPalette.Mint to VoiceStudioPalette.MintAccent,
                                VoiceStudioPalette.Lavender to VoiceStudioPalette.LavenderAccent,
                                VoiceStudioPalette.SkyBlue to VoiceStudioPalette.SkyAccent
                            )
                            VoiceModuleType.entries.forEachIndexed { idx, mod ->
                                val (bg, fg) = pillGradients[idx % pillGradients.size]
                                val isSel = selectedModule == mod
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isSel) fg else bg.copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, if (isSel) fg else fg.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            selectedModule = mod
                                            val firstSub = subjects.firstOrNull()
                                            if (firstSub != null && mod == VoiceModuleType.AUDIO_LESSONS) {
                                                VoiceLearningManager.startSubjectLesson(context, firstSub, activeAppId)
                                            } else if (firstSub != null && mod == VoiceModuleType.VOICE_MCQS) {
                                                val firstUnit = firstSub.units.firstOrNull()
                                                val firstTopic = firstUnit?.topics?.firstOrNull()
                                                if (firstTopic != null) {
                                                    VoiceLearningManager.startTopicLesson(context, firstSub, firstUnit, firstTopic, activeAppId)
                                                }
                                            }
                                        }
                                        .testTag("chip_${mod.name}")
                                ) {
                                    Text(
                                        text = mod.title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) Color.White else fg,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }

                        // 2-Language + Bilingual Selector Card
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xBFFFFFFF),
                            border = BorderStroke(1.dp, Color(0xCCFFFFFF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val langOptions = listOf(
                                        VoiceLanguageMode.ENGLISH_ONLY to "English",
                                        VoiceLanguageMode.SECOND_LANGUAGE_ONLY to playbackState.secondaryLanguageName,
                                        VoiceLanguageMode.BILINGUAL to "Bilingual"
                                    )
                                    langOptions.forEach { (mode, label) ->
                                        val isActive = settings.languageMode == mode
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isActive) VoiceStudioPalette.LavenderAccent else Color(0xFFF1F5F9),
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .clickable { VoiceLearningManager.setLanguageMode(context, mode) }
                                                .testTag("lang_mode_${mode.name}")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isActive) Color.White else VoiceStudioPalette.InkPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                AnimatedVisibility(visible = settings.languageMode == VoiceLanguageMode.BILINGUAL) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        BilingualSequenceMode.entries.forEach { seq ->
                                            val active = settings.bilingualSequenceMode == seq
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (active) VoiceStudioPalette.PinkAccent.copy(alpha = 0.14f) else Color.Transparent,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (active) VoiceStudioPalette.PinkAccent else Color(0xFFCBD5E1)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .minimumInteractiveComponentSize()
                                                    .clickable { VoiceLearningManager.setBilingualSequenceMode(context, seq) }
                                                    .testTag("bilingual_seq_${seq.name}")
                                            ) {
                                                Text(
                                                    text = seq.label,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (active) VoiceStudioPalette.PinkAccent else VoiceStudioPalette.InkSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val heroDeckCard: @Composable () -> Unit = {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.5.dp, Color(0xCCFFFFFF)),
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(VoiceStudioPalette.ActiveCardBrush)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = when (playbackState.status) {
                                        VoicePlaybackStatus.PLAYING -> VoiceStudioPalette.Mint
                                        VoicePlaybackStatus.ERROR -> Color(0xFFFEE2E2)
                                        else -> VoiceStudioPalette.Peach
                                    }
                                ) {
                                    Text(
                                        text = when {
                                            playbackState.isExtractionLoading -> "Extracting..."
                                            else -> playbackState.status.name
                                        },
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = when (playbackState.status) {
                                            VoicePlaybackStatus.PLAYING -> VoiceStudioPalette.MintAccent
                                            VoicePlaybackStatus.ERROR -> Color(0xFFB91C1C)
                                            else -> Color(0xFFC2410C)
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = "${playbackState.activeLanguageCode.uppercase()} • ${"%.2f".format(settings.speechSpeed)}x",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = VoiceStudioPalette.LavenderAccent
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val hierarchyCrumb = listOf(
                                    playbackState.activeSubjectName,
                                    playbackState.activeUnitName,
                                    playbackState.activeTopicName
                                ).filter { it.isNotBlank() }.distinct().joinToString(" › ")
                                if (hierarchyCrumb.isNotBlank()) {
                                    Text(
                                        text = hierarchyCrumb,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = VoiceStudioPalette.PinkAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = playbackState.activeTitle.ifBlank { "Ready to Learn" },
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = VoiceStudioPalette.InkPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (playbackState.activeSubtitle.isNotBlank()) {
                                    Text(
                                        text = playbackState.activeSubtitle,
                                        fontSize = 12.sp,
                                        color = VoiceStudioPalette.InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            AnimatedVoiceVisualizer(
                                isPlaying = playbackState.status == VoicePlaybackStatus.PLAYING,
                                speechSpeed = settings.speechSpeed
                            )

                            // Progress bar
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { playbackState.progressRatio.coerceIn(0f, 1f) },
                                    color = VoiceStudioPalette.LavenderAccent,
                                    trackColor = Color(0xFFE2E8F0),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Section ${(playbackState.currentSegmentIndex + 1).coerceAtMost(playbackState.activeSegments.size.coerceAtLeast(1))}/${playbackState.activeSegments.size.coerceAtLeast(1)}",
                                        fontSize = 11.sp,
                                        color = VoiceStudioPalette.InkSecondary
                                    )
                                    Text(
                                        "Item ${(playbackState.currentIndex + 1).coerceAtMost(playbackState.queue.size.coerceAtLeast(1))}/${playbackState.queue.size.coerceAtLeast(1)}",
                                        fontSize = 11.sp,
                                        color = VoiceStudioPalette.InkSecondary
                                    )
                                }
                            }

                            // Primary Transport Controls — Play/Pause is mathematically centered across all widths
                            val isPlaying = playbackState.status == VoicePlaybackStatus.PLAYING
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_transport_controls_row")
                            ) {
                                val symmetricGap = when {
                                    maxWidth >= 420.dp -> 20.dp
                                    maxWidth >= 320.dp -> 14.dp
                                    maxWidth >= 285.dp -> 8.dp
                                    else -> 2.dp
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Left half (exact mirror width of right half)
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        IconButton(
                                            onClick = { VoiceLearningManager.previous() },
                                            modifier = Modifier
                                                .padding(end = symmetricGap)
                                                .size(48.dp)
                                                .testTag("voice_prev_btn")
                                        ) {
                                            Icon(
                                                Icons.Default.SkipPrevious,
                                                contentDescription = "Previous Question or Section",
                                                tint = VoiceStudioPalette.InkPrimary,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }

                                    // Exact horizontal center (fixed 64.dp in both Play and Pause states)
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(VoiceStudioPalette.PlayButtonBrush)
                                            .clickable {
                                                if (isPlaying) {
                                                    VoiceLearningManager.pause(abandonFocus = false)
                                                } else {
                                                    VoiceLearningManager.resume(context)
                                                }
                                            }
                                            .testTag(if (isPlaying) "voice_pause_btn" else "voice_play_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play or Resume",
                                            tint = Color.White,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }

                                    // Right half (exact mirror width of left half)
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Next sits at the exact same symmetric distance from Play/Pause as Previous
                                        IconButton(
                                            onClick = { VoiceLearningManager.next() },
                                            modifier = Modifier
                                                .padding(start = symmetricGap)
                                                .size(48.dp)
                                                .testTag("voice_next_btn")
                                        ) {
                                            Icon(
                                                Icons.Default.SkipNext,
                                                contentDescription = "Next Question or Section",
                                                tint = VoiceStudioPalette.InkPrimary,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                        // Stop sits cleanly to the right without affecting Play/Pause centering
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            IconButton(
                                                onClick = { VoiceLearningManager.stop() },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("voice_stop_btn")
                                            ) {
                                                Icon(
                                                    Icons.Default.StopCircle,
                                                    contentDescription = "Stop",
                                                    tint = Color(0xFFDC2626),
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Fine Navigation Controls: Replay Sentence, Replay Paragraph, Prev/Next Section
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AssistChip(
                                    onClick = { VoiceLearningManager.previousSegment() },
                                    label = { Text("Prev Line", fontSize = 11.sp) },
                                    leadingIcon = { Icon(Icons.Default.ChevronLeft, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                                AssistChip(
                                    onClick = { VoiceLearningManager.replayCurrentSegment() },
                                    label = { Text("Replay Line", fontSize = 11.sp) },
                                    leadingIcon = { Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                                AssistChip(
                                    onClick = { VoiceLearningManager.replayCurrentParagraph() },
                                    label = { Text("Replay Para", fontSize = 11.sp) },
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                                AssistChip(
                                    onClick = { VoiceLearningManager.nextSegment() },
                                    label = { Text("Next Line", fontSize = 11.sp) },
                                    trailingIcon = { Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }

                            // Quick Speed Pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Speed", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VoiceStudioPalette.InkSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { spd ->
                                        val sel = kotlin.math.abs(settings.speechSpeed - spd) < 0.05f
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (sel) VoiceStudioPalette.SkyAccent else Color(0xCCFFFFFF),
                                            border = BorderStroke(1.dp, if (sel) VoiceStudioPalette.SkyAccent else Color(0xFFCBD5E1)),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable {
                                                    VoiceLearningManager.updateSettings(context, settings.copy(speechSpeed = spd))
                                                }
                                        ) {
                                            Text(
                                                "${spd}x",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (sel) Color.White else VoiceStudioPalette.InkPrimary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val queueSection: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Up Next (${playbackState.queue.size})",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = VoiceStudioPalette.InkPrimary
                            )
                            TextButton(onClick = { showSyllabusSheet = true }) {
                                Text("Switch Lesson", fontSize = 12.sp, color = VoiceStudioPalette.LavenderAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                        playbackState.queue.forEachIndexed { idx, item ->
                            val isCurrent = idx == playbackState.currentIndex
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isCurrent) VoiceStudioPalette.Peach.copy(alpha = 0.85f) else Color(0xBFFFFFFF),
                                border = BorderStroke(
                                    if (isCurrent) 1.5.dp else 0.8.dp,
                                    if (isCurrent) VoiceStudioPalette.PeachAccent else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { VoiceLearningManager.jumpToItem(idx, autoPlay = true) }
                                    .testTag("queue_item_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(if (isCurrent) VoiceStudioPalette.PinkAccent else VoiceStudioPalette.Lavender),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isCurrent && playbackState.status == VoicePlaybackStatus.PLAYING) {
                                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        } else {
                                            Text("${idx + 1}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isCurrent) Color.White else VoiceStudioPalette.LavenderAccent)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.title,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = VoiceStudioPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.subtitle.isNotBlank()) {
                                            Text(
                                                item.subtitle,
                                                fontSize = 11.sp,
                                                color = VoiceStudioPalette.InkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (item.sourceUrl.isNotBlank() && VoiceContentExtractor.isTrustedUrl(item.sourceUrl)) {
                                        IconButton(
                                            onClick = {
                                                VoiceLearningManager.jumpToItem(idx, autoPlay = false)
                                                VoiceLearningManager.enrichCurrentItemWithUrl(context, item.sourceUrl)
                                            }
                                        ) {
                                            Icon(Icons.Default.CloudDownload, contentDescription = "Extract lesson URL", tint = VoiceStudioPalette.SkyAccent, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isWide) {
                    // Tablet / Desktop Split Studio Layout
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1.15f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            headerAndLanguageSection()
                            SynchronizedReadingCard(
                                segments = playbackState.activeSegments,
                                currentSegmentIndex = playbackState.currentSegmentIndex,
                                highlightPos = highlightPos,
                                settings = settings,
                                languageMode = settings.languageMode,
                                secondaryLanguageName = playbackState.secondaryLanguageName,
                                isWideLayout = true,
                                warningMessage = playbackState.warningMessage,
                                onSelectSegment = { VoiceLearningManager.jumpToSegment(it, autoPlay = true) }
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.95f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            heroDeckCard()
                            queueSection()
                            Spacer(modifier = Modifier.navigationBarsPadding())
                        }
                    }
                } else {
                    // Mobile Vertical Studio Layout
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        headerAndLanguageSection()
                        heroDeckCard()
                        SynchronizedReadingCard(
                            segments = playbackState.activeSegments,
                            currentSegmentIndex = playbackState.currentSegmentIndex,
                            highlightPos = highlightPos,
                            settings = settings,
                            languageMode = settings.languageMode,
                            secondaryLanguageName = playbackState.secondaryLanguageName,
                            isWideLayout = false,
                            warningMessage = playbackState.warningMessage,
                            onSelectSegment = { VoiceLearningManager.jumpToSegment(it, autoPlay = true) }
                        )
                        queueSection()
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        VoiceStudioSettingsSheet(
            settings = settings,
            availableVoices = playbackState.availableVoices,
            secondaryLanguageCode = playbackState.secondaryLanguageCode,
            secondaryLanguageName = playbackState.secondaryLanguageName,
            onUpdateSettings = { VoiceLearningManager.updateSettings(context, it) },
            onSelectVoice = { lang, name -> VoiceLearningManager.selectVoiceForLanguage(context, lang, name) },
            onPreviewVoice = { lang, name -> VoiceLearningManager.previewVoice(context, name, lang) },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showSyllabusSheet) {
        SyllabusVoicePickerSheet(
            subjects = subjects,
            onPickSubject = { subj -> VoiceLearningManager.startSubjectLesson(context, subj, activeAppId) },
            onPickUnit = { subj, unit -> VoiceLearningManager.startUnitLesson(context, subj, unit, activeAppId) },
            onPickTopic = { subj, unit, topic -> VoiceLearningManager.startTopicLesson(context, subj, unit, topic, activeAppId) },
            onDismiss = { showSyllabusSheet = false }
        )
    }
}

private fun buildDefaultWelcomeQueue(appName: String, secLangCode: String): List<VoiceQueueItem> {
    val segs = listOf(
        VoiceSpeechSegment("w_1", VoiceSegmentKind.MAIN_HEADING, "en", appName),
        VoiceSpeechSegment(
            "w_2",
            VoiceSegmentKind.PARAGRAPH,
            "en",
            "Welcome to the Learning Academy Voice Learning Studio. Tap the book icon above to listen to any Subject, Unit, Topic, or MCQ set with synchronized bilingual highlighting."
        )
    )
    return listOf(
        VoiceQueueItem(
            id = "welcome_voice",
            title = "Welcome to Voice Studio",
            subtitle = appName,
            textToSpeech = segs.joinToString(". ") { it.text },
            englishSegments = segs,
            secondaryLanguageCode = secLangCode
        )
    )
}
