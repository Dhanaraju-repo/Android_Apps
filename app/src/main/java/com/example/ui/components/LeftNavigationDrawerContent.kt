package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import com.example.util.UnicodeFontStudioConfig
import com.example.voice.model.VoiceModuleType
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.SampleData
import com.example.db.AppDatabase
import com.example.model.*
import com.example.repository.AppRepository
import com.example.util.AppProfilePictureManager
import com.example.util.GamificationManager
import com.example.util.LegalDocumentCatalogHelper
import com.example.util.OfflineSyncManager
import com.example.ui.theme.LuxuriousGold

fun getContentScaleByName(scaleType: String?): ContentScale {
    return when (scaleType?.lowercase()) {
        "crop" -> ContentScale.Crop
        "fit" -> ContentScale.Fit
        "fillbounds" -> ContentScale.FillBounds
        "fillwidth" -> ContentScale.FillWidth
        "inside" -> ContentScale.Inside
        else -> ContentScale.Crop
    }
}

fun getFontWeightByName(weightName: String?): FontWeight {
    return when (weightName?.lowercase()) {
        "light" -> FontWeight.Light
        "normal" -> FontWeight.Normal
        "medium" -> FontWeight.Medium
        "semibold" -> FontWeight.SemiBold
        "bold" -> FontWeight.Bold
        "extrabold" -> FontWeight.ExtraBold
        "black" -> FontWeight.Black
        else -> FontWeight.Bold
    }
}

fun getFontFamilyByName(fontName: String?): FontFamily {
    return when (fontName?.lowercase()?.trim()) {
        "serif" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        "cursive" -> FontFamily.Cursive
        "sans-serif", "sansserif" -> FontFamily.SansSerif
        else -> FontFamily.Default
    }
}

