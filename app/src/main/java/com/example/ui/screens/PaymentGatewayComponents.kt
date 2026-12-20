package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SubscriptionRepository
import com.example.model.PlanStatus
import com.example.model.SubscriptionPlan
import com.example.util.GatewayConfig
import com.example.util.PaymentCheckoutStatus
import kotlin.math.roundToInt

// Luxury palette tokens matching the reference design
internal object PaymentGatewayPalette {
    val DeepPlum = Color(0xFF3B0764)
    val RichPlum = Color(0xFF4A044E)
    val MutedPlum = Color(0xFF4C3A5E)
    val SlateDark = Color(0xFF1E1B4B)
    val SlateMuted = Color(0xFF64748B)
    val GoldPrimary = Color(0xFFF59E0B)
    val GoldDark = Color(0xFFD97706)
    val GoldLight = Color(0xFFFDE68A)
    val DiscountBg = Color(0xFFBBF7D0)
    val DiscountText = Color(0xFF166534)
    val GreenTrust = Color(0xFF16A34A)
    val PurpleSelectedBorder = Color(0xFF9333EA)
    val PurpleAccent = Color(0xFF7C3AED)
    val UnselectedBorder = Color(0xFFEAE0F3)
    val DividerLine = Color(0xFFE5DCEB)
    val WarmDividerLine = Color(0xFFE8D8BE)
}

data class ResolvedPlanSummary(
    val planId: String,
    val isValid: Boolean,
    val isOneDayPass: Boolean,
    val displayName: String,
    val secondarySubtitle: String,
    val payableAmount: Int,
    val originalPrice: Int,
    val discountPercentage: Int,
    val validityTitle: String,
    val durationHours: Long,
    val badgeLabel: String?,
    val benefitHighlights: List<String>,
    val allFeatures: List<String>
)

data class ResolvedGatewayItem(
    val gatewayId: String, // "razorpay", "cashfree", "google_play"
    val selectionKey: String, // "razorpay", "cashfree", "play_billing"
    val config: GatewayConfig,
    val subtitleText: String,
    val trustTagline: String,
    val badgeText: String?
)

object PaymentGatewayResolver {
    fun resolvePlanSummary(
        planId: String,
        isOneDayPass: Boolean,
        plans: List<SubscriptionPlan>,
        activeGatewayConfig: GatewayConfig?
    ): ResolvedPlanSummary {
        if (isOneDayPass) {
            val repoOneDay = plans.find { it.id == "1_day_pass" && !it.isSoftDeleted }
            val basePrice = activeGatewayConfig?.oneDayPassPriceInr?.takeIf { it > 0 }
                ?: repoOneDay?.price?.takeIf { it > 0 }
                ?: 15
            return ResolvedPlanSummary(
                planId = "1_day_pass",
                isValid = basePrice > 0,
                isOneDayPass = true,
                displayName = "1-Day VIP Pass",
                secondarySubtitle = "24 Hours Full Access Pass",
                payableAmount = basePrice,
                originalPrice = 0,
                discountPercentage = 0,
                validityTitle = "24 Hours",
                durationHours = 24L,
                badgeLabel = "Quick Pass",
                benefitHighlights = listOf(
                    "All Learning\nContent",
                    "Offline\nAccess",
                    "Premium\nFeatures"
                ),
                allFeatures = listOf("All Subjects Unlocked", "Full Mock Tests", "24 Hours VIP Access")
            )
        }

        val matchedPlan = plans.find { it.id == planId && !it.isSoftDeleted }
        if (matchedPlan == null || matchedPlan.price <= 0 || matchedPlan.status == PlanStatus.INACTIVE || matchedPlan.status == PlanStatus.EXPIRED) {
            return ResolvedPlanSummary(
                planId = planId,
                isValid = false,
                isOneDayPass = false,
                displayName = "Unavailable Plan",
                secondarySubtitle = "Please go back and select an active subscription plan",
                payableAmount = 0,
                originalPrice = 0,
                discountPercentage = 0,
                validityTitle = "—",
                durationHours = 0L,
                badgeLabel = null,
                benefitHighlights = emptyList(),
                allFeatures = emptyList()
            )
        }

        val overridePrice = activeGatewayConfig?.planPriceOverrides?.get(planId)?.takeIf { it > 0 }
        val payable = overridePrice ?: matchedPlan.price
        val original = matchedPlan.originalPrice.takeIf { it > payable } ?: 0
        val computedDiscount = if (original > payable && payable > 0) {
            (((original - payable) * 100.0) / original).roundToInt().coerceIn(1, 99)
        } else {
            0
        }

        val resolvedDays = matchedPlan.durationDays.takeIf { it > 0 }
            ?: SubscriptionRepository.calculateValidityDays(planId, matchedPlan.name, false)

        val validityLabel = if (planId == "offline_99") {
            "Active Plan"
        } else {
            formatShortValidity(planId, matchedPlan.name, resolvedDays)
        }

        val durationHours = if (planId == "offline_99") {
            360 * 24L
        } else {
            resolvedDays * 24L
        }

        val secondaryTitle = when {
            matchedPlan.name.isNotBlank() && matchedPlan.subtitle.isNotBlank() ->
                "${matchedPlan.subtitle} (${matchedPlan.name})"
            matchedPlan.name.isNotBlank() -> matchedPlan.name
            else -> "Premium Learning Plan"
        }

        val badge = when {
            matchedPlan.isBestValue -> "Most Popular"
            matchedPlan.subtitle.isNotBlank() -> matchedPlan.subtitle
            else -> null
        }

        val highlights = buildDynamicBenefitHighlights(matchedPlan.features)

        return ResolvedPlanSummary(
            planId = matchedPlan.id,
            isValid = payable > 0,
            isOneDayPass = false,
            displayName = matchedPlan.name,
            secondarySubtitle = secondaryTitle,
            payableAmount = payable,
            originalPrice = original,
            discountPercentage = computedDiscount,
            validityTitle = validityLabel,
            durationHours = durationHours,
            badgeLabel = badge,
            benefitHighlights = highlights,
            allFeatures = matchedPlan.features
        )
    }

