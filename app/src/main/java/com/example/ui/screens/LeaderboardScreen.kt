package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.model.*
import com.example.repository.LeaderboardRepository
import com.example.repository.UserProgressRepository
import com.example.ui.components.LightStatusBarIcons
import com.example.ui.components.UnifiedLuxuryScreenTopBar

// Coordinated Plain Luxury Pastel Palette for Leaderboard
private val LbCanvasBg = Color(0xFFFAF1E8)            // Warm Champagne Cream Canvas
private val LbTopBarBg = Color(0xFFFFF6EC)            // Soft Alabaster Champagne Header
private val LbTopBarBorder = Color(0xFFEBD7C2)
private val LbInkPrimary = Color(0xFF2B1E28)          // Deep Plum Charcoal Ink
private val LbInkSecondary = Color(0xFF6B5363)        // Muted Berry Slate Ink
private val LbRoseAccent = Color(0xFFC2185B)          // Rich Berry Rose

// Unique Card Surface & Border Pairs
private val LbPodiumCardBg = Color(0xFFFFF3DC)        // Champagne
private val LbPodiumCardBorder = Color(0xFFE9C786)

private val LbTableCardBg = Color(0xFFF0EBFC)         // Lavender
private val LbTableCardBorder = Color(0xFFCBBBF5)

private val LbYourRankCardBg = Color(0xFFFCE2EB)      // Blush Pink
private val LbYourRankCardBorder = Color(0xFFF1A3BD)

private val LbPerfQuadBg = Color(0xFFE1F3F1)          // Soft Teal
private val LbPerfQuadBorder = Color(0xFF97D8D0)

private val LbBadgesQuadBg = Color(0xFFFFEAD9)        // Peach
private val LbBadgesQuadBorder = Color(0xFFF4BC91)

private val LbSubjectQuadBg = Color(0xFFE5F3E7)       // Sage
private val LbSubjectQuadBorder = Color(0xFFA2D2A9)

