package com.example.ui.screens
import com.example.ui.theme.LocalAppConfig
import com.example.ui.theme.LocalWindowSizeClass
import com.example.ui.theme.AppLuminousBackground
import com.example.ui.components.MathAndHighlightText
import com.example.ui.components.premiumAnswerFeedback
import com.example.ui.components.premiumTargetAnimation
import com.example.model.HighlightLocation
import com.example.model.PracticeAppearanceSettings
import com.example.model.PracticeEffectType
import com.example.data.SampleData
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import kotlinx.coroutines.launch

import android.content.Context
import android.widget.Toast
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.util.FontCustomizationCategory
import com.example.util.TypographyStudioManager
import com.example.util.PracticeSession
import com.example.util.PracticeSessionManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.Question
import com.example.ui.components.*
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.repository.AppConfigRepository
import com.example.util.FontSettingsManager
import com.example.model.PracticeSectionType
import kotlinx.coroutines.delay

import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun StateLogoEmblem(modifier: Modifier = Modifier.size(36.dp)) {
    val ringColor = remember { Color(0XFF15803D) }
    val bgColor = remember { Color(0XFFFEF08A) }
    val innerRingColor = remember { Color(0XFFEA580C) }
    val coreColor = remember { Color(0XFF1D4ED8) }

    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2
        val center = Offset(size.width / 2, size.height / 2)
        // Outer green ring representing the elegant border
        drawCircle(
            color = ringColor,
            radius = radius,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
        // Inner gold background circle
        drawCircle(
            color = bgColor,
            radius = radius - 3.dp.toPx(),
            center = center
        )
        // Concentric orange inner rings
        drawCircle(
            color = innerRingColor,
            radius = radius - 6.dp.toPx(),
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )
        // Center blue emblem seal core
        drawCircle(
            color = coreColor,
            radius = radius - 10.dp.toPx(),
            center = center
        )
    }
}

