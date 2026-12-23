package com.example.ui.screens.voice

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.voice.model.*
import kotlin.math.abs
import kotlin.math.sin

object VoiceStudioPalette {
    val Peach = Color(0xFFFFE4D6)
    val PeachAccent = Color(0xFFFB7185)
    val Mint = Color(0xFFD1FAE5)
    val MintAccent = Color(0xFF059669)
    val Lavender = Color(0xFFEDE9FE)
    val LavenderAccent = Color(0xFF7C3AED)
    val PastelPink = Color(0xFFFCE7F3)
    val PinkAccent = Color(0xFFDB2777)
    val SkyBlue = Color(0xFFE0F2FE)
    val SkyAccent = Color(0xFF0284C7)
    val InkPrimary = Color(0xFF1E1B4B)
    val InkSecondary = Color(0xFF475569)

    val BackgroundBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFFFECE0), // Soft Peach
            Color(0xFFFCE7F3), // Pastel Pink
            Color(0xFFEDE9FE), // Lavender
            Color(0xFFE0F2FE), // Sky Blue
            Color(0xFFDDFCE8)  // Mint Green
        )
    )

    val PlayButtonBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF7C3AED),
            Color(0xFFDB2777),
            Color(0xFFFB923C)
        )
    )

    val ActiveCardBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xEFFFFFFF),
            Color(0xE6F5F3FF),
            Color(0xE6E0F2FE)
        )
    )

    val HighlightSwatches: List<Pair<String, Long>> = listOf(
        "Sunbeam" to 0xFFFEF08A,
        "Mint Glow" to 0xFFBBF7D0,
        "Sky Tint" to 0xFFBAE6FD,
        "Rose Petal" to 0xFFFBCFE8,
        "Lavender" to 0xFFDDD6FE
    )
}

