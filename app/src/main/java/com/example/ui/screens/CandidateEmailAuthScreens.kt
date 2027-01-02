package com.example.ui.screens

import android.util.Log
import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SampleData
import com.example.model.AdminUserModel
import com.example.model.TenantAuthBinding
import com.example.model.UserAccountStatus
import com.example.ui.components.AuthFlowType
import com.example.ui.components.AuthHeritageCarouselSection
import com.example.ui.components.AuthLoadingPhase
import com.example.ui.components.LOGIN_CAROUSEL_AUTO_SCROLL_DELAY_MS
import com.example.ui.components.LuxuryAuthPalette
import com.example.ui.components.LuxuryInlineAuthStatusStrip
import com.example.ui.components.LuxurySilkShimmerOverlay
import com.example.ui.components.PremiumRainbowLoader
import com.example.ui.components.RainbowLoaderSize
import com.example.ui.components.loginScreenCarouselHeight
import com.example.ui.components.loginScreenCarouselWidth
import com.example.ui.components.loginScreenHorizontalPadding
import com.example.ui.components.loginScreenMaxContentWidth
import com.example.util.AuthActionableAlert
import com.example.util.FirebaseAuthErrorHandler
import com.example.util.FirebaseSyncManager
import com.example.util.TenantAuthManager
import com.example.util.UserMetadataManager
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class CandidateAuthSubScreen {
    MAIN_LOGIN,
    EMAIL_LOGIN,
    EMAIL_SIGN_UP,
    FORGOT_PASSWORD
}

/**
 * Shared visual design tokens matching the Sign In screen (`CandidateGmailLoginContent`).
 */
internal object LearningAcademyAuthDesign {
    val RoyalNavy = Color(0xFF0A2B7E)
    val VibrantOrange = Color(0xFFEF6A1F)
    val LeadingIconOrange = Color(0xFFEF5B14)
    val SoftDividerOrange = Color(0xFFF39652)
    val CreamCardSurface = Color(0xFFFFF8EE).copy(alpha = 0.94f)
    val CreamCardBorder = Color.White.copy(alpha = 0.92f)
    val InputIdleBorder = Color(0xFFE7D7C4)
    val InputPlaceholderInk = Color(0xFF7B736A)
    val InputValueInk = Color(0xFF1E293B)
    val MutedBodyInk = Color(0xFF334155)
    val DeepTeal = Color(0xFF04968F)

    val ExamBadgeGradient = Brush.verticalGradient(
        listOf(
            Color(0xFFFA7A1E),
            Color(0xFFE7490E),
            Color(0xFFC82803)
        )
    )

    val PrimaryActionGradient = Brush.verticalGradient(
        listOf(
            Color(0xFF15CBBF),
            Color(0xFF04968F),
            Color(0xFF006B6C)
        )
    )

    fun resolveExamBadgeTitle(appId: String, appName: String): String {
        val activeApp = SampleData.getActiveApp()
        val normalizedId = TenantAuthManager.normalizeInternalAppId(appId)
        val rawTitle = when {
            normalizedId == TenantAuthBinding.DEFAULT_INTERNAL_TENANT_ID -> "APPSC GROUP-2"
            appName.contains("APPSC", ignoreCase = true) && appName.contains("Group", ignoreCase = true) -> "APPSC GROUP-2"
            activeApp.shortName.isNotBlank() -> activeApp.shortName.uppercase()
            appName.isNotBlank() -> appName.substringBefore("(").trim().uppercase()
            activeApp.name.isNotBlank() -> activeApp.name.substringBefore("(").trim().uppercase()
            else -> "APPSC GROUP-2"
        }
        return rawTitle.ifBlank { "APPSC GROUP-2" }
    }
}

/**
 * Applies the exact warm peach-to-soft-teal gradient and radial ambient glow background
 * from the Sign In screen so standalone rendering and sub-screen transitions share identical backgrounds.
 */
internal fun Modifier.learningAcademyAuthBackground(): Modifier = this.drawBehind {
    drawRect(
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.00f to Color(0xFFFF8638),
                0.22f to Color(0xFFFFB27D),
                0.48f to Color(0xFFFFEAD8),
                0.74f to Color(0xFFFDBB8A),
                1.00f to Color(0xFF7ED8C8)
            ),
            start = Offset(0f, 0f),
            end = Offset(size.width, size.height)
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF56C9BA).copy(alpha = 0.56f),
                Color(0xFF8BE2D4).copy(alpha = 0.24f),
                Color.Transparent
            ),
            center = Offset(size.width * 0.96f, size.height * 0.08f),
            radius = size.maxDimension * 0.62f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF4EC7B8).copy(alpha = 0.52f),
                Color(0xFF8ADFD2).copy(alpha = 0.22f),
                Color.Transparent
            ),
            center = Offset(size.width * 0.04f, size.height * 0.95f),
            radius = size.maxDimension * 0.58f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFF7A30).copy(alpha = 0.42f),
                Color(0xFFFF9B63).copy(alpha = 0.16f),
                Color.Transparent
            ),
            center = Offset(size.width * 0.94f, size.height * 0.90f),
            radius = size.maxDimension * 0.52f
        )
    )
}

/**
 * Helper managing Firebase Authentication (Google One Tap, Email/Password Login,
 * Registration, Email Verification, Password Recovery, Safe Account Linking,
 * and Cloud Firestore User Profile & Subscription Preservation).
 */
object CandidateFirebaseAuthHelper {

    private val _authAndMetadataReady = MutableStateFlow(false)
    val authAndMetadataReadyFlow: StateFlow<Boolean> = _authAndMetadataReady.asStateFlow()

    /**
     * Preserves existing user profiles, subscription details, payment records,
     * learning progress, bookmarks, and practice history using Firebase UID as the
     * primary user identifier without overwriting existing user data.
     */
    fun finalizeAuthenticatedUserSession(
        firebaseUser: FirebaseUser?,
        fallbackEmail: String,
        fallbackName: String,
        appId: String,
        appName: String,
        onComplete: () -> Unit,
        onTenantValidationFailed: (String) -> Unit = {}
    ) {
        _authAndMetadataReady.value = false
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        UserMetadataManager.orchestrateAuthAndFirestoreSync(
            firebaseUser = firebaseUser,
            fallbackEmail = fallbackEmail,
            fallbackName = fallbackName,
            appId = normalizedAppId,
            appName = appName,
            onComplete = { synchronizedProfile ->
                registerAdminUserEntry(
                    uid = synchronizedProfile.activeSessionId ?: "uid_${synchronizedProfile.email.hashCode()}",
                    appId = normalizedAppId,
                    name = synchronizedProfile.name,
                    email = synchronizedProfile.email,
                    phone = synchronizedProfile.phone,
                    isSubscribed = synchronizedProfile.isProSubscribed,
                    planTitle = synchronizedProfile.proPlanName,
                    expiry = synchronizedProfile.expiresAt
                )
                _authAndMetadataReady.value = true
                onComplete()
            },
            onTenantValidationFailed = { reason ->
                _authAndMetadataReady.value = false
                onTenantValidationFailed(reason)
            }
        )
    }

