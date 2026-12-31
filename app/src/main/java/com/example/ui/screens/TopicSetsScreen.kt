package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.PracticeAppearanceSettings
import com.example.model.PracticeSectionType
import com.example.model.PracticeSetModel
import com.example.model.CardTypeAppearanceConfig
import com.example.model.Question
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.repository.AppConfigRepository
import com.example.ui.components.CompactDashboardStat
import com.example.ui.components.CompactEntityDashboardCard
import com.example.ui.components.HeaderLevel
import com.example.ui.components.PracticeAppearancePanel
import com.example.ui.components.PremiumSectionHeader
import com.example.ui.components.ScreenFreeBadge
import com.example.ui.components.StatBadge
import com.example.ui.components.applyCardBackgroundShadow
import com.example.ui.components.cascadeDropItem
import com.example.ui.components.premiumPress
import com.example.ui.components.premiumTargetAnimation
import com.example.ui.theme.AppLuminousBackground
import com.example.ui.theme.LocalAppConfig
import com.example.ui.theme.EntityColorScheme
import com.example.ui.theme.PremiumCardColorSystem
import com.example.util.FontSettingsManager
import com.example.util.PracticeAppearanceManager
import com.example.util.PracticeSessionManager
import com.example.ui.components.PremiumProgressBar
data class TopicSubtopicItem(
    val id: String,
    val code: String,
    val title: String,
    val questions: List<Question>,
    val practiceSet: PracticeSetModel
)

@Composable
private fun rememberPracticeSessionStatus(sessionId: String, hasDbCompleted: Boolean): String {
    val context = LocalContext.current
    val appId = LocalAppConfig.current.appId
    val session by produceState<com.example.util.PracticeSession?>(
        initialValue = null,
        key1 = appId,
        key2 = sessionId
    ) {
        value = PracticeSessionManager.getSessionAsync(context, sessionId, appId)
    }

    return when {
        hasDbCompleted || session?.isCompleted == true -> "Completed"
        session?.let {
            it.userAnswers.isNotEmpty() || it.elapsedTime > 0L || it.currentQuestionIndex > 0
        } == true -> "Attempting"
        else -> "Not Attempted"
    }
}

// =========================================================================
// 1. PALETTES FOR EXACT RECREATION OF REFERENCE DESIGN
// =========================================================================

data class SetCardTheme(
    val accentColor: Color,
    val cardBgStart: Color,
    val cardBgEnd: Color,
    val cardBorder: Color,
    val buttonBg: Color,
    val chevronTint: Color
)

data class SubtopicCardTheme(
    val accentColor: Color,
    val pillBg: Color,
    val pillBorder: Color,
    val cardBgStart: Color,
    val cardBgEnd: Color,
    val cardBorder: Color
)

private fun contrastTextColor(background: Color): Color {
    val luminance = background.red * 0.299f + background.green * 0.587f + background.blue * 0.114f
    return if (luminance > 0.62f) Color(0xFF0F172A) else Color.White
}

// =========================================================================
// 2. HELPER: CHUNK QUESTIONS INTO EXACT 10-QUESTION SETS
// =========================================================================

fun generateSetsForQuestionsList(
    questions: List<Question>,
    baseId: String = "set"
): List<PracticeSetModel> {
    return com.example.util.ContentStatisticsEngine.generatePracticeSetsForQuestions(
        ownerId = baseId,
        questions = questions
    )
}

private fun resolveHierarchyContext(
    subjectId: String,
    unitId: String,
    topicId: String,
    fallbackSubject: Subject? = null,
    fallbackUnit: UnitModel? = null,
    fallbackTopic: TopicModel? = null
): Triple<Subject, UnitModel?, TopicModel> {
    val resolvedSubject = SampleData.subjectsState.find { it.id == subjectId }
        ?: fallbackSubject
        ?: SampleData.subjectsState.firstOrNull()
        ?: Subject(id = subjectId, name = "Syllabus Subject")

    val resolvedUnit = resolvedSubject.units.find { it.id == unitId }
        ?: fallbackUnit
        ?: resolvedSubject.units.firstOrNull()

    val resolvedTopic = resolvedUnit?.topics?.find { it.id == topicId }
        ?: fallbackTopic
        ?: resolvedUnit?.topics?.firstOrNull()
        ?: TopicModel(
            id = topicId.ifBlank { "default-topic" },
            name = resolvedUnit?.name ?: resolvedSubject.name,
            estimatedMcqs = "100"
        )

    return Triple(resolvedSubject, resolvedUnit, resolvedTopic)
}

private fun resolveTopicQuestions(
    subject: Subject,
    unit: UnitModel?,
    activeTopicVal: TopicModel
): List<Question> {
    val normalizedSubjectAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(subject.appId)
    val fastDirect = SampleData.getQuestionsForTopicFast(
        topicId = activeTopicVal.id,
        subjectId = subject.id,
        appId = normalizedSubjectAppId
    )
    if (fastDirect.isNotEmpty()) return fastDirect

    fun matchesApp(qAppId: String): Boolean {
        if (qAppId.equals("ALL", ignoreCase = true)) return true
        return qAppId.equals(subject.appId, ignoreCase = true) ||
            com.example.util.TenantAuthManager.normalizeInternalAppId(qAppId)
                .equals(normalizedSubjectAppId, ignoreCase = true)
    }

    val explicitSubs = activeTopicVal.subtopics.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
    if (explicitSubs.isNotEmpty()) {
        val bySubtopic = SampleData.questionsState.filter {
            it.isActive &&
                matchesApp(it.appId) &&
                it.subjectId.equals(subject.id, ignoreCase = true) &&
                (unit == null || it.unitId.equals(unit.id, ignoreCase = true)) &&
                it.topicId.isNotBlank() &&
                it.subtopic.trim().lowercase() in explicitSubs
        }
        if (bySubtopic.isNotEmpty()) return bySubtopic
    }

    val byDirectTopicId = SampleData.questionsState.filter {
        it.isActive &&
            matchesApp(it.appId) &&
            it.topicId.isNotBlank() &&
            (it.topicId.equals(activeTopicVal.id, ignoreCase = true) || it.topicId.equals(activeTopicVal.name, ignoreCase = true))
    }
    if (byDirectTopicId.isNotEmpty()) return byDirectTopicId

    return emptyList()
}

