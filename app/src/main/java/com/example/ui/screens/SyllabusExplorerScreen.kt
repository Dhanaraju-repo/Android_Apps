package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel
import com.example.ui.components.*
import com.example.ui.theme.AppLuminousBackground

/**
 * Full-Screen Units Screen (Level 1 -> Level 2 of the Learning Hierarchy):
 * Displays the selected Subject's summary header and its full-screen list of Unit cards.
 * Clicking a Unit card opens the dedicated full-screen [UnitTopicsScreen] destination
 * rather than expanding topics inline underneath the clicked card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyllabusExplorerScreen(
    subjectId: String,
    fallbackSubject: Subject? = null,
    onBack: () -> Unit,
    onNavigateToHome: (() -> Unit)? = null,
    onSelectUnit: (Subject, UnitModel) -> Unit = { _, _ -> },
    onNavigateToPdfViewer: (pdfUrl: String, pdfTitle: String, subjectId: String, unitId: String, topicId: String, fallbackTopic: TopicModel?) -> Unit = { _, _, _, _, _, _ -> },
    onNavigateToWebUrl: ((com.example.model.WebUrlContentModel, String) -> Unit)? = null,
    onPracticeDirectMcqs: (subject: Subject, unitId: String, title: String, questions: List<com.example.model.Question>) -> Unit = { _, _, _, _ -> },
    onNavigateToSubscription: () -> Unit = {},
    onNavigateToVoiceLesson: (subjectId: String, unitId: String?) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val currentSubject = remember(subjectId, SampleData.subjectsState.size, SampleData.subjectUpdateRevision.intValue) {
        SampleData.subjectsState.find { it.id == subjectId } ?: fallbackSubject
    }
    val userProfile by SampleData.userProfileState
    val isPremium = remember(
        currentSubject?.appId,
        userProfile.isProSubscribed,
        userProfile.isSubscriptionCancelled,
        userProfile.expiresAt,
        userProfile.firebaseUid,
        userProfile.targetAppId
    ) { SampleData.hasPremiumEntitlementForApp(currentSubject?.appId.orEmpty()) }
    val isSubjectFree = remember(subjectId, currentSubject?.appId) {
        SampleData.isSubjectCompletelyFree(subjectId, currentSubject?.appId.orEmpty())
    }
    val canAccessSubject = isSubjectFree || isPremium
    var upgradePromptFeature by remember { mutableStateOf<String?>(null) }
    val unitsListState = androidx.compose.runtime.saveable.rememberSaveable(subjectId, saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState()
    }

    BackHandler {
        onBack()
    }

    AppLuminousBackground(screenName = "Syllabus Explorer") {
        Scaffold(
            topBar = {
                PremiumSectionHeader(
                    title = currentSubject?.name ?: "Units",
                    level = HeaderLevel.SUBJECT,
                    onBack = onBack,
                    onNavigateToHome = onNavigateToHome,
                    useOriginalMinimalHeader = true,
                    rightAction = {
                        IconButton(
                            onClick = { onNavigateToVoiceLesson(subjectId, null) },
                            modifier = Modifier.testTag("subject_listen_voice_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Headphones,
                                contentDescription = "Listen to subject in Voice Learning Studio",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            if (currentSubject == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    HierarchyEmptyOrErrorCard(
                        title = "Subject Not Found",
                        subtitle = "The requested subject could not be loaded. Please go back and select another subject.",
                        actionLabel = "Go Back",
                        onAction = onBack
                    )
                }
            } else {
                val sortedUnits = remember(currentSubject.units) { currentSubject.units.sortedBy { it.displayOrder } }
                val totalUnits = sortedUnits.size
                val totalTopics = sortedUnits.sumOf { it.topics.size }
                val totalSets = sortedUnits.sumOf { u ->
                    u.topics.sumOf { t ->
                        SampleData.getPracticeSetsForTopic(currentSubject.id, u, t).size
                    }
                }
                val activeQuestionSig = SampleData.activeQuestionSignature()
                val totalMcqs = remember(currentSubject.id, activeQuestionSig) {
                    SampleData.getQuestionsCountForSubject(currentSubject.id, currentSubject.appId)
                }
                val subjectPdfs = remember(currentSubject.appId, currentSubject.id, SampleData.pdfDocumentsState.size, currentSubject.showPdf, currentSubject.pdfPublished) {
                    if (currentSubject.showPdf && currentSubject.pdfPublished) {
                        SampleData.getPdfsForSubject(currentSubject.appId, currentSubject.id)
                    } else emptyList()
                }
                val subjectUrls = remember(currentSubject.appId, currentSubject.id, SampleData.webUrlContentsState.size, currentSubject.showTheory, currentSubject.theoryPublished) {
                    if (currentSubject.showTheory && currentSubject.theoryPublished) {
                        SampleData.getUrlsForSubject(currentSubject.appId, currentSubject.id)
                    } else emptyList()
                }
                val subjectDirectMcqs = remember(currentSubject.appId, currentSubject.id, activeQuestionSig, currentSubject.showMcq, currentSubject.mcqPublished) {
                    if (currentSubject.showMcq && currentSubject.mcqPublished) {
                        SampleData.getDirectSubjectQuestions(currentSubject.id, currentSubject.appId)
                    } else emptyList()
                }
                val subjectHasManualTheory = currentSubject.showTheory && currentSubject.theoryPublished &&
                    com.example.util.ContentVisibilityResolver.hasManualTheory(
                        currentSubject.theoryTitle, currentSubject.theoryUrl, currentSubject.theoryContent, currentSubject.theoryLocalizedContents
                    )
                val subjGradient = remember(currentSubject.id, currentSubject.name) {
                    com.example.ui.theme.PremiumCardColorSystem.getGradientForSubject(
                        currentSubject.name,
                        currentSubject.id
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val unitColumns = when {
                        maxWidth >= 1080.dp -> 3
                        maxWidth >= 600.dp -> 2
                        else -> 1
                    }
                    val unitHorizontalPad = when {
                        maxWidth >= 1024.dp -> 24.dp
                        maxWidth >= 600.dp -> 20.dp
                        else -> 16.dp
                    }
                    LazyColumn(
                        state = unitsListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 1260.dp)
                            .padding(horizontal = unitHorizontalPad),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(
                            if (unitColumns > 1) SubjectCardDesignTokens.GridItemSpacing else 8.dp
                        )
                    ) {
                    // ==========================================
                    // 1. COMPACT SUBJECT DASHBOARD HEADER (IMAGE-FREE)
                    // ==========================================
                    item(key = "subject_header_${currentSubject.id}") {
                        val subjectAppearance = com.example.util.UserPersonalSettingsManager.resolveCardAppearance(
                            context = context,
                            category = "subject",
                            adminDefault = SampleData.getCardBorderConfigForApp(
                                currentSubject.appId.ifBlank { SampleData.currentActiveAppId.value }
                            ).subjectAppearance
                        )
                        val isSubjectDownloaded = com.example.util.OfflineSyncManager.isSubjectDownloaded(currentSubject.id)
                        val subjectDashboardStats = remember(
                            currentSubject,
                            activeQuestionSig,
                            SampleData.pdfDocumentsState.size,
                            SampleData.webUrlContentsState.size,
                            SampleData.subjectUpdateRevision.intValue
                        ) {
                            com.example.util.ContentStatisticsEngine.buildSubjectDashboardStats(
                                subject = currentSubject,
                                appId = currentSubject.appId
                            )
                        }
                        CompactEntityDashboardCard(
                            title = currentSubject.name,
                            palette = com.example.ui.theme.EntityColorScheme.Subjects,
                            borderColor = com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor(
                                category = "SUBJECT",
                                configuredHex = subjectAppearance.borderColorHex
                            ),
                            cornerRadiusDp = subjectAppearance.cardCornerRadiusDp,
                            borderThicknessDp = subjectAppearance.borderThicknessDp,
                            stats = subjectDashboardStats,
                            dashboardTestTag = "subject_dashboard_header",
                            isDownloaded = isSubjectDownloaded,
                            downloadContentDescription = "Download Subject",
                            onDownloadClick = {
                                if (!SampleData.canAccessSubjectContent(currentSubject.id, currentSubject.appId)) {
                                    android.widget.Toast.makeText(context, "Active Subscription required to download MCQs for offline practice.", android.widget.Toast.LENGTH_LONG).show()
                                    onNavigateToSubscription()
                                } else {
                                    com.example.util.OfflineSyncManager.downloadSubject(
                                        context = context,
                                        subject = currentSubject,
                                        onComplete = {
                                            android.widget.Toast.makeText(context, "${currentSubject.name} downloaded offline!", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.premiumTargetAnimation(
                                target = com.example.model.AnimatableTarget.SUBJECT_CARDS,
                                index = 0,
                                screenKey = "Syllabus Explorer"
                            )
                        )
                    }

                    item(key = "syllabus_ad_banner") {
                        com.example.ui.components.GoogleAdBanner(
                            placement = com.example.util.AdPlacement.SYLLABUS_BANNER
                        )
                    }

                    if (subjectDirectMcqs.isNotEmpty() || subjectUrls.isNotEmpty() || subjectPdfs.isNotEmpty() || subjectHasManualTheory) {
                        item(key = "subject_study_materials_block") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(com.example.ui.components.SubjectCardDesignTokens.GridItemSpacing)
                            ) {
                                if (subjectDirectMcqs.isNotEmpty()) {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A).copy(alpha = 0.88f)),
                                        border = BorderStroke(1.5.dp, Color(0xFFFBBF24)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (!canAccessSubject) {
                                                    android.widget.Toast.makeText(context, "Active Premium subscription required to practice MCQs.", android.widget.Toast.LENGTH_SHORT).show()
                                                    onNavigateToSubscription()
                                                } else {
                                                    onPracticeDirectMcqs(
                                                        currentSubject,
                                                        "",
                                                        "${currentSubject.name} • Subject MCQs",
                                                        subjectDirectMcqs
                                                    )
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "SUBJECT PRACTICE BANK",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = Color(0xFFFBBF24)
                                                )
                                                Text(
                                                    text = "Practice ${subjectDirectMcqs.size} Subject-Level MCQs",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFBBF24)) {
                                                Text(
                                                    text = "Practice",
                                                    color = Color(0xFF0F172A),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (subjectHasManualTheory) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White,
                                        border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("SUBJECT THEORY", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF1D4ED8))
                                            Text(currentSubject.theoryTitle.ifBlank { "${currentSubject.name} Theory Notes" }, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                            if (currentSubject.theoryContent.isNotBlank()) {
                                                Text(currentSubject.theoryContent, fontSize = 12.5.sp, color = Color(0xFF334155))
                                            }
                                            if (currentSubject.theoryUrl.isNotBlank() &&
                                                subjectUrls.none {
                                                    com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(it.normalizedUrl.ifBlank { it.url })
                                                        .equals(com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(currentSubject.theoryUrl), ignoreCase = true)
                                                }
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        if (!canAccessSubject) {
                                                            android.widget.Toast.makeText(context, "Active Premium subscription required to open this link.", android.widget.Toast.LENGTH_SHORT).show()
                                                            onNavigateToSubscription()
                                                        } else {
                                                            val theoryDoc = SampleData.resolveOrCreateTheoryUrlDoc(
                                                                appId = currentSubject.appId,
                                                                subjectId = currentSubject.id,
                                                                title = currentSubject.theoryTitle.ifBlank { "${currentSubject.name} Theory" },
                                                                theoryUrl = currentSubject.theoryUrl,
                                                                theoryContent = currentSubject.theoryContent
                                                            )
                                                            if (onNavigateToWebUrl != null) {
                                                                onNavigateToWebUrl(theoryDoc, "SUBJECT ARTICLE")
                                                            } else {
                                                                com.example.util.ContentStatisticsEngine.openExternalUrlSafely(context, currentSubject.theoryUrl)
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = currentSubject.theoryTitle.ifBlank { "Read Subject Theory (In-App)" },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                subjectUrls.forEach { urlDoc ->
                                    OutlinedButton(
                                        onClick = {
                                            if (!canAccessSubject) {
                                                android.widget.Toast.makeText(context, "Active Premium subscription required to open this link.", android.widget.Toast.LENGTH_SHORT).show()
                                                onNavigateToSubscription()
                                            } else if (onNavigateToWebUrl != null) {
                                                onNavigateToWebUrl(urlDoc, "SUBJECT ARTICLE")
                                            } else {
                                                com.example.util.ContentStatisticsEngine.openExternalUrlSafely(context, urlDoc.url)
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = urlDoc.title.ifBlank { "Open Subject Theory Article" },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!canAccessSubject) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            com.example.ui.components.PremiumCornerLockIcon(
                                                contentDescription = "Premium article locked",
                                                sizeDp = 24,
                                                iconSizeDp = 13
                                            )
                                        }
                                    }
                                }
                                subjectPdfs.forEach { pdfDoc ->
                                    val pdfCardAppearance = SampleData.getPdfCardAppearanceConfigForApp(currentSubject.appId)
                                    com.example.ui.components.SubjectStyledPdfCard(
                                        pdfDoc = pdfDoc,
                                        appearance = pdfCardAppearance,
                                        levelBadgeLabel = "SUBJECT PDF",
                                        isLocked = !canAccessSubject,
                                        onClick = {
                                            if (!canAccessSubject) {
                                                android.widget.Toast.makeText(context, "Active Premium subscription required to open this PDF.", android.widget.Toast.LENGTH_SHORT).show()
                                                onNavigateToSubscription()
                                            } else {
                                                onNavigateToPdfViewer(pdfDoc.pdfUrl, pdfDoc.title, currentSubject.id, "", "", null)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // ==========================================
                    // 2. SECTION HEADER (SELECT A UNIT)
                    // ==========================================
                    if (sortedUnits.isNotEmpty() || (subjectPdfs.isEmpty() && subjectDirectMcqs.isEmpty())) {
                        item(key = "select_unit_instruction") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MenuBook,
                                    contentDescription = null,
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "SELECT A UNIT",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Black,
                                        fontSize = 15.sp,
                                        letterSpacing = 0.5.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // ==========================================
                    // 3. FULL-SCREEN UNITS LIST (NO INLINE EXPANSION)
                    // ==========================================
                    if (sortedUnits.isEmpty()) {
                        if (subjectPdfs.isEmpty() && subjectDirectMcqs.isEmpty()) {
                            item(key = "empty_units_state", contentType = "empty_state") {
                                HierarchyEmptyOrErrorCard(
                                    title = "No Units Available",
                                    subtitle = "Syllabus units for ${currentSubject.name} are being updated."
                                )
                            }
                        }
                    } else {
                        val onRequestUnitClick: (Int, UnitModel) -> Unit = { _, unit ->
                            when (
                                val target = com.example.util.ContentStatisticsEngine.resolveUnitCardNavigation(
                                    subject = currentSubject,
                                    unit = unit,
                                    appId = currentSubject.appId
                                )
                            ) {
                                is com.example.util.DirectStudentNavigationTarget.OpenPdfDirectly -> {
                                    if (!isPremium) {
                                        android.widget.Toast.makeText(context, "Active Premium subscription required to open this PDF.", android.widget.Toast.LENGTH_SHORT).show()
                                        onNavigateToSubscription()
                                    } else {
                                        onNavigateToPdfViewer(
                                            target.pdf.pdfUrl,
                                            target.pdf.title,
                                            currentSubject.id,
                                            unit.id,
                                            "",
                                            null
                                        )
                                    }
                                }
                                is com.example.util.DirectStudentNavigationTarget.OpenWebsiteUrlDirectly -> {
                                    if (!isPremium) {
                                        android.widget.Toast.makeText(context, "Active Premium subscription required to open this link.", android.widget.Toast.LENGTH_SHORT).show()
                                        onNavigateToSubscription()
                                    } else if (onNavigateToWebUrl != null) {
                                        onNavigateToWebUrl(target.urlContent, "UNIT ARTICLE")
                                    } else {
                                        val opened = com.example.util.ContentStatisticsEngine.openExternalUrlSafely(
                                            context,
                                            target.urlContent.url
                                        )
                                        if (!opened) {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Unable to open external link: ${target.urlContent.url}",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                                is com.example.util.DirectStudentNavigationTarget.NavigateToDirectMcqPractice -> {
                                    val unitMcqs = SampleData.getDirectUnitQuestions(currentSubject.id, unit.id, currentSubject.appId)
                                    if (!canAccessSubject && unitMcqs.isNotEmpty()) {
                                        android.widget.Toast.makeText(context, "Active Premium subscription required to practice MCQs.", android.widget.Toast.LENGTH_SHORT).show()
                                        onNavigateToSubscription()
                                    } else {
                                        onPracticeDirectMcqs(
                                            currentSubject,
                                            unit.id,
                                            "${unit.name} • Unit MCQs",
                                            unitMcqs
                                        )
                                    }
                                }
                                is com.example.util.DirectStudentNavigationTarget.EmptyContentState -> {
                                    android.widget.Toast.makeText(
                                        context,
                                        target.message,
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                                else -> {
                                    onSelectUnit(currentSubject, unit)
                                }
                            }
                        }

                        if (unitColumns == 1) {
                            itemsIndexed(
                                items = sortedUnits,
                                key = { _, unit -> unit.id },
                                contentType = { _, _ -> "unit_card_item" }
                            ) { unitIndex, unit ->
                                SyllabusUnitCardItem(
                                    currentSubject = currentSubject,
                                    unit = unit,
                                    unitIndex = unitIndex,
                                    isUnitLocked = false,
                                    onUnitClick = { onRequestUnitClick(unitIndex, unit) },
                                    onNavigateToSubscription = onNavigateToSubscription
                                )
                            }
                        } else {
                            val unitRows = sortedUnits.chunked(unitColumns)
                            itemsIndexed(
                                items = unitRows,
                                key = { rowIndex, row -> "unit_row_${row.first().id}_$rowIndex" },
                                contentType = { _, _ -> "unit_card_row" }
                            ) { rowIndex, rowUnits ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SubjectCardDesignTokens.GridItemSpacing),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    rowUnits.forEachIndexed { colIndex, unit ->
                                        val absoluteIndex = rowIndex * unitColumns + colIndex
                                        key(unit.id) {
                                            SyllabusUnitCardItem(
                                                currentSubject = currentSubject,
                                                unit = unit,
                                                unitIndex = absoluteIndex,
                                                isUnitLocked = false,
                                                onUnitClick = { onRequestUnitClick(absoluteIndex, unit) },
                                                onNavigateToSubscription = onNavigateToSubscription,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                    repeat(unitColumns - rowUnits.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    item(key = "bottom_spacer") {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
                }
            }
        }




    upgradePromptFeature?.let { feature ->
        PremiumUpgradePromptDialog(
            title = "Unlock Premium Content",
            featureName = feature,
            description = "Free candidates can access only the first Unit and first Topic Set. Upgrade to Premium for unrestricted access to all syllabus units, topic MCQs, and mock tests.",
            onDismiss = { upgradePromptFeature = null },
            onUpgradeClick = {
                upgradePromptFeature = null
                onNavigateToSubscription()
            }
        )
    }
}
}

/**
 * Backward-compatible overload accepting [Subject] directly.
 */
