package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CdnStorageConfig
import com.example.model.CdnUrlValidationResult
import com.example.ui.components.AdminLightTheme
import com.example.util.AdminAuthorizationManager
import com.example.util.AdminSessionManager
import com.example.util.AdminUnsavedChangesRegistry
import com.example.util.CdnConfigManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated Admin Panel tab: Admin Panel → System & Support → CDN Configuration.
 * Manages Firestore `global_config/storage` for real-time CDN Base URL updates across all apps.
 */
@Composable
fun AdminCdnSettingsTab(
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    AdminLightTheme {
        LazyColumn(
            state = listState,
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFFF7F4FB))
                .testTag("admin_cdn_settings_lazy_column"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE7F9F1)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFA7E3CA))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudQueue,
                                contentDescription = null,
                                tint = Color(0xFF047857),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Admin Panel",
                                fontSize = 12.sp,
                                color = Color(0xFF6B7280),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = Color(0xFF9CA3AF),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Settings",
                                fontSize = 12.sp,
                                color = Color(0xFF6B7280),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = Color(0xFF9CA3AF),
                                modifier = Modifier.size(14.dp)
                            )
                            Surface(
                                color = Color(0xFFE8F3EE),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, Color(0xFF059669))
                            ) {
                                Text(
                                    text = "CDN Configuration",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF047857),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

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
                                        imageVector = Icons.Default.Language,
                                        contentDescription = null,
                                        tint = Color(0xFF047857),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "CDN Configuration",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    fontFamily = FontFamily.Serif
                                )
                                Text(
                                    text = "Central Cloudflare R2 Public Assets CDN URL synchronized in real time across all Android apps",
                                    fontSize = 12.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }
                }
            }

            item {
                AdminCdnConfigurationSection(trackDirtyTabIndex = 21)
            }
        }
    }
}

/**
 * Reusable **CDN Configuration** section for Admin Panel Settings screens.
 * Handles URL editing, HTTPS validation, trailing-slash trimming, enable/disable toggle,
 * atomic Firestore versioned updates, and clear inline status feedback.
 */