@Composable
fun StyledQuestionText(text: String, fontSize: androidx.compose.ui.unit.TextUnit, isDarkMode: Boolean) {
    val annotatedString = remember(text) {
        androidx.compose.ui.text.buildAnnotatedString {
            var cursor = 0
            // Parses text inside single quotes 'something' or **something** to bold red
            val regex = "'([^']+)'|\\*\\*([^*]+)\\*\\*".toRegex()
            val matches = regex.findAll(text)
            for (match in matches) {
                val start = match.range.first
                val end = match.range.last + 1
                if (start > cursor) {
                    append(text.substring(cursor, start))
                }
                val word = match.groupValues[1].takeIf { it.isNotEmpty() } ?: match.groupValues[2]
                pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0XFFDC2626), fontWeight = FontWeight.Bold))
                append(word)
                pop()
                cursor = end
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
    Text(
        text = if (annotatedString.isNotEmpty()) annotatedString else androidx.compose.ui.text.AnnotatedString(text),
        color = if (isDarkMode) Color(0xFFF8FAFC) else Color(0xFF0F172A),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeArenaScreen(
    practiceSessionId: String = "practice-session-default",
    questions: List<Question> = emptyList(),
    title: String = "Practice Arena",
    durationMinutes: Int = 30,
    positiveMarks: Double = 1.0,
    negativeMarks: Double = 1.0,
    initialUserAnswers: Map<String, String> = emptyMap(),
    onAnswerSelected: (Map<String, String>) -> Unit = {},
    onSubmitTest: (Int, Int, Double, Map<String, String>, Int) -> Unit = { _, _, _, _, _ -> },
    isMockTest: Boolean = false,
    showCelebration: Boolean = false,
    initialBookmarkedIds: Set<String> = emptySet(),
    onToggleBookmark: (Question) -> Unit = {},
    onNavigateToHome: (() -> Unit)? = null,
    sectionType: PracticeSectionType? = null,
    initialQuestionIndex: Int = 0,
    preserveQuestionOrder: Boolean = false,
    onAskAiVoiceTutor: ((Question) -> Unit)? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    com.example.ui.components.LightStatusBarIcons()
    val appConfig = LocalAppConfig.current
    val practiceScope = rememberCoroutineScope()
    var isDarkMode by remember { mutableStateOf(false) }
    var pendingExitDestination by remember { mutableStateOf("previous") }
    LaunchedEffect(Unit) {
        isDarkMode = false
    }
    val currentSectionType = remember(sectionType, practiceSessionId, title, appConfig.appId) {
        sectionType ?: when {
            practiceSessionId.contains("current-affairs", ignoreCase = true) ||
            title.contains("Current Affairs", ignoreCase = true) -> PracticeSectionType.CURRENT_AFFAIRS

            practiceSessionId.contains("mock", ignoreCase = true) ||
            title.contains("Mock", ignoreCase = true) -> PracticeSectionType.MOCK_TESTS

            practiceSessionId.contains("bookmark", ignoreCase = true) ||
            title.contains("Bookmark", ignoreCase = true) -> PracticeSectionType.BOOKMARKS

            else -> PracticeSectionType.SETS_SUBTOPICS
        }
    }

    var showAppearanceSettings by remember { mutableStateOf(false) }
    val appearanceVersion by com.example.util.PracticeAppearanceManager.appearanceVersionState
    val isTestModeEnabled = remember(appearanceVersion, isMockTest, context) {
        !isMockTest && com.example.util.PracticeAppearanceManager.isTestModeEnabled(context)
    }
    val hideImmediateFeedback = isMockTest || isTestModeEnabled
    val appSettings = appConfig.advancedFontSettings
    val pa = remember(currentSectionType, showAppearanceSettings, appearanceVersion) {
        com.example.util.PracticeAppearanceManager.getSettingsForSection(context, currentSectionType)
    }
    val activeBurstEffect = remember(pa, currentSectionType) {
        pa.getEffectForSection(currentSectionType)
    }
    val animConfigRevision by com.example.util.AnimationConfigManager.configRevisionCounter
    val animSlowMo by com.example.util.AnimationConfigManager.sandboxSlowMoFactor
    val mcqQuestionSpec = remember(animConfigRevision, appConfig.appId) {
        com.example.util.AnimationConfigManager.resolveSpec(
            target = com.example.model.AnimatableTarget.MCQ_QUESTION_CARDS,
            screenKey = "Practice Arena Screen"
        )
    }

    var savedSession by remember(appConfig.appId, practiceSessionId) { mutableStateOf<PracticeSession?>(null) }
    var isSessionLoaded by remember(appConfig.appId, practiceSessionId) { mutableStateOf(false) }
    LaunchedEffect(appConfig.appId, practiceSessionId) {
        try {
            savedSession = PracticeSessionManager.getSessionAsync(context, practiceSessionId, appConfig.appId)
                ?.takeUnless { it.isCompleted }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("PracticeArena", "Failed to restore practice session $practiceSessionId", e)
        } finally {
            isSessionLoaded = true
        }
    }

    if (questions.isEmpty()) {
        Surface(modifier = Modifier.fillMaxSize(), color = if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF1F5F9)) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF64748B),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No questions available in this set.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isDarkMode) Color(0xFFCBD5E1) else Color(0xFF475569)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onBack) {
                        Text("Go Back")
                    }
                }
            }
        }
        return
    }

    if (!isSessionLoaded) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF1F5F9)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        return
    }

    val restoredQuestions = remember(questions, preserveQuestionOrder, savedSession) {
        val baseQuestions = if (preserveQuestionOrder) {
            questions
        } else {
            // Highly randomize questions and multiple choice options with cryptographic multi-pass shuffle
            questions.map { it.shuffledOptions() }.highlyShuffled()
        }
        val savedQuestionOrder = savedSession?.questionIdsOrder.orEmpty()
        if (savedQuestionOrder.isEmpty()) {
            baseQuestions
        } else {
            val questionsById = baseQuestions.associateBy { it.id }
            savedQuestionOrder.mapNotNull { questionsById[it] } +
                baseQuestions.filterNot { savedQuestionOrder.contains(it.id) }
        }
    }

    var activeQuestions by remember(restoredQuestions) {
        mutableStateOf(
            restoredQuestions.ifEmpty {
                if (preserveQuestionOrder) questions else questions.map { it.shuffledOptions() }.highlyShuffled()
            }
        )
    }
    var currentIndex by remember(
        appConfig.appId,
        practiceSessionId,
        initialQuestionIndex,
        activeQuestions.size,
        savedSession
    ) {
        val restoredIndex = savedSession?.currentQuestionIndex ?: initialQuestionIndex
        mutableStateOf(restoredIndex.coerceIn(0, (activeQuestions.size - 1).coerceAtLeast(0)))
    }
    var isShuffled by remember(appConfig.appId, practiceSessionId) { mutableStateOf(!preserveQuestionOrder) }
    val userAnswers = remember(appConfig.appId, practiceSessionId, savedSession) {
        mutableStateMapOf<String, String>().apply {
            putAll(savedSession?.userAnswers ?: initialUserAnswers)
        }
    }
    var markedForReviewIds by remember(appConfig.appId, practiceSessionId, savedSession) {
        mutableStateOf(savedSession?.markedForReviewIds ?: emptySet())
    }
    var bookmarkedQuestionIds by remember(initialBookmarkedIds, appConfig.appId, practiceSessionId) { mutableStateOf(initialBookmarkedIds) }
    var visitedIndices by remember(appConfig.appId, practiceSessionId) { mutableStateOf(setOf(currentIndex)) }
    var showExitDialog by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var correctAnswerTrigger by remember { mutableStateOf(0) }
    var isInputReady by remember(appConfig.appId, practiceSessionId) { mutableStateOf(true) }

    // Immediately reset and clear burst animation effect whenever current question changes (Next / Previous / Palette)
    LaunchedEffect(currentIndex) {
        correctAnswerTrigger = 0
    }

    fun shuffleQuestions() {
        if (activeQuestions.size > 1) {
            // Thoroughly re-randomize both question sequence and option order with maximum entropy
            activeQuestions = activeQuestions.map { it.shuffledOptions() }.highlyShuffled()
            currentIndex = 0
            visitedIndices = setOf(0)
            isShuffled = true
            Toast.makeText(context, "🔀 Questions & options deeply randomized!", Toast.LENGTH_SHORT).show()
        }
    }

    var questionFontSizeScale by remember { mutableStateOf(1.0f) }
    var autoShowExplanation by remember { mutableStateOf(true) }

    var showFlagDialog by remember { mutableStateOf<Question?>(null) }

    var tts by remember { mutableStateOf<android.speech.tts.TextToSpeech?>(null) }
    DisposableEffect(context) {
        var ttsInstance: android.speech.tts.TextToSpeech? = null
        ttsInstance = android.speech.tts.TextToSpeech(context) { status ->
            if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                ttsInstance?.language = java.util.Locale.getDefault()
            }
        }
        tts = ttsInstance
        onDispose {
            ttsInstance?.stop()
            ttsInstance?.shutdown()
        }
    }

    fun speakText(text: String) {
        try {
            tts?.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, null)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    BackHandler {
        pendingExitDestination = "previous"
        showExitDialog = true
    }

    val view = LocalView.current
    val performSelectionHaptic = {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        Unit
    }

    val performResultHaptic = { isCorrect: Boolean ->
        if (isCorrect) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        Unit
    }
    val totalTimeSeconds = (durationMinutes * 60).coerceAtLeast(30)
    val sessionStartTimestamp = remember(savedSession) {
        savedSession?.startTimestamp ?: System.currentTimeMillis()
    }
    val accumulatedElapsedTime = remember(savedSession) { savedSession?.elapsedTime ?: 0L }
    val secondsDeltaState = remember { mutableStateOf(0L) }
    var isTimerRunning by remember { mutableStateOf(true) }

    LaunchedEffect(isTimerRunning, isSessionLoaded) {
        if (isTimerRunning && isSessionLoaded) {
            val localStart = System.currentTimeMillis() - (secondsDeltaState.value * 1000)
            while (isTimerRunning && isSessionLoaded) {
                delay(1000L)
                val nextDelta = (System.currentTimeMillis() - localStart) / 1000
                if (nextDelta != secondsDeltaState.value) {
                    secondsDeltaState.value = nextDelta
                }
            }
        }
    }

    // Autosave session on changes off the Main Thread
    LaunchedEffect(appConfig.appId, currentIndex, userAnswers.size, markedForReviewIds, activeQuestions, isSessionLoaded) {
        if (isSessionLoaded && !isMockTest && activeQuestions.isNotEmpty()) {
            val currentElapsed = (accumulatedElapsedTime + secondsDeltaState.value).coerceAtLeast(0L)
            val questionIds = activeQuestions.map { it.id }
            val answersCopy = userAnswers.toMap()
            val reviewCopy = markedForReviewIds
            val savedIdx = currentIndex
            val updatedSession = PracticeSession(
                sessionId = practiceSessionId,
                startTimestamp = sessionStartTimestamp,
                elapsedTime = currentElapsed,
                questionIdsOrder = questionIds,
                currentQuestionIndex = savedIdx,
                userAnswers = answersCopy,
                markedForReviewIds = reviewCopy,
                isCompleted = false,
                appId = appConfig.appId,
                practiceType = currentSectionType.name
            )
            PracticeSessionManager.saveSession(context, updatedSession)
        }
    }

    val currentQuestion = activeQuestions.getOrNull(currentIndex) ?: activeQuestions.firstOrNull() ?: return
    val currentSelectedOption = userAnswers[currentQuestion.id]
    val isMarkedForReview = markedForReviewIds.contains(currentQuestion.id)
    val isSaved = currentSelectedOption != null

    // Submission handler
    fun triggerSubmit() {
        if (isSubmitting) return
        isSubmitting = true
        var correct = 0
        var wrong = 0
        var score = 0.0
        activeQuestions.forEach { q ->
            val ans = userAnswers[q.id]
            if (ans != null) {
                if (ans.equals(q.correctOption, ignoreCase = true)) {
                    correct++
                    score += positiveMarks
                } else {
                    wrong++
                    score -= negativeMarks
                }
            }
        }
        val currentElapsed = (accumulatedElapsedTime + secondsDeltaState.value).coerceAtLeast(0L)
        val elapsedSeconds = currentElapsed.coerceAtLeast(1L).toInt()

        if (!isMockTest) {
            val completedSession = PracticeSession(
                sessionId = practiceSessionId,
                startTimestamp = sessionStartTimestamp,
                elapsedTime = currentElapsed,
                questionIdsOrder = activeQuestions.map { it.id },
                currentQuestionIndex = currentIndex,
                userAnswers = userAnswers.toMap(),
                markedForReviewIds = markedForReviewIds,
                completedTimestamp = System.currentTimeMillis(),
                isCompleted = true,
                appId = appConfig.appId,
                practiceType = currentSectionType.name
            )
            PracticeSessionManager.saveSession(context, completedSession)
        }

        onSubmitTest(
            correct,
            wrong,
            score,
            userAnswers,
            elapsedSeconds
        )
    }

    LaunchedEffect(isTimerRunning, totalTimeSeconds, accumulatedElapsedTime, isSessionLoaded) {
        while (isTimerRunning && isSessionLoaded) {
            val currentElapsed = (accumulatedElapsedTime + secondsDeltaState.value).coerceAtLeast(0L)
            val rem = (totalTimeSeconds - currentElapsed).coerceAtLeast(0L).toInt()
            if (rem <= 0) {
                isTimerRunning = false
                Toast.makeText(context, "Time is up! Submitting...", Toast.LENGTH_SHORT).show()
                triggerSubmit()
                break
            }
            delay(1000L)
        }
    }

    val windowSizeClass = LocalWindowSizeClass.current
    val isTabletLayout = windowSizeClass == WindowWidthSizeClass.Expanded || 
                         windowSizeClass == WindowWidthSizeClass.Medium

    AppLuminousBackground(screenName = "Practice Arena Screen") {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                // Floating Card Header with 2 clean rows
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                    contentAlignment = Alignment.TopCenter
                ) {
                val isCompactHeader = maxWidth < 520.dp
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1260.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    border = BorderStroke(1.dp, Lavender.copy(alpha = 0.5f))
                ) {
                    val isBookmarked = activeQuestions.getOrNull(currentIndex)?.id in bookmarkedQuestionIds
                    val utilityActions: @Composable () -> Unit = {
                        if (onAskAiVoiceTutor != null && !isMockTest) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFF3ECFF),
                                border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clickable {
                                        activeQuestions.getOrNull(currentIndex)?.let { q ->
                                            onAskAiVoiceTutor(q)
                                        }
                                    }
                                    .testTag("practice_ai_voice_tutor_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = "Ask AI Voice Tutor",
                                        tint = Color(0xFF7C3AED),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        // Bookmark Button
                        Surface(
                            shape = CircleShape,
                            color = if (isBookmarked) Color(0xFFFEF3C7) else if (isDarkMode) Color(0xFF334155) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (isBookmarked) Color(0xFFF59E0B) else if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clickable {
                                    val currentQ = activeQuestions.getOrNull(currentIndex)
                                    if (currentQ != null) {
                                        onToggleBookmark(currentQ)
                                        if (isBookmarked) {
                                            bookmarkedQuestionIds = bookmarkedQuestionIds - currentQ.id
                                            Toast.makeText(context, "Bookmark removed", Toast.LENGTH_SHORT).show()
                                        } else {
                                            bookmarkedQuestionIds = bookmarkedQuestionIds + currentQ.id
                                            Toast.makeText(context, "Question saved to Room Database!", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = "Bookmark Question",
                                    tint = if (isBookmarked) Color(0xFFD97706) else if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF475569),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }

                        // Appearance Customization Palette Button (Sets, Subtopics, Current Affairs & Bookmarks)
                        if (currentSectionType == PracticeSectionType.SETS_SUBTOPICS ||
                            currentSectionType == PracticeSectionType.CURRENT_AFFAIRS ||
                            currentSectionType == PracticeSectionType.BOOKMARKS) {
                            Surface(
                                shape = CircleShape,
                                color = if (isDarkMode) Color(0xFF334155) else Color(0xFFF1F5F9),
                                border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clickable { showAppearanceSettings = true }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Palette,
                                        contentDescription = "Appearance Settings",
                                        tint = if (isDarkMode) Color(0xFF38BDF8) else Color(0xFF2563EB),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }

                        // Dark / Light Theme Toggle Button
                        Surface(
                            shape = CircleShape,
                            color = if (isDarkMode) Color(0xFF334155) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clickable { isDarkMode = !isDarkMode }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = "Toggle Dark/Light Mode",
                                    tint = if (isDarkMode) Color(0xFFFDE047) else Color(0xFF475569),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Row 1: Primary Controls Header (Back, Home, Title, Actions, Submit)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Left: Consistent Back + Home buttons + Title
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    // 1. Back Button: Return to immediately previous screen
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isDarkMode) Color(0xFF334155) else Color.White,
                                        shadowElevation = 2.dp,
                                        border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(40.dp)
                                            .testTag("practice_back_button")
                                            .clickable {
                                                pendingExitDestination = "previous"
                                                showExitDialog = true
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "Back",
                                                tint = if (isDarkMode) Color.White else Color(0xFF0F172A),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    // 2. Direct Home Shortcut
                                    if (onNavigateToHome != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isDarkMode) Color(0xFF334155) else Color.White,
                                            shadowElevation = 2.dp,
                                            border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF475569) else Color(0xFFDBEAFE)),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(40.dp)
                                                .testTag("practice_home_button")
                                                .clickable {
                                                    pendingExitDestination = "home"
                                                    showExitDialog = true
                                                }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Home,
                                                    contentDescription = "Go to Home",
                                                    tint = Color(0xFF2563EB),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = if (isDarkMode) Color.White else Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            // Right Tools: Utility icons (on tablet/desktop) + Submit Button
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (!isCompactHeader) {
                                    utilityActions()
                                }

                                // Submit Exam Button
                                Button(
                                    onClick = { triggerSubmit() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 38.dp)
                                ) {
                                    Text(
                                        text = "Submit",
                                        color = Color.Black,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            color = if (isDarkMode) Color(0xFF334155).copy(alpha = 0.5f) else Color(0xFFE2E8F0),
                            thickness = 0.8.dp
                        )

                        // Row 2: Exam Metrics & Practice Controls Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isCompactHeader) {
                                utilityActions()
                            }
                            // Timer Pill (Interactive Play/Pause on Tap)
                            QuizTimerPill(
                                accumulatedElapsedTime = accumulatedElapsedTime,
                                secondsDeltaProvider = { secondsDeltaState.value },
                                totalTimeSeconds = totalTimeSeconds,
                                isDarkMode = isDarkMode,
                                isTimerRunning = isTimerRunning,
                                onToggleTimer = { isTimerRunning = !isTimerRunning }
                            )

                            if (!isSessionLoaded) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        PremiumRainbowLoader(
                                            size = RainbowLoaderSize.SMALL,
                                            customDiameter = 16.dp,
                                            showHaloBackdrop = false,
                                            contentDesc = "Restoring MCQ session",
                                            testTag = "practice_session_loading_spinner"
                                        )
                                        Text(
                                            text = "Syncing...",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF64748B)
                                        )
                                    }
                                }
                            }

                            // Progress Count Pill
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FormatListNumbered,
                                        contentDescription = "Progress",
                                        tint = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF64748B),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "${currentIndex + 1}/${activeQuestions.size}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isDarkMode) Color(0xFFF1F5F9) else Color(0xFF0F172A)
                                    )
                                }
                            }

                            // Shuffle Pill Icon
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isShuffled) Color(0xFFEEF2FF) else if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, if (isShuffled) Color(0xFF6366F1) else if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1)),
                                modifier = Modifier.clickable { shuffleQuestions() }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shuffle,
                                        contentDescription = "Randomize questions",
                                        tint = if (isShuffled) Color(0xFF4F46E5) else if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF64748B),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            // Test Mode ON/OFF Toggle Pill (Sets, Subtopics, Current Affairs & Bookmarks)
                            if (!isMockTest) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isTestModeEnabled) Color(0xFF1D4ED8) else if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isTestModeEnabled) Color(0xFF1E40AF) else if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier
                                        .testTag("test_mode_toggle")
                                        .clickable {
                                            val next = !isTestModeEnabled
                                            com.example.util.PracticeAppearanceManager.setTestModeEnabled(context, next)
                                            Toast.makeText(
                                                context,
                                                if (next) "Test Mode ON: Answers & explanations hidden until Submit"
                                                else "Test Mode OFF: Immediate answer feedback enabled",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isTestModeEnabled) Icons.Default.VisibilityOff else Icons.Default.FactCheck,
                                            contentDescription = if (isTestModeEnabled) "Test Mode ON" else "Test Mode OFF",
                                            tint = if (isTestModeEnabled) Color.White else if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF475569),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (isTestModeEnabled) "Test ON" else "Test OFF",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.5.sp
                                            ),
                                            color = if (isTestModeEnabled) Color.White else if (isDarkMode) Color(0xFFF1F5F9) else Color(0xFF0F172A),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // Marks Pill (+1.0 & -0.25)
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                                border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "+${positiveMarks}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = Color(0xFF16A34A)
                                    )
                                    Text(
                                        text = "/",
                                        fontSize = 11.sp,
                                        color = Color.Gray
                                    )
                                    Text(
                                        text = "-${negativeMarks}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = Color(0xFFDC2626)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            val isWide = isTabletLayout || maxWidth >= 600.dp
            
            Column(modifier = Modifier.fillMaxSize()) {

                // Main Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (isMockTest) {
                        if (isWide) {
                            // Desktop side-by-side view exactly like the reference for Mock Tests
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                // Left Question Details (65%)
                                val tabletScrollState = rememberScrollState()
                                LaunchedEffect(currentIndex) {
                                    tabletScrollState.scrollTo(0)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(0.65f)
                                        .fillMaxHeight()
                                        .verticalScroll(tabletScrollState)
                                ) {
                                    AnimatedContent(
                                        targetState = currentIndex,
                                        transitionSpec = {
                                            com.example.ui.components.PremiumAnimationEngine.buildQuizQuestionTransition(
                                                spec = mcqQuestionSpec,
                                                isForward = targetState >= initialState,
                                                slowMoFactor = animSlowMo
                                            )
                                        },
                                        label = "MockTestTabletQuestionTransition"
                                    ) { targetIndex ->
                                        val q = activeQuestions.getOrNull(targetIndex) ?: currentQuestion
                                        val targetSelectedOption = userAnswers[q.id]
                                        val targetIsMarked = markedForReviewIds.contains(q.id)
                                        QuestionDetailPanel(
                                            currentQuestion = q,
                                            currentIndex = targetIndex,
                                            currentSelectedOption = targetSelectedOption,
                                            isMarkedForReview = targetIsMarked,
                                            questionFontSizeScale = questionFontSizeScale,
                                            autoShowExplanation = autoShowExplanation,
                                            isMockTest = isMockTest,
                                            isTestMode = isTestModeEnabled,
                                            practiceAppearance = pa,
                                            onOptionSelected = { key ->
                                                val wasAlreadyAnswered = userAnswers.containsKey(q.id)
                                                if (hideImmediateFeedback || !wasAlreadyAnswered) {
                                                    userAnswers[q.id] = key
                                                    onAnswerSelected(userAnswers.toMap())
                                                    val isCorrect = key.equals(q.correctOption, ignoreCase = true)
                                                    if (!hideImmediateFeedback) {
                                                        performResultHaptic(isCorrect)
                                                        if (!wasAlreadyAnswered) {
                                                            practiceScope.launch {
                                                                com.example.repository.UserProgressRepository.getInstance(context)
                                                                    .recordQuestionAnswered(appConfig.appId, isCorrect)
                                                            }
                                                        }
                                                        if (isCorrect) {
                                                            correctAnswerTrigger++
                                                        }
                                                    }
                                                }
                                            },
                                            onHapticSelection = performSelectionHaptic,
                                            onToggleReview = {
                                                markedForReviewIds = if (targetIsMarked) {
                                                    markedForReviewIds - q.id
                                                } else {
                                                    markedForReviewIds + q.id
                                                }
                                            },
                                            onFlagQuestion = { flgQ -> showFlagDialog = flgQ },
                                            speakText = ::speakText,
                                            onBack = onBack,
                                            isDarkMode = isDarkMode
                                        )
                                    }
                                }

                                // Right Questions list palette (35%)
                                Box(modifier = Modifier.weight(0.35f)) {
                                    QuestionsPalettePanel(
                                        questions = activeQuestions,
                                        currentIndex = currentIndex,
                                        userAnswers = userAnswers,
                                        markedForReviewIds = markedForReviewIds,
                                        visitedIndices = visitedIndices,
                                        onQuestionSelected = { idx ->
                                            currentIndex = idx
                                            visitedIndices = visitedIndices + idx
                                        },
                                        onSubmitClick = { triggerSubmit() }
                                    )
                                }
                            }
                        } else {
                            // Mobile View for Mock Tests: Stacks the panes or allows viewing palette via scroll
                            val scrollState = rememberScrollState()
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AnimatedContent(
                                    targetState = currentIndex,
                                    transitionSpec = {
                                        com.example.ui.components.PremiumAnimationEngine.buildQuizQuestionTransition(
                                            spec = mcqQuestionSpec,
                                            isForward = targetState >= initialState,
                                            slowMoFactor = animSlowMo
                                        )
                                    },
                                    label = "MockTestMobileQuestionTransition"
                                ) { targetIndex ->
                                    val q = activeQuestions.getOrNull(targetIndex) ?: currentQuestion
                                    val targetSelectedOption = userAnswers[q.id]
                                    val targetIsMarked = markedForReviewIds.contains(q.id)
                                    QuestionDetailPanel(
                                        currentQuestion = q,
                                        currentIndex = targetIndex,
                                        currentSelectedOption = targetSelectedOption,
                                        isMarkedForReview = targetIsMarked,
                                        questionFontSizeScale = questionFontSizeScale,
                                        autoShowExplanation = autoShowExplanation,
                                        isMockTest = isMockTest,
                                        isTestMode = isTestModeEnabled,
                                        isInputReady = isInputReady,
                                        practiceAppearance = pa,
                                        onOptionSelected = { key ->
                                            if (!isInputReady) return@QuestionDetailPanel
                                            val wasAlreadyAnswered = userAnswers.containsKey(q.id)
                                            if (hideImmediateFeedback || !wasAlreadyAnswered) {
                                                userAnswers[q.id] = key
                                                onAnswerSelected(userAnswers.toMap())
                                                val isCorrect = key.equals(q.correctOption, ignoreCase = true)
                                                if (!hideImmediateFeedback) {
                                                    performResultHaptic(isCorrect)
                                                    if (!wasAlreadyAnswered) {
                                                        practiceScope.launch {
                                                            com.example.repository.UserProgressRepository.getInstance(context)
                                                                .recordQuestionAnswered(appConfig.appId, isCorrect)
                                                        }
                                                    }
                                                    if (isCorrect) {
                                                        correctAnswerTrigger++
                                                    }
                                                }
                                            }
                                        },
                                        onToggleReview = {
                                            markedForReviewIds = if (targetIsMarked) {
                                                markedForReviewIds - q.id
                                            } else {
                                                markedForReviewIds + q.id
                                            }
                                        },
                                        onFlagQuestion = { flgQ -> showFlagDialog = flgQ },
                                        speakText = ::speakText,
                                        onBack = onBack,
                                        onHapticSelection = performSelectionHaptic,
                                        isDarkMode = isDarkMode
                                    )
                                }
                                
                                QuestionsPalettePanel(
                                    questions = activeQuestions,
                                    currentIndex = currentIndex,
                                    userAnswers = userAnswers,
                                    markedForReviewIds = markedForReviewIds,
                                    visitedIndices = visitedIndices,
                                    onQuestionSelected = { idx ->
                                        currentIndex = idx
                                        visitedIndices = visitedIndices + idx
                                    },
                                    onSubmitClick = { triggerSubmit() }
                                )
                            }
                        }
                    } else {
                        // Standard MCQ Practice Screen: Centered, clean single card view without palette/matrix
                        val scrollState = rememberScrollState()
                        LaunchedEffect(currentIndex) {
                            scrollState.scrollTo(0)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 680.dp)
                                    .verticalScroll(scrollState),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                AnimatedContent(
                                    targetState = currentIndex,
                                    transitionSpec = {
                                        com.example.ui.components.PremiumAnimationEngine.buildQuizQuestionTransition(
                                            spec = mcqQuestionSpec,
                                            isForward = targetState >= initialState,
                                            slowMoFactor = animSlowMo
                                        )
                                    },
                                    label = "StandardMCQQuestionTransition"
                                ) { targetIndex ->
                                    val q = activeQuestions.getOrNull(targetIndex) ?: currentQuestion
                                    val targetSelectedOption = userAnswers[q.id]
                                    val targetIsMarked = markedForReviewIds.contains(q.id)
                                    QuestionDetailPanel(
                                        currentQuestion = q,
                                        currentIndex = targetIndex,
                                        currentSelectedOption = targetSelectedOption,
                                        isMarkedForReview = targetIsMarked,
                                        questionFontSizeScale = questionFontSizeScale,
                                        autoShowExplanation = autoShowExplanation,
                                        isMockTest = isMockTest,
                                        isTestMode = isTestModeEnabled,
                                        isInputReady = isInputReady,
                                        practiceAppearance = pa,
                                        onOptionSelected = { key ->
                                            if (!isInputReady) return@QuestionDetailPanel
                                            val wasAlreadyAnswered = userAnswers.containsKey(q.id)
                                            if (hideImmediateFeedback || !wasAlreadyAnswered) {
                                                userAnswers[q.id] = key
                                                onAnswerSelected(userAnswers.toMap())
                                                val isCorrect = key.equals(q.correctOption, ignoreCase = true)
                                                if (!hideImmediateFeedback) {
                                                    performResultHaptic(isCorrect)
                                                    if (!wasAlreadyAnswered) {
                                                        practiceScope.launch {
                                                            com.example.repository.UserProgressRepository.getInstance(context)
                                                                .recordQuestionAnswered(appConfig.appId, isCorrect)
                                                        }
                                                    }
                                                    if (isCorrect) {
                                                        correctAnswerTrigger++
                                                    }
                                                }
                                            }
                                        },
                                        onToggleReview = {
                                            markedForReviewIds = if (targetIsMarked) {
                                                markedForReviewIds - q.id
                                            } else {
                                                markedForReviewIds + q.id
                                            }
                                        },
                                        onFlagQuestion = { flgQ -> showFlagDialog = flgQ },
                                        speakText = ::speakText,
                                        onBack = onBack,
                                        onHapticSelection = performSelectionHaptic,
                                        isDarkMode = isDarkMode
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Action Bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (isDarkMode) Color(0xFF0F172A) else Color.White,
                    shadowElevation = 12.dp,
                    border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF1E293B) else Color(0xFFE2E8F0))
                ) {
                    if (isMockTest) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Previous Button
                            Button(
                                onClick = {
                                    if (currentIndex > 0) {
                                        currentIndex--
                                        visitedIndices = visitedIndices + currentIndex
                                    }
                                },
                                enabled = currentIndex > 0,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .buttonBounce(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFE2E8F0),
                                    contentColor = Color(0xFF1E293B),
                                    disabledContainerColor = Color(0xFFF1F5F9),
                                    disabledContentColor = Color(0xFF94A3B8)
                                ),
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    tint = if (currentIndex > 0) Color(0xFF1E293B) else Color(0xFF94A3B8),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Prev",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (currentIndex > 0) Color(0xFF1E293B) else Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Mark for Review Button
                            Button(
                                onClick = {
                                    markedForReviewIds = if (isMarkedForReview) {
                                        markedForReviewIds - currentQuestion.id
                                    } else {
                                        markedForReviewIds + currentQuestion.id
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .buttonBounce(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isMarkedForReview) Color(0xFFEDE9FE) else Color(0xFFF8FAFC),
                                    contentColor = if (isMarkedForReview) Color(0xFF6D28D9) else Color(0xFF334155)
                                ),
                                border = BorderStroke(1.dp, if (isMarkedForReview) Color(0xFF8B5CF6) else Color(0xFFCBD5E1)),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Icon(
                                    imageVector = if (isMarkedForReview) Icons.Default.Flag else Icons.Outlined.Flag,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = if (isMarkedForReview) Color(0xFF7C3AED) else Color(0xFF475569)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = if (isMarkedForReview) "Unmark" else "Review",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = if (isMarkedForReview) Color(0xFF6D28D9) else Color(0xFF334155),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Skip Button
                            Button(
                                onClick = {
                                    if (currentIndex < activeQuestions.size - 1) {
                                        currentIndex++
                                        visitedIndices = visitedIndices + currentIndex
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .buttonBounce(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFEF3C7),
                                    contentColor = Color(0xFF92400E)
                                ),
                                border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Icon(Icons.Default.DoubleArrow, contentDescription = null, tint = Color(0xFF92400E), modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Skip",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF92400E),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Save & Next Button
                            val isLastQuestion = currentIndex >= activeQuestions.size - 1
                            Button(
                                onClick = {
                                    if (isLastQuestion) {
                                        triggerSubmit()
                                    } else {
                                        currentIndex++
                                        visitedIndices = visitedIndices + currentIndex
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                                    .buttonBounce(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isLastQuestion) Color(0xFF16A34A) else Color(0xFF2563EB),
                                    contentColor = Color.White
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = if (isLastQuestion) "Submit" else "Save & Next",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = if (isLastQuestion) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    } else {
                        // MCQ Practice: Balanced Previous and Save & Next layout with attractive high-contrast buttons
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Previous Button
                            Button(
                                onClick = {
                                    if (currentIndex > 0) {
                                        currentIndex--
                                        visitedIndices = visitedIndices + currentIndex
                                    }
                                },
                                enabled = currentIndex > 0,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .buttonBounce(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFE2E8F0),
                                    contentColor = Color(0xFF1E293B),
                                    disabledContainerColor = Color(0xFFF1F5F9),
                                    disabledContentColor = Color(0xFF94A3B8)
                                ),
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Previous",
                                    tint = if (currentIndex > 0) Color(0xFF1E293B) else Color(0xFF94A3B8),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Previous",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = if (currentIndex > 0) Color(0xFF1E293B) else Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Save & Next / Submit Button
                            val isLastQ = currentIndex >= activeQuestions.size - 1
                            Button(
                                onClick = {
                                    if (isLastQ) {
                                        triggerSubmit()
                                    } else {
                                        currentIndex++
                                        visitedIndices = visitedIndices + currentIndex
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .buttonBounce(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isLastQ) Color(0xFF16A34A) else Color(0xFF2563EB),
                                    contentColor = Color.White
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = if (isLastQ) "Submit" else "Save & Next",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = if (isLastQ) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Add the new effect overlay scaled by user's Visual Intensity (%)
            com.example.ui.components.PracticeEffectOverlay(
                intensity = (pa.animationIntensity.coerceIn(0, 100) / 50f)
            )

            // Trigger the new animation system based on selected practice effect
            val activeEffectType = remember(activeBurstEffect) { PracticeEffectType.fromNameOrId(activeBurstEffect) }
            LaunchedEffect(correctAnswerTrigger) {
                if (correctAnswerTrigger > 0 && pa.animationIntensity > 0 && activeEffectType != PracticeEffectType.NONE) {
                    com.example.util.PracticeEffectController.triggerEffect(activeEffectType)
                }
            }

            if (isSubmitting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    PremiumRainbowLoadingCard(
                        size = RainbowLoaderSize.MEDIUM,
                        title = if (isMockTest) "Submitting Test..." else "Preparing Results...",
                        subtitle = "Saving your answers & analytics",
                        testTag = "mcq_submit_rainbow_loader"
                    )
                }
            }
        }
    }

    if (showAppearanceSettings && (currentSectionType == PracticeSectionType.SETS_SUBTOPICS || 
                                   currentSectionType == PracticeSectionType.CURRENT_AFFAIRS || 
                                   currentSectionType == PracticeSectionType.BOOKMARKS)) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.White
        ) {
            PracticeAppearancePanel(
                currentSettings = com.example.util.PracticeAppearanceManager.getSettingsForSection(context, currentSectionType),
                targetSection = currentSectionType,
                onSave = { newPracticeSettings ->
                    com.example.util.PracticeAppearanceManager.saveSettingsForSection(context, currentSectionType, newPracticeSettings)
                    showAppearanceSettings = false
                    Toast.makeText(context, "${currentSectionType.displayName} practice appearance applied!", Toast.LENGTH_SHORT).show()
                },
                onReset = {
                    com.example.util.PracticeAppearanceManager.resetSectionToDefault(context, currentSectionType)
                    showAppearanceSettings = false
                    Toast.makeText(context, "${currentSectionType.displayName} appearance reset to default", Toast.LENGTH_SHORT).show()
                },
                onBack = { showAppearanceSettings = false }
            )
        }
    }

    if (showFlagDialog != null) {
        val question = showFlagDialog!!
        FlagQuestionDialog(
            question = question,
            onDismiss = { showFlagDialog = null },
            onSubmitReport = { reason ->
                val report = com.example.model.QuestionReportModel(
                    questionId = question.id,
                    subjectName = com.example.data.SampleData.getSubjectName(question.subjectId),
                    unitName = com.example.data.SampleData.getUnitName(question.subjectId, question.unitId),
                    topicName = com.example.data.SampleData.getTopicName(question.subjectId, question.unitId, question.topicId),
                    questionText = question.questionText,
                    options = question.options,
                    correctOption = question.correctOption,
                    reportReason = reason,
                    reporterEmail = com.example.data.SampleData.sampleUserProfile.email
                )
                com.example.data.SampleData.questionReportsState.add(report)
                
                // Simulate notification to Admin Login Email
                val adminEmail = "sobhadhanaraju1@gmail.com"
                Toast.makeText(context, "Report submitted! Notification sent to $adminEmail", Toast.LENGTH_LONG).show()
                showFlagDialog = null
            }
        )
    }



    // Exit confirmation Dialog
    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White,
            title = {
                Text(
                    "Exit Practice Arena?",
                    fontWeight = FontWeight.Bold,
                    fontSize = LocalAppConfig.current.advancedFontSettings.questionFontSize.sp,
                    color = if (isDarkMode) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                )
            },
            text = {
                Text(
                    "You have answered ${userAnswers.size} out of ${questions.size} questions. Would you like to submit your answers now or leave?",
                    fontSize = LocalAppConfig.current.advancedFontSettings.explanationFontSize.sp,
                    color = if (isDarkMode) Color(0xFFCBD5E1) else Color(0xFF475569)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExitDialog = false
                        triggerSubmit()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0XFF2563EB)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Submit Test")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showExitDialog = false
                        if (pendingExitDestination == "home" && onNavigateToHome != null) {
                            onNavigateToHome()
                        } else {
                            onBack()
                        }
                    }) {
                        Text("Exit", color = Color(0XFFE11D48))
                    }
                    TextButton(onClick = { showExitDialog = false }) {
                        Text("Cancel", color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF64748B))
                    }
                }
            }
        )
    }
    }
}

