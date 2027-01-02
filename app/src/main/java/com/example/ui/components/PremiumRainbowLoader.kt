package com.example.ui.components

import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fixed 12-dot orbital specification for Premium Rainbow Loader – Design 7.
 */
const val RAINBOW_LOADER_DOT_COUNT = 12

enum class RainbowLoaderSize(
    val containerSize: Dp,
    val baseDotFraction: Float,
    val orbitRadiusFraction: Float
) {
    SMALL(containerSize = 24.dp, baseDotFraction = 0.088f, orbitRadiusFraction = 0.34f),
    MEDIUM(containerSize = 44.dp, baseDotFraction = 0.092f, orbitRadiusFraction = 0.345f),
    LARGE(containerSize = 68.dp, baseDotFraction = 0.095f, orbitRadiusFraction = 0.35f)
}

/**
 * Geometric and chromatic descriptor for a single dot in [PremiumRainbowLoader].
 */
data class RainbowLoaderDotSpec(
    val index: Int,
    val angleDegrees: Float,
    val x: Float,
    val y: Float,
    val dotRadius: Float,
    val color: Color,
    val highlightColor: Color,
    val alpha: Float,
    val glowRadius: Float
)

/**
 * Soft pastel rainbow 12-stop palette for Design 7.
 */
val Design7RainbowPastelColors: List<Color> = listOf(
    Color(0xFFFF7EB6), // Pastel Rose Pink
    Color(0xFFFF9671), // Soft Coral Peach
    Color(0xFFFFC75F), // Warm Honey Gold
    Color(0xFFF9F871), // Soft Canary Yellow
    Color(0xFF9DE07A), // Spring Meadow Mint
    Color(0xFF4CE0B3), // Pastel Aqua Mint
    Color(0xFF56CFE1), // Luminous Sky Cyan
    Color(0xFF64B5F6), // Soft Azure Blue
    Color(0xFF7B8CDE), // Periwinkle Indigo
    Color(0xFFA678DE), // Pastel Lavender Violet
    Color(0xFFD678CE), // Orchid Lilac
    Color(0xFFFF7597)  // Flamingo Blush
)

private val Design7RainbowHighlightColors: List<Color> = listOf(
    Color(0xFFFFD8E8),
    Color(0xFFFFDFD1),
    Color(0xFFFFF0C7),
    Color(0xFFFFFFD6),
    Color(0xFFE3F9D6),
    Color(0xFFD4FAF0),
    Color(0xFFD9F7FC),
    Color(0xFFDCEDFE),
    Color(0xFFE1E5FA),
    Color(0xFFEBDCFC),
    Color(0xFFF9DCFA),
    Color(0xFFFFD5E0)
)

/**
 * Pure deterministic calculation of all 12 rainbow dots for a given center, orbit radius,
 * dot size, and animation phase angle. Exposed cleanly for unit & Robolectric verification.
 */
fun computeRainbowLoaderDots(
    center: Offset,
    orbitRadius: Float,
    baseDotRadius: Float,
    rotationDegrees: Float,
    pulseWavePhase: Float = 0f
): List<RainbowLoaderDotSpec> {
    val stepDegrees = 360f / RAINBOW_LOADER_DOT_COUNT
    return List(RAINBOW_LOADER_DOT_COUNT) { idx ->
        val angleDeg = (rotationDegrees + idx * stepDegrees) % 360f
        val angleRad = (angleDeg.toDouble() * PI / 180.0)
        // Traveling soft pulse wave around the 12 dots so rotation feels fluid & luminous
        val normalizedWave = (0.5f + 0.5f * cos(((idx.toFloat() / RAINBOW_LOADER_DOT_COUNT) - pulseWavePhase) * 2.0 * PI).toFloat())
        val radiusScale = 0.72f + 0.44f * normalizedWave
        val dotAlpha = 0.56f + 0.44f * normalizedWave
        val dotR = (baseDotRadius * radiusScale).coerceAtLeast(1f)
        val cx = center.x + orbitRadius * cos(angleRad).toFloat()
        val cy = center.y + orbitRadius * sin(angleRad).toFloat()
        RainbowLoaderDotSpec(
            index = idx,
            angleDegrees = if (angleDeg < 0f) angleDeg + 360f else angleDeg,
            x = cx,
            y = cy,
            dotRadius = dotR,
            color = Design7RainbowPastelColors[idx % Design7RainbowPastelColors.size],
            highlightColor = Design7RainbowHighlightColors[idx % Design7RainbowHighlightColors.size],
            alpha = dotAlpha.coerceIn(0f, 1f),
            glowRadius = dotR * (2.15f + 0.45f * normalizedWave)
        )
    }
}