@Composable
fun SyllabusExplorerScreen(
    subject: Subject,
    initialUnit: UnitModel? = null,
    onBack: () -> Unit,
    onNavigateToHome: (() -> Unit)? = null,
    onSelectUnit: (Subject, UnitModel) -> Unit = { _, _ -> },
    onSelectTopic: (UnitModel, TopicModel) -> Unit = { _, _ -> },
    onSelectSubjectSets: (Subject) -> Unit = { _ -> },
    onSelectUnitSets: (UnitModel) -> Unit = { _ -> },
    onNavigateToSubscription: () -> Unit = {}
) {
    SyllabusExplorerScreen(
        subjectId = subject.id,
        fallbackSubject = subject,
        onBack = onBack,
        onNavigateToHome = onNavigateToHome,
        onSelectUnit = onSelectUnit,
        onNavigateToSubscription = onNavigateToSubscription
    )
}

/**
 * Full-Screen Topics Screen for a Selected Unit (Level 2 -> Level 3 of the Learning Hierarchy):
 * Displays the selected Unit's summary header card and its full-screen list of Topic cards.
 * Clicking a Topic card opens the dedicated full-screen [TopicSetsScreen] destination.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitTopicsScreen(
    subjectId: String,
    unitId: String,
    fallbackSubject: Subject? = null,
    fallbackUnit: UnitModel? = null,
    onBack: () -> Unit,
    onNavigateToHome: (() -> Unit)? = null,
    onSelectTopic: (Subject, UnitModel, TopicModel) -> Unit = { _, _, _ -> },
    onNavigateToPdfViewer: (pdfUrl: String, pdfTitle: String, subjectId: String, unitId: String, topicId: String, fallbackTopic: TopicModel?) -> Unit = { _, _, _, _, _, _ -> },
    onNavigateToWebUrl: ((com.example.model.WebUrlContentModel, String) -> Unit)? = null,
    onPracticeDirectMcqs: (subject: Subject, unitId: String, title: String, questions: List<com.example.model.Question>) -> Unit = { _, _, _, _ -> },
    onNavigateToSubscription: () -> Unit = {},
    onNavigateToVoiceLesson: (subjectId: String, unitId: String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val currentSubject = remember(subjectId, SampleData.subjectsState.size, SampleData.subjectUpdateRevision.intValue) {
        SampleData.subjectsState.find { it.id == subjectId } ?: fallbackSubject
    }
    val currentUnit = remember(currentSubject, unitId) {
        currentSubject?.units?.find { it.id == unitId } ?: fallbackUnit
    }
    val userProfile by SampleData.userProfileState
    val isPremium = remember(
        currentSubject?.appId,
        userProfile.isProSubscribed,
        userProfile.isSubscriptionCancelled,
        userProfile.expiresAt,
        userProfile.firebaseUid,
        userProfile.targetAppId
    ) { SampleData.hasPremiumEntitlementForApp(currentSubject?.appId.orEmpty()) }
    val isSubjectFree = remember(subjectId, currentSubject?.appId) {
        SampleData.isSubjectCompletelyFree(subjectId, currentSubject?.appId.orEmpty())
    }
    val canAccessSubject = isSubjectFree || isPremium
    var upgradePromptFeature by remember { mutableStateOf<String?>(null) }
    val topicsListState = androidx.compose.runtime.saveable.rememberSaveable(subjectId, unitId, saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState()
    }

    BackHandler {
        onBack()
    }

    AppLuminousBackground(screenName = "Unit Topics Screen") {
        Scaffold(
            topBar = {
                PremiumSectionHeader(
                    title = currentUnit?.name ?: "Unit Topics",
                    level = HeaderLevel.UNIT,
                    onBack = onBack,
                    onNavigateToHome = onNavigateToHome,
                    useOriginalMinimalHeader = true,
                    rightAction = {
                        IconButton(
                            onClick = { onNavigateToVoiceLesson(subjectId, unitId) },
                            modifier = Modifier.testTag("unit_listen_voice_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Headphones,
                                contentDescription = "Listen to unit in Voice Learning Studio",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            if (currentSubject == null || currentUnit == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    HierarchyEmptyOrErrorCard(
                        title = "Unit Not Found",
                        subtitle = "The selected unit could not be found. Please return to the Units screen.",
                        actionLabel = "Back to Units",
                        onAction = onBack
                    )
                }
            } else {
                val unitIndex = remember(currentSubject.units, currentUnit.id) {
                    currentSubject.units.indexOfFirst { it.id == currentUnit.id }.coerceAtLeast(0)
                }
                val activeUnitQuestionSig = SampleData.activeQuestionSignature()
                val unitMcqCount = remember(currentSubject.id, currentUnit.id, currentSubject.appId, activeUnitQuestionSig) {
                    SampleData.getQuestionsCountForUnit(currentSubject.id, currentUnit.id, currentSubject.appId)
                }
                val unitSubtopicsCount = remember(currentSubject.id, currentUnit.id, SampleData.dynamicSubtopicCounts.size, activeUnitQuestionSig) {
                    currentUnit.topics.sumOf { topic -> SampleData.getSubtopicCount(currentSubject.appId, topic.id, topic.subtopics) }
                }
                val unitGradient = remember(currentUnit.id, currentSubject.name) {
                    com.example.ui.theme.PremiumCardColorSystem.getGradientForUnit(
                        currentUnit.unitNumber,
                        currentSubject.name,
                        currentUnit.name
                    )
                }

                val sortedTopics = remember(currentUnit.topics) { currentUnit.topics.sortedBy { it.displayOrder } }
                val unitPdfs = remember(currentSubject.appId, currentSubject.id, currentUnit.id, SampleData.pdfDocumentsState.size, currentSubject.showPdf, currentUnit.showPdf, currentSubject.pdfPublished, currentUnit.pdfPublished) {
                    if (currentSubject.showPdf && currentUnit.showPdf && currentSubject.pdfPublished && currentUnit.pdfPublished) {
                        SampleData.getPdfsForUnit(currentSubject.appId, currentSubject.id, currentUnit.id)
                    } else emptyList()
                }
                val unitUrls = remember(currentSubject.appId, currentSubject.id, currentUnit.id, SampleData.webUrlContentsState.size, currentSubject.showTheory, currentUnit.showTheory, currentSubject.theoryPublished, currentUnit.theoryPublished) {
                    if (currentSubject.showTheory && currentUnit.showTheory && currentSubject.theoryPublished && currentUnit.theoryPublished) {
                        SampleData.getUrlsForUnit(currentSubject.appId, currentSubject.id, currentUnit.id)
                    } else emptyList()
                }
                val unitDirectMcqs = remember(currentSubject.appId, currentSubject.id, currentUnit.id, activeUnitQuestionSig, currentSubject.showMcq, currentUnit.showMcq, currentSubject.mcqPublished, currentUnit.mcqPublished) {
                    if (currentSubject.showMcq && currentUnit.showMcq && currentSubject.mcqPublished && currentUnit.mcqPublished) {
                        SampleData.getDirectUnitQuestions(currentSubject.id, currentUnit.id, currentSubject.appId)
                    } else emptyList()
                }
                val unitHasManualTheory = currentSubject.showTheory && currentUnit.showTheory &&
                    currentSubject.theoryPublished && currentUnit.theoryPublished &&
                    com.example.util.ContentVisibilityResolver.hasManualTheory(
                        currentUnit.theoryTitle, currentUnit.theoryUrl, currentUnit.theoryContent, currentUnit.theoryLocalizedContents
                    )
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val topicColumns = when {
                        maxWidth >= 1080.dp -> 3
                        maxWidth >= 600.dp -> 2
                        else -> 1
                    }
                    val topicHorizontalPad = when {
                        maxWidth >= 1024.dp -> 24.dp
                        maxWidth >= 600.dp -> 20.dp
                        else -> 16.dp
                    }
                    LazyColumn(
                        state = topicsListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 1260.dp)
                            .padding(horizontal = topicHorizontalPad)
                            .testTag("unit_topics_lazy_list"),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(
                            if (topicColumns > 1) SubjectCardDesignTokens.GridItemSpacing else 8.dp
                        )
                    ) {
                    // ==========================================
                    // 1. COMPACT UNIT DASHBOARD HEADER (IMAGE-FREE)
                    // ==========================================
                    item(key = "unit_header_${currentUnit.id}", contentType = "unit_hero_header") {
                        val unitAppearance = com.example.util.UserPersonalSettingsManager.resolveCardAppearance(
                            context = context,
                            category = "unit",
                            adminDefault = SampleData.getCardBorderConfigForApp(
                                currentSubject.appId.ifBlank { SampleData.currentActiveAppId.value }
                            ).unitAppearance
                        )
                        val isUnitDownloaded = com.example.util.OfflineSyncManager.isUnitDownloaded(currentSubject.id, currentUnit.id)
                        val unitHeaderStats = remember(
                            currentSubject.id,
                            currentUnit,
                            currentSubject.appId,
                            activeUnitQuestionSig,
                            SampleData.pdfDocumentsState.size,
                            SampleData.webUrlContentsState.size,
                            SampleData.subjectUpdateRevision.intValue
                        ) {
                            com.example.util.ContentStatisticsEngine.buildUnitDashboardStats(
                                subject = currentSubject,
                                unit = currentUnit,
                                appId = currentSubject.appId
                            )
                        }
                        CompactEntityDashboardCard(
                            title = SampleData.formatUnitTitle(currentUnit.unitNumber, currentUnit.name),
                            palette = com.example.ui.theme.EntityColorScheme.Units,
                            borderColor = com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor(
                                category = "UNIT",
                                configuredHex = unitAppearance.borderColorHex
                            ),
                            cornerRadiusDp = unitAppearance.cardCornerRadiusDp,
                            borderThicknessDp = unitAppearance.borderThicknessDp,
                            stats = unitHeaderStats,
                            dashboardTestTag = "unit_dashboard_header",
                            isDownloaded = isUnitDownloaded,
                            downloadContentDescription = "Download Unit",
                            onDownloadClick = {
                                if (!SampleData.canAccessSubjectContent(currentSubject.id, currentSubject.appId)) {
                                    android.widget.Toast.makeText(context, "Active Subscription required to download MCQs for offline practice.", android.widget.Toast.LENGTH_LONG).show()
                                    onNavigateToSubscription()
                                } else {
                                    com.example.util.OfflineSyncManager.downloadUnit(
                                        context = context,
                                        subject = currentSubject,
                                        unit = currentUnit,
                                        onComplete = {
                                            android.widget.Toast.makeText(context, "Unit ${currentUnit.unitNumber} downloaded offline!", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.premiumTargetAnimation(
                                target = com.example.model.AnimatableTarget.UNIT_CARDS,
                                index = 0,
                                screenKey = "Unit Topics Screen"
                            )
                        )
                    }

                    if (unitDirectMcqs.isNotEmpty() || unitUrls.isNotEmpty() || unitPdfs.isNotEmpty() || unitHasManualTheory) {
                        item(key = "unit_direct_materials_${currentUnit.id}") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (unitDirectMcqs.isNotEmpty()) {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A).copy(alpha = 0.88f)),
                                        border = BorderStroke(1.5.dp, Color(0xFF38BDF8)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .clickable {
                                                if (!canAccessSubject) {
                                                    android.widget.Toast.makeText(context, "Active Premium subscription required to practice MCQs.", android.widget.Toast.LENGTH_SHORT).show()
                                                    onNavigateToSubscription()
                                                } else {
                                                    onPracticeDirectMcqs(
                                                        currentSubject,
                                                        currentUnit.id,
                                                        "${currentUnit.name} • Unit MCQs",
                                                        unitDirectMcqs
                                                    )
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "UNIT PRACTICE BANK",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = Color(0xFF38BDF8)
                                                )
                                                Text(
                                                    text = "Practice ${unitDirectMcqs.size} Unit-Level MCQs",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF38BDF8)) {
                                                Text(
                                                    text = "Practice",
                                                    color = Color(0xFF0F172A),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (unitHasManualTheory) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White,
                                        border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("UNIT THEORY", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF1D4ED8))
                                            Text(currentUnit.theoryTitle.ifBlank { "${currentUnit.name} Theory Notes" }, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF0F172A))
                                            if (currentUnit.theoryContent.isNotBlank()) {
                                                Text(currentUnit.theoryContent, fontSize = 12.5.sp, color = Color(0xFF334155))
                                            }
                                            if (currentUnit.theoryUrl.isNotBlank() &&
                                                unitUrls.none {
                                                    com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(it.normalizedUrl.ifBlank { it.url })
                                                        .equals(com.example.util.ExternalArticleUtils.normalizeExternalArticleUrl(currentUnit.theoryUrl), ignoreCase = true)
                                                }
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        if (!canAccessSubject) {
                                                            android.widget.Toast.makeText(context, "Active Premium subscription required to open this link.", android.widget.Toast.LENGTH_SHORT).show()
                                                            onNavigateToSubscription()
                                                        } else {
                                                            val theoryDoc = SampleData.resolveOrCreateTheoryUrlDoc(
                                                                appId = currentSubject.appId,
                                                                subjectId = currentSubject.id,
                                                                unitId = currentUnit.id,
                                                                title = currentUnit.theoryTitle.ifBlank { "${currentUnit.name} Theory" },
                                                                theoryUrl = currentUnit.theoryUrl,
                                                                theoryContent = currentUnit.theoryContent
                                                            )
                                                            if (onNavigateToWebUrl != null) {
                                                                onNavigateToWebUrl(theoryDoc, "UNIT ARTICLE")
                                                            } else {
                                                                com.example.util.ContentStatisticsEngine.openExternalUrlSafely(context, currentUnit.theoryUrl)
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = currentUnit.theoryTitle.ifBlank { "Read Unit Theory (In-App)" },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                unitUrls.forEach { urlDoc ->
                                    OutlinedButton(
                                        onClick = {
                                            if (!canAccessSubject) {
                                                android.widget.Toast.makeText(context, "Active Premium subscription required to open this link.", android.widget.Toast.LENGTH_SHORT).show()
                                                onNavigateToSubscription()
                                            } else if (onNavigateToWebUrl != null) {
                                                onNavigateToWebUrl(urlDoc, "UNIT ARTICLE")
                                            } else {
                                                com.example.util.ContentStatisticsEngine.openExternalUrlSafely(context, urlDoc.url)
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = urlDoc.title.ifBlank { "Open Unit Theory Article" },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!canAccessSubject) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            com.example.ui.components.PremiumCornerLockIcon(
                                                contentDescription = "Premium article locked",
                                                sizeDp = 24,
                                                iconSizeDp = 13
                                            )
                                        }
                                    }
                                }
                                unitPdfs.forEach { pdfDoc ->
                                    val pdfCardAppearance = SampleData.getPdfCardAppearanceConfigForApp(currentSubject.appId)
                                    com.example.ui.components.SubjectStyledPdfCard(
                                        pdfDoc = pdfDoc,
                                        appearance = pdfCardAppearance,
                                        levelBadgeLabel = "UNIT PDF",
                                        isLocked = !canAccessSubject,
                                        onClick = {
                                            if (!canAccessSubject) {
                                                android.widget.Toast.makeText(context, "Active Premium subscription required to open this PDF.", android.widget.Toast.LENGTH_SHORT).show()
                                                onNavigateToSubscription()
                                            } else {
                                                onNavigateToPdfViewer(pdfDoc.pdfUrl, pdfDoc.title, currentSubject.id, currentUnit.id, "", null)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // ==========================================
                    // 2. SECTION HEADER (SELECT A TOPIC)
                    // ==========================================
                    if (sortedTopics.isNotEmpty() || (unitPdfs.isEmpty() && unitDirectMcqs.isEmpty())) {
                        item(key = "select_topic_instruction") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesomeMosaic,
                                    contentDescription = null,
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "SELECT A TOPIC",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Black,
                                        fontSize = 15.sp,
                                        letterSpacing = 0.5.sp
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // ==========================================
                    // 3. FULL-SCREEN TOPICS LIST
                    // ==========================================
                    if (sortedTopics.isEmpty()) {
                        if (unitPdfs.isEmpty() && unitDirectMcqs.isEmpty()) {
                            item(key = "empty_topics_state", contentType = "empty_state") {
                                HierarchyEmptyOrErrorCard(
                                    title = "No Topics Available",
                                    subtitle = "Topics for ${currentUnit.name} are being prepared."
                                )
                            }
                        }
                    } else {
                        val onRequestTopicClick: (TopicModel) -> Unit = { topic ->
                            when (
                                val target = com.example.util.ContentStatisticsEngine.resolveTopicCardNavigation(
                                    subject = currentSubject,
                                    unit = currentUnit,
                                    topic = topic,
                                    appId = currentSubject.appId
                                )
                            ) {
                                is com.example.util.DirectStudentNavigationTarget.OpenPdfDirectly -> {
                                    if (!canAccessSubject) {
                                        android.widget.Toast.makeText(context, "Active Premium subscription required to open protected PDF documents.", android.widget.Toast.LENGTH_SHORT).show()
                                        onNavigateToSubscription()
                                    } else {
                                        onNavigateToPdfViewer(
                                            target.pdf.pdfUrl,
                                            target.pdf.title,
                                            currentSubject.id,
                                            currentUnit.id,
                                            topic.id,
                                            topic
                                        )
                                    }
                                }
                                is com.example.util.DirectStudentNavigationTarget.OpenWebsiteUrlDirectly -> {
                                    if (!canAccessSubject) {
                                        android.widget.Toast.makeText(context, "Active Premium subscription required to open protected URL content.", android.widget.Toast.LENGTH_SHORT).show()
                                        onNavigateToSubscription()
                                    } else if (onNavigateToWebUrl != null) {
                                        onNavigateToWebUrl(target.urlContent, "TOPIC ARTICLE")
                                    } else {
                                        val opened = com.example.util.ContentStatisticsEngine.openExternalUrlSafely(
                                            context,
                                            target.urlContent.url
                                        )
                                        if (!opened) {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Unable to open external link: ${target.urlContent.url}",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                                is com.example.util.DirectStudentNavigationTarget.EmptyContentState -> {
                                    android.widget.Toast.makeText(
                                        context,
                                        target.message,
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                                else -> {
                                    onSelectTopic(currentSubject, currentUnit, topic)
                                }
                            }
                        }

                        if (topicColumns == 1) {
                            itemsIndexed(
                                items = sortedTopics,
                                key = { _, topic -> topic.id },
                                contentType = { _, _ -> "topic_card_item" }
                            ) { topicIndex, topic ->
                                val hasProtectedTopicAssets = remember(
                                    currentSubject.appId,
                                    currentSubject.id,
                                    currentUnit.id,
                                    topic.id,
                                    topic.theoryUrl,
                                    SampleData.pdfDocumentsState.size,
                                    SampleData.webUrlContentsState.size
                                ) {
                                    SampleData.topicHasProtectedLinksOrPdfs(
                                        appId = currentSubject.appId,
                                        subjectId = currentSubject.id,
                                        unitId = currentUnit.id,
                                        topic = topic
                                    )
                                }
                                UnitTopicCardItem(
                                    currentSubject = currentSubject,
                                    currentUnit = currentUnit,
                                    topic = topic,
                                    topicIndex = topicIndex,
                                    isTopicLocked = false,
                                    isSubjectFree = isSubjectFree,
                                    onTopicClick = { onRequestTopicClick(topic) },
                                    onNavigateToSubscription = onNavigateToSubscription
                                )
                            }
                        } else {
                            val topicRows = sortedTopics.chunked(topicColumns)
                            itemsIndexed(
                                items = topicRows,
                                key = { rowIndex, row -> "topic_row_${row.first().id}_$rowIndex" },
                                contentType = { _, _ -> "topic_card_row" }
                            ) { rowIndex, rowTopics ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SubjectCardDesignTokens.GridItemSpacing),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    rowTopics.forEachIndexed { colIndex, topic ->
                                        val absoluteIndex = rowIndex * topicColumns + colIndex
                                        key(topic.id) {
                                            val hasProtectedTopicAssets = remember(
                                                currentSubject.appId,
                                                currentSubject.id,
                                                currentUnit.id,
                                                topic.id,
                                                topic.theoryUrl,
                                                SampleData.pdfDocumentsState.size,
                                                SampleData.webUrlContentsState.size
                                            ) {
                                                SampleData.topicHasProtectedLinksOrPdfs(
                                                    appId = currentSubject.appId,
                                                    subjectId = currentSubject.id,
                                                    unitId = currentUnit.id,
                                                    topic = topic
                                                )
                                            }
                                            UnitTopicCardItem(
                                                currentSubject = currentSubject,
                                                currentUnit = currentUnit,
                                                topic = topic,
                                                topicIndex = absoluteIndex,
                                                isTopicLocked = false,
                                                isSubjectFree = isSubjectFree,
                                                onTopicClick = { onRequestTopicClick(topic) },
                                                onNavigateToSubscription = onNavigateToSubscription,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                    repeat(topicColumns - rowTopics.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    item(key = "bottom_spacer") {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
                }
            }
        }
    }

    upgradePromptFeature?.let { feature ->
        PremiumUpgradePromptDialog(
            title = "Unlock Premium Content",
            featureName = feature,
            description = "The first Subject on the Home Screen is 100% FREE with all its Units, Topics, Sets, and MCQs! Upgrade to Premium for full access to all other subjects, topics, and mock tests.",
            onDismiss = { upgradePromptFeature = null },
            onUpgradeClick = {
                upgradePromptFeature = null
                onNavigateToSubscription()
            }
        )
    }
}

@Composable
private fun SyllabusUnitCardItem(
    currentSubject: Subject,
    unit: UnitModel,
    unitIndex: Int,
    isUnitLocked: Boolean,
    onUnitClick: () -> Unit,
    onNavigateToSubscription: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val questionsCountSignature = SampleData.activeQuestionSignature()
    val subtopicsCountSignature = SampleData.dynamicSubtopicCounts.size
    val unitMcqCount = remember(currentSubject.id, unit.id, currentSubject.appId, questionsCountSignature) {
        SampleData.getQuestionsCountForUnit(currentSubject.id, unit.id, currentSubject.appId)
    }
    val unitSubtopicsCount = remember(currentSubject.id, unit.id, currentSubject.appId, subtopicsCountSignature) {
        unit.topics.sumOf { topic -> SampleData.getSubtopicCount(currentSubject.appId, topic.id, topic.subtopics) }
    }
    val unitDashboardStats = remember(
        currentSubject.id,
        unit,
        currentSubject.appId,
        questionsCountSignature,
        subtopicsCountSignature,
        SampleData.pdfDocumentsState.size,
        SampleData.webUrlContentsState.size,
        SampleData.subjectUpdateRevision.intValue
    ) {
        com.example.util.ContentStatisticsEngine.buildUnitDashboardStats(
            subject = currentSubject,
            unit = unit,
            appId = currentSubject.appId
        )
    }
    val resolvedUnitBorderCfg = SampleData.getCardBorderConfigForApp(currentSubject.appId.ifBlank { SampleData.currentActiveAppId.value })
    val unitAppearance = com.example.util.UserPersonalSettingsManager.resolveCardAppearance(
        context = context,
        category = "unit",
        adminDefault = resolvedUnitBorderCfg.unitAppearance
    )
    val unitStudioTheme = com.example.util.ContentDesignStudioManager.resolvePublishedModuleThemeOrNull(
        currentSubject.appId.ifBlank { SampleData.currentActiveAppId.value },
        "UNITS"
    )
    val unitCardShape = RoundedCornerShape((unitStudioTheme?.borderRadiusDp ?: unitAppearance.cardCornerRadiusDp.toFloat()).dp)
    val unitBorderColor = com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor(
        category = "UNIT",
        configuredHex = unitStudioTheme?.borderHex?.takeIf { it.isNotBlank() } ?: unitAppearance.borderColorHex
    )
    val selectedLangCode by com.example.util.MultilingualExamManager.selectedLanguageCode.collectAsState()
    val hasUploadedUnitImage = com.example.ui.theme.hasUploadedImageUrl(unit.imageUrl)
    val localizedUnitName = remember(unit, selectedLangCode) {
        unit.resolveLocalizedName(selectedLangCode, enforceApproval = true)
    }
    val unitFormattedTitle = SampleData.formatUnitTitle(unit.unitNumber, localizedUnitName)
    val isUnitDownloaded = com.example.util.OfflineSyncManager.isUnitDownloaded(currentSubject.id, unit.id)
    val onDownloadUnitClick = {
        if (!SampleData.hasPremiumEntitlementForApp(currentSubject.appId)) {
            android.widget.Toast.makeText(context, "Active Subscription required to download MCQs for offline practice.", android.widget.Toast.LENGTH_LONG).show()
            onNavigateToSubscription()
        } else {
            com.example.util.OfflineSyncManager.downloadUnit(
                context = context,
                subject = currentSubject,
                unit = unit,
                onComplete = {
                    android.widget.Toast.makeText(context, "Unit ${unit.unitNumber} downloaded offline!", android.widget.Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    Card(
        shape = unitCardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = modifier
            .fillMaxWidth()
            .height(SubjectCardDesignTokens.TotalHeight)
            .applyCardBackgroundShadow(unitAppearance, unitCardShape)
            .testTag("unit_card_${unit.id}")
            .cascadeDropItem(
                index = unitIndex,
                visible = true,
                target = com.example.model.AnimatableTarget.UNIT_CARDS,
                screenKey = "Syllabus Explorer Screen",
                triggerKey = currentSubject.id
            )
            .dashboardPressAnimation(
                target = com.example.model.AnimatableTarget.UNIT_CARDS,
                onClick = onUnitClick
            ),
        border = if (unitAppearance.borderThicknessDp > 0f) {
            BorderStroke(
                unitAppearance.borderThicknessDp.coerceIn(0.5f, 8f).dp,
                unitBorderColor
            )
        } else null,
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevationDp(unitAppearance))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(unitCardShape)
        ) {
            if (hasUploadedUnitImage) {
                UploadedEntityCardLayout(
                    imageUrl = unit.imageUrl,
                    contentDescription = unitFormattedTitle,
                    cacheBustKey = "unit_${unit.id}",
                    isLocked = false,
                    isDownloaded = isUnitDownloaded,
                    onDownloadClick = onDownloadUnitClick,
                    downloadContentDescription = "Download Unit",
                    appearance = unitAppearance,
                    category = "UNIT",
                    statsFooterContent = {
                        ExactCardCountRow(
                            topicsCount = unit.topics.size,
                            subtopicsCount = unitSubtopicsCount,
                            mcqsCount = unitMcqCount,
                            level = HeaderLevel.UNIT,
                            customStats = unitDashboardStats,
                            entityTitle = localizedUnitName.takeIf {
                                unit.showNameOnHomeCard
                            }
                        )
                    },
                    modifier = Modifier.matchParentSize()
                )
            } else {
                UniqueSolidEntityContainer(
                    entityId = unit.id,
                    entityName = unitFormattedTitle,
                    appearance = unitAppearance,
                    category = "UNIT",
                    selectedGradientThemeName = unit.cardThemeName,
                    defaultGradientIndex = unitIndex,
                    modifier = Modifier.matchParentSize()
                )

                Column(modifier = Modifier.fillMaxSize()) {
                    // 1. Unit Overlay Area matching exact SubjectCardDesignTokens.ImageHeight (166.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SubjectCardDesignTokens.ImageHeight)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    horizontal = SubjectCardDesignTokens.HeaderHorizontalPadding,
                                    vertical = SubjectCardDesignTokens.HeaderVerticalPadding
                                ),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Units are freely browsable for all users (no lock icon)
                            }

                            if (unit.showNameOnHomeCard) {
                                val effectiveUnitTitleAppearance = remember(unitAppearance, hasUploadedUnitImage, unit.cardThemeName) {
                                    resolveGradientCardTitleAppearance(
                                        appearance = unitAppearance,
                                        hasUploadedImage = hasUploadedUnitImage,
                                        selectedGradientThemeName = unit.cardThemeName
                                    )
                                }
                                CardTitleBadge(
                                    text = unitFormattedTitle,
                                    appearance = effectiveUnitTitleAppearance,
                                    maxLines = 2,
                                    typographyCategory = com.example.util.FontCustomizationCategory.UNITS,
                                    allowTextShadow = false,
                                    overrideFontSizeSp = unit.nameFontSizeSp
                                )
                            }
                        }
                    }

                    // 2. Compact Footer Strip matching SubjectCardDesignTokens.FooterHeight (40.dp) — no separate backing bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SubjectCardDesignTokens.FooterHeight)
                            .background(Color.Transparent)
                            .padding(horizontal = SubjectCardDesignTokens.FooterHorizontalPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        ExactCardCountRow(
                            topicsCount = unit.topics.size,
                            subtopicsCount = unitSubtopicsCount,
                            mcqsCount = unitMcqCount,
                            level = HeaderLevel.UNIT,
                            customStats = unitDashboardStats
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitTopicCardItem(
    currentSubject: Subject,
    currentUnit: UnitModel,
    topic: TopicModel,
    topicIndex: Int,
    isTopicLocked: Boolean,
    isSubjectFree: Boolean,
    onTopicClick: () -> Unit,
    onNavigateToSubscription: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val questionsCountSignature = SampleData.activeQuestionSignature()
    val subtopicsCountSignature = SampleData.dynamicSubtopicCounts.size
    val (totalSetsCount, totalSubtopicsCount, totalMcqCount) = remember(
        topic.id,
        currentSubject.id,
        currentSubject.appId,
        currentUnit.id,
        questionsCountSignature,
        subtopicsCountSignature
    ) {
        val topicSets = SampleData.getPracticeSetsForTopic(currentSubject.id, currentUnit, topic)
        val setsCount = topicSets.size
        val subtopicsCount = SampleData.getSubtopicCount(currentSubject.appId, topic.id, topic.subtopics)
        val mcqCount = SampleData.getQuestionsCountForTopic(currentSubject.id, currentUnit.id, topic.id, currentSubject.appId)
        Triple(setsCount, subtopicsCount, mcqCount)
    }
    val topicDashboardStats = remember(
        topic.id,
        currentSubject.id,
        currentSubject.appId,
        currentUnit.id,
        questionsCountSignature,
        subtopicsCountSignature,
        SampleData.pdfDocumentsState.size,
        SampleData.webUrlContentsState.size,
        SampleData.subjectUpdateRevision.intValue
    ) {
        com.example.util.ContentStatisticsEngine.buildTopicDashboardStats(
            subject = currentSubject,
            unit = currentUnit,
            topic = topic,
            appId = currentSubject.appId
        )
    }
    val resolvedTopicBorderCfg = SampleData.getCardBorderConfigForApp(currentSubject.appId.ifBlank { SampleData.currentActiveAppId.value })
    val topicAppearance = com.example.util.UserPersonalSettingsManager.resolveCardAppearance(
        context = context,
        category = "topic",
        adminDefault = resolvedTopicBorderCfg.topicAppearance
    )
    val topicStudioTheme = com.example.util.ContentDesignStudioManager.resolvePublishedModuleThemeOrNull(
        currentSubject.appId.ifBlank { SampleData.currentActiveAppId.value },
        "TOPICS"
    )
    val topicCardShape = RoundedCornerShape((topicStudioTheme?.borderRadiusDp ?: topicAppearance.cardCornerRadiusDp.toFloat()).dp)
    val topicBorderColor = com.example.ui.theme.EntityColorScheme.resolveEntityBorderColor(
        category = "TOPIC",
        configuredHex = topicStudioTheme?.borderHex?.takeIf { it.isNotBlank() } ?: topicAppearance.borderColorHex
    )
    val selectedLangCode by com.example.util.MultilingualExamManager.selectedLanguageCode.collectAsState()
    val localizedTopicName = remember(topic, selectedLangCode) {
        topic.resolveLocalizedName(selectedLangCode, enforceApproval = true)
    }
    val localizedTopicSubtitle = remember(topic, selectedLangCode) {
        topic.resolveLocalizedSubtitle(selectedLangCode, enforceApproval = true)
    }
    val hasUploadedTopicImage = com.example.ui.theme.hasUploadedImageUrl(topic.imageUrl)
    val isUnitDownloaded = com.example.util.OfflineSyncManager.isUnitDownloaded(currentSubject.id, currentUnit.id)
    val onDownloadTopicClick = {
        if (!SampleData.hasPremiumEntitlementForApp(currentSubject.appId)) {
            android.widget.Toast.makeText(context, "Active Subscription required to download MCQs for offline practice.", android.widget.Toast.LENGTH_LONG).show()
            onNavigateToSubscription()
        } else {
            com.example.util.OfflineSyncManager.downloadUnit(
                context = context,
                subject = currentSubject,
                unit = currentUnit,
                onComplete = {
                    android.widget.Toast.makeText(context, "${topic.name} downloaded offline!", android.widget.Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    Card(
        shape = topicCardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = modifier
            .fillMaxWidth()
            .height(SubjectCardDesignTokens.TotalHeight)
            .applyCardBackgroundShadow(topicAppearance, topicCardShape)
            .testTag("topic_card_${topic.id}")
            .cascadeDropItem(
                index = topicIndex,
                visible = true,
                target = com.example.model.AnimatableTarget.TOPIC_CARDS,
                screenKey = "Unit Topics Screen",
                triggerKey = currentUnit.id
            )
            .dashboardPressAnimation(
                target = com.example.model.AnimatableTarget.TOPIC_CARDS,
                onClick = onTopicClick
            ),
        border = if (topicAppearance.borderThicknessDp > 0f) {
            BorderStroke(
                topicAppearance.borderThicknessDp.coerceIn(0.5f, 8f).dp,
                topicBorderColor
            )
        } else null,
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevationDp(topicAppearance))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(topicCardShape)
        ) {
            if (hasUploadedTopicImage) {
                UploadedEntityCardLayout(
                    imageUrl = topic.imageUrl,
                    contentDescription = localizedTopicName,
                    cacheBustKey = "topic_${topic.id}",
                    isLocked = isTopicLocked,
                    isDownloaded = isUnitDownloaded,
                    onDownloadClick = onDownloadTopicClick,
                    downloadContentDescription = "Download Topic",
                    appearance = topicAppearance,
                    category = "TOPIC",
                    statsFooterContent = {
                        ExactCardCountRow(
                            setsCount = totalSetsCount,
                            subtopicsCount = totalSubtopicsCount,
                            mcqsCount = totalMcqCount,
                            level = HeaderLevel.TOPIC,
                            customStats = topicDashboardStats,
                            entityTitle = localizedTopicName.takeIf {
                                topic.showNameOnHomeCard
                            }
                        )
                    },
                    modifier = Modifier.matchParentSize()
                )
            } else {
                UniqueSolidEntityContainer(
                    entityId = topic.id,
                    entityName = localizedTopicName,
                    appearance = topicAppearance,
                    category = "TOPIC",
                    selectedGradientThemeName = topic.cardThemeName,
                    defaultGradientIndex = topicIndex,
                    modifier = Modifier.matchParentSize()
                )

                Column(modifier = Modifier.fillMaxSize()) {
                    // 1. Topic Overlay Area matching exact SubjectCardDesignTokens.ImageHeight (166.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SubjectCardDesignTokens.ImageHeight)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    horizontal = SubjectCardDesignTokens.HeaderHorizontalPadding,
                                    vertical = SubjectCardDesignTokens.HeaderVerticalPadding
                                ),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isTopicLocked) {
                                    com.example.ui.components.PremiumCornerLockIcon(
                                        contentDescription = "Topic contains protected PDF or URL content",
                                        sizeDp = 26,
                                        iconSizeDp = 14
                                    )
                                }
                            }

                            if (topic.showNameOnHomeCard) {
                                val effectiveTopicTitleAppearance = remember(topicAppearance, hasUploadedTopicImage, topic.cardThemeName) {
                                    resolveGradientCardTitleAppearance(
                                        appearance = topicAppearance,
                                        hasUploadedImage = hasUploadedTopicImage,
                                        selectedGradientThemeName = topic.cardThemeName
                                    )
                                }
                                CardTitleBadge(
                                    text = localizedTopicName,
                                    subtitle = localizedTopicSubtitle,
                                    appearance = effectiveTopicTitleAppearance,
                                    maxLines = 2,
                                    typographyCategory = com.example.util.FontCustomizationCategory.TOPICS,
                                    allowTextShadow = false,
                                    overrideFontSizeSp = topic.nameFontSizeSp
                                )
                            }
                        }
                    }

                    // 2. Compact Footer Strip matching SubjectCardDesignTokens.FooterHeight (40.dp) — no separate backing bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SubjectCardDesignTokens.FooterHeight)
                            .background(Color.Transparent)
                            .padding(horizontal = SubjectCardDesignTokens.FooterHorizontalPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        ExactCardCountRow(
                            setsCount = totalSetsCount,
                            subtopicsCount = totalSubtopicsCount,
                            mcqsCount = totalMcqCount,
                            level = HeaderLevel.TOPIC,
                            customStats = topicDashboardStats
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HierarchyEmptyOrErrorCard(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.5.dp, Color(0xFFE2E8F0)),
        modifier = Modifier
            .fillMaxWidth()
            .premiumTargetAnimation(
                target = com.example.model.AnimatableTarget.EMPTY_ERROR_STATES,
                index = 0
            )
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
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Color(0xFF334155)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB))
                ) {
                    Text(
                        text = actionLabel,
                        color = Color(0xFF2563EB),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
