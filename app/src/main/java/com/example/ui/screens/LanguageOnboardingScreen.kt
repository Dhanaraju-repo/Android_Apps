package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ExamType
import com.example.util.MultilingualExamManager

/**
 * First-Time User Experience:
 * Clean light-theme Welcome & Preferred Language Selection screen presenting
 * ONLY the 2 supported languages for the active examination (e.g., తెలుగు & English,
 * or हिंदी & English), saving selection, and opening the dashboard.
 */
@Composable
fun LanguageOnboardingScreen(
    onContinueToDashboard: () -> Unit
) {
    val context = LocalContext.current
    val allExams by MultilingualExamManager.unifiedExams.collectAsState()
    val activeExamId by MultilingualExamManager.activeExamId.collectAsState()
    val currentLang by MultilingualExamManager.selectedLanguageCode.collectAsState()

    val visibleExams = remember(allExams) {
        allExams.filter { it.isPublished && it.isVisible }.ifEmpty { allExams }
    }
    val activeExam = remember(visibleExams, activeExamId) {
        visibleExams.firstOrNull { it.examId == activeExamId } ?: visibleExams.first()
    }
    val supportedLanguages = remember(activeExam) {
        MultilingualExamManager.getSupportedLanguagesForExam(activeExam.examId)
    }
    var pendingLanguageCode by remember(activeExam.examId, currentLang) {
        mutableStateOf(
            if (currentLang in activeExam.supportedLanguages) currentLang
            else activeExam.supportedLanguages.firstOrNull() ?: "en"
        )
    }

    val accent = Color(activeExam.accentColorHex)
    val secondaryAccent = Color(activeExam.secondaryAccentHex)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFFF8FAFC)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Hero Header Card with Exam Category Accent
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.White,
                border = BorderStroke(1.2.dp, accent.copy(alpha = 0.22f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(listOf(accent, secondaryAccent))
                            )
                            .padding(horizontal = 20.dp, vertical = 22.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = "Multilingual Exam Platform",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "${activeExam.examType.displayName} • ${activeExam.category}",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = activeExam.name,
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "One unified exam experience in ${supportedLanguages.joinToString(" & ") { it.englishName }}",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Title & Prompt
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Choose Your Preferred Language",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F172A),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "You can switch languages instantly with one tap while reading MCQs or anytime in Settings.",
                    fontSize = 13.5.sp,
                    color = Color(0xFF475569),
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
            }

            // ONLY the 2 Supported Languages for this Exam
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                supportedLanguages.forEach { lang ->
                    val isSelected = pendingLanguageCode.equals(lang.code, ignoreCase = true)
                    val cardBg by animateColorAsState(
                        targetValue = if (isSelected) accent.copy(alpha = 0.08f) else Color.White,
                        label = "OnboardingLangBg"
                    )
                    val borderCol by animateColorAsState(
                        targetValue = if (isSelected) accent else Color(0xFFE2E8F0),
                        label = "OnboardingLangBorder"
                    )

                    Surface(
                        onClick = { pendingLanguageCode = lang.code },
                        shape = RoundedCornerShape(20.dp),
                        color = cardBg,
                        border = BorderStroke(if (isSelected) 2.2.dp else 1.2.dp, borderCol),
                        shadowElevation = if (isSelected) 4.dp else 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 76.dp)
                            .testTag("onboarding_lang_${lang.code}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) accent else Color(0xFFF1F5F9)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lang.nativeLabel.take(2),
                                        color = if (isSelected) Color.White else Color(0xFF334155),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                Column {
                                    Text(
                                        text = lang.nativeLabel,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) accent else Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = if (lang.code == "en") "English Medium" else "${lang.englishName} (${lang.scriptFamily} Script)",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected language",
                                    tint = accent,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFF1F5F9))
                                )
                            }
                        }
                    }
                }
            }

            // Verified Editorial Content Assurance Pill
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFECFDF5),
                border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = Color(0xFF059669),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Professionally reviewed bilingual MCQs — your progress, bookmarks, and answers stay synced across both languages.",
                        fontSize = 12.sp,
                        color = Color(0xFF065F46),
                        lineHeight = 17.sp
                    )
                }
            }

            // Primary Continue Button
            Button(
                onClick = {
                    MultilingualExamManager.completeLanguageOnboarding(
                        context = context,
                        languageCode = pendingLanguageCode,
                        examId = activeExam.examId
                    )
                    onContinueToDashboard()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_continue_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Continue to ${activeExam.shortName}",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