@Composable
fun QuestionDetailPanel(
    currentQuestion: Question,
    currentIndex: Int,
    currentSelectedOption: String?,
    isMarkedForReview: Boolean,
    questionFontSizeScale: Float = 1.0f,
    autoShowExplanation: Boolean = true,
    isMockTest: Boolean = false,
    isTestMode: Boolean = false,
    isInputReady: Boolean = true,
    onOptionSelected: (String) -> Unit,
    onHapticSelection: () -> Unit,
    onToggleReview: () -> Unit,
    onFlagQuestion: (Question) -> Unit = {},
    speakText: (String) -> Unit = {},
    onBack: () -> Unit = {},
    isDarkMode: Boolean,
    practiceAppearance: PracticeAppearanceSettings? = null
) {
    val hideFeedback = isMockTest || isTestMode
    val context = LocalContext.current
    val pa = practiceAppearance ?: com.example.util.PracticeAppearanceManager.getSettingsForSection(
        context,
        if (isMockTest) com.example.model.PracticeSectionType.MOCK_TESTS else com.example.model.PracticeSectionType.SETS_SUBTOPICS
    )
    val isSets = currentQuestion.setName.isNotBlank()

    // Instant Multilingual Resolution (zero reload, preserves currentIndex, selectedOption, bookmarks & timer)
    val selectedLangCode by com.example.util.MultilingualExamManager.selectedLanguageCode.collectAsState()
    val visibilityConfig by com.example.util.MultilingualExamManager.visibilityConfig.collectAsState()
    val activeExamId by com.example.util.MultilingualExamManager.activeExamId.collectAsState()
    val unifiedExams by com.example.util.MultilingualExamManager.unifiedExams.collectAsState()
    val activeTenantId by SampleData.currentActiveAppId
    val activeExamConfig = remember(unifiedExams, activeExamId, currentQuestion.appId) {
        val resolvedId = com.example.util.MultilingualExamManager.resolveUnifiedExamIdForApp(currentQuestion.appId)
        unifiedExams.firstOrNull { it.examId.equals(resolvedId, ignoreCase = true) }
            ?: unifiedExams.firstOrNull { it.examId == activeExamId }
            ?: com.example.util.MultilingualExamManager.getActiveExam()
    }
    val isCurrentAffairsQuestion = currentQuestion.subjectId == "subj-current-affairs"
    val supportedExamLanguages = remember(activeExamConfig, activeTenantId, currentQuestion, isCurrentAffairsQuestion, visibilityConfig) {
        if (isCurrentAffairsQuestion) {
            com.example.util.CurrentAffairsTranslationManager.getApprovedStudentLanguagesForCaQuestions(
                appId = activeTenantId,
                questions = listOf(currentQuestion)
            )
        } else {
            com.example.util.MultilingualExamManager.getReaderLanguagesForExam(
                examIdOrAppId = activeExamConfig.examId,
                respectStudentVisibility = true
            )
        }
    }
    val effectiveSelectedLangCode = remember(selectedLangCode, supportedExamLanguages) {
        if (supportedExamLanguages.any { it.code.equals(selectedLangCode, ignoreCase = true) }) {
            selectedLangCode
        } else {
            "en"
        }
    }
    val resolvedMcq = remember(currentQuestion, effectiveSelectedLangCode, visibilityConfig) {
        com.example.util.MultilingualExamManager.resolveLocalizedMcq(
            question = currentQuestion,
            requestedLanguageCode = effectiveSelectedLangCode,
            requireVerified = true,
            bypassVisibilityCheck = false
        )
    }

    val containerBg = if (isDarkMode) {
        Color(0xFF1E293B)
    } else if (isMockTest) {
        Color.White
    } else {
        Color(pa.screenBgColor)
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerBg),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, Color(0XFFF3E8FF)) // Light lavender border
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Multi-color thin gradient strip at the top border of the card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0XFF3B82F6), // Blue
                                Color(0XFF8B5CF6), // Purple
                                Color(0XFFEC4899), // Pink
                                Color(0XFFF59E0B)  // Orange
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 18.dp)
            ) {
                // Instant 1-Tap Language Switcher Row (displays ONLY the 2 supported languages for active exam)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(activeExamConfig.accentColorHex).copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color(activeExamConfig.accentColorHex).copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "Q${currentIndex + 1} • ${activeExamConfig.shortName}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(activeExamConfig.accentColorHex),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }

                    com.example.ui.components.InstantLanguageSwitcher(
                        supportedLanguages = supportedExamLanguages,
                        selectedLanguageCode = effectiveSelectedLangCode,
                        accentColor = Color(activeExamConfig.accentColorHex),
                        compact = true,
                        onLanguageSelected = { newCode ->
                            com.example.util.MultilingualExamManager.setSelectedLanguage(
                                context = context,
                                languageCode = newCode,
                                examId = activeExamConfig.examId
                            )
                        }
                    )
                }

                // Editorial verification notice when translation is pending admin review
                if (!resolvedMcq.isExactLanguageMatch && effectiveSelectedLangCode != "en") {
                    val requestedLangName = com.example.model.SupportedLanguageCatalog.findByCode(effectiveSelectedLangCode).nativeLabel
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (effectiveSelectedLangCode == "te") {
                                    "ఈ ప్రశ్నకు తెలుగు అనువాదం అడ్మిన్ పరిశీలనలో ఉంది. అడ్మిన్ వెరిఫై చేసిన తర్వాత మాత్రమే కనపడుతుంది (ప్రస్తుతం ధృవీకరించిన ఇంగ్లీషులో ప్రదర్శిస్తున్నాము)."
                                } else if (effectiveSelectedLangCode == "hi") {
                                    "इस प्रश्न का हिंदी अनुवाद एडमिन समीक्षा में है। एडमिन सत्यापन के बाद ही उपलब्ध होगा (वर्तमान में अंग्रेजी में प्रदर्शित)।"
                                } else {
                                    "Verified $requestedLangName translation pending Admin verification — displaying verified English content."
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF92400E),
                                lineHeight = 15.sp
                            )
                        }
                    }
                }

                val mcqLayoutDirection = androidx.compose.ui.unit.LayoutDirection.Ltr

                // Question Header Card + Options + Explanation
                CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides mcqLayoutDirection) {

                // Question Header Card
                val qCardBg = Color(pa.questionBgColor)
                val qCardTextColor = Color(pa.questionTextColor)
                val qCardBorderColor = Color(pa.questionBorderColor)

                Surface(
                    shape = RoundedCornerShape(pa.questionCornerRadius.dp),
                    color = qCardBg,
                    border = BorderStroke(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(listOf(qCardBorderColor, qCardBorderColor.copy(alpha = 0.6f), Color(0xFFFDE68A)))
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .premiumTargetAnimation(
                            target = com.example.model.AnimatableTarget.MCQ_QUESTION_CARDS,
                            screenKey = "Practice Arena",
                            visible = true,
                            index = 0
                        ),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Orange "Q" badge matching reference image
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFFF9800), Color(0xFFF57C00))
                                    ),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Q",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        // Vertical Divider
                        Box(
                            modifier = Modifier
                                .width(1.5.dp)
                                .height(30.dp)
                                .background(Color(0xFFF59E0B).copy(alpha = 0.4f))
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        MathAndHighlightText(
                            text = resolvedMcq.questionText,
                            highlights = currentQuestion.questionHighlights,
                            location = if (isSets) HighlightLocation.SETS_QUESTION else HighlightLocation.SUBTOPICS_QUESTION,
                            highlightConfig = LocalAppConfig.current.questionHighlightConfig,
                            color = qCardTextColor,
                            fontSize = (pa.questionFontSize * questionFontSizeScale).sp,
                            fontFamily = com.example.ui.theme.resolveDisplayFontFamilyForLanguage(resolvedMcq.resolvedLanguageCode)
                                ?: getFontFamily(pa.questionFontFamily),
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Normal,
                            letterSpacing = 0.sp,
                            languageCode = resolvedMcq.resolvedLanguageCode,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Options List
                val optionKeys = remember { listOf("A", "B", "C", "D") }
                val hasAnswered = currentSelectedOption != null
                val optionSpec = com.example.util.AnimationConfigManager.resolveSpec(
                    target = com.example.model.AnimatableTarget.MCQ_OPTION_CARDS,
                    screenKey = "Practice Arena"
                )
                val optionSlowMo by com.example.util.AnimationConfigManager.sandboxSlowMoFactor
                val optionColorAnimDuration = if (optionSpec.enabled) {
                    ((optionSpec.durationMs * 0.4f) / optionSlowMo.coerceIn(0.15f, 2f)).toInt().coerceIn(45, 350)
                } else 0
                val optionColorEasing = com.example.ui.components.PremiumAnimationEngine.resolveEasing(optionSpec.easingCurve)

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    optionKeys.forEachIndexed { optIdx, key ->
                        val optionText = resolvedMcq.options[key] ?: currentQuestion.options[key] ?: ""
                        if (optionText.isNotEmpty()) {
                            val isCorrectOption = key.equals(currentQuestion.correctOption, ignoreCase = true)
                            val isUserSelection = currentSelectedOption == key

                            // High contrast colors ensuring unselected options remain 100% visible and readable
                            val defaultOptionBg = if (isDarkMode) Color(0xFF1E293B) else Color(pa.optionBgColor)
                            val defaultOptionText = if (isDarkMode) Color(0xFFF1F5F9) else Color(pa.optionTextColor)
                            val defaultBorder = if (isDarkMode) Color(0xFF475569) else Color(pa.optionBorderColor)

                            val targetBgColor = when {
                                !hasAnswered -> defaultOptionBg
                                hideFeedback && isUserSelection -> if (isDarkMode) Color(0xFF1E3A8A) else Color(0xFFEFF6FF)
                                hideFeedback && !isUserSelection -> defaultOptionBg
                                isCorrectOption -> if (isDarkMode) Color(0xFF064E3B) else Color(0xFFDCFCE7)
                                isUserSelection -> if (isDarkMode) Color(0xFF7F1D1D) else Color(0xFFFEE2E2)
                                else -> defaultOptionBg
                            }

                            val targetBorderColor = when {
                                hideFeedback && isUserSelection -> if (isDarkMode) Color(0xFF3B82F6) else Color(0xFF2563EB)
                                hideFeedback && !isUserSelection -> defaultBorder
                                !hasAnswered -> defaultBorder
                                isCorrectOption -> if (isDarkMode) Color(0xFF10B981) else Color(0xFF16A34A)
                                isUserSelection -> if (isDarkMode) Color(0xFFEF4444) else Color(0xFFDC2626)
                                else -> defaultBorder
                            }

                            val targetTextColor = when {
                                hideFeedback && isUserSelection -> if (isDarkMode) Color.White else Color(0xFF1E40AF)
                                hideFeedback && !isUserSelection -> defaultOptionText
                                !hasAnswered -> defaultOptionText
                                isCorrectOption -> if (isDarkMode) Color(0xFFECFDF5) else Color(0xFF14532D)
                                isUserSelection -> if (isDarkMode) Color(0xFFFEF2F2) else Color(0xFF991B1B)
                                else -> defaultOptionText // 100% opacity, crisp & readable
                            }

                            val targetBorderWidth = when {
                                hideFeedback && isUserSelection -> 2.dp
                                !hideFeedback && hasAnswered && (isCorrectOption || isUserSelection) -> 2.dp
                                else -> pa.optionBorderWidth.dp
                            }

                            val rightIcon = when {
                                hideFeedback -> null
                                !hasAnswered -> null
                                isCorrectOption -> Icons.Default.Check
                                isUserSelection -> Icons.Default.Close
                                else -> null
                            }

                            // Smooth color transitions for options connected to MCQ_OPTION_CARDS timing
                            val animatedBgColor by animateColorAsState(
                                targetValue = targetBgColor,
                                animationSpec = if (optionColorAnimDuration == 0) snap() else tween(optionColorAnimDuration, easing = optionColorEasing),
                                label = "BgAnim"
                            )
                            val animatedBorderColor by animateColorAsState(
                                targetValue = targetBorderColor,
                                animationSpec = if (optionColorAnimDuration == 0) snap() else tween(optionColorAnimDuration, easing = optionColorEasing),
                                label = "BorderAnim"
                            )
                            val animatedTextColor by animateColorAsState(
                                targetValue = targetTextColor,
                                animationSpec = if (optionColorAnimDuration == 0) snap() else tween(optionColorAnimDuration, easing = optionColorEasing),
                                label = "TextAnim"
                            )
                            val fixedBorderWidth = pa.optionBorderWidth.dp.coerceAtLeast(1.5.dp)
                            val optionInteractionSource = remember(currentQuestion.id, key) {
                                androidx.compose.foundation.interaction.MutableInteractionSource()
                            }
                            val showOptionFeedback = !hideFeedback && hasAnswered && (isUserSelection || isCorrectOption)

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .premiumTargetAnimation(
                                        target = com.example.model.AnimatableTarget.MCQ_OPTION_CARDS,
                                        index = optIdx,
                                        screenKey = "Practice Arena",
                                        triggerKey = currentQuestion.id
                                    )
                                    .premiumAnswerFeedback(
                                        isSelected = showOptionFeedback,
                                        isCorrect = if (showOptionFeedback) isCorrectOption else null,
                                        triggerKey = "${currentQuestion.id}_${currentSelectedOption ?: ""}"
                                    )
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(pa.optionCornerRadius.dp),
                                    color = animatedBgColor,
                                    border = BorderStroke(
                                        width = fixedBorderWidth,
                                        brush = Brush.linearGradient(listOf(animatedBorderColor, animatedBorderColor.copy(alpha = 0.85f), Color(0xFFE2E8F0)))
                                    ),
                                    shadowElevation = 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("practice_option_$key")
                                        .premiumCardInteraction(
                                            target = com.example.model.AnimatableTarget.MCQ_OPTION_CARDS,
                                            interactionSource = optionInteractionSource
                                        )
                                        .clickable(
                                            enabled = isInputReady && (hideFeedback || !hasAnswered),
                                            interactionSource = optionInteractionSource,
                                            indication = ripple()
                                        ) {
                                            if (isInputReady && (hideFeedback || !hasAnswered)) {
                                                onOptionSelected(key)
                                                onHapticSelection()
                                                com.example.util.McqAudioHapticsManager.triggerOptionVibration(context)
                                                if (!hideFeedback && key.equals(currentQuestion.correctOption, ignoreCase = true)) {
                                                    com.example.util.McqAudioHapticsManager.playCorrectSound(context)
                                                }
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Option Badge (A, B, C, D)
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .background(
                                                    when {
                                                        !hideFeedback && hasAnswered && isCorrectOption -> Brush.linearGradient(listOf(Color(0xFF16A34A), Color(0xFF15803D)))
                                                        !hideFeedback && hasAnswered && isUserSelection -> Brush.linearGradient(listOf(Color(0xFFDC2626), Color(0xFFB91C1C)))
                                                        hideFeedback && isUserSelection -> Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF1D4ED8)))
                                                        else -> Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF1D4ED8)))
                                                    },
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$key)",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        // Vertical Divider
                                        Box(
                                            modifier = Modifier
                                                .width(1.5.dp)
                                                .height(28.dp)
                                                .background(Color(0xFF38BDF8).copy(alpha = 0.4f))
                                        )

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Box(modifier = Modifier.weight(1f)) {
                                            MathAndHighlightText(
                                                text = optionText,
                                                highlights = emptyList(),
                                                location = if (isSets) HighlightLocation.SETS_OPTION else HighlightLocation.SUBTOPICS_OPTION,
                                                highlightConfig = LocalAppConfig.current.questionHighlightConfig,
                                                fontSize = pa.optionFontSize.sp,
                                                fontFamily = com.example.ui.theme.resolveDisplayFontFamilyForLanguage(
                                                    languageCode = resolvedMcq.resolvedLanguageCode,
                                                    preferCompactUi = true
                                                ) ?: getFontFamily(pa.optionFontFamily),
                                                fontWeight = FontWeight.Bold,
                                                fontStyle = FontStyle.Normal,
                                                letterSpacing = 0.sp,
                                                color = animatedTextColor,
                                                languageCode = resolvedMcq.resolvedLanguageCode,
                                                preferCompactUi = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        // Right indicator matching reference in fixed 26.dp container
                                        Box(
                                            modifier = Modifier.size(26.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (rightIcon != null) {
                                                if (isCorrectOption && !hideFeedback) {
                                                    com.example.ui.components.ElegantAnimatedCheckmark(
                                                        visible = true,
                                                        size = 26.dp,
                                                        badgeColor = Color(0xFF16A34A),
                                                        checkmarkColor = Color.White
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(26.dp)
                                                            .background(
                                                                Color(0xFFDC2626),
                                                                CircleShape
                                                            ),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = rightIcon,
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .border(2.dp, Color(0xFF0284C7), CircleShape)
                                                )
                                            }
                                        }
                                    }
                                }

                                
                            }
                        }
                    }
                }

                // Explanation Box: Visible only when immediate feedback is enabled (not Mock Test or Test Mode), user answered, and explanation exists
                val resolvedExplanation = resolvedMcq.explanation
                val hasValidExplanation = !resolvedExplanation.isNullOrBlank() &&
                        resolvedExplanation.trim().lowercase() != "no explanation available for this question." &&
                        resolvedExplanation.trim().lowercase() != "no explanation available."

                if (!hideFeedback && hasAnswered && autoShowExplanation && hasValidExplanation) {
                    Spacer(modifier = Modifier.height(20.dp))

                    var isExplanationVisible by remember { mutableStateOf(true) }

                    Surface(
                        shape = RoundedCornerShape(pa.explanationCornerRadius.dp),
                        color = Color(pa.explanationBgColor),
                        border = BorderStroke(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF059669), Color(0xFFF59E0B)))
                        ),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .premiumTargetAnimation(
                                target = com.example.model.AnimatableTarget.EXPLANATION_PANEL,
                                screenKey = "Practice Arena",
                                visible = true,
                                index = 0
                            )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Orange document/bulb badge
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFFFF9800), Color(0xFFF57C00))
                                                ),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lightbulb,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    // Vertical Divider
                                    Box(
                                        modifier = Modifier
                                            .width(1.5.dp)
                                            .height(28.dp)
                                            .background(Color(0xFFF59E0B).copy(alpha = 0.4f))
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    val resolvedExplanationFontFamily = getFontFamily(pa.explanationFontFamily)
                                    Text(
                                        text = "Explanation:",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        fontFamily = resolvedExplanationFontFamily,
                                        color = Color(pa.explanationTextColor)
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val explanationActionFontFamily = getFontFamily(pa.explanationFontFamily)
                                    // Listen button
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.clickable {
                                            val explanationToSpeak = resolvedExplanation ?: "Explanation."
                                            speakText(explanationToSpeak)
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VolumeUp,
                                            contentDescription = "Listen Explanation",
                                            tint = Color(pa.explanationTextColor),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Listen",
                                            fontSize = (pa.explanationFontSize - 1f).coerceAtLeast(11f).sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = explanationActionFontFamily,
                                            color = Color(pa.explanationTextColor)
                                        )
                                    }

                                    // Hide/Show toggle button
                                    Text(
                                        text = if (isExplanationVisible) "Hide ^" else "Show v",
                                        fontSize = (pa.explanationFontSize - 1f).coerceAtLeast(11f).sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = explanationActionFontFamily,
                                        color = Color(pa.explanationTextColor),
                                        modifier = Modifier.clickable {
                                            isExplanationVisible = !isExplanationVisible
                                        }
                                    )
                                }
                            }

                            if (isExplanationVisible) {
                                Spacer(modifier = Modifier.height(10.dp))
                                RichVisualExplanationView(
                                    explanationText = resolvedExplanation ?: "No explanation available for this question.",
                                    highlights = currentQuestion.explanationHighlights,
                                    fontSize = pa.explanationFontSize.sp,
                                    fontFamily = com.example.ui.theme.resolveDisplayFontFamilyForLanguage(resolvedMcq.resolvedLanguageCode)
                                        ?: getFontFamily(pa.explanationFontFamily),
                                    fontWeight = FontWeight.Normal,
                                    fontStyle = FontStyle.Normal,
                                    letterSpacing = 0.sp,
                                    textColor = Color(pa.explanationTextColor),
                                    languageCode = resolvedMcq.resolvedLanguageCode,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                Spacer(modifier = Modifier.height(18.dp))
                } // End CompositionLocalProvider(LocalLayoutDirection)

                // Links Row at bottom of question card
                if (!isMockTest) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Flag Question button
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable {
                                onFlagQuestion(currentQuestion)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.OutlinedFlag,
                                contentDescription = "Flag",
                                tint = Color(0XFFE11D48),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Flag Question",
                                fontSize = pa.explanationFontSize.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0XFFE11D48)
                            )
                        }
                    }
                }
            }
        }
    }
}
}

