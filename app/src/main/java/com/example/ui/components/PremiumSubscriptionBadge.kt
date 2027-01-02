package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Formats remaining subscription validity concisely (e.g., "29 days left", "6 hrs left", "Expired").
 */
fun formatRemainingValidity(expiryTimestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (expiryTimestampMs <= 0L) return "—"
    val remainingMs = expiryTimestampMs - nowMs
    if (remainingMs <= 0L) return "Expired"
    val totalMinutes = remainingMs / 60_000L
    val totalHours = totalMinutes / 60L
    val totalDays = totalHours / 24L
    return when {
        totalDays >= 2L -> "$totalDays days left"
        totalDays == 1L -> "1 day left"
        totalHours >= 2L -> "$totalHours hrs left"
        totalHours == 1L -> "1 hr left"
        else -> "Expiring soon"
    }
}

/**
 * A highly polished, responsive "PREMIUM" subscription badge designed for headers or cards.
 * Supports both "Premium Active" and "Premium Locked/Upgrade" states.
 * Tapping this badge opens the Subscription / Upgrade screen.
 */
@Composable
fun PremiumSubscriptionBadge(
    onNavigateToSubscription: () -> Unit,
    modifier: Modifier = Modifier,
    isPremium: Boolean = SampleData.isUserPremium()
) {
    // 1. Color System
    val goldStart = Color(0xFFFBE48A)
    val goldPrimary = Color(0xFFE5B73E)
    val goldDark = Color(0xFFC59124)

    val activeBackgroundGradient = Brush.horizontalGradient(
        colors = listOf(Color(0xFF0D5C46), Color(0xFF043825))
    )
    val activeBorderGradient = Brush.verticalGradient(
        colors = listOf(goldStart, goldPrimary, goldDark)
    )

    val lockedBackgroundGradient = Brush.horizontalGradient(
        colors = listOf(Color(0xFF7F1D1D), Color(0xFF991B1B))
    )
    val lockedBorderGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFFFCA5A5), Color(0xFFEF4444), Color(0xFF991B1B))
    )

    val resolvedBackground = if (isPremium) activeBackgroundGradient else lockedBackgroundGradient
    val resolvedBorder = if (isPremium) activeBorderGradient else lockedBorderGradient
    val labelText = if (isPremium) "PREMIUM ACTIVE" else "UPGRADE NOW"
    val badgeTestTag = if (isPremium) "premium_badge_active" else "premium_badge_locked"

    Box(
        modifier = modifier
            .shadow(
                elevation = 4.dp,
                shape = RoundedCornerShape(12.dp),
                clip = false
            )
            .clip(RoundedCornerShape(12.dp))
            .background(resolvedBackground)
            .border(
                border = BorderStroke(1.dp, resolvedBorder),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onNavigateToSubscription() }
            .testTag(badgeTestTag)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WorkspacePremium,
                contentDescription = "Subscription Badge Icon",
                tint = if (isPremium) goldStart else Color(0xFFFFF1BD),
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = labelText,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 9.sp,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Distinctive, responsive Membership Card for User Profile.
 * - Premium state: Rich royal sapphire/indigo/plum gradient with metallic gold border,
 *   Gold VIP badge, emerald active indicator dot, activation/expiry/remaining validity dates.
 * - Free state: Clean teal/slate Free Pass card prompting upgrade.
 */
@Composable
fun PremiumMembershipCard(
    isPremium: Boolean,
    planName: String,
    activatedAtMs: Long,
    expiresAtMs: Long,
    sourceLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nowMs = System.currentTimeMillis()
    val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    if (isPremium) {
        val goldGradient = Brush.linearGradient(
            colors = listOf(Color(0xFFFEF08A), Color(0xFFF59E0B), Color(0xFFD4AF37))
        )
        val goldBorderBrush = Brush.linearGradient(
            colors = listOf(Color(0xFFFDE68A), Color(0xFFD4AF37), Color(0xFFB45309), Color(0xFFFEF08A))
        )
        val cardGradient = Brush.linearGradient(
            colors = listOf(
                Color(0xFF0A1D4D), // Royal Sapphire
                Color(0xFF281A63), // Deep Indigo
                Color(0xFF581C6E)  // Velvet Purple
            )
        )
        val activatedText = if (activatedAtMs > 0L) dateFormat.format(Date(activatedAtMs)) else "Active"
        val expiryText = if (expiresAtMs > 0L) dateFormat.format(Date(expiresAtMs)) else "—"
        val remainingText = formatRemainingValidity(expiresAtMs, nowMs)

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0A1D4D),
            shadowElevation = 8.dp,
            border = BorderStroke(1.8.dp, goldBorderBrush),
            modifier = modifier
                .fillMaxWidth()
                .testTag("profile_premium_membership_card")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardGradient)
            ) {
                // Subtle decorative gold glow accent in top-right corner
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 28.dp, y = (-28).dp)
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFDE68A).copy(alpha = 0.24f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header row: Gold VIP badge + Active indicator pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(goldGradient)
                                .border(0.6.dp, Color(0xFFFFFBEB), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = null,
                                    tint = Color(0xFF3B0764),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "GOLD VIP • PREMIUM",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.8.sp,
                                    color = Color(0xFF1E1B4B),
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF065F46).copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, Color(0xFF34D399))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF34D399))
                                )
                                Text(
                                    text = "ACTIVE",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Plan name + verification subtitle
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = planName.ifBlank { "Premium Membership" },
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = Color(0xFFFDE68A),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = buildString {
                                    append("Premium Member")
                                    if (sourceLabel.isNotBlank()) {
                                        append(" • ")
                                        append(sourceLabel)
                                    }
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFE0E7FF),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Validity metrics strip (Activated | Valid Until | Remaining)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(0.8.dp, Color(0xFFFDE68A).copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVATED",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = activatedText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(Color(0xFFFDE68A).copy(alpha = 0.25f))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "EXPIRES ON",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = expiryText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(Color(0xFFFDE68A).copy(alpha = 0.25f))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "REMAINING",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp,
                                color = Color(0xFFFDE68A),
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = remainingText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFDE68A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFFFDE68A).copy(alpha = 0.2f))

                    // Bottom bar: Ad-free status + Gold Manage button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "100% Ad-Free • All VIP Content Unlocked",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFA7F3D0),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onActionClick,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFDE68A),
                                contentColor = Color(0xFF1E1B4B)
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("manage_subscription_button")
                        ) {
                            Text(
                                text = "Manage Plan",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFF0FDFA),
            shadowElevation = 2.dp,
            border = BorderStroke(1.2.dp, Color(0xFF99F6E4)),
            modifier = modifier
                .fillMaxWidth()
                .testTag("profile_free_membership_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFFF0FDFA), Color(0xFFECFEFF), Color(0xFFF8FAFC))
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFCCFBF1))
                            .border(1.dp, Color(0xFF5EEAD4), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color(0xFF0F766E),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF0D9488)
                        ) {
                            Text(
                                text = "FREE PASS",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.7.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = planName.ifBlank { "Standard Free Account" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF134E4A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Upgrade to unlock all subjects & ad-free learning",
                            fontSize = 10.5.sp,
                            color = Color(0xFF0F766E),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF581825),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("manage_subscription_button")
                ) {
                    Text(
                        text = "Upgrade",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
