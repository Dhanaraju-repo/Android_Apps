package com.example.ui.screens

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.SampleData
import com.example.ui.components.PremiumRainbowLoader
import com.example.ui.components.RainbowLoaderSize
import com.example.db.AppDatabase
import com.example.model.LegalDocType
import com.example.model.LegalDocument
import com.example.repository.AppRepository
import com.example.ui.components.DailyPracticeReminderDialog
import com.example.ui.components.PracticeAppearancePanel
import com.example.ui.components.ReportIssueDialog
import com.example.ui.components.ShareAppBottomSheet
import com.example.ui.theme.LocalAppConfig
import com.example.util.AppProfilePictureManager
import com.example.util.AppShareManager
import com.example.util.NotificationSettingsManager
import com.example.util.PermissionManager
import com.example.util.TypographyStudioManager
import com.example.util.ValidatedProfileImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import com.example.ui.theme.LocalWindowSizeClass

private object ProfileTypography {
    val displayFont: FontFamily
        get() = TypographyStudioManager.resolveFontFamily("Playfair Display")
    val uiFont: FontFamily
        get() = TypographyStudioManager.resolveFontFamily("Poppins")
    val bodyFont: FontFamily
        get() = TypographyStudioManager.resolveFontFamily("Inter")

    val compactPlatformStyle = PlatformTextStyle(includeFontPadding = false)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UserProfileScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToSubscription: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    onNavigateToSavedQuestions: () -> Unit = {},
    onNavigateToPrivacy: () -> Unit = {},
    onNavigateToPracticeHistory: () -> Unit = {},
    onNavigateToMockTestHistory: () -> Unit = {},
    onNavigateToAppearanceSettings: () -> Unit = {},
    onNavigateToPerformance: () -> Unit = onNavigateToPracticeHistory,
    onNavigateToNotificationSettings: () -> Unit = {},
    onNavigateToContact: () -> Unit = {},
    onNavigateToSubject: ((com.example.model.Subject) -> Unit)? = null,
    onNavigateToTopic: ((com.example.model.Subject, com.example.model.UnitModel, com.example.model.TopicModel) -> Unit)? = null,
    onNavigateToMockTests: (() -> Unit)? = null
) {
    val config = LocalAppConfig.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Premium Color Palette
    val pinkBackground = Color(0xFFFDF0F4) // Plain, elegant pink background
    val creamCardBg = Color(0xFFFFFDF8)    // Ivory/cream card background
    val champagneGoldBorder = Color(0xFFE6C687) // Champagne gold border
    val burgundyTextPrimary = Color(0xFF581825) // Premium burgundy typography
    val burgundyTextSecondary = Color(0xFF8C3848) // Secondary burgundy text
    val burgundyIconColor = Color(0xFF7A2030)   // Deep burgundy for icons
    val iconCircleBg = Color(0xFFF8E7EC)         // Soft rose cream icon container
    val goldBadgeColor = Color(0xFFD4AF37)       // Gold badge accent
    val profileGradientBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF581825), // Deep Burgundy
                Color(0xFF9D174D), // Royal Rose
                Color(0xFFB45309)  // Burnished Champagne Gold
            )
        )
    }
    val displayFont = remember { ProfileTypography.displayFont }
    val uiFont = remember { ProfileTypography.uiFont }
    val bodyFont = remember { ProfileTypography.bodyFont }
    val compactPlatformStyle = ProfileTypography.compactPlatformStyle

    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { isVisible = true }

    val database = remember { AppDatabase.getDatabase(context) }
    val repository = remember(config.appId) { AppRepository(database, config.appId) }
    val userProgressRepo = remember(context) { com.example.repository.UserProgressRepository.getInstance(context) }
    
    val realUserProgress by userProgressRepo.getUserProgress(config.appId).collectAsStateWithLifecycle(
        initialValue = com.example.model.UserProgress()
    )
    val perfSummary by userProgressRepo.getPerformanceSummary(config.appId).collectAsStateWithLifecycle(
        initialValue = com.example.model.MockTestPerformanceSummary()
    )
    val subscriptionPlans by com.example.data.SubscriptionRepository.plans.collectAsStateWithLifecycle()
    val availablePremiumFeatures = remember(subscriptionPlans, config.appId) {
        subscriptionPlans
            .filter { plan ->
                plan.status == com.example.model.PlanStatus.ACTIVE &&
                    !plan.isSoftDeleted &&
                    (plan.targetAppIds.isEmpty() || "ALL" in plan.targetAppIds || config.appId in plan.targetAppIds)
            }
            .flatMap { plan -> plan.features.map { feature -> feature to plan.name } }
            .distinctBy { it.first }
            .take(8)
    }

    val allLegalDocs by repository.allLegalDocuments.collectAsStateWithLifecycle()
    val appDocs = remember(allLegalDocs, config.appId) {
        allLegalDocs.filter { it.mappedAppIds.isEmpty() || it.mappedAppIds.contains(config.appId) }
            .groupBy { it.type }
            .map { it.value.first() }
            .sortedBy { it.order }
    }

    var selectedDoc by remember { mutableStateOf<LegalDocument?>(null) }
    val userProfile by SampleData.userProfileState
    val activeEntitlement by com.example.service.SubscriptionPaymentVerificationService.getInstance(context)
        .getActiveSubscriptionFlow(config.appId)
        .collectAsStateWithLifecycle(initialValue = null)
    val firebaseAuth = remember { com.example.util.FirebaseSyncManager.auth }
    var firebaseCurrentEmail by remember(firebaseAuth) {
        mutableStateOf(
            firebaseAuth.currentUser?.email.orEmpty()
                .ifBlank { com.example.util.CentralIdentityAuthManager.currentUserOrNull()?.email.orEmpty() }
        )
    }
    DisposableEffect(firebaseAuth, context) {
        val listener = com.google.firebase.auth.FirebaseAuth.IdTokenListener { auth ->
            firebaseCurrentEmail = auth.currentUser?.email.orEmpty()
                .ifBlank { com.example.util.CentralIdentityAuthManager.currentUserOrNull()?.email.orEmpty() }
        }
        firebaseAuth.addIdTokenListener(listener)
        val centralAuth = runCatching {
            com.example.util.CentralIdentityAuthManager.getAuth(context)
        }.getOrNull()
        val centralListener = if (centralAuth != null && centralAuth !== firebaseAuth) {
            com.google.firebase.auth.FirebaseAuth.IdTokenListener { auth ->
                firebaseCurrentEmail = auth.currentUser?.email.orEmpty()
                    .ifBlank { firebaseAuth.currentUser?.email.orEmpty() }
            }.also { centralAuth.addIdTokenListener(it) }
        } else null
        onDispose {
            firebaseAuth.removeIdTokenListener(listener)
            if (centralAuth != null && centralListener != null) {
                centralAuth.removeIdTokenListener(centralListener)
            }
        }
    }
    val authenticatedEmail = remember(firebaseCurrentEmail, userProfile.email, userProfile.isLoggedIn) {
        firebaseCurrentEmail.trim()
            .ifBlank {
                if (userProfile.isLoggedIn) userProfile.email.trim() else ""
            }
    }

    // Overlay States
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showLogoutConfirmationDialog by remember { mutableStateOf(false) }
    var showShareBottomSheet by remember { mutableStateOf(false) }
    var showDailyPracticeReminderDialog by remember { mutableStateOf(false) }
    var showReportIssueDialog by remember { mutableStateOf(false) }
    var showAppearancePanel by remember { mutableStateOf(false) }
    var showAchievementsDialog by remember { mutableStateOf(false) }
    var showOfflineDownloadsDialog by remember { mutableStateOf(false) }
    var showAccountSecurityDialog by remember { mutableStateOf(false) }
    var showClearProgressDialog by remember { mutableStateOf(false) }
    var clearCategoryTarget by remember { mutableStateOf<String?>(null) }
    var showProfilePictureDialog by remember { mutableStateOf(false) }

    val appDefaultsMap by AppProfilePictureManager.appDefaultsMap.collectAsStateWithLifecycle()
    LaunchedEffect(config.appId) {
        AppProfilePictureManager.startObservingAppDefault(config.appId, context)
    }
    val adminDefaultProfileUrl = appDefaultsMap[config.appId]?.takeIf { it.isNotBlank() }
    val isUsingCustomProfilePic = !userProfile.customProfileImageUrl.isNullOrBlank()
    val effectiveProfileImageUrl = remember(userProfile, adminDefaultProfileUrl) {
        userProfile.resolveEffectiveProfileImageUrl(adminDefaultProfileUrl)
    }

    var stagedProfileImage by remember { mutableStateOf<ValidatedProfileImage?>(null) }
    var profilePicValidationError by remember { mutableStateOf<String?>(null) }
    var profilePicUploadProgress by remember { mutableFloatStateOf(0f) }
    var isUploadingProfilePic by remember { mutableStateOf(false) }

    val handleProfileBack: () -> Unit = {
        when {
            showProfilePictureDialog && !isUploadingProfilePic -> {
                stagedProfileImage = null
                profilePicValidationError = null
                showProfilePictureDialog = false
            }
            showAppearancePanel -> showAppearancePanel = false
            selectedDoc != null -> selectedDoc = null
            else -> onBack()
        }
    }

    BackHandler {
        handleProfileBack()
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val validation = withContext(Dispatchers.IO) {
                    AppProfilePictureManager.validatePickedImage(context, uri)
                }
                validation.onSuccess { validated ->
                    stagedProfileImage = validated
                    profilePicValidationError = null
                    showProfilePictureDialog = true
                }.onFailure { err ->
                    stagedProfileImage = null
                    profilePicValidationError = err.message ?: "Unsupported or oversized image."
                    showProfilePictureDialog = true
                }
            }
        }
    }

    val isSubscriptionActive = activeEntitlement?.let {
        it.status == "ACTIVE" && it.expiryTimestamp > System.currentTimeMillis()
    } == true || (
        userProfile.isProSubscribed &&
            !userProfile.isSubscriptionCancelled &&
            userProfile.expiresAt > System.currentTimeMillis()
        )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val profileTheme = com.example.ui.components.PremiumHeaderThemes.Profile
            com.example.ui.components.PremiumPastelHeaderSurface(
                theme = profileTheme,
                modifier = Modifier.testTag("profile_top_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = handleProfileBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("profile_back_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = profileTheme.buttonBgColor,
                            border = BorderStroke(1.dp, profileTheme.buttonBorderColor),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = profileTheme.inkColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = "My Profile",
                            style = TextStyle(
                                color = profileTheme.inkColor,
                                fontFamily = displayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                lineHeight = 21.sp,
                                letterSpacing = (-0.2).sp,
                                platformStyle = compactPlatformStyle
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "CANDIDATE ACCOUNT",
                            style = TextStyle(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp,
                                letterSpacing = 1.15.sp,
                                color = profileTheme.accentColor,
                                platformStyle = compactPlatformStyle
                            ),
                            maxLines = 1
                        )
                    }

                    IconButton(
                        onClick = { showEditProfileDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("profile_top_edit_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = profileTheme.buttonBgColor,
                            border = BorderStroke(1.dp, profileTheme.buttonBorderColor),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Profile",
                                    tint = profileTheme.accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        containerColor = pinkBackground
    ) { paddingVals ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingVals)
        ) {
            if (showAppearancePanel) {
                val currentSettings = remember { com.example.util.PracticeAppearanceManager.getSettings(context) }
                Box(modifier = Modifier.fillMaxSize()) {
                    PracticeAppearancePanel(
                        currentSettings = currentSettings,
                        onSave = { newSettings ->
                            val currentAdv = com.example.repository.AppConfigRepository.getInstance().getCurrentConfig().advancedFontSettings
                            val updatedAdv = currentAdv.copy(practiceAppearance = newSettings)
                            com.example.util.FontSettingsManager.saveSettings(context, updatedAdv)
                            com.example.util.PracticeAppearanceManager.saveSettings(context, newSettings)
                            val currentConfig = com.example.repository.AppConfigRepository.getInstance().getCurrentConfig()
                            com.example.repository.AppConfigRepository.getInstance().updateAppConfig(
                                currentConfig.copy(advancedFontSettings = updatedAdv)
                            )
                            showAppearancePanel = false
                        },
                        onReset = {
                            com.example.util.PracticeAppearanceManager.resetToDefault(context)
                            val defPa = com.example.model.PracticeAppearanceSettings()
                            val currentAdv = com.example.repository.AppConfigRepository.getInstance().getCurrentConfig().advancedFontSettings
                            val updatedAdv = currentAdv.copy(practiceAppearance = defPa)
                            com.example.util.FontSettingsManager.saveSettings(context, updatedAdv)
                            val currentConfig = com.example.repository.AppConfigRepository.getInstance().getCurrentConfig()
                            com.example.repository.AppConfigRepository.getInstance().updateAppConfig(
                                currentConfig.copy(advancedFontSettings = updatedAdv)
                            )
                            showAppearancePanel = false
                        },
                        onBack = { showAppearancePanel = false }
                    )
                }
            } else if (selectedDoc != null) {
                LegalDocumentViewerWrapper(
                    doc = selectedDoc!!,
                    appName = config.appName,
                    onBack = { selectedDoc = null }
                )
            } else {
                AnimatedVisibility(
                    visible = isVisible,
                    enter = fadeIn(animationSpec = tween(300)) + slideInVertically(initialOffsetY = { 20 }),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    val windowSize = LocalWindowSizeClass.current
                    val isTablet = windowSize == WindowWidthSizeClass.Medium || windowSize == WindowWidthSizeClass.Expanded

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp),
                        contentPadding = PaddingValues(
                            horizontal = if (isTablet) 28.dp else 14.dp,
                            vertical = 10.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. COMPACT LUXURY PROFILE HEADER CARD
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(3.dp, RoundedCornerShape(18.dp)),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = creamCardBg),
                                border = BorderStroke(1.dp, champagneGoldBorder)
                            ) {
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val targetAvatarSize = 136.dp
                                    val avatarSize = if (maxWidth < 290.dp) {
                                        (maxWidth * 0.36f).coerceIn(88.dp, targetAvatarSize)
                                    } else {
                                        targetAvatarSize
                                    }
                                    val haloRingSize = avatarSize + 8.dp
                                    val bannerHeight = (haloRingSize * 0.54f) + 12.dp
                                    val profileImageRequest = remember(effectiveProfileImageUrl, context) {
                                        effectiveProfileImageUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                            ImageRequest.Builder(context)
                                                .data(url)
                                                .crossfade(true)
                                                .precision(Precision.EXACT)
                                                .build()
                                        }
                                    }

                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        // Subtle rose-champagne top backdrop framing the upper half of the portrait
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(bannerHeight)
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = listOf(
                                                            Color(0xFFF9E5EC),
                                                            Color(0xFFFDF3F6),
                                                            creamCardBg
                                                        )
                                                    )
                                                )
                                        )

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 14.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            // Circular Profile Photo with Dual Champagne-Gold Halo
                                            Box(
                                                modifier = Modifier.size(haloRingSize + 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(haloRingSize)
                                                        .shadow(
                                                            elevation = 6.dp,
                                                            shape = CircleShape,
                                                            ambientColor = burgundyTextPrimary.copy(alpha = 0.2f),
                                                            spotColor = burgundyTextPrimary.copy(alpha = 0.22f)
                                                        )
                                                        .clip(CircleShape)
                                                        .background(
                                                            Brush.linearGradient(
                                                                colors = listOf(
                                                                    champagneGoldBorder,
                                                                    Color(0xFFF3DDB0),
                                                                    goldBadgeColor
                                                                )
                                                            )
                                                        )
                                                        .padding(2.5.dp)
                                                        .clip(CircleShape)
                                                        .background(creamCardBg),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Surface(
                                                        onClick = { showProfilePictureDialog = true },
                                                        modifier = Modifier
                                                            .size(avatarSize)
                                                            .clip(CircleShape)
                                                            .testTag("profile_avatar_surface"),
                                                        shape = CircleShape,
                                                        color = iconCircleBg,
                                                        border = BorderStroke(1.5.dp, champagneGoldBorder.copy(alpha = 0.75f))
                                                    ) {
                                                        if (!effectiveProfileImageUrl.isNullOrBlank()) {
                                                            com.example.ui.components.AppFhdImage(
                                                                imageUrl = effectiveProfileImageUrl,
                                                                contentDescription = "Profile Picture",
                                                                contentScale = ContentScale.Crop,
                                                                cacheBustKey = "profile_avatar_${effectiveProfileImageUrl.hashCode()}",
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .clip(CircleShape)
                                                            )
                                                        } else {
                                                            Box(
                                                                modifier = Modifier.fillMaxSize(),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Person,
                                                                    contentDescription = "Default Profile Avatar",
                                                                    tint = burgundyTextPrimary,
                                                                    modifier = Modifier.size(avatarSize * 0.46f)
                                                                )
                                                            }
                                                        }

                                                        if (isUploadingProfilePic) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .clip(CircleShape)
                                                                    .background(Color.Black.copy(alpha = 0.45f)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                PremiumRainbowLoader(
                                                                    size = RainbowLoaderSize.MEDIUM,
                                                                    customDiameter = 34.dp,
                                                                    showHaloBackdrop = false,
                                                                    contentDesc = "Uploading profile photo",
                                                                    testTag = "profile_photo_loading_spinner"
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                // Accessible 48dp touch-target camera edit button anchored cleanly at bottom-end
                                                IconButton(
                                                    onClick = { showProfilePictureDialog = true },
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .size(48.dp)
                                                        .testTag("change_profile_picture_badge")
                                                ) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = burgundyTextPrimary,
                                                        border = BorderStroke(1.8.dp, creamCardBg),
                                                        shadowElevation = 3.dp,
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = Icons.Default.PhotoCamera,
                                                                contentDescription = "Change Profile Picture",
                                                                tint = Color.White,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(10.dp))

                                            // Candidate Display Name — Editorial Serif
                                            Text(
                                                text = userProfile.name.ifBlank { "Aspirant" },
                                                style = TextStyle(
                                                    fontFamily = displayFont,
                                                    fontSize = 19.sp,
                                                    lineHeight = 22.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = (-0.25).sp,
                                                    color = burgundyTextPrimary,
                                                    textAlign = TextAlign.Center,
                                                    platformStyle = compactPlatformStyle
                                                ),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Spacer(modifier = Modifier.height(4.dp))

                                            // Aspirant Exam Track + Compact Photo Source Badge
                                            val resolvedBrandName = config.appName
                                                .ifBlank { SampleData.getActiveApp().name }
                                                .ifBlank { "Exam Prep" }
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                                            ) {
                                                Text(
                                                    text = resolvedBrandName,
                                                    style = TextStyle(
                                                        fontFamily = uiFont,
                                                        fontSize = 11.5.sp,
                                                        lineHeight = 14.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        letterSpacing = 0.15.sp,
                                                        color = burgundyTextSecondary,
                                                        platformStyle = compactPlatformStyle
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.align(Alignment.CenterVertically)
                                                )

                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = if (isUsingCustomProfilePic) Color(0xFFECFDF5) else iconCircleBg,
                                                    border = BorderStroke(
                                                        0.8.dp,
                                                        if (isUsingCustomProfilePic) Color(0xFF10B981) else champagneGoldBorder
                                                    ),
                                                    modifier = Modifier.align(Alignment.CenterVertically)
                                                ) {
                                                    Text(
                                                        text = when {
                                                            isUsingCustomProfilePic -> "CUSTOM PHOTO"
                                                            adminDefaultProfileUrl != null -> "APP DEFAULT"
                                                            else -> "STANDARD"
                                                        },
                                                        style = TextStyle(
                                                            fontFamily = uiFont,
                                                            fontSize = 9.sp,
                                                            lineHeight = 11.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            letterSpacing = 0.75.sp,
                                                            color = if (isUsingCustomProfilePic) Color(0xFF047857) else burgundyTextPrimary,
                                                            platformStyle = compactPlatformStyle
                                                        ),
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(10.dp))

                                            // Compact Recessed Identity Metadata Pill
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = Color(0xFFFAF0F4),
                                                border = BorderStroke(0.8.dp, champagneGoldBorder.copy(alpha = 0.65f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    ProfileDetailChip(
                                                        icon = Icons.Default.Email,
                                                        text = authenticatedEmail.ifBlank { "Email not linked" },
                                                        burgundyTextPrimary = burgundyTextPrimary
                                                    )
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        ProfileDetailChip(
                                                            icon = Icons.Default.LocationOn,
                                                            text = userProfile.district.ifBlank { "Visakhapatnam" },
                                                            burgundyTextPrimary = burgundyTextSecondary
                                                        )
                                                        Text(
                                                            text = "•",
                                                            style = TextStyle(
                                                                fontFamily = bodyFont,
                                                                fontSize = 11.sp,
                                                                color = champagneGoldBorder,
                                                                platformStyle = compactPlatformStyle
                                                            )
                                                        )
                                                        ProfileDetailChip(
                                                            icon = Icons.Default.Language,
                                                            text = userProfile.preferredLanguage,
                                                            burgundyTextPrimary = burgundyTextSecondary
                                                        )
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(10.dp))

                                            // Compact Dual Action Row (Change Photo + Edit Profile)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { showProfilePictureDialog = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, champagneGoldBorder),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        containerColor = iconCircleBg.copy(alpha = 0.65f),
                                                        contentColor = burgundyTextPrimary
                                                    ),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("open_change_profile_photo_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.AddAPhoto,
                                                        contentDescription = null,
                                                        tint = burgundyTextPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = "Change Photo",
                                                        style = TextStyle(
                                                            fontFamily = uiFont,
                                                            fontSize = 11.5.sp,
                                                            lineHeight = 14.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            letterSpacing = 0.15.sp,
                                                            color = burgundyTextPrimary,
                                                            platformStyle = compactPlatformStyle
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                Button(
                                                    onClick = { showEditProfileDialog = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = burgundyTextPrimary,
                                                        contentColor = Color.White
                                                    ),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("edit_profile_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Edit,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = "Edit Profile",
                                                        style = TextStyle(
                                                            fontFamily = uiFont,
                                                            fontSize = 11.5.sp,
                                                            lineHeight = 14.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            letterSpacing = 0.2.sp,
                                                            platformStyle = compactPlatformStyle
                                                        ),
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

                        // 2. COMPACT PREMIUM MEMBERSHIP CARD
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(2.dp, RoundedCornerShape(16.dp)),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = creamCardBg),
                                border = BorderStroke(1.dp, champagneGoldBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(Color(0xFFF0F7FF), Color(0xFFF8F0FF), Color(0xFFFFF7E8))
                                            )
                                        )
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = goldBadgeColor.copy(alpha = 0.92f),
                                            border = BorderStroke(0.6.dp, champagneGoldBorder)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.WorkspacePremium,
                                                    contentDescription = null,
                                                    tint = burgundyTextPrimary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(
                                                    text = if (isSubscriptionActive) "PREMIUM MEMBER" else "FREE PASS",
                                                    style = TextStyle(
                                                        fontFamily = uiFont,
                                                        fontSize = 9.sp,
                                                        lineHeight = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        letterSpacing = 0.85.sp,
                                                        color = burgundyTextPrimary,
                                                        platformStyle = compactPlatformStyle
                                                    ),
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(5.dp))

                                        val defaultProTitle = "${config.appName.ifBlank { SampleData.getActiveApp().name }.ifBlank { "Exam Prep" }} Pro Pass"
                                        Text(
                                            text = if (isSubscriptionActive) {
                                                activeEntitlement?.planTitle?.takeIf { it.isNotBlank() }
                                                    ?: userProfile.proPlanName.ifBlank { defaultProTitle }
                                            } else {
                                                "Standard Free Account"
                                            },
                                            style = TextStyle(
                                                fontFamily = displayFont,
                                                fontSize = 14.5.sp,
                                                lineHeight = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = (-0.1).sp,
                                                color = burgundyTextPrimary,
                                                platformStyle = compactPlatformStyle
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        Spacer(modifier = Modifier.height(2.dp))

                                        val entitlementExpiry = activeEntitlement?.expiryTimestamp ?: 0L
                                        val expiryFormatted = remember(entitlementExpiry, userProfile.expiresAt, userProfile.isProSubscribed) {
                                            val expiryTimestamp = entitlementExpiry.takeIf { it > 0L } ?: userProfile.expiresAt
                                            if (expiryTimestamp > 0L) {
                                                val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                                                "Valid until ${sdf.format(Date(expiryTimestamp))}"
                                            } else if (userProfile.isProSubscribed) {
                                                "Lifetime Validity Active"
                                            } else {
                                                "Unlock all practice sets & mock tests"
                                            }
                                        }

                                        Text(
                                            text = expiryFormatted,
                                            style = TextStyle(
                                                fontFamily = bodyFont,
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = 0.05.sp,
                                                color = burgundyTextSecondary,
                                                platformStyle = compactPlatformStyle
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Button(
                                        onClick = onNavigateToSubscription,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = burgundyTextPrimary,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("manage_subscription_button")
                                    ) {
                                        Text(
                                            text = if (isSubscriptionActive) "Manage" else "Upgrade",
                                            style = TextStyle(
                                                fontFamily = uiFont,
                                                fontSize = 11.5.sp,
                                                lineHeight = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.25.sp,
                                                platformStyle = compactPlatformStyle
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // 3. PERFORMANCE & ANALYTICS
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "YOUR PERFORMANCE",
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontSize = 9.5.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.15.sp,
                                        color = burgundyTextSecondary.copy(alpha = 0.85f),
                                        platformStyle = compactPlatformStyle
                                    ),
                                    modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                                )
                                PerformanceBoardProfileSection(
                                    appId = config.appId,
                                    onNavigateToSubject = onNavigateToSubject,
                                    onNavigateToTopic = onNavigateToTopic,
                                    onNavigateToMockTests = onNavigateToMockTests
                                )
                            }
                        }

                        // 4. RESET PRACTICE DATA
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "PRACTICE DATA",
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontSize = 9.5.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.15.sp,
                                        color = burgundyTextSecondary.copy(alpha = 0.85f),
                                        platformStyle = compactPlatformStyle
                                    ),
                                    modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                                )

                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF1F2)),
                                    border = BorderStroke(1.dp, Color(0xFFFDA4AF))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFFFFF1F2), Color(0xFFFFF7ED))
                                                )
                                            )
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Clear practice attempts, scores, streaks and performance history for ${config.appName.ifBlank { "this Exam App" }}. Your account, subscription, saved questions and study content will remain unchanged.",
                                            style = TextStyle(
                                                fontFamily = bodyFont,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                color = burgundyTextSecondary,
                                                platformStyle = compactPlatformStyle
                                            )
                                        )
                                        Button(
                                            onClick = { showClearProgressDialog = true },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("reset_practice_data_button"),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFFB4233A),
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteSweep,
                                                contentDescription = null,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(modifier = Modifier.width(7.dp))
                                            Text(
                                                text = "Reset Practice Data",
                                                style = TextStyle(
                                                    fontFamily = uiFont,
                                                    fontSize = 12.5.sp,
                                                    lineHeight = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.15.sp,
                                                    platformStyle = compactPlatformStyle
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 5. PREMIUM UPGRADE OPTIONS
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "PREMIUM BENEFITS",
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontSize = 9.5.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.15.sp,
                                        color = burgundyTextSecondary.copy(alpha = 0.85f),
                                        platformStyle = compactPlatformStyle
                                    ),
                                    modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                                )
                                if (availablePremiumFeatures.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFFF3F0FF),
                                        border = BorderStroke(1.dp, Color(0xFFD8CCFF))
                                    ) {
                                        Text(
                                            text = "No premium features are currently offered for this Exam App.",
                                            modifier = Modifier.padding(14.dp),
                                            fontFamily = bodyFont,
                                            fontSize = 12.sp,
                                            color = burgundyTextSecondary
                                        )
                                    }
                                } else {
                                    val paletteList = listOf(
                                        Triple(listOf(Color(0xFFF3EEFE), Color(0xFFE9E2FE)), Color(0xFF5B21B6), Color(0xFFC4B5FD)),
                                        Triple(listOf(Color(0xFFECFDF5), Color(0xFFD1FAE5)), Color(0xFF047857), Color(0xFF6EE7B7)),
                                        Triple(listOf(Color(0xFFFEFCE8), Color(0xFFFEF08A)), Color(0xFF92400E), Color(0xFFFDE68A)),
                                        Triple(listOf(Color(0xFFEFF6FF), Color(0xFFDBEAFE)), Color(0xFF1D4ED8), Color(0xFF93C5FD)),
                                        Triple(listOf(Color(0xFFFFF1F2), Color(0xFFFFDEDF)), Color(0xFFBE123C), Color(0xFFFDA4AF)),
                                        Triple(listOf(Color(0xFFF5F3FF), Color(0xFFEDE9FE)), Color(0xFF4338CA), Color(0xFF818CF8))
                                    )

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        availablePremiumFeatures.chunked(2).forEachIndexed { rowIndex, rowPairs ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                rowPairs.forEachIndexed { colIndex, (feature, planName) ->
                                                    val globalIndex = rowIndex * 2 + colIndex
                                                    val (colors, iconTint, borderColor) = paletteList[globalIndex % paletteList.size]
                                                    val featureIcon = remember(feature) {
                                                        val lower = feature.lowercase()
                                                        when {
                                                            lower.contains("mock") || lower.contains("test") || lower.contains("exam") -> Icons.Default.EmojiEvents
                                                            lower.contains("offline") || lower.contains("download") -> Icons.Default.Download
                                                            lower.contains("current") || lower.contains("affairs") || lower.contains("news") -> Icons.Default.AutoStories
                                                            lower.contains("analytic") || lower.contains("report") || lower.contains("performance") -> Icons.Default.Insights
                                                            lower.contains("syllabus") || lower.contains("subject") -> Icons.Default.School
                                                            lower.contains("speed") || lower.contains("practice") -> Icons.Default.Speed
                                                            else -> Icons.Default.WorkspacePremium
                                                        }
                                                    }

                                                    Card(
                                                        onClick = onNavigateToSubscription,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 108.dp)
                                                            .testTag("premium_feature_card_$globalIndex"),
                                                        shape = RoundedCornerShape(16.dp),
                                                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                                                        border = BorderStroke(1.dp, borderColor)
                                                    ) {
                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .background(Brush.linearGradient(colors))
                                                                .padding(12.dp),
                                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(8.dp),
                                                                    color = iconTint.copy(alpha = 0.14f)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = featureIcon,
                                                                        contentDescription = null,
                                                                        tint = iconTint,
                                                                        modifier = Modifier
                                                                            .padding(6.dp)
                                                                            .size(18.dp)
                                                                    )
                                                                }
                                                                Surface(
                                                                    shape = RoundedCornerShape(6.dp),
                                                                    color = iconTint.copy(alpha = 0.08f)
                                                                ) {
                                                                    Text(
                                                                        text = "PRO",
                                                                        fontFamily = uiFont,
                                                                        fontSize = 8.5.sp,
                                                                        fontWeight = FontWeight.Black,
                                                                        color = iconTint,
                                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                                    )
                                                                }
                                                            }
                                                            Text(
                                                                text = feature,
                                                                fontFamily = uiFont,
                                                                fontSize = 11.5.sp,
                                                                lineHeight = 15.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = burgundyTextPrimary,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = "Included in $planName",
                                                                fontFamily = bodyFont,
                                                                fontSize = 9.5.sp,
                                                                lineHeight = 12.sp,
                                                                color = burgundyTextSecondary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                                if (rowPairs.size == 1) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = onNavigateToSubscription,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("profile_explore_premium_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color(0xFF8B5CF6)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF6D28D9))
                                ) {
                                    Icon(Icons.Default.WorkspacePremium, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Text(if (isSubscriptionActive) "Manage Premium Plan" else "Explore Premium Plans", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // 6. LOGOUT AT THE END OF THE PROFILE
                        item {
                            Button(
                                onClick = {
                                    if (userProfile.isLoggedIn) {
                                        showLogoutConfirmationDialog = true
                                    } else {
                                        onNavigateToLogin()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("sign_out_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF7F1D3A),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (userProfile.isLoggedIn) Icons.Default.Logout else Icons.Default.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = if (userProfile.isLoggedIn) "Logout" else "Sign In / Register",
                                    style = TextStyle(
                                        fontFamily = uiFont,
                                        fontSize = 12.5.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.2.sp,
                                        platformStyle = compactPlatformStyle
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.navigationBarsPadding().height(10.dp))
                        }
                    }
                }
            }
        }
    }

    // DIALOG 1: EDIT PROFILE DIALOG
    if (showEditProfileDialog) {
        var editName by remember { mutableStateOf(userProfile.name) }
        var editDistrict by remember { mutableStateOf(userProfile.district) }
        var editLanguage by remember { mutableStateOf(userProfile.preferredLanguage) }

        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            containerColor = creamCardBg,
            title = {
                Text(
                    text = "Edit Candidate Profile",
                    style = TextStyle(
                        fontFamily = displayFont,
                        fontWeight = FontWeight.Bold,
                        color = burgundyTextPrimary,
                        fontSize = 17.sp,
                        lineHeight = 20.sp,
                        letterSpacing = (-0.15).sp,
                        platformStyle = compactPlatformStyle
                    )
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Full Name", color = burgundyTextSecondary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = burgundyTextPrimary,
                            unfocusedBorderColor = champagneGoldBorder
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = editDistrict,
                        onValueChange = { editDistrict = it },
                        label = { Text("District / Location", color = burgundyTextSecondary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = burgundyTextPrimary,
                            unfocusedBorderColor = champagneGoldBorder
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        SampleData.userProfileState.value = SampleData.userProfileState.value.copy(
                            name = editName,
                            district = editDistrict,
                            preferredLanguage = editLanguage
                        )
                        SampleData.saveUserProfile(context)
                        showEditProfileDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar("Profile details saved persistently!")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = burgundyTextPrimary)
                ) {
                    Text("Save Changes", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("Cancel", color = burgundyTextSecondary)
                }
            }
        )
    }

    // DIALOG 2: ACHIEVEMENTS & BADGES
    if (showAchievementsDialog) {
        AlertDialog(
            onDismissRequest = { showAchievementsDialog = false },
            containerColor = creamCardBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = goldBadgeColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Achievements & Badges",
                        fontWeight = FontWeight.Bold,
                        color = burgundyTextPrimary,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val effectiveStreak = realUserProgress.streakDays.coerceAtLeast(userProfile.streakDays)
                    val totalSolved = realUserProgress.completedQuestionsCount + perfSummary.totalQuestionsAttempted
                    AchievementBadgeRow(
                        title = "Practice Starter",
                        desc = if (totalSolved > 0) "Solved $totalSolved practice MCQs" else "Attempt your first practice set to unlock",
                        isUnlocked = totalSolved > 0 || realUserProgress.testsCompletedCount > 0,
                        burgundyTextPrimary = burgundyTextPrimary
                    )
                    AchievementBadgeRow(
                        title = "Streak Champion",
                        desc = "Maintained ${effectiveStreak}-day practice streak",
                        isUnlocked = effectiveStreak > 0,
                        burgundyTextPrimary = burgundyTextPrimary
                    )
                    AchievementBadgeRow(
                        title = "Mastery Achiever",
                        desc = "${realUserProgress.completedTopicIds.size} topics completed",
                        isUnlocked = realUserProgress.completedTopicIds.isNotEmpty(),
                        burgundyTextPrimary = burgundyTextPrimary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showAchievementsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = burgundyTextPrimary)
                ) {
                    Text("Close", color = Color.White)
                }
            }
        )
    }

    // DIALOG 3: OFFLINE DOWNLOADS
    if (showOfflineDownloadsDialog) {
        AlertDialog(
            onDismissRequest = { showOfflineDownloadsDialog = false },
            containerColor = creamCardBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.FolderZip,
                        contentDescription = null,
                        tint = burgundyTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Offline Practice Downloads",
                        fontWeight = FontWeight.Bold,
                        color = burgundyTextPrimary,
                        fontSize = 17.sp
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "All downloaded practice sets are saved locally for offline preparation without active internet.",
                        fontSize = 12.5.sp,
                        color = burgundyTextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val appPacks = com.example.util.OfflineSyncManager.downloadedPacks.filter {
                        it.appId == config.appId || it.appId.isBlank()
                    }
                    val totalOfflineQs = appPacks.sumOf { it.questionCount }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = iconCircleBg,
                        border = BorderStroke(1.dp, champagneGoldBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${config.appName} Offline Cache", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = burgundyTextPrimary)
                                Text("${appPacks.size} Packs • $totalOfflineQs Practice Questions", fontSize = 11.5.sp, color = burgundyTextSecondary)
                            }
                            Text(if (appPacks.isNotEmpty()) "READY" else "EMPTY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (appPacks.isNotEmpty()) Color(0xFF16A34A) else burgundyTextSecondary)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showOfflineDownloadsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = burgundyTextPrimary)
                ) {
                    Text("Close", color = Color.White)
                }
            }
        )
    }

    // DIALOG 4: ACCOUNT & SECURITY
    if (showAccountSecurityDialog) {
        AlertDialog(
            onDismissRequest = { showAccountSecurityDialog = false },
            containerColor = creamCardBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = burgundyTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Account & Security",
                        fontWeight = FontWeight.Bold,
                        color = burgundyTextPrimary,
                        fontSize = 17.sp
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecurityDetailRow("Gmail / Email", authenticatedEmail.ifBlank { "NOT LINKED" }, burgundyTextPrimary)
                    SecurityDetailRow("Email Verification", if (userProfile.isEmailVerified) "VERIFIED" else "PENDING", burgundyTextPrimary)
                    SecurityDetailRow("Account Status", "ACTIVE CANDIDATE", burgundyTextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            showAccountSecurityDialog = false
                            onNavigateToPrivacy()
                        },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, champagneGoldBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View Privacy Policy & Data Policy", fontSize = 12.sp, color = burgundyTextPrimary)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showAccountSecurityDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = burgundyTextPrimary)
                ) {
                    Text("Close", color = Color.White)
                }
            }
        )
    }

    // DIALOG 5: LOGOUT CONFIRMATION DIALOG
    if (showLogoutConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirmationDialog = false },
            containerColor = creamCardBg,
            title = {
                Text(
                    text = "Sign Out",
                    style = TextStyle(
                        fontFamily = displayFont,
                        fontWeight = FontWeight.Bold,
                        color = burgundyTextPrimary,
                        fontSize = 17.sp,
                        lineHeight = 20.sp,
                        platformStyle = compactPlatformStyle
                    )
                )
            },
            text = {
                val resolvedBrandName = config.appName.ifBlank { SampleData.getActiveApp().name }.ifBlank { "Exam Prep" }
                Text(
                    text = "Sign out of your $resolvedBrandName candidate profile?",
                    style = TextStyle(
                        fontFamily = bodyFont,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = burgundyTextSecondary,
                        platformStyle = compactPlatformStyle
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        SampleData.logout()
                        showLogoutConfirmationDialog = false
                        onNavigateToLogin()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF991B1B))
                ) {
                    Text(
                        text = "Sign Out",
                        style = TextStyle(
                            fontFamily = uiFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            platformStyle = compactPlatformStyle
                        )
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirmationDialog = false }) {
                    Text(
                        text = "Cancel",
                        style = TextStyle(
                            fontFamily = uiFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = burgundyTextSecondary,
                            platformStyle = compactPlatformStyle
                        )
                    )
                }
            }
        )
    }

    // DIALOG 6: DAILY PRACTICE REMINDER DIALOG
    if (showDailyPracticeReminderDialog) {
        DailyPracticeReminderDialog(
            onDismissRequest = { showDailyPracticeReminderDialog = false }
        )
    }

    // DIALOG 7: CLEAR PROGRESS & REPORTS MAIN DIALOG
    if (showClearProgressDialog) {
        AlertDialog(
            onDismissRequest = { showClearProgressDialog = false },
            containerColor = creamCardBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = burgundyTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Reset Practice Data",
                        style = TextStyle(
                            fontFamily = displayFont,
                            fontWeight = FontWeight.Bold,
                            color = burgundyTextPrimary,
                            fontSize = 17.sp,
                            lineHeight = 20.sp,
                            platformStyle = compactPlatformStyle
                        )
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(
                        text = "Choose what to clear for ${config.appName.ifBlank { "this Exam App" }}. Only this Exam App's practice progress and attempt history are affected. Your login, subscription, saved questions and study content are not deleted.",
                        style = TextStyle(
                            fontFamily = bodyFont,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = burgundyTextSecondary,
                            platformStyle = compactPlatformStyle
                        )
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    ClearCategorySectionItem(
                        title = "1. Clear All Practice Data (Full Reset)",
                        subtitle = "Reset practice progress, scores, streaks and performance history for this Exam App",
                        onClearClick = { clearCategoryTarget = "ALL" },
                        burgundyTextPrimary = burgundyTextPrimary,
                        burgundyTextSecondary = burgundyTextSecondary,
                        champagneGoldBorder = champagneGoldBorder,
                        iconCircleBg = iconCircleBg
                    )

                    ClearCategorySectionItem(
                        title = "2. Sets & Subtopics Progress",
                        subtitle = "Clear practice sets attempts & subtopics progress",
                        onClearClick = { clearCategoryTarget = "SETS" },
                        burgundyTextPrimary = burgundyTextPrimary,
                        burgundyTextSecondary = burgundyTextSecondary,
                        champagneGoldBorder = champagneGoldBorder,
                        iconCircleBg = iconCircleBg
                    )

                    ClearCategorySectionItem(
                        title = "3. Current Affairs Progress",
                        subtitle = "Clear current affairs practice & quiz history",
                        onClearClick = { clearCategoryTarget = "CURRENT_AFFAIRS" },
                        burgundyTextPrimary = burgundyTextPrimary,
                        burgundyTextSecondary = burgundyTextSecondary,
                        champagneGoldBorder = champagneGoldBorder,
                        iconCircleBg = iconCircleBg
                    )

                    ClearCategorySectionItem(
                        title = "4. Mock Tests Progress",
                        subtitle = "Clear mock test attempts, scores & results",
                        onClearClick = { clearCategoryTarget = "MOCK_TESTS" },
                        burgundyTextPrimary = burgundyTextPrimary,
                        burgundyTextSecondary = burgundyTextSecondary,
                        champagneGoldBorder = champagneGoldBorder,
                        iconCircleBg = iconCircleBg
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showClearProgressDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = burgundyTextPrimary)
                ) {
                    Text("Close", color = Color.White)
                }
            }
        )
    }

    // INDIVIDUAL CLEAR CONFIRMATION DIALOG
    if (clearCategoryTarget != null) {
        val targetTitle = when (clearCategoryTarget) {
            "ALL" -> "All Practice Data"
            "SETS" -> "Sets & Subtopics Progress"
            "CURRENT_AFFAIRS" -> "Current Affairs Progress"
            "MOCK_TESTS" -> "Mock Tests Progress"
            else -> "Progress Data"
        }
        AlertDialog(
            onDismissRequest = { clearCategoryTarget = null },
            containerColor = creamCardBg,
            title = {
                Text(
                    text = "Confirm Reset: $targetTitle?",
                    fontWeight = FontWeight.Bold,
                    color = burgundyTextPrimary,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to permanently reset $targetTitle for ${config.appName.ifBlank { "this Exam App" }}?\n\nThis clears only practice progress and attempt history for this Exam App. Your account, subscription, saved questions and study content remain unchanged. This action cannot be undone.",
                    fontSize = 13.5.sp,
                    color = burgundyTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cat = clearCategoryTarget
                        clearCategoryTarget = null
                        showClearProgressDialog = false
                        scope.launch {
                            try {
                                val successMessage = when (cat) {
                                    "ALL" -> {
                                        userProgressRepo.clearAllUserProgress(config.appId)
                                        com.example.util.PracticeSessionManager.clearSessionsForApp(context, config.appId)
                                        "Practice progress and performance history reset for this Exam App."
                                    }
                                    "SETS" -> {
                                        userProgressRepo.clearSetsProgress(config.appId)
                                        com.example.util.PracticeSessionManager.clearSessionsForApp(
                                            context,
                                            config.appId,
                                            com.example.model.PracticeSectionType.SETS_SUBTOPICS.name
                                        )
                                        "Sets & Subtopics practice data reset successfully."
                                    }
                                    "CURRENT_AFFAIRS" -> {
                                        userProgressRepo.clearCurrentAffairsProgress(config.appId)
                                        com.example.util.PracticeSessionManager.clearSessionsForApp(
                                            context,
                                            config.appId,
                                            com.example.model.PracticeSectionType.CURRENT_AFFAIRS.name
                                        )
                                        "Current Affairs practice history reset successfully."
                                    }
                                    "MOCK_TESTS" -> {
                                        userProgressRepo.clearMockTestsProgress(config.appId)
                                        com.example.util.PracticeSessionManager.clearSessionsForApp(
                                            context,
                                            config.appId,
                                            com.example.model.PracticeSectionType.MOCK_TESTS.name
                                        )
                                        "Mock Tests progress & reports reset successfully."
                                    }
                                    else -> null
                                }
                                SampleData.testResultsState.removeAll { result ->
                                    result.appId == config.appId && when (cat) {
                                        "ALL" -> true
                                        "SETS" -> result.testType == "PRACTICE_SET"
                                        "CURRENT_AFFAIRS" -> result.testType == "CURRENT_AFFAIRS"
                                        "MOCK_TESTS" -> result.testType in setOf(
                                            "MOCK_TEST",
                                            "FULL_LENGTH",
                                            "SUBJECT_WISE",
                                            "UNIT_WISE",
                                            "TOPIC_WISE"
                                        )
                                        else -> false
                                    }
                                }
                                successMessage?.let { snackbarHostState.showSnackbar(it) }
                            } catch (error: kotlinx.coroutines.CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                android.util.Log.e("UserProfileScreen", "Failed to reset practice data for ${config.appId}", error)
                                snackbarHostState.showSnackbar("Could not reset practice data. Please try again.")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF991B1B))
                ) {
                    Text("Confirm Reset", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { clearCategoryTarget = null }) {
                    Text("Cancel", color = burgundyTextSecondary)
                }
            }
        )
    }

    // DIALOG 8: CHANGE / PREVIEW / RESET PROFILE PICTURE DIALOG
    if (showProfilePictureDialog) {
        val stagedBitmap = remember(stagedProfileImage) {
            stagedProfileImage?.let { img ->
                BitmapFactory.decodeByteArray(img.bytes, 0, img.bytes.size)?.asImageBitmap()
            }
        }
        Dialog(
            onDismissRequest = {
                if (!isUploadingProfilePic) {
                    stagedProfileImage = null
                    profilePicValidationError = null
                    showProfilePictureDialog = false
                }
            }
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("change_profile_picture_dialog"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = creamCardBg),
                border = BorderStroke(1.5.dp, champagneGoldBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Change Profile Photo",
                        style = TextStyle(
                            fontFamily = displayFont,
                            fontSize = 17.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.15).sp,
                            color = burgundyTextPrimary,
                            platformStyle = compactPlatformStyle
                        )
                    )

                    Text(
                        text = if (userProfile.isLoggedIn) {
                            "Custom photos stay private to this app and are never overwritten by Admin defaults."
                        } else {
                            "Sign in to save a custom photo to your account."
                        },
                        style = TextStyle(
                            fontFamily = bodyFont,
                            fontSize = 11.5.sp,
                            lineHeight = 15.5.sp,
                            color = burgundyTextSecondary,
                            textAlign = TextAlign.Center,
                            platformStyle = compactPlatformStyle
                        )
                    )

                    // Prominent High-Res Circular Preview
                    val dialogPreviewRequest = remember(effectiveProfileImageUrl, context) {
                        effectiveProfileImageUrl?.takeIf { it.isNotBlank() }?.let { url ->
                            ImageRequest.Builder(context)
                                .data(url)
                                .crossfade(true)
                                .precision(Precision.EXACT)
                                .build()
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(156.dp)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(champagneGoldBorder, Color(0xFFF3DDB0), goldBadgeColor)
                                )
                            )
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(creamCardBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(146.dp)
                                .clip(CircleShape),
                            shape = CircleShape,
                            color = iconCircleBg,
                            border = BorderStroke(2.dp, champagneGoldBorder.copy(alpha = 0.8f))
                        ) {
                            when {
                                stagedBitmap != null -> {
                                    Image(
                                        bitmap = stagedBitmap,
                                        contentDescription = "Selected Profile Picture Preview",
                                        contentScale = ContentScale.Crop,
                                        filterQuality = FilterQuality.High,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                }
                                !effectiveProfileImageUrl.isNullOrBlank() -> {
                                    com.example.ui.components.AppFhdImage(
                                        imageUrl = effectiveProfileImageUrl,
                                        contentDescription = "Current Profile Picture",
                                        contentScale = ContentScale.Crop,
                                        cacheBustKey = "profile_preview_${effectiveProfileImageUrl.hashCode()}",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                }
                                else -> {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = "Default Profile Avatar",
                                            tint = burgundyTextPrimary,
                                            modifier = Modifier.size(68.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Status & Format badge
                    val previewStatusLabel = when {
                        stagedProfileImage != null -> "Preview Ready • ${stagedProfileImage!!.extension.uppercase()} (${stagedProfileImage!!.formattedSize})"
                        isUsingCustomProfilePic -> "Active: Custom Profile Picture"
                        adminDefaultProfileUrl != null -> "Active: ${config.appName.ifBlank { "App" }} Admin Default"
                        else -> "Active: Standard Default Avatar"
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = iconCircleBg,
                        border = BorderStroke(1.dp, champagneGoldBorder)
                    ) {
                        Text(
                            text = previewStatusLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = burgundyTextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Text(
                        text = "Supported: JPEG, PNG, WebP • Max 5 MB",
                        fontSize = 11.sp,
                        color = burgundyTextSecondary
                    )

                    if (!profilePicValidationError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF2F2),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = profilePicValidationError!!,
                                fontSize = 11.5.sp,
                                color = Color(0xFF991B1B),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (isUploadingProfilePic) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { (profilePicUploadProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = burgundyTextPrimary,
                                trackColor = iconCircleBg
                            )
                            Text(
                                text = "Updating profile picture… ${profilePicUploadProgress.toInt()}%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = burgundyTextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!userProfile.isLoggedIn) {
                                    showProfilePictureDialog = false
                                    onNavigateToLogin()
                                } else {
                                    imagePickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            },
                            enabled = !isUploadingProfilePic,
                            border = BorderStroke(1.dp, champagneGoldBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("choose_profile_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = burgundyTextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (userProfile.isLoggedIn) "Choose" else "Sign In",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = burgundyTextPrimary
                            )
                        }

                        Button(
                            onClick = {
                                val validated = stagedProfileImage ?: return@Button
                                isUploadingProfilePic = true
                                profilePicUploadProgress = 5f
                                profilePicValidationError = null
                                scope.launch {
                                    val result = AppProfilePictureManager.uploadAndSaveUserCustomPicture(
                                        context = context,
                                        validated = validated,
                                        onProgress = { pct -> profilePicUploadProgress = pct }
                                    )
                                    isUploadingProfilePic = false
                                    result.onSuccess {
                                        stagedProfileImage = null
                                        showProfilePictureDialog = false
                                        snackbarHostState.showSnackbar("Custom profile picture saved!")
                                    }.onFailure { err ->
                                        profilePicValidationError = err.localizedMessage ?: "Upload failed. Please try again."
                                    }
                                }
                            },
                            enabled = stagedProfileImage != null && !isUploadingProfilePic && userProfile.isLoggedIn,
                            colors = ButtonDefaults.buttonColors(containerColor = burgundyTextPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("save_profile_photo_button")
                        ) {
                            Text(
                                text = "Save Photo",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    if (isUsingCustomProfilePic && userProfile.isLoggedIn) {
                        OutlinedButton(
                            onClick = {
                                isUploadingProfilePic = true
                                profilePicUploadProgress = 50f
                                profilePicValidationError = null
                                scope.launch {
                                    val result = AppProfilePictureManager.removeOrResetUserPictureToDefault(context)
                                    isUploadingProfilePic = false
                                    result.onSuccess { defaultUrl ->
                                        stagedProfileImage = null
                                        showProfilePictureDialog = false
                                        val msg = if (!defaultUrl.isNullOrBlank()) {
                                            "Reset to ${config.appName.ifBlank { "App" }} Admin default picture."
                                        } else {
                                            "Custom profile picture removed."
                                        }
                                        snackbarHostState.showSnackbar(msg)
                                    }.onFailure { err ->
                                        profilePicValidationError = err.localizedMessage ?: "Unable to reset profile picture."
                                    }
                                }
                            },
                            enabled = !isUploadingProfilePic,
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF991B1B)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("reset_profile_photo_to_default_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Restore,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (adminDefaultProfileUrl != null) "Remove & Reset to Admin Default" else "Remove Custom Photo",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            stagedProfileImage = null
                            profilePicValidationError = null
                            showProfilePictureDialog = false
                        },
                        enabled = !isUploadingProfilePic,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("cancel_profile_photo_dialog_button")
                    ) {
                        Text("Cancel", color = burgundyTextSecondary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClearCategorySectionItem(
    title: String,
    subtitle: String,
    onClearClick: () -> Unit,
    burgundyTextPrimary: Color,
    burgundyTextSecondary: Color,
    champagneGoldBorder: Color,
    iconCircleBg: Color
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = iconCircleBg,
        border = BorderStroke(0.9.dp, champagneGoldBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = TextStyle(
                        fontFamily = ProfileTypography.uiFont,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.1).sp,
                        color = burgundyTextPrimary,
                        platformStyle = ProfileTypography.compactPlatformStyle
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = TextStyle(
                        fontFamily = ProfileTypography.bodyFont,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = burgundyTextSecondary,
                        platformStyle = ProfileTypography.compactPlatformStyle
                    )
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onClearClick,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF991B1B),
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
            ) {
                Text(
                    text = "Clear",
                    style = TextStyle(
                        fontFamily = ProfileTypography.uiFont,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                        platformStyle = ProfileTypography.compactPlatformStyle
                    )
                )
            }
        }
    }
}

@Composable
private fun ProfileDetailChip(
    icon: ImageVector,
    text: String,
    burgundyTextPrimary: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = burgundyTextPrimary.copy(alpha = 0.85f),
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = TextStyle(
                fontFamily = ProfileTypography.bodyFont,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp,
                color = burgundyTextPrimary,
                platformStyle = ProfileTypography.compactPlatformStyle
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PremiumOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    creamCardBg: Color,
    champagneGoldBorder: Color,
    burgundyTextPrimary: Color,
    burgundyTextSecondary: Color,
    iconCircleBg: Color,
    burgundyIconColor: Color
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = creamCardBg),
        border = BorderStroke(1.dp, champagneGoldBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = iconCircleBg,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = burgundyIconColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = TextStyle(
                        fontFamily = ProfileTypography.uiFont,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.1).sp,
                        color = burgundyTextPrimary,
                        platformStyle = ProfileTypography.compactPlatformStyle
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = TextStyle(
                        fontFamily = ProfileTypography.bodyFont,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = burgundyTextSecondary,
                        platformStyle = ProfileTypography.compactPlatformStyle
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = burgundyTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AchievementBadgeRow(
    title: String,
    desc: String,
    isUnlocked: Boolean,
    burgundyTextPrimary: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isUnlocked) Icons.Default.CheckCircle else Icons.Default.Lock,
            contentDescription = null,
            tint = if (isUnlocked) Color(0xFF16A34A) else Color.Gray,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(9.dp))
        Column {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = ProfileTypography.uiFont,
                    fontSize = 12.5.sp,
                    lineHeight = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = burgundyTextPrimary,
                    platformStyle = ProfileTypography.compactPlatformStyle
                )
            )
            Text(
                text = desc,
                style = TextStyle(
                    fontFamily = ProfileTypography.bodyFont,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = Color.Gray,
                    platformStyle = ProfileTypography.compactPlatformStyle
                )
            )
        }
    }
}

@Composable
private fun SecurityDetailRow(
    label: String,
    status: String,
    burgundyTextPrimary: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = ProfileTypography.bodyFont,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                color = burgundyTextPrimary,
                platformStyle = ProfileTypography.compactPlatformStyle
            )
        )
        Text(
            text = status,
            style = TextStyle(
                fontFamily = ProfileTypography.uiFont,
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                color = Color(0xFF16A34A),
                platformStyle = ProfileTypography.compactPlatformStyle
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LegalDocumentViewerWrapper(
    doc: LegalDocument,
    appName: String,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFDF0F4))
    ) {
        val legalTheme = com.example.ui.components.PremiumHeaderThemes.forLegalSection(
            doc.type,
            fallback = com.example.ui.components.PremiumHeaderThemes.ProfileLegalViewer
        )
        com.example.ui.components.PremiumPastelHeaderSurface(
            theme = legalTheme,
            modifier = Modifier.testTag("profile_legal_top_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = legalTheme.buttonBgColor,
                        border = BorderStroke(1.dp, legalTheme.buttonBorderColor),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = legalTheme.inkColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Text(
                    text = doc.title,
                    style = TextStyle(
                        fontFamily = ProfileTypography.displayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp,
                        lineHeight = 20.sp,
                        color = legalTheme.inkColor,
                        platformStyle = ProfileTypography.compactPlatformStyle
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = doc.content,
                style = TextStyle(
                    fontFamily = ProfileTypography.bodyFont,
                    fontSize = 12.5.sp,
                    lineHeight = 18.5.sp,
                    color = Color(0xFF581825),
                    platformStyle = ProfileTypography.compactPlatformStyle
                )
            )
        }
    }
}