    private fun formatShortValidity(planId: String, planName: String, durationDays: Int = 0): String {
        val trimmedName = planName.trim()
        val combined = "$planId $trimmedName".lowercase()
        val monthMatch = Regex("""(\d+)\s*_?\s*month""").find(combined)
        if (monthMatch != null) {
            val count = monthMatch.groupValues[1].toIntOrNull() ?: 1
            return if (count == 1) "1 Month" else "$count Months"
        }
        val yearMatch = Regex("""(\d+)\s*_?\s*year""").find(combined)
        if (yearMatch != null) {
            val count = yearMatch.groupValues[1].toIntOrNull() ?: 1
            return if (count == 1) "12 Months" else "$count Years"
        }
        val days = durationDays.takeIf { it > 0 }
            ?: SubscriptionRepository.calculateValidityDays(planId, trimmedName, false)
        return if (days == 1) "24 Hours" else "$days Days"
    }

    private fun buildDynamicBenefitHighlights(features: List<String>): List<String> {
        val cleaned = features.map { it.trim() }.filter { it.isNotBlank() }
        val learningHighlight = cleaned.firstOrNull {
            it.contains("subject", ignoreCase = true) ||
                it.contains("mcq", ignoreCase = true) ||
                it.contains("learning", ignoreCase = true) ||
                it.contains("mock", ignoreCase = true) ||
                it.contains("everything", ignoreCase = true)
        }?.let { compactTwoLineBenefit(it, "All Learning\nContent") } ?: "All Learning\nContent"

        val offlineHighlight = cleaned.firstOrNull {
            it.contains("offline", ignoreCase = true) ||
                it.contains("pdf", ignoreCase = true) ||
                it.contains("download", ignoreCase = true)
        }?.let { compactTwoLineBenefit(it, "Offline\nAccess") }
            ?: cleaned.getOrNull(1)?.let { compactTwoLineBenefit(it, "Offline\nAccess") }
            ?: "Offline\nAccess"

        val premiumHighlight = cleaned.firstOrNull { feat ->
            feat != cleaned.firstOrNull() && (
                feat.contains("mock", ignoreCase = true) ||
                    feat.contains("analytics", ignoreCase = true) ||
                    feat.contains("rank", ignoreCase = true) ||
                    feat.contains("unlimited", ignoreCase = true) ||
                    feat.contains("tracker", ignoreCase = true) ||
                    feat.contains("pdf", ignoreCase = true)
                )
        }?.let { compactTwoLineBenefit(it, "Premium\nFeatures") }
            ?: cleaned.lastOrNull()?.let { compactTwoLineBenefit(it, "Premium\nFeatures") }
            ?: "Premium\nFeatures"

        return listOf(learningHighlight, offlineHighlight, premiumHighlight)
    }

