package com.example.ui.screens.voice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.Subject
import com.example.ui.components.AnimatedVoiceMicOrb
import com.example.ui.components.VoicePastelColors
import com.example.voice.VoiceLanguageManager
import com.example.voice.VoiceLearningManager
import com.example.voice.model.VoiceRecognitionStatus
import com.example.voice.model.VoiceRecognitionUiState
import com.example.voice.model.VoiceHighlightPosition
import com.example.voice.model.VoiceStudioSettings
import com.example.voice.model.VoiceTutorMessage

@Composable
fun AudioLessonsPane(
    appId: String,
    subjects: List<Subject>,
    hasAccess: (String) -> Boolean,
    onStartSubjectAudio: (Subject) -> Unit,
    onShowUpgrade: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Subjects & Study Modules",
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = VoicePastelColors.InkPrimary
        )
        if (subjects.isEmpty()) {
            PastelEmptyHint("No syllabus subjects loaded yet for this exam.")
        } else {
            subjects.forEachIndexed { idx, subj ->
                val accessible = hasAccess(subj.id)
                val unitCount = subj.units.size
                val topicCount = subj.units.sumOf { it.topics.size }
                val cardBrush = when (idx % 4) {
                    0 -> VoicePastelColors.MintCardBrush
                    1 -> VoicePastelColors.LavenderCardBrush
                    2 -> VoicePastelColors.PeachCardBrush
                    else -> VoicePastelColors.SkyCardBrush
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_lesson_subject_${subj.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .background(cardBrush)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = subj.name,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = VoicePastelColors.InkPrimary,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (accessible) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                                ) {
                                    Text(
                                        text = if (accessible) "Unlocked" else "Pro",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (accessible) Color(0xFF047857) else Color(0xFFB45309),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "$unitCount Units • $topicCount Topics • Notes, PDFs & MCQs",
                                fontSize = 12.sp,
                                color = VoicePastelColors.InkSecondary
                            )
                        }
                        Button(
                            onClick = { if (accessible) onStartSubjectAudio(subj) else onShowUpgrade() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (accessible) VoicePastelColors.MintAccent else VoicePastelColors.PeachAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_listen_subject_${subj.id}")
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (accessible) "Listen" else "Unlock", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceMcqPracticePane(
    state: VoiceLearningManager.VoiceMcqUiState,
    recognitionState: VoiceRecognitionUiState,
    languageCode: String,
    spokenText: String,
    highlightPosition: VoiceHighlightPosition,
    highlightSettings: VoiceStudioSettings,
    hasMicPermission: Boolean,
    onRequestMic: () -> Unit,
    onReadQuestion: () -> Unit,
    onReadOptions: () -> Unit,
    onSpeakAnswer: () -> Unit,
    onSelectManualOption: (String) -> Unit,
    onConfirmAnswer: () -> Unit,
    onCancelPending: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onAskTutorAboutQuestion: () -> Unit
) {
    val q = state.currentQuestion
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (q == null) {
            PastelEmptyHint("Select a subject or load questions to practice MCQs by voice.")
            return
        }

        val speakLang = VoiceLanguageManager.resolveSpeakableQuestionLanguage(q, q.appId, languageCode)
        val loc = if (speakLang != "en") q.getLocalizedContent(speakLang) else null
        val displayQ = loc?.question?.takeIf { it.isNotBlank() } ?: q.questionText
        val displayOptions = loc?.options?.takeIf { it.isNotEmpty() } ?: q.options

        Surface(
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
            modifier = Modifier.fillMaxWidth().testTag("voice_mcq_card")
        ) {
            Column(
                modifier = Modifier
                    .background(VoicePastelColors.PinkCardBrush)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Voice Question ${state.currentIndex + 1} / ${state.questions.size}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = VoicePastelColors.PinkAccent
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onReadQuestion,
                            modifier = Modifier.height(48.dp).testTag("voice_mcq_read_question")
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Read Q", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onReadOptions,
                            modifier = Modifier.height(48.dp).testTag("voice_mcq_read_options")
                        ) {
                            Text("Options", fontSize = 12.sp)
                        }
                    }
                }

                Text(
                    text = highlightedMcqText(displayQ, spokenText, highlightPosition, highlightSettings),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = VoicePastelColors.InkPrimary,
                    lineHeight = 22.sp
                )

                listOf("A", "B", "C", "D").forEach { key ->
                    val text = displayOptions[key] ?: return@forEach
                    val isSubmitted = state.submittedAnswers[q.id]
                    val isPending = state.pendingSpokenOption.equals(key, ignoreCase = true)
                    val isCorrect = state.isCurrentSubmitted && q.correctOption.equals(key, ignoreCase = true)
                    val isWrongPicked = state.isCurrentSubmitted && isSubmitted.equals(key, ignoreCase = true) && !isCorrect

                    val bg = when {
                        isCorrect -> Color(0xFFD1FAE5)
                        isWrongPicked -> Color(0xFFFEE2E2)
                        isPending -> Color(0xFFEDE9FE)
                        else -> Color.White.copy(alpha = 0.88f)
                    }
                    val border = when {
                        isCorrect -> Color(0xFF059669)
                        isWrongPicked -> Color(0xFFDC2626)
                        isPending -> VoicePastelColors.LavenderAccent
                        else -> Color(0xFFE2E8F0)
                    }
                    Surface(
                        onClick = { onSelectManualOption(key) },
                        shape = RoundedCornerShape(14.dp),
                        color = bg,
                        border = BorderStroke(1.5.dp, border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_mcq_option_$key")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = border.copy(alpha = 0.16f),
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(key, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = VoicePastelColors.InkPrimary)
                                }
                            }
                            Text(
                                text = highlightedMcqText(text, spokenText, highlightPosition, highlightSettings),
                                fontSize = 13.5.sp,
                                color = VoicePastelColors.InkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Recognized Transcript & Explicit Confirmation Gate
                if (state.pendingSpokenOption != null && !state.isCurrentSubmitted) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF5F3FF),
                        border = BorderStroke(1.5.dp, VoicePastelColors.LavenderAccent),
                        modifier = Modifier.fillMaxWidth().testTag("voice_mcq_confirm_banner")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Recognized: Option ${state.pendingSpokenOption} (\"${state.pendingRecognizedTranscript}\")",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = VoicePastelColors.InkPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onConfirmAnswer,
                                    colors = ButtonDefaults.buttonColors(containerColor = VoicePastelColors.MintAccent),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("voice_mcq_confirm_submit")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.voice_confirm_answer), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                }
                                OutlinedButton(
                                    onClick = onCancelPending,
                                    modifier = Modifier.height(48.dp).testTag("voice_mcq_cancel_pending")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Cancel selection", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                state.ambiguityPrompt?.let { warn ->
                    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFFFFBEB), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = warn,
                            fontSize = 12.sp,
                            color = Color(0xFF92400E),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (state.showExplanation) {
                    val exp = (loc?.explanation?.takeIf { it.isNotBlank() } ?: q.explanation.orEmpty())
                    if (exp.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFECFDF5), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = highlightedMcqText(
                                    "Explanation: $exp",
                                    spokenText,
                                    highlightPosition,
                                    highlightSettings
                                ),
                                fontSize = 13.sp,
                                color = Color(0xFF065F46),
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = onPrevious, enabled = state.currentIndex > 0, modifier = Modifier.height(48.dp)) {
                        Text("Previous")
                    }
                    AnimatedVoiceMicOrb(
                        isListening = recognitionState.status == VoiceRecognitionStatus.LISTENING,
                        normalizedLevel = recognitionState.normalizedLevel,
                        onClick = { if (hasMicPermission) onSpeakAnswer() else onRequestMic() },
                        label = if (recognitionState.status == VoiceRecognitionStatus.LISTENING) "Listening Answer…" else "Speak A/B/C/D"
                    )
                    OutlinedButton(onClick = onNext, enabled = state.currentIndex < state.questions.lastIndex, modifier = Modifier.height(48.dp)) {
                        Text("Next")
                    }
                }

                OutlinedButton(
                    onClick = onAskTutorAboutQuestion,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("voice_mcq_ask_tutor")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = VoicePastelColors.LavenderAccent)
                    Spacer(Modifier.width(8.dp))
                    Text("Ask AI Voice Tutor About This Question", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

internal fun synchronizedHighlightRange(
    text: String,
    spokenText: String,
    position: VoiceHighlightPosition
): IntRange? {
    if (!position.isSpeaking || text.isBlank() || spokenText.isBlank()) return null
    val words = Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*")
        .findAll(spokenText)
        .toList()
    val activeWord = words.getOrNull(position.wordIndex) ?: return null
    if (!activeWord.value.equals(position.currentWord, ignoreCase = true)) return null

    var searchFrom = 0
    while (searchFrom < spokenText.length) {
        val start = spokenText.indexOf(text, searchFrom, ignoreCase = true)
        if (start < 0) return null
        val end = start + text.length
        if (activeWord.range.first in start until end) {
            val localWord = Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*")
                .findAll(text)
                .firstOrNull { start + it.range.first == activeWord.range.first }
            if (localWord != null) {
                return localWord.range.first..localWord.range.last
            }
        }
        searchFrom = start + 1
    }
    return null
}

private fun highlightedMcqText(
    text: String,
    spokenText: String,
    position: VoiceHighlightPosition,
    settings: VoiceStudioSettings
): AnnotatedString {
    val range = synchronizedHighlightRange(text, spokenText, position)
    return buildAnnotatedString {
        append(text)
        if (range != null) {
            addStyle(
                SpanStyle(
                    background = Color(settings.highlightColorHex),
                    color = Color(settings.highlightTextColorHex),
                    fontWeight = FontWeight.Bold
                ),
                range.first,
                range.last + 1
            )
        }
    }
}

@Composable
fun AiVoiceTutorPane(
    contextLabel: String,
    messages: List<VoiceTutorMessage>,
    isLoading: Boolean,
    recognitionState: VoiceRecognitionUiState,
    hasMicPermission: Boolean,
    isOnline: Boolean,
    onRequestMic: () -> Unit,
    onTapSpeakTutor: () -> Unit,
    onSendTextPrompt: (String) -> Unit,
    onClearChat: () -> Unit
) {
    var textDraft by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
        modifier = Modifier.fillMaxWidth().testTag("voice_ai_tutor_pane")
    ) {
        Column(
            modifier = Modifier
                .background(VoicePastelColors.LavenderCardBrush)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Voice Tutor",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = VoicePastelColors.InkPrimary
                    )
                    Text(
                        text = "Context: $contextLabel",
                        fontSize = 12.sp,
                        color = VoicePastelColors.LavenderAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (messages.isNotEmpty()) {
                    OutlinedButton(onClick = onClearChat, modifier = Modifier.height(40.dp)) {
                        Text("Clear", fontSize = 11.5.sp)
                    }
                }
            }

            if (messages.isEmpty()) {
                Surface(shape = RoundedCornerShape(14.dp), color = Color.White.copy(alpha = 0.85f), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Tap Speak or type any syllabus doubt, concept question, or MCQ clarification. The AI Tutor replies cleanly by voice and text.",
                        fontSize = 12.5.sp,
                        color = VoicePastelColors.InkSecondary,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    messages.takeLast(8).forEach { msg ->
                        val isUser = msg.role == "user"
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                msg.isError -> Color(0xFFFEF2F2)
                                isUser -> Color(0xFFE0F2FE)
                                else -> Color.White.copy(alpha = 0.94f)
                            },
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = if (isUser) "You" else "AI Voice Tutor",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isUser) VoicePastelColors.SkyAccent else VoicePastelColors.LavenderAccent
                                )
                                Text(
                                    text = msg.text,
                                    fontSize = 13.5.sp,
                                    color = VoicePastelColors.InkPrimary,
                                    lineHeight = 19.sp
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = VoicePastelColors.LavenderAccent)
                    Text("AI Tutor is thinking…", fontSize = 12.5.sp, color = VoicePastelColors.InkSecondary)
                }
            }

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AnimatedVoiceMicOrb(
                    isListening = recognitionState.status == VoiceRecognitionStatus.LISTENING,
                    normalizedLevel = recognitionState.normalizedLevel,
                    onClick = { if (hasMicPermission) onTapSpeakTutor() else onRequestMic() },
                    label = if (isOnline) "Tap to Ask AI Tutor" else "Offline — Reconnect for AI"
                )
            }

            // Text fallback for silent environments or unavailable mic
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    placeholder = { Text("Type a question (fallback)…", fontSize = 12.5.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("voice_tutor_text_input")
                )
                IconButton(
                    onClick = {
                        if (textDraft.isNotBlank()) {
                            onSendTextPrompt(textDraft)
                            textDraft = ""
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("voice_tutor_send_text")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send question to AI Tutor", tint = VoicePastelColors.LavenderAccent)
                }
            }
        }
    }
}

@Composable
private fun PastelEmptyHint(message: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, VoicePastelColors.PastelBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            fontSize = 13.sp,
            color = VoicePastelColors.InkSecondary,
            lineHeight = 18.sp,
            modifier = Modifier.padding(14.dp)
        )
    }
}
