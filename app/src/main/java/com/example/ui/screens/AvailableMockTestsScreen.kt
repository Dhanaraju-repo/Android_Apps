package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.GeneratedMockTest
import com.example.model.MockTestAttemptRecord
import com.example.model.MockTestMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class MockTestPastelTone(
    val gradientStart: Color,
    val gradientEnd: Color,
    val border: Color,
    val accent: Color,
    val pillBg: Color,
    val statsBg: Color
)

private val MockTestPastelPalette = listOf(
    MockTestPastelTone(
        gradientStart = Color(0xFFEEF6FF),
        gradientEnd = Color(0xFFE0EFFF),
        border = Color(0xFF93C5FD),
        accent = Color(0xFF1D4ED8),
        pillBg = Color(0xFFDBEAFE),
        statsBg = Color(0xFFF8FBFF)
    ),
    MockTestPastelTone(
        gradientStart = Color(0xFFECFDF5),
        gradientEnd = Color(0xFFD9FBE9),
        border = Color(0xFF6EE7B7),
        accent = Color(0xFF047857),
        pillBg = Color(0xFFD1FAE5),
        statsBg = Color(0xFFF7FEFA)
    ),
    MockTestPastelTone(
        gradientStart = Color(0xFFF6F1FF),
        gradientEnd = Color(0xFFEDE4FF),
        border = Color(0xFFC4B5FD),
        accent = Color(0xFF6D28D9),
        pillBg = Color(0xFFEDE9FE),
        statsBg = Color(0xFFFAF7FF)
    ),
    MockTestPastelTone(
        gradientStart = Color(0xFFFFF6EB),
        gradientEnd = Color(0xFFFFEAD5),
        border = Color(0xFFFDBA74),
        accent = Color(0xFFC2410C),
        pillBg = Color(0xFFFFEDD5),
        statsBg = Color(0xFFFFFAF4)
    ),
    MockTestPastelTone(
        gradientStart = Color(0xFFFDF2F8),
        gradientEnd = Color(0xFFFBE2F0),
        border = Color(0xFFF9A8D4),
        accent = Color(0xFFBE185D),
        pillBg = Color(0xFFFCE7F3),
        statsBg = Color(0xFFFFF7FB)
    ),
    MockTestPastelTone(
        gradientStart = Color(0xFFFFFAEA),
        gradientEnd = Color(0xFFFEF0C7),
        border = Color(0xFFFCD34D),
        accent = Color(0xFFB45309),
        pillBg = Color(0xFFFEF3C7),
        statsBg = Color(0xFFFFFDF5)
    )
)