/**
 * Premium Rainbow Loader – Design 7.
 * Renders exactly 12 rotating rainbow-colored dots with soft pastel gradients and subtle glow,
 * powered by lifecycle-safe Compose `rememberInfiniteTransition` animations.
 */
@Composable
fun PremiumRainbowLoader(
    modifier: Modifier = Modifier,
    size: RainbowLoaderSize = RainbowLoaderSize.MEDIUM,
    customDiameter: Dp? = null,
    contentDesc: String = "Loading",
    showHaloBackdrop: Boolean = size != RainbowLoaderSize.SMALL,
    testTag: String = "premium_rainbow_loader"
) {
    val diameter = customDiameter ?: size.containerSize
    val transition = rememberInfiniteTransition(label = "premiumRainbowLoaderDesign7")

    val rotationDegrees by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rainbowOrbitRotation"
    )

    val pulseWavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rainbowPulseWave"
    )

    val haloBreath by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rainbowHaloBreath"
    )

    Canvas(
        modifier = modifier
            .size(diameter)
            .testTag(testTag)
            .semantics { contentDescription = contentDesc }
    ) {
        val minDim = this.size.minDimension
        val centerPoint = Offset(this.size.width / 2f, this.size.height / 2f)

        // Subtle soft pastel radial ambient halo
        if (showHaloBackdrop) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x30A678DE),
                        Color(0x2064B5F6),
                        Color(0x18FF7EB6),
                        Color.Transparent
                    ),
                    center = centerPoint,
                    radius = (minDim * 0.54f * haloBreath).coerceAtLeast(1f)
                ),
                radius = (minDim * 0.54f * haloBreath).coerceAtLeast(1f),
                center = centerPoint
            )
        }

        val orbitRadius = minDim * size.orbitRadiusFraction
        val baseDotRadius = minDim * size.baseDotFraction
        val dots = computeRainbowLoaderDots(
            center = centerPoint,
            orbitRadius = orbitRadius,
            baseDotRadius = baseDotRadius,
            rotationDegrees = rotationDegrees,
            pulseWavePhase = pulseWavePhase
        )

        // Draw subtle soft glow + pastel gradient body for all 12 dots
        dots.forEach { dot ->
            val dotCenter = Offset(dot.x, dot.y)

            // Outer pastel glow bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        dot.color.copy(alpha = 0.36f * dot.alpha),
                        dot.color.copy(alpha = 0.12f * dot.alpha),
                        Color.Transparent
                    ),
                    center = dotCenter,
                    radius = dot.glowRadius.coerceAtLeast(1f)
                ),
                radius = dot.glowRadius.coerceAtLeast(1f),
                center = dotCenter
            )

            // Pastel gradient core dot with soft inner sheen
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        dot.highlightColor.copy(alpha = dot.alpha),
                        dot.color.copy(alpha = dot.alpha),
                        dot.color.copy(alpha = (dot.alpha * 0.88f).coerceIn(0f, 1f))
                    ),
                    center = Offset(
                        dot.x - dot.dotRadius * 0.22f,
                        dot.y - dot.dotRadius * 0.22f
                    ),
                    radius = (dot.dotRadius * 1.25f).coerceAtLeast(1f)
                ),
                radius = dot.dotRadius,
                center = dotCenter
            )
        }
    }
}

/**
 * Reusable card presentation wrapping [PremiumRainbowLoader] for screens, modals,
 * PDF document loading, mock test preparation, and API sync waits.
 */
@Composable
fun PremiumRainbowLoadingCard(
    title: String,
    subtitle: String? = null,
    size: RainbowLoaderSize = RainbowLoaderSize.LARGE,
    modifier: Modifier = Modifier,
    testTag: String = "premium_rainbow_loading_card"
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, Color(0xFFE9D5FF)),
        shadowElevation = 6.dp,
        modifier = modifier
            .widthIn(min = 210.dp, max = 340.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                PremiumRainbowLoader(
                    size = size,
                    contentDesc = title,
                    showHaloBackdrop = true
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
