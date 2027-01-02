package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.AuthActionableAlert

/**
 * Identifies the active authentication flow so loading labels, colors, and
 * transitions stay tailored and non-intrusive.
 */
enum class AuthFlowType {
    ONE_TAP,
    GOOGLE_STANDARD,
    EMAIL_SIGN_IN,
    EMAIL_SIGN_UP,
    PASSWORD_RESET
}

/**
 * Fine-grained authentication lifecycle phases enabling immediate tap feedback,
 * unobtrusive One-Tap handoff, and smooth entry into the app.
 */
enum class AuthLoadingPhase {
    IDLE,
    OPENING_PROMPT,
    VERIFYING,
    PREPARING_WORKSPACE,
    SUCCESS
}

/**
 * Curated luxury light palette for User Sign-In and One-Tap Login surfaces.
 * Intentionally avoids dark backgrounds and harsh pure-white screens.
 */
object LuxuryAuthPalette {
    val ChampagneSurface = Color(0xFFFBF3E4)
    val ChampagneSoft = Color(0xFFF6E8CE)
    val ChampagneBorder = Color(0xFFDFC089)

    val BlushSurface = Color(0xFFFCE8EE)
    val BlushBorder = Color(0xFFE7B3C4)
    val BlushErrorSurface = Color(0xFFFDE9EE)
    val BlushErrorBorder = Color(0xFFF29CB3)

    val PeachSurface = Color(0xFFFDECE1)
    val PeachBorder = Color(0xFFEFC1A2)

    val LavenderSurface = Color(0xFFF0ECFA)
    val LavenderBorder = Color(0xFFC4B5F3)
    val LavenderAccent = Color(0xFF5B35B5)

    val SoftTealSurface = Color(0xFFE5F5F1)
    val SoftTealBorder = Color(0xFF8CD3C4)
    val DeepTeal = Color(0xFF0E6A62)

    val PlumInk = Color(0xFF420A2F)
    val WarmInk = Color(0xFF1F1622)
    val SubtleInk = Color(0xFF5D4655)
    val GoldAccent = Color(0xFFC8962E)
    val RoseErrorInk = Color(0xFF881337)
    val RoseErrorAccent = Color(0xFFBE123C)
}

/**
 * Bespoke branded orbital loading emblem drawn cleanly on Canvas.
 * Replaces generic Material CircularProgressIndicator across Sign-In & One-Tap flows.
 */
@Composable
fun LuxuryOrbitalAuthEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    primaryArcColor: Color = LuxuryAuthPalette.GoldAccent,
    secondaryArcColor: Color = LuxuryAuthPalette.LavenderAccent,
    coreColor: Color = LuxuryAuthPalette.PlumInk
) {
    val transition = rememberInfiniteTransition(label = "luxuryOrbitalAuth")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outerArcAngle"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "innerArcAngle"
    )
    val corePulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 780, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "corePulse"
    )

    Canvas(modifier = modifier.size(size)) {
        val strokeOuter = (this.size.minDimension * 0.115f).coerceAtLeast(1.8.dp.toPx())
        val strokeInner = (this.size.minDimension * 0.09f).coerceAtLeast(1.4.dp.toPx())
        val outerInset = strokeOuter / 2f
        val innerInset = this.size.minDimension * 0.24f

        // Subtle champagne track halo
        drawCircle(
            color = primaryArcColor.copy(alpha = 0.18f),
            radius = (this.size.minDimension - strokeOuter) / 2f,
            style = Stroke(width = strokeOuter)
        )

        // Primary golden silk sweep
        drawArc(
            color = primaryArcColor,
            startAngle = outerAngle,
            sweepAngle = 210f,
            useCenter = false,
            topLeft = Offset(outerInset, outerInset),
            size = Size(this.size.width - strokeOuter, this.size.height - strokeOuter),
            style = Stroke(width = strokeOuter, cap = StrokeCap.Round)
        )

        // Counter-rotating inner luxury arc
        if (this.size.minDimension >= 18.dp.toPx()) {
            drawArc(
                color = secondaryArcColor.copy(alpha = 0.85f),
                startAngle = innerAngle,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(innerInset, innerInset),
                size = Size(
                    this.size.width - innerInset * 2f,
                    this.size.height - innerInset * 2f
                ),
                style = Stroke(width = strokeInner, cap = StrokeCap.Round)
            )
        }

        // Breathing pearl center dot
        drawCircle(
            color = coreColor.copy(alpha = 0.92f),
            radius = (this.size.minDimension * 0.125f) * corePulse,
            center = center
        )
    }
}

/**
 * Subtle silk highlight sweep overlay for active sign-in buttons and status bars.
 */