@Composable
fun AvailableMockTestsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToGenerator: () -> Unit,
    onStartTest: (GeneratedMockTest) -> Unit,
    onResumeTest: (GeneratedMockTest) -> Unit,
    onReattemptTest: (GeneratedMockTest) -> Unit,
    onGenerateFreshTest: (GeneratedMockTest) -> Unit = {},
    onViewResult: (GeneratedMockTest) -> Unit,
    onNavigateToSubscription: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                isAppearanceLightStatusBars = true
            }
        }
    }
    val activeApp = SampleData.getActiveApp()
    val userProfile = SampleData.userProfileState.value

    // Currently selected category (null = 1st screen with 3 category cards)
    var selectedCategory by remember { mutableStateOf<MockTestMode?>(null) }
    
    // Status filter state for the selected category
    var selectedStatusFilter by remember { mutableStateOf("ALL") }

    var testToDelete by remember { mutableStateOf<GeneratedMockTest?>(null) }
    var historyTestDialog by remember { mutableStateOf<GeneratedMockTest?>(null) }
    var testMenuExpandedId by remember { mutableStateOf<String?>(null) }

    // Intercept hardware back button
    BackHandler {
        if (selectedCategory != null) {
            selectedCategory = null
        } else {
            onNavigateBack()
        }
    }

    val appRepository = remember(activeApp.id) {
        com.example.repository.AppRepository(com.example.db.AppDatabase.getDatabase(context), activeApp.id)
    }

    // Dynamic user-specific mock test filtering (isolated by app & user)
    val allMockTestsSnapshot = SampleData.generatedMockTestsState.toList()
    val userTests = remember(allMockTestsSnapshot, activeApp.id, userProfile.email) {
        allMockTestsSnapshot.filter {
            it.appId == activeApp.id || it.appId.isBlank()
        }
    }

    // Category counts dynamically calculated from the database
    val fullLengthTests = remember(userTests) {
        userTests.filter { it.testMode == MockTestMode.FULL_LENGTH }
            .sortedBy { it.createdAt }
    }
    val subjectWiseTests = remember(userTests) {
        userTests.filter { it.testMode == MockTestMode.SUBJECT_WISE }
            .sortedBy { it.createdAt }
    }
    val unitWiseTests = remember(userTests) {
        userTests.filter { it.testMode == MockTestMode.UNIT_WISE }
            .sortedBy { it.createdAt }
    }
    val topicWiseTests = remember(userTests) {
        userTests.filter { it.testMode == MockTestMode.TOPIC_WISE }
            .sortedBy { it.createdAt }
    }

    // Active category tests list
    val currentCategoryTests = when (selectedCategory) {
        MockTestMode.FULL_LENGTH -> fullLengthTests
        MockTestMode.SUBJECT_WISE -> subjectWiseTests
        MockTestMode.UNIT_WISE -> unitWiseTests
        MockTestMode.TOPIC_WISE -> topicWiseTests
        null -> emptyList()
    }

    // Filter tests by selected status
    val filteredCategoryTests = remember(selectedCategory, selectedStatusFilter, currentCategoryTests) {
        when (selectedStatusFilter) {
            "COMPLETED" -> currentCategoryTests.filter { it.status == "Completed" }
            "CONTINUING" -> currentCategoryTests.filter { 
                it.status == "In Progress" || it.status == "Continuing" || (it.status != "Completed" && it.userAnswers.isNotEmpty()) 
            }
            "NOT ATTEMPTED" -> currentCategoryTests.filter { 
                it.status != "Completed" && it.status != "In Progress" && it.status != "Continuing" && it.userAnswers.isEmpty() 
            }
            else -> currentCategoryTests
        }
    }

    // Dialog for displaying attempt history of a specific mock test
    if (historyTestDialog != null) {
        MockTestAttemptHistoryDialog(
            test = historyTestDialog!!,
            onDismiss = { historyTestDialog = null },
            onViewAttemptReport = { record: MockTestAttemptRecord ->
                val reviewTest = historyTestDialog!!.copy(
                    score = record.score,
                    correctAnswers = record.correctAnswers,
                    wrongAnswers = record.wrongAnswers,
                    unanswered = record.unanswered,
                    timeTakenSeconds = record.timeTakenSeconds
                )
                onViewResult(reviewTest)
            }
        )
    }

    // Confirm Delete Dialog
    val currentTestToDelete = testToDelete
    if (currentTestToDelete != null) {
        AlertDialog(
            onDismissRequest = { testToDelete = null },
            title = { Text("Delete Mock Test?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to remove \"${currentTestToDelete.title}\"? Attempt history will be retained.") },
            confirmButton = {
                Button(
                    onClick = {
                        SampleData.generatedMockTestsState.removeAll { it.id == currentTestToDelete.id }
                        appRepository.deleteMockTest(currentTestToDelete.id)
                        testToDelete = null
                        Toast.makeText(context, "Mock Test removed", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { testToDelete = null }) {
                    Text("Cancel", color = Color(0xFF64748B))
                }
            }
        )
    }

    val activeMockWallpaper = com.example.ui.theme.resolveActiveWallpaperForScreen(
        wallpapers = SampleData.appWallpapersState.toList(),
        rawAppId = activeApp.id,
        screenName = "Mock Test Series"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFFAF5FF), Color(0xFFF2F7FF), Color(0xFFFFF8F0))
                )
            )
    ) {
        if (activeMockWallpaper != null) {
            com.example.ui.components.AppFhdImage(
                imageUrl = activeMockWallpaper.url,
                contentDescription = "Mock Test Series Wallpaper",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                cacheBustKey = "wp_mock_${activeMockWallpaper.id}_${activeMockWallpaper.url.hashCode()}_${activeMockWallpaper.updatedAt}",
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.24f))
            )
        } else {
            // Subtle soft pastel ambient accents
            Box(
                modifier = Modifier
                    .size(360.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 120.dp, y = (-80).dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFFE0E7FF).copy(alpha = 0.50f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .size(340.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = (-100).dp, y = 100.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFFFCE7F3).copy(alpha = 0.45f), Color.Transparent)
                        )
                    )
            )
        }

        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // TOP APP BAR
            TopMockTestsAppBar(
                selectedCategory = selectedCategory,
                onNavigateBack = {
                    if (selectedCategory != null) {
                        selectedCategory = null
                    } else {
                        onNavigateBack()
                    }
                },
                onNavigateToHome = onNavigateToHome,
                onNavigateToGenerator = onNavigateToGenerator
            )

            // BODY: SCREEN 1 (3 Categories) vs SCREEN 2 (Category Mock Test List)
            if (selectedCategory == null) {
                // ==========================================
                // 1. FIRST SCREEN — 3 MOCK TEST CATEGORIES
                // ==========================================
                MockTestCategoriesHomeScreen(
                    fullLengthCount = fullLengthTests.size,
                    subjectWiseCount = subjectWiseTests.size,
                    unitWiseCount = unitWiseTests.size,
                    topicWiseCount = topicWiseTests.size,
                    onSelectCategory = { category ->
                        selectedCategory = category
                        selectedStatusFilter = "ALL" // Reset status filter on enter
                    }
                )
            } else {
                // ==========================================
                // 2. CATEGORY MOCK TEST LIST SCREEN
                // ==========================================
                CategoryMockTestListScreen(
                    category = selectedCategory!!,
                    categoryTests = currentCategoryTests,
                    filteredTests = filteredCategoryTests,
                    selectedStatusFilter = selectedStatusFilter,
                    onSelectStatusFilter = { selectedStatusFilter = it },
                    onStartTest = onStartTest,
                    onResumeTest = onResumeTest,
                    onReattemptTest = onReattemptTest,
                    onGenerateFreshTest = onGenerateFreshTest,
                    onViewResult = onViewResult,
                    onDeleteTest = { testToDelete = it },
                    onViewHistory = { historyTestDialog = it },
                    onNavigateToGenerator = onNavigateToGenerator,
                    onNavigateToSubscription = onNavigateToSubscription
                )
            }
        }
    }
}