@Composable
fun AdminCdnConfigurationSection(
    modifier: Modifier = Modifier,
    trackDirtyTabIndex: Int? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val config by CdnConfigManager.configFlow.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        CdnConfigManager.initialize(context)
    }

    var urlInput by remember(config.cdnBaseUrl, config.configVersion) {
        mutableStateOf(config.cdnBaseUrl)
    }
    var enabledInput by remember(config.enabled, config.configVersion) {
        mutableStateOf(config.enabled)
    }
    var isSaving by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val isAuthorizedAdmin = remember(context) {
        AdminAuthorizationManager.isAuthorizedAdminSession(context)
    }

    val validationResult = remember(urlInput) {
        CdnConfigManager.validateAndNormalizeCdnBaseUrl(urlInput)
    }

    val normalizedDraftUrl = (validationResult as? CdnUrlValidationResult.Valid)?.normalizedUrl
    val hasUnsavedChanges = remember(urlInput, enabledInput, config.cdnBaseUrl, config.enabled, normalizedDraftUrl) {
        val urlChanged = (normalizedDraftUrl ?: urlInput.trim()) != config.cdnBaseUrl
        urlChanged || enabledInput != config.enabled
    }

    if (trackDirtyTabIndex != null) {
        LaunchedEffect(hasUnsavedChanges) {
            AdminUnsavedChangesRegistry.setDirty(trackDirtyTabIndex, hasUnsavedChanges)
        }
        DisposableEffect(trackDirtyTabIndex) {
            onDispose { AdminUnsavedChangesRegistry.clearDirty(trackDirtyTabIndex) }
        }
    }

    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
    val formattedUpdatedAt = remember(config.updatedAtMs) {
        if (config.updatedAtMs > 0L) {
            try {
                dateFormat.format(Date(config.updatedAtMs))
            } catch (_: Exception) {
                "Just now"
            }
        } else {
            "Not yet published (using default fallback)"
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cdn_configuration_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Active Status & Metadata Card
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE9FE)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFC4B5FD))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = Color(0xFF047857),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "CDN Configuration",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val remoteActive = config.enabled && config.isFromRemote
                    Surface(
                        color = if (remoteActive) Color(0xFFD1FAE5) else Color(0xFFFEF3C7),
                        border = BorderStroke(
                            1.dp,
                            if (remoteActive) Color(0xFF059669) else Color(0xFFD97706)
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            text = when {
                                !config.enabled -> "FALLBACK MODE"
                                config.isFromRemote -> "LIVE REMOTE"
                                else -> "DEFAULT R2"
                            },
                            color = if (remoteActive) Color(0xFF065F46) else Color(0xFF92400E),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Current Active CDN URL Display Box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC), RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Current Active CDN URL",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF64748B)
                    )
                    Text(
                        text = config.effectiveBaseUrl,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF0F172A),
                        modifier = Modifier.testTag("cdn_active_url_text")
                    )
                    if (!config.enabled) {
                        Text(
                            text = "Remote override disabled — serving safely from fallback R2 URL.",
                            fontSize = 11.sp,
                            color = Color(0xFFB45309),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Metadata Row: Firestore Document, Version & Last Updated
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = Color(0xFFF5F3FF),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = "Config Version",
                                fontSize = 10.sp,
                                color = Color(0xFF6D28D9),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "v${config.configVersion}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF4C1D95),
                                modifier = Modifier.testTag("cdn_config_version_text")
                            )
                        }
                    }

                    Surface(
                        color = Color(0xFFF0FDF4),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                        modifier = Modifier.weight(1.7f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = "Firestore Path",
                                fontSize = 10.sp,
                                color = Color(0xFF047857),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "global_config/storage",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFF065F46),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Last Updated: $formattedUpdatedAt",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.weight(1f)
                    )
                    if (config.updatedBy.isNotBlank()) {
                        Text(
                            text = config.updatedBy,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF475569),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. Editable CDN Base URL & Controls Card
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFE0F2FE)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFF93C5FD))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isAuthorizedAdmin) {
                    Surface(
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Read-only session. Only the authorized Administrator can update CDN Base URL.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF92400E),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    Surface(
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Changes apply in real time to all connected Android apps without releasing a new APK or moving R2 files.",
                                fontSize = 11.sp,
                                color = Color(0xFF1E40AF),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Editable CDN Base URL Field
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        successMessage = null
                        errorMessage = null
                    },
                    enabled = isAuthorizedAdmin && !isSaving,
                    label = { Text("CDN Base URL (HTTPS only)") },
                    placeholder = { Text(CdnStorageConfig.DEFAULT_CDN_BASE_URL) },
                    singleLine = true,
                    isError = urlInput.isNotBlank() && validationResult is CdnUrlValidationResult.Invalid,
                    supportingText = {
                        when (val check = validationResult) {
                            is CdnUrlValidationResult.Valid -> {
                                val trailingNote = if (urlInput.trim().endsWith("/")) {
                                    "Trailing slash will be trimmed automatically → ${check.normalizedUrl}"
                                } else {
                                    "Valid HTTPS CDN URL. Existing R2 object paths will be preserved."
                                }
                                Text(
                                    text = trailingNote,
                                    color = Color(0xFF047857),
                                    fontSize = 11.sp
                                )
                            }
                            is CdnUrlValidationResult.Invalid -> {
                                Text(
                                    text = check.errorMessage,
                                    color = Color(0xFFDC2626),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF059669),
                        unfocusedBorderColor = Color(0xFFCBD5E1),
                        focusedLabelColor = Color(0xFF047857),
                        focusedTextColor = Color(0xFF0F172A),
                        unfocusedTextColor = Color(0xFF0F172A),
                        focusedContainerColor = Color(0xFFFFFDF9),
                        unfocusedContainerColor = Color(0xFFFFFDF9)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cdn_base_url_input")
                )

                // Enable / Disable Toggle
                Surface(
                    color = if (enabledInput) Color(0xFFF0FDF4) else Color(0xFFFFFBEB),
                    border = BorderStroke(
                        1.dp,
                        if (enabledInput) Color(0xFF86EFAC) else Color(0xFFFCD34D)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Enable Remote CDN URL",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = if (enabledInput) {
                                    "All apps use the configured CDN Base URL above."
                                } else {
                                    "Disabled: apps safely use the built-in default R2 fallback URL."
                                },
                                fontSize = 11.sp,
                                color = Color(0xFF475569)
                            )
                        }
                        Switch(
                            checked = enabledInput,
                            onCheckedChange = {
                                enabledInput = it
                                successMessage = null
                                errorMessage = null
                            },
                            enabled = isAuthorizedAdmin && !isSaving,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF059669),
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFF94A3B8)
                            ),
                            modifier = Modifier.testTag("cdn_enabled_switch")
                        )
                    }
                }

                // Inline Success Banner
                if (successMessage != null) {
                    Surface(
                        color = Color(0xFFECFDF5),
                        border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cdn_save_success_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Saved successfully",
                                tint = Color(0xFF059669),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = successMessage!!,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF065F46)
                            )
                        }
                    }
                }

                // Inline Error Banner
                if (errorMessage != null) {
                    Surface(
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cdn_save_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Save error",
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = errorMessage!!,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF991B1B)
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // Primary Save / Update Button
                Button(
                    onClick = {
                        successMessage = null
                        errorMessage = null
                        val validation = CdnConfigManager.validateAndNormalizeCdnBaseUrl(urlInput)
                        if (validation is CdnUrlValidationResult.Invalid) {
                            errorMessage = validation.errorMessage
                            return@Button
                        }
                        val cleanUrl = (validation as CdnUrlValidationResult.Valid).normalizedUrl
                        urlInput = cleanUrl
                        isSaving = true
                        coroutineScope.launch {
                            val result = CdnConfigManager.updateCdnConfig(
                                context = context,
                                rawCdnBaseUrl = cleanUrl,
                                enabled = enabledInput
                            )
                            isSaving = false
                            result.onSuccess { updated ->
                                urlInput = updated.cdnBaseUrl
                                enabledInput = updated.enabled
                                successMessage = "CDN configuration updated (v${updated.configVersion}). Active URL: ${updated.effectiveBaseUrl}"
                                errorMessage = null
                                if (trackDirtyTabIndex != null) {
                                    AdminUnsavedChangesRegistry.clearDirty(trackDirtyTabIndex)
                                }
                                Toast.makeText(
                                    context,
                                    "CDN Base URL updated to v${updated.configVersion}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Failed to update CDN configuration in Firebase."
                                successMessage = null
                                Toast.makeText(
                                    context,
                                    "CDN update failed: ${errorMessage}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = isAuthorizedAdmin && !isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF059669),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cdn_save_update_button")
                ) {
                    if (isSaving) {
                        com.example.ui.components.PremiumRainbowLoader(
                            size = com.example.ui.components.RainbowLoaderSize.SMALL,
                            customDiameter = 20.dp,
                            showHaloBackdrop = false,
                            contentDesc = "Saving CDN URL to Firebase"
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Saving to Firebase...", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save & Update CDN URL", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                // Secondary Row: Refresh Remote & Fill Default R2 URL
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            isRefreshing = true
                            errorMessage = null
                            coroutineScope.launch {
                                val result = CdnConfigManager.refreshFromRemote(context)
                                isRefreshing = false
                                result.onSuccess { refreshed ->
                                    urlInput = refreshed.cdnBaseUrl
                                    enabledInput = refreshed.enabled
                                    successMessage = "Synced latest CDN config (v${refreshed.configVersion}) from Firebase."
                                }.onFailure { err ->
                                    errorMessage = "Refresh failed (using last valid config): ${err.message}"
                                }
                            }
                        },
                        enabled = !isRefreshing && !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF059669)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cdn_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = Color(0xFF047857),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isRefreshing) "Syncing..." else "Refresh Remote",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF047857),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            urlInput = CdnStorageConfig.DEFAULT_CDN_BASE_URL
                            enabledInput = true
                            successMessage = null
                            errorMessage = null
                        },
                        enabled = isAuthorizedAdmin && !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cdn_fill_default_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = null,
                            tint = Color(0xFF334155),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Use Default R2",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF334155),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = "Fallback R2 URL (always preserved if Firebase is offline): ${CdnStorageConfig.DEFAULT_CDN_BASE_URL}",
                    fontSize = 10.5.sp,
                    color = Color(0xFF64748B),
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