@Composable
fun LuxurySilkShimmerOverlay(
    active: Boolean,
    shimmerColor: Color = Color(0xFFFFF6E3),
    modifier: Modifier = Modifier
) {
    if (!active) return
    val transition = rememberInfiniteTransition(label = "luxurySilkShimmer")
    val progress by transition.animateFloat(
        initialValue = -0.55f,
        targetValue = 1.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val bandWidth = size.width * 0.42f
        val startX = progress * size.width - bandWidth / 2f
        val brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                shimmerColor.copy(alpha = 0.28f),
                shimmerColor.copy(alpha = 0.46f),
                shimmerColor.copy(alpha = 0.28f),
                Color.Transparent
            ),
            start = Offset(startX, 0f),
            end = Offset(startX + bandWidth, size.height)
        )
        drawRect(brush = brush)
    }
}

/**
 * Smooth, sleek horizontal shimmer progress bar used at the bottom edge of luxury auth status cards.
 */
@Composable
fun LuxurySilkProgressBar(
    trackColor: Color = LuxuryAuthPalette.ChampagneSoft,
    accentColor: Color = LuxuryAuthPalette.GoldAccent,
    secondaryColor: Color = LuxuryAuthPalette.DeepTeal,
    completed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "silkProgressTrack")
    val headFraction by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = EaseInOutSine),
            repeatMode = RepeatMode.Restart
        ),
        label = "silkHead"
    )
    val completeScale by animateFloatAsState(
        targetValue = if (completed) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "completeFill"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(50))
    ) {
        drawRect(color = trackColor)
        if (completed) {
            drawRect(
                color = secondaryColor,
                size = Size(size.width * completeScale.coerceIn(0f, 1f), size.height)
            )
        } else {
            val segWidth = size.width * 0.44f
            val left = headFraction * size.width - segWidth / 2f
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentColor.copy(alpha = 0.85f),
                        secondaryColor.copy(alpha = 0.78f),
                        Color.Transparent
                    ),
                    startX = left,
                    endX = left + segWidth
                ),
                topLeft = Offset(left.coerceAtLeast(0f), 0f),
                size = Size(
                    width = (left + segWidth).coerceAtMost(size.width) - left.coerceAtLeast(0f),
                    height = size.height
                )
            )
        }
    }
}

/**
 * Compact, minimal, non-intrusive inline status strip displayed inside the login card
 * during One-Tap / Sign-In / Sign-Up authentication phases.
 */
