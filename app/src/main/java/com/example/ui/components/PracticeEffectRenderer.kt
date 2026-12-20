package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.model.PracticeEffectType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure intensity scaling calculator for Right Option Burst Effects.
 * Critical baseline: 50% == 1.0x exact baseline reproduction.
 * Formula: intensityMultiplier = intensityPercentage.coerceIn(0, 100) / 50f
 * - 0% = 0.0x (disabled)
 * - 25% = 0.5x
 * - 50% = 1.0x (exact baseline)
 * - 60% = 1.2x
 * - 75% = 1.5x
 * - 100% = 2.0x
 */
object PracticeBurstIntensityCalculator {
    const val MIN_PERCENTAGE = 0
    const val DEFAULT_PERCENTAGE = 50
    const val MAX_PERCENTAGE = 100
    const val STEP_PERCENTAGE = 5

    fun snapToStep(percentage: Int): Int {
        val clamped = percentage.coerceIn(MIN_PERCENTAGE, MAX_PERCENTAGE)
        return ((clamped + STEP_PERCENTAGE / 2) / STEP_PERCENTAGE) * STEP_PERCENTAGE
    }

    fun multiplierForPercentage(percentage: Int): Float {
        val clamped = percentage.coerceIn(MIN_PERCENTAGE, MAX_PERCENTAGE)
        return clamped / 50f
    }

    fun scaledParticleCount(baseCount: Int, multiplier: Float, minCount: Int = 4, maxCount: Int = baseCount * 2): Int {
        if (multiplier <= 0f) return 0
        return (baseCount * multiplier.coerceIn(0.5f, 2.0f)).toInt().coerceIn(minCount, maxCount)
    }

    fun scaledParticleSizeFactor(multiplier: Float): Float = multiplier.coerceIn(0.7f, 1.5f)
    fun scaledGlowFactor(multiplier: Float): Float = multiplier.coerceIn(0.5f, 1.5f)
    fun scaledSpreadFactor(multiplier: Float): Float = multiplier.coerceIn(0f, 2.0f)
}

/**
 * Renders the 7 Practice Success Animation Effects directly to Canvas with Intensity Scaling:
 * 50% = 1.0× baseline (exact current animation replication).
 * Intensity multiplier = intensityPercentage / 50f (0% = disabled, 25% = 0.5×, 50% = 1.0×, 100% = 2.0×).
 */
object PracticeEffectRenderer {

    private val confettiColors = listOf(
        Color(0xFFEF4444),
        Color(0xFFF59E0B),
        Color(0xFF10B981),
        Color(0xFF3B82F6),
        Color(0xFF8B5CF6),
        Color(0xFFEC4899),
        Color(0xFF06B6D4)
    )

    private val fireworkPalettes = listOf(
        listOf(Color(0xFFFF5252), Color(0xFFFFD740), Color(0xFFFFAB40)),
        listOf(Color(0xFF40C4FF), Color(0xFF7C4DFF), Color(0xFF18FFFF)),
        listOf(Color(0xFF69F0AE), Color(0xFFB2FF59), Color(0xFFFFFF00))
    )

    fun drawEffect(
        scope: DrawScope,
        effectType: PracticeEffectType,
        time: Float,
        intensity: Float = 1.0f
    ) {
        if (intensity <= 0f) return
        val t = time.coerceIn(0f, 1f)
        when (effectType) {
            PracticeEffectType.CONFETTI_POP -> drawConfettiPop(scope, t, intensity)
            PracticeEffectType.STAR_BURST -> drawStarBurst(scope, t, intensity)
            PracticeEffectType.FIREWORKS -> drawFireworks(scope, t, intensity)
            PracticeEffectType.SPARKLE_SHINE -> drawSparkleShine(scope, t, intensity)
            PracticeEffectType.COIN_SHOWER -> drawCoinShower(scope, t, intensity)
            PracticeEffectType.BIG_CHECK_POP -> drawBigCheckPop(scope, t, intensity)
            PracticeEffectType.SHATTER_FLASH -> drawShatterFlash(scope, t, intensity)
            PracticeEffectType.NONE -> Unit
        }
    }