/**
 * Top App Bar with back navigation, titles, and create button
 */
@Composable
private fun TopMockTestsAppBar(
    selectedCategory: MockTestMode?,
    onNavigateBack: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToGenerator: () -> Unit
) {
    val titleText = when (selectedCategory) {
        MockTestMode.FULL_LENGTH -> "Full-Length Mock Tests"
        MockTestMode.SUBJECT_WISE -> "Subject-Wise Mock Tests"
        MockTestMode.UNIT_WISE -> "Unit-Wise Mock Tests"
        MockTestMode.TOPIC_WISE -> "Topic-Wise Mock Tests"
        null -> "Mock Tests Available"
    }

    val subtitleText = when (selectedCategory) {
        null -> "Select Category to Practice"
        else -> "Official Exam Format & Evaluation"
    }

    Surface(
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color(0xFFD6CCF7)),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFFF4ECFF),
                        Color(0xFFE9F2FF),
                        Color(0xFFFFF1E6)
                    )
                )
            )
            .testTag("available_mock_tests_top_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        onClick = onNavigateBack,
                        shape = CircleShape,
                        color = Color(0xFFEDE9FE),
                        border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("mock_tests_back_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFF312E81),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        onClick = onNavigateToHome,
                        shape = CircleShape,
                        color = Color(0xFFDBEAFE),
                        border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("mock_tests_home_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Home,
                                contentDescription = "Home",
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = titleText,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF1E1B4B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF5B21B6),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Create Test Button
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF4F46E5), Color(0xFF7C3AED))
                            )
                        )
                        .clickable { onNavigateToGenerator() }
                        .testTag("mock_tests_create_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Create Mock Test",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Create",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

private data class CategoryCardSpec(
    val mode: MockTestMode,
    val title: String,
    val count: Int,
    val description: String,
    val icon: ImageVector,
    val tone: MockTestPastelTone
)

/**
 * Screen 1: Categories Overview with colourful pastel luxury cards & responsive grid
 */
@Composable
private fun MockTestCategoriesHomeScreen(
    fullLengthCount: Int,
    subjectWiseCount: Int,
    unitWiseCount: Int,
    topicWiseCount: Int,
    onSelectCategory: (MockTestMode) -> Unit
) {
    val activeAppId by SampleData.currentActiveAppId
    val cardRev = SampleData.cardImagesUpdateRevision.intValue
    val mockTestCards = remember(activeAppId, cardRev) {
        SampleData.getCardImagesForAppAndType(activeAppId, "MOCK_TEST").filter { it.imageUrl.isNotBlank() }
    }
    val categorySpecs = listOf(
        CategoryCardSpec(
            mode = MockTestMode.FULL_LENGTH,
            title = "FULL-LENGTH MOCK TESTS",
            count = fullLengthCount,
            description = "Complete syllabus mock tests aligned with actual exam pattern, multi-subject weightage, and negative marking.",
            icon = Icons.Default.Assignment,
            tone = MockTestPastelPalette[0]
        ),
        CategoryCardSpec(
            mode = MockTestMode.SUBJECT_WISE,
            title = "SUBJECT-WISE MOCK TESTS",
            count = subjectWiseCount,
            description = "Comprehensive practice focused on individual subjects with deep coverage and balanced question distribution.",
            icon = Icons.Default.MenuBook,
            tone = MockTestPastelPalette[4]
        ),
        CategoryCardSpec(
            mode = MockTestMode.UNIT_WISE,
            title = "UNIT-WISE MOCK TESTS",
            count = unitWiseCount,
            description = "Targeted assessments focusing on core syllabus units to strengthen conceptual mastery and unit-level accuracy.",
            icon = Icons.Default.AccountTree,
            tone = MockTestPastelPalette[1]
        ),
        CategoryCardSpec(
            mode = MockTestMode.TOPIC_WISE,
            title = "TOPIC-WISE MOCK TESTS",
            count = topicWiseCount,
            description = "High-precision practice dedicated to specific topics and key subtopics for pinpoint problem solving.",
            icon = Icons.Default.Psychology,
            tone = MockTestPastelPalette[2]
        )
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWideLayout = maxWidth >= 680.dp
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (mockTestCards.isNotEmpty()) {
                item(key = "admin_mock_test_cards") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        mockTestCards.forEach { cardItem ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBF4)),
                                border = BorderStroke(1.2.dp, Color(0xFFE7D7C1)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("student_mock_test_card_${cardItem.id}")
                            ) {
                                Column {
                                    com.example.ui.components.AppFhdImage(
                                        imageUrl = cardItem.imageUrl,
                                        contentDescription = cardItem.cardTitle,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        preserveAspectRatio = true,
                                        cacheBustKey = "mock_card_${cardItem.id}_${cardRev}_${cardItem.imageUrl.hashCode()}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(176.dp)
                                            .background(Color(0xFFF6F8FF))
                                    )
                                    if (cardItem.cardTitle.isNotBlank()) {
                                        Text(
                                            text = cardItem.cardTitle,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A),
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isWideLayout) {
                items(categorySpecs.chunked(2)) { rowPair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        rowPair.forEachIndexed { idx, spec ->
                            CategorySelectionCard(
                                categoryName = spec.title,
                                testCount = spec.count,
                                description = spec.description,
                                icon = spec.icon,
                                tone = spec.tone,
                                cardIndex = idx,
                                onClick = { onSelectCategory(spec.mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowPair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                itemsIndexed(categorySpecs) { idx, spec ->
                    CategorySelectionCard(
                        categoryName = spec.title,
                        testCount = spec.count,
                        description = spec.description,
                        icon = spec.icon,
                        tone = spec.tone,
                        cardIndex = idx,
                        onClick = { onSelectCategory(spec.mode) }
                    )
                }
            }
        }
    }
}

/**
 * Pastel Luxury Category Card for the First Screen
 */
@Composable
private fun CategorySelectionCard(
    categoryName: String,
    testCount: Int,
    description: String,
    icon: ImageVector,
    tone: MockTestPastelTone,
    cardIndex: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(cardIndex * 50L)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }
    val animAlpha = animProgress.value.coerceIn(0f, 1f)
    val animScale = 0.94f + (0.06f * animProgress.value)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.3.dp, tone.border),
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = animAlpha
                scaleX = animScale
                scaleY = animScale
            }
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(tone.gradientStart, tone.gradientEnd)))
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = tone.pillBg,
                            border = BorderStroke(1.dp, tone.border),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = tone.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = categoryName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                            letterSpacing = 0.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tone.accent
                    ) {
                        Text(
                            text = "$testCount Mock Tests",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = description,
                    fontSize = 12.5.sp,
                    color = Color(0xFF334155),
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "EXPLORE TESTS",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tone.accent,
                        letterSpacing = 0.6.sp
                    )

                    Surface(
                        shape = CircleShape,
                        color = tone.accent,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Screen 2: Dedicated Mock Test List page for the chosen category with status filters
 */
@Composable
private fun CategoryMockTestListScreen(
    category: MockTestMode,
    categoryTests: List<GeneratedMockTest>,
    filteredTests: List<GeneratedMockTest>,
    selectedStatusFilter: String,
    onSelectStatusFilter: (String) -> Unit,
    onStartTest: (GeneratedMockTest) -> Unit,
    onResumeTest: (GeneratedMockTest) -> Unit,
    onReattemptTest: (GeneratedMockTest) -> Unit,
    onGenerateFreshTest: (GeneratedMockTest) -> Unit,
    onViewResult: (GeneratedMockTest) -> Unit,
    onDeleteTest: (GeneratedMockTest) -> Unit,
    onViewHistory: (GeneratedMockTest) -> Unit,
    onNavigateToGenerator: () -> Unit,
    onNavigateToSubscription: () -> Unit = {}
) {
    val filterTabs = listOf("ALL", "COMPLETED", "CONTINUING", "NOT ATTEMPTED")

    // Dynamic counts for each filter chip
    val completedCount = remember(categoryTests) { categoryTests.count { it.status == "Completed" } }
    val continuingCount = remember(categoryTests) { 
        categoryTests.count { it.status == "In Progress" || it.status == "Continuing" || (it.status != "Completed" && it.userAnswers.isNotEmpty()) } 
    }
    val notAttemptedCount = remember(categoryTests) { 
        categoryTests.count { it.status != "Completed" && it.status != "In Progress" && it.status != "Continuing" && it.userAnswers.isEmpty() } 
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWideLayout = maxWidth >= 680.dp
        Column(
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // STATUS FILTER BAR: [ ALL ] [ COMPLETED ] [ CONTINUING ] [ NOT ATTEMPTED ]
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(filterTabs) { tab ->
                    val isSelected = selectedStatusFilter == tab
                    val countForTab = when (tab) {
                        "ALL" -> categoryTests.size
                        "COMPLETED" -> completedCount
                        "CONTINUING" -> continuingCount
                        "NOT ATTEMPTED" -> notAttemptedCount
                        else -> 0
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) Color(0xFF4F46E5) else Color(0xFFF4F1FF),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) Color(0xFF4338CA) else Color(0xFFD6CCF7)
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectStatusFilter(tab) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tab,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                color = if (isSelected) Color.White else Color(0xFF312E81)
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) Color.White.copy(alpha = 0.22f) else Color(0xFFE4DDFC)
                            ) {
                                Text(
                                    text = "$countForTab",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else Color(0xFF4338CA),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // LIST OF MOCK TESTS OR EMPTY STATE
            if (filteredTests.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFF7F4FF),
                        border = BorderStroke(1.2.dp, Color(0xFFD8D0FA)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFEDE9FE),
                                border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                                modifier = Modifier.size(60.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = when (selectedStatusFilter) {
                                            "COMPLETED" -> Icons.Default.CheckCircleOutline
                                            "CONTINUING" -> Icons.Default.PendingActions
                                            "NOT ATTEMPTED" -> Icons.Default.HourglassEmpty
                                            else -> Icons.Default.FolderOpen
                                        },
                                        contentDescription = null,
                                        tint = Color(0xFF5B21B6),
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            val emptyHeading = when (selectedStatusFilter) {
                                "COMPLETED" -> "No Completed Mock Tests"
                                "CONTINUING" -> "No Continuing Mock Tests"
                                "NOT ATTEMPTED" -> "No Not Attempted Mock Tests"
                                else -> "No Mock Tests Available"
                            }

                            val emptyDescription = when (selectedStatusFilter) {
                                "COMPLETED" -> "You haven't completed any mock tests in this category yet. Start a test to see your scores here."
                                "CONTINUING" -> "You have no mock tests currently in progress. Start a new test or resume an existing one."
                                "NOT ATTEMPTED" -> "All available mock tests in this category have already been attempted or completed."
                                else -> "Generate a mock test to see it here."
                            }

                            Text(
                                text = emptyHeading,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = emptyDescription,
                                fontSize = 12.5.sp,
                                color = Color(0xFF475569),
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )

                            Spacer(modifier = Modifier.height(20.dp))

                            Button(
                                onClick = onNavigateToGenerator,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("CREATE MOCK TEST", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    if (isWideLayout) {
                        val rows = filteredTests.chunked(2)
                        itemsIndexed(rows) { rowIdx, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                pair.forEachIndexed { colIdx, test ->
                                    val fallbackIdx = rowIdx * 2 + colIdx
                                    val sequentialIndex = categoryTests.indexOfFirst { it.id == test.id }
                                        .let { if (it >= 0) it + 1 else fallbackIdx + 1 }
                                    MockTestItemCard(
                                        sequentialNumber = sequentialIndex,
                                        test = test,
                                        onStartTest = { onStartTest(test) },
                                        onResumeTest = { onResumeTest(test) },
                                        onReattemptTest = { onReattemptTest(test) },
                                        onGenerateFreshTest = { onGenerateFreshTest(test) },
                                        onViewResult = { onViewResult(test) },
                                        onDeleteTest = { onDeleteTest(test) },
                                        onViewHistory = { onViewHistory(test) },
                                        onNavigateToGenerator = onNavigateToGenerator,
                                        onNavigateToSubscription = onNavigateToSubscription,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        itemsIndexed(filteredTests, key = { _, test -> test.id }) { index, test ->
                            val sequentialIndex = categoryTests.indexOfFirst { it.id == test.id }
                                .let { if (it >= 0) it + 1 else index + 1 }
                            MockTestItemCard(
                                sequentialNumber = sequentialIndex,
                                test = test,
                                onStartTest = { onStartTest(test) },
                                onResumeTest = { onResumeTest(test) },
                                onReattemptTest = { onReattemptTest(test) },
                                onGenerateFreshTest = { onGenerateFreshTest(test) },
                                onViewResult = { onViewResult(test) },
                                onDeleteTest = { onDeleteTest(test) },
                                onViewHistory = { onViewHistory(test) },
                                onNavigateToGenerator = onNavigateToGenerator,
                                onNavigateToSubscription = onNavigateToSubscription
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pastel Luxury Card for individual generated mock tests
 */
@Composable
private fun MockTestItemCard(
    sequentialNumber: Int,
    test: GeneratedMockTest,
    onStartTest: () -> Unit,
    onResumeTest: () -> Unit,
    onReattemptTest: () -> Unit,
    onGenerateFreshTest: () -> Unit,
    onViewResult: () -> Unit,
    onDeleteTest: () -> Unit,
    onViewHistory: () -> Unit,
    onNavigateToGenerator: () -> Unit,
    onNavigateToSubscription: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    val tone = MockTestPastelPalette[((sequentialNumber - 1).coerceAtLeast(0)) % MockTestPastelPalette.size]

    val activeApp = SampleData.getActiveApp()
    val firstGeneratedTestId = remember(SampleData.generatedMockTestsState.size, activeApp.id) {
        SampleData.generatedMockTestsState
            .filter { it.appId == activeApp.id || it.appId.isBlank() }
            .minByOrNull { it.createdAt }?.id
    }
    val isFree = test.id == firstGeneratedTestId

    val isCompleted = test.status == "Completed"
    val isInProgress = test.status == "In Progress" || test.status == "Continuing" || (test.status != "Completed" && test.userAnswers.isNotEmpty())

    val categoryTitle = when (test.testMode) {
        MockTestMode.FULL_LENGTH -> "Full-Length Mock Test"
        MockTestMode.UNIT_WISE -> "Unit-Wise Mock Test"
        MockTestMode.TOPIC_WISE -> "Topic-Wise Mock Test"
        MockTestMode.SUBJECT_WISE -> "Subject-Wise Mock Test"
    }

    val totalMarks = test.totalMarks.let { if (it > 0) it.toInt() else (test.totalQuestions * test.positiveMarks).toInt() }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.4.dp, tone.border),
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("mock_test_item_card_${test.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(tone.gradientStart, tone.gradientEnd)))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // ROW 1: Sequential Mock Test Title + Category Badge + Access/Status + Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mock Test $sequentialNumber",
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = categoryTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF334155),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val isPro = SampleData.isUserPremium()
                    val accessLabel = when {
                        isFree -> "FREE"
                        isPro -> "PREMIUM"
                        else -> "LOCKED"
                    }
                    val accessColor = when {
                        isFree -> Color(0xFF047857)
                        isPro -> Color(0xFFB45309)
                        else -> Color(0xFFDC2626)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accessColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accessColor.copy(alpha = 0.7f)),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!isFree && !isPro) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = accessColor,
                                    modifier = Modifier.size(10.dp)
                                )
                            } else if (isPro && !isFree) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = accessColor,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                            Text(
                                text = accessLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = accessColor,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }

                    // Status Badge Top-Right
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            isCompleted -> Color(0xFFDCFCE7)
                            isInProgress -> Color(0xFFFEF3C7)
                            else -> tone.pillBg
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isCompleted -> Color(0xFF6EE7B7)
                                isInProgress -> Color(0xFFFCD34D)
                                else -> tone.border
                            }
                        )
                    ) {
                        Text(
                            text = when {
                                isCompleted -> "COMPLETED"
                                isInProgress -> "CONTINUING"
                                else -> "NOT ATTEMPTED"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = when {
                                isCompleted -> Color(0xFF065F46)
                                isInProgress -> Color(0xFF92400E)
                                else -> tone.accent
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            letterSpacing = 0.4.sp
                        )
                    }

                    // Three-dot Options Menu
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More options",
                                tint = Color(0xFF334155),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Generate Fresh Paper") },
                                onClick = {
                                    menuExpanded = false
                                    onGenerateFreshTest()
                                },
                                leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Clone Configuration") },
                                onClick = {
                                    menuExpanded = false
                                    onNavigateToGenerator()
                                },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
                            )
                            if (test.attemptsHistory.isNotEmpty() || isCompleted) {
                                DropdownMenuItem(
                                    text = { Text("Attempt History") },
                                    onClick = {
                                        menuExpanded = false
                                        onViewHistory()
                                    },
                                    leadingIcon = { Icon(Icons.Default.History, contentDescription = null) }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete Test") },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteTest()
                                },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFDC2626)) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ROW 2: STATS ROW (Questions | Marks | Duration)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tone.statsBg,
                border = BorderStroke(1.dp, tone.border.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MockTestSpecStat(
                        icon = Icons.Default.Quiz,
                        label = "Questions",
                        value = "${test.totalQuestions}",
                        tint = tone.accent,
                        customIconContent = {
                            com.example.ui.components.PremiumMcqSheetIcon(
                                tint = tone.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .width(1.dp)
                            .background(tone.border.copy(alpha = 0.6f))
                    )
                    MockTestSpecStat(
                        icon = Icons.Default.Score,
                        label = "Marks",
                        value = "$totalMarks",
                        tint = tone.accent
                    )
                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .width(1.dp)
                            .background(tone.border.copy(alpha = 0.6f))
                    )
                    MockTestSpecStat(
                        icon = Icons.Default.Timer,
                        label = "Duration",
                        value = "${test.durationMinutes}m",
                        tint = tone.accent
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ROW 3: CONDITIONAL DETAILS & ACTIONS ACCORDING TO STATUS
            when {
                isCompleted -> {
                    val lastRecord = test.attemptsHistory.lastOrNull()
                    val accuracy = lastRecord?.accuracyStr ?: if (test.correctAnswers + test.wrongAnswers > 0) {
                        val totalAtt = (test.correctAnswers + test.wrongAnswers).coerceAtLeast(1)
                        val accVal = ((test.correctAnswers * 100.0) / totalAtt).toInt().coerceIn(0, 100)
                        "$accVal%"
                    } else "100%"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Score: ${test.score ?: lastRecord?.score ?: 0.0} / $totalMarks",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "Accuracy: $accuracy • Correct: ${test.correctAnswers}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF047857)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onViewResult,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tone.statsBg,
                                    contentColor = tone.accent
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 42.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp),
                                border = BorderStroke(1.2.dp, tone.accent)
                            ) {
                                Text(
                                    text = "VIEW RESULT",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tone.accent
                                )
                            }

                            Button(
                                onClick = {
                                    if (!isFree && !SampleData.isUserPremium()) {
                                        Toast.makeText(context, "🔒 ${test.title} is a Premium Mock Test. Upgrade to unlock!", Toast.LENGTH_SHORT).show()
                                        onNavigateToSubscription()
                                    } else {
                                        onReattemptTest()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tone.accent,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 42.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "RETEST",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                isInProgress -> {
                    val answeredCount = test.userAnswers.size
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Progress: $answeredCount/${test.totalQuestions} Questions",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E)
                            )
                            Text(
                                text = "Test in progress • Saved state ready",
                                fontSize = 11.5.sp,
                                color = Color(0xFF334155)
                            )
                        }

                        Button(
                            onClick = {
                                if (!isFree && !SampleData.isUserPremium()) {
                                    Toast.makeText(context, "🔒 ${test.title} is a Premium Mock Test. Upgrade to unlock!", Toast.LENGTH_SHORT).show()
                                    onNavigateToSubscription()
                                } else {
                                    onResumeTest()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tone.accent,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 42.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                        ) {
                            Text(
                                text = "RESUME TEST",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ready to attempt",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF334155)
                        )

                        Button(
                            onClick = {
                                if (!isFree && !SampleData.isUserPremium()) {
                                    Toast.makeText(context, "🔒 ${test.title} is a Premium Mock Test. Upgrade to unlock!", Toast.LENGTH_SHORT).show()
                                    onNavigateToSubscription()
                                } else {
                                    onStartTest()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tone.accent,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 42.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                        ) {
                            Text(
                                text = "START TEST",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MockTestSpecStat(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color = Color(0xFF2563EB),
    customIconContent: (@Composable () -> Unit)? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (customIconContent != null) {
            customIconContent()
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF64748B)
            )
        }
    }
}

@Composable
private fun MockTestAttemptHistoryDialog(
    test: GeneratedMockTest,
    onDismiss: () -> Unit,
    onViewAttemptReport: (MockTestAttemptRecord) -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.History, contentDescription = null, tint = Color(0xFF2563EB))
                Text(
                    text = "Attempt History",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            if (test.attemptsHistory.isEmpty()) {
                Text(
                    text = "No past attempts recorded for this test.",
                    fontSize = 13.sp,
                    color = Color(0xFF64748B)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(test.attemptsHistory) { index, record ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF6F8FF),
                            border = BorderStroke(1.dp, Color(0xFFD6CCF7)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onViewAttemptReport(record) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Attempt #${record.attemptNumber}",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF0F172A)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFDCFCE7)
                                    ) {
                                        Text(
                                            text = record.accuracyStr,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF15803D),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = dateFormat.format(Date(record.completedAt)),
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Score: ${record.score} / ${record.totalMarks.toInt()}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF2563EB)
                                    )
                                    Text(
                                        text = "Time: ${record.timeTakenSeconds / 60}m",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}
