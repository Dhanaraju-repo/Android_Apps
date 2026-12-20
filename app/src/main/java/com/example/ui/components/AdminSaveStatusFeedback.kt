package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed class AdminSaveState {
    object Idle : AdminSaveState()
    data class Processing(val message: String = "Saving & Processing...") : AdminSaveState()
    data class Success(val message: String = "Successfully Saved & Applied!") : AdminSaveState()
    data class Error(val message: String = "Update Failed. Network error occurred.", val canRetry: Boolean = true) : AdminSaveState()
    data class ValidationError(val message: String = "Validation Error: Please review required inputs.") : AdminSaveState()
}

@Composable
fun AdminSaveStatusBanner(
    state: AdminSaveState,
    onDismiss: () -> Unit = {},
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = state !is AdminSaveState.Idle,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val (bgColor, borderColor, iconColor, title, subtitle, icon) = when (state) {
            is AdminSaveState.Processing -> StateDisplayInfo(
                bgColor = Color(0xFFFEF3C7),
                borderColor = Color(0xFFF59E0B),
                iconColor = Color(0xFFD97706),
                title = "Processing Request",
                subtitle = state.message,
                icon = Icons.Default.Sync
            )
            is AdminSaveState.Success -> StateDisplayInfo(
                bgColor = Color(0xFFDCFCE7),
                borderColor = Color(0xFF22C55E),
                iconColor = Color(0xFF16A34A),
                title = "Changes Applied",
                subtitle = state.message,
                icon = Icons.Default.CheckCircle
            )
            is AdminSaveState.Error -> StateDisplayInfo(
                bgColor = Color(0xFFFEE2E2),
                borderColor = Color(0xFFEF4444),
                iconColor = Color(0xFFDC2626),
                title = "Update Failed",
                subtitle = state.message,
                icon = Icons.Default.ErrorOutline
            )
            is AdminSaveState.ValidationError -> StateDisplayInfo(
                bgColor = Color(0xFFFFEDD5),
                borderColor = Color(0xFFF97316),
                iconColor = Color(0xFFEA580C),
                title = "Validation Error",
                subtitle = state.message,
                icon = Icons.Default.Warning
            )
            is AdminSaveState.Idle -> StateDisplayInfo(
                bgColor = Color.Transparent,
                borderColor = Color.Transparent,
                iconColor = Color.Transparent,
                title = "",
                subtitle = "",
                icon = Icons.Default.Info
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state is AdminSaveState.Processing) {
                    PremiumRainbowLoader(
                        size = RainbowLoaderSize.SMALL,
                        customDiameter = 24.dp,
                        showHaloBackdrop = false,
                        contentDesc = "Saving"
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = iconColor.copy(alpha = 0.15f),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = iconColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF1E293B)
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.5.sp,
                        color = Color(0xFF475569)
                    )
                }

                if (state is AdminSaveState.Error && state.canRetry && onRetry != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        border = BorderStroke(1.dp, iconColor),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = iconColor),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Retry", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (state !is AdminSaveState.Processing) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class StateDisplayInfo(
    val bgColor: Color,
    val borderColor: Color,
    val iconColor: Color,
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)