    private fun registerAdminUserEntry(
        uid: String,
        appId: String,
        name: String,
        email: String,
        phone: String,
        isSubscribed: Boolean,
        planTitle: String,
        expiry: Long
    ) {
        val normalizedAppId = TenantAuthManager.normalizeInternalAppId(appId)
        val existing = SampleData.findUserByGmail(email, normalizedAppId)
        SampleData.ensureAdminUser(
            AdminUserModel(
                id = uid,
                appId = normalizedAppId,
                name = name.ifBlank { existing?.name ?: "Candidate" },
                email = email,
                phone = phone.ifBlank { existing?.phone ?: "" },
                registeredAt = existing?.registeredAt ?: System.currentTimeMillis(),
                lastActiveAt = System.currentTimeMillis(),
                isPremium = isSubscribed,
                subscriptionPlan = planTitle,
                status = existing?.status ?: UserAccountStatus.ACTIVE,
                totalMcqsAttempted = existing?.totalMcqsAttempted ?: 0,
                totalMockTestsAttempted = existing?.totalMockTestsAttempted ?: 0,
                averageAccuracy = existing?.averageAccuracy ?: 0.0,
                activatedAt = existing?.activatedAt ?: System.currentTimeMillis(),
                expiresAt = expiry
            )
        )
    }
}

/**
 * Shared responsive authentication screen scaffold matching the Sign In screen design language:
 * - Warm peach-to-teal background gradient
 * - Centered "Learning Academy" brand title in Royal Navy
 * - Vibrant orange-red exam pill badge with white border
 * - Top-left circular Back button & top-right circular Login Help icon button
 * - Prominent student image carousel with white border, nav arrows, and page indicator dots
 * - Soft cream main authentication card with white border & elevation
 */
@Composable
private fun LearningAcademyAuthScreenScaffold(
    appId: String,
    appName: String,
    screenTestTag: String,
    cardTestTag: String,
    backButtonTestTag: String,
    onBackClick: () -> Unit,
    onSupportClick: (() -> Unit)? = null,
    cardContent: @Composable ColumnScope.(isTabletOrDesktop: Boolean, isCompactHeight: Boolean) -> Unit
) {
    val resolvedExamBadgeTitle = remember(appId, appName) {
        LearningAcademyAuthDesign.resolveExamBadgeTitle(appId, appName)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .learningAcademyAuthBackground()
    ) {
        val viewportHeight = maxHeight
        val isCompactHeight = maxHeight < 700.dp
        val isTabletOrDesktop = maxWidth >= 600.dp

        val maxContentWidth = loginScreenMaxContentWidth(maxWidth)
        val horizontalPadding = loginScreenHorizontalPadding(maxWidth)
        val verticalPadding = when {
            isTabletOrDesktop -> 20.dp
            isCompactHeight -> 10.dp
            else -> 14.dp
        }
        val sectionGap = when {
            isTabletOrDesktop -> 14.dp
            isCompactHeight -> 10.dp
            else -> 12.dp
        }
        val carouselHeight = loginScreenCarouselHeight(maxWidth, viewportHeight)
        val carouselWidth = loginScreenCarouselWidth(maxWidth)
        val titleFontSize = when {
            isTabletOrDesktop -> 34.sp
            isCompactHeight -> 27.sp
            else -> 30.sp
        }
        val badgeFontSize = when {
            isTabletOrDesktop -> 23.sp
            isCompactHeight -> 19.sp
            else -> 21.sp
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .testTag(screenTestTag),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = maxContentWidth),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(sectionGap)
                ) {
                    // 1. HEADER: Centered "Learning Academy" + Exam Pill Badge + Top-Left Back + Top-Right Help
                    Box(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.login_brand_title),
                                color = LearningAcademyAuthDesign.RoyalNavy,
                                fontSize = titleFontSize,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 52.dp)
                                    .testTag("login_brand_title")
                            )

                            Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 9.dp))

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Transparent,
                                border = BorderStroke(2.2.dp, Color.White),
                                shadowElevation = 6.dp,
                                modifier = Modifier.testTag("login_exam_badge")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(LearningAcademyAuthDesign.ExamBadgeGradient)
                                        .padding(
                                            horizontal = if (isTabletOrDesktop) 36.dp else 30.dp,
                                            vertical = if (isCompactHeight) 7.dp else 9.dp
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = resolvedExamBadgeTitle,
                                        color = Color.White,
                                        fontSize = badgeFontSize,
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.8.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Top-Left Back Button (48dp accessible touch target)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(CircleShape)
                                .clickable { onBackClick() }
                                .testTag(backButtonTestTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                border = BorderStroke(1.8.dp, LearningAcademyAuthDesign.VibrantOrange),
                                shadowElevation = 5.dp,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back to Login",
                                        tint = LearningAcademyAuthDesign.RoyalNavy,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }

                        // Top-Right Login Help Button (when wired)
                        if (onSupportClick != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable { onSupportClick() }
                                    .testTag("login_help_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White,
                                    border = BorderStroke(1.8.dp, LearningAcademyAuthDesign.VibrantOrange),
                                    shadowElevation = 5.dp,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.SupportAgent,
                                            contentDescription = stringResource(R.string.login_help_content_description),
                                            tint = LearningAcademyAuthDesign.RoyalNavy,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. PROMINENT STUDENT IMAGE CAROUSEL (identical size, aspect ratio, and layout as Sign In screen)
                    AuthHeritageCarouselSection(
                        appId = appId,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = carouselWidth),
                        carouselHeight = carouselHeight,
                        compactMode = false,
                        initialPageIndex = 0,
                        referenceStyle = true,
                        autoScrollDelayMs = LOGIN_CAROUSEL_AUTO_SCROLL_DELAY_MS
                    )

                    // 3. SOFT CREAM AUTHENTICATION CARD
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = LearningAcademyAuthDesign.CreamCardSurface,
                        border = BorderStroke(1.6.dp, LearningAcademyAuthDesign.CreamCardBorder),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(cardTestTag)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = if (isTabletOrDesktop) 22.dp else 16.dp,
                                    vertical = if (isTabletOrDesktop) 18.dp else 12.dp
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (isTabletOrDesktop) 12.dp else 8.dp)
                        ) {
                            cardContent(isTabletOrDesktop, isCompactHeight)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pill header badge inside the soft cream authentication card.
 */
@Composable
private fun LearningAcademyAuthSectionPillHeader(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.White,
            border = BorderStroke(1.4.dp, LearningAcademyAuthDesign.VibrantOrange.copy(alpha = 0.65f)),
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = LearningAcademyAuthDesign.LeadingIconOrange,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    color = LearningAcademyAuthDesign.RoyalNavy,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
            }
        }

        Text(
            text = subtitle,
            color = LearningAcademyAuthDesign.MutedBodyInk,
            fontSize = 12.5.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            lineHeight = 16.5.sp
        )
    }
}