@Composable
fun LuxuryInlineAuthStatusStrip(
    phase: AuthLoadingPhase,
    flowType: AuthFlowType,
    appName: String,
    modifier: Modifier = Modifier
) {
    val visible = phase != AuthLoadingPhase.IDLE
    val containerColor by animateColorAsState(
        targetValue = when (phase) {
            AuthLoadingPhase.OPENING_PROMPT -> LuxuryAuthPalette.LavenderSurface
            AuthLoadingPhase.VERIFYING -> LuxuryAuthPalette.PeachSurface
            AuthLoadingPhase.PREPARING_WORKSPACE -> LuxuryAuthPalette.ChampagneSoft
            AuthLoadingPhase.SUCCESS -> LuxuryAuthPalette.SoftTealSurface
            AuthLoadingPhase.IDLE -> LuxuryAuthPalette.ChampagneSurface
        },
        animationSpec = tween(220),
        label = "authStripBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when (phase) {
            AuthLoadingPhase.OPENING_PROMPT -> LuxuryAuthPalette.LavenderBorder
            AuthLoadingPhase.VERIFYING -> LuxuryAuthPalette.PeachBorder
            AuthLoadingPhase.PREPARING_WORKSPACE -> LuxuryAuthPalette.ChampagneBorder
            AuthLoadingPhase.SUCCESS -> LuxuryAuthPalette.SoftTealBorder
            AuthLoadingPhase.IDLE -> LuxuryAuthPalette.ChampagneBorder
        },
        animationSpec = tween(220),
        label = "authStripBorder"
    )
    val accentColor by animateColorAsState(
        targetValue = when (phase) {
            AuthLoadingPhase.OPENING_PROMPT -> LuxuryAuthPalette.LavenderAccent
            AuthLoadingPhase.VERIFYING -> LuxuryAuthPalette.PlumInk
            AuthLoadingPhase.PREPARING_WORKSPACE -> LuxuryAuthPalette.GoldAccent
            AuthLoadingPhase.SUCCESS -> LuxuryAuthPalette.DeepTeal
            AuthLoadingPhase.IDLE -> LuxuryAuthPalette.GoldAccent
        },
        animationSpec = tween(220),
        label = "authStripAccent"
    )

    val titleText = when (phase) {
        AuthLoadingPhase.OPENING_PROMPT -> when (flowType) {
            AuthFlowType.ONE_TAP -> "Opening Google One-Tap…"
            AuthFlowType.GOOGLE_STANDARD -> "Opening Google Account Picker…"
            else -> "Starting secure sign-in…"
        }
        AuthLoadingPhase.VERIFYING -> when (flowType) {
            AuthFlowType.ONE_TAP, AuthFlowType.GOOGLE_STANDARD -> "Verifying your Google account…"
            AuthFlowType.EMAIL_SIGN_IN -> "Verifying your credentials…"
            AuthFlowType.EMAIL_SIGN_UP -> "Creating your secure account…"
            AuthFlowType.PASSWORD_RESET -> "Sending password recovery link…"
        }
        AuthLoadingPhase.PREPARING_WORKSPACE -> "Preparing your $appName workspace…"
        AuthLoadingPhase.SUCCESS -> "Signed in securely"
        AuthLoadingPhase.IDLE -> ""
    }

    val subtitleText = when (phase) {
        AuthLoadingPhase.OPENING_PROMPT -> "Select your Google account for instant access"
        AuthLoadingPhase.VERIFYING -> "Protected by Firebase Authentication & App Check"
        AuthLoadingPhase.PREPARING_WORKSPACE -> "Syncing profile & verified access"
        AuthLoadingPhase.SUCCESS -> "Entering $appName…"
        AuthLoadingPhase.IDLE -> ""
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut(tween(150)) + shrinkVertically(tween(160)),
        modifier = modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = containerColor,
            border = BorderStroke(1.1.dp, borderColor),
            shadowElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("luxury_auth_status_strip")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                if (phase == AuthLoadingPhase.SUCCESS) {
                                    LuxuryAuthPalette.DeepTeal
                                } else {
                                    LuxuryAuthPalette.ChampagneSurface
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (phase == AuthLoadingPhase.SUCCESS) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Signed in",
                                tint = LuxuryAuthPalette.ChampagneSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            PremiumRainbowLoader(
                                size = RainbowLoaderSize.SMALL,
                                customDiameter = 22.dp,
                                showHaloBackdrop = false,
                                contentDesc = titleText,
                                testTag = "auth_inline_rainbow_loader"
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = titleText to subtitleText,
                        transitionSpec = {
                            (fadeIn(tween(160)) + slideInVertically(tween(160)) { it / 4 }) togetherWith
                                (fadeOut(tween(110)) + slideOutVertically(tween(110)) { -it / 4 })
                        },
                        label = "authStatusText",
                        modifier = Modifier.weight(1f)
                    ) { (headline, caption) ->
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = headline,
                                color = if (phase == AuthLoadingPhase.SUCCESS) {
                                    LuxuryAuthPalette.DeepTeal
                                } else {
                                    LuxuryAuthPalette.WarmInk
                                },
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = caption,
                                color = LuxuryAuthPalette.SubtleInk,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = accentColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }

                LuxurySilkProgressBar(
                    trackColor = borderColor.copy(alpha = 0.25f),
                    accentColor = accentColor,
                    secondaryColor = LuxuryAuthPalette.DeepTeal,
                    completed = phase == AuthLoadingPhase.SUCCESS
                )
            }
        }
    }
}

/**
 * Seamless, non-intrusive floating luxury handoff banner shown ONLY after account
 * selection/submission (VERIFYING -> PREPARING_WORKSPACE -> SUCCESS) so entering the app
 * feels silky and branded with zero dark scrim or jarring white modal popup.
 */