private val LbWeeklyQuadBg = Color(0xFFFCE5E7)        // Coral
private val LbWeeklyQuadBorder = Color(0xFFF1AAB4)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {}
) {
    LightStatusBarIcons()
    BackHandler { onBack() }

    val context = LocalContext.current
    val currentAppId = SampleData.currentActiveAppId.value

    // Modern Architecture: Using ViewModel for Firestore-backed Leaderboard
    val viewModel: com.example.viewmodel.LeaderboardViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return com.example.viewmodel.LeaderboardViewModel(context) as T
            }
        }
    )

    val uiState by viewModel.uiState.collectAsState()

    // Fetch leaderboard data on entry
    LaunchedEffect(currentAppId) {
        viewModel.fetchLeaderboard(currentAppId)
    }

    val db = remember { AppDatabase.getInstance(context) }
    val userProgressRepo = remember { UserProgressRepository(db) }

    val leaderboardRepo = remember { LeaderboardRepository.getInstance(context) }
    val repoCandidates by leaderboardRepo.allCandidates.collectAsState()
    val currentUserCandidate by leaderboardRepo.currentUserEntry.collectAsState()

    val allCandidates = remember(uiState, repoCandidates) {
        val fromFirestore = (uiState as? com.example.viewmodel.LeaderboardUiState.Success)?.candidates
        if (!fromFirestore.isNullOrEmpty()) fromFirestore else repoCandidates
    }

    val userProgress by userProgressRepo.getUserProgress(currentAppId)
        .collectAsState(initial = UserProgress(appId = currentAppId))
    val performanceSummary by userProgressRepo.getPerformanceSummary(currentAppId)
        .collectAsState(initial = MockTestPerformanceSummary())

    // Active Filter Tabs
    var selectedFilterTab by remember { mutableStateOf("Overall") }
    var selectedTimePeriod by remember { mutableStateOf("Overall") }
    var showPeriodMenu by remember { mutableStateOf(false) }

    var selectedTablePeriod by remember { mutableStateOf("This Month") }
    var showTablePeriodMenu by remember { mutableStateOf(false) }

    val rankedCandidates = remember(allCandidates, selectedFilterTab, selectedTimePeriod, currentAppId) {
        val tab = when {
            selectedTimePeriod.equals("This Week", ignoreCase = true) -> LeaderboardTab.WEEKLY
            selectedTimePeriod.equals("This Month", ignoreCase = true) || selectedFilterTab.equals("Monthly", ignoreCase = true) -> LeaderboardTab.MONTHLY
            selectedFilterTab.equals("Subjects", ignoreCase = true) -> LeaderboardTab.SUBJECT
            else -> LeaderboardTab.OVERALL
        }
        val subjectKey = when {
            selectedFilterTab.equals("Subjects", ignoreCase = true) -> "indian_economy"
            else -> null
        }
        leaderboardRepo.getRankedCandidates(
            tab = tab,
            activeAppId = currentAppId,
            subjectFilter = subjectKey
        )
    }

    // Top 3 Candidates from ranked list
    val top1 = remember(rankedCandidates) {
        rankedCandidates.getOrNull(0) ?: rankedCandidates.find { it.rank == 1 } ?: LeaderboardCandidate(
            userId = "1", displayName = "Top Candidate", xp = 0, accuracyPercentage = 0f,
            testsCompleted = 0, streakDays = 0, rank = 1
        )
    }
    val top2 = remember(rankedCandidates) {
        rankedCandidates.getOrNull(1) ?: rankedCandidates.find { it.rank == 2 } ?: LeaderboardCandidate(
            userId = "2", displayName = "Rank 2 Candidate", xp = 0, accuracyPercentage = 0f,
            testsCompleted = 0, streakDays = 0, rank = 2
        )
    }
    val top3 = remember(rankedCandidates) {
        rankedCandidates.getOrNull(2) ?: rankedCandidates.find { it.rank == 3 } ?: LeaderboardCandidate(
            userId = "3", displayName = "Rank 3 Candidate", xp = 0, accuracyPercentage = 0f,
            testsCompleted = 0, streakDays = 0, rank = 3
        )
    }

    // Ranks 4 to 10 for table
    val tableCandidates = remember(rankedCandidates, selectedTablePeriod) {
        val sortedForTable = when {
            selectedTablePeriod.equals("This Week", ignoreCase = true) ->
                rankedCandidates.sortedByDescending { it.weeklyXp }.mapIndexed { idx, c -> c.copy(rank = idx + 1) }
            selectedTablePeriod.equals("This Month", ignoreCase = true) ->
                rankedCandidates.sortedByDescending { it.monthlyXp }.mapIndexed { idx, c -> c.copy(rank = idx + 1) }
            else -> rankedCandidates
        }
        sortedForTable.filter { it.rank in 4..10 }
    }

    // User's Own Real Performance Values
    val rankedCurrentUser = remember(rankedCandidates, currentUserCandidate) {
        rankedCandidates.find { it.isCurrentUser } ?: currentUserCandidate
    }
    val userRankDisplay = rankedCurrentUser?.rank ?: (rankedCandidates.size + 1)
    val userPointsDisplay = if (userProgress.totalXp > 0) userProgress.totalXp else (rankedCurrentUser?.xp ?: 0)
    val userAccuracyDisplay = when {
        performanceSummary.totalQuestionsAttempted > 0 ->
            performanceSummary.overallAccuracy.replace("%", "").toFloatOrNull()?.toInt() ?: 0
        userProgress.accuracyPercentage > 0f -> userProgress.accuracyPercentage.toInt()
        else -> rankedCurrentUser?.accuracyPercentage?.toInt() ?: 0
    }
    val userQuestionsDisplay = when {
        userProgress.completedQuestionsCount > 0 -> userProgress.completedQuestionsCount
        performanceSummary.totalQuestionsAttempted > 0 -> performanceSummary.totalQuestionsAttempted
        else -> rankedCurrentUser?.questionsAttempted ?: 0
    }
    val userStreakDisplay = if (userProgress.streakDays > 0) userProgress.streakDays else (rankedCurrentUser?.streakDays ?: 0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(LbCanvasBg)
    ) {
        val isTablet = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                UnifiedLuxuryScreenTopBar(
                    title = "LeaderBoard",
                    subtitle = "Top Learners & State Rankings",
                    emblemIcon = Icons.Default.EmojiEvents,
                    emblemBgColor = Color(0xFFFFF0CE),
                    emblemBorderColor = Color(0xFFE7C47C),
                    emblemTintColor = Color(0xFFD97706),
                    titleColor = LbInkPrimary,
                    subtitleColor = LbInkSecondary,
                    topBarBgColor = LbTopBarBg,
                    topBarBorderColor = LbTopBarBorder,
                    headerTheme = com.example.ui.components.PremiumHeaderThemes.Leaderboard,
                    onBack = onBack,
                    onNavigateToHome = onNavigateToHome,
                    trailingContent = {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFFE9D6), // Warm Peach Pill
                                border = BorderStroke(1.dp, Color(0xFFF3BF95)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .testTag("leaderboard_period_dropdown")
                                    .clickable { showPeriodMenu = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        tint = Color(0xFF9A3412),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = selectedTimePeriod,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF9A3412),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = null,
                                        tint = Color(0xFF9A3412),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showPeriodMenu,
                                onDismissRequest = { showPeriodMenu = false },
                                containerColor = Color(0xFFFFF6EB)
                            ) {
                                listOf("Overall", "This Month", "This Week", "Today").forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option, fontWeight = FontWeight.Bold, color = LbInkPrimary) },
                                        onClick = {
                                            selectedTimePeriod = option
                                            showPeriodMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            },
            containerColor = LbCanvasBg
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
                    // SECTION 1: Distinct Pastel Filter Pills (Overall, Subjects, Monthly)
                    item {
                        val filterTabs = listOf(
                            LbFilterPillMeta("Overall", Icons.Default.LocalFireDepartment, "Overall", Color(0xFFFFEADC), Color(0xFFF3BF95), Color(0xFFC2410C), Color(0xFFD8436B)),
                            LbFilterPillMeta("Subjects", Icons.Outlined.School, "Subjects", Color(0xFFEEE8FC), Color(0xFFCBBBF5), Color(0xFF5B21B6), Color(0xFF6D28D9)),
                            LbFilterPillMeta("Monthly", Icons.Outlined.CalendarMonth, "Monthly", Color(0xFFE0F4F1), Color(0xFF97D8D0), Color(0xFF0F766E), Color(0xFF0D9488))
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(filterTabs) { meta ->
                                val isActive = selectedFilterTab == meta.key
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isActive) meta.activeBg else meta.inactiveBg,
                                    border = BorderStroke(1.2.dp, if (isActive) meta.activeBg else meta.inactiveBorder),
                                    shadowElevation = if (isActive) 2.dp else 0.5.dp,
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .testTag("leaderboard_tab_${meta.key.lowercase()}")
                                        .clickable { selectedFilterTab = meta.key }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = meta.icon,
                                            contentDescription = meta.label,
                                            tint = if (isActive) Color.White else meta.inactiveInk,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = meta.label,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isActive) Color.White else meta.inactiveInk,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 2: Top 3 Learners Podium Card (Warm Champagne Cream)
                    item {
                        TopThreePodiumView(
                            top1 = top1,
                            top2 = top2,
                            top3 = top3
                        )
                    }

                    // SECTION 3: Top Learners Table Card (Soft Lavender Mist)
                    item {
                        TopLearnersTableCard(
                            candidates = tableCandidates,
                            selectedPeriod = selectedTablePeriod,
                            onPeriodClick = { showTablePeriodMenu = true },
                            showPeriodMenu = showTablePeriodMenu,
                            onDismissMenu = { showTablePeriodMenu = false },
                            onSelectPeriod = { period ->
                                selectedTablePeriod = period
                                showTablePeriodMenu = false
                            }
                        )
                    }

                    // SECTION 4: Your Rank Highlight Banner (Blush Pink)
                    item {
                        YourRankBannerCard(
                            rank = userRankDisplay,
                            points = userPointsDisplay,
                            accuracy = userAccuracyDisplay,
                            questions = userQuestionsDisplay,
                            streak = userStreakDisplay
                        )
                    }

                    // SECTION 5: 4-Quadrant Performance Grid (Each card with a unique plain pastel identity)
                    item {
                        if (isTablet) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        YourPerformanceQuadrantCard(
                                            accuracy = userAccuracyDisplay,
                                            points = userPointsDisplay,
                                            questions = userQuestionsDisplay,
                                            streak = userStreakDisplay
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        BadgesAndAchievementsQuadrantCard()
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        SubjectWiseRankQuadrantCard(
                                            currentUser = rankedCurrentUser,
                                            allCandidates = rankedCandidates
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        WeeklyProgressQuadrantCard(currentAppId)
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                YourPerformanceQuadrantCard(
                                    accuracy = userAccuracyDisplay,
                                    points = userPointsDisplay,
                                    questions = userQuestionsDisplay,
                                    streak = userStreakDisplay
                                )
                                BadgesAndAchievementsQuadrantCard()
                                SubjectWiseRankQuadrantCard(
                                    currentUser = rankedCurrentUser,
                                    allCandidates = rankedCandidates
                                )
                                WeeklyProgressQuadrantCard(currentAppId)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class LbFilterPillMeta(
    val key: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val inactiveBg: Color,
    val inactiveBorder: Color,
    val inactiveInk: Color,
    val activeBg: Color
)

// ----------------------------------------------------------------------------
// COMPOSABLE 1: Top 3 Learners Podium View (Champagne Card)
// ----------------------------------------------------------------------------
@Composable
private fun TopThreePodiumView(
    top1: LeaderboardCandidate,
    top2: LeaderboardCandidate,
    top3: LeaderboardCandidate
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("leaderboard_podium_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LbPodiumCardBg),
        border = BorderStroke(1.2.dp, LbPodiumCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = Icons.Default.MilitaryTech,
                        contentDescription = null,
                        tint = Color(0xFFB45309),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "State Top 3 Podium",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF78350F)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFDE6B8),
                    border = BorderStroke(1.dp, Color(0xFFE7BF76))
                ) {
                    Text(
                        text = "Honors Tier",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF78350F),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(198.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                // Rank 2 (Soft Lavender - Left)
                PodiumColumnItem(
                    candidate = top2,
                    rank = 2,
                    podiumHeight = 92.dp,
                    avatarBg = Color(0xFFEEE8FC),
                    podiumColor = Color(0xFFE3D7FA),
                    crownColor = Color(0xFF7C3AED)
                )

                // Rank 1 (Warm Champagne Gold - Center)
                PodiumColumnItem(
                    candidate = top1,
                    rank = 1,
                    podiumHeight = 120.dp,
                    avatarBg = Color(0xFFFEF0C7),
                    podiumColor = Color(0xFFFCE29B),
                    crownColor = Color(0xFFD97706)
                )

                // Rank 3 (Blush Coral - Right)
                PodiumColumnItem(
                    candidate = top3,
                    rank = 3,
                    podiumHeight = 76.dp,
                    avatarBg = Color(0xFFFDE2E6),
                    podiumColor = Color(0xFFFAD0D5),
                    crownColor = Color(0xFFD81B60)
                )
            }
        }
    }
}

@Composable
private fun PodiumColumnItem(
    candidate: LeaderboardCandidate,
    rank: Int,
    podiumHeight: androidx.compose.ui.unit.Dp,
    avatarBg: Color,
    podiumColor: Color,
    crownColor: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        Icon(
            imageVector = Icons.Default.EmojiEvents,
            contentDescription = null,
            tint = crownColor,
            modifier = Modifier.size(if (rank == 1) 24.dp else 20.dp)
        )

        Spacer(modifier = Modifier.height(3.dp))

        Box(contentAlignment = Alignment.BottomCenter) {
            Surface(
                shape = CircleShape,
                color = avatarBg,
                border = BorderStroke(2.dp, crownColor),
                modifier = Modifier.size(if (rank == 1) 50.dp else 44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = candidate.displayName.take(2).uppercase().ifBlank { "AP" },
                        fontSize = if (rank == 1) 16.sp else 14.sp,
                        fontWeight = FontWeight.Black,
                        color = crownColor
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = crownColor,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .offset(y = 6.dp)
                    .height(17.dp)
            ) {
                Text(
                    text = "#$rank",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = candidate.displayName.ifBlank { "Aspirant" },
            fontSize = if (rank == 1) 13.sp else 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = LbInkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = "${candidate.xp} pts",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = LbInkSecondary
        )

        Spacer(modifier = Modifier.height(5.dp))

        Surface(
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            color = podiumColor,
            border = BorderStroke(1.dp, crownColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .width(if (rank == 1) 84.dp else 72.dp)
                .height(podiumHeight)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "$rank",
                    fontSize = if (rank == 1) 32.sp else 24.sp,
                    fontWeight = FontWeight.Black,
                    color = crownColor.copy(alpha = 0.72f)
                )
            }
        }
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 2: Top Learners Table Card (Soft Lavender Mist)
// ----------------------------------------------------------------------------
@Composable
private fun TopLearnersTableCard(
    candidates: List<LeaderboardCandidate>,
    selectedPeriod: String,
    onPeriodClick: () -> Unit,
    showPeriodMenu: Boolean,
    onDismissMenu: () -> Unit,
    onSelectPeriod: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LbTableCardBg),
        border = BorderStroke(1.2.dp, LbTableCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Top Learners",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF4C1D95)
                    )
                    Text(
                        text = "Real-time state candidate standings",
                        fontSize = 11.sp,
                        color = Color(0xFF5B4B7A)
                    )
                }

                Box {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFE9D6), // Warm Peach pill
                        border = BorderStroke(1.dp, Color(0xFFF3BF95)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .testTag("leaderboard_table_period_btn")
                            .clickable { onPeriodClick() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedPeriod,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF9A3412),
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = Color(0xFF9A3412),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showPeriodMenu,
                        onDismissRequest = onDismissMenu,
                        containerColor = Color(0xFFFFF6EB)
                    ) {
                        listOf("This Month", "This Week", "Overall").forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option, fontWeight = FontWeight.Bold, color = LbInkPrimary) },
                                onClick = { onSelectPeriod(option) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (candidates.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFCE9F0), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFFF4B8CE), RoundedCornerShape(12.dp))
                        .padding(vertical = 18.dp, horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFF9D174D),
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "No additional candidate standings yet",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF831843),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Complete practice sets or mock tests to populate state rankings.",
                            fontSize = 11.sp,
                            color = Color(0xFF6B5363),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val rowPalettes = listOf(
                    Triple(Color(0xFFFBEBF1), Color(0xFFF3C4D5), Color(0xFF9D174D)), // Blush
                    Triple(Color(0xFFE7F5EE), Color(0xFFAEDEC2), Color(0xFF166534)), // Sage
                    Triple(Color(0xFFFFF1E2), Color(0xFFF4C89E), Color(0xFF9A3412)), // Peach
                    Triple(Color(0xFFE4F4F2), Color(0xFFA2DCD5), Color(0xFF0F766E))  // Soft Teal
                )
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    candidates.forEachIndexed { idx, candidate ->
                        val (rowBg, rowBorder, accentInk) = rowPalettes[idx % rowPalettes.size]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg, RoundedCornerShape(12.dp))
                                .border(1.dp, rowBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "#${candidate.rank}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accentInk,
                                    modifier = Modifier.width(30.dp)
                                )

                                Surface(
                                    shape = CircleShape,
                                    color = rowBorder.copy(alpha = 0.45f),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = candidate.displayName.take(2).uppercase().ifBlank { "AP" },
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = accentInk
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(9.dp))

                                Column {
                                    Text(
                                        text = candidate.displayName.ifBlank { "Aspirant" },
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LbInkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${candidate.streakDays}d Streak • ${candidate.accuracyPercentage.toInt()}% Acc",
                                        fontSize = 10.5.sp,
                                        color = LbInkSecondary
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${candidate.xp} pts",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = accentInk
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = accentInk,
                                    modifier = Modifier.size(16.dp)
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
// COMPOSABLE 3: Your Rank Highlight Banner (Blush Pink)
// ----------------------------------------------------------------------------
@Composable
private fun YourRankBannerCard(
    rank: Int,
    points: Int,
    accuracy: Int,
    questions: Int,
    streak: Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LbYourRankCardBg),
        border = BorderStroke(1.4.dp, LbYourRankCardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = LbRoseAccent,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = "Your Current Rank",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF831843)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "#$rank",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF9D174D)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFF8C6D8),
                                border = BorderStroke(1.dp, Color(0xFFEC96B5))
                            ) {
                                Text(
                                    text = "State Standing",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF831843),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LbRoseAccent
                ) {
                    Text(
                        text = "$points pts",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BannerStatChip(
                    label = "Accuracy",
                    value = "$accuracy%",
                    bgColor = Color(0xFFE3F4EC), // Soft Sage
                    borderColor = Color(0xFFA7D9BE),
                    inkColor = Color(0xFF14532D),
                    modifier = Modifier.weight(1f)
                )
                BannerStatChip(
                    label = "Questions",
                    value = "$questions",
                    bgColor = Color(0xFFFFECDD), // Warm Peach
                    borderColor = Color(0xFFF6C299),
                    inkColor = Color(0xFF9A3412),
                    modifier = Modifier.weight(1f)
                )
                BannerStatChip(
                    label = "Streak",
                    value = "${streak}d",
                    bgColor = Color(0xFFFFF3D4), // Soft Champagne
                    borderColor = Color(0xFFEAD08B),
                    inkColor = Color(0xFF78350F),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BannerStatChip(
    label: String,
    value: String,
    bgColor: Color,
    borderColor: Color,
    inkColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, fontSize = 15.sp, fontWeight = FontWeight.Black, color = inkColor)
            Text(text = label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = inkColor.copy(alpha = 0.85f))
        }
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 4: Quadrant 1 - Your Performance (Soft Teal Mist)
// ----------------------------------------------------------------------------
@Composable
private fun YourPerformanceQuadrantCard(
    accuracy: Int,
    points: Int,
    questions: Int,
    streak: Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LbPerfQuadBg),
        border = BorderStroke(1.2.dp, LbPerfQuadBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BarChart, contentDescription = null, tint = Color(0xFF0F766E), modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(7.dp))
                    Text("Your Performance", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF134E4A))
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFC5ECE6)
                ) {
                    Text(
                        text = "Diagnostics",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F766E),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(88.dp)) {
                    Canvas(modifier = Modifier.size(78.dp)) {
                        drawArc(
                            color = Color(0xFFBFE9E2),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = Color(0xFF0F766E),
                            startAngle = -90f,
                            sweepAngle = 360f * (accuracy / 100f),
                            useCenter = false,
                            style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$accuracy%", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F766E))
                        Text("Accuracy", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF115E59))
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TealStatMiniRow("👑", "Total Points", "$points")
                    TealStatMiniRow("🟢", "Questions Attempted", "$questions")
                    TealStatMiniRow("🔥", "Current Streak", "$streak Days")
                }
            }
        }
    }
}