    private fun compactTwoLineBenefit(raw: String, fallback: String): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("offline") -> "Offline\nAccess"
            lower.contains("all subjects") || lower.contains("all learning") -> "All Learning\nContent"
            lower.contains("full length mock") || lower.contains("mock test") -> "Full Mock\nTests"
            lower.contains("monthly pdf") || lower.contains("pdf bundle") -> "Monthly PDF\nBundles"
            lower.contains("unlimited") -> "Unlimited\nAttempts"
            lower.contains("analytics") || lower.contains("tracker") -> "Smart\nAnalytics"
            lower.contains("rank") || lower.contains("daily practice") -> "Daily Sets\n& Rank"
            lower.contains("mcq") -> "Topic-wise\nMCQs"
            else -> {
                val words = raw.split(Regex("\\s+")).filter { it.isNotBlank() }
                when {
                    words.isEmpty() -> fallback
                    words.size == 1 -> words[0].take(14)
                    else -> "${words[0].take(12)}\n${words[1].take(12)}"
                }
            }
        }
    }

    fun resolveAvailableGateways(
        globalMaintenance: Boolean,
        razorpayConfig: GatewayConfig,
        cashfreeConfig: GatewayConfig,
        playBillingConfig: GatewayConfig
    ): List<ResolvedGatewayItem> {
        if (globalMaintenance) return emptyList()
        val items = mutableListOf<ResolvedGatewayItem>()
        if (razorpayConfig.isEnabled && !razorpayConfig.maintenanceMode) {
            items.add(
                ResolvedGatewayItem(
                    gatewayId = "razorpay",
                    selectionKey = "razorpay",
                    config = razorpayConfig,
                    subtitleText = "Cards • UPI • NetBanking • Wallets & More",
                    trustTagline = "Trusted by\nLakhs of Users",
                    badgeText = razorpayConfig.badgeText
                        .replace("★", "")
                        .trim()
                        .ifBlank { "Recommended" }
                        .let { if (it.equals("RECOMMENDED", ignoreCase = true)) "Recommended" else it }
                )
            )
        }
        if (cashfreeConfig.isEnabled && !cashfreeConfig.maintenanceMode) {
            items.add(
                ResolvedGatewayItem(
                    gatewayId = "cashfree",
                    selectionKey = "cashfree",
                    config = cashfreeConfig,
                    subtitleText = "UPI • Cards • NetBanking • Wallets & More",
                    trustTagline = "RBI Compliant\n& Secure",
                    badgeText = cashfreeConfig.badgeText.replace("★", "").trim().takeIf { it.isNotBlank() }
                )
            )
        }
        if (playBillingConfig.isEnabled && !playBillingConfig.maintenanceMode) {
            items.add(
                ResolvedGatewayItem(
                    gatewayId = "google_play",
                    selectionKey = "play_billing",
                    config = playBillingConfig,
                    subtitleText = "Pay using your Google Play account",
                    trustTagline = "Official\nGoogle Partner",
                    badgeText = playBillingConfig.badgeText.replace("★", "").trim().takeIf { it.isNotBlank() }
                )
            )
        }
        return items
    }
}

/**
 * Luminous light pink, ivory, and white background matching the reference screen.
 */
@Composable
fun PaymentGatewayLuxuryBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0xFFFCE3F1),
                        0.16f to Color(0xFFFDF0F8),
                        0.45f to Color(0xFFFFFDFB),
                        0.82f to Color(0xFFFFF8FC),
                        1.00f to Color(0xFFFCE4F2)
                    )
                )
            )
    ) {
        // Subtle luminous rose-ivory radial highlights (no busy patterns)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55F9A8D4), Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.04f),
                    radius = size.width * 0.65f
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.92f, size.height * 0.04f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x40FDE68A), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.28f),
                    radius = size.width * 0.55f
                ),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.12f, size.height * 0.28f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x45F472B6), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.98f),
                    radius = size.width * 0.7f
                ),
                radius = size.width * 0.7f,
                center = Offset(size.width * 0.5f, size.height * 0.98f)
            )
        }
        content()
    }
}

/**
 * Purple security shield with golden border, white checkmark, and golden laurel wreath.
 */