@Composable
fun LeftNavigationDrawerContent(
    drawerConfig: DrawerConfig = SampleData.drawerConfigState.value,
    userProfile: UserProfileModel = SampleData.userProfileState.value,
    isAdminLoggedIn: Boolean = false,
    isDarkMode: Boolean = false,
    isOpen: Boolean = true,
    onCloseDrawer: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToMockTestGenerator: () -> Unit,
    onNavigateToAvailableMockTests: () -> Unit,
    onNavigateToCurrentAffairs: () -> Unit,
    onNavigateToPerformance: () -> Unit,
    onNavigateToLeaderboard: () -> Unit,
    onNavigateToSpeedDuel: () -> Unit = {},
    onNavigateToOfflineManager: () -> Unit,
    onNavigateToSubscription: () -> Unit,
    onNavigateToFontStudio: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToPrivacySection: (String) -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToAdminPanel: () -> Unit,
    onShareApp: () -> Unit,
    onOpenDailyReminder: () -> Unit = {},
    onNavigateToAiMentor: () -> Unit = {},
    onNavigateToVoiceLearning: (VoiceModuleType, String?, String?) -> Unit = { _, _, _ -> },
    onNavigateToSavedQuestions: () -> Unit = {},
    onNavigateToAppSelection: () -> Unit = {},
    onReportIssue: () -> Unit = {},
    onNavigateToHelpSupport: () -> Unit = {}
) {
    val drawerBg = if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    val fontConfig by com.example.util.UnicodeFontStudioManager.config.collectAsState()

    val topCards = remember(drawerConfig.items) {
        drawerConfig.items.filter { it.sectionKey == "MAIN" && it.isVisible }.sortedBy { it.order }
    }
    val examHubHeader = remember(drawerConfig.sections) {
        drawerConfig.sections.find { it.sectionKey == "EXAM_HUB" && it.isVisible }
    }
    val examHubItems = remember(drawerConfig.items) {
        val raw = drawerConfig.items.filter {
            it.sectionKey == "EXAM_HUB" && it.isVisible && it.id != "previous_year_papers" && it.id != "pyq"
        }.toMutableList()
        val defaultExamHubItems = com.example.model.DrawerConfig().items
        if (raw.none { it.id == "bookmarks" }) {
            defaultExamHubItems.find { it.id == "bookmarks" }?.let { raw.add(it) }
        }
        if (raw.none { it.id == "performance_analytics" }) {
            defaultExamHubItems.find { it.id == "performance_analytics" }?.let { raw.add(it) }
        }
        raw.distinctBy { it.id }.sortedBy { it.order }
    }
    val examToolsHeader = remember(drawerConfig.sections) {
        drawerConfig.sections.find { it.sectionKey == "EXAM_TOOLS" && it.isVisible }
    }
    val examToolsItems = remember(drawerConfig.items) {
        drawerConfig.items.filter { it.sectionKey == "EXAM_TOOLS" && it.isVisible && it.id != "scientific_calculator" }
            .sortedBy { it.order }
    }
    val legalHeader = remember(drawerConfig.sections) {
        drawerConfig.sections.find { it.sectionKey == "LEGAL_SUPPORT" && it.isVisible }
    }
    val activeAppId by SampleData.currentActiveAppId
    val context = LocalContext.current
    val legalRepo = remember(activeAppId) {
        runCatching { AppRepository(AppDatabase.getDatabase(context), activeAppId) }.getOrNull()
    }
    val configuredLegalDocs = if (legalRepo != null) {
        legalRepo.allLegalDocuments.collectAsStateWithLifecycle(initialValue = emptyList()).value
    } else {
        emptyList()
    }
    val defaultLegalDocs = remember(activeAppId) { SampleData.getDefaultLegalDocs() }
    val approvedLegalDocs = remember(configuredLegalDocs, defaultLegalDocs, activeAppId) {
        LegalDocumentCatalogHelper.consolidateApprovedForApp(
            configuredDocs = configuredLegalDocs,
            defaultDocs = defaultLegalDocs,
            activeAppId = activeAppId
        )
    }
    val legalItems = remember(drawerConfig.items, approvedLegalDocs) {
        val baseConfigured = drawerConfig.items
            .filter {
                it.sectionKey == "LEGAL_SUPPORT" &&
                    it.isVisible &&
                    it.id != "legal_help_support" &&
                    it.id != "legal_help_center" &&
                    !it.title.trim().equals("Help & Support", ignoreCase = true) &&
                    !it.title.trim().equals("Help Center", ignoreCase = true)
            }
            .sortedBy { it.order }
        // Keep Terms & Conditions and top core drawer entries in their exact order,
        // then append all remaining distinct approved Legal Documents below Terms & Conditions.
        // Help Center is intentionally omitted; Contact Us is the single support entry.
        val existingIds = baseConfigured.mapTo(HashSet()) { it.id }
        val extraDocs = approvedLegalDocs
            .filter { doc ->
                val targetId = "legal_${doc.type.id}"
                targetId !in existingIds
            }
            .mapIndexed { idx, doc ->
                LegalDocumentCatalogHelper.toDrawerMenuItem(doc, orderIndex = 20 + idx)
            }
        val termsIdx = baseConfigured.indexOfFirst { it.id == "legal_terms_conditions" }
        if (termsIdx >= 0) {
            baseConfigured.subList(0, termsIdx + 1) +
                extraDocs +
                baseConfigured.subList(termsIdx + 1, baseConfigured.size)
        } else {
            baseConfigured + extraDocs
        }
    }
    val accountItems = remember(drawerConfig.items) {
        drawerConfig.items.filter { it.sectionKey == "ACCOUNT" && it.isVisible }
            .sortedBy { it.order }
    }
    val availableCount = SampleData.generatedMockTestsState.count {
        it.appId.isBlank() || it.appId == activeAppId
    }
    val appDefaultsMap by AppProfilePictureManager.appDefaultsMap.collectAsStateWithLifecycle()
    val effectiveProfileAvatarUrl = remember(userProfile, appDefaultsMap, activeAppId) {
        userProfile.resolveEffectiveProfileImageUrl(appDefaultsMap[activeAppId])
    }

    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .width(drawerConfig.drawerWidthDp.dp),
        color = drawerBg,
        shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val examHubOffset = topCards.size
            val examToolsOffset = examHubOffset + examHubItems.size
            val legalOffset = examToolsOffset + examToolsItems.size
            val accountOffset = legalOffset + legalItems.size

            // A. TOP CARDS (My Profile & Settings, Syllabus Home)
            items(
                count = topCards.size,
                key = { idx -> "main_${topCards[idx].id}" },
                contentType = { "drawer_card" }
            ) { idx ->
                val item = topCards[idx]
                if (item.id == "my_profile") {
                    val isSubActive = userProfile.isLoggedIn &&
                        !userProfile.isSubscriptionCancelled &&
                        (userProfile.isProSubscribed || userProfile.expiresAt > System.currentTimeMillis())
                    val resolvedItem = if (isSubActive) {
                        item.copy(
                            badgeText = "PRO ⭐",
                            badgeBgColorHex = 0xFFF59E0B,
                            badgeTextColorHex = 0xFFFFFFFF
                        )
                    } else {
                        item
                    }
                    val premiumModifier = if (isSubActive) {
                        Modifier.background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF10B981),
                                    Color(0xFF3B82F6),
                                    Color(0xFFF43F5E),
                                    Color(0xFFF97316),
                                    Color(0xFFA855F7),
                                    Color(0xFF14B8A6)
                                )
                            ),
                            RoundedCornerShape(item.cornerRadiusDp.dp)
                        ).padding(1.5.dp)
                    } else {
                        Modifier
                    }

                    Box(modifier = premiumModifier) {
                        ExactDrawerCardItem(
                            item = resolvedItem,
                            itemIndex = idx,
                            isDrawerOpen = isOpen,
                            isDarkMode = isDarkMode,
                            fontConfig = fontConfig,
                            customTitle = if (userProfile.isLoggedIn && userProfile.name.isNotBlank()) userProfile.name else "Settings",
                            customSubtitle = if (userProfile.isLoggedIn) {
                                if (isSubActive) "PRO Member • ${userProfile.email}" else userProfile.email
                            } else item.subtitle,
                            customAvatarUrl = effectiveProfileAvatarUrl,
                            onClick = onNavigateToProfile
                        )
                    }
                } else if (item.id == "syllabus_home") {
                    ExactDrawerCardItem(
                        item = item,
                        itemIndex = idx,
                        isDrawerOpen = isOpen,
                        isDarkMode = isDarkMode,
                        fontConfig = fontConfig,
                        onClick = onNavigateToHome
                    )
                } else {
                    ExactDrawerCardItem(
                        item = item,
                        itemIndex = idx,
                        isDrawerOpen = isOpen,
                        isDarkMode = isDarkMode,
                        fontConfig = fontConfig,
                        onClick = onCloseDrawer
                    )
                }
            }

            // B. EXAM HUB & PRACTICE SECTION
            if (examHubHeader != null) {
                item(key = "header_exam_hub", contentType = "drawer_header") {
                    val filteredScript = examHubHeader.scriptText?.takeIf {
                        !it.contains("Practice Makes Progress", ignoreCase = true)
                    }
                    ExactDrawerSectionHeader(
                        section = examHubHeader,
                        title = examHubHeader.title,
                        icon = getIconByName(examHubHeader.iconName, Icons.Default.MenuBook),
                        scriptText = filteredScript,
                        isDarkMode = isDarkMode,
                        fontConfig = fontConfig
                    )
                }
            }

            items(
                count = examHubItems.size,
                key = { idx -> "exam_${examHubItems[idx].id}" },
                contentType = { "drawer_card" }
            ) { idx ->
                val item = examHubItems[idx]
                val resolvedItem = when (item.id) {
                    "available_mock_tests" -> item.copy(badgeText = "$availableCount TESTS")
                    "state_leaderboard" -> item.copy(
                        title = "Leaderboard",
                        subtitle = "State Live Leaderboard",
                        badgeText = "LIVE",
                        badgeBgColorHex = 0xFFEAB308,
                        badgeTextColorHex = 0xFF0F172A
                    )
                    else -> item
                }

                val clickAction: () -> Unit = when (item.id) {
                    "mock_test_generator" -> onNavigateToMockTestGenerator
                    "available_mock_tests", "mock_tests" -> onNavigateToAvailableMockTests
                    "current_affairs" -> onNavigateToCurrentAffairs
                    "performance_analytics" -> onNavigateToPerformance
                    "state_leaderboard" -> onNavigateToLeaderboard
                    "bookmarks" -> onNavigateToSavedQuestions
                    "voice_learning" -> ({ onNavigateToVoiceLearning(VoiceModuleType.AUDIO_LESSONS, null, null) })
                    "ai_mentor" -> onNavigateToAiMentor
                    else -> onCloseDrawer
                }

                ExactDrawerCardItem(
                    item = resolvedItem,
                    itemIndex = examHubOffset + idx,
                    isDrawerOpen = isOpen,
                    isDarkMode = isDarkMode,
                    fontConfig = fontConfig,
                    onClick = clickAction
                )
            }

            // C. EXAM TOOLS SECTION
            if (examToolsHeader != null) {
                item(key = "header_exam_tools", contentType = "drawer_header") {
                    ExactDrawerSectionHeader(
                        section = examToolsHeader,
                        title = examToolsHeader.title,
                        icon = getIconByName(examToolsHeader.iconName, Icons.Default.Settings),
                        scriptText = examToolsHeader.scriptText,
                        isDarkMode = isDarkMode,
                        fontConfig = fontConfig
                    )
                }
            }

            items(
                count = examToolsItems.size,
                key = { idx -> "tools_${examToolsItems[idx].id}" },
                contentType = { "drawer_card" }
            ) { idx ->
                val item = examToolsItems[idx]
                val clickAction: () -> Unit = when (item.id) {
                    "subscriptions" -> onNavigateToSubscription
                    "settings" -> onNavigateToSettings
                    "share_app" -> onShareApp
                    else -> onCloseDrawer
                }

                ExactDrawerCardItem(
                    item = item,
                    itemIndex = examToolsOffset + idx,
                    isDrawerOpen = isOpen,
                    isDarkMode = isDarkMode,
                    fontConfig = fontConfig,
                    onClick = clickAction
                )
            }

            // D. LEGAL & SUPPORT SECTION
            if (legalHeader != null) {
                item(key = "header_legal", contentType = "drawer_header") {
                    ExactDrawerSectionHeader(
                        section = legalHeader,
                        title = legalHeader.title,
                        icon = getIconByName(legalHeader.iconName, Icons.Default.VerifiedUser),
                        scriptText = legalHeader.scriptText,
                        isDarkMode = isDarkMode,
                        fontConfig = fontConfig
                    )
                }
            }

            items(
                count = legalItems.size,
                key = { idx -> "legal_${legalItems[idx].id}" },
                contentType = { "drawer_card" }
            ) { idx ->
                val item = legalItems[idx]
                val isHelpSupportItem = item.id == "report_issue" || item.id == "legal_faq" || item.id == "legal_contact_us" || item.id == "legal_help_support"
                if (isHelpSupportItem) {
                    ExactDrawerCardItem(
                        item = item,
                        itemIndex = legalOffset + idx,
                        isDrawerOpen = isOpen,
                        isDarkMode = isDarkMode,
                        fontConfig = fontConfig,
                        onClick = onNavigateToHelpSupport
                    )
                } else {
                    val sectionKeyMapping = when (item.id) {
                        "legal_refund_policy" -> "refund_policy"
                        "legal_privacy_policy" -> "privacy_policy"
                        "legal_terms_conditions" -> "terms_conditions"
                        "legal_about_us" -> "about_us"
                        else -> item.id.removePrefix("legal_").ifBlank { "terms_conditions" }
                    }

                    ExactDrawerCardItem(
                        item = item,
                        itemIndex = legalOffset + idx,
                        isDrawerOpen = isOpen,
                        isDarkMode = isDarkMode,
                        fontConfig = fontConfig,
                        onClick = { onNavigateToPrivacySection(sectionKeyMapping) }
                    )
                }
            }

            // E. ACCOUNT SECTION
            items(
                count = accountItems.size,
                key = { idx -> "account_${accountItems[idx].id}" },
                contentType = { "drawer_card" }
            ) { idx ->
                val item = accountItems[idx]
                val isLoggedIn = userProfile.isLoggedIn
                val resolved = item.copy(
                    title = if (isLoggedIn) "LOGOUT" else "LOGIN",
                    subtitle = null,
                    iconName = if (isLoggedIn) "logout" else "person",
                    badgeText = null
                )

                ExactDrawerCardItem(
                    item = resolved,
                    itemIndex = accountOffset + idx,
                    isDrawerOpen = isOpen,
                    isDarkMode = isDarkMode,
                    fontConfig = fontConfig,
                    onClick = {
                        onCloseDrawer()
                        if (isLoggedIn) {
                            SampleData.logout()
                        } else {
                            onNavigateToLogin()
                        }
                    }
                )
            }

            item(key = "drawer_footer_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(6.dp))
            }

            // F. FOOTER DECORATION
            item(key = "drawer_footer_card", contentType = "drawer_footer") {
                ExactDrawerFooterCard(isDarkMode = isDarkMode)
            }
        }
    }
}