    // 1. CONFETTI POP 🎉
    private fun drawConfettiPop(scope: DrawScope, time: Float, intensity: Float) {
        val centerX = scope.size.width * 0.5f
        val centerY = scope.size.height * 0.45f
        val maxRadius = scope.size.minDimension * 0.55f * intensity
        val alpha = (1f - (time * 0.85f)).coerceIn(0f, 1f)
        val count = (36f * intensity.coerceIn(0.5f, 2.0f)).toInt().coerceIn(12, 72)

        val burstProgress = 1f - (1f - time) * (1f - time)
        val gravity = time * time * scope.size.height * 0.28f * intensity.coerceIn(0.5f, 1.5f)

        for (i in 0 until count) {
            val seed = (i * 73 + 19) % 100 / 100f
            val angle = (i.toFloat() / count) * 2f * PI.toFloat() + (seed * 0.35f)
            val speedFactor = 0.45f + seed * 0.65f
            val dist = burstProgress * maxRadius * speedFactor
            val x = centerX + cos(angle) * dist
            val y = centerY + sin(angle) * dist + gravity * (0.6f + seed * 0.6f)
            val rotation = (time * 360f * (if (i % 2 == 0) 1f else -1f)) + (i * 25f)
            val w = (14f + (i % 3) * 5f) * intensity.coerceIn(0.7f, 1.5f)
            val h = (8f + (i % 2) * 4f) * intensity.coerceIn(0.7f, 1.5f)
            val color = confettiColors[i % confettiColors.size].copy(alpha = alpha)

            scope.rotate(degrees = rotation, pivot = Offset(x, y)) {
                drawRect(
                    color = color,
                    topLeft = Offset(x - w / 2f, y - h / 2f),
                    size = Size(w, h)
                )
            }
        }
    }

    // 2. STAR BURST ⭐
    private fun drawStarBurst(scope: DrawScope, time: Float, intensity: Float) {
        val centerX = scope.size.width * 0.5f
        val centerY = scope.size.height * 0.45f
        val maxRadius = scope.size.minDimension * 0.48f * intensity
        val alpha = (1f - time * time).coerceIn(0f, 1f)
        val easeOut = 1f - (1f - time) * (1f - time)

        // Subtle golden center glow
        scope.drawCircle(
            color = Color(0xFFFFD700).copy(alpha = (1f - time) * 0.28f * intensity.coerceIn(0.5f, 1.5f)),
            radius = maxRadius * 0.55f * easeOut,
            center = Offset(centerX, centerY)
        )

        val starCount = (14f * intensity.coerceIn(0.5f, 2.0f)).toInt().coerceIn(6, 28)
        for (i in 0 until starCount) {
            val ring = if (i < starCount / 2) 1f else 0.58f
            val angle = (i.toFloat() / starCount) * 2f * PI.toFloat() + (time * 0.8f)
            val dist = easeOut * maxRadius * ring
            val x = centerX + cos(angle) * dist
            val y = centerY + sin(angle) * dist
            val starRadius = (22f * ring * (1f - time * 0.45f) * intensity.coerceIn(0.7f, 1.5f)).coerceAtLeast(6f)
            val rotation = time * 180f * (if (i % 2 == 0) 1f else -1f)

            // Outer golden glow around each star
            scope.drawCircle(
                color = Color(0xFFF59E0B).copy(alpha = alpha * 0.35f * intensity.coerceIn(0.5f, 1.5f)),
                radius = starRadius * 1.35f,
                center = Offset(x, y)
            )

            scope.rotate(degrees = rotation, pivot = Offset(x, y)) {
                val starPath = createFivePointStarPath(x, y, starRadius, starRadius * 0.45f)
                drawPath(
                    path = starPath,
                    color = if (i % 2 == 0) Color(0xFFFFD700).copy(alpha = alpha)
                    else Color(0xFFFEF08A).copy(alpha = alpha)
                )
            }
        }
    }