@Composable
fun SecurityShieldLaurelBadge(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(50.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Golden laurel wreath arcs & leaf accents on left and right
        val wreathStroke = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
        val goldBrush = Brush.verticalGradient(listOf(Color(0xFFF59E0B), Color(0xFFB45309)))

        // Left wreath stem
        val leftStem = Path().apply {
            moveTo(cx - w * 0.12f, h * 0.88f)
            cubicTo(w * 0.10f, h * 0.78f, w * 0.06f, h * 0.42f, w * 0.18f, h * 0.20f)
        }
        drawPath(leftStem, brush = goldBrush, style = wreathStroke)

        // Right wreath stem
        val rightStem = Path().apply {
            moveTo(cx + w * 0.12f, h * 0.88f)
            cubicTo(w * 0.90f, h * 0.78f, w * 0.94f, h * 0.42f, w * 0.82f, h * 0.20f)
        }
        drawPath(rightStem, brush = goldBrush, style = wreathStroke)

        // Laurel leaves
        val leafOffsets = listOf(0.27f to 0.12f, 0.43f to 0.08f, 0.59f to 0.11f, 0.73f to 0.19f)
        leafOffsets.forEach { (yFrac, xFrac) ->
            drawOval(
                color = Color(0xFFD97706),
                topLeft = Offset(w * xFrac - w * 0.05f, h * yFrac),
                size = Size(w * 0.11f, h * 0.065f)
            )
            drawOval(
                color = Color(0xFFD97706),
                topLeft = Offset(w * (1f - xFrac) - w * 0.06f, h * yFrac),
                size = Size(w * 0.11f, h * 0.065f)
            )
        }

        // Shield body
        val shieldPath = Path().apply {
            moveTo(cx, h * 0.12f)
            lineTo(w * 0.76f, h * 0.23f)
            lineTo(w * 0.74f, h * 0.52f)
            cubicTo(w * 0.73f, h * 0.71f, cx + w * 0.10f, h * 0.81f, cx, h * 0.86f)
            cubicTo(cx - w * 0.10f, h * 0.81f, w * 0.27f, h * 0.71f, w * 0.26f, h * 0.52f)
            lineTo(w * 0.24f, h * 0.23f)
            close()
        }
        drawPath(
            path = shieldPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF9333EA), Color(0xFF6B21A8), Color(0xFF4C1D95))
            )
        )
        drawPath(
            path = shieldPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFDE68A), Color(0xFFF59E0B), Color(0xFFD97706))
            ),
            style = Stroke(width = w * 0.065f, join = StrokeJoin.Round)
        )

        // Crisp white checkmark
        val checkPath = Path().apply {
            moveTo(w * 0.39f, h * 0.49f)
            lineTo(w * 0.47f, h * 0.58f)
            lineTo(w * 0.63f, h * 0.39f)
        }
        drawPath(
            path = checkPath,
            color = Color.White,
            style = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * 4-item security benefits pill banner directly beneath the screen header.
 */
@Composable
fun SecurityBenefitsBanner(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, Color(0xFFF2E2F4)),
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("security_benefits_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SecurityBenefitItem(
                icon = {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = PaymentGatewayPalette.GreenTrust,
                        modifier = Modifier.size(17.dp)
                    )
                },
                label = "100% Secure\nPayments",
                modifier = Modifier.weight(1.02f)
            )
            VerticalBenefitDivider(height = 24.dp, color = PaymentGatewayPalette.DividerLine)
            SecurityBenefitItem(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = PaymentGatewayPalette.GoldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                label = "Instant\nActivation",
                modifier = Modifier.weight(0.86f)
            )
            VerticalBenefitDivider(height = 24.dp, color = PaymentGatewayPalette.DividerLine)
            SecurityBenefitItem(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = PaymentGatewayPalette.GoldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = "Encrypted\n& Safe",
                modifier = Modifier.weight(0.86f)
            )
            VerticalBenefitDivider(height = 24.dp, color = PaymentGatewayPalette.DividerLine)
            SecurityBenefitItem(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = PaymentGatewayPalette.GoldPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                },
                label = "Official\nPayment Partners",
                modifier = Modifier.weight(1.18f)
            )
        }
    }
}

@Composable
private fun SecurityBenefitItem(
    icon: @Composable () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = label,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            color = PaymentGatewayPalette.SlateDark,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VerticalBenefitDivider(height: Dp, color: Color) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(height)
            .background(color)
    )
}

/**
 * Metallic gold crown icon for Selected Plan card.
 */
@Composable
fun GoldenCrownIcon(
    size: Dp = 32.dp,
    outlinedOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val crownPath = Path().apply {
            moveTo(w * 0.14f, h * 0.74f)
            lineTo(w * 0.08f, h * 0.30f)
            lineTo(w * 0.33f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.67f, h * 0.50f)
            lineTo(w * 0.92f, h * 0.30f)
            lineTo(w * 0.86f, h * 0.74f)
            close()
        }
        val goldGradient = Brush.verticalGradient(
            listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFD97706))
        )
        if (outlinedOnly) {
            drawPath(
                path = crownPath,
                color = Color(0xFFD97706),
                style = Stroke(width = w * 0.08f, join = StrokeJoin.Round, cap = StrokeCap.Round)
            )
            drawRoundRect(
                color = Color(0xFFD97706),
                topLeft = Offset(w * 0.15f, h * 0.80f),
                size = Size(w * 0.70f, h * 0.09f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
        } else {
            drawPath(path = crownPath, brush = goldGradient)
            drawPath(
                path = crownPath,
                color = Color(0xFFB45309).copy(alpha = 0.35f),
                style = Stroke(width = w * 0.03f, join = StrokeJoin.Round)
            )
            // Crown base band
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(Color(0xFFD97706), Color(0xFFFBBF24), Color(0xFFD97706))),
                topLeft = Offset(w * 0.14f, h * 0.77f),
                size = Size(w * 0.72f, h * 0.11f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
            )
            // Tip jewels
            drawCircle(color = Color(0xFFF59E0B), radius = w * 0.055f, center = Offset(w * 0.09f, h * 0.28f))
            drawCircle(color = Color(0xFFF59E0B), radius = w * 0.065f, center = Offset(w * 0.50f, h * 0.16f))
            drawCircle(color = Color(0xFFF59E0B), radius = w * 0.055f, center = Offset(w * 0.91f, h * 0.28f))
            // Center gleam
            drawCircle(color = Color(0xFFFFFBEB), radius = w * 0.045f, center = Offset(w * 0.50f, h * 0.56f))
        }
    }
}

/**
 * Dynamic Selected Plan luxury ivory-gold card matching the reference design.
 * Never hardcodes price, original price, discount, validity, or benefits.
 */