@Composable
private fun TealStatMiniRow(emoji: String, label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFEEFAF8), RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFFB3E5DE), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 13.sp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, fontSize = 11.sp, color = Color(0xFF115E59), fontWeight = FontWeight.Medium)
        }
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color(0xFF134E4A))
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 5: Quadrant 2 - Badges & Achievements (Warm Peach Silk)
// ----------------------------------------------------------------------------
@Composable
private fun BadgesAndAchievementsQuadrantCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LbBadgesQuadBg),
        border = BorderStroke(1.2.dp, LbBadgesQuadBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color(0xFFC2410C), modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(7.dp))
                    Text("Badges & Achievements", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF7C2D12))
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFCD9BE)
                ) {
                    Text(
                        text = "Honors",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF9A3412),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BadgeItem(emoji = "👑", title = "Top 100", bg = Color(0xFFFEF0C7), border = Color(0xFFEAC273), ink = Color(0xFF78350F))
                BadgeItem(emoji = "🎓", title = "Master", bg = Color(0xFFEEE8FC), border = Color(0xFFC8B6F5), ink = Color(0xFF4C1D95))
                BadgeItem(emoji = "🎯", title = "Accuracy", bg = Color(0xFFE0F4F1), border = Color(0xFF95D6CE), ink = Color(0xFF0F766E))
                BadgeItem(emoji = "🔥", title = "Streak", bg = Color(0xFFFCE4EC), border = Color(0xFFF2AEC6), ink = Color(0xFF9D174D))
            }
        }
    }
}

