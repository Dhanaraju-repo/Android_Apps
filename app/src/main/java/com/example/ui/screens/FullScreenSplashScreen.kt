package com.example.ui.screens

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.R
import kotlinx.coroutines.delay

/**
 * Full-screen, edge-to-edge launch Splash Screen.
 *
 * Uses a pure white background with the active app's launcher icon displayed prominently,
 * smoothly rounded, perfectly centered, and proportionally scaled for a clean, premium look.
 */
@Composable
fun FullScreenSplashScreen(
    displayDurationMs: Long = 1600L,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val appName = stringResource(id = R.string.app_name)

    // Prefer the full-bleed 512x512 Play Store launcher icon so rounded corners look crisp
    // with zero inner frame padding; fall back safely to standard launcher resources.
    val logoResId = remember(context) {
        val playStoreIcon = context.resources.getIdentifier(
            "ic_launcher_playstore",
            "mipmap",
            context.packageName
        )
        val mipmapLauncher = context.resources.getIdentifier(
            "ic_launcher",
            "mipmap",
            context.packageName
        )
        when {
            playStoreIcon != 0 -> playStoreIcon
            mipmapLauncher != 0 -> mipmapLauncher
            else -> R.drawable.ic_launcher_foreground
        }
    }
    val brandColorResId = remember(context) {
        context.resources.getIdentifier("ic_launcher_background", "color", context.packageName)
    }
    val accentColor = if (brandColorResId != 0) {
        colorResource(id = brandColorResId)
    } else {
        Color(0xFF1A237E)
    }

    // Keep system bar icons dark and crisp over the pure white splash screen.
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = insetsController?.isAppearanceLightStatusBars
        val prevLightNav = insetsController?.isAppearanceLightNavigationBars
        insetsController?.isAppearanceLightStatusBars = true
        insetsController?.isAppearanceLightNavigationBars = true
        onDispose {
            if (prevLightStatus != null) {
                insetsController.isAppearanceLightStatusBars = prevLightStatus
            }
            if (prevLightNav != null) {
                insetsController.isAppearanceLightNavigationBars = prevLightNav
            }
        }
    }

    // Subtle entrance animation for a calm, refined launch transition.
    val logoScale = remember { Animatable(0.92f) }
    val logoAlpha = remember { Animatable(0.96f) }
    val progressAnim = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        logoScale.animateTo(
            targetValue = 1.0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }
    LaunchedEffect(Unit) {
        logoAlpha.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
        )
    }
    LaunchedEffect(displayDurationMs) {
        progressAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = displayDurationMs.toInt().coerceAtLeast(300),
                easing = LinearEasing
            )
        )
        delay(80L)
        onFinished()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .testTag("fullscreen_splash_screen")
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        val minDim = minOf(maxWidth, maxHeight)
        val isWide = maxWidth > maxHeight
        val logoDisplaySize = if (isWide) {
            (minDim * 0.40f).coerceIn(148.dp, 240.dp)
        } else {
            (minDim * 0.44f).coerceIn(160.dp, 260.dp)
        }
        val iconShape = RoundedCornerShape(percent = 22)

        Box(
            modifier = Modifier
                .size(logoDisplaySize)
                .aspectRatio(1f)
                .graphicsLayer {
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                    alpha = logoAlpha.value
                }
                .shadow(
                    elevation = 16.dp,
                    shape = iconShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.14f)
                )
                .clip(iconShape)
                .testTag("splash_app_logo"),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = logoResId),
                contentDescription = appName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Minimal progress indicator floating cleanly within the bottom safe area.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 40.dp, start = 48.dp, end = 48.dp)
                .fillMaxWidth()
                .widthIn(max = 200.dp)
                .height(3.5.dp)
                .clip(RoundedCornerShape(50))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(color = accentColor.copy(alpha = 0.14f))
                drawRect(
                    color = accentColor.copy(alpha = 0.88f),
                    size = size.copy(width = size.width * progressAnim.value)
                )
            }
        }
    }
}