@Composable
fun SelectedPlanLuxuryCard(
    plan: ResolvedPlanSummary,
    modifier: Modifier = Modifier
) {
    val goldBorder = Brush.linearGradient(
        colors = listOf(
            Color(0xFFFCD34D),
            Color(0xFFF59E0B),
            Color(0xFFFDE68A),
            Color(0xFFD97706)
        )
    )
    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.6.dp, goldBorder),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(22.dp),
                ambientColor = Color(0x33D97706),
                spotColor = Color(0x28D97706)
            )
            .testTag("selected_plan_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFFEF9),
                            Color(0xFFFFF8E8),
                            Color(0xFFFFFDF6)
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Top Row: Crown + Title/Plan Name + Popular/Plan Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    GoldenCrownIcon(size = 34.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Selected Plan",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = PaymentGatewayPalette.RichPlum,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = plan.secondarySubtitle,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = PaymentGatewayPalette.MutedPlum,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("selected_plan_name")
                        )
                    }
                }

                if (!plan.badgeLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xFFF59E0B), Color(0xFFEA580C))
                                )
                            )
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                            .testTag("selected_plan_badge")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFFFEF08A),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = plan.badgeLabel,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Middle Price Row (Centered, 100% Dynamic)
            if (plan.isValid) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "₹ ${plan.payableAmount}",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = PaymentGatewayPalette.RichPlum,
                        letterSpacing = (-0.5).sp,
                        modifier = Modifier.testTag("selected_plan_price")
                    )

                    if (plan.originalPrice > plan.payableAmount) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "₹${plan.originalPrice}",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PaymentGatewayPalette.SlateMuted,
                            textDecoration = TextDecoration.LineThrough,
                            modifier = Modifier.testTag("selected_plan_original_price")
                        )
                    }

                    if (plan.discountPercentage > 0) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = PaymentGatewayPalette.DiscountBg
                        ) {
                            Text(
                                text = "${plan.discountPercentage}% OFF",
                                color = PaymentGatewayPalette.DiscountText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .padding(horizontal = 11.dp, vertical = 4.dp)
                                    .testTag("selected_plan_discount")
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Plan Unavailable",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB91C1C),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .testTag("selected_plan_unavailable")
                )
            }

            if (plan.isValid) {
                Spacer(modifier = Modifier.height(12.dp))

                // Bottom Dynamic Benefits Strip inside Selected Plan Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFFDF8).copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, Color(0xFFF3E2C3)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("selected_plan_benefits")
                ) {
                    val h0 = plan.benefitHighlights.getOrElse(0) { "All Learning\nContent" }
                    val h1 = plan.benefitHighlights.getOrElse(1) { "Offline\nAccess" }
                    val h2 = plan.benefitHighlights.getOrElse(2) { "Premium\nFeatures" }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlanBenefitCell(
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = Color(0xFF7E22CE),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = "${plan.validityTitle}\nValidity",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("selected_plan_validity")
                        )
                        VerticalBenefitDivider(height = 24.dp, color = PaymentGatewayPalette.WarmDividerLine)
                        PlanBenefitCell(
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.AllInclusive,
                                    contentDescription = null,
                                    tint = Color(0xFF6B21A8),
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            text = h0,
                            modifier = Modifier.weight(1f)
                        )
                        VerticalBenefitDivider(height = 24.dp, color = PaymentGatewayPalette.WarmDividerLine)
                        PlanBenefitCell(
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.OfflinePin,
                                    contentDescription = null,
                                    tint = Color(0xFF7E22CE),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = h1,
                            modifier = Modifier.weight(0.95f)
                        )
                        VerticalBenefitDivider(height = 24.dp, color = PaymentGatewayPalette.WarmDividerLine)
                        PlanBenefitCell(
                            icon = {
                                GoldenCrownIcon(size = 18.dp, outlinedOnly = true)
                            },
                            text = h2,
                            modifier = Modifier.weight(0.95f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanBenefitCell(
    icon: @Composable () -> Unit,
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            fontSize = 9.5.sp,
            lineHeight = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = PaymentGatewayPalette.SlateDark,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Centered section heading with fading purple horizontal lines on both sides.
 */
@Composable
fun SelectGatewaySectionDivider(
    title: String = "Select Payment Gateway",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.5.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color(0xFF6B21A8).copy(alpha = 0.75f))
                    )
                )
        )
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = PaymentGatewayPalette.DeepPlum,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.5.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF6B21A8).copy(alpha = 0.75f), Color.Transparent)
                    )
                )
        )
    }
}

/**
 * Premium Gateway Option Card matching the reference layout for Razorpay, Cashfree, and Google Play Billing.
 */