@Composable
private fun BadgeItem(emoji: String, title: String, bg: Color, border: Color, ink: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bg,
            border = BorderStroke(1.3.dp, border),
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(emoji, fontSize = 23.sp)
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(title, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = ink)
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 6: Quadrant 3 - Subject-wise Rank (Soft Sage Mist)
// ----------------------------------------------------------------------------
@Composable
private fun SubjectWiseRankQuadrantCard(
    currentUser: LeaderboardCandidate?,
    allCandidates: List<LeaderboardCandidate>
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LbSubjectQuadBg),
        border = BorderStroke(1.2.dp, LbSubjectQuadBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = Color(0xFF166534), modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(7.dp))
                    Text("Subject-wise Rank", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF14532D))
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFC9EAD0)
                ) {
                    Text(
                        text = "State Merit",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF166534),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val subjectDefinitions = listOf(
                "🏛️ Indian Polity" to "indian_polity",
                "💹 Economy" to "indian_economy",
                "🌐 Geography" to "geography_ap",
                "📜 Modern History" to "indian_history"
            )

            val subjectsList = remember(currentUser, allCandidates) {
                subjectDefinitions.map { (label, key) ->
                    val userPts = currentUser?.subjectXp?.get(key) ?: 0
                    val sortedBySubj = allCandidates
                        .filter { (it.subjectXp[key] ?: 0) > 0 }
                        .sortedByDescending { it.subjectXp[key] ?: 0 }
                    val userIdx = sortedBySubj.indexOfFirst { it.isCurrentUser }
                    val rankStr = if (userIdx >= 0) "#${userIdx + 1}" else if (userPts > 0) "#1" else "#--"
                    Triple(label, rankStr, "$userPts pts")
                }
            }

            val rowColors = listOf(
                Color(0xFFF3FAF4) to Color(0xFFC5E5CB),
                Color(0xFFFFF6E4) to Color(0xFFEAD29E),
                Color(0xFFFBEFF4) to Color(0xFFF1C6D8),
                Color(0xFFF2EEFC) to Color(0xFFD2C3F4)
            )

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                subjectsList.forEachIndexed { idx, (subject, rankStr, ptsStr) ->
                    val (bg, border) = rowColors[idx % rowColors.size]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg, RoundedCornerShape(11.dp))
                            .border(1.dp, border, RoundedCornerShape(11.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(subject, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = LbInkPrimary)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFDE4B4)) {
                                Text(
                                    text = rankStr,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF9A3412),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("🏆 $ptsStr", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14532D))
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// COMPOSABLE 7: Quadrant 4 - Weekly Progress Chart (Soft Coral Rose)
// ----------------------------------------------------------------------------
@Composable
private fun WeeklyProgressQuadrantCard(currentAppId: String) {
    val testResults = SampleData.testResultsState.filter { it.appId == currentAppId }
    val weekData = remember(testResults) {
        val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val totalsByDay = mutableMapOf<String, Int>().apply {
            dayLabels.forEach { put(it, 0) }
        }
        val cal = java.util.Calendar.getInstance()
        val sdf = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
        testResults.take(14).forEachIndexed { index, res ->
            val parsedDate = try { sdf.parse(res.date) } catch (_: Exception) { null }
            val dayLabel = if (parsedDate != null) {
                cal.time = parsedDate
                when (cal.get(java.util.Calendar.DAY_OF_WEEK)) {
                    java.util.Calendar.MONDAY -> "Mon"
                    java.util.Calendar.TUESDAY -> "Tue"
                    java.util.Calendar.WEDNESDAY -> "Wed"
                    java.util.Calendar.THURSDAY -> "Thu"
                    java.util.Calendar.FRIDAY -> "Fri"
                    java.util.Calendar.SATURDAY -> "Sat"
                    else -> "Sun"
                }
            } else {
                dayLabels[index % dayLabels.size]
            }
            totalsByDay[dayLabel] = (totalsByDay[dayLabel] ?: 0) + (res.score * 10)
        }
        dayLabels.map { it to (totalsByDay[it] ?: 0) }
    }
    val maxVal = (weekData.maxOfOrNull { it.second }?.toFloat() ?: 0f).coerceAtLeast(100f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LbWeeklyQuadBg),
        border = BorderStroke(1.2.dp, LbWeeklyQuadBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BarChart, contentDescription = null, tint = Color(0xFFBE123C), modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(7.dp))
                    Text("Weekly Progress", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF881337))
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFACDD4)
                ) {
                    Text(
                        text = "7-Day Trend",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF9F1239),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFFF1F2), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFFF6C2CA), RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .height(110.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                weekData.forEach { (day, valNum) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("$valNum", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9F1239))
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height((68 * (valNum / maxVal)).coerceAtLeast(6f).dp)
                                .background(
                                    color = Color(0xFFE11D48),
                                    shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                                )
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(day, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6B3F4C))
                    }
                }
            }
        }
    }
}
