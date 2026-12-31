package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.SupportedLanguageCatalog
import com.example.model.WebUrlContentModel
import com.example.ui.components.AppFhdImage
import com.example.ui.components.InstantLanguageSwitcher
import com.example.ui.components.LightStatusBarIcons
import com.example.ui.theme.applyLanguageTypography
import com.example.util.AdminSessionManager
import com.example.util.ContentStatisticsEngine
import com.example.util.ContentDesignStudioManager
import com.example.util.MultilingualExamManager
import com.example.util.TenantAuthManager
import com.example.util.UniversalCurrentAffairsManager
import com.example.util.UrlArticleContentEngine
import com.example.util.ArticleFormatter
import com.example.voice.VoiceLearningManager
import com.example.voice.model.VoiceModuleType
import kotlinx.coroutines.launch

/**
 * Clean in-app URL Article Reader for Syllabus (Subject/Unit/Topic) and Centralized Current Affairs URLs.
 *
 * Displays original article formatting (headings, paragraphs, quotes, lists, links, images) directly
 * inside the app and enforces Admin 2-language approval + per-article/per-app visibility controls.
 */
@Composable
fun WebUrlArticleReaderScreen(
    urlDocId: String,
    isUniversalCa: Boolean = false,
    fallbackUrlDoc: WebUrlContentModel? = null,
    levelLabel: String = "ARTICLE",
    onBack: () -> Unit,
    onHome: () -> Unit,
    onNavigateToSubscription: () -> Unit = {}
) {
    LightStatusBarIcons()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId
    val visibilityConfig by MultilingualExamManager.visibilityConfig.collectAsState()

    LaunchedEffect(activeAppId) {
        ContentDesignStudioManager.refresh(activeAppId)
    }

    val storeList = if (isUniversalCa) {
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState
    } else {
        SampleData.webUrlContentsState
    }
    val liveFromStore by remember(urlDocId, isUniversalCa) {
        derivedStateOf {
            storeList.find { it.id == urlDocId }
                ?: if (isUniversalCa) null else UniversalCurrentAffairsManager.currentAffairsWebUrlsState.find { it.id == urlDocId }
        }
    }
    var localFetchedDocsById by remember(urlDocId) { mutableStateOf<Map<String, WebUrlContentModel>>(emptyMap()) }
    var activeSubLinkId by remember(urlDocId) { mutableStateOf<String?>(null) }
    val localRootFetchedDoc = localFetchedDocsById[urlDocId]
    val rootUrlDoc = when {
        localRootFetchedDoc != null && liveFromStore != null ->
            if (localRootFetchedDoc.updatedAt >= liveFromStore!!.updatedAt) localRootFetchedDoc else liveFromStore
        localRootFetchedDoc != null -> localRootFetchedDoc
        liveFromStore != null -> liveFromStore
        else -> fallbackUrlDoc
    }
    val childSubLinks = remember(
        rootUrlDoc?.id,
        activeAppId,
        SampleData.webUrlContentsState.size,
        SampleData.subjectUpdateRevision.intValue
    ) {
        if (rootUrlDoc == null) emptyList()
        else SampleData.getChildSubLinksForParent(
            appId = activeAppId.ifBlank { rootUrlDoc.appId },
            parentUrlId = rootUrlDoc.id,
            includeUnpublished = false
        )
    }
    val activeSubLinkDoc = remember(activeSubLinkId, childSubLinks) {
        activeSubLinkId?.let { id -> childSubLinks.firstOrNull { it.id == id } }
    }
    val activeUrlDoc = activeSubLinkDoc ?: rootUrlDoc
    val isCurrentAffairsContent = isUniversalCa ||
        levelLabel.contains("CURRENT AFFAIRS", ignoreCase = true)
    val isSyllabusContent = activeUrlDoc != null &&
        !isCurrentAffairsContent &&
        !levelLabel.contains("LINKED ARTICLE", ignoreCase = true)
    val designModule = when (activeUrlDoc?.contentLevel?.name?.uppercase()) {
        "UNIT" -> "UNITS"
        "TOPIC" -> "TOPICS"
        else -> "SUBJECTS"
    }
    val designTheme = if (isSyllabusContent) {
        ContentDesignStudioManager.resolveTheme(activeAppId, designModule)
    } else null
    val isEphemeralLinkedDoc = remember(urlDocId, liveFromStore) {
        urlDocId.startsWith("linked_article_") || liveFromStore == null
    }

    if (activeUrlDoc == null) {
        BackHandler {
            if (activeSubLinkId != null) {
                activeSubLinkId = null
            } else {
                onBack()
            }
        }
        Scaffold(
            containerColor = CaPalette.IvoryBg,
            topBar = {
                CaFullScreenTopBar(
                    title = "Article Unavailable",
                    eyebrow = levelLabel,
                    onBack = onBack,
                    onHome = onHome,
                    testTagPrefix = "web_url_reader",
                    headerTheme = com.example.ui.components.PremiumHeaderThemes.WebUrlArticleReader
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                CaEmptyStateCard(
                    icon = Icons.Default.Public,
                    title = "Article Not Found",
                    message = "This linked article is currently unavailable or unpublished.",
                    testTag = "web_url_reader_missing"
                )
            }
        }
        return
    }

    val targetUrl = remember(activeUrlDoc.id, activeUrlDoc.normalizedUrl, activeUrlDoc.url) {
        activeUrlDoc.normalizedUrl.ifBlank { activeUrlDoc.url }.trim()
    }
    val effectiveAppId = TenantAuthManager.normalizeInternalAppId(
        activeAppId.ifBlank { activeUrlDoc.appId.ifBlank { "APPSC_GROUP_2" } }
    ).ifBlank { "APPSC_GROUP_2" }
    val isAdminViewingArticle = remember(context) {
        AdminSessionManager.isAdminLoggedIn(context)
    }
    val scopeSubjectForUrl = remember(isSyllabusContent, activeUrlDoc.subjectId, SampleData.subjectsState.size, SampleData.subjectUpdateRevision.intValue) {
        if (isSyllabusContent && activeUrlDoc.subjectId.isNotBlank()) {
            SampleData.subjectsState.find { it.id == activeUrlDoc.subjectId }
        } else null
    }
    val scopeUnitForUrl = remember(scopeSubjectForUrl, activeUrlDoc.unitId) {
        if (activeUrlDoc.unitId.isNotBlank()) {
            scopeSubjectForUrl?.units?.find { it.id == activeUrlDoc.unitId }
        } else null
    }
    val scopeTopicForUrl = remember(scopeUnitForUrl, activeUrlDoc.topicId) {
        if (activeUrlDoc.topicId.isNotBlank()) {
            scopeUnitForUrl?.topics?.find { it.id == activeUrlDoc.topicId }
        } else null
    }
    val isSyllabusTheoryAllowed = remember(isSyllabusContent, isAdminViewingArticle, scopeSubjectForUrl, scopeUnitForUrl, scopeTopicForUrl, activeUrlDoc.isPublished) {
        if (!isSyllabusContent) true
        else com.example.util.ContentVisibilityResolver.canAccessFormat(
            isAdmin = isAdminViewingArticle,
            subject = scopeSubjectForUrl,
            unit = scopeUnitForUrl,
            topic = scopeTopicForUrl,
            format = com.example.util.LearningContentFormat.THEORY,
            itemPublished = activeUrlDoc.isPublished
        )
    }
    val userProfile by SampleData.userProfileState
    val isVipForApp = remember(
        effectiveAppId,
        userProfile.isProSubscribed,
        userProfile.isSubscriptionCancelled,
        userProfile.expiresAt,
        userProfile.firebaseUid,
        userProfile.targetAppId
    ) { SampleData.hasPremiumEntitlementForApp(effectiveAppId) }
    val resolvedSubjectIdForGate = scopeSubjectForUrl?.id ?: activeUrlDoc?.subjectId.orEmpty()
    if (isSyllabusContent && !isAdminViewingArticle && !SampleData.canAccessSubjectContent(resolvedSubjectIdForGate, effectiveAppId)) {
        BackHandler {
            if (activeSubLinkId != null) {
                activeSubLinkId = null
            } else {
                onBack()
            }
        }
        Scaffold(
            containerColor = CaPalette.IvoryBg,
            topBar = {
                CaFullScreenTopBar(
                    title = "Premium Article",
                    eyebrow = levelLabel,
                    onBack = onBack,
                    onHome = onHome,
                    testTagPrefix = "web_url_reader",
                    headerTheme = com.example.ui.components.PremiumHeaderThemes.WebUrlArticleReader
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.5.dp, Color(0xFFFFD700)),
                    modifier = Modifier.fillMaxWidth().testTag("web_url_reader_premium_blocked")
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        com.example.ui.components.PremiumCornerLockIcon(
                            contentDescription = "Premium article locked",
                            sizeDp = 52,
                            iconSizeDp = 26
                        )
                        Text(
                            text = "Premium Subscription Required",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "This study article link is protected. Upgrade to an active Premium plan for this app to read it.",
                            fontSize = 13.sp,
                            color = Color(0xFF475569),
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Go Back")
                            }
                            Button(
                                onClick = onNavigateToSubscription,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("web_url_upgrade_cta_btn")
                            ) {
                                Text("Upgrade Now")
                            }
                        }
                    }
                }
            }
        }
        return
    }
    if (!isSyllabusTheoryAllowed ||
        (!isAdminViewingArticle && (
            !activeUrlDoc.isPublished ||
                !activeUrlDoc.isApprovedForStudent() ||
                !activeUrlDoc.isVisibleInApp(effectiveAppId)
            ))
    ) {
        BackHandler {
            if (activeSubLinkId != null) {
                activeSubLinkId = null
            } else {
                onBack()
            }
        }
        Scaffold(
            containerColor = CaPalette.IvoryBg,
            topBar = {
                CaFullScreenTopBar(
                    title = "Article Unavailable",
                    eyebrow = levelLabel,
                    onBack = onBack,
                    onHome = onHome,
                    testTagPrefix = "web_url_reader",
                    headerTheme = com.example.ui.components.PremiumHeaderThemes.WebUrlArticleReader
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                CaEmptyStateCard(
                    icon = Icons.Default.Public,
                    title = "Article Not Published",
                    message = "This linked page is awaiting approval or publication.",
                    testTag = "web_url_reader_unpublished"
                )
            }
        }
        return
    }
    val examReaderLangs = remember(effectiveAppId, visibilityConfig) {
        MultilingualExamManager.getReaderLanguagesForExam(effectiveAppId, respectStudentVisibility = true)
    }
    val approvedAvailableLangs = remember(activeUrlDoc, examReaderLangs, effectiveAppId, visibilityConfig) {
        examReaderLangs.filter { lang ->
            lang.code == "en" || (
                activeUrlDoc.isTranslationApproved(lang.code) &&
                    MultilingualExamManager.isLanguageVisibleForStudent(effectiveAppId, lang.code) &&
                    activeUrlDoc.hasLocalizedText(lang.code) &&
                    (activeUrlDoc.content.isBlank() || !activeUrlDoc.localizedContents[lang.code].isNullOrBlank())
                )
        }
    }
    val availableLangs = approvedAvailableLangs
    val globalSelectedLang by MultilingualExamManager.selectedLanguageCode.collectAsState()
    var selectedLangCode by remember(activeUrlDoc.id) {
        mutableStateOf(
            if (availableLangs.any { it.code.equals(globalSelectedLang, ignoreCase = true) }) {
                globalSelectedLang
            } else {
                "en"
            }
        )
    }
    LaunchedEffect(availableLangs) {
        if (availableLangs.none { it.code.equals(selectedLangCode, ignoreCase = true) }) {
            selectedLangCode = "en"
        }
    }

    var isFetchingBody by remember(activeUrlDoc.id) { mutableStateOf(false) }
    var fetchNotice by remember(activeUrlDoc.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(activeUrlDoc.id, targetUrl) {
        if (activeUrlDoc.content.isBlank() && targetUrl.isNotBlank()) {
            isFetchingBody = true
            fetchNotice = null
            val res = UrlArticleContentEngine.fetchOriginalArticleIfNeeded(
                context = context,
                rawUrl = targetUrl,
                existingContent = activeUrlDoc.content,
                existingTitle = activeUrlDoc.title,
                existingSummary = activeUrlDoc.summary,
                existingImages = activeUrlDoc.articleImages,
                existingHash = activeUrlDoc.sourceContentHash
            )
            isFetchingBody = false
            res.onSuccess { snap ->
                if (snap.markdownContent.isNotBlank() || snap.summary.isNotBlank() || snap.imageUrls.isNotEmpty() || snap.title.isNotBlank()) {
                    val merged = activeUrlDoc.copy(
                        title = if (activeUrlDoc.title.isBlank() || activeUrlDoc.title == "Linked Article") snap.title.ifBlank { activeUrlDoc.title } else activeUrlDoc.title,
                        summary = activeUrlDoc.summary.ifBlank { snap.summary },
                        content = activeUrlDoc.content.ifBlank { snap.markdownContent },
                        articleImages = (activeUrlDoc.articleImages + snap.imageUrls).distinct(),
                        authorName = activeUrlDoc.authorName.ifBlank { snap.authorName },
                        publishedDate = activeUrlDoc.publishedDate.ifBlank { snap.publishedDate },
                        sourceWebsiteName = activeUrlDoc.sourceWebsiteName.ifBlank { snap.sourceWebsiteName },
                        sourceContentHash = snap.contentHash.ifBlank { activeUrlDoc.sourceContentHash },
                        fetchedAt = snap.fetchedAt,
                        updatedAt = System.currentTimeMillis(),
                        isPartialExtraction = snap.isPartialExtraction || activeUrlDoc.isPartialExtraction,
                        extractionWarning = snap.extractionWarning.ifBlank { activeUrlDoc.extractionWarning }
                    )
                    localFetchedDocsById = localFetchedDocsById + (merged.id to merged)
                    if (!isEphemeralLinkedDoc) {
                        if (isUniversalCa) {
                            UniversalCurrentAffairsManager.upsertCurrentAffairsWebsiteUrl(context, merged, syncToCloud = false)
                        } else if (SampleData.webUrlContentsState.any { it.id == merged.id }) {
                            SampleData.updateWebUrlContentInPlace(merged)
                        }
                    }
                }
            }.onFailure { err ->
                fetchNotice = err.message
            }
        }
    }

    val isApprovedSelection = remember(activeUrlDoc, selectedLangCode, effectiveAppId, visibilityConfig) {
        selectedLangCode != "en" &&
            activeUrlDoc.isTranslationApproved(selectedLangCode) &&
            MultilingualExamManager.isLanguageVisibleForStudent(effectiveAppId, selectedLangCode) &&
            activeUrlDoc.hasLocalizedText(selectedLangCode) &&
            (activeUrlDoc.content.isBlank() || !activeUrlDoc.localizedContents[selectedLangCode].isNullOrBlank())
    }
    val displayLangCode = if (selectedLangCode != "en" && isApprovedSelection) selectedLangCode else "en"
    val isApprovedTranslation = remember(activeUrlDoc, displayLangCode) {
        displayLangCode == "en" || activeUrlDoc.isTranslationApproved(displayLangCode)
    }
    val displayLangSpec = remember(displayLangCode) {
        SupportedLanguageCatalog.findByCode(displayLangCode)
    }
    val originalDisplayTitle = remember(activeUrlDoc, displayLangCode) {
        if (displayLangCode != "en" && activeUrlDoc.localizedTitles[displayLangCode]?.isNotBlank() == true) {
            activeUrlDoc.localizedTitles[displayLangCode]!!
        } else {
            activeUrlDoc.title
        }
    }
    val displaySummaryOriginal = remember(activeUrlDoc, displayLangCode) {
        if (displayLangCode != "en" && activeUrlDoc.localizedSummaries[displayLangCode]?.isNotBlank() == true) {
            activeUrlDoc.localizedSummaries[displayLangCode]!!
        } else {
            activeUrlDoc.summary
        }
    }
    val displayContentOriginal = remember(activeUrlDoc, displayLangCode) {
        if (displayLangCode != "en" && activeUrlDoc.localizedContents[displayLangCode]?.isNotBlank() == true) {
            activeUrlDoc.localizedContents[displayLangCode]!!
        } else {
            activeUrlDoc.content
        }
    }
    val displayTitle = remember(originalDisplayTitle, isSyllabusContent) {
        if (isSyllabusContent) ArticleFormatter.sanitizeForStudent(originalDisplayTitle) else originalDisplayTitle
    }
    val displaySummary = remember(displaySummaryOriginal, isSyllabusContent) {
        if (isSyllabusContent) ArticleFormatter.sanitizeForStudent(displaySummaryOriginal) else displaySummaryOriginal
    }
    val displayContent = remember(displayContentOriginal, isSyllabusContent) {
        if (isSyllabusContent) {
            ArticleFormatter.formatEducationalContent(displayContentOriginal)
        } else {
            ArticleFormatter.formatForArticleDisplay(displayContentOriginal)
        }
    }
    val speechArticleText = remember(displayTitle, displaySummary, displayContent) {
        ArticleFormatter.formatForSpeech(displayTitle, displaySummary, displayContent)
    }
    val speechArticleBody = remember(displayContent) {
        ArticleFormatter.formatForSpeech(title = "", summary = "", content = displayContent)
    }
    val speechWordOffset = remember(displayTitle, displaySummary) {
        ArticleFormatter.speechWordOffsetBeforeContent(displayTitle, displaySummary)
    }
    val sourceLabel = remember(activeUrlDoc.sourceWebsiteName, activeUrlDoc.sourceHost) {
        activeUrlDoc.sourceWebsiteName.ifBlank { activeUrlDoc.sourceHost.ifBlank { "Web Article" } }
    }
    val hideSourceAttribution = isCurrentAffairsContent || isSyllabusContent ||
        levelLabel.contains("LINKED ARTICLE", ignoreCase = true)
    val screenBackground = designTheme?.let {
        com.example.model.parseHexColor(it.screenBackgroundHex, CaPalette.IvoryBg)
    } ?: CaPalette.IvoryBg

    var showVoiceSettingsSheet by remember { mutableStateOf(false) }
    val voicePlaybackState by VoiceLearningManager.playbackState.collectAsState()
    val voiceSettings by VoiceLearningManager.voiceStudioSettings.collectAsState()

    BackHandler {
        if (showVoiceSettingsSheet) {
            showVoiceSettingsSheet = false
        } else if (activeSubLinkId != null) {
            activeSubLinkId = null
        } else {
            onBack()
        }
    }

    Scaffold(
        containerColor = screenBackground,
        topBar = {
            CaFullScreenTopBar(
                title = displayTitle,
                eyebrow = if (hideSourceAttribution) levelLabel else "$sourceLabel • $levelLabel",
                onBack = onBack,
                onHome = onHome,
                testTagPrefix = "web_url_reader",
                headerTheme = com.example.ui.components.PremiumHeaderThemes.WebUrlArticleReader,
                trailingAction = {
                    IconButton(
                        onClick = {
                            VoiceLearningManager.ensureInitialized(context)
                            VoiceLearningManager.speakSingleEphemeral(
                                context = context,
                                module = VoiceModuleType.AUDIO_LESSONS,
                                title = displayTitle,
                                subtitle = if (hideSourceAttribution) levelLabel else sourceLabel,
                                text = speechArticleText,
                                languageCode = displayLangCode,
                                highlightEnabled = true
                            )
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("web_url_reader_listen_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Headphones,
                            contentDescription = "Listen to article",
                            tint = Color(0xFF7C3AED)
                        )
                    }

                    IconButton(
                        onClick = {
                            VoiceLearningManager.ensureInitialized(context)
                            showVoiceSettingsSheet = true
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("web_url_reader_voice_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Voice Learning Studio settings",
                            tint = Color(0xFF4F46E5)
                        )
                    }

                    // Remove Share button exclusively from URL Theory Content screen (Current Affairs preserved).
                    if (!isSyllabusContent) {
                        IconButton(
                            onClick = {
                                val shareText = buildString {
                                    appendLine(displayTitle)
                                    if (displaySummary.isNotBlank()) appendLine("\n$displaySummary")
                                    if (displayContent.isNotBlank()) appendLine("\n$displayContent")
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, displayTitle)
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Article"))
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("web_url_reader_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share article",
                                tint = CaPalette.InkSecondary
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("web_url_reader_container")
        ) {
            Surface(
                color = designTheme?.let {
                    com.example.model.parseHexColor(it.titleBackgroundHex, Color(0xFFEEF2FF))
                } ?: Color(0xFFEEF2FF),
                border = BorderStroke(
                    (designTheme?.borderThicknessDp ?: 0.5f).dp,
                    designTheme?.let {
                        com.example.model.parseHexColor(it.borderHex, Color(0xFFC7D2FE))
                    } ?: Color(0xFFC7D2FE)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!hideSourceAttribution) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = null,
                                tint = Color(0xFF3730A3),
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Source: $sourceLabel",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E1B4B),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (availableLangs.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = null,
                                    tint = Color(0xFF3730A3),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Read in",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E1B4B)
                                )
                            }
                            InstantLanguageSwitcher(
                                supportedLanguages = availableLangs,
                                selectedLanguageCode = selectedLangCode,
                                accentColor = Color(0xFF3730A3),
                                compact = true,
                                onLanguageSelected = { selectedLangCode = it },
                                modifier = Modifier.testTag("web_url_language_switcher")
                            )
                        }
                    } else if (examReaderLangs.size > 1) {
                        val pendingLang = examReaderLangs.firstOrNull { it.code != "en" }
                        if (pendingLang != null && MultilingualExamManager.isLanguageVisibleForStudent(effectiveAppId, pendingLang.code)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFFEF9C3),
                                border = BorderStroke(1.dp, Color(0xFFFDE047)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${pendingLang.englishName} translation pending Admin approval • Showing English",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF854D0E),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    if (activeUrlDoc.isPartialExtraction || !fetchNotice.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFF7ED),
                            border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = activeUrlDoc.extractionWarning.ifBlank {
                                    if (isSyllabusContent) {
                                        fetchNotice ?: "Some source content could not be extracted completely."
                                    } else {
                                        fetchNotice ?: "Partial web extraction detected. Use Open Original to view full page."
                                    }
                                }.let { notice ->
                                    if (isSyllabusContent) ArticleFormatter.sanitizeForStudent(notice) else notice
                                },
                                fontSize = 11.sp,
                                color = Color(0xFF9A3412),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(designTheme?.cardMarginDp?.dp ?: 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = designTheme?.contentWidthDp?.dp ?: 820.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val heroImage = activeUrlDoc.articleImages.firstOrNull { imageUrl ->
                        val clean = imageUrl.trim()
                        com.example.util.CdnConfigManager.isManagedCdnUrl(clean)
                    }?.takeIf { !isSyllabusContent }
                    if (!heroImage.isNullOrBlank()) {
                        AppFhdImage(
                            imageUrl = heroImage,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Fit,
                            preserveAspectRatio = true,
                            cacheBustKey = "web_url_hero_${activeUrlDoc.id}_${heroImage.hashCode()}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 240.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFFF8FAFC))
                        )
                    }

                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (displayLangSpec.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                    ) {
                        Card(
                            shape = RoundedCornerShape(designTheme?.borderRadiusDp?.dp ?: 20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = designTheme?.let {
                                    com.example.model.parseHexColor(it.contentBackgroundHex, CaPalette.CardWhite)
                                } ?: CaPalette.CardWhite
                            ),
                            border = BorderStroke(
                                (designTheme?.borderThicknessDp ?: 1f).dp,
                                designTheme?.let {
                                    com.example.model.parseHexColor(it.borderHex, CaPalette.SubtleGoldBorder)
                                } ?: CaPalette.SubtleGoldBorder
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = designTheme?.shadowIntensity?.dp ?: 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(designTheme?.cardPaddingDp?.dp ?: 20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (displayLangCode == "en") Color(0xFFE0E7FF) else Color(0xFFDCFCE7)
                                    ) {
                                        Text(
                                            text = when {
                                                displayLangCode == "en" -> "ENGLISH"
                                                isApprovedTranslation -> "${displayLangSpec.nativeLabel} • VERIFIED"
                                                else -> "${displayLangSpec.nativeLabel} • TRANSLATED"
                                            },
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (displayLangCode == "en") Color(0xFF3730A3) else Color(0xFF166534),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Text(
                                        text = listOfNotNull(
                                            sourceLabel.takeIf { !hideSourceAttribution && it.isNotBlank() },
                                            activeUrlDoc.authorName.takeIf { !hideSourceAttribution && it.isNotBlank() },
                                            activeUrlDoc.publishedDate.takeIf { it.isNotBlank() }
                                        ).joinToString(" • "),
                                        fontSize = 11.5.sp,
                                        color = CaPalette.InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = displayTitle,
                                    style = applyLanguageTypography(
                                        base = LocalTextStyle.current.copy(
                                            fontSize = (designTheme?.titleFontSizeSp ?: 20f).sp,
                                            fontWeight = designTheme?.titleFontWeight?.let { weight ->
                                                when {
                                                    weight >= 800 -> FontWeight.ExtraBold
                                                    weight >= 700 -> FontWeight.Bold
                                                    weight >= 600 -> FontWeight.SemiBold
                                                    else -> FontWeight.Medium
                                                }
                                            } ?: FontWeight.ExtraBold,
                                            fontFamily = designTheme?.titleFontFamily?.let { family ->
                                                if (family.contains("serif", ignoreCase = true) &&
                                                    !family.contains("sans", ignoreCase = true)
                                                ) FontFamily.Serif else FontFamily.SansSerif
                                            },
                                            color = designTheme?.let {
                                                com.example.model.parseHexColor(it.titleTextHex, CaPalette.InkPrimary)
                                            } ?: CaPalette.InkPrimary,
                                            lineHeight = ((designTheme?.titleFontSizeSp ?: 20f) * (designTheme?.titleLineHeightMultiplier ?: 1.4f)).sp,
                                            textAlign = designTheme?.headingAlignment?.let {
                                                when (it.uppercase()) {
                                                    "CENTER" -> TextAlign.Center
                                                    "END" -> TextAlign.End
                                                    else -> TextAlign.Start
                                                }
                                            } ?: TextAlign.Start,
                                            letterSpacing = (designTheme?.titleLetterSpacingSp ?: 0f).sp
                                        ),
                                        languageCode = displayLangCode
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            designTheme?.let {
                                                com.example.model.parseHexColor(it.titleBackgroundHex, Color.Transparent)
                                            } ?: Color.Transparent,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(8.dp)
                                        .testTag("web_url_reader_title")
                                )

                                if (displaySummary.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = designTheme?.let {
                                            com.example.model.parseHexColor(it.importantBackgroundHex, CaPalette.WarmSurface)
                                        } ?: CaPalette.WarmSurface,
                                        border = BorderStroke(
                                            (designTheme?.borderThicknessDp ?: 0.8f).dp,
                                            designTheme?.let {
                                                com.example.model.parseHexColor(it.borderHex, CaPalette.SubtleGoldBorder)
                                            } ?: CaPalette.SubtleGoldBorder
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = displaySummary,
                                            style = applyLanguageTypography(
                                                base = LocalTextStyle.current.copy(
                                                    fontSize = 14.5.sp,
                                                    fontWeight = designTheme?.bodyFontWeight?.let { weight ->
                                                        when {
                                                            weight >= 800 -> FontWeight.ExtraBold
                                                            weight >= 700 -> FontWeight.Bold
                                                            weight >= 600 -> FontWeight.SemiBold
                                                            weight >= 500 -> FontWeight.Medium
                                                            else -> FontWeight.Normal
                                                        }
                                                    } ?: FontWeight.Medium,
                                                    color = designTheme?.let {
                                                        com.example.model.parseHexColor(it.secondaryTextHex, CaPalette.InkSecondary)
                                                    } ?: CaPalette.InkSecondary,
                                                    lineHeight = ((designTheme?.bodyFontSizeSp ?: 14.5f) * (designTheme?.bodyLineHeightMultiplier ?: 1.5f)).sp,
                                                    textAlign = designTheme?.textAlignment?.let {
                                                        when (it.uppercase()) {
                                                            "CENTER" -> TextAlign.Center
                                                            "END" -> TextAlign.End
                                                            "JUSTIFY" -> TextAlign.Justify
                                                            else -> TextAlign.Start
                                                        }
                                                    } ?: TextAlign.Start,
                                                    letterSpacing = (designTheme?.bodyLetterSpacingSp ?: 0f).sp
                                                ),
                                                languageCode = displayLangCode
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(designTheme?.cardPaddingDp?.dp ?: 12.dp)
                                                .testTag("web_url_reader_summary")
                                        )
                                    }
                                }

                                HorizontalDivider(
                                    color = designTheme?.let {
                                        com.example.model.parseHexColor(it.borderHex, Color(0xFFE2E8F0))
                                    } ?: Color(0xFFE2E8F0)
                                )

                                when {
                                    isFetchingBody && displayContent.isBlank() -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 18.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            com.example.ui.components.PremiumRainbowLoader(
                                                size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                                customDiameter = 22.dp,
                                                showHaloBackdrop = false,
                                                contentDesc = "Preparing formatted article",
                                                testTag = "web_article_loading_spinner"
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text("Preparing formatted article inside app...", fontSize = 13.sp, color = CaPalette.InkMuted)
                                        }
                                    }
                                    displayContent.isNotBlank() -> {
                                        val gateCaArticle = isCurrentAffairsContent &&
                                            !isAdminViewingArticle &&
                                            com.example.ui.components.CurrentAffairsPaywallHelper.shouldGateArticle(
                                                isVip = isVipForApp,
                                                fullContent = displayContent
                                            )
                                        val visibleContent = if (gateCaArticle) {
                                            com.example.ui.components.CurrentAffairsPaywallHelper.buildPreviewContent(displayContent)
                                        } else {
                                            displayContent
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxWidth().testTag("web_url_reader_body"),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            RichFormattedText(
                                                rawText = visibleContent,
                                                baseColor = designTheme?.let {
                                                    com.example.model.parseHexColor(it.primaryTextHex, CaPalette.InkPrimary)
                                                } ?: CaPalette.InkPrimary,
                                                languageCode = displayLangCode,
                                                designTheme = designTheme
                                            )
                                            if (gateCaArticle) {
                                                com.example.ui.components.VipUnlockFullArticleCard(
                                                    onUnlockClick = onNavigateToSubscription
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = fetchNotice?.takeIf { it.isNotBlank() }
                                                    ?: "Full formatted article body will appear here as soon as the source page loads.",
                                                fontSize = 13.sp,
                                                color = CaPalette.InkMuted,
                                                lineHeight = 19.sp
                                            )
                                            TextButton(
                                                onClick = {
                                                    scope.launch {
                                                        isFetchingBody = true
                                                        val res = UrlArticleContentEngine.fetchOriginalArticleIfNeeded(
                                                            context = context,
                                                            rawUrl = targetUrl,
                                                            forceRefresh = true
                                                        )
                                                        isFetchingBody = false
                                                        res.onSuccess { snap ->
                                                            if (snap.markdownContent.isNotBlank()) {
                                                                val updatedDoc = activeUrlDoc.copy(
                                                                    content = snap.markdownContent,
                                                                    summary = activeUrlDoc.summary.ifBlank { snap.summary },
                                                                    articleImages = (activeUrlDoc.articleImages + snap.imageUrls).distinct(),
                                                                    sourceContentHash = snap.contentHash,
                                                                    fetchedAt = snap.fetchedAt,
                                                                    updatedAt = System.currentTimeMillis()
                                                                )
                                                                localFetchedDocsById = localFetchedDocsById + (updatedDoc.id to updatedDoc)
                                                            }
                                                        }.onFailure { err -> fetchNotice = err.message }
                                                    }
                                                }
                                            ) {
                                                Text("Retry Loading Article Body", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }



                                if (activeSubLinkDoc != null && rootUrlDoc != null) {
                                    val parentSubLinkForNested = if (isSyllabusContent && activeSubLinkDoc.parentSubLinkDepth >= 2 && activeSubLinkDoc.discoveredFromUrl.isNotBlank()) {
                                        childSubLinks.firstOrNull {
                                            it.url.equals(activeSubLinkDoc.discoveredFromUrl, ignoreCase = true) ||
                                                it.normalizedUrl.equals(activeSubLinkDoc.discoveredFromUrl, ignoreCase = true)
                                        }
                                    } else null
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFE0F2FE),
                                        border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                                        modifier = Modifier.fillMaxWidth().testTag("web_url_reader_back_to_parent")
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = if (isSyllabusContent && activeSubLinkDoc.parentSubLinkDepth >= 2) {
                                                        "Nested sub-link (Depth ${activeSubLinkDoc.parentSubLinkDepth}) of: ${activeSubLinkDoc.discoveredFromTitle.ifBlank { rootUrlDoc.title }}"
                                                    } else {
                                                        "Viewing sub-link of: ${rootUrlDoc.title}"
                                                    },
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color(0xFF0C4A6E),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                                )
                                                TextButton(
                                                    onClick = { activeSubLinkId = null },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text("← Main Article", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0369A1))
                                                }
                                            }
                                            if (parentSubLinkForNested != null) {
                                                TextButton(
                                                    onClick = { activeSubLinkId = parentSubLinkForNested.id },
                                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                                    modifier = Modifier.heightIn(min = 28.dp)
                                                ) {
                                                    Text(
                                                        text = "↑ Parent: ${parentSubLinkForNested.title.ifBlank { parentSubLinkForNested.sourceHost }}",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF0284C7),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (childSubLinks.isNotEmpty()) {
                                    val directCount = childSubLinks.count { it.parentSubLinkDepth <= 1 }
                                    val nestedCount = childSubLinks.count { it.parentSubLinkDepth >= 2 }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF8FAFC),
                                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                        modifier = Modifier.fillMaxWidth().testTag("web_url_reader_sublinks_section")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (isSyllabusContent && nestedCount > 0) {
                                                        "INHERITED & RELATED SUB-LINKS ($directCount direct • $nestedCount nested)"
                                                    } else {
                                                        "RELATED SUB-ARTICLES IN THIS PAGE (${childSubLinks.size})"
                                                    },
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    letterSpacing = 0.6.sp,
                                                    color = Color(0xFF0369A1),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (activeSubLinkId != null) {
                                                    TextButton(
                                                        onClick = { activeSubLinkId = null },
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                    ) {
                                                        Text("Main Theory", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0284C7))
                                                    }
                                                }
                                            }
                                            childSubLinks.forEach { child ->
                                                val isSelected = activeSubLinkId == child.id
                                                val isNested = isSyllabusContent && child.parentSubLinkDepth >= 2
                                                val childTitle = if (displayLangCode != "en" &&
                                                    child.isTranslationApproved(displayLangCode) &&
                                                    !child.localizedTitles[displayLangCode].isNullOrBlank()
                                                ) {
                                                    child.localizedTitles[displayLangCode]!!
                                                } else {
                                                    child.title.ifBlank { child.sourceHost }
                                                }
                                                val childSummary = if (displayLangCode != "en" &&
                                                    child.isTranslationApproved(displayLangCode) &&
                                                    !child.localizedSummaries[displayLangCode].isNullOrBlank()
                                                ) {
                                                    child.localizedSummaries[displayLangCode]!!
                                                } else {
                                                    child.summary
                                                }
                                                Surface(
                                                    onClick = { activeSubLinkId = child.id },
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = if (isSelected) Color(0xFFE0F2FE) else Color.White,
                                                    border = BorderStroke(
                                                        if (isSelected) 1.5.dp else 1.dp,
                                                        if (isSelected) Color(0xFF0284C7) else if (isNested) Color(0xFFDDD6FE) else Color(0xFFE2E8F0)
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = if (isNested) 16.dp else 0.dp)
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        if (isSyllabusContent) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(4.dp),
                                                                    color = if (isNested) Color(0xFFEDE9FE) else Color(0xFFE0F2FE)
                                                                ) {
                                                                    Text(
                                                                        text = if (isNested) "NESTED • D${child.parentSubLinkDepth}" else "SUB-LINK",
                                                                        fontSize = 8.5.sp,
                                                                        fontWeight = FontWeight.ExtraBold,
                                                                        color = if (isNested) Color(0xFF6D28D9) else Color(0xFF0369A1),
                                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                                    )
                                                                }
                                                                if (isNested && child.discoveredFromTitle.isNotBlank()) {
                                                                    Text(
                                                                        text = "From: ${child.discoveredFromTitle}",
                                                                        fontSize = 9.5.sp,
                                                                        color = Color(0xFF64748B),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Text(
                                                            text = childTitle,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isSelected) Color(0xFF0C4A6E) else Color(0xFF0F172A),
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (childSummary.isNotBlank()) {
                                                            Text(
                                                                text = childSummary,
                                                                fontSize = 11.sp,
                                                                color = Color(0xFF64748B),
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

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    if (showVoiceSettingsSheet) {
        com.example.ui.screens.voice.VoiceStudioSettingsSheet(
            settings = voiceSettings,
            availableVoices = voicePlaybackState.availableVoices,
            secondaryLanguageCode = voicePlaybackState.secondaryLanguageCode,
            secondaryLanguageName = voicePlaybackState.secondaryLanguageName,
            onUpdateSettings = { VoiceLearningManager.updateSettings(context, it) },
            onSelectVoice = { lang, name -> VoiceLearningManager.selectVoiceForLanguage(context, lang, name) },
            onPreviewVoice = { lang, name -> VoiceLearningManager.previewVoice(context, name, lang) },
            onDismiss = { showVoiceSettingsSheet = false }
        )
    }
}