// =========================================================================
// 3. FULL-SCREEN SETS SCREEN FOR A TOPIC (Level 3 -> Level 4)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicSetsScreen(
    subjectId: String,
    unitId: String,
    topicId: String,
    fallbackSubject: Subject? = null,
    fallbackUnit: UnitModel? = null,
    fallbackTopic: TopicModel? = null,
    onBack: () -> Unit,
    onNavigateToHome: (() -> Unit)? = null,
    onSelectSet: (PracticeSetModel, List<PracticeSetModel>) -> Unit,
    onSelectSubtopic: (PracticeSetModel, String) -> Unit = { pSet, _ -> onSelectSet(pSet, emptyList()) },
    testResults: List<com.example.model.TestResult> = emptyList(),
    onNavigateToPdfViewer: (pdfUrl: String, pdfTitle: String, subjectId: String, unitId: String, topicId: String, fallbackTopic: TopicModel?) -> Unit = { _, _, _, _, _, _ -> },
    onNavigateToSubscription: () -> Unit = {},
    onNavigateToVoiceLesson: (subjectId: String, topicId: String) -> Unit = { _, _ -> },
    onNavigateToWebUrl: ((com.example.model.WebUrlContentModel, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val setsListState = rememberSaveable(subjectId, unitId, topicId, saver = androidx.compose.foundation.lazy.LazyListState.Saver) { androidx.compose.foundation.lazy.LazyListState() }
    val (subject, unit, activeTopicVal) = remember(
        subjectId,
        unitId,
        topicId,
        SampleData.subjectsState.size,
        SampleData.subjectUpdateRevision.intValue
    ) {
        resolveHierarchyContext(subjectId, unitId, topicId, fallbackSubject, fallbackUnit, fallbackTopic)
    }
    val userProfile by SampleData.userProfileState
    val isPremiumForApp = remember(
        subject.appId,
        userProfile.isProSubscribed,
        userProfile.isSubscriptionCancelled,
        userProfile.expiresAt,
        userProfile.firebaseUid,
        userProfile.targetAppId
    ) { SampleData.hasPremiumEntitlementForApp(subject.appId) }
    val isSubjectUnlocked = remember(subject.id, subject.appId, isPremiumForApp) {
        SampleData.canAccessSubjectContent(subject.id, subject.appId)
    }
    val activeQuestionSig = SampleData.activeQuestionSignature()
    val topicQuestions = remember(activeTopicVal.id, subject.id, unit?.id, activeQuestionSig) {
        resolveTopicQuestions(subject, unit, activeTopicVal)
    }
    val subtopicsList = remember(activeTopicVal.subtopics, topicQuestions) {
        val explicit = activeTopicVal.subtopics.map { it.trim() }.filter { it.isNotBlank() }
        val fromQuestions = topicQuestions.map { it.subtopic.trim() }.filter { it.isNotBlank() }.distinct()
        when {
            fromQuestions.isNotEmpty() -> {
                val matchedExplicit = explicit.filter { exp ->
                    fromQuestions.any { qSub -> qSub.equals(exp, ignoreCase = true) }
                }
                val additionalFromQuestions = fromQuestions.filter { qSub ->
                    matchedExplicit.none { exp -> exp.equals(qSub, ignoreCase = true) }
                }
                (matchedExplicit + additionalFromQuestions).distinct()
            }
            explicit.isNotEmpty() -> explicit.distinct()
            else -> emptyList()
        }
    }
    val practiceSetQuestions = remember(topicQuestions) {
        val nonSub = topicQuestions.filter { !it.contentLevel.equals("SUBTOPIC", ignoreCase = true) }
        if (nonSub.isNotEmpty()) nonSub else topicQuestions
    }
    val setsList = remember(practiceSetQuestions, subject.id, unit?.id, activeTopicVal.id) {
        generateSetsForQuestionsList(
            questions = practiceSetQuestions,
            baseId = "set-${subject.id}-${unit?.id ?: ""}-${activeTopicVal.id}-all"
        )
    }
    val chunkedSets = remember(setsList) { setsList.chunked(2) }
    val topicStudyPdfs = remember(subject.appId, subject.id, unit?.id, activeTopicVal.id, SampleData.pdfDocumentsState.size) {
        SampleData.getPdfsForTopic(subject.appId, subject.id, unit?.id ?: "", activeTopicVal.id)
    }

    val topicSubtopics = remember(subtopicsList, topicQuestions, activeTopicVal) {
        val questionsBySubtopic = topicQuestions.groupBy { it.subtopic.trim().lowercase() }
        subtopicsList.mapIndexed { index, subTitle ->
            // Strict Subtopic question assignment: O(1) lookup via pre-grouped map
            val assignedQuestions = questionsBySubtopic[subTitle.trim().lowercase()].orEmpty()
            val subId = "topic-sub-${activeTopicVal.id}-${index + 1}-${subTitle.hashCode()}"
            val code = "%02d".format(index + 1)
            TopicSubtopicItem(
                id = subId,
                code = code,
                title = subTitle,
                questions = assignedQuestions,
                practiceSet = PracticeSetModel(
                    id = subId,
                    title = subTitle,
                    subtitle = "${assignedQuestions.size} Questions",
                    setNumber = index + 1,
                    questionsCount = assignedQuestions.size,
                    startQuestionNumber = if (assignedQuestions.isNotEmpty()) 1 else 0,
                    endQuestionNumber = assignedQuestions.size,
                    questions = assignedQuestions,
                    badge = activeTopicVal.name
                )
            )
        }
    }

    val completedTestTitles = remember(testResults) {
        testResults.map { it.testName.lowercase() }.toSet()
    }

    val topicTheoryUrls = remember(subject.appId, subject.id, unit?.id, activeTopicVal.id, SampleData.webUrlContentsState.size, SampleData.subjectUpdateRevision.intValue) {
        SampleData.getUrlsForTopic(subject.appId, subject.id, unit?.id ?: "", activeTopicVal.id)
    }
    val selectedLangCode by com.example.util.MultilingualExamManager.selectedLanguageCode.collectAsState()
    val topicVisibility = remember(
        subject,
        unit,
        activeTopicVal,
        topicQuestions.size,
        topicTheoryUrls.size,
        topicStudyPdfs.size
    ) {
        com.example.util.ContentVisibilityResolver.resolveForTopic(
            subject = subject,
            unit = unit,
            topic = activeTopicVal,
            mcqCount = topicQuestions.size,
            theoryUrlCount = topicTheoryUrls.size,
            pdfCount = topicStudyPdfs.size
        )
    }

    val availableTabs = remember(activeTopicVal.id, topicVisibility, topicSubtopics.size) {
        topicVisibility.visibleTabs(hasSubtopics = topicSubtopics.isNotEmpty())
    }

    var selectedTab by remember(activeTopicVal.id, availableTabs) {
        mutableStateOf(availableTabs.firstOrNull().orEmpty())
    }

    val adminThemeConfig = SampleData.getDynamicThemeConfigForApp(subject.appId)
    val adminBorderConfig = SampleData.getCardBorderConfigForApp(subject.appId)
    val adminSetsColor = remember(adminThemeConfig.setsBgColorHex) {
        com.example.model.parseHexColor(adminThemeConfig.setsBgColorHex, SampleData.setsCardBgColorState.value)
    }
    val adminSubtopicsColor = remember(adminThemeConfig.subtopicsBgColorHex) {
        com.example.model.parseHexColor(adminThemeConfig.subtopicsBgColorHex, SampleData.subtopicsCardBgColorState.value)
    }
    val personalSetsDesign = com.example.util.UserPersonalSettingsManager.getCardDesign(context, "sets")
    val personalSubtopicsDesign = com.example.util.UserPersonalSettingsManager.getCardDesign(context, "subtopics")

    val dynamicSubtopicsMap = SampleData.dynamicSubtopicCounts
    val dynamicCount = dynamicSubtopicsMap["${subject.appId}:${activeTopicVal.id}"]
    val subtopicsCount = if (topicSubtopics.isNotEmpty()) {
        topicSubtopics.size
    } else {
        dynamicCount ?: activeTopicVal.subtopics.size
    }

    LaunchedEffect(activeTopicVal.id, subject.appId) {
        // Dynamic subtopic count synchronized via SampleData / Firestore
    }

    val topicHeaderGradient = remember(activeTopicVal.id, activeTopicVal.name, subject.name) {
        val topicIdx = unit?.topics?.indexOfFirst { it.id == activeTopicVal.id }?.takeIf { it >= 0 } ?: 0
        PremiumCardColorSystem.getGradientForTopic(topicIdx, activeTopicVal.name, subject.name)
    }

    BackHandler {
        onBack()
    }

    val configRepository = remember { AppConfigRepository.getInstance() }
    val currentAppConfig by configRepository.currentAppConfig.collectAsState()
    var showPracticeAppearanceSheet by remember { mutableStateOf(false) }

    AppLuminousBackground(screenName = "Topic Sets Screen") {
        Scaffold(
            topBar = {
                PremiumSectionHeader(
                    title = activeTopicVal.name,
                    level = HeaderLevel.TOPIC,
                    onBack = onBack,
                    onNavigateToHome = onNavigateToHome,
                    useOriginalMinimalHeader = true,
                    rightAction = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            IconButton(
                                onClick = { onNavigateToVoiceLesson(subject.id, activeTopicVal.id) },
                                modifier = Modifier.testTag("topic_listen_voice_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Headphones,
                                    contentDescription = "Listen to topic in Voice Learning Studio",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = { showPracticeAppearanceSheet = true },
                                modifier = Modifier.testTag("topic_appearance_btn")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Palette,
                                            contentDescription = "Practice Appearance Settings",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            LazyColumn(
                state = setsListState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                // 1. COMPACT TOPIC DASHBOARD HEADER (IMAGE-FREE)
                item(key = "topic_header_${activeTopicVal.id}", contentType = "topic_hero_header") {
                    val topicAppearance = com.example.util.UserPersonalSettingsManager.resolveCardAppearance(
                        context = context,
                        category = "topic",
                        adminDefault = SampleData.getCardBorderConfigForApp(
                            subject.appId.ifBlank { SampleData.currentActiveAppId.value }
                        ).topicAppearance
                    )
                    val effectiveUnitForStats = unit ?: UnitModel(
                        id = unitId,
                        unitNumber = 1,
                        name = subject.name,
                        topics = listOf(activeTopicVal)
                    )
                    val topicHeaderStats = remember(
                        subject,
                        effectiveUnitForStats,
                        activeTopicVal,
                        topicQuestions.size,
                        topicStudyPdfs.size,
                        topicTheoryUrls.size,
                        SampleData.subjectUpdateRevision.intValue
                    ) {
                        com.example.util.ContentStatisticsEngine.buildTopicDashboardStats(
                            subject = subject,
                            unit = effectiveUnitForStats,
                            topic = activeTopicVal,
                            appId = subject.appId
                        )
                    }
                    CompactEntityDashboardCard(
                        title = activeTopicVal.name,
                        subtitle = activeTopicVal.subtitle,
                        palette = EntityColorScheme.Topics,
                        borderColor = EntityColorScheme.resolveEntityBorderColor(
                            category = "TOPIC",
                            configuredHex = topicAppearance.borderColorHex
                        ),
                        cornerRadiusDp = topicAppearance.cardCornerRadiusDp,
                        borderThicknessDp = topicAppearance.borderThicknessDp,
                        stats = topicHeaderStats,
                        dashboardTestTag = "topic_dashboard_header",
                        modifier = Modifier.premiumTargetAnimation(
                            target = com.example.model.AnimatableTarget.TOPIC_CARDS,
                            index = 0,
                            screenKey = "Topic Sets"
                        )
                    )
                }

                // Multi-Format Tabs Bar (only enabled + published + available formats)
                if (availableTabs.size > 1 || (availableTabs.size == 1 && availableTabs.first() != "SETS")) {
                    item(key = "topic_multiformat_tabs_bar") {
                        TopicMultiFormatTabsBar(
                            availableTabs = availableTabs,
                            selectedTab = selectedTab,
                            setsCount = setsList.size,
                            subtopicsCount = topicSubtopics.size,
                            pdfCount = topicStudyPdfs.size,
                            onTabSelected = { selectedTab = it }
                        )
                    }
                }

                // Unavailable State when all 3 formats are hidden, draft, or empty (no bogus empty tabs!)
                if (availableTabs.isEmpty()) {
                    item(key = "topic_all_formats_unavailable") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topic_unavailable_state_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HourglassEmpty,
                                    contentDescription = "Content unavailable",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "No Published Content Available",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color(0xFF334155)
                                )
                                Text(
                                    text = topicVisibility.unavailableMessage(),
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }
                }

                item(key = "topic_ad_banner") {
                    com.example.ui.components.GoogleAdBanner(
                        placement = com.example.util.AdPlacement.TOPICS_BANNER
                    )
                }

                // -------------------------------------------------------------
                // THEORY LEARNING CONTENT TAB (Manual Notes + Bilingual + URLs)
                // -------------------------------------------------------------
                if (selectedTab == "THEORY" && topicVisibility.theory.isVisibleToStudents) {
                    item(key = "theory_content_section") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topic_theory_content_section")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MenuBook,
                                        contentDescription = "Theory Learning",
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = activeTopicVal.theoryTitle.ifBlank { activeTopicVal.name },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                }

                                topicTheoryUrls.forEach { urlDoc ->
                                    OutlinedButton(
                                        onClick = {
                                            if (!SampleData.canAccessSubjectContent(subject.id, subject.appId)) {
                                                Toast.makeText(context, "Active Premium subscription required to open this article.", Toast.LENGTH_SHORT).show()
                                                onNavigateToSubscription()
                                            } else if (onNavigateToWebUrl != null) {
                                                onNavigateToWebUrl(urlDoc, "TOPIC ARTICLE")
                                            } else {
                                                com.example.util.ContentStatisticsEngine.openExternalUrlSafely(
                                                    context,
                                                    urlDoc.normalizedUrl.ifBlank { urlDoc.url }
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Public, contentDescription = "Open article", modifier = Modifier.size(16.dp), tint = Color(0xFF2563EB))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = urlDoc.title.ifBlank { "Read Imported Theory Article" },
                                            color = Color(0xFF2563EB),
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!isSubjectUnlocked) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            com.example.ui.components.PremiumCornerLockIcon(
                                                contentDescription = "Premium article locked",
                                                sizeDp = 24,
                                                iconSizeDp = 13
                                            )
                                        }
                                    }
                                }

                                if (activeTopicVal.theoryUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            if (!SampleData.canAccessSubjectContent(subject.id, subject.appId)) {
                                                Toast.makeText(context, "Active Premium subscription required to open this link.", Toast.LENGTH_SHORT).show()
                                                onNavigateToSubscription()
                                            } else {
                                                val theoryDoc = SampleData.resolveOrCreateTheoryUrlDoc(
                                                    appId = subject.appId,
                                                    subjectId = subject.id,
                                                    unitId = unit?.id.orEmpty(),
                                                    topicId = activeTopicVal.id,
                                                    title = activeTopicVal.theoryTitle.ifBlank { "${activeTopicVal.name} Theory" },
                                                    theoryUrl = activeTopicVal.theoryUrl,
                                                    theoryContent = activeTopicVal.theoryContent
                                                )
                                                if (onNavigateToWebUrl != null) {
                                                    onNavigateToWebUrl(theoryDoc, "TOPIC ARTICLE")
                                                } else {
                                                    val opened = com.example.util.ContentStatisticsEngine.openExternalUrlSafely(
                                                        context,
                                                        activeTopicVal.theoryUrl
                                                    )
                                                    if (!opened) {
                                                        Toast.makeText(context, "Unable to open theory URL", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("topic_theory_url_open_in_app_btn")
                                    ) {
                                        Icon(Icons.Default.MenuBook, contentDescription = "Read theory article", modifier = Modifier.size(16.dp), tint = Color(0xFF2563EB))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = activeTopicVal.theoryTitle.ifBlank { "Read Theory Article (In-App)" },
                                            color = Color(0xFF2563EB),
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!isSubjectUnlocked) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            com.example.ui.components.PremiumCornerLockIcon(
                                                contentDescription = "Premium URL locked",
                                                sizeDp = 24,
                                                iconSizeDp = 13
                                            )
                                        }
                                    }
                                }

                                val localizedTheory = com.example.util.ContentVisibilityResolver.resolveLocalizedTheoryText(
                                    languageCode = selectedLangCode,
                                    englishContent = activeTopicVal.theoryContent,
                                    localizedContents = activeTopicVal.theoryLocalizedContents,
                                    notesFallback = activeTopicVal.notesContent
                                )
                                if (localizedTheory.isNotBlank()) {
                                    com.example.ui.components.MathAndHighlightText(
                                        text = localizedTheory,
                                        highlights = emptyList(),
                                        fontSize = 14.sp,
                                        color = Color(0xFF334155)
                                    )
                                }
                            }
                        }
                    }
                }

                // -------------------------------------------------------------
                // PDF STUDY MATERIALS TAB
                // -------------------------------------------------------------
                if (selectedTab == "PDF") {
                    item(key = "pdf_materials_section_header") {
                        Text(
                            text = "PDF Study Materials (${topicStudyPdfs.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF0F172A)
                        )
                    }
                    if (topicStudyPdfs.isEmpty()) {
                        item(key = "empty_pdf_state") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(40.dp))
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("No PDF Materials Available", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF334155))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("PDF study documents for this topic are currently being prepared.", fontSize = 12.sp, color = Color(0xFF64748B))
                                }
                            }
                        }
                    } else {
                        item(key = "pdf_materials_list") {
                            val pdfCardAppearance = SampleData.getPdfCardAppearanceConfigForApp(subject.appId)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(com.example.ui.components.SubjectCardDesignTokens.GridItemSpacing)
                            ) {
                                topicStudyPdfs.forEach { pdfDoc ->
                                    com.example.ui.components.SubjectStyledPdfCard(
                                        pdfDoc = pdfDoc,
                                        appearance = pdfCardAppearance,
                                        levelBadgeLabel = "TOPIC PDF",
                                        isLocked = !isSubjectUnlocked,
                                        onClick = {
                                            if (!SampleData.canAccessSubjectContent(subject.id, subject.appId)) {
                                                Toast.makeText(context, "Active Premium subscription required to open protected PDF documents.", Toast.LENGTH_SHORT).show()
                                                onNavigateToSubscription()
                                            } else {
                                                onNavigateToPdfViewer(
                                                    pdfDoc.pdfUrl,
                                                    pdfDoc.title,
                                                    subject.id,
                                                    unit?.id ?: "",
                                                    activeTopicVal.id,
                                                    activeTopicVal
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // -------------------------------------------------------------
                // MCQ PRACTICE SETS TAB
                // -------------------------------------------------------------
                if (selectedTab == "SETS") {


                    // 2-COLUMN GRID DISPLAY FOR SETS
                    if (setsList.isEmpty()) {
                        item(key = "empty_sets_state") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.HourglassEmpty,
                                        contentDescription = null,
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "No Sets Available",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color(0xFF334155)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Practice questions are being prepared for this topic.",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = chunkedSets,
                            key = { _, rowSets -> rowSets.joinToString { it.id } },
                            contentType = { _, _ -> "set_grid_row" }
                        ) { rowIndex, rowSets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowSets.forEachIndexed { colIndex, pSet ->
                                    val globalIndex = rowIndex * 2 + colIndex
                                    val bgCol = personalSetsDesign?.let {
                                        com.example.ui.components.parseAppearanceColor(it.cardBackgroundColorHex, adminSetsColor)
                                    } ?: adminSetsColor
                                    val serialNumber = "%02d".format(pSet.setNumber)
                                    val setSubtitle = "${pSet.questionsCount} Questions • Q${pSet.startQuestionNumber}–Q${pSet.endQuestionNumber}"
                                    val hasDbCompleted = completedTestTitles.any { it.contains(pSet.title, ignoreCase = true) }
                                    val status = rememberPracticeSessionStatus(pSet.id, hasDbCompleted)

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("set_card_${pSet.id}")
                                            .cascadeDropItem(
                                                visible = true,
                                                index = globalIndex,
                                                target = com.example.model.AnimatableTarget.SETS_CARDS,
                                                screenKey = "Topic Sets"
                                            )
                                    ) {
                                        val isSetDownloaded = com.example.util.OfflineSyncManager.isSetDownloaded(subjectId, unitId, topicId, "Set $serialNumber")
                                        CompactGridSetCard(
                                            serialNumber = serialNumber,
                                            title = "Set $serialNumber",
                                            subtitle = setSubtitle,
                                            status = status,
                                            backgroundColor = bgCol,
                                            borderColor = personalSetsDesign?.let {
                                                com.example.ui.components.parseAppearanceColor(it.borderColorHex, com.example.model.parseHexColor(adminThemeConfig.setsBorderColorHex, Color(0xFFFFCC80)))
                                            } ?: com.example.model.parseHexColor(adminThemeConfig.setsBorderColorHex, Color(0xFFFFCC80)),
                                            textColor = personalSetsDesign?.let {
                                                com.example.ui.components.parseAppearanceColor(it.fontColorHex, com.example.model.parseHexColor(adminThemeConfig.setsTextColorHex, Color.White))
                                            } ?: com.example.model.parseHexColor(adminThemeConfig.setsTextColorHex, Color.White),
                                            badgeColor = com.example.model.parseHexColor(adminThemeConfig.setsBadgeBgColorHex, Color(0xFF9333EA)),
                                            borderWidthDp = personalSetsDesign?.borderThicknessDp?.toInt() ?: adminBorderConfig.otherBorderWidthDp,
                                            cornerRadiusDp = personalSetsDesign?.cardCornerRadiusDp ?: adminBorderConfig.cornerRadiusDp,
                                            appearance = personalSetsDesign,
                                            isDownloaded = isSetDownloaded,
                                            isLocked = !isSubjectUnlocked,
                                            onDownloadClick = {
                                                if (!SampleData.canAccessSubjectContent(subject.id, subject.appId)) {
                                                    Toast.makeText(context, "Active Subscription required to download MCQs for offline practice.", Toast.LENGTH_LONG).show()
                                                    onNavigateToSubscription()
                                                } else {
                                                    com.example.util.OfflineSyncManager.downloadPracticeSet(
                                                        context = context,
                                                        subjectId = subjectId,
                                                        unitId = unitId,
                                                        topicId = topicId,
                                                        setName = "Set $serialNumber",
                                                        onComplete = {
                                                            Toast.makeText(context, "Set $serialNumber downloaded offline!", Toast.LENGTH_SHORT).show()
                                                        }
                                                    )
                                                }
                                            },
                                            onClick = {
                                                if (!SampleData.canAccessSubjectContent(subject.id, subject.appId)) {
                                                    Toast.makeText(context, "Active Premium subscription required to access this practice set.", Toast.LENGTH_SHORT).show()
                                                    onNavigateToSubscription()
                                                } else {
                                                    onSelectSet(pSet, setsList)
                                                }
                                            }
                                        )
                                    }
                                }
                                if (rowSets.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (selectedTab == "SUBTOPICS") {
                    // 2-COLUMN GRID DISPLAY FOR SUBTOPICS
                    if (topicSubtopics.isEmpty()) {
                        item(key = "empty_subtopics_state") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.HourglassEmpty,
                                        contentDescription = null,
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "No Subtopics Available",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color(0xFF334155)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Subtopic content for this topic is currently being updated.",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = topicSubtopics,
                            key = { _, subItem -> subItem.id },
                            contentType = { _, _ -> "subtopic_card_item" }
                        ) { globalIndex, subItem ->
                            val bgCol = personalSubtopicsDesign?.let {
                                com.example.ui.components.parseAppearanceColor(it.cardBackgroundColorHex, adminSubtopicsColor)
                            } ?: adminSubtopicsColor
                            val hasDbCompletedSub = testResults.any {
                                it.testName.contains(subItem.title, ignoreCase = true)
                            }
                            val status = rememberPracticeSessionStatus(subItem.id, hasDbCompletedSub)

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("subtopic_card_${subItem.id}")
                                    .cascadeDropItem(
                                        visible = true,
                                        index = globalIndex,
                                        target = com.example.model.AnimatableTarget.SUBTOPIC_CARDS,
                                        screenKey = "Topic Sets"
                                    )
                            ) {
                                val isSubtopicDownloaded = com.example.util.OfflineSyncManager.isTopicDownloaded(subjectId, unitId, subItem.id)
                                CompactGridSubtopicCard(
                                    code = subItem.code,
                                    title = subItem.title,
                                    questionsCount = subItem.questions.size,
                                    status = status,
                                    backgroundColor = bgCol,
                                    borderColor = personalSubtopicsDesign?.let {
                                        com.example.ui.components.parseAppearanceColor(it.borderColorHex, com.example.model.parseHexColor(adminThemeConfig.subtopicsBorderColorHex, Color(0xFFD4AF37)))
                                    } ?: com.example.model.parseHexColor(adminThemeConfig.subtopicsBorderColorHex, Color(0xFFD4AF37)),
                                    titleTextColor = personalSubtopicsDesign?.let {
                                        com.example.ui.components.parseAppearanceColor(it.fontColorHex, com.example.model.parseHexColor(adminThemeConfig.subtopicsTitleColorHex, Color(0xFF0F172A)))
                                    } ?: com.example.model.parseHexColor(adminThemeConfig.subtopicsTitleColorHex, Color(0xFF0F172A)),
                                    subtitleTextColor = personalSubtopicsDesign?.let {
                                        com.example.ui.components.parseAppearanceColor(it.fontColorHex, com.example.model.parseHexColor(adminThemeConfig.subtopicsSubtitleColorHex, Color(0xFF0F172A)))
                                    } ?: com.example.model.parseHexColor(adminThemeConfig.subtopicsSubtitleColorHex, Color(0xFF0F172A)),
                                    badgeColor = com.example.model.parseHexColor(adminThemeConfig.subtopicsStatusBadgeColorHex, Color(0xFFF59E0B)),
                                    buttonColor = com.example.model.parseHexColor(adminThemeConfig.subtopicsButtonColorHex, Color.White),
                                    progressTrackColor = com.example.model.parseHexColor(adminThemeConfig.subtopicsProgressBarTrackColorHex, Color(0xFFFFFDF5)),
                                    progressFillColor = com.example.model.parseHexColor(adminThemeConfig.subtopicsProgressBarFillColorHex, Color(0xFF2E7D32)),
                                    borderWidthDp = personalSubtopicsDesign?.borderThicknessDp?.toInt() ?: adminBorderConfig.otherBorderWidthDp,
                                    cornerRadiusDp = personalSubtopicsDesign?.cardCornerRadiusDp ?: adminBorderConfig.cornerRadiusDp,
                                    appearance = personalSubtopicsDesign,
                                    isDownloaded = isSubtopicDownloaded,
                                    isLocked = !isSubjectUnlocked,
                                    onDownloadClick = {
                                        if (!SampleData.canAccessSubjectContent(subject.id, subject.appId)) {
                                            Toast.makeText(context, "Active Subscription required to download MCQs for offline practice.", Toast.LENGTH_LONG).show()
                                            onNavigateToSubscription()
                                        } else {
                                            val (resSubject, resUnit, resTopic) = resolveHierarchyContext(
                                                subjectId = subjectId,
                                                unitId = unitId,
                                                topicId = topicId,
                                                fallbackSubject = subject,
                                                fallbackUnit = unit,
                                                fallbackTopic = activeTopicVal
                                            )
                                            com.example.util.OfflineSyncManager.downloadTopic(
                                                context = context,
                                                subject = resSubject,
                                                unit = resUnit ?: com.example.model.UnitModel(id = unitId, name = "Unit"),
                                                topic = resTopic,
                                                onComplete = {
                                                    Toast.makeText(context, "${subItem.title} downloaded offline!", Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        }
                                    },
                                    onClick = {
                                        if (!SampleData.canAccessSubjectContent(subject.id, subject.appId)) {
                                            Toast.makeText(context, "Active Premium subscription required to access this subtopic.", Toast.LENGTH_SHORT).show()
                                            onNavigateToSubscription()
                                        } else {
                                            onSelectSubtopic(subItem.practiceSet, subItem.title)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showPracticeAppearanceSheet) {
            ModalBottomSheet(
                onDismissRequest = { showPracticeAppearanceSheet = false },
                containerColor = Color.White
            ) {
                PracticeAppearancePanel(
                    currentSettings = PracticeAppearanceManager.getSettingsForSection(context, PracticeSectionType.SETS_SUBTOPICS),
                    targetSection = PracticeSectionType.SETS_SUBTOPICS,
                    onSave = { newPa ->
                        PracticeAppearanceManager.saveSettingsForSection(context, PracticeSectionType.SETS_SUBTOPICS, newPa)
                        showPracticeAppearanceSheet = false
                        Toast.makeText(context, "Sets & Subtopics appearance applied!", Toast.LENGTH_SHORT).show()
                    },
                    onReset = {
                        PracticeAppearanceManager.resetSectionToDefault(context, PracticeSectionType.SETS_SUBTOPICS)
                        showPracticeAppearanceSheet = false
                        Toast.makeText(context, "Sets & Subtopics appearance reset to default", Toast.LENGTH_SHORT).show()
                    },
                    onBack = { showPracticeAppearanceSheet = false }
                )
            }
        }
    }
}

/**
 * Backward-compatible overload accepting [Subject], [UnitModel], [TopicModel] directly.
 */
@Composable
fun TopicSetsScreen(
    subject: Subject,
    unit: UnitModel?,
    topic: TopicModel?,
    onBack: () -> Unit,
    onNavigateToHome: (() -> Unit)? = null,
    onStartSet: (PracticeSetModel, List<PracticeSetModel>) -> Unit,
    onSelectSubtopic: (PracticeSetModel, String) -> Unit = { pSet, _ -> onStartSet(pSet, emptyList()) },
    testResults: List<com.example.model.TestResult> = emptyList(),
    onNavigateToSubscription: () -> Unit = {}
) {
    TopicSetsScreen(
        subjectId = subject.id,
        unitId = unit?.id ?: "",
        topicId = topic?.id ?: "",
        fallbackSubject = subject,
        fallbackUnit = unit,
        fallbackTopic = topic,
        onBack = onBack,
        onNavigateToHome = onNavigateToHome,
        onSelectSet = onStartSet,
        onSelectSubtopic = onSelectSubtopic,
        testResults = testResults,
        onNavigateToSubscription = onNavigateToSubscription
    )
}

// =========================================================================
// 4. FULL-SCREEN SUBTOPICS SCREEN FOR A SELECTED SET (Level 4 -> Level 5)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetSubtopicsScreen(
    subjectId: String,
    unitId: String,
    topicId: String,
    setId: String,
    setNumber: Int = 1,
    setTitle: String = "",
    fallbackSubject: Subject? = null,
    fallbackUnit: UnitModel? = null,
    fallbackTopic: TopicModel? = null,
    onBack: () -> Unit,
    onNavigateToHome: (() -> Unit)? = null,
    onSelectSubtopic: (PracticeSetModel, String) -> Unit,
    testResults: List<com.example.model.TestResult> = emptyList(),
    onNavigateToSubscription: () -> Unit = {}
) {
    val context = LocalContext.current
    val subtopicsListState = rememberLazyListState()

    val (subject, unit, activeTopicVal) = remember(
        subjectId,
        unitId,
        topicId,
        SampleData.subjectsState.size,
        SampleData.subjectUpdateRevision.intValue
    ) {
        resolveHierarchyContext(subjectId, unitId, topicId, fallbackSubject, fallbackUnit, fallbackTopic)
    }

    val userProfile by SampleData.userProfileState
    val isPremiumForApp = remember(
        subject.appId,
        userProfile.isProSubscribed,
        userProfile.isSubscriptionCancelled,
        userProfile.expiresAt,
        userProfile.firebaseUid,
        userProfile.targetAppId
    ) { SampleData.hasPremiumEntitlementForApp(subject.appId) }
    val isSubjectUnlocked = remember(subject.id, subject.appId, isPremiumForApp) {
        SampleData.canAccessSubjectContent(subject.id, subject.appId)
    }
    val activeQuestionSig = SampleData.activeQuestionSignature()
    val topicQuestions = remember(activeTopicVal.id, subject.id, unit?.id, activeQuestionSig) {
        resolveTopicQuestions(subject, unit, activeTopicVal)
    }

    val setsList = remember(topicQuestions, subject.id, unit?.id, activeTopicVal.id) {
        generateSetsForQuestionsList(
            questions = topicQuestions,
            baseId = "set-${subject.id}-${unit?.id ?: ""}-${activeTopicVal.id}-all"
        )
    }

    val activeSet = remember(setsList, setId, setNumber, setTitle, topicQuestions) {
        setsList.find {
            it.id == setId ||
                it.setNumber == setNumber ||
                (setTitle.isNotBlank() && it.title.equals(setTitle, ignoreCase = true))
        } ?: setsList.firstOrNull() ?: PracticeSetModel(
            id = setId.ifBlank { "set-1" },
            title = setTitle.ifBlank { "Set %02d".format(setNumber.coerceAtLeast(1)) },
            subtitle = "${topicQuestions.size} Qs",
            setNumber = setNumber.coerceAtLeast(1),
            questionsCount = topicQuestions.size,
            startQuestionNumber = 1,
            endQuestionNumber = topicQuestions.size.coerceAtLeast(1),
            questions = topicQuestions
        )
    }

    data class ResolvedSubtopicItem(
        val id: String,
        val code: String,
        val title: String,
        val questions: List<Question>,
        val practiceSet: PracticeSetModel
    )

    val resolvedSubtopics = remember(activeSet, activeTopicVal, topicQuestions) {
        val setQuestions = activeSet.questions.ifEmpty { topicQuestions }
        val fromSetQuestions = setQuestions.map { it.subtopic }.filter { it.isNotBlank() }.distinct()
        val explicitTopicSubs = activeTopicVal.subtopics.filter { it.isNotBlank() }
        val combinedTitles = (fromSetQuestions + explicitTopicSubs).distinct().ifEmpty {
            if (setQuestions.isNotEmpty()) {
                listOf("${activeTopicVal.name} – Core Concepts")
            } else {
                emptyList()
            }
        }

        val setQuestionsBySub = setQuestions.groupBy { it.subtopic.trim().lowercase() }
        val topicQuestionsBySub = topicQuestions.groupBy { it.subtopic.trim().lowercase() }

        combinedTitles.mapIndexed { index, subTitle ->
            val subLower = subTitle.trim().lowercase()
            val matchedInSet = setQuestionsBySub[subLower].orEmpty()
            val matchedInTopic = topicQuestionsBySub[subLower].orEmpty()
            val assignedQuestions = when {
                matchedInSet.isNotEmpty() -> matchedInSet
                matchedInTopic.isNotEmpty() -> matchedInTopic
                setQuestions.isNotEmpty() -> {
                    if (combinedTitles.size <= 1) {
                        setQuestions
                    } else {
                        val chunkSize = (setQuestions.size / combinedTitles.size).coerceAtLeast(1)
                        val startIdx = (index * chunkSize).coerceAtMost(setQuestions.lastIndex)
                        val endIdx = if (index == combinedTitles.lastIndex) {
                            setQuestions.size
                        } else {
                            ((index + 1) * chunkSize).coerceAtMost(setQuestions.size)
                        }
                        setQuestions.subList(startIdx, endIdx.coerceAtLeast(startIdx + 1))
                    }
                }
                else -> emptyList()
            }

            val subId = "subtopic-${activeSet.id}-${index + 1}-${subTitle.hashCode()}"
            val code = "S%02d".format(index + 1)
            ResolvedSubtopicItem(
                id = subId,
                code = code,
                title = subTitle,
                questions = assignedQuestions,
                practiceSet = PracticeSetModel(
                    id = subId,
                    title = subTitle,
                    subtitle = "${assignedQuestions.size} Questions",
                    setNumber = index + 1,
                    questionsCount = assignedQuestions.size,
                    startQuestionNumber = 1,
                    endQuestionNumber = assignedQuestions.size.coerceAtLeast(1),
                    questions = assignedQuestions,
                    badge = activeSet.title
                )
            )
        }
    }

    val topicHeaderGradient = remember(activeTopicVal.id, activeTopicVal.name, subject.name) {
        val topicIdx = unit?.topics?.indexOfFirst { it.id == activeTopicVal.id }?.takeIf { it >= 0 } ?: 0
        PremiumCardColorSystem.getGradientForTopic(topicIdx, activeTopicVal.name, subject.name)
    }

    val completedTestTitles = remember(testResults) {
        testResults.map { it.testName.lowercase() }.toSet()
    }

    BackHandler {
        onBack()
    }

    val configRepository = remember { AppConfigRepository.getInstance() }
    val currentAppConfig by configRepository.currentAppConfig.collectAsState()
    var showPracticeAppearanceSheet by remember { mutableStateOf(false) }

    val adminThemeConfig = SampleData.getDynamicThemeConfigForApp(subject.appId)
    val adminBorderConfig = SampleData.getCardBorderConfigForApp(subject.appId)
    val adminSubtopicsColor = remember(adminThemeConfig.subtopicsBgColorHex) {
        com.example.model.parseHexColor(adminThemeConfig.subtopicsBgColorHex, SampleData.subtopicsCardBgColorState.value)
    }
    val personalSubtopicsDesign = com.example.util.UserPersonalSettingsManager.getCardDesign(context, "subtopics")

    AppLuminousBackground(screenName = "Set Subtopics Screen") {
        Scaffold(
            topBar = {
                PremiumSectionHeader(
                    title = "${activeSet.title} • Subtopics",
                    level = HeaderLevel.SET,
                    onBack = onBack,
                    onNavigateToHome = onNavigateToHome,
                    useOriginalMinimalHeader = true,
                    rightAction = {
                        IconButton(
                            onClick = { showPracticeAppearanceSheet = true },
                            modifier = Modifier.testTag("subtopic_appearance_btn")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Palette,
                                        contentDescription = "Practice Appearance Settings",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            LazyColumn(
                state = subtopicsListState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                // 1. COMPACT SET DASHBOARD HEADER (IMAGE-FREE)
                item(key = "set_header_${activeSet.id}") {
                    CompactEntityDashboardCard(
                        title = "${activeSet.title} • ${activeTopicVal.name}",
                        subtitle = activeSet.subtitle,
                        palette = EntityColorScheme.Tests,
                        borderColor = EntityColorScheme.Tests.border,
                        cornerRadiusDp = 16,
                        borderThicknessDp = 2f,
                        stats = listOf(
                            CompactDashboardStat(
                                label = "Subtopics",
                                value = "${resolvedSubtopics.size}",
                                color = EntityColorScheme.Topics.border,
                                icon = Icons.Default.Category
                            ),
                            CompactDashboardStat(
                                label = "MCQs",
                                value = "${activeSet.questionsCount}",
                                color = EntityColorScheme.Mcqs.border,
                                isMcq = true
                            )
                        ),
                        dashboardTestTag = "set_dashboard_header",
                        modifier = Modifier.premiumTargetAnimation(
                            target = com.example.model.AnimatableTarget.SETS_CARDS,
                            index = 0,
                            screenKey = "Set Subtopics Screen"
                        )
                    )
                }

                // 2. SECTION HEADER FOR SUBTOPICS (SELECT A SUBTOPIC)
                item(key = "set_subtopics_section_header") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1E1B4B),
                        border = BorderStroke(1.2.dp, Color(0xFFF59E0B)),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Category,
                                    contentDescription = null,
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "SELECT A SUBTOPIC",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.5.sp,
                                        letterSpacing = 0.8.sp
                                    ),
                                    color = Color.White
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFFF59E0B),
                                border = BorderStroke(1.dp, Color(0xFFFDE68A))
                            ) {
                                Text(
                                    text = "${resolvedSubtopics.size} SUBTOPICS",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 10.5.sp,
                                        letterSpacing = 0.5.sp
                                    ),
                                    color = contrastTextColor(Color(0xFFF59E0B)),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // 3. 2-COLUMN GRID OF SUBTOPICS
                if (resolvedSubtopics.isEmpty()) {
                    item(key = "empty_set_subtopics_state") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HourglassEmpty,
                                    contentDescription = null,
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "No Subtopics Available",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color(0xFF334155)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Subtopic content for this set is currently being updated.",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = resolvedSubtopics,
                        key = { _, subItem -> subItem.id },
                        contentType = { _, _ -> "set_subtopic_card_item" }
                    ) { globalIndex, subItem ->
                        val bgCol = personalSubtopicsDesign?.let {
                            com.example.ui.components.parseAppearanceColor(it.cardBackgroundColorHex, adminSubtopicsColor)
                        } ?: adminSubtopicsColor
                        val hasDbCompletedSub = completedTestTitles.any {
                            it.contains(subItem.title, ignoreCase = true)
                        }
                        val status = rememberPracticeSessionStatus(subItem.id, hasDbCompletedSub)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("set_subtopic_card_${subItem.id}")
                                .cascadeDropItem(
                                    visible = true,
                                    index = globalIndex,
                                    target = com.example.model.AnimatableTarget.SUBTOPIC_CARDS,
                                    screenKey = "Set Subtopics Screen"
                                )
                        ) {
                            CompactGridSubtopicCard(
                                code = subItem.code,
                                title = subItem.title,
                                questionsCount = subItem.questions.size,
                                status = status,
                                backgroundColor = bgCol,
                                borderColor = personalSubtopicsDesign?.let {
                                    com.example.ui.components.parseAppearanceColor(it.borderColorHex, com.example.model.parseHexColor(adminThemeConfig.subtopicsBorderColorHex, Color(0xFFD4AF37)))
                                } ?: com.example.model.parseHexColor(adminThemeConfig.subtopicsBorderColorHex, Color(0xFFD4AF37)),
                                titleTextColor = personalSubtopicsDesign?.let {
                                    com.example.ui.components.parseAppearanceColor(it.fontColorHex, com.example.model.parseHexColor(adminThemeConfig.subtopicsTitleColorHex, Color(0xFF0F172A)))
                                } ?: com.example.model.parseHexColor(adminThemeConfig.subtopicsTitleColorHex, Color(0xFF0F172A)),
                                subtitleTextColor = personalSubtopicsDesign?.let {
                                    com.example.ui.components.parseAppearanceColor(it.fontColorHex, com.example.model.parseHexColor(adminThemeConfig.subtopicsSubtitleColorHex, Color(0xFF0F172A)))
                                } ?: com.example.model.parseHexColor(adminThemeConfig.subtopicsSubtitleColorHex, Color(0xFF0F172A)),
                                badgeColor = com.example.model.parseHexColor(adminThemeConfig.subtopicsStatusBadgeColorHex, Color(0xFFF59E0B)),
                                buttonColor = com.example.model.parseHexColor(adminThemeConfig.subtopicsButtonColorHex, Color.White),
                                progressTrackColor = com.example.model.parseHexColor(adminThemeConfig.subtopicsProgressBarTrackColorHex, Color(0xFFFFFDF5)),
                                progressFillColor = com.example.model.parseHexColor(adminThemeConfig.subtopicsProgressBarFillColorHex, Color(0xFF2E7D32)),
                                borderWidthDp = personalSubtopicsDesign?.borderThicknessDp?.toInt() ?: adminBorderConfig.otherBorderWidthDp,
                                cornerRadiusDp = personalSubtopicsDesign?.cardCornerRadiusDp ?: adminBorderConfig.cornerRadiusDp,
                                appearance = personalSubtopicsDesign,
                                isLocked = !isPremiumForApp,
                                onClick = {
                                    if (!SampleData.hasPremiumEntitlementForApp(subject.appId)) {
                                        Toast.makeText(context, "Active Premium subscription required to access this subtopic.", Toast.LENGTH_SHORT).show()
                                        onNavigateToSubscription()
                                    } else {
                                        onSelectSubtopic(subItem.practiceSet, subItem.title)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showPracticeAppearanceSheet) {
            ModalBottomSheet(
                onDismissRequest = { showPracticeAppearanceSheet = false },
                containerColor = Color.White
            ) {
                PracticeAppearancePanel(
                    currentSettings = PracticeAppearanceManager.getSettingsForSection(context, PracticeSectionType.SETS_SUBTOPICS),
                    targetSection = PracticeSectionType.SETS_SUBTOPICS,
                    onSave = { newPa ->
                        PracticeAppearanceManager.saveSettingsForSection(context, PracticeSectionType.SETS_SUBTOPICS, newPa)
                        showPracticeAppearanceSheet = false
                        Toast.makeText(context, "Subtopics appearance applied!", Toast.LENGTH_SHORT).show()
                    },
                    onReset = {
                        PracticeAppearanceManager.resetSectionToDefault(context, PracticeSectionType.SETS_SUBTOPICS)
                        showPracticeAppearanceSheet = false
                        Toast.makeText(context, "Subtopics appearance reset to default", Toast.LENGTH_SHORT).show()
                    },
                    onBack = { showPracticeAppearanceSheet = false }
                )
            }
        }
    }
}

@Composable
fun TopicSideBySideTabsBar(
    selectedTab: String,
    setsCount: Int,
    subtopicsCount: Int,
    onTabSelected: (String) -> Unit
) {
    val isSetsActive = selectedTab == "SETS"
    val isSubtopicsActive = selectedTab == "SUBTOPICS"

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF1F5F9),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Tab 1: SETS
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSetsActive) Color(0xFF0052CC) else Color.Transparent,
                shadowElevation = if (isSetsActive) 2.dp else 0.dp,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onTabSelected("SETS") }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = null,
                        tint = if (isSetsActive) Color.White else Color(0xFF1E293B),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SETS",
                        color = if (isSetsActive) Color.White else Color(0xFF1E293B),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = if (isSetsActive) Color.White.copy(alpha = 0.25f) else Color(0xFFE2E8F0),
                        modifier = Modifier.size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$setsCount",
                                color = if (isSetsActive) Color.White else Color(0xFF1E293B),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            }

            // Tab 2: SUBTOPICS
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSubtopicsActive) Color(0xFF059669) else Color.Transparent,
                shadowElevation = if (isSubtopicsActive) 2.dp else 0.dp,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onTabSelected("SUBTOPICS") }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Category,
                        contentDescription = null,
                        tint = if (isSubtopicsActive) Color.White else Color(0xFF1E293B),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SUBTOPICS",
                        color = if (isSubtopicsActive) Color.White else Color(0xFF1E293B),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = if (isSubtopicsActive) Color.White.copy(alpha = 0.25f) else Color(0xFFE2E8F0),
                        modifier = Modifier.size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$subtopicsCount",
                                color = if (isSubtopicsActive) Color.White else Color(0xFF1E293B),
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

private object PremiumStartButtonPalette {
    val DeepEmeraldGreen = Color(0xFF005B35)
    val DarkNavyBlue = Color(0xFF082B70)
    val RichBurgundy = Color(0xFF800020)
    val DeepTeal = Color(0xFF005F60)
    val DarkChocolateBrown = Color(0xFF4A2608)
    val MidnightPurple = Color(0xFF3B087A)
    val DeepForestGreen = Color(0xFF07552E)
    val RoyalBlue = Color(0xFF172FA8)
    val DeepPlum = Color(0xFF650044)
    val DeepMaroon = Color(0xFF720018)

    fun getContrastingColor(cardBg: Color, index: Int): Color {
        val r = cardBg.red
        val g = cardBg.green
        val b = cardBg.blue

        return when {
            // Mint / Completed Green or Emerald or Teal
            g > r && g >= b -> when (index % 3) {
                0 -> RichBurgundy
                1 -> DeepMaroon
                else -> DeepPlum
            }
            // Blue dominant (e.g. Royal Blue)
            b > r && b > g -> when (index % 3) {
                0 -> DeepMaroon
                1 -> DarkChocolateBrown
                else -> RichBurgundy
            }
            // Violet / Purple dominant
            r > 0.4f && b > 0.6f -> when (index % 3) {
                0 -> DeepEmeraldGreen
                1 -> DeepForestGreen
                else -> DarkChocolateBrown
            }
            // Orange / Amber dominant (e.g. In Progress or Orange card)
            r > 0.8f && g > 0.3f && b < 0.5f -> when (index % 3) {
                0 -> DarkNavyBlue
                1 -> MidnightPurple
                else -> RoyalBlue
            }
            // Ruby Red dominant
            r > 0.7f && g < 0.35f -> when (index % 3) {
                0 -> DeepEmeraldGreen
                1 -> DeepTeal
                else -> DarkNavyBlue
            }
            // Fallback cycling through the 10 premium solid colors
            else -> when (index % 10) {
                0 -> DeepEmeraldGreen
                1 -> DarkNavyBlue
                2 -> RichBurgundy
                3 -> DeepTeal
                4 -> DarkChocolateBrown
                5 -> MidnightPurple
                6 -> DeepForestGreen
                7 -> RoyalBlue
                8 -> DeepPlum
                else -> DeepMaroon
            }
        }
    }
}

@Composable
fun CompactGridSetCard(
    serialNumber: String,
    title: String,
    subtitle: String,
    status: String,
    backgroundColor: Color = Color.Unspecified,
    borderColor: Color = Color(0xFFFFCC80),
    textColor: Color = Color.White,
    badgeColor: Color = Color(0xFF9333EA),
    borderWidthDp: Int = 2,
    cornerRadiusDp: Int = 20,
    appearance: CardTypeAppearanceConfig? = null,
    isDownloaded: Boolean = false,
    isLocked: Boolean = false,
    onDownloadClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val isCompleted = status.equals("Completed", true)
    val isInProgress = !isCompleted && (status.equals("Attempting", true) || status.equals("In Progress", true))

    // Set 07 Uniform Bright Premium Orange Design (#FF7900)
    val cardBg = if (backgroundColor == Color.Unspecified) Color(0xFFFF7900) else backgroundColor
    val effectiveBorderColor = appearance?.let {
        com.example.ui.components.parseAppearanceColor(it.borderColorHex, borderColor)
    } ?: borderColor
    val effectiveBorderWidth = appearance?.borderThicknessDp?.coerceIn(0f, 8f) ?: borderWidthDp.coerceIn(1, 6).toFloat()
    val effectiveCornerRadius = appearance?.cardCornerRadiusDp?.coerceIn(0, 32) ?: cornerRadiusDp.coerceIn(4, 32)
    val effectiveElevation = appearance?.cardElevationDp?.coerceIn(0, 16)?.dp ?: 4.dp
    val numberBadgeBg = Color(0xFF9A3412).copy(alpha = 0.45f) // Darker orange translucent background

    val badgeText = when {
        isCompleted -> "Completed"
        isInProgress -> "In Progress"
        else -> "Not Started"
    }

    val progress = when {
        isCompleted -> 1f
        isInProgress -> 0.5f
        else -> 0f
    }

    val progressPercentText = when {
        isCompleted -> "100%"
        isInProgress -> "50%"
        else -> "0%"
    }

    // Clearly visible green progress bar
    val progressBarColor = Color(0xFF10B981)
    val progressTrackColor = Color(0xFFD1FAE5)

    val actionButtonText = when {
        isCompleted -> "Review"
        isInProgress -> "Continue"
        else -> "Start"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .premiumPress(
                target = com.example.model.AnimatableTarget.SETS_CARDS,
                screenKey = "Topic Sets",
                onClick = onClick
            ),
        shape = RoundedCornerShape(effectiveCornerRadius.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = if (effectiveBorderWidth > 0f) BorderStroke(effectiveBorderWidth.dp, effectiveBorderColor) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = effectiveElevation)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (appearance?.useCardGradient == true) {
                        Modifier.background(com.example.ui.components.cardAppearanceBrush(appearance))
                    } else Modifier
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = numberBadgeBg,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = serialNumber,
                            color = contrastTextColor(numberBadgeBg),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeColor,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = "• $badgeText",
                            modifier = Modifier.padding(horizontal = if (isLocked) 6.dp else 8.dp, vertical = 4.dp),
                            color = contrastTextColor(badgeColor),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isLocked) {
                        com.example.ui.components.PremiumCornerLockIcon(
                            contentDescription = "Premium set locked",
                            sizeDp = 24,
                            iconSizeDp = 13,
                            modifier = Modifier.testTag("set_premium_lock_icon")
                        )
                    }
                }
            }

            if (appearance != null) {
                com.example.ui.components.CardTitleBadge(
                    text = title,
                    subtitle = subtitle,
                    appearance = appearance.copy(shadowEnabled = false, titleBackgroundShadowEnabled = false),
                    maxLines = 1,
                    typographyCategory = com.example.util.FontCustomizationCategory.SETS,
                    allowTextShadow = false
                )
            } else {
                val typographyConfig by com.example.util.TypographyStudioManager.config.collectAsState()
                val customSetStyle = remember(typographyConfig) {
                    com.example.util.TypographyStudioManager.customizedCategoryStyleOrNull(
                        typographyConfig,
                        com.example.util.FontCustomizationCategory.SETS
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = title,
                        color = textColor,
                        fontFamily = customSetStyle?.let { com.example.util.TypographyStudioManager.resolveFontFamily(it.fontFamily) },
                        fontSize = (customSetStyle?.fontSizeSp ?: 15f).sp,
                        fontWeight = customSetStyle?.let { com.example.util.TypographyStudioManager.resolveFontWeight(it.fontWeight) } ?: FontWeight.Bold,
                        fontStyle = customSetStyle?.let { com.example.util.TypographyStudioManager.resolveFontStyle(it.isItalic) },
                        letterSpacing = (customSetStyle?.letterSpacingSp ?: 0f).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = subtitle,
                        color = textColor.copy(alpha = 0.92f),
                        fontFamily = customSetStyle?.let { com.example.util.TypographyStudioManager.resolveFontFamily(it.fontFamily) },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val progressGreenColor = resolveProgressGreenTextColor(cardBg)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Progress",
                        color = progressGreenColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                PremiumProgressBar(
                    progress = progress,
                    modifier = Modifier.fillMaxWidth(),
                    percentageTextColor = progressGreenColor
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color.White
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = actionButtonText,
                        color = Color(0xFF0F172A),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun CompactGridSubtopicCard(
    code: String,
    title: String,
    questionsCount: Int,
    status: String,
    backgroundColor: Color = Color.Unspecified,
    borderColor: Color = Color(0xFFD4AF37),
    titleTextColor: Color = Color(0xFF0F172A),
    subtitleTextColor: Color = Color(0xFF0F172A),
    badgeColor: Color = Color(0xFFF59E0B),
    buttonColor: Color = Color.White,
    progressTrackColor: Color = Color(0xFFFFFDF5),
    progressFillColor: Color = Color(0xFF2E7D32),
    borderWidthDp: Int = 2,
    cornerRadiusDp: Int = 20,
    appearance: CardTypeAppearanceConfig? = null,
    isDownloaded: Boolean = false,
    isLocked: Boolean = false,
    onDownloadClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val isCompleted = status.equals("Completed", true)
    val isInProgress = !isCompleted && (status.equals("Attempting", true) || status.equals("In Progress", true))

    // Synchronized with Sets Cards default colour scheme (#FFC000)
    val cardBg = if (backgroundColor == Color.Unspecified) Color(0xFFFFC000) else backgroundColor
    val textColor = titleTextColor
    val effectiveBorderColor = appearance?.let {
        com.example.ui.components.parseAppearanceColor(it.borderColorHex, borderColor)
    } ?: borderColor
    val effectiveBorderWidth = appearance?.borderThicknessDp?.coerceIn(0f, 8f) ?: borderWidthDp.coerceIn(1, 6).toFloat()
    val effectiveCornerRadius = appearance?.cardCornerRadiusDp?.coerceIn(0, 32) ?: cornerRadiusDp.coerceIn(4, 32)
    val effectiveElevation = appearance?.cardElevationDp?.coerceIn(0, 16)?.dp ?: 4.dp
    val numberBadgeBg = Color(0xFF9A3412).copy(alpha = 0.45f) // Darker orange translucent background

    val badgeText = when {
        isCompleted -> "Completed"
        isInProgress -> "In Progress"
        else -> "Not Started"
    }

    val progress = when {
        isCompleted -> 1f
        isInProgress -> 0.5f
        else -> 0f
    }

    val progressPercentText = when {
        isCompleted -> "100%"
        isInProgress -> "50%"
        else -> "0%"
    }

    // Clearly visible green progress bar
    val actionButtonText = when {
        isCompleted -> "Review"
        isInProgress -> "Continue"
        else -> "Start"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .premiumPress(
                target = com.example.model.AnimatableTarget.SUBTOPIC_CARDS,
                screenKey = "Topic Sets",
                onClick = onClick
            ),
        shape = RoundedCornerShape(effectiveCornerRadius.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = if (effectiveBorderWidth > 0f) BorderStroke(effectiveBorderWidth.dp, effectiveBorderColor) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = effectiveElevation)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (appearance?.useCardGradient == true) {
                        Modifier.background(com.example.ui.components.cardAppearanceBrush(appearance))
                    } else Modifier
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = numberBadgeBg,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = code,
                            color = contrastTextColor(numberBadgeBg),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeColor,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = "• $badgeText",
                            modifier = Modifier.padding(horizontal = if (isLocked) 6.dp else 8.dp, vertical = 4.dp),
                            color = contrastTextColor(badgeColor),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isLocked) {
                        com.example.ui.components.PremiumCornerLockIcon(
                            contentDescription = "Premium subtopic locked",
                            sizeDp = 24,
                            iconSizeDp = 13,
                            modifier = Modifier.testTag("subtopic_premium_lock_icon")
                        )
                    }
                }
            }

            if (appearance != null) {
                com.example.ui.components.CardTitleBadge(
                    text = title,
                    subtitle = "$questionsCount Questions",
                    appearance = appearance.copy(shadowEnabled = false, titleBackgroundShadowEnabled = false),
                    maxLines = 2,
                    typographyCategory = com.example.util.FontCustomizationCategory.SUBTOPICS,
                    allowTextShadow = false
                )
            } else {
                val typographyConfig by com.example.util.TypographyStudioManager.config.collectAsState()
                val customSubtopicStyle = remember(typographyConfig) {
                    com.example.util.TypographyStudioManager.customizedCategoryStyleOrNull(
                        typographyConfig,
                        com.example.util.FontCustomizationCategory.SUBTOPICS
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = title,
                        color = textColor,
                        fontFamily = customSubtopicStyle?.let { com.example.util.TypographyStudioManager.resolveFontFamily(it.fontFamily) },
                        fontSize = (customSubtopicStyle?.fontSizeSp ?: 14f).sp,
                        fontWeight = customSubtopicStyle?.let { com.example.util.TypographyStudioManager.resolveFontWeight(it.fontWeight) } ?: FontWeight.Bold,
                        fontStyle = customSubtopicStyle?.let { com.example.util.TypographyStudioManager.resolveFontStyle(it.isItalic) },
                        letterSpacing = (customSubtopicStyle?.letterSpacingSp ?: 0f).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "$questionsCount Questions",
                        color = subtitleTextColor.copy(alpha = 0.92f),
                        fontFamily = customSubtopicStyle?.let { com.example.util.TypographyStudioManager.resolveFontFamily(it.fontFamily) },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val progressGreenColor = resolveProgressGreenTextColor(cardBg)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Progress",
                        color = progressGreenColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = progressPercentText,
                        color = progressGreenColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = progressFillColor,
                    trackColor = progressTrackColor
                )
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                shape = RoundedCornerShape(10.dp),
                color = buttonColor
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = actionButtonText,
                        color = contrastTextColor(buttonColor),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun resolveProgressGreenTextColor(cardBackground: Color): Color {
    return if (cardBackground.luminance() > 0.30f) {
        Color(0xFF0B5D27) // High-contrast rich emerald green on gold/light cards
    } else {
        Color(0xFF4ADE80) // High-contrast luminous green on dark cards
    }
}

@Composable
fun TopicMultiFormatTabsBar(
    availableTabs: List<String>,
    selectedTab: String,
    setsCount: Int,
    subtopicsCount: Int,
    pdfCount: Int,
    onTabSelected: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF1F5F9),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            availableTabs.forEach { tab ->
                val isSelected = selectedTab == tab
                val (label, icon, count) = when (tab) {
                    "SETS" -> Triple("SETS", Icons.Default.Layers, setsCount)
                    "SUBTOPICS" -> Triple("SUBTOPICS", Icons.Default.Category, subtopicsCount)
                    "THEORY" -> Triple("THEORY", Icons.Default.MenuBook, -1)
                    "PDF" -> Triple("PDF", Icons.Default.PictureAsPdf, pdfCount)
                    else -> Triple(tab, Icons.Default.Layers, -1)
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) Color(0xFF0052CC) else Color.Transparent,
                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onTabSelected(tab) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) Color.White else Color(0xFF1E293B),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = label,
                            color = if (isSelected) Color.White else Color(0xFF1E293B),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (count >= 0) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) Color.White.copy(alpha = 0.25f) else Color(0xFFE2E8F0),
                                modifier = Modifier.size(18.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$count",
                                        color = if (isSelected) Color.White else Color(0xFF1E293B),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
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

@Composable
fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF475569)
        )
    }
}