/**
 * Pill-shaped input field matching the exact Sign In screen input styling:
 * - RoundedCornerShape(50) white surface with warm cream/orange focus border and shadow
 * - Leading orange icon (`Color(0xFFEF5B14)`)
 * - Vertical soft orange divider (`Color(0xFFF39652)`)
 * - Clean `BasicTextField` with placeholder and optional password visibility toggle
 */
@Composable
private fun LearningAcademyAuthPillInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    leadingIconContentDescription: String,
    inputTestTag: String,
    enabled: Boolean = true,
    isTabletOrDesktop: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White,
        border = BorderStroke(
            width = if (isFocused) 1.6.dp else 1.2.dp,
            color = if (isFocused) LearningAcademyAuthDesign.VibrantOrange else LearningAcademyAuthDesign.InputIdleBorder
        ),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isTabletOrDesktop) 52.dp else 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 16.dp,
                    end = if (trailingContent != null) 4.dp else 16.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = leadingIconContentDescription,
                tint = LearningAcademyAuthDesign.LeadingIconOrange,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .width(1.2.dp)
                    .height(22.dp)
                    .background(LearningAcademyAuthDesign.SoftDividerOrange)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = LearningAcademyAuthDesign.InputPlaceholderInk,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    visualTransformation = visualTransformation,
                    textStyle = TextStyle(
                        color = LearningAcademyAuthDesign.InputValueInk,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(LearningAcademyAuthDesign.VibrantOrange),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                        .testTag(inputTestTag)
                )
            }
            if (trailingContent != null) {
                trailingContent()
            }
        }
    }
}

/**
 * Primary teal-turquoise gradient pill action button matching the Sign In screen's "Sign In" button.
 */
