package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SampleData
import com.example.model.*
import com.example.util.AnimationConfigManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminMotionStudioDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val allApps = SampleData.appsListState
    var selectedEditAppId by remember {
        mutableStateOf(
            AnimationConfigManager.normalizeAppId(
                SampleData.currentActiveAppId.value.ifBlank {
                    allApps.firstOrNull()?.id ?: "andhra-pradesh-appsc-group-2"
                }
            )
        )
    }
    var workingConfig by remember(selectedEditAppId) {
        mutableStateOf(
            run {
                AnimationConfigManager.ensureAppConfigLoaded(context, selectedEditAppId)
                AnimationConfigManager.getActiveEngineConfig(selectedEditAppId)
            }
        )
    }
    var targetScope by remember(selectedEditAppId) {
        mutableStateOf(
            when (workingConfig.targetScope.uppercase()) {
                "ALL", "SELECTED", "CURRENT" -> workingConfig.targetScope.uppercase()
                else -> "CURRENT"
            }
        )
    }
    val selectedMultiApps = remember(selectedEditAppId) {
        mutableStateListOf<String>().apply {
            val initial = workingConfig.selectedAppIds.ifEmpty { listOf(selectedEditAppId) }
            addAll(initial)
        }
    }

    var activeStudioTab by remember { mutableIntStateOf(0) }
    var selectedComponentTarget by remember { mutableStateOf(AnimatableTarget.UNIT_CARDS) }
    var showPreviewSandbox by remember { mutableStateOf(true) }

    // Activate live preview mode while Motion Studio is open so Preview reflects draft immediately
    DisposableEffect(Unit) {
        AnimationConfigManager.isPreviewModeActive.value = true
        AnimationConfigManager.draftConfigState.value = workingConfig
        onDispose {
            AnimationConfigManager.isPreviewModeActive.value = false
            AnimationConfigManager.sandboxSlowMoFactor.value = 1.0f
            AnimationConfigManager.draftConfigState.value = null
        }
    }

    LaunchedEffect(workingConfig) {
        AnimationConfigManager.draftConfigState.value = workingConfig
    }

    val publishState = AnimationConfigManager.appPublishStates[selectedEditAppId]
        ?: AnimationConfigManager.getPublishState(selectedEditAppId)
    val versionHistory = AnimationConfigManager.getVersionHistoryForApp(selectedEditAppId)
    val master = workingConfig.masterConfig

    AdminLightTheme {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFFFFDF5),
                modifier = Modifier
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .fillMaxWidth(0.96f)
                    .fillMaxHeight(0.92f)
                    .testTag("admin_motion_studio_dialog")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header with Title, Sync Status Badge & Close
                    MotionStudioHeader(
                        selectedAppName = allApps.find { it.id == selectedEditAppId }?.name ?: selectedEditAppId,
                        versionNumber = workingConfig.versionNumber,
                        publishState = publishState,
                        onDismiss = onDismiss
                    )

                    // Live Status & Retry Banner
                    MotionStudioStatusBanner(
                        publishState = publishState,
                        onRetrySync = {
                            AnimationConfigManager.publishConfig(
                                context = context,
                                config = workingConfig,
                                scope = targetScope,
                                selectedAppIds = selectedMultiApps.toList(),
                                targetAppId = selectedEditAppId
                            ) { _, msg ->
                                workingConfig = AnimationConfigManager.getActiveEngineConfig(selectedEditAppId)
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )

                    // Studio Section Tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Presets & Global", "Per-Component", "JSON", "History (${versionHistory.size})")
                            .forEachIndexed { idx, label ->
                                val selected = activeStudioTab == idx
                                Surface(
                                    onClick = { activeStudioTab = idx },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) Color(0xFF0284C7) else Color(0xFFF1F5F9),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("motion_studio_tab_$idx")
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else Color(0xFF334155),
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                    )
                                }
                            }
                    }

                    // Main Scrollable Studio Body
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .testTag("motion_studio_lazy_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        // Collapsible Live Preview Sandbox
                        item(key = "preview_sandbox") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Interactive Preview Sandbox",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF0F172A)
                                )
                                TextButton(
                                    onClick = { showPreviewSandbox = !showPreviewSandbox },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(if (showPreviewSandbox) "Hide Preview" else "Show Preview", fontSize = 11.5.sp)
                                }
                            }
                            if (showPreviewSandbox) {
                                MotionStudioLivePreviewSandbox(selectedTarget = selectedComponentTarget)
                            }
                        }

                        // App-Wise Target & Scope Selector
                        item(key = "app_scope_selector") {
                            MotionStudioAppScopeCard(
                                allApps = allApps,
                                selectedEditAppId = selectedEditAppId,
                                targetScope = targetScope,
                                selectedMultiApps = selectedMultiApps,
                                onSelectEditApp = { newAppId -> selectedEditAppId = newAppId },
                                onSelectScope = { newScope -> targetScope = newScope },
                                onToggleMultiApp = { appId ->
                                    if (selectedMultiApps.contains(appId)) {
                                        if (selectedMultiApps.size > 1) selectedMultiApps.remove(appId)
                                    } else {
                                        selectedMultiApps.add(appId)
                                    }
                                }
                            )
                        }

                        when (activeStudioTab) {
                            0 -> {
                                // Master Global Controls
                                item {
                                    MotionStudioMasterControlsCard(
                                        master = master,
                                        onUpdateMaster = { nextMaster ->
                                            workingConfig = workingConfig.copy(
                                                masterConfig = nextMaster,
                                                updatedAt = System.currentTimeMillis()
                                            )
                                        }
                                    )
                                }

                                item {
                                    Text(
                                        text = "Motion Presets (${AnimationPresetId.entries.size} Presets)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFF0F172A)
                                    )
                                }

                                items(
                                    items = AnimationPresetId.entries,
                                    key = { "preset_${it.name}" }
                                ) { preset ->
                                    val isSelected = master.activePresetId == preset
                                    Surface(
                                        onClick = {
                                            val next = AnimationConfigManager.applyPreset(workingConfig, preset)
                                            workingConfig = next
                                            AnimationConfigManager.draftConfigState.value = next
                                            AnimationConfigManager.triggerReplay()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) Color(0xFFE0F2FE) else Color.White,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) Color(0xFF0284C7) else Color(0xFFE2E8F0)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("motion_preset_${preset.name}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = preset.displayName,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp,
                                                        color = Color(0xFF0F172A)
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = Color(0xFFDBEAFE)
                                                    ) {
                                                        Text(
                                                            text = preset.badge,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF1E40AF),
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(preset.description, fontSize = 10.5.sp, color = Color(0xFF475569))
                                            }
                                            RadioButton(
                                                selected = isSelected,
                                                onClick = null
                                            )
                                        }
                                    }
                                }
                            }

                            1 -> {
                                item(key = "component_editor") {
                                    MotionStudioComponentEditorSection(
                                        workingConfig = workingConfig,
                                        selectedTarget = selectedComponentTarget,
                                        onSelectTarget = { selectedComponentTarget = it },
                                        onConfigUpdated = { next ->
                                            workingConfig = next
                                            AnimationConfigManager.draftConfigState.value = next
                                        }
                                    )
                                }
                            }

                            2 -> {
                                item {
                                    val exportedJson = remember(workingConfig) {
                                        AnimationConfigManager.serializeConfigToJson(workingConfig, pretty = true)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFF0F9FF),
                                        border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = exportedJson.take(2400) + if (exportedJson.length > 2400) "\n..." else "",
                                            color = Color(0xFF0C4A6E),
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }

                            else -> {
                                if (versionHistory.isEmpty()) {
                                    item {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "No previous versions recorded yet for this app. Publish an update to create a rollback checkpoint.",
                                                fontSize = 12.sp,
                                                color = Color(0xFF64748B),
                                                modifier = Modifier.padding(14.dp)
                                            )
                                        }
                                    }
                                } else {
                                    itemsIndexed(versionHistory) { idx, snapshot ->
                                        val timeLabel = remember(snapshot.updatedAt) {
                                            SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(snapshot.updatedAt))
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "v${snapshot.versionNumber} • ${snapshot.masterConfig.activePresetId.displayName}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp,
                                                        color = Color(0xFF0F172A)
                                                    )
                                                    Text(
                                                        text = "${snapshot.targetScope} • $timeLabel",
                                                        fontSize = 10.5.sp,
                                                        color = Color(0xFF64748B)
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        val restored = AnimationConfigManager.rollbackToPreviousVersion(
                                                            context = context,
                                                            appId = selectedEditAppId,
                                                            historyIndex = idx
                                                        ) { _, msg ->
                                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                        }
                                                        if (restored != null) {
                                                            workingConfig = restored
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("motion_studio_rollback_button_$idx")
                                                ) {
                                                    Text("Rollback", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Action Bar with side-by-side Preview & Apply buttons
                    HorizontalDivider(color = Color(0xFFE2E8F0))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                when (targetScope) {
                                    "ALL" -> {
                                        workingConfig = AnimationConfigManager.resetAllToDefault(context)
                                        Toast.makeText(context, "Reset all apps to default preset", Toast.LENGTH_SHORT).show()
                                    }
                                    "SELECTED" -> {
                                        val targets = selectedMultiApps.ifEmpty { setOf(selectedEditAppId) }
                                        targets.forEach { targetId ->
                                            workingConfig = AnimationConfigManager.resetAppToDefault(context, targetId)
                                        }
                                        Toast.makeText(context, "Reset ${targets.size} selected app(s) to default", Toast.LENGTH_SHORT).show()
                                    }
                                    else -> {
                                        workingConfig = AnimationConfigManager.resetAppToDefault(context, selectedEditAppId)
                                        Toast.makeText(context, "Reset $selectedEditAppId to default preset", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text("Reset", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626), maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = {
                                showPreviewSandbox = true
                                AnimationConfigManager.draftConfigState.value = workingConfig
                                AnimationConfigManager.triggerReplay()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, Color(0xFF0F766E)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0xFFD9F0EC),
                                contentColor = Color(0xFF134E4A)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Preview", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = {
                                AnimationConfigManager.publishConfig(
                                    context = context,
                                    config = workingConfig,
                                    scope = targetScope,
                                    selectedAppIds = selectedMultiApps.toList(),
                                    targetAppId = selectedEditAppId
                                ) { _, msg ->
                                    workingConfig = AnimationConfigManager.getActiveEngineConfig(selectedEditAppId)
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF047857),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("motion_studio_apply_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Apply", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MotionStudioHeader(
    selectedAppName: String,
    versionNumber: Int,
    publishState: AnimationPublishState,
    onDismiss: () -> Unit
) {
    Surface(
        color = Color(0xFFEEF2FF),
        border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AutoAwesomeMotion, contentDescription = null, tint = Color(0xFF4338CA))
                Column {
                    Text(
                        text = "Motion Studio v$versionNumber",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = Color(0xFF1E1B4B)
                    )
                    Text(
                        text = "$selectedAppName • ${publishState.syncStatus.displayLabel}",
                        fontSize = 11.sp,
                        color = Color(0xFF4338CA)
                    )
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close Motion Studio", tint = Color(0xFF1E1B4B))
            }
        }
    }
}

@Composable
private fun MotionStudioStatusBanner(
    publishState: AnimationPublishState,
    onRetrySync: () -> Unit
) {
    val (bg, border, textColor) = when (publishState.syncStatus) {
        AnimationSyncStatus.ACTIVE,
        AnimationSyncStatus.APPLIED -> Triple(Color(0xFFDCFCE7), Color(0xFF16A34A), Color(0xFF14532D))
        AnimationSyncStatus.PENDING_SYNC -> Triple(Color(0xFFFEF3C7), Color(0xFFF59E0B), Color(0xFF78350F))
        AnimationSyncStatus.FAILED -> Triple(Color(0xFFFEE2E2), Color(0xFFDC2626), Color(0xFF7F1D1D))
    }

    Surface(
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("motion_studio_status_banner"),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${publishState.syncStatus.displayLabel} • ${if (publishState.isActiveInApp) "Active in App" else "Standby"}",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.5.sp,
                    color = textColor
                )
                Text(publishState.statusMessage, fontSize = 10.5.sp, color = textColor)
            }
            if (publishState.syncStatus == AnimationSyncStatus.FAILED) {
                TextButton(onClick = onRetrySync) {
                    Text("Retry", fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                }
            }
        }
    }
}

@Composable
private fun MotionStudioAppScopeCard(
    allApps: List<AppTenantModel>,
    selectedEditAppId: String,
    targetScope: String,
    selectedMultiApps: List<String>,
    onSelectEditApp: (String) -> Unit,
    onSelectScope: (String) -> Unit,
    onToggleMultiApp: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "App-Wise Targeting & Isolation",
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = Color(0xFF0F172A)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                allApps.forEach { app ->
                    FilterChip(
                        selected = app.id == selectedEditAppId,
                        onClick = { onSelectEditApp(app.id) },
                        label = { Text(app.name, fontSize = 11.sp) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("CURRENT" to "Current App", "SELECTED" to "Selected Apps", "ALL" to "All Apps")
                    .forEach { (scopeKey, label) ->
                        FilterChip(
                            selected = targetScope == scopeKey,
                            onClick = { onSelectScope(scopeKey) },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("motion_scope_$scopeKey")
                        )
                    }
            }

            if (targetScope == "SELECTED") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allApps.forEach { app ->
                        val checked = selectedMultiApps.contains(app.id)
                        FilterChip(
                            selected = checked,
                            onClick = { onToggleMultiApp(app.id) },
                            label = { Text("${if (checked) "✓ " else ""}${app.name}", fontSize = 10.5.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MotionStudioMasterControlsCard(
    master: GlobalAnimationMasterConfig,
    onUpdateMaster: (GlobalAnimationMasterConfig) -> Unit
) {
    val studioSwitchColors = SwitchDefaults.colors(
        checkedThumbColor = Color(0xFFFFFDF9),
        checkedTrackColor = Color(0xFF0F766E), // Deep Pastel Teal
        uncheckedThumbColor = Color(0xFF6D5A68),
        uncheckedTrackColor = Color(0xFFE8D8C8),
        uncheckedBorderColor = Color(0xFFC7B29E)
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFBE9DC), // Soft Peach Silk surface
        border = BorderStroke(1.2.dp, Color(0xFFEAC7AE)),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = "Master Motion Engine",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.5.sp,
                        color = Color(0xFF3B2314),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Global speed, transitions & performance",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF6E4B35),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (master.masterEnabled) Color(0xFFD9F0EC) else Color(0xFFF6E3E8),
                    border = BorderStroke(
                        1.dp,
                        if (master.masterEnabled) Color(0xFF99D5C9) else Color(0xFFE2B8C6)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = if (master.masterEnabled) Color(0xFF0F766E) else Color(0xFF832D52),
                            modifier = Modifier.size(6.dp)
                        ) {}
                        Text(
                            text = if (master.masterEnabled) "Active" else "Paused",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (master.masterEnabled) Color(0xFF0F766E) else Color(0xFF832D52),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF8F1E7), // Warm Champagne sub-card
                border = BorderStroke(1.dp, Color(0xFFE4D3BC)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Enable Master Animations",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            color = Color(0xFF2D232E),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Switch(
                            checked = master.masterEnabled,
                            onCheckedChange = { onUpdateMaster(master.copy(masterEnabled = it)) },
                            colors = studioSwitchColors
                        )
                    }
                    HorizontalDivider(color = Color(0xFFE6D5C3))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Reduced Motion Mode",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = Color(0xFF3E303F),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Switch(
                            checked = master.reducedMotionMode,
                            onCheckedChange = { onUpdateMaster(master.copy(reducedMotionMode = it)) },
                            colors = studioSwitchColors
                        )
                    }
                    HorizontalDivider(color = Color(0xFFE6D5C3))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Low-End Device Optimization",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = Color(0xFF3E303F),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Switch(
                            checked = master.lowEndPerformanceMode,
                            onCheckedChange = { onUpdateMaster(master.copy(lowEndPerformanceMode = it)) },
                            colors = studioSwitchColors
                        )
                    }
                }
            }

            StudioMetricSlider(
                label = "Global Speed Multiplier",
                valueText = String.format("%.2fx", master.speedMultiplier),
                value = master.speedMultiplier,
                valueRange = 0.25f..2.5f,
                onValueChange = { onUpdateMaster(master.copy(speedMultiplier = it)) }
            )
            StudioEnumDropdown(
                label = "Screen Transition Style",
                selectedLabel = master.screenTransitionType.displayName,
                options = ScreenTransitionAnimationType.entries,
                optionLabel = { it.displayName },
                onSelected = { type -> onUpdateMaster(master.copy(screenTransitionType = type)) },
                containerColor = Color(0xFFF6EFE6),
                borderColor = Color(0xFFDDC8B0)
            )
            StudioMetricSlider(
                label = "Screen Transition Duration",
                valueText = "${master.screenTransitionDurationMs} ms",
                value = master.screenTransitionDurationMs.toFloat(),
                valueRange = 80f..800f,
                onValueChange = { v -> onUpdateMaster(master.copy(screenTransitionDurationMs = v.toInt())) }
            )
        }
    }
}
