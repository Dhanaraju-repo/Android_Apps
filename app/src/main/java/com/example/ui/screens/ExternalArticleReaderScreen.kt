package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.CurrentAffair
import com.example.model.SupportedLanguageCatalog
import com.example.model.TranslationWorkflowStatus
import com.example.ui.components.AppFhdImage
import com.example.ui.components.InstantLanguageSwitcher
import com.example.ui.components.LightStatusBarIcons
import com.example.ui.theme.applyLanguageTypography
import com.example.util.ArticleFormatter
import com.example.util.ExternalArticleUtils
import com.example.util.MultilingualExamManager
import com.example.util.TenantAuthManager
import com.example.util.UrlArticleContentEngine
import com.example.voice.VoiceLearningManager
import com.example.voice.model.VoiceModuleType
import kotlinx.coroutines.launch

/**
 * Clean native External Article Reader with Unified 2-Language Switcher (English [default]
 * and the Exam App's official secondary language) and strict Admin translation approval + visibility gates.
 * Renders extracted formatted article content directly inside the app with headings, lists, links, images,
 * and source attribution.
 */
@Composable
fun ExternalArticleReaderScreen(
    article: CurrentAffair,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenRelatedArticle: ((CurrentAffair) -> Unit)? = null,
    onNavigateToSubscription: () -> Unit = {}
) {
    LightStatusBarIcons()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId
    val userProfile by SampleData.userProfileState
    val isVipUser = remember(
        activeAppId,
        userProfile.isProSubscribed,
        userProfile.isSubscriptionCancelled,
        userProfile.expiresAt,
        userProfile.firebaseUid,
        userProfile.targetAppId
    ) { SampleData.hasPremiumEntitlementForApp(activeAppId) }

    val visibilityConfig by MultilingualExamManager.visibilityConfig.collectAsState()
    val scrollState = rememberScrollState()

    var pendingScrollRatio by remember(article.id) { mutableStateOf<Float?>(null) }

    val storeArticle by remember(article.id) {
        derivedStateOf {
            SampleData.currentAffairsState.find { it.id == article.id }
        }
    }
    var localFetchedOverride by remember(article.id) { mutableStateOf<CurrentAffair?>(null) }
    var activeSubLinkDoc by remember(article.id) { mutableStateOf<com.example.model.WebUrlContentModel?>(null) }
    val childSubLinks = remember(article.id, activeAppId, SampleData.webUrlContentsState.size, SampleData.subjectUpdateRevision.intValue) {
        SampleData.getChildSubLinksForParent(
            appId = activeAppId.ifBlank { article.appId },
            parentUrlId = article.id,
            includeUnpublished = false
        )
    }
    val liveArticle = when {
        localFetchedOverride != null && storeArticle != null ->
            if (localFetchedOverride!!.updatedAt >= storeArticle!!.updatedAt) localFetchedOverride!! else storeArticle!!
        localFetchedOverride != null -> localFetchedOverride!!
        storeArticle != null -> storeArticle!!
        else -> article
    }

    val targetUrl = remember(liveArticle.id, liveArticle.externalUrl, liveArticle.sourceUrl) {
        liveArticle.externalUrl.ifBlank { liveArticle.sourceUrl.orEmpty() }.trim()
    }
    var isFetchingBody by remember(liveArticle.id) { mutableStateOf(false) }
    var fetchBodyError by remember(liveArticle.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(liveArticle.id, targetUrl) {
        if (liveArticle.content.isBlank() && ExternalArticleUtils.isValidHttpUrl(targetUrl)) {
            isFetchingBody = true
            fetchBodyError = null
            val res = UrlArticleContentEngine.fetchOriginalArticleIfNeeded(
                context = context,
                rawUrl = targetUrl,
                existingContent = liveArticle.content,
                existingTitle = liveArticle.title,
                existingSummary = liveArticle.summary,
                existingImages = liveArticle.articleImages,
                existingHash = liveArticle.sourceContentHash
            )
            isFetchingBody = false
            res.onSuccess { snap ->
                if (snap.markdownContent.isNotBlank() || snap.summary.isNotBlank() || snap.imageUrls.isNotEmpty()) {
                    val updated = liveArticle.copy(
                        title = liveArticle.title.ifBlank { snap.title },
                        summary = liveArticle.summary.ifBlank { snap.summary },
                        content = liveArticle.content.ifBlank { snap.markdownContent },
                        imageUrl = liveArticle.imageUrl ?: snap.imageUrls.firstOrNull(),
                        articleImages = (liveArticle.articleImages + snap.imageUrls).distinct(),
                        sourceWebsiteName = liveArticle.sourceWebsiteName.ifBlank { snap.sourceWebsiteName },
                        sourceContentHash = snap.contentHash.ifBlank { liveArticle.sourceContentHash },
                        fetchedAt = snap.fetchedAt,
                        updatedAt = System.currentTimeMillis(),
                        isPartialExtraction = snap.isPartialExtraction || liveArticle.isPartialExtraction,
                        extractionWarning = snap.extractionWarning.ifBlank { liveArticle.extractionWarning }
                    )
                    localFetchedOverride = updated
                    if (SampleData.currentAffairsState.any { it.id == updated.id }) {
                        SampleData.upsertCurrentAffairLocalOnly(updated)
                    }
                }
            }.onFailure { err ->
                fetchBodyError = err.message
            }
        }
    }

    val effectiveAppId = TenantAuthManager.normalizeInternalAppId(
        activeAppId.ifBlank { liveArticle.appId.ifBlank { "APPSC_GROUP_2" } }
    ).ifBlank { "APPSC_GROUP_2" }
    val readerLanguages = remember(effectiveAppId, visibilityConfig) {
        MultilingualExamManager.getReaderLanguagesForExam(effectiveAppId, respectStudentVisibility = true)
    }
    val approvedLanguages = remember(liveArticle, readerLanguages, effectiveAppId, visibilityConfig) {
        readerLanguages.filter { lang ->
            lang.code == "en" || (
                liveArticle.isTranslationApproved(lang.code) &&
                    MultilingualExamManager.isLanguageVisibleForStudent(effectiveAppId, lang.code) &&
                    liveArticle.hasLocalizedText(lang.code) &&
                    (liveArticle.content.isBlank() || !liveArticle.localizedContents[lang.code].isNullOrBlank())
                )
        }
    }
    val availableLanguages = approvedLanguages
    val globalSelectedLang by MultilingualExamManager.selectedLanguageCode.collectAsState()
    var selectedLangCode by remember(liveArticle.id, effectiveAppId) {
        val persisted = MultilingualExamManager.getPreferredArticleLanguage(context, effectiveAppId)
        val initial = when {
            availableLanguages.any { it.code.equals(persisted, ignoreCase = true) } -> persisted
            availableLanguages.any { it.code.equals(globalSelectedLang, ignoreCase = true) } -> globalSelectedLang
            else -> "en"
        }
        mutableStateOf(initial)
    }
    LaunchedEffect(availableLanguages) {
        if (availableLanguages.none { it.code.equals(selectedLangCode, ignoreCase = true) }) {
            selectedLangCode = "en"
        }
    }

    val isApprovedForSelected = remember(liveArticle, selectedLangCode, effectiveAppId, visibilityConfig) {
        selectedLangCode != "en" &&
            liveArticle.isTranslationApproved(selectedLangCode) &&
            MultilingualExamManager.isLanguageVisibleForStudent(effectiveAppId, selectedLangCode) &&
            liveArticle.hasLocalizedText(selectedLangCode) &&
            (liveArticle.content.isBlank() || !liveArticle.localizedContents[selectedLangCode].isNullOrBlank())
    }
    val displayLangCode = if (selectedLangCode != "en" && isApprovedForSelected) selectedLangCode else "en"
    LaunchedEffect(displayLangCode, pendingScrollRatio) {
        val ratio = pendingScrollRatio
        if (ratio != null) {
            kotlinx.coroutines.delay(40L)
            if (scrollState.maxValue > 0) {
                scrollState.scrollTo((ratio * scrollState.maxValue).toInt().coerceIn(0, scrollState.maxValue))
            }
            pendingScrollRatio = null
        }
    }
    val isApprovedTranslation = remember(liveArticle, displayLangCode) {
        displayLangCode == "en" || liveArticle.isTranslationApproved(displayLangCode)
    }
    val displayTitle = remember(liveArticle, displayLangCode) {
        if (displayLangCode != "en" && liveArticle.localizedTitles[displayLangCode]?.isNotBlank() == true) {
            liveArticle.localizedTitles[displayLangCode]!!
        } else {
            liveArticle.title
        }
    }
    val displaySubtitle = remember(liveArticle, displayLangCode) {
        liveArticle.resolveLocalizedSubtitle(displayLangCode)
    }
    val displaySummary = remember(liveArticle, displayLangCode) {
        if (displayLangCode != "en" && liveArticle.localizedSummaries[displayLangCode]?.isNotBlank() == true) {
            liveArticle.localizedSummaries[displayLangCode]!!
        } else {
            liveArticle.summary
        }
    }
    val displayContent = remember(liveArticle, displayLangCode) {
        val localizedContent = if (displayLangCode != "en" && liveArticle.localizedContents[displayLangCode]?.isNotBlank() == true) {
            liveArticle.localizedContents[displayLangCode]!!
        } else {
            liveArticle.content
        }
        ArticleFormatter.formatForArticleDisplay(localizedContent)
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
    val displayLangSpec = remember(displayLangCode) {
        SupportedLanguageCatalog.findByCode(displayLangCode)
    }
    val heroImage = remember(liveArticle.imageUrl, liveArticle.articleImages) {
        liveArticle.imageUrl?.takeIf { it.isNotBlank() }
            ?: liveArticle.articleImages.firstOrNull { it.isNotBlank() }
    }
    val inlineImageItems = remember(liveArticle, heroImage) {
        liveArticle.resolveImageItems().filter { it.url.isNotBlank() && it.url != heroImage }
    }
    val relatedArticles = remember(liveArticle.id, liveArticle.category, SampleData.currentAffairsState.size, effectiveAppId) {
        SampleData.currentAffairsState
            .asSequence()
            .filter { cand ->
                cand.id != liveArticle.id &&
                    !cand.isArchived &&
                    (cand.status.equals("PUBLISHED", ignoreCase = true) || cand.status.isBlank()) &&
                    (cand.appId.isBlank() || cand.appId == effectiveAppId || cand.mappedAppIds.contains(effectiveAppId))
            }
            .sortedByDescending { cand ->
                var score = 0
                if (cand.category.equals(liveArticle.category, ignoreCase = true)) score += 3
                if (cand.isFeatured) score += 1
                score
            }
            .take(4)
            .toList()
    }

    BackHandler {
        if (activeSubLinkDoc != null) {
            activeSubLinkDoc = null
        } else {
            onBack()
        }
    }

    Scaffold(
        containerColor = CaPalette.IvoryBg,
        topBar = {
            CaFullScreenTopBar(
                title = displayTitle,
                eyebrow = "ARTICLE",
                onBack = onBack,
                onHome = onHome,
                testTagPrefix = "ca_external_reader",
                headerTheme = com.example.ui.components.PremiumHeaderThemes.ExternalArticleReader,
                trailingAction = {
                    if (availableLanguages.size > 1) {
                        InstantLanguageSwitcher(
                            supportedLanguages = availableLanguages,
                            selectedLanguageCode = selectedLangCode,
                            accentColor = Color(0xFF3730A3),
                            compact = true,
                            showContainer = false,
                            onLanguageSelected = { newCode ->
                                if (!newCode.equals(selectedLangCode, ignoreCase = true)) {
                                    pendingScrollRatio = if (scrollState.maxValue > 0) {
                                        scrollState.value.toFloat() / scrollState.maxValue.toFloat()
                                    } else {
                                        null
                                    }
                                    selectedLangCode = newCode
                                    MultilingualExamManager.setPreferredArticleLanguage(context, newCode, effectiveAppId)
                                }
                            },
                            modifier = Modifier
                                .widthIn(max = 138.dp)
                                .testTag("ca_external_language_switcher")
                        )
                    }
                    IconButton(
                        onClick = {
                            VoiceLearningManager.ensureInitialized(context)
                            VoiceLearningManager.speakSingleEphemeral(
                                context = context,
                                module = VoiceModuleType.AUDIO_LESSONS,
                                title = displayTitle,
                                subtitle = liveArticle.category,
                                text = speechArticleText,
                                languageCode = displayLangCode,
                                highlightEnabled = true
                            )
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ca_external_reader_listen_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Headphones,
                            contentDescription = "Listen to article",
                            tint = Color(0xFF7C3AED)
                        )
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
                .testTag("ca_external_reader_container")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (availableLanguages.size <= 1 && readerLanguages.size > 1) {
                        val pendingLang = readerLanguages.firstOrNull { it.code != "en" }
                        if (pendingLang != null && MultilingualExamManager.isLanguageVisibleForStudent(effectiveAppId, pendingLang.code)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFFEF9C3),
                                border = BorderStroke(1.dp, Color(0xFFFDE047)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (liveArticle.resolvedTranslationStatus(pendingLang.code) == TranslationWorkflowStatus.INCOMPLETE) {
                                        "${pendingLang.englishName} translation is incomplete. Showing English until all article fields are translated and approved."
                                    } else {
                                        "${pendingLang.englishName} translation pending Admin approval • Showing English"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF854D0E),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                }

                if (liveArticle.isPartialExtraction || !fetchBodyError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFF7ED),
                        border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = liveArticle.extractionWarning.ifBlank {
                                fetchBodyError ?: "Partial article extraction detected. Open original link for complete page."
                            },
                            fontSize = 11.sp,
                            color = Color(0xFF9A3412),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!heroImage.isNullOrBlank()) {
                        AppFhdImage(
                            imageUrl = heroImage,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Fit,
                            preserveAspectRatio = true,
                            cacheBustKey = "ext_art_${liveArticle.id}_${heroImage.hashCode()}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 240.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFF8FAFC))
                        )
                    }

                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (displayLangSpec.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                    ) {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = CaPalette.CardWhite),
                            border = BorderStroke(1.dp, CaPalette.SubtleGoldBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_external_article_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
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
                                                displayLangCode == "en" -> "ENGLISH • PUBLISHED"
                                                isApprovedTranslation -> "${displayLangSpec.nativeLabel} • VERIFIED"
                                                else -> "${displayLangSpec.nativeLabel} • TRANSLATED"
                                            },
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (displayLangCode == "en") Color(0xFF3730A3) else Color(0xFF166534),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    if (liveArticle.publishedDate.isNotBlank()) {
                                        Text(
                                            text = liveArticle.publishedDate,
                                            fontSize = 11.5.sp,
                                            color = CaPalette.InkMuted
                                        )
                                    }
                                }

                                Text(
                                    text = displayTitle,
                                    style = applyLanguageTypography(
                                        base = LocalTextStyle.current.copy(
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = CaPalette.InkPrimary,
                                            lineHeight = 27.sp,
                                            textAlign = TextAlign.Start
                                        ),
                                        languageCode = displayLangCode
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ca_external_article_title")
                                )

                                if (displaySubtitle.isNotBlank()) {
                                    Text(
                                        text = displaySubtitle,
                                        style = applyLanguageTypography(
                                            base = LocalTextStyle.current.copy(
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = CaPalette.InkSecondary,
                                                lineHeight = 21.sp,
                                                textAlign = TextAlign.Start
                                            ),
                                            languageCode = displayLangCode
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("ca_external_article_subtitle")
                                    )
                                }

                                val metaLine = buildList {
                                    if (liveArticle.authorName.isNotBlank()) add("By ${liveArticle.authorName}")
                                    add("${liveArticle.readTimeMinutes.coerceAtLeast(1)} min read")
                                }.joinToString(" • ")
                                Text(
                                    text = metaLine,
                                    fontSize = 11.5.sp,
                                    color = CaPalette.InkMuted
                                )

                                if (displaySummary.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = CaPalette.WarmSurface,
                                        border = BorderStroke(0.8.dp, CaPalette.SubtleGoldBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = displaySummary,
                                            style = applyLanguageTypography(
                                                base = LocalTextStyle.current.copy(
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = CaPalette.InkSecondary,
                                                    lineHeight = 22.sp,
                                                    textAlign = TextAlign.Start
                                                ),
                                                languageCode = displayLangCode
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp)
                                                .testTag("ca_external_article_summary")
                                        )
                                    }
                                }

                                if (isFetchingBody && displayContent.isBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        com.example.ui.components.PremiumRainbowLoader(
                                            size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                            customDiameter = 20.dp,
                                            showHaloBackdrop = false,
                                            contentDesc = "Loading full article",
                                            testTag = "external_article_loading_spinner"
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Loading full article inside app...", fontSize = 12.5.sp, color = CaPalette.InkMuted)
                                    }
                                } else if (displayContent.isNotBlank()) {
                                    val shouldGateFullArticle = com.example.ui.components.CurrentAffairsPaywallHelper.shouldGateArticle(
                                        isVip = isVipUser,
                                        fullContent = displayContent
                                    )
                                    val shownContent = if (shouldGateFullArticle) {
                                        com.example.ui.components.CurrentAffairsPaywallHelper.buildPreviewContent(displayContent)
                                    } else {
                                        displayContent
                                    }
                                    HorizontalDivider(color = Color(0xFFE2E8F0))
                                    Column(
                                        modifier = Modifier.fillMaxWidth().testTag("ca_external_article_body"),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        RichFormattedText(
                                            rawText = shownContent,
                                            baseColor = CaPalette.InkPrimary,
                                            languageCode = displayLangCode
                                        )
                                        if (shouldGateFullArticle) {
                                            com.example.ui.components.VipUnlockFullArticleCard(
                                                onUnlockClick = onNavigateToSubscription
                                            )
                                        }
                                    }
                                } else if (!fetchBodyError.isNullOrBlank()) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                isFetchingBody = true
                                                fetchBodyError = null
                                                val res = UrlArticleContentEngine.fetchOriginalArticleIfNeeded(
                                                    context = context,
                                                    rawUrl = targetUrl,
                                                    forceRefresh = true
                                                )
                                                isFetchingBody = false
                                                res.onSuccess { snap ->
                                                    if (snap.markdownContent.isNotBlank()) {
                                                        localFetchedOverride = liveArticle.copy(
                                                            content = snap.markdownContent,
                                                            summary = liveArticle.summary.ifBlank { snap.summary },
                                                            articleImages = (liveArticle.articleImages + snap.imageUrls).distinct(),
                                                            sourceContentHash = snap.contentHash,
                                                            fetchedAt = snap.fetchedAt
                                                        )
                                                    }
                                                }.onFailure { err -> fetchBodyError = err.message }
                                            }
                                        }
                                    ) {
                                        Text("Retry Loading Full Article", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }



                    // Inline Editorial Images Gallery with Localized Captions
                    if (inlineImageItems.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_external_inline_images_section"),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            inlineImageItems.forEachIndexed { idx, imgItem ->
                                val localizedCap = liveArticle.resolveLocalizedCaption(imgItem, displayLangCode)
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = CaPalette.CardWhite,
                                    border = BorderStroke(1.dp, CaPalette.SubtleGoldBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AppFhdImage(
                                            imageUrl = imgItem.url,
                                            contentDescription = imgItem.altText.ifBlank { localizedCap.ifBlank { "Article image ${idx + 1}" } },
                                            contentScale = ContentScale.Fit,
                                            preserveAspectRatio = true,
                                            cacheBustKey = "ext_inline_${liveArticle.id}_${imgItem.id}_${imgItem.url.hashCode()}",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 140.dp, max = 260.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFFF8FAFC))
                                        )
                                        if (localizedCap.isNotBlank()) {
                                            Text(
                                                text = localizedCap,
                                                style = applyLanguageTypography(
                                                    base = LocalTextStyle.current.copy(
                                                        fontSize = 12.sp,
                                                        fontStyle = FontStyle.Italic,
                                                        color = CaPalette.InkSecondary,
                                                        lineHeight = 17.sp
                                                    ),
                                                    languageCode = displayLangCode
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }


                    // Related Sub-Articles belonging to this Main URL (open inline inside parent viewing experience)
                    if (childSubLinks.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF0F9FF),
                            border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                            modifier = Modifier.fillMaxWidth().testTag("ca_external_sublinks_section")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "RELATED SUB-ARTICLES IN THIS PAGE (${childSubLinks.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.7.sp,
                                    color = Color(0xFF0369A1)
                                )
                                if (activeSubLinkDoc != null) {
                                    TextButton(
                                        onClick = { activeSubLinkDoc = null },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("← Back to Main Article: ${liveArticle.title}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    val sub = activeSubLinkDoc!!
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White,
                                        border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(sub.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                            if (sub.summary.isNotBlank()) {
                                                Text(sub.summary, fontSize = 12.5.sp, color = Color(0xFF475569))
                                            }
                                            if (sub.content.isNotBlank()) {
                                                val subUseTranslated = displayLangCode != "en" &&
                                                    sub.isTranslationApproved(displayLangCode) &&
                                                    !sub.localizedContents[displayLangCode].isNullOrBlank()
                                                val subBody = if (subUseTranslated) {
                                                    sub.localizedContents[displayLangCode]!!
                                                } else {
                                                    sub.content
                                                }
                                                val formattedSubBody = ArticleFormatter.formatForArticleDisplay(subBody)
                                                val gateSub = com.example.ui.components.CurrentAffairsPaywallHelper.shouldGateArticle(
                                                    isVip = isVipUser,
                                                    fullContent = formattedSubBody
                                                )
                                                RichFormattedText(
                                                    rawText = if (gateSub) {
                                                        com.example.ui.components.CurrentAffairsPaywallHelper.buildPreviewContent(formattedSubBody)
                                                    } else {
                                                        formattedSubBody
                                                    },
                                                    baseColor = CaPalette.InkPrimary,
                                                    languageCode = if (subUseTranslated) displayLangCode else "en"
                                                )
                                                if (gateSub) {
                                                    com.example.ui.components.VipUnlockFullArticleCard(
                                                        onUnlockClick = onNavigateToSubscription
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                childSubLinks.forEach { child ->
                                    val isSelected = activeSubLinkDoc?.id == child.id
                                    Surface(
                                        onClick = { activeSubLinkDoc = child },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) Color(0xFFE0F2FE) else Color.White,
                                        border = BorderStroke(
                                            if (isSelected) 1.5.dp else 1.dp,
                                            if (isSelected) Color(0xFF0284C7) else Color(0xFFE2E8F0)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            Text(
                                                text = child.title.ifBlank { child.sourceHost },
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color(0xFF0C4A6E) else Color(0xFF0F172A)
                                            )
                                            if (child.summary.isNotBlank()) {
                                                Text(
                                                    text = child.summary,
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF64748B),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Related Articles Section
                    if (relatedArticles.isNotEmpty() && onOpenRelatedArticle != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ca_external_related_section"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "RELATED ARTICLES",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp,
                                color = CaPalette.EmeraldDeep
                            )
                            relatedArticles.forEachIndexed { idx, rel ->
                                CaArticleRowCard(
                                    article = rel,
                                    onClick = { onOpenRelatedArticle(rel) },
                                    modifier = Modifier.testTag("ca_external_related_article_$idx")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}
