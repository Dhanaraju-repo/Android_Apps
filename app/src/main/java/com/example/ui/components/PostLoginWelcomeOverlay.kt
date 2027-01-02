package com.example.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private val LANGUAGE_WORDS_PATTERN = listOf(
    "english", "hindi", "telugu", "tamil", "kannada", "malayalam",
    "marathi", "gujarati", "bengali", "odia", "oriya", "punjabi",
    "assamese", "manipuri", "mizo", "nepali", "urdu", "sanskrit",
    "bilingual", "multilingual", "medium", "lang", "language",
    "en", "hi", "te", "ta", "kn", "ml", "mr", "gu", "bn", "or", "pa", "as"
).joinToString("|")

/**
 * Matches parenthetical or bracketed language/medium suffixes such as:
 * `(English)`, `(Hindi)`, `(English / Hindi)`, `(English/Hindi)`, `(Telugu Medium)`, `[English]`
 * while preserving genuine exam abbreviations like `(PDO)`, `(Teacher Recruitment)`, `(RI, ARI & Amin)`.
 */
private val LANGUAGE_BRACKET_REGEX = Regex(
    """\s*[\(\[]\s*(?:$LANGUAGE_WORDS_PATTERN)(?:(?:\s*(?:/|&|,|\+|-|\band\b)\s*|\s+)(?:$LANGUAGE_WORDS_PATTERN))*\s*[\)\]]""",
    RegexOption.IGNORE_CASE
)

fun formatWelcomeAppName(rawAppName: String?, fallback: String = "Learning Academy"): String {
    if (rawAppName.isNullOrBlank()) return fallback
    val cleaned = rawAppName
        .replace(LANGUAGE_BRACKET_REGEX, "")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
        .trimEnd('-', '•', '|', ',')
        .trim()
    return cleaned.ifBlank { fallback }
}

/**
 * Thread-safe single-fire gate ensuring the post-login welcome celebration and navigation
 * handoff run strictly once per successful login session.
 */
class WelcomeOnceGate {
    private val fired = AtomicBoolean(false)

    fun tryAcquire(): Boolean = fired.compareAndSet(false, true)

    fun hasFired(): Boolean = fired.get()

    fun reset() {
        fired.set(false)
    }
}

private data class WelcomeBalloonSpec(
    val xFraction: Float,
    val startYFraction: Float,
    val riseFraction: Float,
    val swayAmplitudeDp: Float,
    val swayCycles: Float,
    val swayPhase: Float,
    val radiusDp: Float,
    val delayFraction: Float,
    val color: Color,
    val highlight: Color
)

private data class WelcomeConfettiSpec(
    val originX: Float,
    val originY: Float,
    val angleRad: Float,
    val speedFraction: Float,
    val driftGravity: Float,
    val sizeDp: Float,
    val aspect: Float,
    val rotationSpeedDeg: Float,
    val initialRotationDeg: Float,
    val delayFraction: Float,
    val shapeKind: Int, // 0: rounded rect confetti, 1: circle dot, 2: diamond sparkle
    val color: Color
)

private fun buildCelebrationBalloons(primaryColor: Color, accentColor: Color): List<WelcomeBalloonSpec> = listOf(
    WelcomeBalloonSpec(0.11f, 0.94f, 0.96f, 12f, 1.3f, 0.2f, 22f, 0.00f, Color(0xFFFF7AA2), Color(0xFFFFD1E0)),
    WelcomeBalloonSpec(0.24f, 1.02f, 1.08f, 10f, 1.1f, 1.1f, 17f, 0.06f, Color(0xFF7DD3FC), Color(0xFFE0F2FE)),
    WelcomeBalloonSpec(0.89f, 0.96f, 1.00f, 13f, 1.4f, 2.0f, 24f, 0.02f, accentColor.copy(alpha = 0.92f), Color(0xFFFFF3E0)),
    WelcomeBalloonSpec(0.77f, 1.05f, 1.06f, 9f, 1.2f, 0.8f, 18f, 0.08f, Color(0xFFA78BFA), Color(0xFFEDE9FE)),
    WelcomeBalloonSpec(0.42f, 1.08f, 1.04f, 11f, 1.0f, 2.8f, 15f, 0.12f, Color(0xFF6EE7B7), Color(0xFFD1FAE5)),
    WelcomeBalloonSpec(0.62f, 1.07f, 1.02f, 10f, 1.25f, 1.7f, 16f, 0.10f, Color(0xFFFCD34D), Color(0xFFFEF3C7)),
    WelcomeBalloonSpec(0.93f, 1.10f, 0.88f, 8f, 1.0f, 3.5f, 14f, 0.15f, primaryColor.copy(alpha = 0.86f), Color(0xFFEFF6FF))
)

