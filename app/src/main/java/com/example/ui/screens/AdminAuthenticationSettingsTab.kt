package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.GoogleOneTapConfig
import com.example.ui.components.AdminLightTheme
import com.example.util.AdminSessionManager
import com.example.util.GoogleOneTapAuthManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Admin Panel → Authentication Settings → Google One Tap
 * Centralized feature switch for Google One Tap across all configured apps.
 */
@Composable
fun AdminAuthenticationSettingsTab(
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    AdminLightTheme {
        val context = LocalContext.current
        val config by GoogleOneTapAuthManager.configFlow.collectAsStateWithLifecycle()

        // Local edit states
        var isGloballyEnabled by remember(config) { mutableStateOf(config.isGloballyEnabled) }
        var isSaving by remember { mutableStateOf(false) }
        var isRefreshing by remember { mutableStateOf(false) }
        var isRemoteSyncPending by remember { mutableStateOf(false) }
        var isRemoteSyncFailed by remember { mutableStateOf(false) }

        val hasUnsavedChanges = remember(
            isGloballyEnabled,
            config.isGloballyEnabled,
        ) {
            isGloballyEnabled != config.isGloballyEnabled
        }
        androidx.compose.runtime.LaunchedEffect(
            hasUnsavedChanges,
            isRemoteSyncPending,
            isRemoteSyncFailed
        ) {
            com.example.util.AdminUnsavedChangesRegistry.setDirty(
                17,
                hasUnsavedChanges || isRemoteSyncPending || isRemoteSyncFailed
            )
        }
        androidx.compose.runtime.DisposableEffect(Unit) {
            onDispose {
                com.example.util.AdminUnsavedChangesRegistry.clearDirty(17)
            }
        }

        val isSingleAdmin = remember(context) {
            GoogleOneTapAuthManager.isAuthorizedAdmin(context)
        }

        val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
        val formattedLastUpdated = remember(config.lastUpdatedTimestamp) {
            try {
                dateFormat.format(Date(config.lastUpdatedTimestamp))
            } catch (_: Exception) {
                "Recent"
            }
        }

        LazyColumn(
            state = listState,
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFFF7F4FB))
                .testTag("auth_settings_lazy_column"),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Breadcrumb & Title Section
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F9F1)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFA7E3CA))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        LazyRow(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Security,
                                        contentDescription = null,
                                        tint = Color(0xFF047857),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Admin",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF6B7280),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = Color(0xFF9CA3AF),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Auth Settings",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF6B7280),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = Color(0xFF9CA3AF),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Surface(
                                        color = Color(0xFFE8F3EE),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, Color(0xFF059669))
                                    ) {
                                        Text(
                                            text = "Google One Tap",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF047857),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFE8F3EE),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = null,
                                        tint = Color(0xFF047857),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Google One Tap Authentication Control",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    fontFamily = FontFamily.Serif
                                )
                                Text(
                                    text = "Centralized master switch for automatic Google credential selection prompts",
                                    fontSize = 12.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Current Status & Parameter Metadata Hero Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE9FE)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFC4B5FD))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Configuration Status",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )

                            // Status Pill
                            val isCurrentlyEnabled = config.isGloballyEnabled
                            Surface(
                                color = if (isCurrentlyEnabled) Color(0xFFD1FAE5) else Color(0xFFFEE2E2),
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrentlyEnabled) Color(0xFF059669) else Color(0xFFDC2626)
                                ),
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(
                                                if (isCurrentlyEnabled) Color(0xFF059669) else Color(0xFFDC2626),
                                                CircleShape
                                            )
                                    )
                                    Text(
                                        text = if (isCurrentlyEnabled) "GLOBALLY ENABLED" else "GLOBALLY DISABLED",
                                        color = if (isCurrentlyEnabled) Color(0xFF065F46) else Color(0xFF991B1B),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Parameter Metadata Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF8FAFC), RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Remote Config Parameter",
                                    fontSize = 10.sp,
                                    color = Color(0xFF64748B),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = config.parameterName,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Active Scope",
                                    fontSize = 10.sp,
                                    color = Color(0xFF64748B),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "All Apps",
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Last updated info
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Updated: $formattedLastUpdated",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            Text(
                                text = "By: ${config.lastUpdatedByEmail}",
                                fontSize = 11.sp,
                                color = Color(0xFF475569),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
            }

            // 3. Security Warning / Guard
            item {
                if (!isSingleAdmin) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = "Read-Only Reviewer Session",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF92400E)
                                )
                                Text(
                                    text = "Only the authorized Administrator can modify global authentication settings.",
                                    fontSize = 11.sp,
                                    color = Color(0xFFB45309)
                                )
                            }
                        }
                    }
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                        border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Administrator Authorized (${AdminSessionManager.getAdminEmail(context).ifBlank { "Authorized UID" }})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E40AF)
                            )
                        }
                    }
                }
            }

            // 4. Central Toggle Controls
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0E5)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2D8C3))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Show Google One Tap Login",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Controls One Tap visibility globally across supported apps and tenants. When OFF, the One Tap option is hidden and standard Google Sign-In remains available.",
                            fontSize = 12.sp,
                            color = Color(0xFF475569),
                            modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
                        )

                        // Main Switch Row
                        Surface(
                            color = if (isGloballyEnabled) Color(0xFFF0FDF4) else Color(0xFFFEF2F2),
                            border = BorderStroke(
                                1.5.dp,
                                if (isGloballyEnabled) Color(0xFF10B981) else Color(0xFFEF4444)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Show Google One Tap login option",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isGloballyEnabled) Color(0xFF065F46) else Color(0xFF991B1B)
                                    )
                                    Text(
                                        text = if (isGloballyEnabled) {
                                            "Visible on login screens. Turn off to hide One Tap; standard Google sign-in remains available."
                                        } else {
                                            "Hidden on login screens. Standard Google sign-in remains available."
                                        },
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF4B5563)
                                    )
                                }

                                Switch(
                                    checked = isGloballyEnabled,
                                    onCheckedChange = { enabled ->
                                        isGloballyEnabled = enabled
                                        isRemoteSyncPending = true
                                        isRemoteSyncFailed = false
                                        val updatedConfig = config.copy(isGloballyEnabled = enabled)
                                        val result = GoogleOneTapAuthManager.updateConfig(context, updatedConfig) { syncResult ->
                                            isRemoteSyncPending = false
                                            if (syncResult.isSuccess) {
                                                isRemoteSyncFailed = false
                                                com.example.util.AdminUnsavedChangesRegistry.clearDirty(17)
                                                Toast.makeText(
                                                    context,
                                                    if (enabled) {
                                                        "Google One Tap login is visible."
                                                    } else {
                                                        "Google One Tap login is hidden."
                                                    },
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                isRemoteSyncFailed = true
                                                Toast.makeText(
                                                    context,
                                                    "Setting saved locally, but Firebase sync failed: ${syncResult.exceptionOrNull()?.message}",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                        result.onFailure { error ->
                                            isRemoteSyncPending = false
                                            isRemoteSyncFailed = false
                                            Toast.makeText(
                                                context,
                                                "Could not update Google One Tap setting: ${error.message}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    },
                                    enabled = isSingleAdmin,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF059669),
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = Color(0xFF9CA3AF)
                                    ),
                                    modifier = Modifier.testTag("google_one_tap_switch")
                                )
                            }
                        }

                    }
                }
            }

            // 5. Global Scope
            item {
                Card(
                    modifier = Modifier.testTag("scope_all_apps"),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2D8C3))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Global Application Scope",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "The ON/OFF setting applies uniformly to every supported app and tenant. Individual apps cannot override this control.",
                            fontSize = 12.sp,
                            color = Color(0xFF475569),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            // 6. Publishing & Refresh Action Buttons
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2D8C3))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Apply & Publish Button
                        Button(
                            onClick = {
                                if (!isSingleAdmin) {
                                    Toast.makeText(
                                        context,
                                        "Unauthorized: Only the authorized Administrator can publish settings.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@Button
                                }
                                isSaving = true
                                val newConfig = GoogleOneTapConfig(
                                    isGloballyEnabled = isGloballyEnabled,
                                    targetScope = GoogleOneTapConfig.SCOPE_ALL,
                                    appOverrides = emptyMap(),
                                    lastUpdatedTimestamp = System.currentTimeMillis(),
                                    lastUpdatedByEmail = AdminSessionManager.getAdminEmail(context),
                                    lastUpdatedRole = GoogleOneTapConfig.ROLE_ADMIN
                                )
                                isRemoteSyncPending = true
                                isRemoteSyncFailed = false
                                val result = GoogleOneTapAuthManager.updateConfig(context, newConfig) { syncResult ->
                                    isRemoteSyncPending = false
                                    if (syncResult.isSuccess) {
                                        isRemoteSyncFailed = false
                                        com.example.util.AdminUnsavedChangesRegistry.clearDirty(17)
                                        Toast.makeText(
                                            context,
                                            "Google One Tap settings published to Firebase.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        isRemoteSyncFailed = true
                                        Toast.makeText(
                                            context,
                                            "Saved locally, but Firebase sync failed: ${syncResult.exceptionOrNull()?.message}",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                                isSaving = false
                                if (result.isSuccess) {
                                    com.example.util.AdminUnsavedChangesRegistry.clearDirty(17)
                                    Toast.makeText(
                                        context,
                                        "Saved locally. Syncing settings with Firebase…",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    isRemoteSyncPending = false
                                    isRemoteSyncFailed = false
                                    Toast.makeText(
                                        context,
                                        "Error: ${result.exceptionOrNull()?.message}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            enabled = isSingleAdmin && !isSaving,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF059669),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("apply_auth_settings_button")
                        ) {
                            if (isSaving) {
                                com.example.ui.components.PremiumRainbowLoader(
                                    size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                    customDiameter = 20.dp,
                                    showHaloBackdrop = false,
                                    contentDesc = "Publishing auth settings"
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Publishing...",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Done,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Apply & Publish Auth Settings",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontFamily = FontFamily.Serif
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Refresh Remote Config Button
                            OutlinedButton(
                                onClick = {
                                    isRefreshing = true
                                    GoogleOneTapAuthManager.fetchRemoteConfig(context) { result ->
                                        isRefreshing = false
                                        result.onSuccess { fetched ->
                                            isRemoteSyncFailed = false
                                            isGloballyEnabled = fetched.isGloballyEnabled
                                            Toast.makeText(context, "Remote configuration refreshed.", Toast.LENGTH_SHORT).show()
                                        }.onFailure { error ->
                                            Toast.makeText(
                                                context,
                                                "Could not refresh Firebase configuration: ${error.message}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF059669)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("refresh_auth_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = Color(0xFF047857),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isRefreshing) "Refreshing..." else "Refresh Remote",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF047857)
                                )
                            }

                        }
                    }
                }
            }
        }
    }
}