// =========================================================================
// COMPONENT: EXACT DRAWER CARD ITEM
// =========================================================================
@Composable
private fun ExactDrawerCardItem(
    item: DrawerMenuItemConfig,
    itemIndex: Int = 0,
    isDrawerOpen: Boolean = true,
    isDarkMode: Boolean = false,
    fontConfig: UnicodeFontStudioConfig = com.example.util.UnicodeFontStudioManager.config.value,
    customTitle: String? = null,
    customSubtitle: String? = null,
    customAvatarUrl: String? = null,
    onClick: () -> Unit
) {
    val displayTitle = customTitle ?: item.title
    val displaySubtitle = customSubtitle ?: item.subtitle
    val isLogoutItem = item.id == "account_logout" && displayTitle.equals("LOGOUT", ignoreCase = true)

    val titleFontFamily = getFontFamilyByName(item.fontFamily)
    val titleFontWeight = if (isLogoutItem) FontWeight.ExtraBold else getFontWeightByName(item.fontWeight)

    val iconTint = if (isLogoutItem) Color.White else Color(item.iconTintHex)

    val rawBgColor = Color(item.cardBgColorHex)
    val containerColor = when {
        isLogoutItem -> Color(0xFFDC2626)
        isDarkMode -> iconTint.copy(alpha = 0.12f).compositeOver(Color(0xFF1E293B))
        else -> {
            // Prevent black or grey background colors in navigation menu options
            val isBlackOrGrey = rawBgColor == Color.Black || rawBgColor == Color.DarkGray || rawBgColor == Color.Gray || rawBgColor == Color.LightGray ||
                    (rawBgColor.red == rawBgColor.green && rawBgColor.green == rawBgColor.blue && rawBgColor.red < 0.85f) ||
                    (rawBgColor.red < 0.15f && rawBgColor.green < 0.15f && rawBgColor.blue < 0.15f)
            if (isBlackOrGrey) Color(0xFFEFF6FF) else rawBgColor
        }
    }

    val borderColor = when {
        isLogoutItem -> Color(0xFFB91C1C)
        isDarkMode -> iconTint.copy(alpha = 0.28f)
        else -> Color(item.cardBorderColorHex)
    }

    val iconBoxBg = when {
        isLogoutItem -> Color.White.copy(alpha = 0.18f)
        isDarkMode -> iconTint.copy(alpha = 0.16f)
        else -> Color(item.iconBoxBgColorHex)
    }

    // Manual luminance calculation
    val luminance = (containerColor.red * 0.2126f + containerColor.green * 0.7152f + containerColor.blue * 0.0722f)
    val isLightBackground = luminance > 0.5f

    // Premium colors for the profile text
    val isProfileItem = item.id == "my_profile"
    val premiumTitleColor = if (isLightBackground) Color(0xFF0A0F1D) else Color(0xFFF8FAFC)
    val premiumSubtitleColor = if (isLightBackground) Color(0xFF334155) else Color(0xFF94A3B8)

    val titleColor = when {
        isLogoutItem -> Color.White
        item.titleTextColorHex != null -> Color(item.titleTextColorHex)
        isProfileItem -> premiumTitleColor
        isLightBackground -> Color(0xFF0F172A)
        else -> Color.White
    }
    val subtitleColor = item.subtitleTextColorHex?.let { Color(it) }
        ?: (if (isProfileItem) premiumSubtitleColor else (if (isLightBackground) Color(0xFF64748B) else Color(0xFF94A3B8)))

    val cardShape = RoundedCornerShape(item.cornerRadiusDp.dp)
    val gradientBrush = if (item.useGradient) {
        val start = Color(item.gradientStartColorHex)
        val end = Color(item.gradientEndColorHex)
        when (item.gradientDirection) {
            "Horizontal" -> Brush.horizontalGradient(listOf(start, end))
            "Vertical" -> Brush.verticalGradient(listOf(start, end))
            else -> Brush.linearGradient(listOf(start, end))
        }
    } else null

    val profileTextBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xFFE11D48), // Rose Red
                Color(0xFF9333EA), // Royal Violet
                Color(0xFF2563EB), // Electric Blue
                Color(0xFF059669), // Emerald Green
                Color(0xFFD97706)  // Luxurious Gold
            )
        )
    }

    val styledDisplayTitle = remember(displayTitle, fontConfig) {
        com.example.util.UnicodeFontStudioManager.convertIfAllowed(displayTitle, fontConfig)
    }

    Surface(
        onClick = onClick,
        shape = cardShape,
        color = if (gradientBrush != null) Color.Transparent else containerColor,
        border = BorderStroke(item.borderThicknessDp.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .premiumTargetAnimation(
                target = AnimatableTarget.NAVIGATION_DRAWER,
                index = itemIndex,
                visible = true,
                screenKey = "Navigation Drawer",
                triggerKey = isDrawerOpen
            )
            .premiumCardInteraction(
                target = AnimatableTarget.NAVIGATION_DRAWER
            )
            .shadow(0.5.dp, cardShape)
            .then(
                if (gradientBrush != null) Modifier.background(gradientBrush, cardShape)
                else Modifier
            )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (item.showCardImage && item.cardImageUrl.isNotBlank()) {
                AppFhdImage(
                    imageUrl = item.cardImageUrl,
                    contentDescription = null,
                    contentScale = getContentScaleByName(item.cardImageScaleType),
                    cacheBustKey = "drawer_card_${item.id}_${item.cardImageUrl.hashCode()}",
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = item.cardImageOpacity }
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color(item.cardImageOverlayColorHex))
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (item.hasLeftBarAccent || isProfileItem) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isProfileItem) profileTextBrush else Brush.verticalGradient(listOf(Color(item.leftBarColorHex), Color(item.leftBarColorHex)))
                                )
                        )
                    }

                    if (item.showIcon) {
                        if (isProfileItem && !customAvatarUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(iconBoxBg)
                                    .border(1.5.dp, LuxuriousGold, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                AppFhdImage(
                                    imageUrl = customAvatarUrl,
                                    contentDescription = styledDisplayTitle,
                                    contentScale = ContentScale.Crop,
                                    cacheBustKey = "drawer_avatar_${customAvatarUrl.hashCode()}",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(if (isLogoutItem) 38.dp else 36.dp)
                                    .clip(RoundedCornerShape(if (isLogoutItem) 12.dp else item.iconBoxCornerRadiusDp.dp))
                                    .background(iconBoxBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = getIconByName(item.iconName, Icons.Default.Circle),
                                    contentDescription = styledDisplayTitle,
                                    tint = if (isProfileItem) Color.White else iconTint,
                                    modifier = Modifier.size(if (isLogoutItem) 21.dp else 20.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (isProfileItem) {
                            Text(
                                text = styledDisplayTitle,
                                color = titleColor,
                                fontWeight = FontWeight.Bold,
                                fontFamily = titleFontFamily,
                                fontSize = (item.titleFontSizeSp + 1.2f).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = styledDisplayTitle,
                                color = titleColor,
                                fontWeight = titleFontWeight,
                                fontFamily = titleFontFamily,
                                fontSize = if (isLogoutItem) 14.5.sp else item.titleFontSizeSp.sp,
                                letterSpacing = if (isLogoutItem) 0.6.sp else 0.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!displaySubtitle.isNullOrEmpty()) {
                            Text(
                                text = displaySubtitle,
                                color = subtitleColor,
                                fontWeight = if (isProfileItem) FontWeight.SemiBold else FontWeight.Medium,
                                fontFamily = titleFontFamily,
                                fontSize = if (isProfileItem) (item.subtitleFontSizeSp + 0.5f).sp else item.subtitleFontSizeSp.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!item.badgeText.isNullOrEmpty() && !isLogoutItem) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(item.badgeBgColorHex)
                        ) {
                            Text(
                                text = item.badgeText,
                                color = Color(item.badgeTextColorHex),
                                fontSize = item.badgeFontSizeSp.sp,
                                fontWeight = getFontWeightByName(item.badgeFontWeight),
                                fontFamily = titleFontFamily,
                                letterSpacing = 0.3.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                            )
                        }
                    }

                    if (!isLogoutItem) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = if (isDarkMode) Color(0xFF64748B) else iconTint.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// COMPONENT: EXACT DRAWER SECTION HEADER
// =========================================================================
@Composable
private fun ExactDrawerSectionHeader(
    section: DrawerSectionHeaderConfig? = null,
    title: String = section?.title ?: "",
    icon: ImageVector = getIconByName(section?.iconName ?: "", Icons.Default.MenuBook),
    scriptText: String? = section?.scriptText,
    isDarkMode: Boolean = false,
    fontConfig: UnicodeFontStudioConfig = com.example.util.UnicodeFontStudioManager.config.value
) {
    if (section != null && !section.isVisible) return

    val fontFamily = getFontFamilyByName(section?.fontFamily ?: "Inter")
    val titleWeight = getFontWeightByName(section?.fontWeight ?: "ExtraBold")
    val titleColor = section?.titleColorHex?.let { Color(it) }
        ?: if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF1E3A8A)
    val iconTint = section?.iconTintHex?.let { Color(it) }
        ?: if (isDarkMode) Color(0xFF60A5FA) else Color(0xFF1E3A8A)
    val scriptColor = section?.scriptTextColorHex?.let { Color(it) }
        ?: if (isDarkMode) Color(0xFF38BDF8) else Color(0xFF2563EB)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val styledTitle = remember(title, fontConfig) {
                com.example.util.UnicodeFontStudioManager.convertIfAllowed(title, fontConfig)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = styledTitle,
                    color = titleColor,
                    fontSize = (section?.fontSizeSp ?: 12f).sp,
                    fontWeight = titleWeight,
                    fontFamily = fontFamily,
                    letterSpacing = 0.8.sp
                )
            }

            val cleanScriptText = scriptText?.takeIf {
                !it.contains("Practice Makes Progress", ignoreCase = true)
            }
            if (!cleanScriptText.isNullOrEmpty()) {
                Text(
                    text = cleanScriptText,
                    color = scriptColor,
                    fontSize = (section?.scriptFontSizeSp ?: 10f).sp,
                    fontWeight = getFontWeightByName(section?.scriptFontWeight ?: "Bold"),
                    fontFamily = fontFamily,
                    fontStyle = FontStyle.Italic
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        HorizontalDivider(
            color = if (isDarkMode) Color(0xFF334155) else Color(0xFFCBD5E1),
            thickness = 1.dp
        )
    }
}

// =========================================================================
// COMPONENT: EXACT DRAWER FOOTER CARD (MOTIVATIONAL QUOTATION SECTION)
// =========================================================================
@Composable
private fun ExactDrawerFooterCard(
    isDarkMode: Boolean = false
) {
    val wordColors = if (isDarkMode) {
        listOf(
            Color(0xFF10B981), // Emerald Green
            Color(0xFF3B82F6), // Royal Blue
            Color(0xFFF43F5E), // Ruby Red
            Color(0xFFF97316), // Vibrant Orange
            Color(0xFFA855F7), // Rich Violet
            Color(0xFF14B8A6)  // Deep Teal
        )
    } else {
        listOf(
            Color(0xFF047857), // Emerald Green
            Color(0xFF1D4ED8), // Royal Blue
            Color(0xFFBE123C), // Ruby Red
            Color(0xFFEA580C), // Vibrant Orange
            Color(0xFF6D28D9), // Rich Violet
            Color(0xFF0F766E)  // Deep Teal
        )
    }

    val quoteWords = listOf("“Dream", "Big.", "Study", "Hard.", "Achieve", "Greatness.”")

    val styledQuote = remember(isDarkMode) {
        buildAnnotatedString {
            quoteWords.forEachIndexed { index, word ->
                withStyle(
                    style = SpanStyle(
                        color = wordColors[index % wordColors.size],
                        fontWeight = FontWeight.Black
                    )
                ) {
                    append(word)
                }
                if (index < quoteWords.lastIndex) {
                    append(if (index == 3) "\n" else " ")
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isDarkMode) Color(0xFF1E293B) else Color(0xFFFFFFFF),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isDarkMode) Color(0xFF334155) else Color(0xFFE2E8F0)
        ),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top subtle decorative divider pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 16.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(wordColors[0])
                )
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(wordColors[1])
                )
                Box(
                    modifier = Modifier
                        .size(width = 16.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(wordColors[2])
                )
            }

            // Large, high-contrast, multi-colored motivational quote
            Text(
                text = styledQuote,
                fontSize = 18.sp,
                lineHeight = 25.sp,
                letterSpacing = 0.3.sp,
                textAlign = TextAlign.Center,
                softWrap = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Bottom subtle decorative divider pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 16.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(wordColors[3])
                )
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(wordColors[4])
                )
                Box(
                    modifier = Modifier
                        .size(width = 16.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(wordColors[5])
                )
            }
        }
    }
}

// Helper to map string icon names to ImageVectors
fun getIconByName(iconName: String, fallback: ImageVector = Icons.Default.Circle): ImageVector {
    return when (iconName.lowercase()) {
        "person", "account" -> Icons.Default.Person
        "home" -> Icons.Default.Home
        "auto_awesome", "sparkle" -> Icons.Default.AutoAwesome
        "assignment", "test", "quiz_list", "history_edu", "history" -> Icons.Default.Assignment
        "newspaper", "article" -> Icons.Default.Newspaper
        "bar_chart", "analytics" -> Icons.Default.BarChart
        "emoji_events", "trophy" -> Icons.Default.EmojiEvents
        "flash_on", "bolt", "lightning" -> Icons.Default.Bolt
        "cloud_sync", "sync" -> Icons.Default.CloudSync
        "workspace_premium", "crown", "pro" -> Icons.Default.WorkspacePremium
        "calculate", "calculator" -> Icons.Default.Calculate
        "share" -> Icons.Default.Share
        "alarm", "reminder" -> Icons.Default.Alarm
        "receipt_long", "refund" -> Icons.Default.ReceiptLong
        "security", "privacy" -> Icons.Default.Security
        "description", "terms" -> Icons.Default.Description
        "quiz", "faq" -> Icons.Default.Quiz
        "info", "about" -> Icons.Default.Info
        "contact_support", "contact" -> Icons.Default.ContactSupport
        "help", "help_center" -> Icons.Default.Help
        "delete_forever", "delete" -> Icons.Default.DeleteForever
        "bug_report", "bug", "report" -> Icons.Default.BugReport
        "logout" -> Icons.Default.Logout
        "school", "cap" -> Icons.Default.School
        "menu_book", "book" -> Icons.Default.MenuBook
        "settings", "gear" -> Icons.Default.Settings
        "verified_user" -> Icons.Default.VerifiedUser
        "admin_panel_settings", "admin" -> Icons.Default.AdminPanelSettings
        "graphic_eq", "voice", "headphones" -> Icons.Default.GraphicEq
        "bookmark", "saved" -> Icons.Default.Bookmark
        else -> fallback
    }
}