@Composable
private fun LearningAcademyAuthPrimaryButton(
    text: String,
    loadingText: String,
    icon: ImageVector,
    isLoading: Boolean,
    authPhase: AuthLoadingPhase,
    buttonTestTag: String,
    spinnerTestTag: String,
    isTabletOrDesktop: Boolean = false,
    enabled: Boolean = !isLoading,
    onClick: () -> Unit
) {
    val buttonScale by animateFloatAsState(
        targetValue = if (isLoading) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "authPrimaryBtnScale"
    )

    Surface(
        onClick = { if (!isLoading) onClick() },
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        border = BorderStroke(2.dp, Color.White),
        shadowElevation = if (isLoading) 2.dp else 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isTabletOrDesktop) 56.dp else 50.dp)
            .graphicsLayer {
                scaleX = buttonScale
                scaleY = buttonScale
            }
            .testTag(buttonTestTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LearningAcademyAuthDesign.PrimaryActionGradient),
            contentAlignment = Alignment.Center
        ) {
            LuxurySilkShimmerOverlay(
                active = isLoading && authPhase != AuthLoadingPhase.SUCCESS,
                shimmerColor = Color.White,
                modifier = Modifier.matchParentSize()
            )
            AnimatedContent(
                targetState = Pair(isLoading, authPhase),
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                label = "authPrimaryBtnContent",
                modifier = Modifier.padding(horizontal = 16.dp)
            ) { (loading, phase) ->
                if (loading || phase == AuthLoadingPhase.SUCCESS) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (phase == AuthLoadingPhase.SUCCESS) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Completed",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(20.dp)
                                    .testTag(spinnerTestTag)
                            )
                        } else {
                            PremiumRainbowLoader(
                                size = RainbowLoaderSize.SMALL,
                                customDiameter = 22.dp,
                                showHaloBackdrop = false,
                                contentDesc = loadingText,
                                testTag = spinnerTestTag
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = loadingText,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = text,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.3.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Separate Email Login Screen aligned with the Sign In screen visual design language:
 * - Email address field
 * - Password field with Show/Hide password icon
 * - Login button (Firebase Email/Password Authentication)
 * - Forgot Password link & Create Account link
 * - Resend Verification Email option when applicable
 */
@Composable
fun CandidateEmailLoginScreen(
    appName: String,
    appId: String,
    initialEmail: String = "",
    onLoginSuccess: () -> Unit,
    onNavigateToSignUp: (String) -> Unit,
    onNavigateToForgotPassword: (String) -> Unit,
    onBackToMainLogin: () -> Unit,
    onContinueWithGoogle: (String) -> Unit = { onBackToMainLogin() },
    onSupportClick: (() -> Unit)? = null
) {
    BackHandler(onBack = onBackToMainLogin)

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var email by remember { mutableStateOf(initialEmail) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var authPhase by remember { mutableStateOf(AuthLoadingPhase.IDLE) }
    val submitLock = remember { AtomicBoolean(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var unverifiedUser by remember { mutableStateOf<FirebaseUser?>(null) }
    var googleLinkedHintEmail by remember { mutableStateOf<String?>(null) }
    var googleLinkedConfirmed by remember { mutableStateOf(false) }
    var actionableAlert by remember { mutableStateOf<AuthActionableAlert?>(null) }

    fun resetLoginSubmitState() {
        isLoading = false
        authPhase = AuthLoadingPhase.IDLE
        submitLock.set(false)
    }

    // Watchdog prevents loading indicator from ever hanging indefinitely on stalled network/Auth calls
    LaunchedEffect(isLoading) {
        if (isLoading) {
            delay(15_000L)
            if (isLoading && authPhase != AuthLoadingPhase.SUCCESS) {
                resetLoginSubmitState()
                val cleanEmail = email.trim()
                val timeoutAlert = FirebaseAuthErrorHandler.buildTimeoutAlert(cleanEmail, appName)
                errorMessage = timeoutAlert.message
                actionableAlert = timeoutAlert
                if (cleanEmail.isNotBlank()) {
                    googleLinkedHintEmail = cleanEmail
                }
            }
        }
    }

    fun performEmailLogin() {
        if (isLoading || !submitLock.compareAndSet(false, true)) return
        focusManager.clearFocus()
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            submitLock.set(false)
            errorMessage = "Please enter a valid email address."
            return
        }
        if (password.length < 6) {
            submitLock.set(false)
            errorMessage = "Please enter your password (at least 6 characters)."
            return
        }

        isLoading = true
        authPhase = AuthLoadingPhase.VERIFYING
        errorMessage = null
        infoMessage = null
        googleLinkedHintEmail = null
        googleLinkedConfirmed = false
        actionableAlert = null

        val centralAuth = try {
            FirebaseSyncManager.getCentralAuth(context)
        } catch (e: Exception) {
            resetLoginSubmitState()
            val alert = FirebaseAuthErrorHandler.classifyAuthException(e, cleanEmail, appName)
            errorMessage = alert.message
            if (alert.showGoogleSignInAction) actionableAlert = alert
            return
        }

        val currentUser = centralAuth.currentUser
        val hasGoogleOnlySameTenant = currentUser != null &&
            currentUser.email.equals(cleanEmail, ignoreCase = true) &&
            TenantAuthManager.isUserValidForActiveTenant(currentUser, appId, context) &&
            currentUser.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } &&
            currentUser.providerData.none { it.providerId == EmailAuthProvider.PROVIDER_ID }

        // Do NOT attempt silent linkWithCredential or sign out a Google-only user during Email Login:
        // stop loading cleanly and guide user to Continue with Google or Reset / Set Password.
        if (hasGoogleOnlySameTenant) {
            resetLoginSubmitState()
            googleLinkedHintEmail = cleanEmail
            googleLinkedConfirmed = true
            errorMessage = null
            actionableAlert = FirebaseAuthErrorHandler.buildGoogleLinkedDetectedAlert(cleanEmail, appName)
            return
        }

        try {
            if (centralAuth.currentUser != null) {
                try {
                    centralAuth.signOut()
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            resetLoginSubmitState()
            errorMessage = "Unable to configure central authentication: ${e.localizedMessage ?: "Please try again."}"
            return
        }

        val taskHandled = AtomicBoolean(false)
        FirebaseSyncManager.signInWithEmailThenLegacy(
            appId = appId,
            context = context,
            email = cleanEmail,
            password = password,
            primaryAuth = centralAuth,
            onSuccess = { signedInUser ->
                if (!taskHandled.compareAndSet(false, true)) return@signInWithEmailThenLegacy
                if (signedInUser != null && !signedInUser.isEmailVerified) {
                    unverifiedUser = signedInUser
                }
                authPhase = AuthLoadingPhase.PREPARING_WORKSPACE
                CandidateFirebaseAuthHelper.finalizeAuthenticatedUserSession(
                    firebaseUser = signedInUser,
                    fallbackEmail = cleanEmail,
                    fallbackName = signedInUser?.displayName ?: "",
                    appId = appId,
                    appName = appName,
                    onComplete = {
                        authPhase = AuthLoadingPhase.SUCCESS
                        isLoading = false
                        submitLock.set(false)
                        onLoginSuccess()
                    },
                    onTenantValidationFailed = { err ->
                        resetLoginSubmitState()
                        errorMessage = err
                    }
                )
            },
            onFailure = { ex ->
                if (!taskHandled.compareAndSet(false, true)) return@signInWithEmailThenLegacy
                resetLoginSubmitState()
                val knownLocalTenantUser = SampleData.findUserByGmail(cleanEmail, appId) != null
                val alert = FirebaseAuthErrorHandler.classifyAuthException(
                    exception = ex,
                    email = cleanEmail,
                    appName = appName,
                    isGoogleAccountKnownInTenant = knownLocalTenantUser,
                    isSignUpFlow = false
                )
                errorMessage = alert.message
                if (alert.showGoogleSignInAction || alert.isGoogleAccountConflict) {
                    googleLinkedHintEmail = cleanEmail
                    googleLinkedConfirmed = alert.isGoogleAccountConflict
                    actionableAlert = alert
                }
                if (alert.showGoogleSignInAction && !alert.isGoogleAccountConflict) {
                    try {
                        @Suppress("DEPRECATION")
                        centralAuth.fetchSignInMethodsForEmail(cleanEmail)
                            .addOnSuccessListener { methodsResult ->
                                val methods = methodsResult.signInMethods.orEmpty()
                                if (GoogleAuthProvider.GOOGLE_SIGN_IN_METHOD in methods &&
                                    EmailAuthProvider.EMAIL_PASSWORD_SIGN_IN_METHOD !in methods
                                ) {
                                    val confirmedAlert = FirebaseAuthErrorHandler.buildGoogleLinkedDetectedAlert(cleanEmail, appName)
                                    googleLinkedHintEmail = cleanEmail
                                    googleLinkedConfirmed = true
                                    errorMessage = confirmedAlert.message
                                    actionableAlert = confirmedAlert
                                }
                            }
                    } catch (_: Exception) {}
                }
            }
        )
    }

    LearningAcademyAuthScreenScaffold(
        appId = appId,
        appName = appName,
        screenTestTag = "email_login_screen",
        cardTestTag = "email_login_card",
        backButtonTestTag = "email_login_back_button",
        onBackClick = onBackToMainLogin,
        onSupportClick = onSupportClick
    ) { isTabletOrDesktop, _ ->
        LearningAcademyAuthSectionPillHeader(
            icon = Icons.Outlined.MailOutline,
            title = "EMAIL LOGIN",
            subtitle = "Sign in with your registered Email & Password"
        )

        val currentError = errorMessage
        if (currentError != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFFEF2F2),
                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFB91C1C),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = currentError,
                        color = Color(0xFF991B1B),
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        val currentInfo = infoMessage
        if (currentInfo != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFECFDF5),
                border = BorderStroke(1.1.dp, Color(0xFF10B981)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF059669),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = currentInfo,
                        color = Color(0xFF065F46),
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        val hintEmail = googleLinkedHintEmail
        if (hintEmail != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFFFF7ED),
                border = BorderStroke(1.3.dp, LearningAcademyAuthDesign.VibrantOrange.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("google_linked_guidance_card")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = LearningAcademyAuthDesign.LeadingIconOrange,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (googleLinkedConfirmed) {
                                "Google-Linked Account Detected"
                            } else {
                                "Previously Used Google Sign-In?"
                            },
                            color = LearningAcademyAuthDesign.RoyalNavy,
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Text(
                        text = "If $hintEmail was registered with Google Sign-In, sign in with Google directly or reset your password to add an email login.",
                        color = LearningAcademyAuthDesign.MutedBodyInk,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.SansSerif,
                        lineHeight = 15.5.sp
                    )
                    val targetEmail = hintEmail.ifBlank { email.trim() }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onContinueWithGoogle(targetEmail) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LearningAcademyAuthDesign.RoyalNavy,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("guidance_continue_google_button")
                        ) {
                            Text(
                                text = "Use Google Sign-In",
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = { onNavigateToForgotPassword(targetEmail) },
                            border = BorderStroke(1.3.dp, LearningAcademyAuthDesign.VibrantOrange),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("guidance_reset_password_button")
                        ) {
                            Text(
                                text = "Reset / Set Password",
                                color = LearningAcademyAuthDesign.RoyalNavy,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Email Address Input (Pill-shaped matching Sign In screen)
        LearningAcademyAuthPillInputField(
            value = email,
            onValueChange = {
                email = it
                errorMessage = null
                googleLinkedHintEmail = null
                googleLinkedConfirmed = false
            },
            placeholder = stringResource(R.string.login_email_placeholder),
            leadingIcon = Icons.Outlined.MailOutline,
            leadingIconContentDescription = "Email",
            inputTestTag = "email_login_input",
            enabled = !isLoading,
            isTabletOrDesktop = isTabletOrDesktop,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            )
        )

        // Password Input with Show/Hide Toggle
        LearningAcademyAuthPillInputField(
            value = password,
            onValueChange = {
                password = it
                errorMessage = null
            },
            placeholder = stringResource(R.string.login_password_placeholder),
            leadingIcon = Icons.Outlined.Lock,
            leadingIconContentDescription = "Password",
            inputTestTag = "email_login_password_input",
            enabled = !isLoading,
            isTabletOrDesktop = isTabletOrDesktop,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (!isLoading) performEmailLogin() }
            ),
            trailingContent = {
                IconButton(
                    onClick = { showPassword = !showPassword },
                    enabled = !isLoading,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("email_login_toggle_password")
                ) {
                    Icon(
                        imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showPassword) "Hide Password" else "Show Password",
                        tint = Color(0xFF5B6472),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        )

        val loadingLabel = when (authPhase) {
            AuthLoadingPhase.PREPARING_WORKSPACE -> "Preparing workspace…"
            AuthLoadingPhase.SUCCESS -> "Signed in securely"
            else -> "Verifying credentials…"
        }

        LearningAcademyAuthPrimaryButton(
            text = "Login with Email",
            loadingText = loadingLabel,
            icon = Icons.AutoMirrored.Filled.Login,
            isLoading = isLoading,
            authPhase = authPhase,
            buttonTestTag = "email_login_submit_button",
            spinnerTestTag = "email_login_loading_spinner",
            isTabletOrDesktop = isTabletOrDesktop,
            onClick = { performEmailLogin() }
        )

        LuxuryInlineAuthStatusStrip(
            phase = authPhase,
            flowType = AuthFlowType.EMAIL_SIGN_IN,
            appName = appName
        )

        if (unverifiedUser != null) {
            TextButton(
                onClick = {
                    unverifiedUser?.sendEmailVerification()?.addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            infoMessage = "Verification email resent to ${email.trim()}."
                        } else {
                            errorMessage = "Could not resend verification email. Please try again."
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Default.MarkEmailUnread,
                    contentDescription = null,
                    tint = LearningAcademyAuthDesign.LeadingIconOrange,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Resend Verification Email",
                    color = LearningAcademyAuthDesign.RoyalNavy,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline
                )
            }
        }

        // Bottom Links Row: Create an Account | Forgot Password? (matching Sign In screen)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isLoading) { onNavigateToSignUp(email) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 6.dp)
                    .testTag("email_login_create_account_link")
            ) {
                Icon(
                    imageVector = Icons.Outlined.PersonAddAlt,
                    contentDescription = null,
                    tint = LearningAcademyAuthDesign.RoyalNavy,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Create New Account (Sign Up)",
                    color = LearningAcademyAuthDesign.RoyalNavy,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isLoading) { onNavigateToForgotPassword(email) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 6.dp)
                    .testTag("email_login_forgot_password_link")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Key,
                    contentDescription = null,
                    tint = LearningAcademyAuthDesign.LeadingIconOrange,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Forgot Password?",
                    color = LearningAcademyAuthDesign.RoyalNavy,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        TextButton(
            onClick = onBackToMainLogin,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = LearningAcademyAuthDesign.RoyalNavy,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Back to Candidate Login Options",
                color = LearningAcademyAuthDesign.RoyalNavy,
                fontSize = 12.5.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold
            )
        }
    }

    actionableAlert?.let { alert ->
        AuthActionableAlertDialog(
            alert = alert,
            onDismiss = { actionableAlert = null },
            onSignInWithGoogle = { targetEmail ->
                actionableAlert = null
                onContinueWithGoogle(targetEmail)
            },
            onResetPassword = { targetEmail ->
                actionableAlert = null
                onNavigateToForgotPassword(targetEmail)
            },
            onCreateAccount = { targetEmail ->
                actionableAlert = null
                onNavigateToSignUp(targetEmail)
            }
        )
    }
}

/**
 * Create an Account (Registration) Screen updated to match the exact visual design language
 * of the Sign In screen while preserving all existing validations, Firebase account creation,
 * email verification, resend verification email, and safe account linking.
 */
@Composable
fun CandidateEmailSignUpScreen(
    appName: String,
    appId: String,
    initialEmail: String = "",
    onSignUpComplete: () -> Unit,
    onBackToLogin: (String) -> Unit,
    onContinueWithGoogle: (String) -> Unit = { onBackToLogin(it) },
    onNavigateToForgotPassword: (String) -> Unit = { onBackToLogin(it) },
    onSupportClick: (() -> Unit)? = null
) {
    var email by remember { mutableStateOf(initialEmail) }
    BackHandler { onBackToLogin(email) }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var fullName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var authPhase by remember { mutableStateOf(AuthLoadingPhase.IDLE) }
    val submitLock = remember { AtomicBoolean(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var actionableAlert by remember { mutableStateOf<AuthActionableAlert?>(null) }
    var createdUser by remember { mutableStateOf<FirebaseUser?>(null) }
    var verificationEmailSent by remember { mutableStateOf(false) }
    var resendStatusMessage by remember { mutableStateOf<String?>(null) }
    var verificationEmailError by remember { mutableStateOf(false) }

    fun resetSignUpSubmitState() {
        isLoading = false
        authPhase = AuthLoadingPhase.IDLE
        submitLock.set(false)
    }

    // Watchdog prevents Sign-Up loading indicator from hanging indefinitely
    LaunchedEffect(isLoading) {
        if (isLoading) {
            delay(15_000L)
            if (isLoading) {
                resetSignUpSubmitState()
                val timeoutAlert = FirebaseAuthErrorHandler.buildTimeoutAlert(email.trim(), appName, isSignUpFlow = true)
                errorMessage = timeoutAlert.message
                actionableAlert = timeoutAlert
            }
        }
    }

    fun completeRegistration(user: FirebaseUser) {
        authPhase = AuthLoadingPhase.PREPARING_WORKSPACE
        val profileUpdates = UserProfileChangeRequest.Builder()
            .setDisplayName(fullName.trim())
            .build()
        user.updateProfile(profileUpdates)
            .addOnCompleteListener { profileTask ->
                if (!profileTask.isSuccessful) {
                    Log.w("CandidateEmailAuth", "Could not update the new user's display name", profileTask.exception)
                }
                user.sendEmailVerification()
                    .addOnCompleteListener { verificationTask ->
                        CandidateFirebaseAuthHelper.finalizeAuthenticatedUserSession(
                            firebaseUser = user,
                            fallbackEmail = email.trim(),
                            fallbackName = fullName.trim(),
                            appId = appId,
                            appName = appName,
                            onComplete = {
                                resetSignUpSubmitState()
                                createdUser = user
                                verificationEmailSent = verificationTask.isSuccessful
                                verificationEmailError = !verificationTask.isSuccessful
                                resendStatusMessage = null
                            },
                            onTenantValidationFailed = { err ->
                                resetSignUpSubmitState()
                                errorMessage = err
                            }
                        )
                    }
            }
    }

    fun performRegistration() {
        if (isLoading || !submitLock.compareAndSet(false, true)) return
        focusManager.clearFocus()
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()

        if (cleanName.length < 2) {
            submitLock.set(false)
            errorMessage = "Please enter your full name."
            return
        }
        if (cleanEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            submitLock.set(false)
            errorMessage = "Please enter a valid email address."
            return
        }
        if (password.length < 6) {
            submitLock.set(false)
            errorMessage = "Password must be at least 6 characters long."
            return
        }
        if (password != confirmPassword) {
            submitLock.set(false)
            errorMessage = "Passwords do not match. Please re-check your confirmation password."
            return
        }

        isLoading = true
        authPhase = AuthLoadingPhase.VERIFYING
        errorMessage = null
        resendStatusMessage = null

        val centralAuth = try {
            FirebaseSyncManager.getCentralAuth(context)
        } catch (e: Exception) {
            resetSignUpSubmitState()
            errorMessage = "Tenant authentication setup failed: ${e.message}"
            return
        }

        val currentUser = centralAuth.currentUser
        val hasGoogleOnlySameTenant = currentUser != null &&
            currentUser.email.equals(cleanEmail, ignoreCase = true) &&
            TenantAuthManager.isUserValidForActiveTenant(currentUser, appId, context) &&
            currentUser.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } &&
            currentUser.providerData.none { it.providerId == EmailAuthProvider.PROVIDER_ID }

        fun executeCreateEmailAccount() {
            try {
                if (centralAuth.currentUser != null) {
                    try {
                        centralAuth.signOut()
                    } catch (_: Exception) {}
                }
            } catch (e: Exception) {
                resetSignUpSubmitState()
                errorMessage = "Unable to configure central authentication: ${e.localizedMessage ?: "Please try again."}"
                return
            }
            val signUpHandled = AtomicBoolean(false)
            centralAuth.createUserWithEmailAndPassword(cleanEmail, password)
                .addOnCompleteListener { task ->
                    if (!signUpHandled.compareAndSet(false, true)) return@addOnCompleteListener
                    if (task.isSuccessful) {
                        val user = task.result?.user
                        if (user == null) {
                            resetSignUpSubmitState()
                            errorMessage = "Your account could not be initialized. Please try again."
                            return@addOnCompleteListener
                        }
                        completeRegistration(user)
                    } else {
                        resetSignUpSubmitState()
                        val knownLocalUser = SampleData.findUserByGmail(cleanEmail, appId) != null
                        val alert = FirebaseAuthErrorHandler.classifyAuthException(
                            exception = task.exception,
                            email = cleanEmail,
                            appName = appName,
                            isGoogleAccountKnownInTenant = knownLocalUser,
                            isSignUpFlow = true
                        )
                        errorMessage = alert.message
                        if (alert.showGoogleSignInAction) {
                            actionableAlert = alert
                        }
                    }
                }
                .addOnCanceledListener {
                    if (signUpHandled.compareAndSet(false, true)) {
                        resetSignUpSubmitState()
                        errorMessage = "Account creation was cancelled. Please try again."
                    }
                }
        }

        // Safe account linking ONLY if user is already Google-signed-in within the exact same tenant
        if (hasGoogleOnlySameTenant) {
            val linkHandled = AtomicBoolean(false)
            val credential = EmailAuthProvider.getCredential(cleanEmail, password)
            currentUser!!.linkWithCredential(credential)
                .addOnCompleteListener { linkTask ->
                    if (!linkHandled.compareAndSet(false, true)) return@addOnCompleteListener
                    if (linkTask.isSuccessful) {
                        val user = linkTask.result?.user ?: currentUser
                        completeRegistration(user)
                    } else {
                        resetSignUpSubmitState()
                        val alert = FirebaseAuthErrorHandler.classifyAuthException(
                            exception = linkTask.exception,
                            email = cleanEmail,
                            appName = appName,
                            isGoogleAccountKnownInTenant = true,
                            isSignUpFlow = true
                        )
                        errorMessage = alert.message
                        actionableAlert = alert
                    }
                }
                .addOnCanceledListener {
                    if (linkHandled.compareAndSet(false, true)) {
                        resetSignUpSubmitState()
                        errorMessage = "Account linking was cancelled. Please try again."
                    }
                }
            return
        }

        executeCreateEmailAccount()
    }

    LearningAcademyAuthScreenScaffold(
        appId = appId,
        appName = appName,
        screenTestTag = "email_signup_screen",
        cardTestTag = "email_signup_card",
        backButtonTestTag = "signup_back_button",
        onBackClick = { onBackToLogin(email) },
        onSupportClick = onSupportClick
    ) { isTabletOrDesktop, _ ->
        LearningAcademyAuthSectionPillHeader(
            icon = Icons.Outlined.PersonAddAlt,
            title = "CREATE NEW ACCOUNT",
            subtitle = "Register your candidate profile for synced syllabus, mock tests & subscriptions"
        )

        if (createdUser != null || verificationEmailSent) {
            // Registration & Verification Sent Confirmation State
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFECFDF5),
                border = BorderStroke(1.4.dp, Color(0xFF10B981)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MarkEmailRead,
                        contentDescription = null,
                        tint = Color(0xFF059669),
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Account Created Successfully!",
                        color = Color(0xFF065F46),
                        fontSize = 16.sp,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (verificationEmailSent) {
                            "A verification link has been sent to ${email.trim()}. Please verify your email address to secure your $appName account."
                        } else {
                            "Your account was created, but its verification email has not been sent yet. Please check your connection and resend it."
                        },
                        color = if (verificationEmailSent) Color(0xFF047857) else Color(0xFF991B1B),
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.SansSerif,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )
                    val currentStatusMsg = resendStatusMessage
                    if (currentStatusMsg != null) {
                        Text(
                            text = currentStatusMsg,
                            color = if (verificationEmailError) Color(0xFF991B1B) else Color(0xFF065F46),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Surface(
                onClick = {
                    createdUser?.sendEmailVerification()?.addOnCompleteListener { task ->
                        verificationEmailError = !task.isSuccessful
                        resendStatusMessage = if (task.isSuccessful) {
                            "✓ Verification email resent to ${email.trim()}"
                        } else {
                            "Could not resend the verification email. Check your connection and try again."
                        }
                    }
                },
                shape = RoundedCornerShape(50),
                color = Color.White,
                border = BorderStroke(1.6.dp, LearningAcademyAuthDesign.VibrantOrange),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("resend_verification_email_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = LearningAcademyAuthDesign.LeadingIconOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Resend Verification Email",
                        color = LearningAcademyAuthDesign.RoyalNavy,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )
                }
            }

            LearningAcademyAuthPrimaryButton(
                text = "Continue to Preparation Portal",
                loadingText = "Opening portal…",
                icon = Icons.AutoMirrored.Filled.Login,
                isLoading = false,
                authPhase = AuthLoadingPhase.IDLE,
                buttonTestTag = "signup_continue_button",
                spinnerTestTag = "signup_continue_spinner",
                isTabletOrDesktop = isTabletOrDesktop,
                onClick = onSignUpComplete
            )
        } else {
            val currentError = errorMessage
            if (currentError != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFB91C1C),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = currentError,
                            color = Color(0xFF991B1B),
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            // 1. Full Name Input
            LearningAcademyAuthPillInputField(
                value = fullName,
                onValueChange = {
                    fullName = it
                    errorMessage = null
                },
                placeholder = "Full Name",
                leadingIcon = Icons.Outlined.Person,
                leadingIconContentDescription = "Full Name",
                inputTestTag = "signup_full_name_input",
                enabled = !isLoading,
                isTabletOrDesktop = isTabletOrDesktop,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                )
            )

            // 2. Email Address Input
            LearningAcademyAuthPillInputField(
                value = email,
                onValueChange = {
                    email = it
                    errorMessage = null
                },
                placeholder = stringResource(R.string.login_email_placeholder),
                leadingIcon = Icons.Outlined.MailOutline,
                leadingIconContentDescription = "Email Address",
                inputTestTag = "signup_email_input",
                enabled = !isLoading,
                isTabletOrDesktop = isTabletOrDesktop,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                )
            )

            // 3. Password Input
            LearningAcademyAuthPillInputField(
                value = password,
                onValueChange = {
                    password = it
                    errorMessage = null
                },
                placeholder = "Password (minimum 6 characters)",
                leadingIcon = Icons.Outlined.Lock,
                leadingIconContentDescription = "Password",
                inputTestTag = "signup_password_input",
                enabled = !isLoading,
                isTabletOrDesktop = isTabletOrDesktop,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                trailingContent = {
                    IconButton(
                        onClick = { showPassword = !showPassword },
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("signup_toggle_password")
                    ) {
                        Icon(
                            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showPassword) "Hide Password" else "Show Password",
                            tint = Color(0xFF5B6472),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )

            // 4. Confirm Password Input
            LearningAcademyAuthPillInputField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    errorMessage = null
                },
                placeholder = "Confirm Password",
                leadingIcon = Icons.Outlined.VerifiedUser,
                leadingIconContentDescription = "Confirm Password",
                inputTestTag = "signup_confirm_password_input",
                enabled = !isLoading,
                isTabletOrDesktop = isTabletOrDesktop,
                visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { if (!isLoading) performRegistration() }
                ),
                trailingContent = {
                    IconButton(
                        onClick = { showConfirmPassword = !showConfirmPassword },
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("signup_toggle_confirm_password")
                    ) {
                        Icon(
                            imageVector = if (showConfirmPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showConfirmPassword) "Hide Password" else "Show Password",
                            tint = Color(0xFF5B6472),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )

            // Create Account Button (matching Sign In screen's teal-turquoise gradient button)
            LearningAcademyAuthPrimaryButton(
                text = "Create Account",
                loadingText = if (authPhase == AuthLoadingPhase.PREPARING_WORKSPACE) {
                    "Finalizing profile…"
                } else {
                    "Creating account…"
                },
                icon = Icons.Default.PersonAddAlt1,
                isLoading = isLoading,
                authPhase = authPhase,
                buttonTestTag = "signup_submit_button",
                spinnerTestTag = "signup_loading_spinner",
                isTabletOrDesktop = isTabletOrDesktop,
                onClick = { performRegistration() }
            )

            LuxuryInlineAuthStatusStrip(
                phase = authPhase,
                flowType = AuthFlowType.EMAIL_SIGN_UP,
                appName = appName
            )
        }

        // Bottom Navigation Row (matching Sign In screen link typography & colors)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { onBackToLogin(email) },
                enabled = !isLoading,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("signup_back_to_login_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = LearningAcademyAuthDesign.RoyalNavy,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Back to Login",
                    color = LearningAcademyAuthDesign.RoyalNavy,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isLoading) { onNavigateToForgotPassword(email) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Key,
                    contentDescription = null,
                    tint = LearningAcademyAuthDesign.LeadingIconOrange,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.login_forgot_password_link),
                    color = LearningAcademyAuthDesign.RoyalNavy,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    actionableAlert?.let { alert ->
        AuthActionableAlertDialog(
            alert = alert,
            onDismiss = { actionableAlert = null },
            onSignInWithGoogle = { targetEmail ->
                actionableAlert = null
                onContinueWithGoogle(targetEmail)
            },
            onResetPassword = { targetEmail ->
                actionableAlert = null
                onNavigateToForgotPassword(targetEmail)
            }
        )
    }
}

/**
 * Forgot Password (Password Recovery) Screen updated to match the exact visual design language
 * of the Sign In screen while preserving all existing Firebase password reset email functionality,
 * privacy-preserving confirmation screen, resend option, and navigation.
 */
@Composable
fun CandidateForgotPasswordScreen(
    appId: String,
    initialEmail: String = "",
    onBackToLogin: (String) -> Unit,
    appName: String = "",
    onSupportClick: (() -> Unit)? = null
) {
    var email by remember { mutableStateOf(initialEmail) }
    BackHandler { onBackToLogin(email) }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var isLoading by remember { mutableStateOf(false) }
    var authPhase by remember { mutableStateOf(AuthLoadingPhase.IDLE) }
    val submitLock = remember { AtomicBoolean(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var resetLinkDispatched by remember { mutableStateOf(false) }
    var resendCount by remember { mutableIntStateOf(0) }

    fun resetPasswordRecoveryState() {
        isLoading = false
        authPhase = AuthLoadingPhase.IDLE
        submitLock.set(false)
    }

    // Watchdog prevents Password Recovery loading indicator from hanging indefinitely
    LaunchedEffect(isLoading) {
        if (isLoading) {
            delay(15_000L)
            if (isLoading) {
                resetPasswordRecoveryState()
                errorMessage = "Password reset request timed out. Please check your connection and try again."
            }
        }
    }

    fun sendPasswordReset(isResend: Boolean = false) {
        if (isLoading || !submitLock.compareAndSet(false, true)) return
        focusManager.clearFocus()
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            submitLock.set(false)
            errorMessage = "Please enter a valid email address."
            return
        }

        isLoading = true
        authPhase = AuthLoadingPhase.VERIFYING
        errorMessage = null

        val resetContext = context.applicationContext ?: context
        val centralAuth = try {
            FirebaseSyncManager.getCentralAuth(resetContext)
        } catch (e: Exception) {
            resetPasswordRecoveryState()
            errorMessage = "Central authentication setup failed: ${e.message}"
            return
        }
        val resetHandled = AtomicBoolean(false)
        centralAuth.sendPasswordResetEmail(cleanEmail)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    if (!resetHandled.compareAndSet(false, true)) return@addOnCompleteListener
                    resetPasswordRecoveryState()
                    // Keep the response generic so it does not disclose whether the email is registered.
                    resetLinkDispatched = true
                    if (isResend) {
                        resendCount++
                    }
                } else {
                    val legacy = try {
                        FirebaseSyncManager.getLegacyTenantAuth(appId, resetContext)
                    } catch (_: Exception) {
                        null
                    }
                    if (legacy == null) {
                        if (!resetHandled.compareAndSet(false, true)) return@addOnCompleteListener
                        resetPasswordRecoveryState()
                        errorMessage = "We couldn't send the password reset email. Check your connection and try again."
                        return@addOnCompleteListener
                    }
                    legacy.sendPasswordResetEmail(cleanEmail).addOnCompleteListener { legacyTask ->
                        if (!resetHandled.compareAndSet(false, true)) return@addOnCompleteListener
                        resetPasswordRecoveryState()
                        if (legacyTask.isSuccessful) {
                            resetLinkDispatched = true
                            if (isResend) resendCount++
                        } else {
                            errorMessage = "We couldn't send the password reset email. Check your connection and try again."
                        }
                    }
                }
            }
            .addOnCanceledListener {
                if (resetHandled.compareAndSet(false, true)) {
                    resetPasswordRecoveryState()
                    errorMessage = "Password reset request was cancelled. Please try again."
                }
            }
    }

    LearningAcademyAuthScreenScaffold(
        appId = appId,
        appName = appName,
        screenTestTag = "forgot_password_screen",
        cardTestTag = "forgot_password_card",
        backButtonTestTag = "forgot_password_back_button",
        onBackClick = { onBackToLogin(email) },
        onSupportClick = onSupportClick
    ) { isTabletOrDesktop, _ ->
        LearningAcademyAuthSectionPillHeader(
            icon = Icons.Outlined.Key,
            title = "PASSWORD RECOVERY",
            subtitle = "Enter your email address below and we will send you a secure password reset link."
        )

        if (resetLinkDispatched) {
            // Confirmation Screen (Privacy-preserving: does not disclose whether email is registered)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFECFDF5),
                border = BorderStroke(1.4.dp, Color(0xFF10B981)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MarkEmailRead,
                        contentDescription = null,
                        tint = Color(0xFF059669),
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Check Your Email Inbox",
                        color = Color(0xFF065F46),
                        fontSize = 16.sp,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "If an account is associated with ${email.trim()}, a password reset link has been sent. Please follow the instructions in the email to set a new password.",
                        color = Color(0xFF047857),
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.SansSerif,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )
                    if (errorMessage != null) {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = Color(0xFF991B1B),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (resendCount > 0) {
                        Text(
                            text = "✓ Reset link request resent ($resendCount)",
                            color = Color(0xFF065F46),
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Surface(
                onClick = { if (!isLoading) sendPasswordReset(isResend = true) },
                enabled = !isLoading,
                shape = RoundedCornerShape(50),
                color = Color.White,
                border = BorderStroke(1.6.dp, LearningAcademyAuthDesign.VibrantOrange),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("forgot_password_resend_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isLoading) {
                        PremiumRainbowLoader(
                            size = RainbowLoaderSize.SMALL,
                            customDiameter = 20.dp,
                            showHaloBackdrop = false,
                            contentDesc = "Sending reset link",
                            testTag = "forgot_password_loading_spinner"
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sending reset link…",
                            color = LearningAcademyAuthDesign.RoyalNavy,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = LearningAcademyAuthDesign.LeadingIconOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Resend Reset Link",
                            color = LearningAcademyAuthDesign.RoyalNavy,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp
                        )
                    }
                }
            }
        } else {
            val currentError = errorMessage
            if (currentError != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFB91C1C),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = currentError,
                            color = Color(0xFF991B1B),
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            // Email Address Input (Pill-shaped matching Sign In screen)
            LearningAcademyAuthPillInputField(
                value = email,
                onValueChange = {
                    email = it
                    errorMessage = null
                },
                placeholder = stringResource(R.string.login_email_placeholder),
                leadingIcon = Icons.Outlined.MailOutline,
                leadingIconContentDescription = "Email Address",
                inputTestTag = "forgot_password_email_input",
                enabled = !isLoading,
                isTabletOrDesktop = isTabletOrDesktop,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { if (!isLoading) sendPasswordReset(isResend = false) }
                )
            )

            // Send Reset Link Button (matching Sign In screen's teal-turquoise gradient button)
            LearningAcademyAuthPrimaryButton(
                text = "Send Reset Link",
                loadingText = "Sending reset link…",
                icon = Icons.Default.Send,
                isLoading = isLoading,
                authPhase = authPhase,
                buttonTestTag = "forgot_password_send_button",
                spinnerTestTag = "forgot_password_loading_spinner",
                isTabletOrDesktop = isTabletOrDesktop,
                onClick = { sendPasswordReset(isResend = false) }
            )

            LuxuryInlineAuthStatusStrip(
                phase = authPhase,
                flowType = AuthFlowType.PASSWORD_RESET,
                appName = appName.ifBlank { "Account" }
            )
        }

        // Back to Login Link
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { onBackToLogin(email) },
                enabled = !isLoading,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("forgot_password_back_to_login_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = LearningAcademyAuthDesign.RoyalNavy,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Back to Login",
                    color = LearningAcademyAuthDesign.RoyalNavy,
                    fontSize = 13.5.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun AuthActionableAlertDialog(
    alert: AuthActionableAlert,
    onDismiss: () -> Unit,
    onSignInWithGoogle: ((String) -> Unit)? = null,
    onResetPassword: ((String) -> Unit)? = null,
    onCreateAccount: ((String) -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("auth_actionable_alert_dialog"),
        containerColor = Color(0xFFFFF8EE),
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = if (alert.isGoogleAccountConflict) Icons.Default.Info else Icons.Default.WarningAmber,
                contentDescription = null,
                tint = LearningAcademyAuthDesign.LeadingIconOrange,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = alert.title,
                color = LearningAcademyAuthDesign.RoyalNavy,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = alert.message,
                    color = LearningAcademyAuthDesign.InputValueInk,
                    fontSize = 13.5.sp,
                    fontFamily = FontFamily.SansSerif,
                    lineHeight = 19.sp
                )
                if (alert.errorCode.isNotBlank() && alert.errorCode != "UNKNOWN_AUTH_ERROR") {
                    Text(
                        text = "Code: ${alert.errorCode}",
                        color = Color(0xFF64748B),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (alert.showGoogleSignInAction && onSignInWithGoogle != null) {
                        Button(
                            onClick = { onSignInWithGoogle(alert.emailHint) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LearningAcademyAuthDesign.RoyalNavy,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("alert_sign_in_with_google_button")
                        ) {
                            Text(
                                text = "Sign in with Google",
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                    if (alert.showResetPasswordAction && onResetPassword != null) {
                        OutlinedButton(
                            onClick = { onResetPassword(alert.emailHint) },
                            border = BorderStroke(1.4.dp, LearningAcademyAuthDesign.VibrantOrange),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("alert_reset_password_button")
                        ) {
                            Text(
                                text = "Reset / Set Password",
                                color = LearningAcademyAuthDesign.RoyalNavy,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                    if (alert.showCreateAccountAction && onCreateAccount != null) {
                        OutlinedButton(
                            onClick = { onCreateAccount(alert.emailHint) },
                            border = BorderStroke(1.4.dp, LearningAcademyAuthDesign.RoyalNavy),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("alert_create_account_button")
                        ) {
                            Text(
                                text = "Create New Account",
                                color = LearningAcademyAuthDesign.RoyalNavy,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("alert_dismiss_button")
            ) {
                Text(
                    text = "Close",
                    color = LearningAcademyAuthDesign.RoyalNavy,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

private fun mapFirebaseAuthError(exception: Exception?): String {
    return FirebaseAuthErrorHandler.classifyAuthException(exception).message
}