private fun getFontFamily(fontName: String?): androidx.compose.ui.text.font.FontFamily {
    return TypographyStudioManager.resolveFontFamily(fontName)
}

/**
 * Fast, non-blocking randomization of question sequence with high performance.
 */
private fun <T> List<T>.highlyShuffled(): List<T> {
    if (size <= 1) return this
    val list = this.toMutableList()
    list.shuffle(kotlin.random.Random)
    return list
}

@Composable
private fun QuizTimerPill(
    accumulatedElapsedTime: Long,
    secondsDeltaProvider: () -> Long,
    totalTimeSeconds: Int,
    isDarkMode: Boolean,
    isTimerRunning: Boolean,
    onToggleTimer: () -> Unit
) {
    val currentTotalElapsed = (accumulatedElapsedTime + secondsDeltaProvider()).coerceAtLeast(0L)
    val remainingSeconds = (totalTimeSeconds - currentTotalElapsed).coerceAtLeast(0L).toInt()
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (remainingSeconds < 120 && remainingSeconds > 0) Color(0xFFFEE2E2) else if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, if (remainingSeconds < 120 && remainingSeconds > 0) Color(0xFFEF4444) else if (isDarkMode) Color(0xFF475569) else Color(0xFFCBD5E1)),
        modifier = Modifier.clickable { onToggleTimer() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isTimerRunning) Icons.Outlined.AccessTime else Icons.Default.PlayArrow,
                contentDescription = "Timer",
                tint = if (remainingSeconds < 120 && remainingSeconds > 0) Color(0xFFDC2626) else if (isDarkMode) Color(0xFF38BDF8) else Color(0xFF2563EB),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = String.format("%02d:%02d:%02d", remainingSeconds / 3600, (remainingSeconds % 3600) / 60, remainingSeconds % 60),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (remainingSeconds < 120 && remainingSeconds > 0) Color(0xFF991B1B) else if (isDarkMode) Color(0xFFF1F5F9) else Color(0xFF0F172A)
            )
        }
    }
}