    // 3. FIREWORKS 🎆
    private fun drawFireworks(scope: DrawScope, time: Float, intensity: Float) {
        val w = scope.size.width
        val h = scope.size.height
        val burstOrigins = listOf(
            Triple(w * 0.5f, h * 0.38f, 0.0f),
            Triple(w * 0.28f, h * 0.32f, 0.16f),
            Triple(w * 0.72f, h * 0.34f, 0.28f)
        )

        burstOrigins.forEachIndexed { burstIdx, (cx, cy, startDelay) ->
            val localT = ((time - startDelay) / (1f - startDelay)).coerceIn(0f, 1f)
            if (localT > 0f) {
                val ease = 1f - (1f - localT) * (1f - localT)
                val alpha = (1f - localT * localT).coerceIn(0f, 1f)
                val maxR = scope.size.minDimension * 0.34f * intensity
                val gravity = localT * localT * h * 0.12f * intensity.coerceIn(0.5f, 1.5f)
                val palette = fireworkPalettes[burstIdx % fireworkPalettes.size]
                val spokes = (16f * intensity.coerceIn(0.5f, 2.0f)).toInt().coerceIn(8, 32)

                for (i in 0 until spokes) {
                    val angle = (i.toFloat() / spokes) * 2f * PI.toFloat()
                    val dist = ease * maxR
                    val tailDist = (ease - 0.14f).coerceAtLeast(0f) * maxR
                    val x = cx + cos(angle) * dist
                    val y = cy + sin(angle) * dist + gravity
                    val tx = cx + cos(angle) * tailDist
                    val ty = cy + sin(angle) * tailDist + gravity * 0.75f
                    val color = palette[i % palette.size].copy(alpha = alpha)

                    scope.drawLine(
                        color = color.copy(alpha = alpha * 0.65f),
                        start = Offset(tx, ty),
                        end = Offset(x, y),
                        strokeWidth = 4.5f * intensity.coerceIn(0.7f, 1.5f),
                        cap = StrokeCap.Round
                    )
                    scope.drawCircle(
                        color = color,
                        radius = 6.5f * (1f - localT * 0.4f) * intensity.coerceIn(0.7f, 1.5f),
                        center = Offset(x, y)
                    )
                }
            }
        }
    }

    // 4. SPARKLE SHINE ✨
    private fun drawSparkleShine(scope: DrawScope, time: Float, intensity: Float) {
        val w = scope.size.width
        val h = scope.size.height
        val sparklePositions = listOf(
            Offset(w * 0.50f, h * 0.42f),
            Offset(w * 0.30f, h * 0.32f),
            Offset(w * 0.70f, h * 0.34f),
            Offset(w * 0.24f, h * 0.52f),
            Offset(w * 0.76f, h * 0.50f),
            Offset(w * 0.40f, h * 0.25f),
            Offset(w * 0.62f, h * 0.26f),
            Offset(w * 0.36f, h * 0.58f),
            Offset(w * 0.64f, h * 0.58f),
            Offset(w * 0.50f, h * 0.28f)
        )

        val activeCount = (sparklePositions.size * intensity.coerceIn(0.5f, 2.0f)).toInt().coerceIn(4, sparklePositions.size)
        for (idx in 0 until activeCount) {
            val pos = sparklePositions[idx]
            val phase = (idx * 0.08f) % 0.4f
            val localT = ((time - phase) / (1f - phase)).coerceIn(0f, 1f)
            if (localT > 0f && localT < 1f) {
                val twinkle = sin(localT * PI.toFloat())
                val scale = (0.4f + 0.85f * twinkle) * intensity
                val radius = (if (idx % 3 == 0) 30f else 22f) * scale
                val alpha = twinkle.coerceIn(0f, 1f)
                val diamondColor = if (idx % 2 == 0) Color(0xFFFFD700) else Color(0xFF38BDF8)

                scope.drawCircle(
                    color = diamondColor.copy(alpha = alpha * 0.28f * intensity.coerceIn(0.5f, 1.5f)),
                    radius = radius * 1.2f,
                    center = pos
                )

                val sparklePath = createFourPointDiamondPath(pos.x, pos.y, radius, radius * 0.24f)
                scope.drawPath(
                    path = sparklePath,
                    color = diamondColor.copy(alpha = alpha)
                )
                val innerPath = createFourPointDiamondPath(pos.x, pos.y, radius * 0.55f, radius * 0.14f)
                scope.drawPath(
                    path = innerPath,
                    color = Color.White.copy(alpha = alpha)
                )
            }
        }
    }

