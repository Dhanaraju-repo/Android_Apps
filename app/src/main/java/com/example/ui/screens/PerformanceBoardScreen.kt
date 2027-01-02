package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.db.TestResultEntity
import com.example.model.*
import com.example.repository.UserProgressRepository
import com.example.ui.components.LightStatusBarIcons
import com.example.ui.components.PremiumProgressBar
import com.example.ui.components.UnifiedLuxuryScreenTopBar
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// Coordinated Plain Luxury Pastel Palette for Performance & Analytics
private val PfCanvasBg = Color(0xFFFAF0EA)              // Warm Blush Champagne Canvas
private val PfTopBarBg = Color(0xFFFFF6EC)              // Soft Alabaster Champagne Header
private val PfTopBarBorder = Color(0xFFEBD7C2)
private val PfInkPrimary = Color(0xFF2D1E26)            // Deep Berry Plum Ink
private val PfInkSecondary = Color(0xFF6B5360)          // Muted Plum Slate Ink

private val PfMasteryCardBg = Color(0xFFFCE4EC)         // Blush Pink
private val PfMasteryCardBorder = Color(0xFFF2AFC6)

private val PfWeeklyCardBg = Color(0xFFE0F4F1)          // Soft Teal
private val PfWeeklyCardBorder = Color(0xFF96D7CE)

private val PfWeakCardBg = Color(0xFFFCE5E3)            // Coral Peach
private val PfWeakCardBorder = Color(0xFFF2ABA5)

private val PfSubjectsCardBg = Color(0xFFEEEAFC)        // Lavender
private val PfSubjectsCardBorder = Color(0xFFC7B8F4)

private val PfRecentCardBg = Color(0xFFFFF2DB)          // Champagne
private val PfRecentCardBorder = Color(0xFFE8C98F)

private val EmeraldSuccess = Color(0xFF166534)
private val RoseWarning = Color(0xFFB91C1C)