@Composable
fun LuxuryAuthHandoffBanner(
    phase: AuthLoadingPhase,
    flowType: AuthFlowType,
    appName: String,
    userEmailHint: String = "",
    suppressSuccessBanner: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cleanAppName = remember(appName) { formatWelcomeAppName(appName) }
    val showBanner = phase == AuthLoadingPhase.VERIFYING ||
        phase == AuthLoadingPhase.PREPARING_WORKSPACE ||
        (!suppressSuccessBanner && phase == AuthLoadingPhase.SUCCESS)

    val bgColor by animateColorAsState(
        targetValue = when (phase) {
            AuthLoadingPhase.SUCCESS -> LuxuryAuthPalette.SoftTealSurface
            AuthLoadingPhase.PREPARING_WORKSPACE -> LuxuryAuthPalette.ChampagneSurface
            else -> LuxuryAuthPalette.PeachSurface
        },
        animationSpec = tween(220),
        label = "handoffBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when (phase) {
            AuthLoadingPhase.SUCCESS -> LuxuryAuthPalette.SoftTealBorder
            AuthLoadingPhase.PREPARING_WORKSPACE -> LuxuryAuthPalette.ChampagneBorder
            else -> LuxuryAuthPalette.PeachBorder
        },
        animationSpec = tween(220),
        label = "handoffBorder"
    )

    AnimatedVisibility(
        visible = showBanner,
        enter = fadeIn(tween(180)) +
            slideInVertically(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)) { -it / 2 } +
            scaleIn(initialScale = 0.95f, animationSpec = tween(180)),
        exit = fadeOut(tween(140)) +
            slideOutVertically(tween(140)) { -it / 3 } +
            scaleOut(targetScale = 0.96f, animationSpec = tween(140)),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = bgColor,
            border = BorderStroke(1.4.dp, borderColor),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("luxury_auth_handoff_banner")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    LuxurySilkShimmerOverlay(
                        active = phase != AuthLoadingPhase.SUCCESS,
                        shimmerColor = LuxuryAuthPalette.ChampagneSurface,
                        modifier = Modifier.matchParentSize()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (phase == AuthLoadingPhase.SUCCESS) {
                                        LuxuryAuthPalette.DeepTeal
                                    } else {
                                        LuxuryAuthPalette.ChampagneSoft
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (phase == AuthLoadingPhase.SUCCESS) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Authenticated",
                                    tint = LuxuryAuthPalette.ChampagneSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                PremiumRainbowLoader(
                                    size = RainbowLoaderSize.SMALL,
                                    customDiameter = 26.dp,
                                    contentDesc = "Authenticating",
                                    testTag = "auth_handoff_rainbow_loader"
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            val title = when (phase) {
                                AuthLoadingPhase.VERIFYING -> when (flowType) {
                                    AuthFlowType.ONE_TAP -> "Completing One-Tap Sign-In…"
                                    AuthFlowType.GOOGLE_STANDARD -> "Verifying Google Sign-In…"
                                    AuthFlowType.EMAIL_SIGN_IN -> "Signing you in…"
                                    AuthFlowType.EMAIL_SIGN_UP -> "Setting up your account…"
                                    AuthFlowType.PASSWORD_RESET -> "Sending reset link…"
                                }
                                AuthLoadingPhase.PREPARING_WORKSPACE -> "Personalizing $cleanAppName…"
                                AuthLoadingPhase.SUCCESS -> "Welcome to $cleanAppName"
                                else -> ""
                            }
                            val subtitle = when (phase) {
                                AuthLoadingPhase.SUCCESS -> userEmailHint.takeIf { it.isNotBlank() }
                                    ?.let { "Signed in securely as $it" }
                                    ?: "Signed in securely • Opening portal"
                                AuthLoadingPhase.PREPARING_WORKSPACE -> "Restoring profile & synced progress"
                                else -> userEmailHint.takeIf { it.isNotBlank() }
                                    ?.let { "Securing session for $it" }
                                    ?: "Securing your session…"
                            }
                            Text(
                                text = title,
                                color = if (phase == AuthLoadingPhase.SUCCESS) {
                                    LuxuryAuthPalette.DeepTeal
                                } else {
                                    LuxuryAuthPalette.WarmInk
                                },
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                color = LuxuryAuthPalette.SubtleInk,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                LuxurySilkProgressBar(
                    trackColor = borderColor.copy(alpha = 0.28f),
                    accentColor = LuxuryAuthPalette.GoldAccent,
                    secondaryColor = LuxuryAuthPalette.DeepTeal,
                    completed = phase == AuthLoadingPhase.SUCCESS
                )
            }
        }
    }
}

/**
 * Refined blush-coral inline error card with crisp contrast, captured error code pill,
 * smooth entrance animation, and accessible 48dp dismiss button.
 */
@Composable
fun LuxuryAuthErrorBanner(
    alert: AuthActionableAlert?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = alert != null,
        enter = fadeIn(tween(180)) + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut(tween(140)) + shrinkVertically(tween(140)),
        modifier = modifier.fillMaxWidth()
    ) {
        if (alert != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LuxuryAuthPalette.BlushErrorSurface,
                border = BorderStroke(1.2.dp, LuxuryAuthPalette.BlushErrorBorder),
                shadowElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("google_one_tap_error_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 9.dp, bottom = 9.dp, end = 4.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(LuxuryAuthPalette.BlushBorder.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Sign-In Notice",
                            tint = LuxuryAuthPalette.RoseErrorAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = alert.title,
                            color = LuxuryAuthPalette.RoseErrorInk,
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = alert.message,
                            color = Color(0xFF4C0519),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                        if (alert.errorCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = LuxuryAuthPalette.ChampagneSurface,
                                border = BorderStroke(0.8.dp, LuxuryAuthPalette.BlushErrorBorder),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Text(
                                    text = "Code: ${alert.errorCode}",
                                    color = LuxuryAuthPalette.RoseErrorAccent,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("dismiss_google_error_banner_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss error message",
                            tint = LuxuryAuthPalette.RoseErrorAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
