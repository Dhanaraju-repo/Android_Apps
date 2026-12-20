package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.SupportedLanguage
import com.example.voice.model.VoiceConstants
import com.example.voice.model.VoicePlaybackState
import com.example.voice.model.VoicePlaybackStatus
import com.example.voice.model.VoiceRecognitionStatus
import kotlin.math.PI
import kotlin.math.sin

object VoicePastelColors {
    val ScreenGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFF3EEFE), // Soft Lavender
            Color(0xFFFFF1F6), // Blush Rose
            Color(0xFFECFDF5), // Fresh Mint
            Color(0xFFE0F2FE)  // Sky Whisper
        )
    )
    val HeroGradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFFEDE9FE),
            Color(0xFFFCE7F3),
            Color(0xFFFFEDD5)
        )
    )
    val MintCardBrush = Brush.linearGradient(listOf(Color(0xFFECFDF5), Color(0xFFD1FAE5)))
    val LavenderCardBrush = Brush.linearGradient(listOf(Color(0xFFF5F3FF), Color(0xFFEDE9FE)))
    val PeachCardBrush = Brush.linearGradient(listOf(Color(0xFFFFF7ED), Color(0xFFFFEDD5)))
    val PinkCardBrush = Brush.linearGradient(listOf(Color(0xFFFDF2F8), Color(0xFFFCE7F3)))
    val SkyCardBrush = Brush.linearGradient(listOf(Color(0xFFF0F9FF), Color(0xFFE0F2FE)))

    val InkPrimary = Color(0xFF1E1B4B)
    val InkSecondary = Color(0xFF475569)
    val MintAccent = Color(0xFF059669)
    val LavenderAccent = Color(0xFF7C3AED)
    val PeachAccent = Color(0xFFEA580C)
    val PinkAccent = Color(0xFFDB2777)
    val SkyAccent = Color(0xFF0284C7)
    val PastelBorder = Color(0xFFE2E8F0)
}

@Composable
fun AnimatedVoiceMicOrb(
    isListening: Boolean,
    normalizedLevel: Float,
    accentColor: Color = VoicePastelColors.LavenderAccent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = if (isListening) stringResource(R.string.voice_listening_now) else stringResource(R.string.voice_tap_to_speak)
) {
    val transition = rememberInfiniteTransition(label = "mic_pulse")
    val pulse by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isListening) 1.18f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening) 700 else 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val activeScale = pulse + (if (isListening) normalizedLevel * 0.14f else 0f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(96.dp)
        ) {
            // Outer pastel soundwave aura
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = (size.minDimension / 2f) * (if (isListening) 0.96f else 0.80f)
                drawCircle(
                    color = accentColor.copy(alpha = if (isListening) 0.18f else 0.08f),
                    radius = radius
                )
                drawCircle(
                    color = accentColor.copy(alpha = if (isListening) 0.45f else 0.18f),
                    radius = radius * 0.82f,
                    style = Stroke(width = if (isListening) 3.dp.toPx() else 1.5.dp.toPx())
                )
            }
            Surface(
                onClick = onClick,
                shape = CircleShape,
                color = if (isListening) VoicePastelColors.PinkAccent else accentColor,
                shadowElevation = if (isListening) 10.dp else 5.dp,
                modifier = Modifier
                    .size(64.dp)
                    .scale(activeScale)
                    .testTag("voice_mic_orb_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.Mic,
                        contentDescription = label,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (isListening) VoicePastelColors.PinkAccent else VoicePastelColors.InkPrimary
        )
    }
}