@Composable
fun AnimatedVoiceVisualizer(
    isPlaying: Boolean,
    speechSpeed: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "voice_visualizer")
    val durationMs = (1150f / speechSpeed.coerceIn(0.6f, 2.0f)).toInt().coerceIn(450, 1800)
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val barColors = remember {
        listOf(
            Color(0xFFFB923C), Color(0xFFFB7185), Color(0xFFEC4899),
            Color(0xFFA855F7), Color(0xFF7C3AED), Color(0xFF38BDF8),
            Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFF34D399)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
    ) {
        val barCount = 24
        val gap = 5.dp.toPx()
        val totalGap = gap * (barCount - 1)
        val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(3.dp.toPx())
        val midY = size.height / 2f

        for (i in 0 until barCount) {
            val wave = if (isPlaying) {
                val offset = i * 0.52f
                0.22f + 0.78f * abs(sin(phase + offset) * (0.65f + 0.35f * sin(phase * 1.4f - i * 0.3f)))
            } else {
                0.16f + 0.08f * abs(sin(i * 0.7f))
            }
            val barH = (size.height * wave.coerceIn(0.14f, 0.96f))
            val left = i * (barWidth + gap)
            val top = midY - barH / 2f
            val color = barColors[i % barColors.size].copy(alpha = if (isPlaying) 0.92f else 0.42f)

            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun SynchronizedReadingCard(
    segments: List<VoiceSpeechSegment>,
    currentSegmentIndex: Int,
    highlightPos: VoiceHighlightPosition,
    settings: VoiceStudioSettings,
    languageMode: VoiceLanguageMode,
    secondaryLanguageName: String,
    isWideLayout: Boolean,
    warningMessage: String?,
    onSelectSegment: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val highlightBg = Color(settings.highlightColorHex)
    val highlightFg = Color(settings.highlightTextColorHex)

    LaunchedEffect(currentSegmentIndex, segments.size) {
        if (segments.isNotEmpty() && currentSegmentIndex in segments.indices) {
            listState.animateScrollToItem(currentSegmentIndex)
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xCCFFFFFF),
        border = BorderStroke(1.2.dp, Color(0x99FFFFFF)),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Subtitles,
                        contentDescription = null,
                        tint = VoiceStudioPalette.LavenderAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Live Synchronized Script",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = VoiceStudioPalette.InkPrimary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = VoiceStudioPalette.SkyBlue
                ) {
                    Text(
                        text = "${settings.highlightingMode.label} Highlight",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VoiceStudioPalette.SkyAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (!warningMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
                        Text(warningMessage, fontSize = 11.5.sp, color = Color(0xFF92400E), lineHeight = 15.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (segments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (languageMode == VoiceLanguageMode.SECOND_LANGUAGE_ONLY) {
                            "Verified $secondaryLanguageName translation is not yet available for this lesson."
                        } else {
                            "Select a Subject, Unit, Topic, or Lesson to start listening."
                        },
                        fontSize = 13.5.sp,
                        color = VoiceStudioPalette.InkSecondary
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = if (isWideLayout) 360.dp else 250.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(segments, key = { idx, seg -> "${idx}_${seg.id}" }) { index, seg ->
                        val isActive = index == currentSegmentIndex
                        val containerBg by animateColorAsState(
                            targetValue = when {
                                isActive && seg.isTranslatedPass -> VoiceStudioPalette.Mint.copy(alpha = 0.72f)
                                isActive -> highlightBg.copy(alpha = 0.42f)
                                seg.isTranslatedPass -> VoiceStudioPalette.Mint.copy(alpha = 0.25f)
                                else -> Color(0x88FFFFFF)
                            },
                            animationSpec = tween(220),
                            label = "seg_bg"
                        )
                        val borderColor by animateColorAsState(
                            targetValue = when {
                                isActive && seg.isTranslatedPass -> VoiceStudioPalette.MintAccent
                                isActive -> VoiceStudioPalette.LavenderAccent
                                else -> Color(0xFFE2E8F0)
                            },
                            animationSpec = tween(220),
                            label = "seg_border"
                        )

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = containerBg,
                            border = BorderStroke(if (isActive) 1.5.dp else 0.8.dp, borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSegment(index) }
                                .testTag("voice_seg_$index")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val badgeColor = if (seg.isTranslatedPass) VoiceStudioPalette.MintAccent else VoiceStudioPalette.LavenderAccent
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = badgeColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "${seg.languageCode.uppercase()} • ${segmentKindLabel(seg.kind)}",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (isActive && highlightPos.isSpeaking) {
                                        Icon(
                                            imageVector = Icons.Default.GraphicEq,
                                            contentDescription = "Currently speaking",
                                            tint = badgeColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))

                                val fontSize = when (seg.kind) {
                                    VoiceSegmentKind.MAIN_HEADING -> 16.5.sp
                                    VoiceSegmentKind.SECTION_HEADING -> 15.sp
                                    VoiceSegmentKind.SUBHEADING -> 14.5.sp
                                    else -> 14.sp
                                }
                                val fontWeight = when {
                                    seg.kind.isHeading || seg.kind == VoiceSegmentKind.CORRECT_ANSWER -> FontWeight.Bold
                                    isActive -> FontWeight.SemiBold
                                    else -> FontWeight.Normal
                                }

                                val annotatedText = remember(
                                    seg.text,
                                    isActive,
                                    settings.highlightingMode,
                                    highlightPos.charStart,
                                    highlightPos.charEnd,
                                    highlightPos.isSpeaking,
                                    highlightBg,
                                    highlightFg
                                ) {
                                    buildAnnotatedString {
                                        if (!isActive || !highlightPos.isSpeaking) {
                                            append(seg.text)
                                        } else when (settings.highlightingMode) {
                                            HighlightingMode.WORD_BY_WORD -> {
                                                val s = highlightPos.charStart.coerceIn(0, seg.text.length)
                                                val e = highlightPos.charEnd.coerceIn(s, seg.text.length)
                                                if (s < e) {
                                                    append(seg.text.substring(0, s))
                                                    withStyle(SpanStyle(background = highlightBg, color = highlightFg, fontWeight = FontWeight.ExtraBold)) {
                                                        append(seg.text.substring(s, e))
                                                    }
                                                    append(seg.text.substring(e))
                                                } else {
                                                    withStyle(SpanStyle(background = highlightBg.copy(alpha = 0.7f), color = highlightFg)) {
                                                        append(seg.text)
                                                    }
                                                }
                                            }
                                            HighlightingMode.SENTENCE_BY_SENTENCE,
                                            HighlightingMode.LINE_BY_LINE,
                                            HighlightingMode.PARAGRAPH_BY_PARAGRAPH -> {
                                                withStyle(SpanStyle(background = highlightBg.copy(alpha = 0.75f), color = highlightFg)) {
                                                    append(seg.text)
                                                }
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = annotatedText,
                                    fontSize = fontSize,
                                    fontWeight = fontWeight,
                                    lineHeight = (fontSize.value + 7f).sp,
                                    color = VoiceStudioPalette.InkPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun segmentKindLabel(kind: VoiceSegmentKind): String = when (kind) {
    VoiceSegmentKind.MAIN_HEADING -> "Heading"
    VoiceSegmentKind.SECTION_HEADING -> "Section"
    VoiceSegmentKind.SUBHEADING -> "Subheading"
    VoiceSegmentKind.PARAGRAPH -> "Lesson"
    VoiceSegmentKind.KEY_POINT -> "Key Point"
    VoiceSegmentKind.QUESTION -> "Question"
    VoiceSegmentKind.OPTION_A -> "Option A"
    VoiceSegmentKind.OPTION_B -> "Option B"
    VoiceSegmentKind.OPTION_C -> "Option C"
    VoiceSegmentKind.OPTION_D -> "Option D"
    VoiceSegmentKind.CORRECT_ANSWER -> "Correct"
    VoiceSegmentKind.EXPLANATION -> "Explanation"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceStudioSettingsSheet(
    settings: VoiceStudioSettings,
    availableVoices: List<VoiceOptionInfo>,
    secondaryLanguageCode: String,
    secondaryLanguageName: String,
    onUpdateSettings: (VoiceStudioSettings) -> Unit,
    onSelectVoice: (langCode: String, voiceName: String) -> Unit,
    onPreviewVoice: (langCode: String, voiceName: String) -> Unit,
    onDismiss: () -> Unit
) {
    var voiceLangTab by remember { mutableStateOf("en") }
    var genderFilter by remember { mutableStateOf(VoiceGenderFilter.ALL) }

    val filteredVoices = remember(availableVoices, voiceLangTab, genderFilter) {
        availableVoices.filter { v ->
            v.languageCode.equals(voiceLangTab, ignoreCase = true) &&
                (genderFilter == VoiceGenderFilter.ALL || v.gender == genderFilter || v.gender == VoiceGenderFilter.ALL)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFFDF8FF),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Voice & Reading Studio",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = VoiceStudioPalette.InkPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close settings", tint = VoiceStudioPalette.InkSecondary)
                    }
                }
            }

            // Speed & Pitch Sliders
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = VoiceStudioPalette.Peach.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, Color(0xFFFED7AA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Speech Speed: ${"%.2f".format(settings.speechSpeed)}x",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = VoiceStudioPalette.InkPrimary
                        )
                        Slider(
                            value = settings.speechSpeed,
                            onValueChange = { onUpdateSettings(settings.copy(speechSpeed = it)) },
                            valueRange = 0.7f..1.8f,
                            steps = 10,
                            modifier = Modifier.testTag("voice_speed_slider")
                        )
                        Text(
                            "Voice Pitch: ${"%.2f".format(settings.pitch)}x",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = VoiceStudioPalette.InkPrimary
                        )
                        Slider(
                            value = settings.pitch,
                            onValueChange = { onUpdateSettings(settings.copy(pitch = it)) },
                            valueRange = 0.75f..1.35f,
                            steps = 5,
                            modifier = Modifier.testTag("voice_pitch_slider")
                        )
                    }
                }
            }

            // Highlighting Mode & Colors
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = VoiceStudioPalette.SkyBlue.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Highlight Mode", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = VoiceStudioPalette.InkPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HighlightingMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.highlightingMode == mode,
                                    onClick = { onUpdateSettings(settings.copy(highlightingMode = mode)) },
                                    label = { Text(mode.label, fontSize = 12.sp) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }

                        Text("Highlight Color", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = VoiceStudioPalette.InkPrimary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VoiceStudioPalette.HighlightSwatches.forEach { (label, hex) ->
                                val selected = settings.highlightColorHex == hex
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) VoiceStudioPalette.LavenderAccent else Color(0xFF94A3B8),
                                            shape = CircleShape
                                        )
                                        .clickable { onUpdateSettings(settings.copy(highlightColorHex = hex)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(Icons.Default.Check, contentDescription = label, tint = VoiceStudioPalette.InkPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Continuous & Headphone Toggles
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = VoiceStudioPalette.Mint.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Continuous Auto-Next", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = VoiceStudioPalette.InkPrimary)
                                Text("Automatically read the next section or question", fontSize = 11.sp, color = VoiceStudioPalette.InkSecondary)
                            }
                            Switch(
                                checked = settings.autoProceedContinuous,
                                onCheckedChange = { onUpdateSettings(settings.copy(autoProceedContinuous = it)) }
                            )
                        }
                        HorizontalDivider(color = Color(0xFFD1FAE5))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pause on Headphone Disconnect", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = VoiceStudioPalette.InkPrimary)
                                Text("Auto-pause if Bluetooth or wired headset disconnects", fontSize = 11.sp, color = VoiceStudioPalette.InkSecondary)
                            }
                            Switch(
                                checked = settings.pauseOnHeadphoneDisconnect,
                                onCheckedChange = { onUpdateSettings(settings.copy(pauseOnHeadphoneDisconnect = it)) }
                            )
                        }
                    }
                }
            }

            // Indian Voices Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select Indian Voices", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = VoiceStudioPalette.InkPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = voiceLangTab == "en",
                            onClick = { voiceLangTab = "en" },
                            label = { Text("Indian English") },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        FilterChip(
                            selected = voiceLangTab == secondaryLanguageCode,
                            onClick = { voiceLangTab = secondaryLanguageCode },
                            label = { Text(secondaryLanguageName) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceGenderFilter.entries.forEach { gf ->
                            FilterChip(
                                selected = genderFilter == gf,
                                onClick = { genderFilter = gf },
                                label = { Text(gf.label, fontSize = 12.sp) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }

            if (filteredVoices.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = VoiceStudioPalette.Lavender.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No specific device voices listed for this filter. Android will automatically use the best available system voice for this language.",
                            fontSize = 12.sp,
                            color = VoiceStudioPalette.InkSecondary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                val voiceThemes = listOf(
                    Triple(Color(0xFFEEF2FF), Color(0xFFC7D2FE), Color(0xFF4F46E5)), // Soft Indigo
                    Triple(Color(0xFFECFDF5), Color(0xFFA7F3D0), Color(0xFF059669)), // Emerald Mint
                    Triple(Color(0xFFFFFBEB), Color(0xFFFDE68A), Color(0xFFD97706)), // Warm Amber
                    Triple(Color(0xFFFFF1F2), Color(0xFFFECDD3), Color(0xFFE11D48)), // Rose Coral
                    Triple(Color(0xFFF0F9FF), Color(0xFFBAE6FD), Color(0xFF0284C7)), // Sky Blue
                    Triple(Color(0xFFF5F3FF), Color(0xFFDDD6FE), Color(0xFF7C3AED)), // Royal Violet
                    Triple(Color(0xFFF0FDFA), Color(0xFF99F6E4), Color(0xFF0D9488)), // Teal Aqua
                    Triple(Color(0xFFFDF4FF), Color(0xFFF5D0FE), Color(0xFFC084FC))  // Soft Magenta
                )
                itemsIndexed(filteredVoices.take(20), key = { _, v -> v.name }) { index, voice ->
                    val isSelected = settings.selectedVoiceByLang[voice.languageCode] == voice.name
                    val themePair = voiceThemes[index % voiceThemes.size]
                    val cardBg = if (isSelected) themePair.first else Color.White
                    val cardBorder = if (isSelected) themePair.third else themePair.second
                    val accentCol = themePair.third

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardBg,
                        tonalElevation = if (isSelected) 3.dp else 1.dp,
                        shadowElevation = if (isSelected) 4.dp else 1.dp,
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.2.dp,
                            color = cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectVoice(voice.languageCode, voice.name) }
                            .testTag("voice_item_${voice.name.replace(' ', '_')}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (isSelected) {
                                        Surface(
                                            shape = CircleShape,
                                            color = accentCol,
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = "Active voice",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        voice.displayName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = VoiceStudioPalette.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(shape = RoundedCornerShape(6.dp), color = cardBorder.copy(alpha = 0.3f)) {
                                        Text(
                                            voice.qualityBadge,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = accentCol,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "${voice.localeTag} • ${if (voice.isNetworkRequired) "Cloud Natural" else "Offline Ready"}",
                                    fontSize = 11.sp,
                                    color = VoiceStudioPalette.InkSecondary
                                )
                            }
                            TextButton(
                                onClick = { onPreviewVoice(voice.languageCode, voice.name) },
                                colors = ButtonDefaults.textButtonColors(contentColor = accentCol),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Preview voice", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Preview", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyllabusVoicePickerSheet(
    subjects: List<Subject>,
    onPickSubject: (Subject) -> Unit,
    onPickUnit: (Subject, UnitModel) -> Unit,
    onPickTopic: (Subject, UnitModel, TopicModel) -> Unit,
    onDismiss: () -> Unit
) {
    var expandedSubjectId by remember { mutableStateOf<String?>(null) }
    var expandedUnitId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFFDFBFF),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Text(
                    "Listen to Subjects, Units & Topics",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = VoiceStudioPalette.InkPrimary
                )
                Text(
                    "Automatically extracts educational headings, lessons & MCQs",
                    fontSize = 12.sp,
                    color = VoiceStudioPalette.InkSecondary
                )
            }
            if (subjects.isEmpty()) {
                item {
                    Text(
                        "No subjects loaded yet for this exam app.",
                        fontSize = 13.sp,
                        color = VoiceStudioPalette.InkSecondary,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                }
            } else {
                items(subjects, key = { it.id }) { subject ->
                    val isExpanded = expandedSubjectId == subject.id
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isExpanded) VoiceStudioPalette.Lavender.copy(alpha = 0.55f) else Color.White,
                        border = BorderStroke(1.dp, if (isExpanded) VoiceStudioPalette.LavenderAccent else Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedSubjectId = if (isExpanded) null else subject.id
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(subject.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = VoiceStudioPalette.InkPrimary)
                                    Text("${subject.units.size} units", fontSize = 11.5.sp, color = VoiceStudioPalette.InkSecondary)
                                }
                                TextButton(onClick = { onPickSubject(subject); onDismiss() }) {
                                    Icon(Icons.Default.Headphones, contentDescription = "Listen to ${subject.name}", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Listen", fontSize = 12.sp)
                                }
                            }
                            if (isExpanded) {
                                Spacer(modifier = Modifier.height(6.dp))
                                subject.units.sortedBy { it.displayOrder }.forEach { unit ->
                                    val unitExp = expandedUnitId == unit.id
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = VoiceStudioPalette.SkyBlue.copy(alpha = 0.5f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { expandedUnitId = if (unitExp) null else unit.id },
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    unit.name,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.5.sp,
                                                    color = VoiceStudioPalette.InkPrimary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(onClick = { onPickUnit(subject, unit); onDismiss() }) {
                                                    Text("Play Unit", fontSize = 11.sp)
                                                }
                                            }
                                            if (unitExp) {
                                                unit.topics.sortedBy { it.displayOrder }.forEach { topic ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable { onPickTopic(subject, unit, topic); onDismiss() }
                                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            "• ${topic.name}",
                                                            fontSize = 12.sp,
                                                            color = VoiceStudioPalette.InkPrimary,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Icon(Icons.Default.PlayCircle, contentDescription = "Play ${topic.name}", tint = VoiceStudioPalette.LavenderAccent, modifier = Modifier.size(20.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
