package com.example.ui.screens

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
 * Covers 100% of the physical display (including behind status bar, display cutout,
 * and navigation bar) using the active tenant's exact launcher gradient background
 * and high-resolution app logo artwork—eliminating any empty margin, white border,
 * or inner rectangular frame on both mobile and tablet form factors.
 */
@Composable
fun FullScreenSplashScreen(
    displayDurationMs: Long = 1600L,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val appName = stringResource(id = R.string.app_name)

    // Dynamically resolve tenant launcher gradient & high-res foreground logo without risking
    // AdaptiveIconDrawable crashes on API 26+.
    val bgGradientResId = remember(context) {
        context.resources.getIdentifier("ic_launcher_bg_gradient", "drawable", context.packageName)
            .takeIf { it != 0 }
            ?: R.drawable.ic_launcher_background
    }
    val logoResPair = remember(context) {
        val mipmapForeground = context.resources.getIdentifier(
            "ic_launcher_foreground",
            "mipmap",
            context.packageName
        )
        if (mipmapForeground != 0) {
            mipmapForeground to true
        } else {
            R.drawable.ic_launcher_foreground to false
        }
    }
    val baseBgColorResId = remember(context) {
        context.resources.getIdentifier("ic_launcher_background", "color", context.packageName)
    }
    val fallbackBgColor = if (baseBgColorResId != 0) {
        colorResource(id = baseBgColorResId)
    } else {
        Color(0xFFFD7647)
    }

    // Keep system bar icons bright and legible over the rich full-screen splash gradient.
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = insetsController?.isAppearanceLightStatusBars
        val prevLightNav = insetsController?.isAppearanceLightNavigationBars
        insetsController?.isAppearanceLightStatusBars = false
        insetsController?.isAppearanceLightNavigationBars = false
        onDispose {
            if (prevLightStatus != null) {
                insetsController.isAppearanceLightStatusBars = prevLightStatus
            }
            if (prevLightNav != null) {
                insetsController.isAppearanceLightNavigationBars = prevLightNav
            }
        }
    }

    // Subtle immediate entrance so frame 1 is already bold & full-screen with zero blank flash.
    val logoScale = remember { Animatable(0.92f) }
    val logoAlpha = remember { Animatable(0.94f) }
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
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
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

    // Gentle ambient radiant halo pulse behind the emblem.
    val infiniteTransition = rememberInfiniteTransition(label = "splash_ambient_glow")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splash_glow_pulse"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splash_glow_alpha"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("fullscreen_splash_screen")
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        // Layer 1: Seamless edge-to-edge full-screen gradient matching the app icon 100%.
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = fallbackBgColor)
        }
        Image(
            painter = painterResource(id = bgGradientResId),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )

        // Layer 2: Soft atmospheric radial highlight behind the central emblem.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val haloRadius = (size.minDimension * 0.62f) * glowPulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = glowAlpha),
                        Color.White.copy(alpha = glowAlpha * 0.35f),
                        Color.Transparent
                    ),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = haloRadius
                ),
                radius = haloRadius,
                center = Offset(size.width / 2f, size.height / 2f)
            )
            // Subtle bottom depth vignette so the loading line reads crisply without harsh contrast.
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Black.copy(alpha = 0.04f),
                        0.5f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.14f)
                    )
                )
            )
        }

        // Layer 3: Generously scaled, centered app logo/icon filling the screen cleanly.
        val minDim = minOf(maxWidth, maxHeight)
        val isLandscapeOrWide = maxWidth > maxHeight
        val logoDisplaySize = if (logoResPair.second) {
            // Rasterized 432x432 tenant foreground artwork occupies the central ~64% of its canvas.
            // Scaling to ~1.28x minDim makes the emblem & title span ~80% of the screen cleanly.
            if (isLandscapeOrWide) minDim * 1.15f else minDim * 1.28f
        } else {
            // Default vector launcher icon occupies ~64% of its 108dp canvas.
            if (isLandscapeOrWide) minDim * 0.72f else minDim * 0.80f
        }

        val edgeBlendModifier = if (logoResPair.second) {
            // Feather all 4 outer borders cleanly so the tenant PNG merges invisibly
            // into the full-bleed vector gradient with zero rectangular seam or corner mark.
            Modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.Transparent,
                                0.18f to Color.Transparent,
                                0.25f to Color.Black,
                                0.75f to Color.Black,
                                0.82f to Color.Transparent,
                                1.00f to Color.Transparent
                            )
                        ),
                        blendMode = BlendMode.DstIn
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.Transparent,
                                0.17f to Color.Transparent,
                                0.24f to Color.Black,
                                0.76f to Color.Black,
                                0.82f to Color.Transparent,
                                1.00f to Color.Transparent
                            )
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        } else {
            Modifier
        }

        Image(
            painter = painterResource(id = logoResPair.first),
            contentDescription = appName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .requiredSize(logoDisplaySize)
                .testTag("splash_app_logo")
                .graphicsLayer {
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                    alpha = logoAlpha.value
                }
                .then(edgeBlendModifier)
        )

        // Layer 4: Minimal, refined progress bar floating gracefully at the bottom safe area.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 36.dp, start = 48.dp, end = 48.dp)
                .fillMaxWidth()
                .widthIn(max = 220.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(50))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(color = Color.White.copy(alpha = 0.24f))
                drawRect(
                    color = Color.White.copy(alpha = 0.92f),
                    size = size.copy(width = size.width * progressAnim.value)
                )
            }
        }
    }
}