@Composable
fun VoiceWaveformVisualizer(
    isActive: Boolean,
    normalizedLevel: Float,
    modifier: Modifier = Modifier,
    barColor: Color = VoicePastelColors.LavenderAccent
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .testTag("voice_waveform_visualizer")
    ) {
        val barCount = 18
        val spacing = size.width / (barCount * 2f)
        val barWidth = spacing.coerceAtLeast(4f)
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val waveVal = if (isActive) {
                val amp = 0.35f + (normalizedLevel.coerceIn(0.15f, 1f) * 0.65f)
                (0.25f + 0.75f * kotlin.math.abs(sin(phase + i * 0.45f)) * amp)
            } else {
                0.18f
            }
            val barH = (size.height * waveVal).coerceIn(6f, size.height)
            val x = i * (size.width / barCount) + (spacing * 0.4f)
            drawRoundRect(
                color = barColor.copy(alpha = if (isActive) 0.85f else 0.32f),
                topLeft = Offset(x, centerY - barH / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun TwoLanguageVoicePillSwitcher(
    permittedLanguages: List<SupportedLanguage>,
    selectedLanguageCode: String,
    onSelectLanguage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFFFFFF).copy(alpha = 0.90f),
        border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
        modifier = modifier.testTag("voice_two_language_switcher")
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Translate,
                contentDescription = "Voice Language",
                tint = VoicePastelColors.LavenderAccent,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .size(16.dp)
            )
            permittedLanguages.forEach { lang ->
                val selected = lang.code.equals(selectedLanguageCode, ignoreCase = true)
                Surface(
                    onClick = { onSelectLanguage(lang.code) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) VoicePastelColors.LavenderAccent else Color.Transparent,
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("voice_lang_chip_${lang.code}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = "${lang.englishName} • ${lang.nativeLabel}",
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else VoicePastelColors.InkPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SpeechSpeedSelectorRow(
    selectedSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .testTag("voice_speed_selector_row"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VoiceConstants.SUPPORTED_SPEEDS.forEach { speed ->
            val selected = kotlin.math.abs(selectedSpeed - speed) < 0.05f
            Surface(
                onClick = { onSpeedSelected(speed) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) VoicePastelColors.MintAccent else Color.White.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, if (selected) VoicePastelColors.MintAccent else Color(0xFFBAE6FD)),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("voice_speed_${VoiceConstants.formatSpeedLabel(speed)}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = VoiceConstants.formatSpeedLabel(speed),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.White else VoicePastelColors.InkPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceOfflineOnlineBadge(
    isOffline: Boolean,
    isOfflineContentReady: Boolean = true,
    modifier: Modifier = Modifier
) {
    val bg = when {
        !isOffline -> Color(0xFFDCFCE7)
        isOfflineContentReady -> Color(0xFFE0F2FE)
        else -> Color(0xFFFEF3C7)
    }
    val fg = when {
        !isOffline -> Color(0xFF047857)
        isOfflineContentReady -> Color(0xFF0369A1)
        else -> Color(0xFFB45309)
    }
    val label = when {
        !isOffline -> stringResource(R.string.voice_online_badge)
        isOfflineContentReady -> stringResource(R.string.voice_offline_badge)
        else -> "Offline • Cache Limited"
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = modifier.testTag("voice_network_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (isOffline) Icons.Default.CloudOff else Icons.Default.CloudDone,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}

@Composable
fun MicrophonePermissionBanner(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFFF7ED),
        border = BorderStroke(1.dp, Color(0xFFFED7AA)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_mic_permission_banner")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(shape = CircleShape, color = Color(0xFFFFEDD5), modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = VoicePastelColors.PeachAccent
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.voice_permission_mic_title),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = VoicePastelColors.InkPrimary
                )
                Text(
                    text = stringResource(R.string.voice_permission_mic_desc),
                    fontSize = 12.sp,
                    color = VoicePastelColors.InkSecondary,
                    lineHeight = 16.sp
                )
            }
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(containerColor = VoicePastelColors.PeachAccent),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("voice_grant_mic_button")
            ) {
                Text(stringResource(R.string.voice_permission_grant), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Persistent compact Mini Audio Player shown on Home & Voice screens whenever playback is active/paused.
 */
@Composable
fun VoiceMiniPlayerBar(
    playbackState: VoicePlaybackState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = playbackState.queue.isNotEmpty() &&
        playbackState.status != VoicePlaybackStatus.IDLE
    AnimatedVisibility(visible = visible, modifier = modifier) {
        Surface(
            onClick = onExpand,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(VoicePastelColors.HeroGradient)
                .testTag("voice_mini_player_bar")
        ) {
            Column(modifier = Modifier.background(VoicePastelColors.HeroGradient)) {
                LinearProgressIndicator(
                    progress = { playbackState.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = VoicePastelColors.LavenderAccent,
                    trackColor = Color.White.copy(alpha = 0.55f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = VoicePastelColors.LavenderAccent.copy(alpha = 0.14f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = "Active Voice Playback",
                                tint = VoicePastelColors.LavenderAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playbackState.activeTitle.ifBlank { playbackState.activeModule.title },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = VoicePastelColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${VoiceConstants.formatSpeedLabel(playbackState.speechSpeed)} • ${playbackState.activeSubtitle}",
                            fontSize = 11.5.sp,
                            color = VoicePastelColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onPlayPause,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_play_pause")
                    ) {
                        Icon(
                            imageVector = if (playbackState.status == VoicePlaybackStatus.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playbackState.status == VoicePlaybackStatus.PLAYING) "Pause audio" else "Resume audio",
                            tint = VoicePastelColors.LavenderAccent
                        )
                    }
                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_next")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next track",
                            tint = VoicePastelColors.InkPrimary
                        )
                    }
                    IconButton(
                        onClick = onStop,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_stop")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop audio",
                            tint = VoicePastelColors.PinkAccent
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Open Voice Studio",
                        tint = VoicePastelColors.InkSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun VoicePlayerTransportCard(
    playbackState: VoicePlaybackState,
    recognitionStatus: VoiceRecognitionStatus,
    recognitionLevel: Float,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    onStop: () -> Unit,
    onSpeedSelected: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_player_transport_card")
    ) {
        Column(
            modifier = Modifier
                .background(VoicePastelColors.LavenderCardBrush)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playbackState.activeTitle.ifBlank { playbackState.activeModule.title },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = VoicePastelColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = playbackState.activeSubtitle.ifBlank { "Select a lesson, Voice MCQ, or AI Tutor below" },
                        fontSize = 12.sp,
                        color = VoicePastelColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (playbackState.queue.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(10.dp), color = Color.White.copy(alpha = 0.85f)) {
                        Text(
                            text = "${playbackState.currentIndex + 1}/${playbackState.queue.size}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = VoicePastelColors.LavenderAccent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (playbackState.activeSpokenPreview.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = playbackState.activeSpokenPreview,
                        fontSize = 12.5.sp,
                        color = VoicePastelColors.InkPrimary,
                        lineHeight = 18.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            VoiceWaveformVisualizer(
                isActive = playbackState.status == VoicePlaybackStatus.PLAYING || recognitionStatus == VoiceRecognitionStatus.LISTENING,
                normalizedLevel = if (recognitionStatus == VoiceRecognitionStatus.LISTENING) recognitionLevel else 0.7f
            )

            LinearProgressIndicator(
                progress = { playbackState.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = VoicePastelColors.LavenderAccent,
                trackColor = Color.White.copy(alpha = 0.7f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.size(48.dp).testTag("voice_btn_prev")
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = VoicePastelColors.InkPrimary)
                }
                IconButton(
                    onClick = onRepeat,
                    modifier = Modifier.size(48.dp).testTag("voice_btn_repeat")
                ) {
                    Icon(Icons.Default.Replay, contentDescription = "Repeat", tint = VoicePastelColors.SkyAccent)
                }
                Surface(
                    onClick = onPlayPause,
                    shape = CircleShape,
                    color = VoicePastelColors.LavenderAccent,
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(56.dp).testTag("voice_btn_play_pause")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (playbackState.status == VoicePlaybackStatus.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playbackState.status == VoicePlaybackStatus.PLAYING) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(48.dp).testTag("voice_btn_next")
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = VoicePastelColors.InkPrimary)
                }
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.size(48.dp).testTag("voice_btn_stop")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop", tint = VoicePastelColors.PinkAccent)
                }
            }

            SpeechSpeedSelectorRow(
                selectedSpeed = playbackState.speechSpeed,
                onSpeedSelected = onSpeedSelected
            )
        }
    }
}
