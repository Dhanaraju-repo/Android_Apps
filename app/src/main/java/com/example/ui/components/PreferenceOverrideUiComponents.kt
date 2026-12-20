package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.PreferenceOverrideState

/**
 * Compact horizontal badge clearly showing whether a category currently uses
 * Admin Default (auto-synced with Admin updates) or My Custom Settings (protected user override).
 */
@Composable
fun PreferenceSourceBadge(
    state: PreferenceOverrideState,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val isCustom = state.isUserCustom
    val bgColor = if (isCustom) Color(0xFFFCE4CC) else Color(0xFFD9F0EC)
    val borderColor = if (isCustom) Color(0xFFDA9B63) else Color(0xFF7CC4B8)
    val fgColor = if (isCustom) Color(0xFF7C380F) else Color(0xFF0F514C)

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 3.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isCustom) Icons.Default.Tune else Icons.Default.VerifiedUser,
                contentDescription = state.badgeLabel,
                tint = fgColor,
                modifier = Modifier.size(if (compact) 11.dp else 12.dp)
            )
            Text(
                text = if (compact) {
                    if (isCustom) "My Custom" else "Admin Default"
                } else {
                    state.badgeLabel
                },
                fontSize = if (compact) 9.5.sp else 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = fgColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact horizontal preference status strip showing:
 * - Category title + live Admin Default / My Custom Settings badge
 * - One-line sync guarantee helper
 * - Direct "Reset to Admin Default" button when customized
 */
@Composable
fun PreferenceOverrideStatusBar(
    categoryLabel: String,
    state: PreferenceOverrideState,
    onResetToAdminDefault: () -> Unit,
    modifier: Modifier = Modifier,
    resetTestTag: String = "reset_to_admin_default_btn"
) {
    val isCustom = state.isUserCustom
    val containerColor = if (isCustom) Color(0xFFFAF0E4) else Color(0xFFE7F4F1)
    val borderColor = if (isCustom) Color(0xFFE2BE96) else Color(0xFFA7D7CE)
    val inkPrimary = Color(0xFF211C26)
    val inkSecondary = if (isCustom) Color(0xFF6B3E1C) else Color(0xFF1D5B54)

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = categoryLabel,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    PreferenceSourceBadge(state = state, compact = true)
                }
                Text(
                    text = if (isCustom) {
                        "Your override is active & protected from Admin updates"
                    } else {
                        "Following live Admin defaults automatically"
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isCustom) {
                Surface(
                    onClick = onResetToAdminDefault,
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFFF6D9E0),
                    border = BorderStroke(1.dp, Color(0xFFD68FA3)),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag(resetTestTag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Reset $categoryLabel to Admin Default",
                            tint = Color(0xFF7D2240),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Admin Default",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF7D2240),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