private fun buildCelebrationConfetti(primaryColor: Color, accentColor: Color): List<WelcomeConfettiSpec> {
    val palette = listOf(
        Color(0xFFFF6B9D),
        Color(0xFF38BDF8),
        Color(0xFFFBBF24),
        Color(0xFF34D399),
        Color(0xFFA78BFA),
        Color(0xFFFB923C),
        primaryColor,
        accentColor
    )
    // Deterministic burst around upper-center crest + gentle side pops (zero Random alloc churn)
    val count = 34
    return List(count) { i ->
        val cluster = i % 3
        val originX = when (cluster) {
            0 -> 0.50f
            1 -> 0.24f
            else -> 0.76f
        }
        val originY = when (cluster) {
            0 -> 0.42f
            1 -> 0.48f
            else -> 0.46f
        }
        val angleDeg = ((i * 137.5f) % 360f)
        val speed = 0.16f + ((i * 19) % 23) * 0.01f
        val size = 5.5f + (i % 4) * 1.6f
        WelcomeConfettiSpec(
            originX = originX,
            originY = originY,
            angleRad = (angleDeg * PI / 180.0).toFloat(),
            speedFraction = speed,
            driftGravity = 0.14f + (i % 5) * 0.032f,
            sizeDp = size,
            aspect = if (i % 3 == 0) 0.52f else 1f,
            rotationSpeedDeg = if (i % 2 == 0) 240f + (i % 4) * 55f else -(220f + (i % 4) * 60f),
            initialRotationDeg = (i * 29f) % 360f,
            delayFraction = (i % 7) * 0.025f,
            shapeKind = i % 3,
            color = palette[i % palette.size]
        )
    }
}

private fun DrawScope.drawBalloon(
    center: Offset,
    radiusPx: Float,
    color: Color,
    highlight: Color,
    alpha: Float
) {
    if (alpha <= 0.01f || radiusPx <= 0f) return
    val ovalWidth = radiusPx * 1.72f
    val ovalHeight = radiusPx * 2.08f
    val topLeft = Offset(center.x - ovalWidth / 2f, center.y - ovalHeight / 2f)

    // Delicate trailing string
    val stringPath = Path().apply {
        moveTo(center.x, center.y + ovalHeight / 2f + radiusPx * 0.08f)
        cubicTo(
            center.x - radiusPx * 0.35f, center.y + ovalHeight / 2f + radiusPx * 0.85f,
            center.x + radiusPx * 0.35f, center.y + ovalHeight / 2f + radiusPx * 1.55f,
            center.x - radiusPx * 0.08f, center.y + ovalHeight / 2f + radiusPx * 2.25f
        )
    }
    drawPath(
        path = stringPath,
        color = color.copy(alpha = alpha * 0.42f),
        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
    )

    // Soft balloon body
    drawOval(
        color = color.copy(alpha = alpha * 0.82f),
        topLeft = topLeft,
        size = Size(ovalWidth, ovalHeight)
    )

    // Knot triangle
    val knotPath = Path().apply {
        moveTo(center.x - radiusPx * 0.14f, center.y + ovalHeight / 2f + radiusPx * 0.12f)
        lineTo(center.x + radiusPx * 0.14f, center.y + ovalHeight / 2f + radiusPx * 0.12f)
        lineTo(center.x, center.y + ovalHeight / 2f - radiusPx * 0.04f)
        close()
    }
    drawPath(knotPath, color = color.copy(alpha = alpha * 0.90f))

    // Specular glossy highlight
    rotate(degrees = -26f, pivot = Offset(center.x - radiusPx * 0.30f, center.y - radiusPx * 0.36f)) {
        drawOval(
            color = highlight.copy(alpha = alpha * 0.72f),
            topLeft = Offset(center.x - radiusPx * 0.44f, center.y - radiusPx * 0.62f),
            size = Size(radiusPx * 0.28f, radiusPx * 0.56f)
        )
    }
}

private fun DrawScope.drawDiamondSparkle(
    center: Offset,
    radiusPx: Float,
    color: Color,
    alpha: Float
) {
    val inner = radiusPx * 0.34f
    val path = Path().apply {
        moveTo(center.x, center.y - radiusPx)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radiusPx, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radiusPx)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radiusPx, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color.copy(alpha = alpha))
}

/**
 * Lightweight, single-Animatable, single-Canvas celebratory post-login overlay for all 264 apps.
 * - Soft pastel gradient tinted with active app brand colors (no harsh dark backgrounds).
 * - Elegant rising balloons, dual burst rings, and colorful confetti/diamond sparkles.
 * - Prominent `"Welcome to [App Name]"` display with language/medium brackets stripped.
 * - Automatically invokes [onAnimationComplete] once after completion (or early tap).
 */