    // 5. COIN SHOWER 🪙
    private fun drawCoinShower(scope: DrawScope, time: Float, intensity: Float) {
        val w = scope.size.width
        val h = scope.size.height
        val coinCount = (18f * intensity.coerceIn(0.5f, 2.0f)).toInt().coerceIn(8, 36)
        val alpha = (1f - (time - 0.65f).coerceAtLeast(0f) / 0.35f).coerceIn(0f, 1f)

        for (i in 0 until coinCount) {
            val colFraction = ((i * 37 + 11) % 100) / 100f
            val startDelay = (i % 6) * 0.06f
            val localT = ((time - startDelay) / (1f - startDelay)).coerceIn(0f, 1f)
            if (localT > 0f) {
                val x = w * (0.12f + colFraction * 0.76f)
                val startY = h * 0.08f
                val fallDist = h * 0.78f * intensity
                val y = startY + (localT * localT * 0.65f + localT * 0.35f) * fallDist
                val spinX = cos(localT * PI.toFloat() * 4f + i).let { kotlin.math.abs(it).coerceAtLeast(0.28f) }
                val coinRadius = 18f * intensity.coerceIn(0.7f, 1.4f)

                scope.withTransform({
                    translate(left = x, top = y)
                    scale(scaleX = spinX, scaleY = 1f, pivot = Offset.Zero)
                }) {
                    // Outer gold coin
                    drawCircle(
                        color = Color(0xFFF59E0B).copy(alpha = alpha),
                        radius = coinRadius,
                        center = Offset.Zero
                    )
                    // Inner bright gold face
                    drawCircle(
                        color = Color(0xFFFFD700).copy(alpha = alpha),
                        radius = coinRadius * 0.78f,
                        center = Offset.Zero
                    )
                    // Specular highlight
                    drawCircle(
                        color = Color(0xFFFEF08A).copy(alpha = alpha * 0.9f),
                        radius = coinRadius * 0.35f,
                        center = Offset(-coinRadius * 0.2f, -coinRadius * 0.2f)
                    )
                }
            }
        }
    }

