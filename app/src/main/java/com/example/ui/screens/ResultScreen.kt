package com.example.ui.screens

import com.example.ui.components.MathAndHighlightText
import com.example.ui.components.premiumHeroExpand
import com.example.ui.components.premiumPress
import com.example.ui.components.premiumTargetAnimation
import com.example.model.HighlightLocation
import com.example.ui.theme.LocalAppConfig

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import android.widget.Toast
import kotlinx.coroutines.launch
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.util.FontCustomizationCategory
import com.example.util.TypographyStudioManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Question
import kotlin.math.*


import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.testTag
import com.example.ui.components.PremiumRainbowLoader
import com.example.ui.components.RainbowLoaderSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Exact Peach Cream Color Palette for Summary & Questions Area (Sets and Subtopics Result Screens)
private val PeachCreamSectionBg = Color(0xFFFFF1E6)
private val PeachCreamCardBg = Color(0xFFFFE0C2)
private val PeachCreamQuestionText = Color(0xFF4A2518)
private val PeachCreamQNumBadge = Color(0xFFC65D24)
private val PeachCreamSelectedTab = Color(0xFFB84A1B)
private val PeachCreamUnselectedTab = Color(0xFFFFF0E5)
private val PeachCreamNormalOptBg = Color(0xFFFFFFFF)
private val PeachCreamOptionText = Color(0xFF392B27)
private val PeachCreamOptLetterBadge = Color(0xFFFCE0CB)
private val PeachCreamCorrectBg = Color(0xFFE1F5DF)
private val PeachCreamCorrectBorder = Color(0xFF299B55)
private val PeachCreamIncorrectBg = Color(0xFFFCE1E1)
private val PeachCreamIncorrectBorder = Color(0xFFDC5555)
private val PeachCreamExplanationBg = Color(0xFFF6D8C5)
private val PeachCreamExplanationHeading = Color(0xFF9A3412)
private val PeachCreamExplanationText = Color(0xFF543126)
private val PeachCreamCardBorder = Color(0xFFE9A875)

private val colorBackground = Color(0xFFFAF7F2)
private val colorQuestionCard = Color(0xFFFFFFFF)
private val colorQuestionText = Color(0xFF292524)
private val colorOptionBackground = Color(0xFFF0F4FA)
private val colorOptionText = Color(0xFF334155)
private val colorExplanationBackground = Color(0xFFFFF3E8)
private val colorExplanationText = Color(0xFF633F2D)
private val colorPremium = Color(0xFFD4AF37)
private val colorSecondaryText = Color(0xFF64748B)