@Composable
fun PaymentGatewayOptionCard(
    item: ResolvedGatewayItem,
    isSelected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isSelected) PaymentGatewayPalette.PurpleSelectedBorder else PaymentGatewayPalette.UnselectedBorder
    val bgBrush = if (isSelected) {
        Brush.horizontalGradient(
            colors = listOf(Color(0xFFFEFDFF), Color(0xFFF5ECFF), Color(0xFFF8F1FF))
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(Color.White.copy(alpha = 0.95f), Color(0xFFFFFCFE).copy(alpha = 0.95f))
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (isSelected) 1.75.dp else 1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isSelected) 8.dp else 3.dp,
                shape = RoundedCornerShape(18.dp),
                ambientColor = if (isSelected) Color(0x339333EA) else Color(0x181E1B4B),
                spotColor = if (isSelected) Color(0x337C3AED) else Color(0x181E1B4B)
            )
            .clip(RoundedCornerShape(18.dp))
            .semantics { selected = isSelected }
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .testTag("gateway_card_${item.gatewayId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .defaultMinSize(minHeight = 76.dp)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Custom crisp Radio indicator
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .testTag("gateway_radio_${item.gatewayId}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(20.dp)
                        .border(
                            width = 2.dp,
                            color = if (isSelected) Color(0xFF4F46E5) else Color(0xFF334155),
                            shape = CircleShape
                        )
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(Color(0xFF4F46E5), CircleShape)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))
            VerticalBenefitDivider(height = 42.dp, color = PaymentGatewayPalette.DividerLine)
            Spacer(modifier = Modifier.width(8.dp))

            // 2. Center Brand Logo + Optional Recommended Badge + Subtitle
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (item.gatewayId) {
                        "razorpay" -> RazorpayBrandMark()
                        "cashfree" -> CashfreeBrandMark()
                        "google_play" -> GooglePlayBrandMark()
                        else -> Text(
                            text = item.config.displayName,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = PaymentGatewayPalette.SlateDark
                        )
                    }

                    if (!item.badgeText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF7C3AED), Color(0xFF6D28D9))
                                    )
                                )
                                .padding(horizontal = 6.5.dp, vertical = 3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = Color(0xFFFACC15),
                                    modifier = Modifier.size(10.dp)
                                )
                                Spacer(modifier = Modifier.width(2.5.dp))
                                Text(
                                    text = item.badgeText,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.testTag("gateway_badge_${item.gatewayId}")
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = item.subtitleText,
                    fontSize = 10.sp,
                    color = Color(0xFF334155),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(6.dp))
            VerticalBenefitDivider(height = 34.dp, color = PaymentGatewayPalette.DividerLine)
            Spacer(modifier = Modifier.width(6.dp))

            // 3. Right Trust Tagline with Green Verified Shield
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.widthIn(min = 76.dp, max = 92.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.VerifiedUser,
                    contentDescription = null,
                    tint = PaymentGatewayPalette.GreenTrust,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = item.trustTagline,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PaymentGatewayPalette.SlateDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Authentic Razorpay brand mark + italicized wordmark.
 */
@Composable
private fun RazorpayBrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(width = 16.dp, height = 20.dp)) {
            val w = size.width
            val h = size.height
            // Light blue upper lightning blade
            val topBlade = Path().apply {
                moveTo(w * 0.45f, h * 0.34f)
                lineTo(w * 0.96f, h * 0.04f)
                lineTo(w * 0.60f, h * 0.96f)
                lineTo(w * 0.32f, h * 0.96f)
                close()
            }
            drawPath(topBlade, color = Color(0xFF3395FF))
            // Deep navy lower triangle
            val bottomBlade = Path().apply {
                moveTo(w * 0.14f, h * 0.56f)
                lineTo(w * 0.46f, h * 0.40f)
                lineTo(w * 0.28f, h * 0.96f)
                lineTo(w * 0.02f, h * 0.96f)
                close()
            }
            drawPath(bottomBlade, color = Color(0xFF072654))
        }
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = Color(0xFF072654),
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontStyle = FontStyle.Italic
                    )
                ) {
                    append("Razorpay")
                }
                withStyle(
                    SpanStyle(
                        color = Color(0xFF072654),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        baselineShift = BaselineShift.Superscript
                    )
                ) {
                    append("®")
                }
            },
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Authentic Cashfree Payments geometric mark + wordmark.
 */
@Composable
private fun CashfreeBrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(21.dp)) {
            val w = size.width
            val h = size.height
            // Yellow-gold left vertical accent
            drawRoundRect(
                color = Color(0xFFFACC15),
                topLeft = Offset(w * 0.06f, h * 0.24f),
                size = Size(w * 0.22f, h * 0.68f),
                cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
            )
            // Teal-emerald upper bar & stem ("F" ribbon)
            val greenPath = Path().apply {
                moveTo(w * 0.34f, h * 0.12f)
                lineTo(w * 0.94f, h * 0.12f)
                lineTo(w * 0.94f, h * 0.32f)
                lineTo(w * 0.54f, h * 0.32f)
                lineTo(w * 0.54f, h * 0.44f)
                lineTo(w * 0.80f, h * 0.44f)
                lineTo(w * 0.80f, h * 0.62f)
                lineTo(w * 0.54f, h * 0.62f)
                lineTo(w * 0.54f, h * 0.90f)
                lineTo(w * 0.34f, h * 0.90f)
                close()
            }
            drawPath(greenPath, color = Color(0xFF00B894))
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = Color(0xFF0F172A),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                ) {
                    append("Cashfree Payments")
                }
                withStyle(
                    SpanStyle(
                        color = Color(0xFF0F172A),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        baselineShift = BaselineShift.Superscript
                    )
                ) {
                    append("®")
                }
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Authentic 4-color Google Play triangle logo + wordmark.
 */