/**
 * Performance & Analytics Screen
 * Features:
 * - Unified top-left Back + Home navigation cluster
 * - Unique plain pastel background colours per card, section, and tile
 * - Animated Progress Ring (Overall Accuracy & Mastery)
 * - 4-Key Analytics KPI Stat Cards (Accuracy, Streak, Average Score, Exam XP)
 * - Weekly Activity Bar Chart (Mon-Sun question attempt volume)
 * - Weak-Topics Targeted Diagnostics & Improvement Action Cards
 * - Subject-wise Syllabus Progress & Mastery Breakdown
 * - Recent Test Attempt History with real Room DB data
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerformanceBoardScreen(
    results: List<TestResult> = emptyList(),
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToPractice: ((String) -> Unit)? = null,
    onNavigateToSubject: ((Subject) -> Unit)? = null,
    onNavigateToTopic: ((Subject, UnitModel, TopicModel) -> Unit)? = null,
    onNavigateToMockTests: (() -> Unit)? = null
) {
    LightStatusBarIcons()
    BackHandler { onBack() }

    val context = LocalContext.current
    val currentAppId = SampleData.currentActiveAppId.value
    val db = remember { AppDatabase.getInstance(context) }
    val userProgressRepo = remember { UserProgressRepository(db) }

    val userProgress by userProgressRepo.getUserProgress(currentAppId)
        .collectAsState(initial = UserProgress(appId = currentAppId))
    val performanceSummary by userProgressRepo.getPerformanceSummary(currentAppId)
        .collectAsState(initial = MockTestPerformanceSummary())

    val dbResultsFlow = remember(currentAppId) {
        db.testResultDao().getAllResults(currentAppId)
    }
    val dbResults by dbResultsFlow.collectAsState(initial = emptyList())

    // Time filter pills
    var selectedPeriod by remember { mutableStateOf("Overall") }

    val periodFilteredResults = remember(dbResults, selectedPeriod) {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        when (selectedPeriod) {
            "Today" -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val startOfDay = cal.timeInMillis
                dbResults.filter { it.timestamp >= startOfDay }
            }
            "This Week" -> {
                val sevenDaysAgo = now - 7L * 24L * 60L * 60L * 1000L
                dbResults.filter { it.timestamp >= sevenDaysAgo }
            }
            "This Month" -> {
                val thirtyDaysAgo = now - 30L * 24L * 60L * 60L * 1000L
                dbResults.filter { it.timestamp >= thirtyDaysAgo }
            }
            else -> dbResults
        }
    }

    // Aggregate derived analytics metrics from real database records
    val totalAttempted = remember(periodFilteredResults, performanceSummary, userProgress, selectedPeriod) {
        val fromFiltered = periodFilteredResults.sumOf { it.correctAnswers + it.wrongAnswers }
        when {
            selectedPeriod != "Overall" -> fromFiltered
            fromFiltered > 0 -> maxOf(fromFiltered, userProgress.completedQuestionsCount)
            performanceSummary.totalQuestionsAttempted > 0 -> performanceSummary.totalQuestionsAttempted
            else -> userProgress.completedQuestionsCount
        }
    }

    val totalCorrect = remember(periodFilteredResults, performanceSummary, userProgress, selectedPeriod) {
        val fromFiltered = periodFilteredResults.sumOf { it.correctAnswers }
        val estimatedFromProgress = ((userProgress.completedQuestionsCount * userProgress.accuracyPercentage) / 100f).roundToInt()
        when {
            selectedPeriod != "Overall" -> fromFiltered
            fromFiltered > 0 -> maxOf(fromFiltered, performanceSummary.totalCorrectAnswers)
            performanceSummary.totalCorrectAnswers > 0 -> performanceSummary.totalCorrectAnswers
            else -> estimatedFromProgress
        }
    }

    val accuracyInt = remember(totalAttempted, totalCorrect, performanceSummary, userProgress, selectedPeriod) {
        when {
            totalAttempted > 0 -> ((totalCorrect.toFloat() / totalAttempted.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
            selectedPeriod == "Overall" && userProgress.accuracyPercentage > 0f -> userProgress.accuracyPercentage.roundToInt().coerceIn(0, 100)
            else -> 0
        }
    }

    val testsCount = remember(periodFilteredResults, performanceSummary, userProgress, selectedPeriod) {
        when {
            selectedPeriod != "Overall" -> periodFilteredResults.size
            periodFilteredResults.isNotEmpty() -> maxOf(periodFilteredResults.size, userProgress.testsCompletedCount)
            performanceSummary.totalTestsTaken > 0 -> performanceSummary.totalTestsTaken
            else -> userProgress.testsCompletedCount
        }
    }

    val streakDays = remember(userProgress) {
        userProgress.streakDays.coerceAtLeast(0)
    }

    val totalXp = remember(userProgress, totalCorrect, testsCount) {
        if (userProgress.totalXp > 0) userProgress.totalXp
        else (totalCorrect * 10) + (testsCount * 50)
    }

    val avgScoreInt = remember(periodFilteredResults, performanceSummary) {
        if (periodFilteredResults.isNotEmpty()) {
            periodFilteredResults.map { it.scorePercentage }.average().roundToInt().coerceIn(0, 100)
        } else if (performanceSummary.averageScorePercentage > 0f) {
            performanceSummary.averageScorePercentage.roundToInt().coerceIn(0, 100)
        } else {
            0
        }
    }

    val activePerformanceWallpaper = com.example.ui.theme.resolveActiveWallpaperForScreen(
        wallpapers = SampleData.appWallpapersState.toList(),
        rawAppId = currentAppId,
        screenName = "Performance Board"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PfCanvasBg)
    ) {
        if (activePerformanceWallpaper != null) {
            com.example.ui.components.AppFhdImage(
                imageUrl = activePerformanceWallpaper.url,
                contentDescription = "Performance Board Wallpaper",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                cacheBustKey = "wp_perf_${activePerformanceWallpaper.id}_${activePerformanceWallpaper.url.hashCode()}_${activePerformanceWallpaper.updatedAt}",
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.24f))
            )
        }
        val isTablet = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                UnifiedLuxuryScreenTopBar(
                    title = "Performance",
                    subtitle = "Diagnostics & Accuracy Insights",
                    emblemIcon = Icons.Default.Analytics,
                    emblemBgColor = Color(0xFFFFEAD9),
                    emblemBorderColor = Color(0xFFF3BF95),
                    emblemTintColor = Color(0xFFC2410C),
                    titleColor = PfInkPrimary,
                    subtitleColor = PfInkSecondary,
                    topBarBgColor = PfTopBarBg,
                    topBarBorderColor = PfTopBarBorder,
                    headerTheme = com.example.ui.components.PremiumHeaderThemes.PerformanceBoard,
                    onBack = onBack,
                    onNavigateToHome = onNavigateToHome,
                    trailingContent = {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFE3F4EC), // Soft Sage Pill
                            border = BorderStroke(1.dp, Color(0xFFA7D9BE))
                        ) {
                            Text(
                                text = "$accuracyInt% Acc",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldSuccess,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                )
            },
            containerColor = if (activePerformanceWallpaper != null) Color.Transparent else PfCanvasBg
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = if (isTablet) 880.dp else 600.dp)
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp)
                ) {
                    // 1. Distinct Pastel Time Filter Pills (Overall, This Month, This Week, Today)
                    item {
                        val periodMetas = listOf(
                            PfPeriodPillMeta("Overall", Color(0xFFFCE4EC), Color(0xFFF2AFC6), Color(0xFF9D174D), Color(0xFFD81B60)),
                            PfPeriodPillMeta("This Month", Color(0xFFFFEAD9), Color(0xFFF4BC91), Color(0xFF9A3412), Color(0xFFEA580C)),
                            PfPeriodPillMeta("This Week", Color(0xFFEEE8FC), Color(0xFFC8B6F5), Color(0xFF5B21B6), Color(0xFF7C3AED)),
                            PfPeriodPillMeta("Today", Color(0xFFE0F4F1), Color(0xFF96D7CE), Color(0xFF0F766E), Color(0xFF0D9488))
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(periodMetas) { meta ->
                                val isSel = selectedPeriod == meta.label
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSel) meta.activeBg else meta.inactiveBg,
                                    border = BorderStroke(1.2.dp, if (isSel) meta.activeBg else meta.inactiveBorder),
                                    shadowElevation = if (isSel) 2.dp else 0.5.dp,
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .testTag("performance_period_${meta.label.lowercase().replace(" ", "_")}")
                                        .clickable { selectedPeriod = meta.label }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 13.dp)
                                    ) {
                                        Text(
                                            text = meta.label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSel) Color.White else meta.inactiveInk,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. HERO PROGRESS RING CARD (Blush Pink)
                    item {
                        ProgressRingMasteryCard(
                            accuracy = accuracyInt,
                            attempted = totalAttempted,
                            correct = totalCorrect,
                            testsTaken = testsCount,
                            streak = streakDays
                        )
                    }

                    // 3. 4-KEY ANALYTICS KPI CARDS GRID (Sage, Peach, Champagne, Lavender)
                    item {
                        AnalyticsStatGrid(
                            accuracy = accuracyInt,
                            streak = streakDays,
                            xp = totalXp,
                            avgScore = avgScoreInt,
                            isTablet = isTablet
                        )
                    }

                    // 4. WEEKLY ACTIVITY CHART (Soft Teal Mist)
                    item {
                        WeeklyActivityChartCard(
                            userProgress = userProgress,
                            dbResults = dbResults
                        )
                    }

                    // 5. WEAK-TOPICS TARGETED DIAGNOSTICS (Coral Peach)
                    item {
                        WeakTopicsSectionCard(
                            currentAppId = currentAppId,
                            dbResults = dbResults,
                            onNavigateToTopic = onNavigateToTopic,
                            onNavigateToSubject = onNavigateToSubject
                        )
                    }

                    // 6. SUBJECT-WISE SYLLABUS PERFORMANCE BREAKDOWN (Soft Lavender)
                    item {
                        SubjectWisePerformanceCard(
                            currentAppId = currentAppId,
                            dbResults = dbResults,
                            onNavigateToSubject = onNavigateToSubject
                        )
                    }

                    // 7. RECENT TESTS & MOCK PAPERS HISTORY (Warm Champagne)
                    item {
                        RecentTestResultsCard(
                            dbResults = periodFilteredResults,
                            onNavigateToMockTests = onNavigateToMockTests
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProfilePerformanceContent(
    appId: String,
    onNavigateToSubject: ((Subject) -> Unit)? = null,
    onNavigateToTopic: ((Subject, UnitModel, TopicModel) -> Unit)? = null,
    onNavigateToMockTests: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val userProgressRepo = remember { UserProgressRepository(db) }
    val userProgress by userProgressRepo.getUserProgress(appId)
        .collectAsState(initial = UserProgress(appId = appId))
    val performanceSummary by userProgressRepo.getPerformanceSummary(appId)
        .collectAsState(initial = MockTestPerformanceSummary())
    val dbResults by remember(appId) { db.testResultDao().getAllResults(appId) }
        .collectAsState(initial = emptyList())
    var selectedPeriod by remember { mutableStateOf("Overall") }

    val periodFilteredResults = remember(dbResults, selectedPeriod) {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        when (selectedPeriod) {
            "Today" -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                dbResults.filter { it.timestamp >= cal.timeInMillis }
            }
            "This Week" -> dbResults.filter { it.timestamp >= now - 7L * 24L * 60L * 60L * 1000L }
            "This Month" -> dbResults.filter { it.timestamp >= now - 30L * 24L * 60L * 60L * 1000L }
            else -> dbResults
        }
    }

    val totalAttempted = remember(periodFilteredResults, performanceSummary, userProgress, selectedPeriod) {
        val fromFiltered = periodFilteredResults.sumOf { it.correctAnswers + it.wrongAnswers }
        when {
            selectedPeriod != "Overall" -> fromFiltered
            fromFiltered > 0 -> maxOf(fromFiltered, userProgress.completedQuestionsCount)
            performanceSummary.totalQuestionsAttempted > 0 -> performanceSummary.totalQuestionsAttempted
            else -> userProgress.completedQuestionsCount
        }
    }
    val totalCorrect = remember(periodFilteredResults, performanceSummary, userProgress, selectedPeriod) {
        val fromFiltered = periodFilteredResults.sumOf { it.correctAnswers }
        val estimatedFromProgress =
            ((userProgress.completedQuestionsCount * userProgress.accuracyPercentage) / 100f).roundToInt()
        when {
            selectedPeriod != "Overall" -> fromFiltered
            fromFiltered > 0 -> maxOf(fromFiltered, performanceSummary.totalCorrectAnswers)
            performanceSummary.totalCorrectAnswers > 0 -> performanceSummary.totalCorrectAnswers
            else -> estimatedFromProgress
        }
    }
    val accuracyInt = remember(totalAttempted, totalCorrect, userProgress, selectedPeriod) {
        when {
            totalAttempted > 0 ->
                ((totalCorrect.toFloat() / totalAttempted.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
            selectedPeriod == "Overall" && userProgress.accuracyPercentage > 0f ->
                userProgress.accuracyPercentage.roundToInt().coerceIn(0, 100)
            else -> 0
        }
    }
    val testsCount = remember(periodFilteredResults, performanceSummary, userProgress, selectedPeriod) {
        when {
            selectedPeriod != "Overall" -> periodFilteredResults.size
            periodFilteredResults.isNotEmpty() -> maxOf(periodFilteredResults.size, userProgress.testsCompletedCount)
            performanceSummary.totalTestsTaken > 0 -> performanceSummary.totalTestsTaken
            else -> userProgress.testsCompletedCount
        }
    }
    val streakDays = remember(userProgress) { userProgress.streakDays.coerceAtLeast(0) }
    val totalXp = remember(userProgress, totalCorrect, testsCount) {
        if (userProgress.totalXp > 0) userProgress.totalXp else (totalCorrect * 10) + (testsCount * 50)
    }
    val avgScoreInt = remember(periodFilteredResults, performanceSummary) {
        if (periodFilteredResults.isNotEmpty()) {
            periodFilteredResults.map { it.scorePercentage }.average().roundToInt().coerceIn(0, 100)
        } else {
            performanceSummary.averageScorePercentage.roundToInt().coerceIn(0, 100)
        }
    }
    val windowSize = androidx.compose.ui.platform.LocalConfiguration.current
    val isTablet = windowSize.screenWidthDp >= 600

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Analytics, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text("PERFORMANCE", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = PfInkSecondary)
        }

        val periodMetas = listOf(
            PfPeriodPillMeta("Overall", Color(0xFFFCE4EC), Color(0xFFF2AFC6), Color(0xFF9D174D), Color(0xFFD81B60)),
            PfPeriodPillMeta("This Month", Color(0xFFFFEAD9), Color(0xFFF4BC91), Color(0xFF9A3412), Color(0xFFEA580C)),
            PfPeriodPillMeta("This Week", Color(0xFFEEE8FC), Color(0xFFC8B6F5), Color(0xFF5B21B6), Color(0xFF7C3AED)),
            PfPeriodPillMeta("Today", Color(0xFFE0F4F1), Color(0xFF96D7CE), Color(0xFF0F766E), Color(0xFF0D9488))
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(periodMetas) { meta ->
                val isSelected = selectedPeriod == meta.label
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) meta.activeBg else meta.inactiveBg,
                    border = BorderStroke(1.2.dp, if (isSelected) meta.activeBg else meta.inactiveBorder),
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("performance_period_${meta.label.lowercase().replace(" ", "_")}")
                        .clickable { selectedPeriod = meta.label }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 13.dp)) {
                        Text(
                            meta.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.White else meta.inactiveInk,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        ProgressRingMasteryCard(
            accuracy = accuracyInt,
            attempted = totalAttempted,
            correct = totalCorrect,
            testsTaken = testsCount,
            streak = streakDays
        )
        AnalyticsStatGrid(
            accuracy = accuracyInt,
            streak = streakDays,
            xp = totalXp,
            avgScore = avgScoreInt,
            isTablet = isTablet
        )
        WeeklyActivityChartCard(userProgress = userProgress, dbResults = dbResults)
        WeakTopicsSectionCard(
            currentAppId = appId,
            dbResults = dbResults,
            onNavigateToTopic = onNavigateToTopic,
            onNavigateToSubject = onNavigateToSubject
        )
        SubjectWisePerformanceCard(
            currentAppId = appId,
            dbResults = dbResults,
            onNavigateToSubject = onNavigateToSubject
        )
        RecentTestResultsCard(dbResults = periodFilteredResults, onNavigateToMockTests = onNavigateToMockTests)
    }
}

@Composable
fun PerformanceBoardProfileSection(
    appId: String,
    modifier: Modifier = Modifier,
    onNavigateToPractice: ((String) -> Unit)? = null,
    onNavigateToSubject: ((Subject) -> Unit)? = null,
    onNavigateToTopic: ((Subject, UnitModel, TopicModel) -> Unit)? = null,
    onNavigateToMockTests: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val userProgressRepo = remember { UserProgressRepository(db) }
    val userProgress by userProgressRepo.getUserProgress(appId)
        .collectAsState(initial = UserProgress(appId = appId))
    val performanceSummary by userProgressRepo.getPerformanceSummary(appId)
        .collectAsState(initial = MockTestPerformanceSummary())
    val dbResults by remember(appId) { db.testResultDao().getAllResults(appId) }
        .collectAsState(initial = emptyList())
    var selectedPeriod by remember { mutableStateOf("Overall") }

    val periodFilteredResults = remember(dbResults, selectedPeriod) {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        when (selectedPeriod) {
            "Today" -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                dbResults.filter { it.timestamp >= cal.timeInMillis }
            }
            "This Week" -> dbResults.filter { it.timestamp >= now - 7L * 24L * 60L * 60L * 1000L }
            "This Month" -> dbResults.filter { it.timestamp >= now - 30L * 24L * 60L * 60L * 1000L }
            else -> dbResults
        }
    }

    val totalAttempted = remember(periodFilteredResults, performanceSummary, userProgress, selectedPeriod) {
        val fromFiltered = periodFilteredResults.sumOf { it.correctAnswers + it.wrongAnswers }
        when {
            selectedPeriod != "Overall" -> fromFiltered
            fromFiltered > 0 -> maxOf(fromFiltered, userProgress.completedQuestionsCount)
            performanceSummary.totalQuestionsAttempted > 0 -> performanceSummary.totalQuestionsAttempted
            else -> userProgress.completedQuestionsCount
        }
    }
    val totalCorrect = remember(periodFilteredResults, performanceSummary, userProgress, selectedPeriod) {
        val fromFiltered = periodFilteredResults.sumOf { it.correctAnswers }
        val estimatedFromProgress =
            ((userProgress.completedQuestionsCount * userProgress.accuracyPercentage) / 100f).roundToInt()
        when {
            selectedPeriod != "Overall" -> fromFiltered
            fromFiltered > 0 -> maxOf(fromFiltered, performanceSummary.totalCorrectAnswers)
            performanceSummary.totalCorrectAnswers > 0 -> performanceSummary.totalCorrectAnswers
            else -> estimatedFromProgress
        }
    }
    val accuracyInt = remember(totalAttempted, totalCorrect, userProgress, selectedPeriod) {
        when {
            totalAttempted > 0 ->
                ((totalCorrect.toFloat() / totalAttempted.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
            selectedPeriod == "Overall" && userProgress.accuracyPercentage > 0f ->
                userProgress.accuracyPercentage.roundToInt().coerceIn(0, 100)
            else -> 0
        }
    }
    val testsCount = remember(periodFilteredResults, performanceSummary, userProgress, selectedPeriod) {
        when {
            selectedPeriod != "Overall" -> periodFilteredResults.size
            periodFilteredResults.isNotEmpty() -> maxOf(periodFilteredResults.size, userProgress.testsCompletedCount)
            performanceSummary.totalTestsTaken > 0 -> performanceSummary.totalTestsTaken
            else -> userProgress.testsCompletedCount
        }
    }
    val streakDays = remember(userProgress) { userProgress.streakDays.coerceAtLeast(0) }
    val totalXp = remember(userProgress, totalCorrect, testsCount) {
        if (userProgress.totalXp > 0) userProgress.totalXp else (totalCorrect * 10) + (testsCount * 50)
    }
    val avgScoreInt = remember(periodFilteredResults, performanceSummary) {
        if (periodFilteredResults.isNotEmpty()) {
            periodFilteredResults.map { it.scorePercentage }.average().roundToInt().coerceIn(0, 100)
        } else {
            performanceSummary.averageScorePercentage.roundToInt().coerceIn(0, 100)
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val isTablet = maxWidth >= 600.dp
        Column(
            modifier = Modifier.fillMaxWidth().testTag("profile_performance_section"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val periodMetas = listOf(
                PfPeriodPillMeta("Overall", Color(0xFFFCE4EC), Color(0xFFF2AFC6), Color(0xFF9D174D), Color(0xFFD81B60)),
                PfPeriodPillMeta("This Month", Color(0xFFFFEAD9), Color(0xFFF4BC91), Color(0xFF9A3412), Color(0xFFEA580C)),
                PfPeriodPillMeta("This Week", Color(0xFFEEE8FC), Color(0xFFC8B6F5), Color(0xFF5B21B6), Color(0xFF7C3AED)),
                PfPeriodPillMeta("Today", Color(0xFFE0F4F1), Color(0xFF96D7CE), Color(0xFF0F766E), Color(0xFF0D9488))
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(periodMetas) { meta ->
                    val isSelected = selectedPeriod == meta.label
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) meta.activeBg else meta.inactiveBg,
                        border = BorderStroke(1.2.dp, if (isSelected) meta.activeBg else meta.inactiveBorder),
                        shadowElevation = if (isSelected) 2.dp else 0.5.dp,
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .testTag("performance_period_${meta.label.lowercase().replace(" ", "_")}")
                            .clickable { selectedPeriod = meta.label }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 13.dp)
                        ) {
                            Text(
                                text = meta.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else meta.inactiveInk,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            ProgressRingMasteryCard(
                accuracy = accuracyInt,
                attempted = totalAttempted,
                correct = totalCorrect,
                testsTaken = testsCount,
                streak = streakDays
            )
            AnalyticsStatGrid(
                accuracy = accuracyInt,
                streak = streakDays,
                xp = totalXp,
                avgScore = avgScoreInt,
                isTablet = isTablet
            )
            WeeklyActivityChartCard(userProgress = userProgress, dbResults = dbResults)
            WeakTopicsSectionCard(
                currentAppId = appId,
                dbResults = dbResults,
                onNavigateToTopic = onNavigateToTopic,
                onNavigateToSubject = onNavigateToSubject
            )
            SubjectWisePerformanceCard(
                currentAppId = appId,
                dbResults = dbResults,
                onNavigateToSubject = onNavigateToSubject
            )
            RecentTestResultsCard(
                dbResults = periodFilteredResults,
                onNavigateToMockTests = onNavigateToMockTests
            )
        }
    }
}

private data class PfPeriodPillMeta(
    val label: String,
    val inactiveBg: Color,
    val inactiveBorder: Color,
    val inactiveInk: Color,
    val activeBg: Color
)

// ----------------------------------------------------------------------------
// COMPOSABLE 1: Progress Ring Mastery Card (Blush Pink)
// ----------------------------------------------------------------------------
@Composable
private fun ProgressRingMasteryCard(
    accuracy: Int,
    attempted: Int,
    correct: Int,
    testsTaken: Int,
    streak: Int
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("performance_mastery_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PfMasteryCardBg),
        border = BorderStroke(1.3.dp, PfMasteryCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.TrackChanges,
                        contentDescription = null,
                        tint = Color(0xFFBE185D),
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Overall Study Mastery",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF831843)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8C6D8),
                    border = BorderStroke(1.dp, Color(0xFFEC96B5))
                ) {
                    Text(
                        text = if (accuracy >= 75) "Benchmark: High" else "Building Pace",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF831843),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val animatedSweep = remember { Animatable(0f) }
                LaunchedEffect(accuracy) {
                    animatedSweep.animateTo(
                        targetValue = (accuracy / 100f) * 360f,
                        animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
                    )
                }

                Box(
                    modifier = Modifier.size(106.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(98.dp)) {
                        val strokeW = 11.dp.toPx()
                        drawArc(
                            color = Color(0xFFF6C6D7),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color(0xFFD81B60),
                                    Color(0xFFFF7043),
                                    Color(0xFFF59E0B),
                                    Color(0xFFD81B60)
                                )
                            ),
                            startAngle = -90f,
                            sweepAngle = animatedSweep.value,
                            useCenter = false,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$accuracy%",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF9D174D)
                        )
                        Text(
                            text = "Accuracy",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF831843)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatMetricLine(
                        icon = "🎯",
                        label = "Attempted",
                        value = "$attempted MCQs",
                        bgColor = Color(0xFFFFF3DC), // Champagne
                        borderColor = Color(0xFFEAD094),
                        inkColor = Color(0xFF78350F)
                    )
                    StatMetricLine(
                        icon = "✅",
                        label = "Correct",
                        value = "$correct ($accuracy%)",
                        bgColor = Color(0xFFE3F4EC), // Sage
                        borderColor = Color(0xFFA7D9BE),
                        inkColor = Color(0xFF14532D)
                    )
                    StatMetricLine(
                        icon = "📝",
                        label = "Tests Solved",
                        value = "$testsTaken Papers",
                        bgColor = Color(0xFFEEE8FC), // Lavender
                        borderColor = Color(0xFFCBBBF5),
                        inkColor = Color(0xFF4C1D95)
                    )
                    StatMetricLine(
                        icon = "🔥",
                        label = "Consistency",
                        value = "$streak Days",
                        bgColor = Color(0xFFFFECDD), // Peach
                        borderColor = Color(0xFFF4C199),
                        inkColor = Color(0xFF9A3412)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMetricLine(
    icon: String,
    label: String,
    value: String,
    bgColor: Color,
    borderColor: Color,
    inkColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, RoundedCornerShape(10.dp))
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 12.sp)
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 11.5.sp,
                color = inkColor.copy(alpha = 0.85f),
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = value,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = inkColor
        )
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 2: 4-Key Analytics KPI Grid (4 Unique Luxury Pastel Cards)
// ----------------------------------------------------------------------------
@Composable
private fun AnalyticsStatGrid(
    accuracy: Int,
    streak: Int,
    xp: Int,
    avgScore: Int,
    isTablet: Boolean
) {
    val cards = listOf(
        KpiCardModel(
            title = "Overall Accuracy",
            value = "$accuracy%",
            subtitle = "Target: 80%+ Mastery",
            icon = Icons.Default.Verified,
            cardBg = Color(0xFFE3F4EA),       // Soft Sage
            cardBorder = Color(0xFF9CD4B2),
            badgeBg = Color(0xFFC5EAD4),
            inkColor = Color(0xFF14532D),
            accentColor = Color(0xFF15803D)
        ),
        KpiCardModel(
            title = "Study Streak",
            value = "$streak Days",
            subtitle = "Daily Practice Consistency",
            icon = Icons.Default.LocalFireDepartment,
            cardBg = Color(0xFFFFEBDC),       // Warm Peach
            cardBorder = Color(0xFFF6BC92),
            badgeBg = Color(0xFFFCD4B6),
            inkColor = Color(0xFF7C2D12),
            accentColor = Color(0xFFC2410C)
        ),
        KpiCardModel(
            title = "Average Score",
            value = "$avgScore%",
            subtitle = "Across Mock Series",
            icon = Icons.Default.Grade,
            cardBg = Color(0xFFFFF2D6),       // Warm Champagne
            cardBorder = Color(0xFFEED08A),
            badgeBg = Color(0xFFFBE1A6),
            inkColor = Color(0xFF78350F),
            accentColor = Color(0xFFB45309)
        ),
        KpiCardModel(
            title = "Readiness XP",
            value = "$xp pts",
            subtitle = "State Merit Points",
            icon = Icons.Default.MilitaryTech,
            cardBg = Color(0xFFEDE8FC),       // Soft Lavender
            cardBorder = Color(0xFFC7B8F5),
            badgeBg = Color(0xFFDCD1FA),
            inkColor = Color(0xFF4C1D95),
            accentColor = Color(0xFF6D28D9)
        )
    )

    if (isTablet) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            cards.forEach { card ->
                Box(modifier = Modifier.weight(1f)) { KpiTileItem(card) }
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) { KpiTileItem(cards[0]) }
                Box(modifier = Modifier.weight(1f)) { KpiTileItem(cards[1]) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) { KpiTileItem(cards[2]) }
                Box(modifier = Modifier.weight(1f)) { KpiTileItem(cards[3]) }
            }
        }
    }
}

private data class KpiCardModel(
    val title: String,
    val value: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val cardBg: Color,
    val cardBorder: Color,
    val badgeBg: Color,
    val inkColor: Color,
    val accentColor: Color
)

@Composable
private fun KpiTileItem(model: KpiCardModel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = model.cardBg),
        border = BorderStroke(1.2.dp, model.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = model.title,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = model.inkColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
                Surface(
                    shape = CircleShape,
                    color = model.badgeBg,
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = model.icon,
                            contentDescription = null,
                            tint = model.accentColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = model.value,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                color = model.inkColor
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = model.subtitle,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = model.accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 3: Weekly Activity Bar Chart (Soft Teal Mist)
// ----------------------------------------------------------------------------
@Composable
private fun WeeklyActivityChartCard(
    userProgress: UserProgress,
    dbResults: List<TestResultEntity>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PfWeeklyCardBg),
        border = BorderStroke(1.2.dp, PfWeeklyCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = Color(0xFF0F766E),
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Weekly Activity Trend",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF134E4A)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFFF1D6), // Soft Champagne badge
                    border = BorderStroke(1.dp, Color(0xFFE7CA8F))
                ) {
                    Text(
                        text = "Goal: ${SampleData.userProfileState.value.dailyGoalQuestions.coerceAtLeast(30)}/day",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF78350F),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val daysData = remember(dbResults, userProgress) {
                val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                val countsByDay = IntArray(7)
                val sevenDaysAgo = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
                val cal = Calendar.getInstance()
                dbResults.filter { it.timestamp >= sevenDaysAgo }.forEach { res ->
                    cal.timeInMillis = res.timestamp
                    val dow = cal.get(Calendar.DAY_OF_WEEK)
                    val idx = if (dow == Calendar.SUNDAY) 6 else dow - 2
                    if (idx in 0..6) {
                        countsByDay[idx] += (res.correctAnswers + res.wrongAnswers)
                    }
                }
                val todayCal = Calendar.getInstance()
                val todayDow = todayCal.get(Calendar.DAY_OF_WEEK)
                val todayIdx = if (todayDow == Calendar.SUNDAY) 6 else todayDow - 2
                if (countsByDay.sum() == 0 && userProgress.completedQuestionsCount > 0 && todayIdx in 0..6) {
                    countsByDay[todayIdx] = userProgress.completedQuestionsCount
                }
                labels.mapIndexed { i, label -> label to countsByDay[i] }
            }
            val maxQuestions = (daysData.maxOfOrNull { it.second }?.toFloat() ?: 0f).coerceAtLeast(30f)
            val totalWeekQuestions = daysData.sumOf { it.second }
            val peakEntry = daysData.maxByOrNull { it.second }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFEEFAF8), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFFB3E5DE), RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .height(114.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                daysData.forEach { (day, count) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "$count",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F766E)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        val barHeightRatio = if (count > 0) (count / maxQuestions).coerceIn(0.12f, 1f) else 0.08f

                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height((72 * barHeightRatio).dp)
                                .background(
                                    color = Color(0xFF0D9488),
                                    shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                                )
                        )

                        Spacer(modifier = Modifier.height(5.dp))

                        Text(
                            text = day,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF115E59)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFD2EFEA), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (peakEntry != null && peakEntry.second > 0) {
                        "⚡ Peak: ${peakEntry.first} (${peakEntry.second} MCQs)"
                    } else {
                        "⚡ Start practicing to build your trend"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF134E4A),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Text(
                    text = "$totalWeekQuestions This Week",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F766E),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 4: Weak-Topics Targeted Diagnostics (Coral Peach)
// ----------------------------------------------------------------------------
@Composable
private fun WeakTopicsSectionCard(
    currentAppId: String,
    dbResults: List<TestResultEntity>,
    onNavigateToTopic: ((Subject, UnitModel, TopicModel) -> Unit)?,
    onNavigateToSubject: ((Subject) -> Unit)?
) {
    val appSubjects = remember(currentAppId, SampleData.subjectsState.size, SampleData.subjectUpdateRevision.intValue) {
        SampleData.getSubjectsForApp(currentAppId)
    }

    val weakTopics = remember(dbResults, appSubjects) {
        val resultsWithErrors = dbResults.filter { it.wrongAnswers > 0 }
            .sortedBy { it.scorePercentage }
            .take(3)
        if (resultsWithErrors.isNotEmpty()) {
            resultsWithErrors.map { res ->
                val matchedSub = appSubjects.firstOrNull { subj ->
                    res.testTitle.contains(subj.name.take(6), ignoreCase = true) ||
                        subj.units.any { u -> u.topics.any { t -> res.testTitle.contains(t.name, ignoreCase = true) } }
                } ?: appSubjects.firstOrNull()
                val attempted = (res.correctAnswers + res.wrongAnswers).coerceAtLeast(1)
                val acc = ((res.correctAnswers.toFloat() / attempted) * 100f).roundToInt()
                Triple(
                    res.testTitle.ifBlank { "Practice Set" },
                    matchedSub?.name ?: "Syllabus Module",
                    "$acc% Accuracy • ${res.wrongAnswers} Errors"
                )
            }
        } else {
            appSubjects.flatMap { subj ->
                subj.units.flatMap { u ->
                    u.topics.map { t ->
                        val qCount = SampleData.getQuestionsCountForTopic(subj.id, u.id, t.id)
                        Triple(
                            t.name,
                            subj.name,
                            "Not Attempted • $qCount MCQs"
                        )
                    }
                }
            }.take(3)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PfWeakCardBg),
        border = BorderStroke(1.3.dp, PfWeakCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFAD1CD),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PriorityHigh,
                                contentDescription = null,
                                tint = Color(0xFFB91C1C),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Weak Areas Diagnostics",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF7F1D1D)
                        )
                        Text(
                            text = "Focus here to rapidly boost your score",
                            fontSize = 10.5.sp,
                            color = Color(0xFF991B1B).copy(alpha = 0.8f)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFFFAD1CD),
                    border = BorderStroke(1.dp, Color(0xFFF09D95))
                ) {
                    Text(
                        text = "${weakTopics.size} Focus",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF991B1B),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (weakTopics.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFFF1EF), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFF5C0BA), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Complete a practice set to unlock targeted weak-area suggestions.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF7F1D1D),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                val itemRows = listOf(
                    Color(0xFFFFF1EF) to Color(0xFFF5C0BA),
                    Color(0xFFFFF3E6) to Color(0xFFF4C89E),
                    Color(0xFFFCEEF4) to Color(0xFFF2C2D4)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    weakTopics.forEachIndexed { idx, (topicTitle, subjectName, statStr) ->
                        val (rowBg, rowBorder) = itemRows[idx % itemRows.size]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg, RoundedCornerShape(12.dp))
                                .border(BorderStroke(1.dp, rowBorder), RoundedCornerShape(12.dp))
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = topicTitle,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PfInkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$subjectName • $statStr",
                                    fontSize = 10.5.sp,
                                    color = RoseWarning,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFD81B60),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .testTag("weak_topic_practice_btn_$idx")
                                    .clickable {
                                        val matchedSub = appSubjects.firstOrNull {
                                            it.name.equals(subjectName, ignoreCase = true) ||
                                                subjectName.contains(it.name.take(6), ignoreCase = true)
                                        } ?: appSubjects.firstOrNull()

                                        if (matchedSub != null) {
                                            val matchedPair = matchedSub.units.flatMap { u ->
                                                u.topics.map { t -> u to t }
                                            }.firstOrNull { (_, t) ->
                                                t.name.equals(topicTitle, ignoreCase = true) ||
                                                    topicTitle.contains(t.name, ignoreCase = true)
                                            }
                                            val u = matchedPair?.first ?: matchedSub.units.firstOrNull()
                                            val t = matchedPair?.second ?: u?.topics?.firstOrNull()
                                            if (u != null && t != null && onNavigateToTopic != null) {
                                                onNavigateToTopic(matchedSub, u, t)
                                            } else {
                                                onNavigateToSubject?.invoke(matchedSub)
                                            }
                                        }
                                    }
                            ) {
                                Text(
                                    text = "Practice",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 5: Subject-wise Performance Breakdown (Soft Lavender Cloud)
// ----------------------------------------------------------------------------
@Composable
private fun SubjectWisePerformanceCard(
    currentAppId: String,
    dbResults: List<TestResultEntity>,
    onNavigateToSubject: ((Subject) -> Unit)?
) {
    val appSubjects = remember(currentAppId, SampleData.subjectsState.size, SampleData.subjectUpdateRevision.intValue) {
        SampleData.getSubjectsForApp(currentAppId)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PfSubjectsCardBg),
        border = BorderStroke(1.2.dp, PfSubjectsCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = Color(0xFF5B21B6),
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Subject-wise Mastery",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF4C1D95)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFDCD1FA)
                ) {
                    Text(
                        text = "${appSubjects.size} Subjects",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF4C1D95),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val subjectRowPalettes = listOf(
                Color(0xFFFCEEF4) to Color(0xFFF2C2D4), // Soft Blush
                Color(0xFFE7F6F0) to Color(0xFFAADBC7), // Soft Mint
                Color(0xFFFFF5E2) to Color(0xFFEBD097), // Soft Champagne
                Color(0xFFF5F1FE) to Color(0xFFD2C3F4)  // Soft Lilac
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                appSubjects.forEachIndexed { idx, subject ->
                    val (rowBg, rowBorder) = subjectRowPalettes[idx % subjectRowPalettes.size]
                    val subjectResults = remember(dbResults, subject.id, subject.name) {
                        val topicNames = subject.units.flatMap { it.topics }.map { it.name.lowercase() }
                        dbResults.filter { res ->
                            val titleLower = res.testTitle.lowercase()
                            titleLower.contains(subject.name.lowercase()) ||
                                topicNames.any { tName -> tName.isNotBlank() && titleLower.contains(tName) }
                        }
                    }
                    val acc = remember(subjectResults) {
                        val totalAtt = subjectResults.sumOf { it.correctAnswers + it.wrongAnswers }
                        val totalCorr = subjectResults.sumOf { it.correctAnswers }
                        if (totalAtt > 0) ((totalCorr.toFloat() / totalAtt.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
                        else 0
                    }
                    val activeQuestionSig = SampleData.activeQuestionSignature()
                    val questionsCount = remember(subject.id, activeQuestionSig) {
                        SampleData.getQuestionsCountForSubject(subject.id, subject.appId)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg, RoundedCornerShape(12.dp))
                            .border(1.dp, rowBorder, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onNavigateToSubject?.invoke(subject) }
                            .padding(11.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = subject.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = PfInkPrimary,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$acc% Acc",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = if (acc >= 80) EmeraldSuccess else Color(0xFF5B21B6)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        PremiumProgressBar(
                            progress = acc / 100f,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(5.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${subject.units.size} Units • $questionsCount MCQs",
                                fontSize = 10.5.sp,
                                color = PfInkSecondary
                            )
                            Text(
                                text = "Explore Syllabus ➔",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF5B21B6)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 6: Recent Test Performance History (Warm Champagne Silk)
// ----------------------------------------------------------------------------
@Composable
private fun RecentTestResultsCard(
    dbResults: List<TestResultEntity>,
    onNavigateToMockTests: (() -> Unit)?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PfRecentCardBg),
        border = BorderStroke(1.2.dp, PfRecentCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = Color(0xFFB45309),
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Recent Test Attempts",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF78350F)
                    )
                }

                if (dbResults.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFCE2AF)
                    ) {
                        Text(
                            text = "${dbResults.size} Recorded",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF78350F),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (dbResults.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFFEBD6), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFF3C395), RoundedCornerShape(12.dp))
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("📊", fontSize = 24.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "No Mock Tests Attempted Yet",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF78350F)
                    )
                    Text(
                        text = "Take a full-length or topic practice test to generate diagnostics.",
                        fontSize = 11.sp,
                        color = Color(0xFF9A3412),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onNavigateToMockTests?.invoke() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("performance_start_first_test_btn")
                    ) {
                        Text("Start First Test", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            } else {
                val dateFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
                val rowPalettes = listOf(
                    Color(0xFFFFF7E8) to Color(0xFFEAD29E),
                    Color(0xFFE9F6EE) to Color(0xFFAAD9BC),
                    Color(0xFFFCEFF4) to Color(0xFFF1C3D4)
                )
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    dbResults.take(5).forEachIndexed { idx, result ->
                        val (rowBg, rowBorder) = rowPalettes[idx % rowPalettes.size]
                        val pct = result.scorePercentage.roundToInt().coerceIn(0, 100)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg, RoundedCornerShape(12.dp))
                                .border(1.dp, rowBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                val fallbackTestTitle = remember {
                                    "${SampleData.getActiveApp().name.ifBlank { "Exam Prep" }} Mock Test"
                                }
                                Text(
                                    text = result.testTitle.ifBlank { fallbackTestTitle },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PfInkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${dateFormat.format(Date(result.timestamp))} • ${result.correctAnswers}/${result.totalQuestions} Correct",
                                    fontSize = 10.5.sp,
                                    color = PfInkSecondary
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (pct >= 70) Color(0xFFD5F1E0) else Color(0xFFFBD8D8),
                                border = BorderStroke(
                                    1.dp,
                                    if (pct >= 70) Color(0xFF8FD3A8) else Color(0xFFF1A3A3)
                                )
                            ) {
                                Text(
                                    text = "$pct%",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (pct >= 70) EmeraldSuccess else RoseWarning,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