private fun parseHexColor(hex: String, defaultColor: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
    } catch (e: Exception) {
        defaultColor
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    questions: List<Question>,
    userAnswers: Map<String, String>,
    correctCount: Int,
    wrongCount: Int,
    score: Double,
    timeSpentSeconds: Long = 0L,
    initialBookmarkedIds: Set<String> = emptySet(),
    onToggleBookmark: (Question) -> Unit = {},
    onPracticeAgain: () -> Unit,
    onBackToPrevious: () -> Unit = {},
    onBackToHome: () -> Unit,
    onNextSet: (() -> Unit)? = null,
    nextItemTitle: String? = null,
    isSubtopicPractice: Boolean = false,
    hasNextItem: Boolean = true,
    isCurrentAffairs: Boolean = false
) {
    BackHandler { onBackToPrevious() }
    val context = LocalContext.current
    var bookmarkedIds by remember(initialBookmarkedIds) { mutableStateOf(initialBookmarkedIds) }
    val totalQs = questions.size.coerceAtLeast(1)
    var showResultInterstitial by remember { mutableStateOf(true) }

    if (showResultInterstitial && com.example.util.SubscriptionAdManager.canShowInterstitialNow()) {
        com.example.ui.components.SubscriptionGatedFullScreenAdOverlay(
            format = com.example.util.AdFormat.INTERSTITIAL,
            placement = com.example.util.AdPlacement.RESULT_INTERSTITIAL,
            onAdDismissed = { showResultInterstitial = false }
        )
    }
    val safeCorrectCount = correctCount.coerceIn(0, totalQs)
    val attempted = (safeCorrectCount + wrongCount).coerceIn(0, totalQs)
    val unattempted = (totalQs - attempted).coerceAtLeast(0)
    val accuracy = if (attempted > 0) ((safeCorrectCount.toDouble() / attempted) * 100).roundToInt().coerceIn(0, 100) else 0
    val scorePercentage = if (totalQs > 0) ((safeCorrectCount.toDouble() * 100.0) / totalQs).roundToInt().coerceIn(0, 100) else 0

    val timeSpentFormatted = remember(timeSpentSeconds) {
        if (timeSpentSeconds > 0) {
            val m = timeSpentSeconds / 60
            val s = timeSpentSeconds % 60
            String.format("%02d:%02d", m, s)
        } else {
            "00:00"
        }
    }

    val suggestionConfig = remember(scorePercentage) {
        getAiSuggestionConfig(scorePercentage)
    }

    var selectedFilter by remember { mutableStateOf("All") }
    var isReviewMode by remember { mutableStateOf(false) }
    var reviewCurrentIndex by remember { mutableIntStateOf(0) }

    val questionIndexMap = remember(questions) {
        questions.mapIndexed { idx, q -> q.id to idx }.toMap()
    }

    var isFilteringResults by remember { mutableStateOf(false) }
    var filteredQs by remember(questions, userAnswers) { mutableStateOf(questions) }
    LaunchedEffect(questions, userAnswers, selectedFilter) {
        isFilteringResults = true
        try {
            filteredQs = withContext(Dispatchers.Default) {
                questions.filterIndexed { idx, q ->
                    val ans = userAnswers[q.id]
                        ?: userAnswers[q.questionText]
                        ?: userAnswers[idx.toString()]
                    when (selectedFilter) {
                        "Mistakes" -> ans != null && !ans.equals(q.correctOption, ignoreCase = true)
                        "Skipped" -> ans == null
                        "Correct" -> ans != null && ans.equals(q.correctOption, ignoreCase = true)
                        else -> true
                    }
                }
            }
        } finally {
            isFilteringResults = false
        }
    }

    val appConfig = LocalAppConfig.current
    val pa = appConfig.advancedFontSettings.practiceAppearance
    val isDark = isSystemInDarkTheme()
    val screenBg = colorBackground

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg),
        contentAlignment = Alignment.TopCenter
    ) {
        val isTablet = maxWidth >= 600.dp
        val listState = rememberLazyListState()
        val coroutineScope = rememberCoroutineScope()
        val showTopButton by remember {
            derivedStateOf {
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 100
            }
        }

        // Champagne/Peach Hero Background smoothly fading into screenBg without a hard horizontal seam
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFEFE6), // Soft peach cream
                            Color(0xFFFFF8F0), // Warm ivory transition
                            screenBg           // Seamless blend into screen background
                        )
                    )
                )
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxHeight()
                .statusBarsPadding(),
            contentPadding = PaddingValues(bottom = 60.dp)
        ) {
            // Top Bar
            item {
                val resTheme = com.example.ui.components.PremiumHeaderThemes.PracticeResult
                com.example.ui.components.LightStatusBarIcons()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .shadow(
                            elevation = 2.dp,
                            shape = RoundedCornerShape(16.dp),
                            clip = false,
                            ambientColor = resTheme.borderColor.copy(alpha = 0.50f),
                            spotColor = resTheme.accentColor.copy(alpha = 0.24f)
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    resTheme.startColor.copy(alpha = 1f),
                                    resTheme.midColor.copy(alpha = 1f),
                                    resTheme.endColor.copy(alpha = 1f)
                                )
                            )
                        )
                        .border(1.2.dp, resTheme.borderColor, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                    // Navigation Action buttons: Back (Return to Sets) + Direct Home Shortcut
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. Back button: Return to previous Sets/Subtopics screen
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .premiumPress(target = com.example.model.AnimatableTarget.BUTTONS_CTAS) {
                                    onBackToPrevious()
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Return to Sets / Subtopics",
                                    tint = colorQuestionText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Back",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = colorQuestionText
                                )
                            }
                        }

                        // 2. Direct Home Shortcut
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colorQuestionCard,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, Color(0xFFDBEAFE)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .premiumPress(target = com.example.model.AnimatableTarget.BUTTONS_CTAS) {
                                    onBackToHome()
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = "Go to Home",
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Home",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = colorQuestionText
                                )
                            }
                        }
                    }

                    // Set Pill & Actions
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Set Pill
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colorQuestionCard.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = colorSecondaryText
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                val setName = questions.firstOrNull()?.setName?.takeIf { it.isNotBlank() } ?: "Set 1"
                                Text(
                                    text = setName,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorQuestionText
                                )
                            }
                        }

                        // Share Button
                        Surface(
                            shape = CircleShape,
                            color = resTheme.buttonBgColor,
                            border = BorderStroke(1.dp, resTheme.buttonBorderColor),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable {
                                    try {
                                        val sendIntent = android.content.Intent().apply {
                                            action = android.content.Intent.ACTION_SEND
                                            putExtra(
                                                android.content.Intent.EXTRA_TEXT,
                                                "I scored $scorePercentage% in practice! Correct: $correctCount, Wrong: $wrongCount."
                                            )
                                            type = "text/plain"
                                        }
                                        context.startActivity(
                                            android.content.Intent.createChooser(sendIntent, "Share Result")
                                        )
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Score: $scorePercentage%", Toast.LENGTH_SHORT).show()
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share",
                                    tint = resTheme.accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    }
                }
            }

            // Subscription-Aware Result Banner Ad (Free Users Only)
            item {
                com.example.ui.components.GoogleAdBanner(
                    placement = com.example.util.AdPlacement.RESULT_BANNER
                )
            }

            // Hero Performance Card
            item {
                val isHighAchiever = scorePercentage >= 70
                val scoreSpec = com.example.util.AnimationConfigManager.resolveSpec(
                    com.example.model.AnimatableTarget.RESULT_SUMMARY_SCORE,
                    screenKey = "Result Screen"
                )
                val scoreSlowMo by com.example.util.AnimationConfigManager.sandboxSlowMoFactor
                val startScale = if (isHighAchiever && scoreSpec.enabled) {
                    scoreSpec.initialScale.coerceIn(0.75f, 0.99f)
                } else {
                    1.0f
                }
                val cardScale = remember(startScale) { Animatable(startScale) }

                LaunchedEffect(isHighAchiever, scoreSpec.enabled, scoreSpec.dampingRatio, scoreSpec.stiffness, scoreSlowMo) {
                    if (isHighAchiever && scoreSpec.enabled) {
                        cardScale.animateTo(
                            targetValue = 1.0f,
                            animationSpec = spring(
                                dampingRatio = scoreSpec.dampingRatio.coerceIn(0.35f, 0.98f),
                                stiffness = (scoreSpec.stiffness * scoreSlowMo.coerceIn(0.15f, 2f)).coerceIn(60f, 3000f)
                            )
                        )
                    } else {
                        cardScale.snapTo(1.0f)
                    }
                }

                val heroBorder = if (isHighAchiever) {
                    BorderStroke(
                        2.dp,
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF10B981),
                                Color(0xFFF59E0B),
                                Color(0xFF38BDF8)
                            )
                        )
                    )
                } else {
                    BorderStroke(1.dp, Color(0xFFE2E8F0))
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .scale(cardScale.value)
                        .premiumHeroExpand(
                            target = com.example.model.AnimatableTarget.RESULT_SUMMARY_SCORE,
                            isExpanded = true,
                            index = 0
                        ),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = colorQuestionCard
                    ),
                    border = BorderStroke(1.dp, colorPremium),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (isHighAchiever) 6.dp else 2.dp)
                ) {
                    if (isTablet) {
                        // Tablet: Spacious horizontal row layout
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            // Donut Chart on Left
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(136.dp)
                            ) {
                                Canvas(modifier = Modifier.size(118.dp)) {
                                    drawArc(
                                        color = Color(0xFFF1F5F9),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                    drawArc(
                                        brush = Brush.sweepGradient(suggestionConfig.donutColors),
                                        startAngle = -90f,
                                        sweepAngle = if (scorePercentage > 0) 360f * (scorePercentage / 100f) else 12f,
                                        useCenter = false,
                                        style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    com.example.ui.components.AnimatedScoreCounter(
                                        targetValue = scorePercentage,
                                        suffix = "%",
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = suggestionConfig.iconBg,
                                        modifier = Modifier.offset(y = 2.dp)
                                    ) {
                                        Text(
                                            text = suggestionConfig.badgeText,
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            // Details on Right
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = suggestionConfig.heroTitle,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = "You answered $correctCount out of $totalQs questions correctly",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF475569)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFEFF6FF)) {
                                        Text(
                                            text = "Accuracy: $accuracy%",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF2563EB),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFF0FDF4)) {
                                        Text(
                                            text = "Score: ${score.toInt()}/$totalQs",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF16A34A),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Mobile: Centered, clean layout
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Donut Chart
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(116.dp)
                            ) {
                                Canvas(modifier = Modifier.size(104.dp)) {
                                    drawArc(
                                        color = Color(0xFFF1F5F9),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                    drawArc(
                                        brush = Brush.sweepGradient(suggestionConfig.donutColors),
                                        startAngle = -90f,
                                        sweepAngle = if (scorePercentage > 0) 360f * (scorePercentage / 100f) else 12f,
                                        useCenter = false,
                                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    com.example.ui.components.AnimatedScoreCounter(
                                        targetValue = scorePercentage,
                                        suffix = "%",
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = suggestionConfig.iconBg,
                                        modifier = Modifier.offset(y = 2.dp)
                                    ) {
                                        Text(
                                            text = suggestionConfig.badgeText,
                                            color = Color.White,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                        )
                                    }
                                }
                            }

                            // Summary Text
                            Text(
                                text = "You answered $correctCount out of $totalQs questions correctly",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E293B),
                                textAlign = TextAlign.Center
                            )

                            // Status Pills
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFEFF6FF)
                                ) {
                                    Text(
                                        text = "Accuracy: $accuracy%",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF2563EB),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFF0FDF4)
                                ) {
                                    Text(
                                        text = "Score: ${score.toInt()}/$totalQs",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF16A34A),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Next Target Milestone
            item {
                val nextTargetPercentage = when {
                    scorePercentage >= 100 -> 100
                    scorePercentage >= 90 -> 100
                    scorePercentage >= 70 -> 90
                    else -> 70
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = if (scorePercentage >= 100) Color(0xFFFEF3C7) else Color(0xFFF0F9FF),
                    border = BorderStroke(1.dp, if (scorePercentage >= 100) Color(0xFFFDE68A) else Color(0xFFBAE6FD))
                ) {
                    if (isTablet) {
                        // Tablet: single row
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (scorePercentage >= 100) Color(0xFFD97706) else Color(0xFF3B82F6),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (scorePercentage >= 100) Icons.Default.EmojiEvents else Icons.Default.AdsClick,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (scorePercentage >= 100) "Milestone Reached! 🏆" else "Next Target Milestone",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (scorePercentage >= 100) Color(0xFF92400E) else Color(0xFF1E3A8A)
                                )
                                Text(
                                    text = if (scorePercentage >= 100) "100% Perfect!" else "$nextTargetPercentage%+",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF0F172A)
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1.2f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .height(8.dp)
                                            .weight(1f)
                                            .background(Color(0xFFBFDBFE), RoundedCornerShape(4.dp))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth((scorePercentage / 100f).coerceIn(0f, 1f))
                                                .background(
                                                    if (scorePercentage >= 100) Color(0xFFD97706) else Color(0xFF3B82F6),
                                                    RoundedCornerShape(4.dp)
                                                )
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "$scorePercentage%",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )
                                }
                            }
                        }
                    } else {
                        // Mobile: 2-row layout without horizontal squishing
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (scorePercentage >= 100) Color(0xFFD97706) else Color(0xFF3B82F6),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (scorePercentage >= 100) Icons.Default.EmojiEvents else Icons.Default.AdsClick,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = if (scorePercentage >= 100) "Milestone Reached! 🏆" else "Next Target Milestone",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (scorePercentage >= 100) Color(0xFF92400E) else Color(0xFF1E3A8A)
                                        )
                                        Text(
                                            text = if (scorePercentage >= 100) "100% Perfect!" else "$nextTargetPercentage%+",
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color(0xFF0F172A)
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (scorePercentage >= 100) Color(0xFFDCFCE7) else Color(0xFFFEF08A)
                                ) {
                                    Text(
                                        text = if (scorePercentage >= 100) "Top Rank!" else "Target: $nextTargetPercentage%",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (scorePercentage >= 100) Color(0xFF15803D) else Color(0xFF713F12),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // Progress bar
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .height(8.dp)
                                        .weight(1f)
                                        .background(Color(0xFFBFDBFE), RoundedCornerShape(4.dp))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth((scorePercentage / 100f).coerceIn(0f, 1f))
                                            .background(
                                                if (scorePercentage >= 100) Color(0xFFD97706) else Color(0xFF3B82F6),
                                                RoundedCornerShape(4.dp)
                                            )
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$scorePercentage%",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                            }
                        }
                    }
                }
            }

            // Stat Cards Grid
            item {
                val nextTargetVal = when {
                    scorePercentage >= 100 -> "100% 🏆"
                    scorePercentage >= 90 -> "100%"
                    scorePercentage >= 70 -> "90%+"
                    else -> "70%+"
                }
                val wrongSub = if (wrongCount == 0) "0 Mistakes! 🎯" else "To revise"

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isTablet) {
                        // Tablet: 4 cards per row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.CheckCircle, iconTint = Color(0xFF16A34A), iconBg = Color(0xFFDCFCE7), title = "Correct", value = "$correctCount", subtitle = "+1 Mark each", bg = Color(0xFFF0FDF4), border = Color(0xFFBBF7D0))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.Cancel, iconTint = Color(0xFFDC2626), iconBg = Color(0xFFFFE4E6), title = "Wrong", value = "$wrongCount", subtitle = wrongSub, bg = Color(0xFFFFF1F2), border = Color(0xFFFECDD3))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.GpsFixed, iconTint = Color(0xFF2563EB), iconBg = Color(0xFFDBEAFE), title = "Accuracy", value = "$accuracy%", subtitle = "Accuracy rate", bg = Color(0xFFEFF6FF), border = Color(0xFFBFDBFE))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.FormatListBulleted, iconTint = Color(0xFF7C3AED), iconBg = Color(0xFFEDE9FE), title = "Total Questions", value = "$totalQs", subtitle = "In this session", bg = Color(0xFFFAF5FF), border = Color(0xFFE9D5FF))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.AccessTimeFilled, iconTint = Color(0xFFD97706), iconBg = Color(0xFFFEF3C7), title = "Time Taken", value = timeSpentFormatted, subtitle = "Pace & Speed", bg = Color(0xFFFFFBEB), border = Color(0xFFFDE68A))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.InsertChart, iconTint = Color(0xFF0D9488), iconBg = Color(0xFFCCFBF1), title = "Attempted", value = "$attempted / $totalQs", subtitle = "Questions", bg = Color(0xFFF0FDFA), border = Color(0xFF99F6E4))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.SkipNext, iconTint = Color(0xFFDB2777), iconBg = Color(0xFFFCE7F3), title = "Unattempted", value = "$unattempted", subtitle = "Skipped", bg = Color(0xFFFDF2F8), border = Color(0xFFFBCFE8))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.TrackChanges, iconTint = Color(0xFFEA580C), iconBg = Color(0xFFFFEDD5), title = "Next Target", value = nextTargetVal, subtitle = if (scorePercentage >= 100) "Mastered" else "Keep Practicing", bg = Color(0xFFFFF7ED), border = Color(0xFFFED7AA))
                        }
                    } else {
                        // Mobile: 2 cards per row so all text & numbers fit without truncation
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.CheckCircle, iconTint = Color(0xFF16A34A), iconBg = Color(0xFFDCFCE7), title = "Correct", value = "$correctCount", subtitle = "+1 Mark each", bg = Color(0xFFF0FDF4), border = Color(0xFFBBF7D0))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.Cancel, iconTint = Color(0xFFDC2626), iconBg = Color(0xFFFFE4E6), title = "Wrong", value = "$wrongCount", subtitle = wrongSub, bg = Color(0xFFFFF1F2), border = Color(0xFFFECDD3))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.GpsFixed, iconTint = Color(0xFF2563EB), iconBg = Color(0xFFDBEAFE), title = "Accuracy", value = "$accuracy%", subtitle = "Accuracy rate", bg = Color(0xFFEFF6FF), border = Color(0xFFBFDBFE))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.FormatListBulleted, iconTint = Color(0xFF7C3AED), iconBg = Color(0xFFEDE9FE), title = "Total Questions", value = "$totalQs", subtitle = "In this session", bg = Color(0xFFFAF5FF), border = Color(0xFFE9D5FF))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.AccessTimeFilled, iconTint = Color(0xFFD97706), iconBg = Color(0xFFFEF3C7), title = "Time Taken", value = timeSpentFormatted, subtitle = "Pace & Speed", bg = Color(0xFFFFFBEB), border = Color(0xFFFDE68A))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.InsertChart, iconTint = Color(0xFF0D9488), iconBg = Color(0xFFCCFBF1), title = "Attempted", value = "$attempted / $totalQs", subtitle = "Questions", bg = Color(0xFFF0FDFA), border = Color(0xFF99F6E4))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.SkipNext, iconTint = Color(0xFFDB2777), iconBg = Color(0xFFFCE7F3), title = "Unattempted", value = "$unattempted", subtitle = "Skipped", bg = Color(0xFFFDF2F8), border = Color(0xFFFBCFE8))
                            StatCard(modifier = Modifier.weight(1f), icon = Icons.Default.TrackChanges, iconTint = Color(0xFFEA580C), iconBg = Color(0xFFFFEDD5), title = "Next Target", value = nextTargetVal, subtitle = if (scorePercentage >= 100) "Mastered" else "Keep Practicing", bg = Color(0xFFFFF7ED), border = Color(0xFFFED7AA))
                        }
                    }
                }
            }

            // Action Buttons Section
            if (!isReviewMode) {
                item {
                    var isNavigatingNext by remember { mutableStateOf(false) }
                    val nextLabel = remember(isCurrentAffairs, isSubtopicPractice, hasNextItem, nextItemTitle) {
                        if (!hasNextItem) {
                            "All Completed"
                        } else if (!nextItemTitle.isNullOrBlank()) {
                            nextItemTitle
                        } else if (isCurrentAffairs) {
                            "Next →"
                        } else if (isSubtopicPractice) {
                            "Next Subtopic →"
                        } else {
                            "Next Set →"
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Premium Smart Next Button / All Completed Status
                        if (hasNextItem && onNextSet != null) {
                            Button(
                                onClick = {
                                    if (!isNavigatingNext) {
                                        isNavigatingNext = true
                                        onNextSet()
                                    }
                                },
                                enabled = !isNavigatingNext,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .shadow(4.dp, RoundedCornerShape(14.dp)),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF4F46E5),
                                    contentColor = Color.White,
                                    disabledContainerColor = Color(0xFF818CF8),
                                    disabledContentColor = Color.White
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = nextLabel,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp,
                                        letterSpacing = 0.3.sp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = nextLabel,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        } else {
                            // "All Completed" Status
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF0FDF4),
                                border = BorderStroke(1.5.dp, Color(0xFF86EFAC)),
                                shadowElevation = 1.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "All Completed",
                                        tint = Color(0xFF16A34A),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "All Completed",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = Color(0xFF15803D)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { isReviewMode = true; reviewCurrentIndex = 0 },
                                modifier = Modifier.weight(1f).height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFEFF6FF),
                                    contentColor = Color(0xFF1D4ED8)
                                ),
                                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Review Answers", fontWeight = FontWeight.Black, fontSize = 14.sp, color = Color(0xFF1D4ED8))
                            }

                            Button(
                                onClick = onPracticeAgain,
                                modifier = Modifier.weight(1f).height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                                elevation = ButtonDefaults.buttonElevation(4.dp)
                            ) {
                                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Retry Practice", fontWeight = FontWeight.Black, fontSize = 14.sp)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onBackToPrevious,
                                modifier = Modifier.weight(1f).height(50.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.5.dp, Color(0xFF1E293B)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF1E293B))
                            ) {
                                Text("Back to Practice", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = onBackToHome,
                                modifier = Modifier.weight(1f).height(50.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.5.dp, Color(0xFF2563EB)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF2563EB))
                            ) {
                                Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Home Screen", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Detailed Solutions Header & Filters - Hidden in Review Mode
            if (!isReviewMode) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PeachCreamSectionBg)
                            .padding(top = 16.dp, bottom = 12.dp)
                    ) {
                        if (isTablet) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = PeachCreamQNumBadge,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.MenuBook,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (isFilteringResults) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    PremiumRainbowLoader(
                                        size = RainbowLoaderSize.SMALL,
                                        customDiameter = 18.dp,
                                        showHaloBackdrop = false,
                                        contentDesc = "Filtering result questions",
                                        testTag = "result_filter_rainbow_loader"
                                    )
                                }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Detailed Solutions & Concept Review",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = PeachCreamQuestionText
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterPill(label = "All ($totalQs)", selected = selectedFilter == "All", onClick = { selectedFilter = "All" })
                                    FilterPill(label = "Mistakes ($wrongCount)", selected = selectedFilter == "Mistakes", onClick = { selectedFilter = "Mistakes" })
                                    FilterPill(label = "Skipped ($unattempted)", selected = selectedFilter == "Skipped", onClick = { selectedFilter = "Skipped" })
                                }
                            }
                        } else {
                            // Mobile: Title row + filter pills row below
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = PeachCreamQNumBadge,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.MenuBook,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Detailed Solutions & Concept Review",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = PeachCreamQuestionText
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterPill(label = "All ($totalQs)", selected = selectedFilter == "All", onClick = { selectedFilter = "All" })
                                    FilterPill(label = "Mistakes ($wrongCount)", selected = selectedFilter == "Mistakes", onClick = { selectedFilter = "Mistakes" })
                                    FilterPill(label = "Skipped ($unattempted)", selected = selectedFilter == "Skipped", onClick = { selectedFilter = "Skipped" })
                                }
                            }
                        }
                    }
                }

                // Questions List - Background solid Peach Cream
                itemsIndexed(
                    items = filteredQs,
                    key = { index, question -> "${question.id}_$index" }
                ) { index, question ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PeachCreamSectionBg)
                    ) {
                        val origIdx = questionIndexMap[question.id] ?: index
                        val isBm = bookmarkedIds.contains(question.id)
                        val selectedOpt = userAnswers[question.id]
                            ?: userAnswers[question.questionText]
                            ?: userAnswers[origIdx.toString()]
                            ?: userAnswers[index.toString()]

                        QuestionSolutionCard(
                            question = question,
                            index = origIdx + 1,
                            selectedOption = selectedOpt,
                            isBookmarked = isBm,
                            onToggleBookmark = { q ->
                                onToggleBookmark(q)
                                bookmarkedIds = if (isBm) bookmarkedIds - q.id else bookmarkedIds + q.id
                            },
                            isCurrentAffairs = isCurrentAffairs || question.subjectId == "subj-current-affairs"
                        )
                    }
                }

                // Bottom padding spacer matching the Peach Cream background
                item {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .background(PeachCreamSectionBg)
                    )
                }
            } else {
                // -----------------------------------------------------------------
                // Question Review Mode (One by One)
                // -----------------------------------------------------------------
                item {
                    val reviewQ = filteredQs.getOrNull(reviewCurrentIndex)
                    if (reviewQ != null) {
                        val originalIdx = questionIndexMap[reviewQ.id] ?: reviewCurrentIndex
                        val userAns = userAnswers[reviewQ.id] ?: userAnswers[reviewQ.questionText] ?: userAnswers[originalIdx.toString()]
                        val isUserCorrect = userAns != null && userAns.equals(reviewQ.correctOption, ignoreCase = true)
                        val selectedLangCode by com.example.util.MultilingualExamManager.selectedLanguageCode.collectAsState()
                        val visibilityConfig by com.example.util.MultilingualExamManager.visibilityConfig.collectAsState()
                        val safeReviewLang = if (reviewQ.subjectId == "subj-current-affairs" &&
                            !com.example.util.CurrentAffairsTranslationManager.isTranslationApprovedForStudent(reviewQ, selectedLangCode)
                        ) {
                            "en"
                        } else {
                            selectedLangCode
                        }
                        val resolvedReviewMcq = remember(reviewQ.id, reviewQ.updatedAt, safeReviewLang, visibilityConfig) {
                            com.example.util.MultilingualExamManager.resolveLocalizedMcq(
                                question = reviewQ,
                                requestedLanguageCode = safeReviewLang,
                                requireVerified = true
                            )
                        }
                        val isRtlReview = false

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Review Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { isReviewMode = false },
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF881337))
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Back to Results", fontWeight = FontWeight.Black, fontSize = 14.sp)
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFE2E8F0),
                                    modifier = Modifier.border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(12.dp))
                                ) {
                                    Text(
                                        text = "${reviewCurrentIndex + 1} of ${filteredQs.size}",
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF1E293B)
                                    )
                                }
                            }

                            CompositionLocalProvider(
                                androidx.compose.ui.platform.LocalLayoutDirection provides
                                    if (isRtlReview) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    // Question Card
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(20.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White),
                                        border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(20.dp)) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (userAns == null) Color(0xFF64748B) else if (isUserCorrect) Color(0xFF16A34A) else Color(0xFFDC2626)
                                            ) {
                                                Text(
                                                    text = if (userAns == null) "NOT ANSWERED" else if (isUserCorrect) "CORRECT ANSWER" else "INCORRECT SELECTION",
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Black
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(14.dp))
                                            Text(
                                                text = "QUESTION ${originalIdx + 1}",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 12.sp,
                                                color = Color(0xFF881337),
                                                letterSpacing = 1.sp
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = resolvedReviewMcq.questionText,
                                                style = com.example.ui.theme.applyLanguageTypography(
                                                    base = LocalTextStyle.current.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 17.sp,
                                                        color = Color(0xFF0F172A),
                                                        lineHeight = 24.sp
                                                    ),
                                                    languageCode = resolvedReviewMcq.resolvedLanguageCode
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }

                                    // Options
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        val displayReviewOptions = resolvedReviewMcq.options.ifEmpty { reviewQ.options }
                                        displayReviewOptions.forEach { (key, value) ->
                                            val rawOptionValue = reviewQ.options[key].orEmpty()
                                            val isCorrectOption = key.equals(reviewQ.correctOption, ignoreCase = true) ||
                                                value.equals(reviewQ.correctOption, ignoreCase = true) ||
                                                rawOptionValue.equals(reviewQ.correctOption, ignoreCase = true)
                                            val isUserSelection = key.equals(userAns, ignoreCase = true) ||
                                                value.equals(userAns, ignoreCase = true) ||
                                                (rawOptionValue.isNotBlank() && rawOptionValue.equals(userAns, ignoreCase = true))

                                            val borderCol = when {
                                                isCorrectOption -> Color(0xFF16A34A)
                                                isUserSelection && !isCorrectOption -> Color(0xFFDC2626)
                                                else -> Color(0xFFE2E8F0)
                                            }
                                            val bgCol = when {
                                                isCorrectOption -> Color(0xFFF0FDF4)
                                                isUserSelection && !isCorrectOption -> Color(0xFFFEF2F2)
                                                else -> Color.White
                                            }

                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(14.dp),
                                                color = bgCol,
                                                border = BorderStroke(if (isCorrectOption || isUserSelection) 2.dp else 1.dp, borderCol),
                                                shadowElevation = if (isCorrectOption || isUserSelection) 1.dp else 0.dp
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = if (isCorrectOption) Color(0xFF16A34A) else if (isUserSelection) Color(0xFFDC2626) else Color(0xFFF1F5F9),
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(
                                                                text = key,
                                                                color = if (isCorrectOption || isUserSelection) Color.White else Color(0xFF475569),
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.Black
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.width(14.dp))
                                                    Text(
                                                        text = value,
                                                        style = com.example.ui.theme.applyLanguageTypography(
                                                            base = LocalTextStyle.current.copy(
                                                                fontSize = 15.sp,
                                                                fontWeight = if (isCorrectOption || isUserSelection) FontWeight.Bold else FontWeight.Medium,
                                                                color = if (isCorrectOption) Color(0xFF064E3B) else if (isUserSelection && !isCorrectOption) Color(0xFF7F1D1D) else Color(0xFF1E293B)
                                                            ),
                                                            languageCode = resolvedReviewMcq.resolvedLanguageCode,
                                                            preferCompactUi = true
                                                        ),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (isCorrectOption) {
                                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(22.dp))
                                                    } else if (isUserSelection) {
                                                        Icon(Icons.Default.Cancel, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(22.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Explanation
                                    val explanationText = resolvedReviewMcq.explanation.orEmpty().ifBlank { reviewQ.explanation.orEmpty() }
                                    if (explanationText.isNotBlank()) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(18.dp),
                                            color = Color(0xFFFFFBEB),
                                            border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
                                            shadowElevation = 2.dp
                                        ) {
                                            Column(modifier = Modifier.padding(18.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Text("EXPLANATION", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Color(0xFFB45309), letterSpacing = 1.sp)
                                                }
                                                Spacer(modifier = Modifier.height(10.dp))
                                                Text(
                                                    text = explanationText,
                                                    style = com.example.ui.theme.applyLanguageTypography(
                                                        base = LocalTextStyle.current.copy(
                                                            fontSize = 14.sp,
                                                            lineHeight = 20.sp,
                                                            color = Color(0xFF78350F),
                                                            fontWeight = FontWeight.Medium
                                                        ),
                                                        languageCode = resolvedReviewMcq.resolvedLanguageCode
                                                    ),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            // Navigation Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { if (reviewCurrentIndex > 0) reviewCurrentIndex-- },
                                    enabled = reviewCurrentIndex > 0,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF1E293B),
                                        disabledContainerColor = Color(0xFFE2E8F0)
                                    ),
                                    modifier = Modifier.weight(1f).height(54.dp),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    androidx.compose.material3.Text(
                                        text = "PREVIOUS",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 14.sp
                                    )
                                }
                                
                                Button(
                                    onClick = { if (reviewCurrentIndex < filteredQs.size - 1) reviewCurrentIndex++ },
                                    enabled = reviewCurrentIndex < filteredQs.size - 1,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF2563EB),
                                        disabledContainerColor = Color(0xFFE2E8F0)
                                    ),
                                    modifier = Modifier.weight(1f).height(54.dp),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                                ) {
                                    androidx.compose.material3.Text(
                                        text = "NEXT",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 14.sp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating "↑ TOP" Button on Result Screens (Sets, Subtopics, Detailed Solutions & Concept Review)
        // Visible only when scrolled down, 1-click smooth scroll to index 0, disappears at the top
        AnimatedVisibility(
            visible = showTopButton,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 24.dp)
                .navigationBarsPadding()
        ) {
            FloatingActionButton(
                onClick = {
                    coroutineScope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
                containerColor = PeachCreamSelectedTab,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                modifier = Modifier.testTag("scroll_to_top_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Scroll to top",
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "TOP",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Premium Achievement Celebration Overlay on Result Screen (Sets, Subtopics, Current Affairs)
        // Strictly displayed ONLY when score is 70% or higher (>= 70.0)
        if (scorePercentage >= 70) {
            com.example.ui.components.PremiumAchievementResultOverlay(
                scorePercentage = scorePercentage.toDouble(),
                minThreshold = 70.0,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit, color: Color = PeachCreamSelectedTab) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) PeachCreamSelectedTab else PeachCreamUnselectedTab,
        border = BorderStroke(1.dp, if (selected) PeachCreamSelectedTab else PeachCreamCardBorder),
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier
            .clickable { onClick() }
            .testTag("filter_pill_${label.substringBefore(' ').lowercase()}")
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else PeachCreamQuestionText,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun StatCard(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, iconTint: Color, iconBg: Color, title: String, value: String, subtitle: String, bg: Color, border: Color) {
    Surface(
        modifier = modifier.wrapContentHeight(),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Surface(shape = CircleShape, color = iconBg, modifier = Modifier.size(28.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(15.dp))
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = iconTint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 10.5.sp, fontWeight = FontWeight.Normal, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun QuestionSolutionCard(
    question: Question,
    index: Int,
    selectedOption: String?,
    isBookmarked: Boolean = false,
    onToggleBookmark: (Question) -> Unit = {},
    isCurrentAffairs: Boolean = false
) {
    val context = LocalContext.current
    val isCorrect = selectedOption != null && selectedOption.equals(question.correctOption, ignoreCase = true)
    val isSkipped = selectedOption == null
    val questionBoxBg = if (isCurrentAffairs) PeachCreamNormalOptBg else Color(0xFFFDE68A)
    val questionBoxText = if (isCurrentAffairs) PeachCreamQuestionText else Color(0xFF1E293B)
    val explanationBoxBg = if (isCurrentAffairs) PeachCreamExplanationBg else Color(0xFF86EFAC)
    val explanationHeadingColor = if (isCurrentAffairs) PeachCreamExplanationHeading else Color(0xFF064E3B)
    val explanationTextColor = if (isCurrentAffairs) PeachCreamExplanationText else Color(0xFF064E3B)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = PeachCreamCardBg, // Outer solution card container
        border = BorderStroke(1.dp, PeachCreamCardBorder), // Card borders: "#E9A875" (thin border)
        shadowElevation = 2.dp // Subtle shadow
    ) {
        Column(modifier = Modifier.padding(11.dp)) {
            // Header Row: Q# Badge, Status Badge (Correct / Incorrect / Skipped), Bookmark, Topic/Subtopic
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Question Number Badge: "#C65D24"
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PeachCreamQNumBadge,
                        border = BorderStroke(1.dp, PeachCreamCardBorder)
                    ) {
                        Text(
                            text = "Q${index.toString().padStart(2, '0')}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    // Status Badge (Correct / Incorrect / Skipped)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isSkipped -> PeachCreamUnselectedTab // Unselected filter tab: "#FFF0E5"
                            isCorrect -> PeachCreamCorrectBg // Correct answer background: "#E1F5DF"
                            else -> PeachCreamIncorrectBg // Incorrect selected answer background: "#FCE1E1"
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isSkipped -> PeachCreamCardBorder // Card borders: "#E9A875"
                                isCorrect -> PeachCreamCorrectBorder // Correct answer border: "#299B55"
                                else -> PeachCreamIncorrectBorder // Incorrect answer border: "#DC5555"
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    isSkipped -> Icons.Default.RemoveCircleOutline
                                    isCorrect -> Icons.Default.CheckCircle
                                    else -> Icons.Default.Cancel
                                },
                                contentDescription = null,
                                tint = when {
                                    isSkipped -> PeachCreamExplanationText
                                    isCorrect -> PeachCreamCorrectBorder
                                    else -> PeachCreamIncorrectBorder
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = when {
                                    isSkipped -> "Skipped"
                                    isCorrect -> "Correct"
                                    else -> "Incorrect"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    isSkipped -> PeachCreamExplanationText
                                    isCorrect -> PeachCreamCorrectBorder
                                    else -> PeachCreamIncorrectBorder
                                }
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(start = 8.dp)
                ) {
                    IconButton(
                        onClick = {
                            onToggleBookmark(question)
                            Toast.makeText(
                                context,
                                if (isBookmarked) "Bookmark removed" else "Question saved!",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = "Bookmark Question",
                            tint = if (isBookmarked) PeachCreamQNumBadge else PeachCreamExplanationHeading,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    val labelText = if (question.subtopic.isNotBlank()) question.subtopic
                    else if (question.topicId.isNotBlank()) question.topicId
                    else question.subjectId
                    Text(
                        text = labelText,
                        fontSize = 12.sp,
                        color = PeachCreamExplanationText,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val typographyConfig by TypographyStudioManager.config.collectAsStateWithLifecycle()
            val customQuestionStyle = remember(typographyConfig) {
                TypographyStudioManager.customizedCategoryStyleOrNull(typographyConfig, FontCustomizationCategory.QUESTIONS)
            }
            val customOptionStyle = remember(typographyConfig) {
                TypographyStudioManager.customizedCategoryStyleOrNull(typographyConfig, FontCustomizationCategory.OPTIONS)
            }
            val customExplanationStyle = remember(typographyConfig) {
                TypographyStudioManager.customizedCategoryStyleOrNull(typographyConfig, FontCustomizationCategory.EXPLANATIONS)
            }

            val selectedLangCode by com.example.util.MultilingualExamManager.selectedLanguageCode.collectAsState()
            val visibilityConfig by com.example.util.MultilingualExamManager.visibilityConfig.collectAsState()
            val safeCardLang = if (question.subjectId == "subj-current-affairs" &&
                !com.example.util.CurrentAffairsTranslationManager.isTranslationApprovedForStudent(question, selectedLangCode)
            ) {
                "en"
            } else {
                selectedLangCode
            }
            val resolvedCardMcq = remember(question.id, question.updatedAt, safeCardLang, visibilityConfig) {
                com.example.util.MultilingualExamManager.resolveLocalizedMcq(
                    question = question,
                    requestedLanguageCode = safeCardLang,
                    requireVerified = true
                )
            }
            val isRtlCard = false

            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides
                    if (isRtlCard) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Prominent Question Card - Light Yellow "#FDE68A" with dark readable text for Sets & Subtopics
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = questionBoxBg, // Light Yellow "#FDE68A"
                        border = BorderStroke(1.dp, PeachCreamCardBorder), // Card borders: "#E9A875"
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MathAndHighlightText(
                            text = resolvedCardMcq.questionText,
                            highlights = question.questionHighlights,
                            location = HighlightLocation.OTHER,
                            highlightConfig = LocalAppConfig.current.questionHighlightConfig,
                            fontSize = (customQuestionStyle?.fontSizeSp ?: 16f).sp,
                            fontFamily = com.example.ui.theme.resolveDisplayFontFamilyForLanguage(resolvedCardMcq.resolvedLanguageCode)
                                ?: customQuestionStyle?.let { TypographyStudioManager.resolveFontFamily(it.fontFamily) }
                                ?: FontFamily.Default,
                            fontWeight = customQuestionStyle?.let { TypographyStudioManager.resolveFontWeight(it.fontWeight) }
                                ?: FontWeight.Normal,
                            fontStyle = customQuestionStyle?.let { TypographyStudioManager.resolveFontStyle(it.isItalic) }
                                ?: FontStyle.Normal,
                            letterSpacing = (customQuestionStyle?.letterSpacingSp ?: 0f).sp,
                            color = questionBoxText, // Dark, clearly readable colour
                            languageCode = resolvedCardMcq.resolvedLanguageCode,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

            Spacer(modifier = Modifier.height(10.dp))

            // Answer Options List
            val optionEntries = resolvedCardMcq.options.ifEmpty { question.options }.entries.toList()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                optionEntries.forEach { (key, value) ->
                    val isThisCorrect = key.equals(question.correctOption, ignoreCase = true)
                    val isThisSelected = key.equals(selectedOption, ignoreCase = true)

                    val bgColor = when {
                        isThisCorrect -> PeachCreamCorrectBg // Correct answer background: "#E1F5DF"
                        isThisSelected && !isThisCorrect -> PeachCreamIncorrectBg // Incorrect selected answer background: "#FCE1E1"
                        else -> PeachCreamNormalOptBg // Normal answer options: "#FFFFFF"
                    }
                    val borderColor = when {
                        isThisCorrect -> PeachCreamCorrectBorder // Correct answer border: "#299B55"
                        isThisSelected && !isThisCorrect -> PeachCreamIncorrectBorder // Incorrect answer border: "#DC5555"
                        else -> PeachCreamCardBorder // Card borders: "#E9A875"
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bgColor,
                        border = BorderStroke(1.dp, borderColor), // Thin borders
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Option letter badge (A, B, C, D)
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    isThisCorrect -> PeachCreamCorrectBorder
                                    isThisSelected && !isThisCorrect -> PeachCreamIncorrectBorder
                                    else -> PeachCreamOptLetterBadge // Option letter badge: "#FCE0CB"
                                },
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        isThisCorrect -> PeachCreamCorrectBorder
                                        isThisSelected && !isThisCorrect -> PeachCreamIncorrectBorder
                                        else -> PeachCreamCardBorder
                                    }
                                ),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key.uppercase(),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            isThisCorrect -> Color.White
                                            isThisSelected && !isThisCorrect -> Color.White
                                            else -> PeachCreamQuestionText
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                MathAndHighlightText(
                                    text = value,
                                    highlights = emptyList(),
                                    location = HighlightLocation.OTHER,
                                    highlightConfig = LocalAppConfig.current.questionHighlightConfig,
                                    fontSize = (customOptionStyle?.fontSizeSp ?: 15f).sp,
                                    fontFamily = com.example.ui.theme.resolveDisplayFontFamilyForLanguage(resolvedCardMcq.resolvedLanguageCode, preferCompactUi = true)
                                        ?: customOptionStyle?.let { TypographyStudioManager.resolveFontFamily(it.fontFamily) }
                                        ?: FontFamily.Default,
                                    fontWeight = customOptionStyle?.let { TypographyStudioManager.resolveFontWeight(it.fontWeight) }
                                        ?: FontWeight.Normal,
                                    fontStyle = customOptionStyle?.let { TypographyStudioManager.resolveFontStyle(it.isItalic) }
                                        ?: FontStyle.Normal,
                                    letterSpacing = (customOptionStyle?.letterSpacingSp ?: 0f).sp,
                                    color = PeachCreamOptionText, // Option text: "#392B27"
                                    languageCode = resolvedCardMcq.resolvedLanguageCode,
                                    preferCompactUi = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (isThisCorrect) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(shape = CircleShape, color = PeachCreamCorrectBorder, modifier = Modifier.size(16.dp)) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.padding(2.dp))
                                    }
                                    Text("Correct", fontSize = 11.sp, color = PeachCreamCorrectBorder, fontWeight = FontWeight.Bold)
                                }
                            } else if (isThisSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(shape = CircleShape, color = PeachCreamIncorrectBorder, modifier = Modifier.size(16.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.padding(2.dp))
                                    }
                                    Text("Your Pick", fontSize = 11.sp, color = PeachCreamIncorrectBorder, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Explanation Card
            val localizedCardExplanation = resolvedCardMcq.explanation.orEmpty().ifBlank { question.explanation.orEmpty() }
            val hasValidExplanation = localizedCardExplanation.isNotBlank() &&
                    localizedCardExplanation.trim().lowercase() != "no explanation available for this question." &&
                    localizedCardExplanation.trim().lowercase() != "no explanation available."

            if (hasValidExplanation) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = explanationBoxBg, // Explanations Card background: Green "#86EFAC"
                    border = BorderStroke(1.dp, PeachCreamCardBorder), // Card borders: "#E9A875"
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = explanationHeadingColor,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.MenuBook,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Explanation",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = explanationHeadingColor // Dark Green / Black for readability
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        MathAndHighlightText(
                            text = localizedCardExplanation,
                            highlights = question.explanationHighlights,
                            location = HighlightLocation.OTHER,
                            highlightConfig = LocalAppConfig.current.questionHighlightConfig,
                            fontSize = (customExplanationStyle?.fontSizeSp ?: 14f).sp,
                            fontFamily = com.example.ui.theme.resolveDisplayFontFamilyForLanguage(resolvedCardMcq.resolvedLanguageCode)
                                ?: customExplanationStyle?.let { TypographyStudioManager.resolveFontFamily(it.fontFamily) }
                                ?: FontFamily.Default,
                            fontWeight = customExplanationStyle?.let { TypographyStudioManager.resolveFontWeight(it.fontWeight) }
                                ?: FontWeight.Normal,
                            fontStyle = customExplanationStyle?.let { TypographyStudioManager.resolveFontStyle(it.isItalic) }
                                ?: FontStyle.Normal,
                            letterSpacing = (customExplanationStyle?.letterSpacingSp ?: 0f).sp,
                            color = explanationTextColor, // Dark Green / Black for readability
                            languageCode = resolvedCardMcq.resolvedLanguageCode,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            }
            }
        }
    }
}

data class AiSuggestionConfig(
    val badgeText: String,
    val badgeBg: Color,
    val badgeTextCol: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val iconBg: Color,
    val message: String,
    val heroTitle: String = "Great Effort!",
    val heroSubtitle: String = "Practice Today",
    val donutColors: List<Color> = listOf(Color(0xFFE11D48), Color(0xFFFB7185))
)

fun getAiSuggestionConfig(scorePercentage: Int): AiSuggestionConfig {
    return when {
        scorePercentage >= 100 -> AiSuggestionConfig(
            badgeText = "Perfect Score! 💯",
            badgeBg = Color(0xFFFEF3C7),
            badgeTextCol = Color(0xFF92400E),
            cardBg = Color(0xFFFFFDF2),
            cardBorder = Color(0xFFFDE68A),
            iconBg = Color(0xFFD97706),
            message = "Flawless performance! You scored a perfect 100%! You have mastered every question in this set with complete precision. Outstanding achievement!",
            heroTitle = "Perfect 100%!",
            heroSubtitle = "Flawless Mastery",
            donutColors = listOf(Color(0xFFF59E0B), Color(0xFF10B981))
        )
        scorePercentage in 91..99 -> AiSuggestionConfig(
            badgeText = "Outstanding Mastery",
            badgeBg = Color(0xFFDCFCE7),
            badgeTextCol = Color(0xFF15803D),
            cardBg = Color(0xFFF0FDF4),
            cardBorder = Color(0xFFBBF7D0),
            iconBg = Color(0xFF16A34A),
            message = "Outstanding mastery! Exceptional accuracy and deep subject knowledge. Maintain this consistency to secure a top rank!",
            heroTitle = "Outstanding!",
            heroSubtitle = "Top Tier Accuracy",
            donutColors = listOf(Color(0xFF16A34A), Color(0xFF4ADE80))
        )
        scorePercentage in 81..90 -> AiSuggestionConfig(
            badgeText = "Great Performance",
            badgeBg = Color(0xFFD1FAE5),
            badgeTextCol = Color(0xFF047857),
            cardBg = Color(0xFFECFDF5),
            cardBorder = Color(0xFFA7F3D0),
            iconBg = Color(0xFF059669),
            message = "Great performance! You are operating at an advanced level. Challenge yourself with exam-level mock tests to sharpen your competitive edge.",
            heroTitle = "Great Performance!",
            heroSubtitle = "Exam Ready Level",
            donutColors = listOf(Color(0xFF059669), Color(0xFF34D399))
        )
        scorePercentage in 71..80 -> AiSuggestionConfig(
            badgeText = "Strong Performance",
            badgeBg = Color(0xFFDBEAFE),
            badgeTextCol = Color(0xFF1D4ED8),
            cardBg = Color(0xFFEFF6FF),
            cardBorder = Color(0xFFBFDBFE),
            iconBg = Color(0xFF2563EB),
            message = "Strong performance! You are demonstrating clear conceptual clarity. Keep maintaining high accuracy across all question types.",
            heroTitle = "Strong Effort!",
            heroSubtitle = "High Accuracy Maintained",
            donutColors = listOf(Color(0xFF2563EB), Color(0xFF60A5FA))
        )
        scorePercentage in 61..70 -> AiSuggestionConfig(
            badgeText = "Good Progress",
            badgeBg = Color(0xFFE0F2FE),
            badgeTextCol = Color(0xFF0369A1),
            cardBg = Color(0xFFF0F9FF),
            cardBorder = Color(0xFFBAE6FD),
            iconBg = Color(0xFF0284C7),
            message = "Great progress! You have a solid grasp of many key concepts. Maintain consistent practice to reach higher accuracy.",
            heroTitle = "Good Progress!",
            heroSubtitle = "Consistent Practice Wins",
            donutColors = listOf(Color(0xFF0284C7), Color(0xFF38BDF8))
        )
        scorePercentage in 51..60 -> AiSuggestionConfig(
            badgeText = "Good Momentum",
            badgeBg = Color(0xFFFEF9C3),
            badgeTextCol = Color(0xFF854D0E),
            cardBg = Color(0xFFFEFCE8),
            cardBorder = Color(0xFFFEF08A),
            iconBg = Color(0xFFCA8A04),
            message = "Good job! You've crossed the halfway mark. Keep practicing to strengthen your accuracy and eliminate minor mistakes.",
            heroTitle = "Good Effort!",
            heroSubtitle = "Strengthening Accuracy",
            donutColors = listOf(Color(0xFFCA8A04), Color(0xFFFACC15))
        )
        scorePercentage in 41..50 -> AiSuggestionConfig(
            badgeText = "Steady Revision",
            badgeBg = Color(0xFFFFEDD5),
            badgeTextCol = Color(0xFFC2410C),
            cardBg = Color(0xFFFFF7ED),
            cardBorder = Color(0xFFFED7AA),
            iconBg = Color(0xFFEA580C),
            message = "Promising effort! Regular revision of key topics and consistent daily practice will help you push past the halfway mark.",
            heroTitle = "Keep Pushing!",
            heroSubtitle = "Regular Revision Needed",
            donutColors = listOf(Color(0xFFEA580C), Color(0xFFFB923C))
        )
        scorePercentage in 21..40 -> AiSuggestionConfig(
            badgeText = "Identify Weak Areas",
            badgeBg = Color(0xFFFEF3C7),
            badgeTextCol = Color(0xFFB45309),
            cardBg = Color(0xFFFFFBEB),
            cardBorder = Color(0xFFFDE68A),
            iconBg = Color(0xFFD97706),
            message = "You're making progress! Review the questions you missed, identify your weak areas, and engage in targeted practice to build confidence.",
            heroTitle = "Keep Practicing!",
            heroSubtitle = "Target Weak Areas",
            donutColors = listOf(Color(0xFFD97706), Color(0xFFFBBF24))
        )
        scorePercentage in 1..20 -> AiSuggestionConfig(
            badgeText = "Focus on Basics",
            badgeBg = Color(0xFFFFE4E6),
            badgeTextCol = Color(0xFFBE123C),
            cardBg = Color(0xFFFFF1F2),
            cardBorder = Color(0xFFFECDD3),
            iconBg = Color(0xFFE11D48),
            message = "Good start on taking this practice set! Focus on strengthening your core fundamentals and revising basic concepts before retrying.",
            heroTitle = "Build Basics!",
            heroSubtitle = "Focus on Fundamentals",
            donutColors = listOf(Color(0xFFE11D48), Color(0xFFFB7185))
        )
        else -> AiSuggestionConfig( // 0%
            badgeText = "Keep Trying",
            badgeBg = Color(0xFFFEE2E2),
            badgeTextCol = Color(0xFF991B1B),
            cardBg = Color(0xFFFEF2F2),
            cardBorder = Color(0xFFFCA5A5),
            iconBg = Color(0xFFDC2626),
            message = "Every practice attempt is a learning opportunity. Review the explanations carefully, build your foundations, and try again!",
            heroTitle = "Keep Learning!",
            heroSubtitle = "Every Step Counts",
            donutColors = listOf(Color(0xFFDC2626), Color(0xFFF87171))
        )
    }
}

@Composable
fun AiStudySuggestionCard(
    scorePercentage: Int,
    modifier: Modifier = Modifier
) {
    val config = remember(scorePercentage) { getAiSuggestionConfig(scorePercentage) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = config.cardBg,
        border = BorderStroke(1.dp, config.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = CircleShape,
                color = config.iconBg,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("AI Study Suggestion", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF0F172A))
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = config.badgeBg
                    ) {
                        Text(config.badgeText, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = config.badgeTextCol, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = config.message,
                    fontSize = 13.sp,
                    color = Color(0xFF0F172A),
                    lineHeight = 18.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = CircleShape,
                color = Color.White,
                modifier = Modifier.size(28.dp).align(Alignment.CenterVertically)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