@Composable
private fun GooglePlayBrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(21.dp)) {
            val w = size.width
            val h = size.height
            val cx = w * 0.62f
            val cy = h * 0.50f
            // Blue left triangle
            val blue = Path().apply {
                moveTo(w * 0.10f, h * 0.08f)
                lineTo(cx, cy)
                lineTo(w * 0.10f, h * 0.92f)
                close()
            }
            drawPath(blue, color = Color(0xFF4285F4))
            // Green top-right section
            val green = Path().apply {
                moveTo(w * 0.10f, h * 0.08f)
                lineTo(w * 0.78f, h * 0.38f)
                lineTo(cx, cy)
                close()
            }
            drawPath(green, color = Color(0xFF34A853))
            // Red bottom-right section
            val red = Path().apply {
                moveTo(w * 0.10f, h * 0.92f)
                lineTo(cx, cy)
                lineTo(w * 0.78f, h * 0.62f)
                close()
            }
            drawPath(red, color = Color(0xFFEA4335))
            // Yellow right tip
            val yellow = Path().apply {
                moveTo(cx, cy)
                lineTo(w * 0.78f, h * 0.38f)
                lineTo(w * 0.95f, cy)
                lineTo(w * 0.78f, h * 0.62f)
                close()
            }
            drawPath(yellow, color = Color(0xFFFBBC04))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Google Play Billing",
            color = Color(0xFF0F172A),
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Pay with Confidence card with golden shield-lock and UPI / VISA / Mastercard / RuPay marks.
 */
@Composable
fun PayWithConfidenceCard(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFFFFDFB).copy(alpha = 0.94f),
        border = BorderStroke(1.dp, Color(0xFFF2E2EC)),
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("pay_with_confidence_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Golden Shield with Lock
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(34.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val path = Path().apply {
                        moveTo(w * 0.50f, h * 0.06f)
                        lineTo(w * 0.88f, h * 0.22f)
                        lineTo(w * 0.85f, h * 0.54f)
                        cubicTo(w * 0.83f, h * 0.77f, w * 0.62f, h * 0.90f, w * 0.50f, h * 0.96f)
                        cubicTo(w * 0.38f, h * 0.90f, w * 0.17f, h * 0.77f, w * 0.15f, h * 0.54f)
                        lineTo(w * 0.12f, h * 0.22f)
                        close()
                    }
                    drawPath(path, color = Color(0xFFFFFBEB))
                    drawPath(
                        path,
                        brush = Brush.verticalGradient(listOf(Color(0xFFF59E0B), Color(0xFFD97706))),
                        style = Stroke(width = w * 0.08f, join = StrokeJoin.Round)
                    )
                }
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = Color(0xFFD97706),
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1.05f)) {
                Text(
                    text = "Pay with Confidence",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = PaymentGatewayPalette.DeepPlum,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Your payment is protected with industry-standard encryption (SSL).",
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    color = Color(0xFF475569),
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))
            VerticalBenefitDivider(height = 34.dp, color = Color(0xFFEBDCE6))
            Spacer(modifier = Modifier.width(8.dp))

            // Right Partner Logos: UPI, VISA, Mastercard, RuPay
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UpiLogoBadge()
                VisaLogoBadge()
                MastercardLogoBadge()
                RuPayLogoBadge()
            }
        }
    }
}

@Composable
private fun UpiLogoBadge() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "UPI",
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            color = Color(0xFF475569),
            letterSpacing = (-0.4).sp
        )
        Canvas(modifier = Modifier.size(width = 8.dp, height = 10.dp)) {
            val saffron = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width * 0.65f, size.height * 0.5f)
                lineTo(0f, size.height)
                close()
            }
            val green = Path().apply {
                moveTo(size.width * 0.35f, 0f)
                lineTo(size.width, size.height * 0.5f)
                lineTo(size.width * 0.35f, size.height)
                close()
            }
            drawPath(saffron, color = Color(0xFFF97316))
            drawPath(green, color = Color(0xFF16A34A))
        }
    }
}

@Composable
private fun VisaLogoBadge() {
    Text(
        text = "VISA",
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Black,
        fontStyle = FontStyle.Italic,
        color = Color(0xFF1A1F71),
        letterSpacing = (-0.3).sp
    )
}