@Composable
fun PostLoginWelcomeOverlay(
    visible: Boolean,
    appName: String,
    primaryColor: Color = Color(0xFF0F766E),
    accentColor: Color = Color(0xFFF97316),
    userEmailHint: String = "",
    durationMs: Int = 2100,
    onAnimationComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cleanAppName = remember(appName) { formatWelcomeAppName(appName) }
    val balloons = remember(primaryColor, accentColor) {
        buildCelebrationBalloons(primaryColor, accentColor)
    }
    val confetti = remember(primaryColor, accentColor) {
        buildCelebrationConfetti(primaryColor, accentColor)
    }
    val completionGate = remember(visible, cleanAppName) { WelcomeOnceGate() }
    val progress = remember { Animatable(0f) }

    val animatorsEnabled = remember {
        runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)
    }

    val finishOnce: () -> Unit = remember(onAnimationComplete, completionGate) {
        {
            if (completionGate.tryAcquire()) {
                onAnimationComplete()
            }
        }
    }

    LaunchedEffect(visible, cleanAppName) {
        if (!visible) {
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        if (animatorsEnabled) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
            )
        } else {
            progress.snapTo(0.45f)
            delay(650L)
        }
        finishOnce()
    }

    val bgBrush = remember(primaryColor, accentColor) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFBF5),
                primaryColor.copy(alpha = 0.08f).let { tint ->
                    Color(
                        red = (0.98f * (1f - tint.alpha) + tint.red * tint.alpha).coerceIn(0f, 1f),
                        green = (0.97f * (1f - tint.alpha) + tint.green * tint.alpha).coerceIn(0f, 1f),
                        blue = (0.99f * (1f - tint.alpha) + tint.blue * tint.alpha).coerceIn(0f, 1f),
                        alpha = 1f
                    )
                },
                accentColor.copy(alpha = 0.11f).let { tint ->
                    Color(
                        red = (0.99f * (1f - tint.alpha) + tint.red * tint.alpha).coerceIn(0f, 1f),
                        green = (0.96f * (1f - tint.alpha) + tint.green * tint.alpha).coerceIn(0f, 1f),
                        blue = (0.94f * (1f - tint.alpha) + tint.blue * tint.alpha).coerceIn(0f, 1f),
                        alpha = 1f
                    )
                }
            )
        )
    }

    val headlineBrush = remember(primaryColor, accentColor) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF0F172A),
                primaryColor,
                accentColor
            )
        )
    }

    val badgeBrush = remember(primaryColor, accentColor) {
        Brush.linearGradient(
            colors = listOf(primaryColor, accentColor)
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(200)),
        modifier = modifier
    ) {
        val t = progress.value
        // Smooth entry/exit envelope for the whole scene
        val contentAlpha = when {
            t < 0.14f -> (t / 0.14f).coerceIn(0f, 1f)
            t > 0.86f -> ((1f - t) / 0.14f).coerceIn(0f, 1f)
            else -> 1f
        }
        val badgeScale = when {
            t < 0.18f -> 0.60f + 0.48f * FastOutSlowInEasing.transform((t / 0.18f).coerceIn(0f, 1f))
            t < 0.28f -> 1.08f - 0.08f * FastOutSlowInEasing.transform(((t - 0.18f) / 0.10f).coerceIn(0f, 1f))
            else -> 1f
        }
        val textTranslationY = if (t < 0.22f) {
            (1f - FastOutSlowInEasing.transform((t / 0.22f).coerceIn(0f, 1f))) * 24f
        } else {
            0f
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = finishOnce
                )
                .semantics {
                    contentDescription = "Welcome to $cleanAppName"
                }
                .testTag("post_login_welcome_overlay"),
            contentAlignment = Alignment.Center
        ) {
            // Single Canvas layer for burst rings, balloons, confetti & sparkle particles
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val burstCenter = Offset(w * 0.5f, h * 0.43f)

                // Soft decorative radial glow behind the welcome badge
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.18f * contentAlpha),
                            primaryColor.copy(alpha = 0.07f * contentAlpha),
                            Color.Transparent
                        ),
                        center = burstCenter,
                        radius = minOf(w, h) * 0.42f
                    ),
                    center = burstCenter,
                    radius = minOf(w, h) * 0.42f
                )

                // Dual expanding celebratory burst rings (0..50%)
                val ring1P = (t / 0.38f).coerceIn(0f, 1f)
                if (ring1P > 0f && ring1P < 1f) {
                    val eased = FastOutSlowInEasing.transform(ring1P)
                    drawCircle(
                        color = accentColor.copy(alpha = (1f - eased) * 0.34f),
                        radius = (34.dp.toPx()) + eased * minOf(w, h) * 0.28f,
                        center = burstCenter,
                        style = Stroke(width = (3.dp.toPx()) * (1f - eased * 0.65f))
                    )
                }
                val ring2P = ((t - 0.08f) / 0.42f).coerceIn(0f, 1f)
                if (ring2P > 0f && ring2P < 1f) {
                    val eased = FastOutSlowInEasing.transform(ring2P)
                    drawCircle(
                        color = primaryColor.copy(alpha = (1f - eased) * 0.28f),
                        radius = (26.dp.toPx()) + eased * minOf(w, h) * 0.34f,
                        center = burstCenter,
                        style = Stroke(width = (2.2.dp.toPx()) * (1f - eased * 0.65f))
                    )
                }

                // Rising elegant balloon-like orbs
                for (b in balloons) {
                    val bp = ((t - b.delayFraction) / (1f - b.delayFraction)).coerceIn(0f, 1f)
                    if (bp <= 0f) continue
                    val easedRise = FastOutSlowInEasing.transform(bp)
                    val swayPx = sin((bp * b.swayCycles * 2f * PI + b.swayPhase).toDouble()).toFloat() *
                        b.swayAmplitudeDp.dp.toPx()
                    val bx = w * b.xFraction + swayPx
                    val by = h * (b.startYFraction - easedRise * b.riseFraction)
                    val balloonAlpha = when {
                        bp < 0.14f -> bp / 0.14f
                        bp > 0.78f -> (1f - bp) / 0.22f
                        else -> 1f
                    }.coerceIn(0f, 1f) * contentAlpha
                    drawBalloon(
                        center = Offset(bx, by),
                        radiusPx = b.radiusDp.dp.toPx(),
                        color = b.color,
                        highlight = b.highlight,
                        alpha = balloonAlpha
                    )
                }

                // Colorful confetti & diamond sparkle burst
                val baseSpan = minOf(w, h)
                for (c in confetti) {
                    val cp = ((t - c.delayFraction) / 0.78f).coerceIn(0f, 1f)
                    if (cp <= 0f || cp >= 1f) continue
                    val decel = 1f - (1f - cp) * (1f - cp)
                    val dist = decel * c.speedFraction * baseSpan
                    val cx = w * c.originX + cos(c.angleRad) * dist
                    val cy = h * c.originY + sin(c.angleRad) * dist + (cp * cp * c.driftGravity * baseSpan)
                    val particleAlpha = ((1f - cp) * 1.15f).coerceIn(0f, 1f) * contentAlpha
                    val sPx = c.sizeDp.dp.toPx()

                    when (c.shapeKind) {
                        0 -> {
                            rotate(
                                degrees = c.initialRotationDeg + cp * c.rotationSpeedDeg,
                                pivot = Offset(cx, cy)
                            ) {
                                drawRoundRect(
                                    color = c.color.copy(alpha = particleAlpha),
                                    topLeft = Offset(cx - sPx * 0.5f, cy - sPx * c.aspect * 0.5f),
                                    size = Size(sPx, sPx * c.aspect),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                )
                            }
                        }
                        1 -> {
                            drawCircle(
                                color = c.color.copy(alpha = particleAlpha),
                                radius = sPx * 0.42f,
                                center = Offset(cx, cy)
                            )
                        }
                        else -> {
                            rotate(
                                degrees = c.initialRotationDeg + cp * c.rotationSpeedDeg * 0.5f,
                                pivot = Offset(cx, cy)
                            ) {
                                drawDiamondSparkle(
                                    center = Offset(cx, cy),
                                    radiusPx = sPx * 0.78f,
                                    color = c.color,
                                    alpha = particleAlpha
                                )
                            }
                        }
                    }
                }
            }

            // Centered celebratory typography card (clean, unboxed, airy)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .systemBarsPadding()
                    .padding(horizontal = 28.dp)
                    .widthIn(max = 520.dp)
                    .graphicsLayer {
                        alpha = contentAlpha
                        translationY = textTranslationY
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Celebratory emblem crest
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .graphicsLayer {
                            scaleX = badgeScale
                            scaleY = badgeScale
                        }
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.75f))
                        .padding(7.dp)
                        .clip(CircleShape)
                        .background(badgeBrush),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = "WELCOME TO",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.6.sp,
                    color = primaryColor,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = cleanAppName,
                    style = TextStyle(
                        brush = headlineBrush,
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("post_login_welcome_app_name")
                )

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(badgeBrush)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Signed in successfully • Opening Home",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF475569),
                    textAlign = TextAlign.Center
                )

                if (userEmailHint.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = userEmailHint.trim(),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF334155),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}