    // 6. BIG CHECK POP ✅
    private fun drawBigCheckPop(scope: DrawScope, time: Float, intensity: Float) {
        val centerX = scope.size.width * 0.5f
        val centerY = scope.size.height * 0.44f

        val scale = when {
            time < 0.25f -> (time / 0.25f) * 1.18f
            time < 0.45f -> 1.18f - ((time - 0.25f) / 0.20f) * 0.18f
            else -> 1.0f + ((time - 0.45f) / 0.55f) * 0.08f
        } * intensity

        val alpha = when {
            time < 0.70f -> 1f
            else -> (1f - (time - 0.70f) / 0.30f).coerceIn(0f, 1f)
        }

        val baseRadius = (scope.size.minDimension * 0.16f).coerceIn(52f, 96f) * scale

        // Expanding soft green halo ring
        scope.drawCircle(
            color = Color(0xFF22C55E).copy(alpha = (1f - time) * 0.32f * intensity.coerceIn(0.5f, 1.5f)),
            radius = baseRadius * (1f + time * 0.65f),
            center = Offset(centerX, centerY)
        )

        // Solid green badge circle
        scope.drawCircle(
            color = Color(0xFF16A34A).copy(alpha = alpha),
            radius = baseRadius,
            center = Offset(centerX, centerY)
        )

        // Crisp white border ring
        scope.drawCircle(
            color = Color.White.copy(alpha = alpha * 0.9f),
            radius = baseRadius * 0.88f,
            center = Offset(centerX, centerY),
            style = Stroke(width = 4f * intensity.coerceIn(0.7f, 1.5f))
        )

        // White checkmark path
        val checkPath = Path().apply {
            moveTo(centerX - baseRadius * 0.38f, centerY + baseRadius * 0.02f)
            lineTo(centerX - baseRadius * 0.10f, centerY + baseRadius * 0.30f)
            lineTo(centerX + baseRadius * 0.42f, centerY - baseRadius * 0.26f)
        }
        scope.drawPath(
            path = checkPath,
            color = Color.White.copy(alpha = alpha),
            style = Stroke(
                width = (baseRadius * 0.18f).coerceAtLeast(8f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }

    // 7. SHATTER FLASH 💥
    private fun drawShatterFlash(scope: DrawScope, time: Float, intensity: Float) {
        val centerX = scope.size.width * 0.5f
        val centerY = scope.size.height * 0.45f
        val maxRadius = scope.size.minDimension * 0.52f * intensity

        // Immediate short luminous flash
        if (time < 0.35f) {
            val flashAlpha = (1f - (time / 0.35f)) * 0.38f * intensity.coerceIn(0.5f, 1.5f)
            scope.drawRect(
                color = Color(0xFFA7F3D0).copy(alpha = flashAlpha),
                topLeft = Offset.Zero,
                size = scope.size
            )
        }

        val easeOut = 1f - (1f - time) * (1f - time)
        val shardAlpha = (1f - time).coerceIn(0f, 1f)
        val shardCount = (16f * intensity.coerceIn(0.5f, 2.0f)).toInt().coerceIn(8, 32)

        for (i in 0 until shardCount) {
            val angle = (i.toFloat() / shardCount) * 2f * PI.toFloat() + (i % 3) * 0.12f
            val speed = 0.55f + (i % 4) * 0.15f
            val dist = easeOut * maxRadius * speed
            val x = centerX + cos(angle) * dist
            val y = centerY + sin(angle) * dist
            val shardSize = (24f - i % 3 * 4f) * (1f - time * 0.4f) * intensity.coerceIn(0.7f, 1.5f)
            val rot = time * 240f * (if (i % 2 == 0) 1f else -1f) + i * 30f

            val shardColor = when (i % 3) {
                0 -> Color(0xFF10B981)
                1 -> Color(0xFF34D399)
                else -> Color(0xFFFBBF24)
            }.copy(alpha = shardAlpha)

            scope.rotate(degrees = rot, pivot = Offset(x, y)) {
                val shardPath = Path().apply {
                    moveTo(x, y - shardSize)
                    lineTo(x + shardSize * 0.75f, y + shardSize * 0.6f)
                    lineTo(x - shardSize * 0.65f, y + shardSize * 0.35f)
                    close()
                }
                drawPath(path = shardPath, color = shardColor)
            }
        }
    }

    private fun createFivePointStarPath(
        cx: Float,
        cy: Float,
        outerRadius: Float,
        innerRadius: Float
    ): Path {
        val path = Path()
        val points = 5
        val angleStep = PI.toFloat() / points
        var angle = -PI.toFloat() / 2f
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outerRadius else innerRadius
            val x = cx + cos(angle) * r
            val y = cy + sin(angle) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            angle += angleStep
        }
        path.close()
        return path
    }

    private fun createFourPointDiamondPath(
        cx: Float,
        cy: Float,
        outerRadius: Float,
        innerRadius: Float
    ): Path {
        val path = Path()
        val points = 4
        val angleStep = PI.toFloat() / points
        var angle = -PI.toFloat() / 2f
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outerRadius else innerRadius
            val x = cx + cos(angle) * r
            val y = cy + sin(angle) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            angle += angleStep
        }
        path.close()
        return path
    }
}