@Composable
private fun MastercardLogoBadge() {
    Canvas(modifier = Modifier.size(width = 22.dp, height = 14.dp)) {
        val r = size.height / 2f
        drawCircle(color = Color(0xFFEB001B), radius = r, center = Offset(r, r))
        drawCircle(color = Color(0xFFF79E1B).copy(alpha = 0.88f), radius = r, center = Offset(size.width - r, r))
    }
}

@Composable
private fun RuPayLogoBadge() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "RuPay",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            color = Color(0xFF091E5A),
            letterSpacing = (-0.4).sp
        )
        Canvas(modifier = Modifier.size(width = 6.dp, height = 9.dp)) {
            val saffron = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width * 0.6f, size.height * 0.5f)
                lineTo(0f, size.height)
                close()
            }
            val green = Path().apply {
                moveTo(size.width * 0.4f, 0f)
                lineTo(size.width, size.height * 0.5f)
                lineTo(size.width * 0.4f, size.height)
                close()
            }
            drawPath(saffron, color = Color(0xFFF97316))
            drawPath(green, color = Color(0xFF16A34A))
        }
    }
}

/**
 * Feedback banner for Pending, Failed, Cancelled, Verifying, or Duplicate payment transactions.
 */
@Composable
fun PaymentStatusFeedbackCard(
    status: PaymentCheckoutStatus,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (bgColor, borderColor, textColor, title, message) = when (status) {
        is PaymentCheckoutStatus.Pending -> QuinaryStyle(
            Color(0xFFFFFBEB), Color(0xFFF59E0B), Color(0xFF92400E),
            "Payment Pending Confirmation", status.message
        )
        is PaymentCheckoutStatus.Verifying -> QuinaryStyle(
            Color(0xFFF5F3FF), Color(0xFF8B5CF6), Color(0xFF4C1D95),
            "Verifying Payment Securely", "Please wait while we confirm your transaction on the server."
        )
        is PaymentCheckoutStatus.Cancelled -> QuinaryStyle(
            Color(0xFFFDF2F8), Color(0xFFDB2777), Color(0xFF831843),
            "Payment Cancelled", status.message
        )
        is PaymentCheckoutStatus.Failed -> QuinaryStyle(
            Color(0xFFFEF2F2), Color(0xFFEF4444), Color(0xFF991B1B),
            "Payment Could Not Be Completed", status.message
        )
        is PaymentCheckoutStatus.Duplicate -> QuinaryStyle(
            Color(0xFFECFDF5), Color(0xFF10B981), Color(0xFF065F46),
            "Transaction Already Recorded", status.message
        )
        is PaymentCheckoutStatus.Success -> QuinaryStyle(
            Color(0xFFECFDF5), Color(0xFF10B981), Color(0xFF065F46),
            "Subscription Activated", status.message
        )
        else -> return
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("payment_status_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (status is PaymentCheckoutStatus.Success || status is PaymentCheckoutStatus.Duplicate) {
                    Icons.Default.CheckCircle
                } else {
                    Icons.Default.VerifiedUser
                },
                contentDescription = null,
                tint = borderColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
                Text(
                    text = message,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = textColor.copy(alpha = 0.9f)
                )
            }
            if (status !is PaymentCheckoutStatus.Verifying) {
                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Dismiss", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = textColor)
                }
            }
        }
    }
}

private data class QuinaryStyle(
    val bg: Color,
    val border: Color,
    val text: Color,
    val title: String,
    val message: String
)

/**
 * Large glossy magenta-purple gradient Proceed to Pay button docked cleanly at the bottom.
 */
@Composable
fun ProceedToPayBottomBar(
    payableAmount: Int,
    isEnabled: Boolean,
    isProcessing: Boolean,
    processingLabel: String,
    onProceedClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFFDF0F8).copy(alpha = 0.92f),
                        Color(0xFFFCE4F2)
                    )
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val buttonGradient = if (isEnabled) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFD946EF),
                    Color(0xFFA21CAF),
                    Color(0xFF7E22CE)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(Color(0xFFC4B5D4), Color(0xFFA794BC))
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .height(58.dp)
                .shadow(
                    elevation = if (isEnabled) 12.dp else 2.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = Color(0x669333EA),
                    spotColor = Color(0x667E22CE)
                )
                .clip(RoundedCornerShape(20.dp))
                .background(buttonGradient)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
                .clickable(enabled = isEnabled && !isProcessing, role = Role.Button, onClick = onProceedClick)
                .testTag("proceed_to_pay_button"),
            contentAlignment = Alignment.Center
        ) {
            if (isProcessing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = processingLabel,
                        tint = Color.White,
                        modifier = Modifier
                            .size(22.dp)
                            .testTag("payment_processing_loading_spinner")
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = processingLabel,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                ) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (payableAmount > 0) "Proceed to Pay ₹ $payableAmount" else "Select a Valid Plan",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("proceed_to_pay_amount_text")
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(24.dp)
                    )
                }
            }
        }
    }
}
