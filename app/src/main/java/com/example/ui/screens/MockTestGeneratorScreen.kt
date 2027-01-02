package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.SampleData
import com.example.model.*
import com.example.ui.components.AppMotionSystem
import com.example.ui.components.PremiumRainbowLoader
import com.example.ui.components.RainbowLoaderSize
import com.example.ui.components.cascadeDropItem
import com.example.util.MockTestEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.text.SimpleDateFormat
import java.util.*

fun parseHexColorSafe(hex: String, fallback: Color): Color {
    return try {
        val clean = hex.removePrefix("#").trim()
        val colorInt = when (clean.length) {
            6 -> (0xFF000000 or clean.toLong(16)).toInt()
            8 -> clean.toLong(16).toInt()
            else -> return fallback
        }
        Color(colorInt)
    } catch (_: Exception) {
        fallback
    }
}

enum class SyllabusCategory(val label: String) {
    PRELIMS("Prelims"),
    MAINS("Mains"),
    GENERAL("General")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MockTestGeneratorScreen(
    onNavigateBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    onTestGenerated: (GeneratedMockTest) -> Unit = {},
    pastTests: List<GeneratedMockTest> = emptyList(),
    onStartGeneratedTest: (GeneratedMockTest) -> Unit = {},
    onNavigateToAvailableTests: () -> Unit = {},
    onNavigateToSubscription: () -> Unit = {}
) {
    BackHandler { onNavigateBack() }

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
    val adminConfig = remember(activeApp.id) {
        SampleData.getMockTestGeneratorConfigForApp(activeApp.id)
    }

    // Luxury plain-color palette defaults (never stark white or dark)
    val screenBgColor = MockGenPalette.ScreenCanvas
    val mainActionBtnColor = remember(adminConfig.buttonColorHex) {
        val parsed = parseHexColorSafe(adminConfig.buttonColorHex, MockGenPalette.AccentEmerald)
        if (parsed == Color(0xFF2563EB) || parsed == Color.White) MockGenPalette.AccentEmerald else parsed
    }
    val accentThemeColor = remember(adminConfig.accentColorHex) {
        parseHexColorSafe(adminConfig.accentColorHex, MockGenPalette.Champagne.accent)
    }

    // Step-by-Step Selection States
    var selectedMockTestMode by remember { mutableStateOf(MockTestMode.FULL_LENGTH) }
    
    // Basic Settings
    var totalTimeMinutes by remember { mutableIntStateOf(90) }
    var totalMarksInput by remember { mutableStateOf("100") }
    var positiveMarksValue by remember { mutableDoubleStateOf(1.0) }
    var negativeMarksValue by remember { mutableDoubleStateOf(0.33) }

    // Category / Syllabus
    var selectedCategory by remember { mutableStateOf(SyllabusCategory.PRELIMS) }

    // Marking Scheme States
    var markingSchemeMode by remember { mutableStateOf("EXAM_PATTERN") } // "EXAM_PATTERN" or "CUSTOM"
    var selectedPositiveOption by remember { mutableStateOf("+1.00") } // "+1.00", "+1.25", "+1.50", "+2.00", "Custom"
    var customPositiveInput by remember { mutableStateOf("1.00") }
    var selectedNegativeOption by remember { mutableStateOf("-0.33") } // "0", "-0.25", "-0.33", "-0.50", "Custom"
    var customNegativeInput by remember { mutableStateOf("0.33") }
    var isRealExamMode by remember { mutableStateOf(true) }
    var questionOrderRandomized by remember { mutableStateOf(true) }
    var answerOptionRandomized by remember { mutableStateOf(false) }
    var customSectionsEnabled by remember { mutableStateOf(false) }
    val customSections = remember { mutableStateListOf<CustomMockTestSection>() }
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var editingSectionIndex by remember { mutableStateOf<Int?>(null) }
    var sectionNameInput by remember { mutableStateOf("") }
    var sectionQuestionsInput by remember { mutableStateOf("25") }
    var sectionMinutesInput by remember { mutableStateOf("30") }

    // Exam pattern default lookup for active app and category
    val (examPatternPos, examPatternNeg) = remember(activeApp.id, selectedCategory) {
        MockTestEngine.getExamPatternMarkingScheme(selectedCategory.label, activeApp.id)
    }

    // Keep positiveMarksValue & negativeMarksValue in sync with selection
    LaunchedEffect(
        markingSchemeMode,
        examPatternPos,
        examPatternNeg,
        selectedPositiveOption,
        customPositiveInput,
        selectedNegativeOption,
        customNegativeInput
    ) {
        if (markingSchemeMode == "EXAM_PATTERN") {
            positiveMarksValue = examPatternPos
            negativeMarksValue = examPatternNeg
        } else {
            positiveMarksValue = when (selectedPositiveOption.uppercase()) {
                "+1.00" -> 1.0
                "+1.25" -> 1.25
                "+1.50" -> 1.5
                "+2.00" -> 2.0
                "CUSTOM" -> customPositiveInput.toDoubleOrNull() ?: 1.0
                else -> 1.0
            }
            negativeMarksValue = when (selectedNegativeOption.uppercase()) {
                "0" -> 0.0
                "-0.25" -> 0.25
                "-0.33" -> 0.33
                "-0.50" -> 0.5
                "CUSTOM" -> customNegativeInput.toDoubleOrNull() ?: 0.33
                else -> 0.33
            }
        }
    }

    // Questions pool and subjects
    val activeQuestionSig = SampleData.activeQuestionSignature()
    val subjectRevision = SampleData.subjectUpdateRevision.intValue
    val allQuestions = remember(activeApp.id, activeQuestionSig) {
        SampleData.questionsState.filter {
            it.isActive &&
                (it.appId == activeApp.id || it.appId == "ALL" || it.subjectId == "subj-current-affairs")
        }
    }
    val allSubjects = remember(activeApp.id, SampleData.subjectsState.size, subjectRevision) {
        SampleData.subjectsState.filter { it.appId == activeApp.id && !SampleData.isExcludedFromSubjectCount(it) }
    }
    val currentAffairsMonths = remember(activeApp.id, SampleData.monthlyCurrentAffairsState.toList()) {
        SampleData.getMonthlyCurrentAffairs().filter { it.isActive && !it.isArchived }
    }
    val sectionQuestionPool = remember(allQuestions, currentAffairsMonths) {
        (
            allQuestions + currentAffairsMonths.flatMap { month ->
                month.questions + month.sets.flatMap { it.questions }
            }
        ).distinctBy { it.id }
    }

    // Collapsed/Expanded states for subject cards
    val expandedSubjects = remember { mutableStateMapOf<String, Boolean>() }
    val expandedUnits = remember { mutableStateMapOf<String, Boolean>() }

    // Selection matrices
    val selectedSubjectIds = remember { mutableStateOf(setOf<String>()) }
    val selectedEntireSubjects = remember { mutableStateOf(setOf<String>()) }
    val selectedUnitIds = remember { mutableStateOf(setOf<String>()) }
    val selectedTopicIds = remember { mutableStateOf(setOf<String>()) }

    // Current Affairs Selection State
    var selectedEntireCurrentAffairs by remember { mutableStateOf(false) }
    val selectedCAContractMonths = remember { mutableStateOf(setOf<String>()) }

    // User-requested question count (Default 150 for APPSC standard format)
    var requestedQuestionsCount by remember { mutableIntStateOf(150) }
    var customTotalInput by remember { mutableStateOf("150") }

    // Manual Question Allocation per selected Subject and for Current Affairs
    val subjectManualAllocations = remember { mutableStateMapOf<String, Int>() }
    var caManualAllocation by remember { mutableIntStateOf(0) }

    fun isCaSelected(): Boolean = selectedEntireCurrentAffairs || selectedCAContractMonths.value.isNotEmpty()

    fun distributeQuestionsEvenly(targetTotal: Int) {
        val hasCa = isCaSelected()
        val sourcesCount = selectedSubjectIds.value.size + (if (hasCa) 1 else 0)
        if (sourcesCount == 0) return
        val perSource = targetTotal / sourcesCount
        val remainder = targetTotal % sourcesCount

        var assigned = 0
        selectedSubjectIds.value.toList().sorted().forEachIndexed { idx, subId ->
            val extra = if (idx < remainder) 1 else 0
            val amount = perSource + extra
            subjectManualAllocations[subId] = amount
            assigned += amount
        }
        if (hasCa) {
            caManualAllocation = targetTotal - assigned
        } else {
            caManualAllocation = 0
        }
    }

    // Keep allocations synced whenever selection changes
    LaunchedEffect(selectedSubjectIds.value, selectedEntireCurrentAffairs, selectedCAContractMonths.value) {
        val currentKeys = subjectManualAllocations.keys.toList()
        currentKeys.forEach { key ->
            if (key !in selectedSubjectIds.value) {
                subjectManualAllocations.remove(key)
            }
        }
        val unassignedSubjects = selectedSubjectIds.value.filter { it !in subjectManualAllocations }
        if (unassignedSubjects.isNotEmpty() || (isCaSelected() && caManualAllocation == 0)) {
            distributeQuestionsEvenly(requestedQuestionsCount)
        }
    }

    // Success generation modal
    val coroutineScope = rememberCoroutineScope()
    var isGeneratingTest by remember { mutableStateOf(false) }
    var generatedTestResult by remember { mutableStateOf<GeneratedMockTest?>(null) }
    var showSuccessDialog by remember { mutableStateOf(false) }

    // Helper for bucketed CA questions
    fun getQuestionsForMonth(month: MonthlyCurrentAffairsModel, questions: List<Question>): List<Question> {
        val fromModel = month.sets.flatMap { it.questions }
        val fromPool = questions.filter { q ->
            q.subjectId == "subj-current-affairs" && (
                (q.id.contains(month.month.take(3).lowercase()) && q.id.contains(month.year)) ||
                (q.subtopic.contains(month.month, ignoreCase = true) && q.subtopic.contains(month.year))
            )
        }
        return (fromModel + fromPool).distinctBy { it.id }
    }

    // Filter subjects dynamically according to Syllabus Category Selection
    val filteredSubjects = remember(allSubjects, selectedCategory) {
        allSubjects.filter { subject ->
            subject.matchesCategoryFilter(selectedCategory.label)
        }
    }
    val customSectionsSnapshot = customSections.toList()
    val isUsingCustomSections = customSectionsEnabled
    val customSectionValidation = remember(
        activeApp.id,
        customSectionsSnapshot,
        sectionQuestionPool,
        currentAffairsMonths
    ) {
        MockTestEngine.validateCustomSections(
            appId = activeApp.id,
            sections = customSectionsSnapshot,
            allQuestions = sectionQuestionPool,
            monthlyCurrentAffairs = currentAffairsMonths
        )
    }
    val generationQuestionCount = if (isUsingCustomSections) {
        customSectionValidation.totalRequested
    } else {
        requestedQuestionsCount
    }
    val generationDurationMinutes = if (isUsingCustomSections) {
        customSectionsSnapshot.sumOf { it.durationMinutes.coerceAtLeast(0) }.coerceAtLeast(1)
    } else {
        totalTimeMinutes
    }

    // Calculate dynamic pools
    val eligiblePool = remember(
        allQuestions,
        selectedSubjectIds.value,
        selectedEntireSubjects.value,
        selectedUnitIds.value,
        selectedTopicIds.value,
        selectedEntireCurrentAffairs,
        selectedCAContractMonths.value
    ) {
        val pool = mutableListOf<Question>()

        // 1. Regular subjects (strictly enforce Freemium + VIP per-subject access)
        val regularQuestions = allQuestions.filter { it.subjectId != "subj-current-affairs" }
        regularQuestions.forEach { q ->
            if (!SampleData.canAccessSubjectContent(q.subjectId, activeApp.id)) return@forEach
            if (q.subjectId in selectedSubjectIds.value) {
                if (q.subjectId in selectedEntireSubjects.value) {
                    pool.add(q)
                } else if (q.unitId in selectedUnitIds.value) {
                    pool.add(q)
                } else if (q.topicId in selectedTopicIds.value) {
                    pool.add(q)
                }
            }
        }

        // 2. Current affairs
        if (selectedEntireCurrentAffairs) {
            val allCa = allQuestions.filter { it.subjectId == "subj-current-affairs" }
            val allModelCa = SampleData.getMonthlyCurrentAffairs().flatMap { it.sets.flatMap { s -> s.questions } }
            pool.addAll((allCa + allModelCa).distinctBy { it.id })
        } else if (selectedCAContractMonths.value.isNotEmpty()) {
            SampleData.getMonthlyCurrentAffairs().forEach { m ->
                val monthId = "ca-month-${m.id}"
                if (monthId in selectedCAContractMonths.value) {
                    val mQuestions = getQuestionsForMonth(m, allQuestions)
                    pool.addAll(mQuestions)
                }
            }
        }

        pool.distinctBy { it.id }
    }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = MockGenPalette.InkPrimary,
        unfocusedTextColor = MockGenPalette.InkPrimary,
        focusedContainerColor = MockGenPalette.InputSurface,
        unfocusedContainerColor = MockGenPalette.InputSurface,
        focusedBorderColor = mainActionBtnColor,
        unfocusedBorderColor = MockGenPalette.ChipBorder,
        focusedLabelColor = mainActionBtnColor,
        unfocusedLabelColor = MockGenPalette.InkSecondary,
        focusedPlaceholderColor = MockGenPalette.InkMuted,
        unfocusedPlaceholderColor = MockGenPalette.InkMuted,
        cursorColor = mainActionBtnColor
    )

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            val genTheme = com.example.ui.components.PremiumHeaderThemes.MockTestGenerator
            com.example.ui.components.PremiumPastelHeaderSurface(
                theme = genTheme,
                modifier = Modifier.testTag("mock_test_generator_top_bar")
            ) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        Column {
                            Text(
                                text = "Mock Test Generator",
                                fontWeight = FontWeight.ExtraBold,
                                color = genTheme.inkColor,
                                fontSize = 17.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isUsingCustomSections) "Custom Sections Mode" else "Standard Generator",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = genTheme.subtitleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
                            IconButton(onClick = onNavigateBack, modifier = Modifier.size(48.dp)) {
                                Surface(
                                    shape = CircleShape,
                                    color = genTheme.buttonBgColor,
                                    border = BorderStroke(1.dp, genTheme.buttonBorderColor),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = genTheme.inkColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = onNavigateToHome, modifier = Modifier.size(48.dp)) {
                                Surface(
                                    shape = CircleShape,
                                    color = genTheme.buttonBgColor,
                                    border = BorderStroke(1.dp, genTheme.buttonBorderColor),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Home,
                                            contentDescription = "Home",
                                            tint = genTheme.accentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            }
        },
        containerColor = screenBgColor
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp)
                .testTag("mock_test_generator_list"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp)
        ) {
            val cardRev = SampleData.cardImagesUpdateRevision.intValue
            val generatorCardImages = SampleData.getCardImagesForAppAndType(activeApp.id, "MOCK_TEST_GENERATOR")
                .filter { it.imageUrl.isNotBlank() }
            if (generatorCardImages.isNotEmpty()) {
                item(key = "admin_mock_gen_cards") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        generatorCardImages.forEach { cardItem ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("student_mock_gen_card_${cardItem.id}")
                            ) {
                                Column {
                                    com.example.ui.components.AppFhdImage(
                                        imageUrl = cardItem.imageUrl,
                                        contentDescription = cardItem.cardTitle,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        preserveAspectRatio = true,
                                        cacheBustKey = "mock_gen_card_${cardItem.id}_${cardRev}_${cardItem.imageUrl.hashCode()}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp)
                                            .background(Color(0xFFF8FAFC))
                                    )
                                    if (cardItem.cardTitle.isNotBlank()) {
                                        Text(
                                            text = cardItem.cardTitle,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MockGenPalette.InkPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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

            // 1. MOCK TEST TYPES (Step 1 — unique plain pastel card per option)
            item {
                Text(
                    text = "1. Select Mock Test Type",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MockGenPalette.InkPrimary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MockTestMode.values().forEachIndexed { index, mode ->
                        val secConfig = adminConfig.sections[mode.name] ?: MockTestSectionConfig(mode)
                        if (secConfig.isEnabled) {
                            val modeTone = when (mode) {
                                MockTestMode.FULL_LENGTH -> MockGenPalette.Champagne
                                MockTestMode.SUBJECT_WISE -> MockGenPalette.Sage
                                MockTestMode.UNIT_WISE -> MockGenPalette.Peach
                                MockTestMode.TOPIC_WISE -> MockGenPalette.BlushPink
                            }
                            val isSelected = selectedMockTestMode == mode

                            val animProgress = remember { Animatable(0f) }
                            LaunchedEffect(Unit) {
                                delay(index * 35L)
                                animProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = 0.84f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                            val animAlpha = animProgress.value.coerceIn(0f, 1f)
                            val animScale = 0.96f + (0.04f * animProgress.value)

                            Card(
                                onClick = {
                                    selectedMockTestMode = mode
                                    requestedQuestionsCount = when (mode) {
                                        MockTestMode.FULL_LENGTH -> 100
                                        MockTestMode.SUBJECT_WISE -> 50
                                        MockTestMode.UNIT_WISE -> 25
                                        MockTestMode.TOPIC_WISE -> 15
                                    }
                                    customTotalInput = requestedQuestionsCount.toString()
                                },
                                shape = RoundedCornerShape(13.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) modeTone.selectedFill else modeTone.fill
                                ),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) modeTone.accent else modeTone.border
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        alpha = animAlpha
                                        scaleX = animScale
                                        scaleY = animScale
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(modeTone.accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when (mode) {
                                                MockTestMode.FULL_LENGTH -> Icons.Default.Assignment
                                                MockTestMode.SUBJECT_WISE -> Icons.Default.MenuBook
                                                MockTestMode.UNIT_WISE -> Icons.Default.AccountTree
                                                MockTestMode.TOPIC_WISE -> Icons.Default.Psychology
                                            },
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = secConfig.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = MockGenPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = secConfig.description,
                                            fontSize = 11.5.sp,
                                            lineHeight = 15.sp,
                                            color = MockGenPalette.InkSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { selectedMockTestMode = mode },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = modeTone.accent,
                                            unselectedColor = modeTone.accent.copy(alpha = 0.65f)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. SELECT SYLLABUS CATEGORY (Step 2 — 3 unique plain shades)
            item {
                Text(
                    text = "2. Select Syllabus Category",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MockGenPalette.InkPrimary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SyllabusCategory.values().forEachIndexed { index, cat ->
                        val isSelected = selectedCategory == cat
                        val catTone = when (cat) {
                            SyllabusCategory.PRELIMS -> MockGenPalette.Champagne
                            SyllabusCategory.MAINS -> MockGenPalette.MutedTeal
                            SyllabusCategory.GENERAL -> MockGenPalette.Lavender
                        }

                        val catAnimProgress = remember { Animatable(0f) }
                        LaunchedEffect(Unit) {
                            delay(index * 35L)
                            catAnimProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.84f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                        val catAlpha = catAnimProgress.value.coerceIn(0f, 1f)
                        val catScale = 0.95f + (0.05f * catAnimProgress.value)

                        Surface(
                            onClick = { selectedCategory = cat },
                            color = if (isSelected) catTone.accent else catTone.fill,
                            border = BorderStroke(
                                width = if (isSelected) 1.6.dp else 1.dp,
                                color = if (isSelected) catTone.accent else catTone.border
                            ),
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .graphicsLayer {
                                    alpha = catAlpha
                                    scaleX = catScale
                                    scaleY = catScale
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = cat.label,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (isSelected) Color.White else MockGenPalette.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 3. BASIC TEST SETTINGS (Almond Cream plain card, compact horizontal controls)
            item {
                val settingsTone = MockGenPalette.AlmondCream
                Text(
                    text = "3. Basic Test Settings",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MockGenPalette.InkPrimary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = settingsTone.fill),
                    border = BorderStroke(1.2.dp, settingsTone.border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isUsingCustomSections) "Default Duration (Overridden by Sections)" else "Total Duration",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = MockGenPalette.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$totalTimeMinutes Min",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = settingsTone.accent,
                                    maxLines = 1
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(30, 60, 90, 120).forEach { mins ->
                                    val isSelected = totalTimeMinutes == mins
                                    Surface(
                                        onClick = { totalTimeMinutes = mins },
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (isSelected) mainActionBtnColor else MockGenPalette.ChipUnselected,
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (isSelected) mainActionBtnColor else MockGenPalette.ChipBorder
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "$mins Min",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSelected) Color.White else MockGenPalette.InkPrimary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            Slider(
                                value = totalTimeMinutes.toFloat(),
                                onValueChange = { totalTimeMinutes = it.toInt() },
                                valueRange = 10f..180f,
                                modifier = Modifier.fillMaxWidth(),
                                colors = SliderDefaults.colors(
                                    activeTrackColor = mainActionBtnColor,
                                    inactiveTrackColor = settingsTone.border.copy(alpha = 0.55f),
                                    thumbColor = mainActionBtnColor
                                )
                            )
                        }

                        HorizontalDivider(color = settingsTone.border.copy(alpha = 0.55f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Total Marks",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = MockGenPalette.InkPrimary,
                                maxLines = 1
                            )
                            OutlinedTextField(
                                value = totalMarksInput,
                                onValueChange = { totalMarksInput = it.filter { char -> char.isDigit() } },
                                placeholder = { Text("e.g. 100", fontSize = 13.sp, color = MockGenPalette.InkMuted) },
                                textStyle = TextStyle(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MockGenPalette.InkPrimary
                                ),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(9.dp),
                                modifier = Modifier.weight(1f),
                                colors = textFieldColors
                            )
                        }

                        HorizontalDivider(color = settingsTone.border.copy(alpha = 0.55f))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Marking Scheme",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = MockGenPalette.InkPrimary,
                                maxLines = 1
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val isExamPatternSelected = markingSchemeMode == "EXAM_PATTERN"
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isExamPatternSelected) mainActionBtnColor else MockGenPalette.ChipUnselected,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isExamPatternSelected) mainActionBtnColor else MockGenPalette.ChipBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clickable { markingSchemeMode = "EXAM_PATTERN" }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Verified,
                                            contentDescription = null,
                                            tint = if (isExamPatternSelected) Color.White else MockGenPalette.InkSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Exam Pattern",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = if (isExamPatternSelected) Color.White else MockGenPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                val isCustomSelected = markingSchemeMode == "CUSTOM"
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isCustomSelected) mainActionBtnColor else MockGenPalette.ChipUnselected,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCustomSelected) mainActionBtnColor else MockGenPalette.ChipBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clickable { markingSchemeMode = "CUSTOM" }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Tune,
                                            contentDescription = null,
                                            tint = if (isCustomSelected) Color.White else MockGenPalette.InkSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Custom Marks",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = if (isCustomSelected) Color.White else MockGenPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (markingSchemeMode == "EXAM_PATTERN") {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MockGenPalette.Sage.fill,
                                    border = BorderStroke(1.dp, MockGenPalette.Sage.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MockGenPalette.Sage.accent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${activeApp.name} (${selectedCategory.label}) Scheme",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = MockGenPalette.Sage.accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Correct: +${String.format(java.util.Locale.US, "%.2f", examPatternPos)}",
                                                fontSize = 11.5.sp,
                                                color = MockGenPalette.InkPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "Wrong Penalty: -${String.format(java.util.Locale.US, "%.2f", examPatternNeg)}",
                                                fontSize = 11.5.sp,
                                                color = MockGenPalette.AccentCoral,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Positive Marks",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        color = MockGenPalette.InkPrimary
                                    )
                                    listOf("+1.00", "+1.25", "+1.50", "+2.00", "Custom").chunked(3).forEach { rowOpts ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            rowOpts.forEach { opt ->
                                                val isSel = selectedPositiveOption.equals(opt, ignoreCase = true)
                                                Surface(
                                                    onClick = { selectedPositiveOption = opt },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (isSel) mainActionBtnColor else MockGenPalette.ChipUnselected,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isSel) mainActionBtnColor else MockGenPalette.ChipBorder
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = opt,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 12.sp,
                                                            color = if (isSel) Color.White else MockGenPalette.InkPrimary,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                            if (rowOpts.size < 3) {
                                                Spacer(modifier = Modifier.weight((3 - rowOpts.size).toFloat()))
                                            }
                                        }
                                    }

                                    if (selectedPositiveOption.equals("Custom", ignoreCase = true)) {
                                        OutlinedTextField(
                                            value = customPositiveInput,
                                            onValueChange = { customPositiveInput = it },
                                            label = { Text("Custom Positive Marks", fontSize = 12.sp) },
                                            placeholder = { Text("e.g. 2.50") },
                                            textStyle = TextStyle(
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MockGenPalette.InkPrimary
                                            ),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            shape = RoundedCornerShape(9.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = textFieldColors
                                        )
                                    }

                                    Text(
                                        text = "Negative Marks",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        color = MockGenPalette.InkPrimary
                                    )
                                    listOf("0", "-0.25", "-0.33", "-0.50", "Custom").chunked(3).forEach { rowOpts ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            rowOpts.forEach { opt ->
                                                val isSel = selectedNegativeOption.equals(opt, ignoreCase = true)
                                                Surface(
                                                    onClick = { selectedNegativeOption = opt },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (isSel) MockGenPalette.AccentCoral else MockGenPalette.ChipUnselected,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isSel) MockGenPalette.AccentCoral else MockGenPalette.ChipBorder
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = opt,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 12.sp,
                                                            color = if (isSel) Color.White else MockGenPalette.InkPrimary,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                            if (rowOpts.size < 3) {
                                                Spacer(modifier = Modifier.weight((3 - rowOpts.size).toFloat()))
                                            }
                                        }
                                    }

                                    if (selectedNegativeOption.equals("Custom", ignoreCase = true)) {
                                        OutlinedTextField(
                                            value = customNegativeInput,
                                            onValueChange = { customNegativeInput = it },
                                            label = { Text("Custom Negative Penalty Marks", fontSize = 12.sp) },
                                            placeholder = { Text("e.g. 0.20") },
                                            textStyle = TextStyle(
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MockGenPalette.InkPrimary
                                            ),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            shape = RoundedCornerShape(9.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = MockGenPalette.InkPrimary,
                                                unfocusedTextColor = MockGenPalette.InkPrimary,
                                                focusedContainerColor = MockGenPalette.InputSurface,
                                                unfocusedContainerColor = MockGenPalette.InputSurface,
                                                focusedBorderColor = MockGenPalette.AccentCoral,
                                                unfocusedBorderColor = MockGenPalette.ChipBorder,
                                                focusedLabelColor = MockGenPalette.AccentCoral,
                                                unfocusedLabelColor = MockGenPalette.InkSecondary,
                                                focusedPlaceholderColor = MockGenPalette.InkMuted,
                                                unfocusedPlaceholderColor = MockGenPalette.InkMuted,
                                                cursorColor = MockGenPalette.AccentCoral
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. CUSTOM SECTIONS CREATION (Enabling automatically hides main Select Question Sources)
            item {
                val sectionEligibleSubjects = remember(filteredSubjects, allSubjects) {
                    filteredSubjects.ifEmpty { allSubjects }
                }
                CustomSectionsStudioPanel(
                    stepNumber = 4,
                    appId = activeApp.id,
                    customSectionsEnabled = customSectionsEnabled,
                    customSections = customSectionsSnapshot,
                    eligibleSubjects = sectionEligibleSubjects,
                    currentAffairsMonths = currentAffairsMonths,
                    allQuestions = sectionQuestionPool,
                    validationResult = customSectionValidation,
                    onToggleCustomSections = { enabled ->
                        customSectionsEnabled = enabled
                    },
                    onOpenAddDialog = { presetName ->
                        customSectionsEnabled = true
                        editingSectionIndex = null
                        sectionNameInput = presetName
                        sectionQuestionsInput = "25"
                        sectionMinutesInput = "30"
                        showAddSectionDialog = true
                    },
                    onOpenEditDialog = { idx, section ->
                        editingSectionIndex = idx
                        sectionNameInput = section.name
                        sectionQuestionsInput = section.requestedQuestions.toString()
                        sectionMinutesInput = section.durationMinutes.toString()
                        showAddSectionDialog = true
                    },
                    onUpdateSection = { idx, updated ->
                        if (idx in customSections.indices) {
                            customSections[idx] = updated
                        }
                    },
                    onMoveSection = { fromIdx, toIdx ->
                        if (fromIdx in customSections.indices && toIdx in customSections.indices) {
                            val moved = customSections.removeAt(fromIdx)
                            customSections.add(toIdx, moved)
                        }
                    },
                    onDeleteSection = { idx ->
                        if (idx in customSections.indices) {
                            customSections.removeAt(idx)
                        }
                    }
                )
            }

            // 5. EXAM FORMAT & RANDOMIZATION (Muted Teal plain card, horizontal toggles)
            item {
                val formatTone = MockGenPalette.MutedTeal
                Text(
                    text = "5. Exam Format & Randomization",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MockGenPalette.InkPrimary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = formatTone.fill),
                    border = BorderStroke(1.2.dp, formatTone.border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(
                                "REAL_EXAM" to "Real Exam",
                                "PRACTICE" to "Practice Mode"
                            ).forEach { (mode, text) ->
                                val selected = mode == if (isRealExamMode) "REAL_EXAM" else "PRACTICE"
                                Surface(
                                    onClick = { isRealExamMode = mode == "REAL_EXAM" },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (selected) formatTone.accent else MockGenPalette.ChipUnselected,
                                    border = BorderStroke(1.dp, if (selected) formatTone.accent else formatTone.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                        Text(
                                            text = text,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = if (selected) Color.White else MockGenPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(
                                "Shuffle Qs" to questionOrderRandomized,
                                "Shuffle Opts" to answerOptionRandomized
                            ).forEach { (label, toggleValue) ->
                                Surface(
                                    onClick = {
                                        if (label == "Shuffle Qs") questionOrderRandomized = !questionOrderRandomized
                                        else answerOptionRandomized = !answerOptionRandomized
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (toggleValue) formatTone.accent else MockGenPalette.ChipUnselected,
                                    border = BorderStroke(1.dp, if (toggleValue) formatTone.accent else formatTone.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                        Text(
                                            text = "$label: ${if (toggleValue) "On" else "Off"}",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = if (toggleValue) Color.White else MockGenPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!isUsingCustomSections) {
                // 6. SELECT QUESTION SOURCES (Hidden automatically when Custom Sections Mode is active)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("select_question_sources_header"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "6. Select Question Sources",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MockGenPalette.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MockGenPalette.Sage.fill,
                            border = BorderStroke(1.dp, MockGenPalette.Sage.border)
                        ) {
                            Text(
                                text = selectedCategory.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MockGenPalette.Sage.accent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Normal subjects list with unique premium plain background colors
                if (filteredSubjects.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MockGenPalette.AlmondCream.fill,
                            border = BorderStroke(1.dp, MockGenPalette.AlmondCream.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier.padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No subjects found in category ${selectedCategory.label}.",
                                    color = MockGenPalette.InkSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                } else {
                    items(filteredSubjects.withIndex().toList(), key = { it.value.id }) { (subjIdx, subject) ->
                        val isSubjectSelected = subject.id in selectedSubjectIds.value
                        val isEntireSelected = subject.id in selectedEntireSubjects.value
                        val isExpanded = expandedSubjects[subject.id] == true
                        val subjTone = MockGenPalette.SubjectCardCycle[subjIdx % MockGenPalette.SubjectCardCycle.size]

                        val totalAvailableInSub = remember(allQuestions, subject.id) {
                            allQuestions.count { it.subjectId == subject.id && it.isActive }
                        }

                        Card(
                            shape = RoundedCornerShape(13.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSubjectSelected) subjTone.selectedFill else subjTone.fill
                            ),
                            border = BorderStroke(
                                width = if (isSubjectSelected) 1.8.dp else 1.dp,
                                color = if (isSubjectSelected) subjTone.accent else subjTone.border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize()
                                .testTag("standard_subject_card_${subject.id}")
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isExpanded) {
                                                expandedSubjects.remove(subject.id)
                                                expandedUnits.clear()
                                            } else {
                                                expandedSubjects.clear()
                                                expandedUnits.clear()
                                                expandedSubjects[subject.id] = true
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(subjTone.accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Book,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = subject.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = MockGenPalette.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Available MCQs: $totalAvailableInSub",
                                            fontSize = 11.5.sp,
                                            color = MockGenPalette.InkSecondary,
                                            maxLines = 1
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = isSubjectSelected,
                                            onCheckedChange = { checked ->
                                                if (checked && !SampleData.canAccessSubjectContent(subject.id, activeApp.id)) {
                                                    Toast.makeText(
                                                        context,
                                                        "Upgrade to VIP to include ${subject.name} in custom mock tests. Your first Subject is always free!",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                    onNavigateToSubscription()
                                                } else if (checked) {
                                                    selectedSubjectIds.value = selectedSubjectIds.value + subject.id
                                                    selectedEntireSubjects.value = selectedEntireSubjects.value + subject.id
                                                } else {
                                                    selectedSubjectIds.value = selectedSubjectIds.value - subject.id
                                                    selectedEntireSubjects.value = selectedEntireSubjects.value - subject.id
                                                    val unitIdsToRemove = subject.units.map { it.id }.toSet()
                                                    val topicIdsToRemove = subject.units.flatMap { it.topics }.map { it.id }.toSet()
                                                    selectedUnitIds.value = selectedUnitIds.value - unitIdsToRemove
                                                    selectedTopicIds.value = selectedTopicIds.value - topicIdsToRemove
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = subjTone.accent,
                                                uncheckedColor = subjTone.accent.copy(alpha = 0.7f),
                                                checkmarkColor = Color.White
                                            )
                                        )
                                        val subjChevronRotation = AppMotionSystem.animateAccordionChevronRotation(
                                            isExpanded = isExpanded,
                                            label = "MockGenSubjectChevron_${subject.id}"
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ExpandMore,
                                            contentDescription = "Expand",
                                            tint = subjTone.accent,
                                            modifier = Modifier.rotate(subjChevronRotation)
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = AppMotionSystem.cascadeContainerEnterTransition(),
                                    exit = AppMotionSystem.cascadeContainerExitTransition()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MockGenPalette.ScreenCanvas)
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                onClick = {
                                                    if (!SampleData.canAccessSubjectContent(subject.id, activeApp.id)) {
                                                        Toast.makeText(
                                                            context,
                                                            "Upgrade to VIP to include ${subject.name} in custom mock tests. Your first Subject is always free!",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                        onNavigateToSubscription()
                                                    } else {
                                                        selectedSubjectIds.value = selectedSubjectIds.value + subject.id
                                                        selectedEntireSubjects.value = selectedEntireSubjects.value + subject.id
                                                        val unitIdsToRemove = subject.units.map { it.id }.toSet()
                                                        val topicIdsToRemove = subject.units.flatMap { it.topics }.map { it.id }.toSet()
                                                        selectedUnitIds.value = selectedUnitIds.value - unitIdsToRemove
                                                        selectedTopicIds.value = selectedTopicIds.value - topicIdsToRemove
                                                    }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isEntireSelected) subjTone.accent else MockGenPalette.ChipUnselected,
                                                border = BorderStroke(1.dp, if (isEntireSelected) subjTone.accent else subjTone.border),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(34.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                                    Text(
                                                        text = "Entire Subject",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isEntireSelected) Color.White else MockGenPalette.InkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            Surface(
                                                onClick = {
                                                    if (!SampleData.canAccessSubjectContent(subject.id, activeApp.id)) {
                                                        Toast.makeText(
                                                            context,
                                                            "Upgrade to VIP to include ${subject.name} in custom mock tests. Your first Subject is always free!",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                        onNavigateToSubscription()
                                                    } else {
                                                        selectedSubjectIds.value = selectedSubjectIds.value + subject.id
                                                        selectedEntireSubjects.value = selectedEntireSubjects.value - subject.id
                                                    }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSubjectSelected && !isEntireSelected) subjTone.accent else MockGenPalette.ChipUnselected,
                                                border = BorderStroke(1.dp, if (isSubjectSelected && !isEntireSelected) subjTone.accent else subjTone.border),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(34.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                                    Text(
                                                        text = "Selective Units",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (isSubjectSelected && !isEntireSelected) Color.White else MockGenPalette.InkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        if (isSubjectSelected && !isEntireSelected) {
                                            Text(
                                                text = "Units under ${subject.name}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = MockGenPalette.InkPrimary
                                            )

                                            subject.units.forEachIndexed { unitIdx, unit ->
                                                val isUnitSelected = unit.id in selectedUnitIds.value
                                                val isUnitExpanded = expandedUnits[unit.id] == true
                                                val unitTone = MockGenPalette.Champagne
                                                val totalInUnit = remember(allQuestions, subject.id, unit.id) {
                                                    allQuestions.count { it.subjectId == subject.id && it.unitId == unit.id && it.isActive }
                                                }

                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .cascadeDropItem(visible = isExpanded, index = unitIdx)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (isUnitSelected) unitTone.selectedFill else unitTone.fill)
                                                        .border(1.dp, if (isUnitSelected) unitTone.accent else unitTone.border, RoundedCornerShape(10.dp))
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable {
                                                                if (isUnitExpanded) {
                                                                    expandedUnits.remove(unit.id)
                                                                } else {
                                                                    expandedUnits.clear()
                                                                    expandedUnits[unit.id] = true
                                                                }
                                                            }
                                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = unit.name,
                                                                fontWeight = FontWeight.SemiBold,
                                                                fontSize = 12.5.sp,
                                                                color = MockGenPalette.InkPrimary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = "Available Qs: $totalInUnit",
                                                                fontSize = 11.sp,
                                                                color = MockGenPalette.InkSecondary,
                                                                maxLines = 1
                                                            )
                                                        }

                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Checkbox(
                                                                checked = isUnitSelected,
                                                                onCheckedChange = { checked ->
                                                                    if (checked) {
                                                                        selectedUnitIds.value = selectedUnitIds.value + unit.id
                                                                    } else {
                                                                        selectedUnitIds.value = selectedUnitIds.value - unit.id
                                                                        val topicsToRemove = unit.topics.map { it.id }.toSet()
                                                                        selectedTopicIds.value = selectedTopicIds.value - topicsToRemove
                                                                    }
                                                                },
                                                                colors = CheckboxDefaults.colors(
                                                                    checkedColor = unitTone.accent,
                                                                    uncheckedColor = unitTone.accent.copy(alpha = 0.7f),
                                                                    checkmarkColor = Color.White
                                                                )
                                                            )
                                                            val unitChevronRotation = AppMotionSystem.animateAccordionChevronRotation(
                                                                isExpanded = isUnitExpanded,
                                                                label = "MockGenUnitChevron_${unit.id}"
                                                            )
                                                            Icon(
                                                                imageVector = Icons.Default.ExpandMore,
                                                                contentDescription = "Expand Unit",
                                                                tint = unitTone.accent,
                                                                modifier = Modifier
                                                                    .size(18.dp)
                                                                    .rotate(unitChevronRotation)
                                                            )
                                                        }
                                                    }

                                                    AnimatedVisibility(
                                                        visible = isUnitExpanded,
                                                        enter = AppMotionSystem.cascadeContainerEnterTransition(),
                                                        exit = AppMotionSystem.cascadeContainerExitTransition()
                                                    ) {
                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .background(MockGenPalette.BlushPink.fill)
                                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text(
                                                                text = "Topics under ${unit.name}",
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 11.5.sp,
                                                                color = MockGenPalette.BlushPink.accent
                                                            )

                                                            unit.topics.forEachIndexed { topicIdx, topic ->
                                                                val isTopicSelected = topic.id in selectedTopicIds.value
                                                                val totalInTopic = remember(allQuestions, subject.id, unit.id, topic.id) {
                                                                    allQuestions.count { it.subjectId == subject.id && it.unitId == unit.id && it.topicId == topic.id && it.isActive }
                                                                }

                                                                Row(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .cascadeDropItem(visible = isUnitExpanded, index = topicIdx)
                                                                        .padding(start = 4.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                                ) {
                                                                    Column(modifier = Modifier.weight(1f)) {
                                                                        Text(
                                                                            text = topic.name,
                                                                            fontSize = 12.sp,
                                                                            fontWeight = FontWeight.Medium,
                                                                            color = MockGenPalette.InkPrimary,
                                                                            maxLines = 1,
                                                                            overflow = TextOverflow.Ellipsis
                                                                        )
                                                                        Text(
                                                                            text = "Available Qs: $totalInTopic",
                                                                            fontSize = 10.5.sp,
                                                                            color = MockGenPalette.InkSecondary,
                                                                            maxLines = 1
                                                                        )
                                                                    }

                                                                    Checkbox(
                                                                        checked = isTopicSelected,
                                                                        onCheckedChange = { checked ->
                                                                            if (checked) {
                                                                                selectedTopicIds.value = selectedTopicIds.value + topic.id
                                                                                if (unit.id !in selectedUnitIds.value) {
                                                                                    selectedUnitIds.value = selectedUnitIds.value + unit.id
                                                                                }
                                                                            } else {
                                                                                selectedTopicIds.value = selectedTopicIds.value - topic.id
                                                                            }
                                                                        },
                                                                        colors = CheckboxDefaults.colors(
                                                                            checkedColor = MockGenPalette.BlushPink.accent,
                                                                            uncheckedColor = MockGenPalette.BlushPink.accent.copy(alpha = 0.7f),
                                                                            checkmarkColor = Color.White
                                                                        )
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else if (!isSubjectSelected) {
                                            Text(
                                                text = "Check this Subject box above to include it in your test.",
                                                fontSize = 11.5.sp,
                                                color = MockGenPalette.InkSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Current Affairs Selection (Standard Mode Only — Soft Coral plain card)
                item {
                    val caTone = MockGenPalette.Coral
                    Text(
                        text = "Current Affairs Selection",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = MockGenPalette.InkPrimary,
                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                    )

                    val caMonths = remember { SampleData.getMonthlyCurrentAffairs() }
                    val totalCaQuestionsCount = remember(allQuestions) {
                        allQuestions.count { it.subjectId == "subj-current-affairs" && it.isActive }
                    }

                    var isCaExpanded by remember { mutableStateOf(false) }
                    val isAnyCaSelected = selectedEntireCurrentAffairs || selectedCAContractMonths.value.isNotEmpty()

                    Card(
                        shape = RoundedCornerShape(13.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isAnyCaSelected) caTone.selectedFill else caTone.fill
                        ),
                        border = BorderStroke(
                            width = if (isAnyCaSelected) 1.8.dp else 1.dp,
                            color = if (isAnyCaSelected) caTone.accent else caTone.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("standard_current_affairs_card")
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { isCaExpanded = !isCaExpanded }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(caTone.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Newspaper,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Current Affairs",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = MockGenPalette.InkPrimary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "Available Qs: $totalCaQuestionsCount",
                                        fontSize = 11.5.sp,
                                        color = MockGenPalette.InkSecondary,
                                        maxLines = 1
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = selectedEntireCurrentAffairs,
                                        onCheckedChange = { checked ->
                                            selectedEntireCurrentAffairs = checked
                                            if (checked) {
                                                selectedCAContractMonths.value = emptySet()
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = caTone.accent,
                                            uncheckedColor = caTone.accent.copy(alpha = 0.7f),
                                            checkmarkColor = Color.White
                                        )
                                    )
                                    Icon(
                                        imageVector = if (isCaExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Expand CA",
                                        tint = caTone.accent
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isCaExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MockGenPalette.ScreenCanvas)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            onClick = {
                                                selectedEntireCurrentAffairs = true
                                                selectedCAContractMonths.value = emptySet()
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (selectedEntireCurrentAffairs) caTone.accent else MockGenPalette.ChipUnselected,
                                            border = BorderStroke(1.dp, if (selectedEntireCurrentAffairs) caTone.accent else caTone.border),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "All Months",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (selectedEntireCurrentAffairs) Color.White else MockGenPalette.InkPrimary,
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        Surface(
                                            onClick = { selectedEntireCurrentAffairs = false },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (!selectedEntireCurrentAffairs) caTone.accent else MockGenPalette.ChipUnselected,
                                            border = BorderStroke(1.dp, if (!selectedEntireCurrentAffairs) caTone.accent else caTone.border),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "Select Months",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (!selectedEntireCurrentAffairs) Color.White else MockGenPalette.InkPrimary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    if (!selectedEntireCurrentAffairs) {
                                        caMonths.forEachIndexed { mIdx, month ->
                                            val monthId = "ca-month-${month.id}"
                                            val isMonthSelected = monthId in selectedCAContractMonths.value
                                            val monthTone = MockGenPalette.SubjectCardCycle[(mIdx + 2) % MockGenPalette.SubjectCardCycle.size]
                                            val monthQuestionsCount = remember(allQuestions) {
                                                getQuestionsForMonth(month, allQuestions).size
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(if (isMonthSelected) monthTone.selectedFill else monthTone.fill)
                                                    .border(1.dp, if (isMonthSelected) monthTone.accent else monthTone.border, RoundedCornerShape(9.dp))
                                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = month.title,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 12.5.sp,
                                                        color = MockGenPalette.InkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "Available Qs: $monthQuestionsCount",
                                                        fontSize = 11.sp,
                                                        color = MockGenPalette.InkSecondary,
                                                        maxLines = 1
                                                    )
                                                }

                                                Checkbox(
                                                    checked = isMonthSelected,
                                                    onCheckedChange = { checked ->
                                                        if (checked) {
                                                            selectedCAContractMonths.value = selectedCAContractMonths.value + monthId
                                                        } else {
                                                            selectedCAContractMonths.value = selectedCAContractMonths.value - monthId
                                                        }
                                                    },
                                                    colors = CheckboxDefaults.colors(
                                                        checkedColor = monthTone.accent,
                                                        uncheckedColor = monthTone.accent.copy(alpha = 0.7f),
                                                        checkmarkColor = Color.White
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6/7. QUESTION COUNT & PATTERN ALLOCATION / CUSTOM SECTIONS READINESS
            item {
                val poolTone = MockGenPalette.Sage
                val stepLabel = if (isUsingCustomSections) {
                    "6. Custom Sections Readiness & Pool"
                } else {
                    "7. Question Count & Pattern Allocation"
                }
                Text(
                    text = stepLabel,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MockGenPalette.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                )

                val availablePoolCount = if (isUsingCustomSections) {
                    customSectionValidation.totalAvailable
                } else {
                    eligiblePool.size
                }
                val isInsufficient = if (isUsingCustomSections) {
                    customSectionsSnapshot.isNotEmpty() && customSectionValidation.issues.any {
                        it.shortage > 0 || it.available < it.requested || it.requested <= 0
                    }
                } else {
                    availablePoolCount < requestedQuestionsCount
                }
                val noSelection = if (isUsingCustomSections) {
                    customSectionsSnapshot.isEmpty() ||
                        customSectionValidation.issues.any { it.detailMessage == "Select at least one valid question source." }
                } else {
                    !selectedEntireCurrentAffairs && selectedCAContractMonths.value.isEmpty() && selectedSubjectIds.value.isEmpty()
                }
                val hasCa = isCaSelected()
                val totalAllocated = if (isUsingCustomSections) {
                    customSectionValidation.allocations.sumOf { it.questions.size }
                } else {
                    selectedSubjectIds.value.sumOf { subjectManualAllocations[it] ?: 0 } + (if (hasCa) caManualAllocation else 0)
                }
                val isAllocationMatched = if (isUsingCustomSections) {
                    customSectionsSnapshot.isNotEmpty() && customSectionValidation.isValid
                } else {
                    (totalAllocated == requestedQuestionsCount) && (totalAllocated > 0)
                }
                val targetQuestionCount = generationQuestionCount

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = poolTone.fill),
                    border = BorderStroke(
                        width = 1.2.dp,
                        color = if (isInsufficient || (!isAllocationMatched && !noSelection)) MockGenPalette.AccentAmber else poolTone.border
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("question_pool_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Total Question Pool Available",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = MockGenPalette.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isInsufficient) MockGenPalette.AccentCoral else poolTone.accent
                            ) {
                                Text(
                                    text = "$availablePoolCount Unique Qs",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (isUsingCustomSections) {
                            // Compact 3-column horizontal readiness strip for Custom Sections mode
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    Triple("Sections", "${customSectionsSnapshot.size}", MockGenPalette.Lavender),
                                    Triple("Total Qs", "$targetQuestionCount", MockGenPalette.Peach),
                                    Triple("Duration", "${customSectionsSnapshot.sumOf { it.durationMinutes.coerceAtLeast(0) }}m", MockGenPalette.Champagne)
                                ).forEach { (metricLabel, metricValue, metricTone) ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = metricTone.fill,
                                        border = BorderStroke(1.dp, metricTone.border),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = metricValue,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = metricTone.accent,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = metricLabel,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MockGenPalette.InkSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            if (customSectionsSnapshot.isEmpty()) {
                                Surface(
                                    color = MockGenPalette.Champagne.fill,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MockGenPalette.Champagne.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = MockGenPalette.Champagne.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Add at least one custom section above and select its Subjects, Units, Topics, or Current Affairs.",
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            color = MockGenPalette.InkPrimary
                                        )
                                    }
                                }
                            } else if (customSectionValidation.isValid) {
                                Surface(
                                    color = poolTone.selectedFill,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, poolTone.accent),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = poolTone.accent,
                                            modifier = Modifier.size(19.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "All ${customSectionsSnapshot.size} Sections Validated ($totalAllocated / $targetQuestionCount Qs)",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = poolTone.accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Each custom section has unique, non-overlapping questions ready for generation.",
                                                fontSize = 11.5.sp,
                                                color = MockGenPalette.InkSecondary
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    customSectionValidation.issues.forEach { issue ->
                                        Surface(
                                            color = MockGenPalette.Coral.fill,
                                            shape = RoundedCornerShape(9.dp),
                                            border = BorderStroke(1.dp, MockGenPalette.Coral.border),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.WarningAmber,
                                                    contentDescription = null,
                                                    tint = MockGenPalette.Coral.accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "${issue.sourceName}: ${issue.detailMessage}",
                                                    fontSize = 11.5.sp,
                                                    lineHeight = 15.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MockGenPalette.Coral.accent
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Standard Mode: Target Total Number of Questions setting
                            Text(
                                text = "Set Total Number of Questions",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                color = MockGenPalette.InkPrimary,
                                maxLines = 1
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(50, 100, 150, 200).forEach { amount ->
                                    val isSelected = requestedQuestionsCount == amount
                                    Surface(
                                        onClick = {
                                            requestedQuestionsCount = amount
                                            customTotalInput = amount.toString()
                                            distributeQuestionsEvenly(amount)
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (isSelected) poolTone.accent else MockGenPalette.ChipUnselected,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) poolTone.accent else poolTone.border
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                            Text(
                                                text = if (amount == 150) "150 Std" else "$amount Qs",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSelected) Color.White else MockGenPalette.InkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            // Custom Total Questions Input Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = customTotalInput,
                                    onValueChange = { newVal ->
                                        customTotalInput = newVal.filter { it.isDigit() }
                                        val parsed = customTotalInput.toIntOrNull()
                                        if (parsed != null && parsed in 5..500) {
                                            requestedQuestionsCount = parsed
                                        }
                                    },
                                    label = { Text("Custom Total Qs", fontSize = 11.5.sp, maxLines = 1) },
                                    placeholder = { Text("e.g. 150") },
                                    textStyle = TextStyle(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MockGenPalette.InkPrimary
                                    ),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = textFieldColors,
                                    modifier = Modifier.weight(1f)
                                )

                                Button(
                                    onClick = {
                                        val parsed = customTotalInput.toIntOrNull() ?: requestedQuestionsCount
                                        requestedQuestionsCount = parsed
                                        distributeQuestionsEvenly(parsed)
                                        Toast.makeText(context, "Evenly distributed across selections", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MockGenPalette.AccentTeal,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.height(44.dp)
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Auto-Distribute",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Subject-wise & Current Affairs Manual Allocations List
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Manual Subject-wise Question Allocation",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = MockGenPalette.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Specify exact questions per subject and current affairs to match your exam pattern.",
                                    fontSize = 11.5.sp,
                                    color = MockGenPalette.InkSecondary
                                )
                            }

                            if (selectedSubjectIds.value.isEmpty() && !hasCa) {
                                Text(
                                    text = "Select at least one Subject or Current Affairs above to allocate questions.",
                                    fontSize = 12.sp,
                                    color = MockGenPalette.InkSecondary,
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    selectedSubjectIds.value.forEachIndexed { idx, subId ->
                                        val subj = SampleData.subjectsState.find { it.id == subId }
                                        val count = subjectManualAllocations[subId] ?: 0
                                        val subPoolSize = eligiblePool.count { it.subjectId == subId }
                                        val rowTone = MockGenPalette.SubjectCardCycle[idx % MockGenPalette.SubjectCardCycle.size]

                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = rowTone.fill,
                                            border = BorderStroke(1.dp, rowTone.border),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = subj?.name ?: "Subject",
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 12.5.sp,
                                                        color = MockGenPalette.InkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "Pool Available: $subPoolSize Qs",
                                                        fontSize = 11.sp,
                                                        color = if (count > subPoolSize) MockGenPalette.AccentCoral else MockGenPalette.InkSecondary,
                                                        maxLines = 1
                                                    )
                                                }

                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            if (count > 0) {
                                                                subjectManualAllocations[subId] = count - 5.coerceAtMost(count)
                                                            }
                                                        },
                                                        modifier = Modifier.size(34.dp)
                                                    ) {
                                                        Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease", tint = rowTone.accent)
                                                    }

                                                    var textVal by remember(count) { mutableStateOf(count.toString()) }
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MockGenPalette.InputSurface,
                                                        border = BorderStroke(1.2.dp, rowTone.border),
                                                        modifier = Modifier
                                                            .width(62.dp)
                                                            .height(36.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            BasicTextField(
                                                                value = textVal,
                                                                onValueChange = { nv ->
                                                                    val filtered = nv.filter { it.isDigit() }
                                                                    textVal = filtered
                                                                    val num = filtered.toIntOrNull() ?: 0
                                                                    subjectManualAllocations[subId] = num
                                                                },
                                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                                singleLine = true,
                                                                cursorBrush = SolidColor(rowTone.accent),
                                                                textStyle = TextStyle(
                                                                    textAlign = TextAlign.Center,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    fontSize = 13.5.sp,
                                                                    color = MockGenPalette.InkPrimary
                                                                ),
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }
                                                    }

                                                    IconButton(
                                                        onClick = {
                                                            subjectManualAllocations[subId] = count + 5
                                                        },
                                                        modifier = Modifier.size(34.dp)
                                                    ) {
                                                        Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase", tint = rowTone.accent)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Current Affairs Manual Input
                                    if (hasCa) {
                                        val caPoolSize = eligiblePool.count { it.subjectId == "subj-current-affairs" }
                                        val caTone = MockGenPalette.Champagne
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = caTone.fill,
                                            border = BorderStroke(1.dp, caTone.border),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Current Affairs",
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 12.5.sp,
                                                        color = MockGenPalette.InkPrimary,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = "Pool Available: $caPoolSize Qs",
                                                        fontSize = 11.sp,
                                                        color = if (caManualAllocation > caPoolSize) MockGenPalette.AccentCoral else caTone.accent,
                                                        maxLines = 1
                                                    )
                                                }

                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            if (caManualAllocation > 0) {
                                                                caManualAllocation = caManualAllocation - 5.coerceAtMost(caManualAllocation)
                                                            }
                                                        },
                                                        modifier = Modifier.size(34.dp)
                                                    ) {
                                                        Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease", tint = caTone.accent)
                                                    }

                                                    var caTextVal by remember(caManualAllocation) { mutableStateOf(caManualAllocation.toString()) }
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MockGenPalette.InputSurface,
                                                        border = BorderStroke(1.2.dp, caTone.border),
                                                        modifier = Modifier
                                                            .width(62.dp)
                                                            .height(36.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            BasicTextField(
                                                                value = caTextVal,
                                                                onValueChange = { nv ->
                                                                    val filtered = nv.filter { it.isDigit() }
                                                                    caTextVal = filtered
                                                                    val num = filtered.toIntOrNull() ?: 0
                                                                    caManualAllocation = num
                                                                },
                                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                                singleLine = true,
                                                                cursorBrush = SolidColor(caTone.accent),
                                                                textStyle = TextStyle(
                                                                    textAlign = TextAlign.Center,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    fontSize = 13.5.sp,
                                                                    color = MockGenPalette.InkPrimary
                                                                ),
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }
                                                    }

                                                    IconButton(
                                                        onClick = {
                                                            caManualAllocation = caManualAllocation + 5
                                                        },
                                                        modifier = Modifier.size(34.dp)
                                                    ) {
                                                        Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase", tint = caTone.accent)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Automated Live Validation Banner (Standard Mode)
                            if (noSelection) {
                                Surface(
                                    color = MockGenPalette.Champagne.fill,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MockGenPalette.Champagne.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = MockGenPalette.Champagne.accent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Please select at least one subject or current affairs to configure test.",
                                            fontSize = 12.sp,
                                            color = MockGenPalette.InkPrimary
                                        )
                                    }
                                }
                            } else if (isAllocationMatched) {
                                Surface(
                                    color = poolTone.selectedFill,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, poolTone.accent),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = poolTone.accent, modifier = Modifier.size(19.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Perfect Match: $totalAllocated / $targetQuestionCount Questions",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = poolTone.accent,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "Subject-wise & Current Affairs quantities match the total test pattern 100%.",
                                                fontSize = 11.5.sp,
                                                color = MockGenPalette.InkSecondary
                                            )
                                        }
                                    }
                                }
                            } else {
                                val bannerTone = if (totalAllocated < requestedQuestionsCount) MockGenPalette.Champagne else MockGenPalette.Coral
                                Surface(
                                    color = bannerTone.fill,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, bannerTone.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (totalAllocated < requestedQuestionsCount) Icons.Default.Info else Icons.Default.Error,
                                                contentDescription = null,
                                                tint = bannerTone.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (totalAllocated < requestedQuestionsCount)
                                                    "Under-allocated: $totalAllocated / $targetQuestionCount Qs (Need ${targetQuestionCount - totalAllocated} more)"
                                                else
                                                    "Over-allocated: $totalAllocated / $targetQuestionCount Qs (Reduce by ${totalAllocated - targetQuestionCount})",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp,
                                                color = bannerTone.accent
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    distributeQuestionsEvenly(targetQuestionCount)
                                                },
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = MockGenPalette.ChipUnselected,
                                                    contentColor = MockGenPalette.InkPrimary
                                                ),
                                                border = BorderStroke(1.dp, MockGenPalette.ChipBorder),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(38.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text("Balance Evenly", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            }

                                            Button(
                                                onClick = {
                                                    requestedQuestionsCount = totalAllocated
                                                    customTotalInput = totalAllocated.toString()
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = mainActionBtnColor,
                                                    contentColor = Color.White
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(38.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "Set Total: $totalAllocated Qs",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (isInsufficient) {
                                Surface(
                                    color = MockGenPalette.Coral.fill,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, MockGenPalette.Coral.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Error, contentDescription = null, tint = MockGenPalette.Coral.accent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Available pool has only $availablePoolCount questions. Select additional units/topics or lower the question target.",
                                            fontSize = 11.5.sp,
                                            color = MockGenPalette.Coral.accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 7/8. REVIEW SUMMARY & GENERATE
            item {
                val summaryTone = MockGenPalette.Champagne
                val reviewStepNumber = if (isUsingCustomSections) 7 else 8
                Text(
                    text = "$reviewStepNumber. Review Mock Test Summary",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MockGenPalette.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                )

                val availablePoolCount = if (isUsingCustomSections) {
                    customSectionValidation.totalAvailable
                } else {
                    eligiblePool.size
                }
                val isInsufficient = if (isUsingCustomSections) {
                    customSectionsSnapshot.isNotEmpty() && customSectionValidation.issues.any {
                        it.shortage > 0 || it.available < it.requested || it.requested <= 0
                    }
                } else {
                    availablePoolCount < requestedQuestionsCount
                }
                val noSelection = if (isUsingCustomSections) {
                    customSectionsSnapshot.isEmpty() ||
                        customSectionValidation.issues.any { it.detailMessage == "Select at least one valid question source." }
                } else {
                    !selectedEntireCurrentAffairs && selectedCAContractMonths.value.isEmpty() && selectedSubjectIds.value.isEmpty()
                }
                val hasCa = isCaSelected()
                val totalAllocated = if (isUsingCustomSections) {
                    customSectionValidation.allocations.sumOf { it.questions.size }
                } else {
                    selectedSubjectIds.value.sumOf { subjectManualAllocations[it] ?: 0 } + (if (hasCa) caManualAllocation else 0)
                }
                val isAllocationMatched = if (isUsingCustomSections) {
                    customSectionsSnapshot.isNotEmpty() && customSectionValidation.isValid
                } else {
                    (totalAllocated == requestedQuestionsCount) && (totalAllocated > 0)
                }
                val targetQuestionCount = generationQuestionCount
                val isGenerationEnabled = if (isUsingCustomSections) {
                    customSectionsSnapshot.isNotEmpty() && customSectionValidation.isValid
                } else {
                    !isInsufficient && !noSelection && isAllocationMatched
                }

                val customCaSummary = when {
                    customSectionsSnapshot.any { it.currentAffairsSelectedAll } -> "All Months"
                    else -> {
                        val distinctMonths = customSectionsSnapshot.flatMap { it.currentAffairsMonths }.distinct().size
                        if (distinctMonths > 0) "$distinctMonths Months" else "Not Included"
                    }
                }
                val selectedSubjectsSummary = if (isUsingCustomSections) {
                    val count = customSectionsSnapshot.flatMap { it.entireSubjectIds + it.subjectIds }.distinct().size
                    "$count Subjects"
                } else {
                    "${selectedSubjectIds.value.size} Subjects"
                }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = summaryTone.fill),
                    border = BorderStroke(1.2.dp, summaryTone.border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Configuration Overview",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = MockGenPalette.InkPrimary,
                                maxLines = 1
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isGenerationEnabled) MockGenPalette.AccentEmerald else MockGenPalette.AccentAmber
                            ) {
                                Text(
                                    text = if (isGenerationEnabled) "Ready" else "Incomplete",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Compact 2-column horizontal metrics grid (never wraps vertically)
                        val summaryItems = listOf(
                            "Test Type" to selectedMockTestMode.displayName,
                            "Category" to selectedCategory.label,
                            "Mode" to if (isUsingCustomSections) "${customSectionsSnapshot.size} Custom Secs" else "Standard Mix",
                            "Questions" to "$targetQuestionCount Qs",
                            "Duration" to "$generationDurationMinutes Min",
                            "Marks" to "+$positiveMarksValue / ${if (negativeMarksValue == 0.0) "0" else "-$negativeMarksValue"}",
                            "Subjects" to selectedSubjectsSummary,
                            "Current Affairs" to if (isUsingCustomSections) customCaSummary else if (hasCa) "$caManualAllocation Qs" else "Not Included",
                            "Pool Size" to "$availablePoolCount Unique",
                            "Allocation" to if (isAllocationMatched) "OK ($totalAllocated/$targetQuestionCount)" else "$totalAllocated/$targetQuestionCount"
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            summaryItems.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    pair.forEach { (label, value) ->
                                        Surface(
                                            shape = RoundedCornerShape(9.dp),
                                            color = MockGenPalette.ChipUnselected,
                                            border = BorderStroke(1.dp, summaryTone.border.copy(alpha = 0.65f)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MockGenPalette.InkSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = value,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MockGenPalette.InkPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (isGeneratingTest) return@Button
                                val testTitle = "${selectedMockTestMode.displayName} (${selectedCategory.label}) - ${generationQuestionCount}Q Pattern"
                                val finalMarks = totalMarksInput.ifEmpty { "100" }.toDoubleOrNull() ?: (generationQuestionCount * positiveMarksValue)

                                val finalSubjectConfigs = selectedSubjectIds.value.map { subId ->
                                    val subj = SampleData.subjectsState.find { it.id == subId }
                                    val unitIds = selectedUnitIds.value.filter { uid -> subj?.units?.any { it.id == uid } == true }
                                    val topicIds = selectedTopicIds.value.filter { tid -> subj?.units?.flatMap { it.topics }?.any { it.id == tid } == true }
                                    val count = subjectManualAllocations[subId] ?: (requestedQuestionsCount / selectedSubjectIds.value.size.coerceAtLeast(1))

                                    SubjectQuestionConfig(
                                        subjectId = subId,
                                        subjectName = subj?.name ?: "Subject",
                                        requestedCount = count,
                                        unitIds = unitIds,
                                        topicIds = topicIds
                                    )
                                } + if (hasCa && caManualAllocation > 0) listOf(
                                    SubjectQuestionConfig(
                                        subjectId = "subj-current-affairs",
                                        subjectName = "Current Affairs",
                                        requestedCount = caManualAllocation
                                    )
                                ) else emptyList()

                                val generatedSections = if (isUsingCustomSections) {
                                    customSections.toList().mapIndexed { index, section ->
                                        section.copy(sectionOrder = index)
                                    }
                                } else {
                                    emptyList()
                                }
                                val customSourceSubjectIds = generatedSections
                                    .flatMap { it.entireSubjectIds + it.subjectIds }
                                    .distinct()
                                val customSourceUnitIds = generatedSections.flatMap { it.unitIds }.distinct()
                                val customSourceTopicIds = generatedSections.flatMap { it.topicIds }.distinct()
                                val customSourceMonthTitles = if (generatedSections.any { it.currentAffairsSelectedAll }) {
                                    currentAffairsMonths.map { it.title }.distinct()
                                } else {
                                    generatedSections
                                        .flatMap { it.currentAffairsMonths }
                                        .map { it.removePrefix("ca-month-") }
                                        .distinct()
                                        .mapNotNull { monthId ->
                                            currentAffairsMonths.find { it.id == monthId }?.title
                                        }
                                        .distinct()
                                }
                                val standardMonthTitles = if (selectedEntireCurrentAffairs) {
                                    currentAffairsMonths.map { it.title }.distinct()
                                } else {
                                    selectedCAContractMonths.value.toList()
                                        .mapNotNull { monthId ->
                                            currentAffairsMonths.find { it.id == monthId.removePrefix("ca-month-") }?.title
                                        }
                                        .distinct()
                                }

                                val subjectNamesSnapshot = (if (isUsingCustomSections) customSourceSubjectIds else selectedSubjectIds.value.toList())
                                    .mapNotNull { subId -> SampleData.subjectsState.find { it.id == subId }?.name }
                                    .distinct()
                                val unitNamesSnapshot = (if (isUsingCustomSections) customSourceUnitIds else selectedUnitIds.value.toList())
                                    .mapNotNull { uid -> SampleData.subjectsState.flatMap { it.units }.find { it.id == uid }?.name }
                                    .distinct()
                                val topicNamesSnapshot = (if (isUsingCustomSections) customSourceTopicIds else selectedTopicIds.value.toList())
                                    .mapNotNull { tid -> SampleData.subjectsState.flatMap { it.units }.flatMap { it.topics }.find { it.id == tid }?.name }
                                    .distinct()
                                val poolSnapshot = if (isUsingCustomSections) sectionQuestionPool else eligiblePool
                                val configId = UUID.randomUUID().toString()

                                coroutineScope.launch {
                                    isGeneratingTest = true
                                    try {
                                        yield()
                                        val mockTest = withContext(Dispatchers.Default) {
                                            MockTestEngine.generateTest(
                                                appId = activeApp.id,
                                                title = testTitle,
                                                examType = selectedCategory.label,
                                                testMode = selectedMockTestMode,
                                                configs = if (isUsingCustomSections) emptyList() else finalSubjectConfigs,
                                                totalQuestions = generationQuestionCount,
                                                positiveMarks = positiveMarksValue,
                                                negativeMarks = negativeMarksValue,
                                                durationMinutes = generationDurationMinutes,
                                                totalMarks = finalMarks,
                                                difficulty = "Mixed",
                                                selectionMode = if (isUsingCustomSections) "Custom Sections" else if ((selectedSubjectIds.value.size + (if (hasCa) 1 else 0)) <= 1) "Random" else "Manual",
                                                selectedSubjectNames = subjectNamesSnapshot,
                                                selectedUnitNames = unitNamesSnapshot,
                                                selectedTopicNames = topicNamesSnapshot,
                                                selectedCurrentAffairsMonths = if (isUsingCustomSections) customSourceMonthTitles else standardMonthTitles,
                                                availableQuestionPoolCount = availablePoolCount,
                                                examMode = if (isRealExamMode) "REAL_EXAM" else "PRACTICE",
                                                randomizeQuestionOrder = questionOrderRandomized,
                                                randomizeAnswerOptions = answerOptionRandomized,
                                                allQuestions = poolSnapshot,
                                                pastTests = pastTests,
                                                customSections = generatedSections,
                                                monthlyCurrentAffairs = currentAffairsMonths,
                                                configurationId = configId
                                            )
                                        }
                                        onTestGenerated(mockTest)
                                        generatedTestResult = mockTest
                                        showSuccessDialog = true
                                    } finally {
                                        isGeneratingTest = false
                                    }
                                }
                            },
                            enabled = isGenerationEnabled && !isGeneratingTest,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = mainActionBtnColor,
                                contentColor = Color.White,
                                disabledContainerColor = MockGenPalette.AlmondCream.border.copy(alpha = 0.55f),
                                disabledContentColor = MockGenPalette.InkSecondary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("generate_mock_test_button")
                        ) {
                            if (isGeneratingTest) {
                                PremiumRainbowLoader(
                                    size = RainbowLoaderSize.SMALL,
                                    customDiameter = 20.dp,
                                    showHaloBackdrop = false,
                                    contentDesc = "Generating Mock Test",
                                    testTag = "mock_test_generate_loader"
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Generating Mock Test...",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.FlashOn,
                                    contentDescription = null,
                                    tint = if (isGenerationEnabled) Color.White else MockGenPalette.InkSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = adminConfig.generateButtonText,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isGenerationEnabled) Color.White else MockGenPalette.InkSecondary,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSectionDialog) {
        val currentEditIdx = editingSectionIndex
        CustomSectionEditorDialog(
            isEditing = currentEditIdx != null,
            initialName = sectionNameInput,
            initialQuestions = sectionQuestionsInput,
            initialMinutes = sectionMinutesInput,
            textFieldColors = textFieldColors,
            onDismiss = {
                showAddSectionDialog = false
                editingSectionIndex = null
            },
            onConfirm = { name, questions, minutes ->
                if (currentEditIdx != null && currentEditIdx in customSections.indices) {
                    val existing = customSections[currentEditIdx]
                    customSections[currentEditIdx] = existing.copy(
                        name = name,
                        requestedQuestions = questions,
                        durationMinutes = minutes
                    )
                } else {
                    customSections.add(
                        CustomMockTestSection(
                            name = name,
                            requestedQuestions = questions,
                            durationMinutes = minutes,
                            sectionOrder = customSections.size,
                            subjectIds = emptyList(),
                            entireSubjectIds = emptyList(),
                            unitIds = emptyList(),
                            topicIds = emptyList(),
                            currentAffairsSelectedAll = false,
                            currentAffairsMonths = emptyList(),
                            difficulty = "Mixed"
                        )
                    )
                }
                showAddSectionDialog = false
                editingSectionIndex = null
            },
            onInvalidInput = {
                Toast.makeText(context, "Enter a section name, questions, and duration.", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // SUCCESS DIALOG GENERATED
    if (showSuccessDialog && generatedTestResult != null) {
        val test = generatedTestResult!!
        Dialog(onDismissRequest = { showSuccessDialog = false }) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MockGenPalette.DialogSurface),
                border = BorderStroke(1.5.dp, MockGenPalette.Sage.border),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(MockGenPalette.Sage.fill, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Success",
                            tint = MockGenPalette.Sage.accent,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Mock Test Generated!",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MockGenPalette.InkPrimary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Successfully compiled your ${test.totalQuestions}-question mock test with real syllabus items. It has been saved to your dashboard.",
                        fontSize = 12.5.sp,
                        color = MockGenPalette.InkSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            showSuccessDialog = false
                            onStartGeneratedTest(test)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = mainActionBtnColor,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("start_generated_mock_test_button"),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Start Mock Test Now",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            showSuccessDialog = false
                            onNavigateToAvailableTests()
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MockGenPalette.ChipUnselected,
                            contentColor = MockGenPalette.InkPrimary
                        ),
                        border = BorderStroke(1.dp, MockGenPalette.ChipBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("view_saved_mock_tests_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Dashboard,
                            contentDescription = null,
                            tint = MockGenPalette.InkPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "View Saved Tests",
                            fontWeight = FontWeight.SemiBold,
                            color = MockGenPalette.InkPrimary,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
