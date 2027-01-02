package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SampleData
import com.example.model.AppServiceConfigMetadata
import com.example.model.ConfigAuditLogEntry
import com.example.model.ConfigEnvironment
import com.example.model.ServiceConfigCategory
import com.example.model.UpsertCentralizedConfigRequest
import com.example.repository.CentralizedConfigRepository
import com.example.util.AdminSessionManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminCentralizedConfigTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val isSuperAdmin = remember(context) { AdminSessionManager.isSingleAdminSession(context) }
    val configs by CentralizedConfigRepository.configsFlow.collectAsStateWithLifecycle()
    val auditLogs by CentralizedConfigRepository.auditLogsFlow.collectAsStateWithLifecycle()
    val isLoading by CentralizedConfigRepository.isLoadingFlow.collectAsStateWithLifecycle()
    val lastError by CentralizedConfigRepository.lastErrorFlow.collectAsStateWithLifecycle()

    var selectedAppId by remember { mutableStateOf("ALL") }
    var selectedCategory by remember { mutableStateOf<ServiceConfigCategory?>(null) }
    var selectedEnvironment by remember { mutableStateOf<ConfigEnvironment?>(null) }
    var includeInactive by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var viewMode by remember { mutableIntStateOf(0) } // 0 = Configs, 1 = Audit History

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingConfig by remember { mutableStateOf<AppServiceConfigMetadata?>(null) }
    var customFutureAppId by remember { mutableStateOf("") }

    var revealPromptConfig by remember { mutableStateOf<AppServiceConfigMetadata?>(null) }
    var revealReasonInput by remember { mutableStateOf("") }
    var revealedSecretPair by remember { mutableStateOf<Pair<AppServiceConfigMetadata, String>?>(null) }
    var pendingDeleteConfig by remember { mutableStateOf<AppServiceConfigMetadata?>(null) }

    LaunchedEffect(isSuperAdmin, selectedAppId, selectedCategory, selectedEnvironment, includeInactive) {
        if (isSuperAdmin) {
            CentralizedConfigRepository.refreshConfigs(
                context = context,
                appId = selectedAppId,
                category = selectedCategory,
                environment = selectedEnvironment,
                includeInactive = includeInactive
            )
            CentralizedConfigRepository.refreshAuditLogs(context = context, appId = selectedAppId)
        }
    }

    val filteredConfigs = remember(configs, selectedAppId, selectedCategory, selectedEnvironment, includeInactive, searchQuery) {
        val q = searchQuery.trim()
        configs.filter { cfg ->
            val matchApp = selectedAppId == "ALL" || cfg.appId.equals(selectedAppId, ignoreCase = true)
            val matchCat = selectedCategory == null || cfg.serviceCategory == selectedCategory
            val matchEnv = selectedEnvironment == null || cfg.environment == selectedEnvironment
            val matchActive = includeInactive || cfg.isActive
            val matchSearch = q.isBlank() ||
                cfg.providerName.contains(q, ignoreCase = true) ||
                cfg.appId.contains(q, ignoreCase = true) ||
                cfg.keyIdentifier.contains(q, ignoreCase = true) ||
                cfg.endpointUrl.contains(q, ignoreCase = true)
            matchApp && matchCat && matchEnv && matchActive && matchSearch
        }
    }

    if (!isSuperAdmin) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFFFECEF),
                border = BorderStroke(1.dp, Color(0xFFFDA4AF)),
                modifier = Modifier.widthIn(max = 520.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = "Restricted Access", tint = Color(0xFFBE123C))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Super Admin Access Required",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color(0xFF881337)
                        )
                    }
                    Text(
                        text = "Centralized Android Configuration & Keys Management is restricted to authorized Super Admin sessions. Reviewer accounts do not have permission to view or modify encrypted secrets.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF475569)
                    )
                }
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("centralized_config_screen"),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Pastel Header Banner
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFEDE9FE),
                    border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.VpnKey, contentDescription = null, tint = Color(0xFF4338CA), modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Centralized App Keys & Config Vault",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 15.5.sp,
                                        color = Color(0xFF312E81)
                                    )
                                    Text(
                                        text = "AES-256-GCM server encryption • Masked defaults • Audit trail",
                                        fontSize = 11.sp,
                                        color = Color(0xFF4338CA)
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    editingConfig = null
                                    showEditorDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("add_centralized_config_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Key", maxLines = 1, softWrap = false, fontSize = 12.sp)
                            }
                        }

                        // Security Policy Note (Keystores & Service Accounts stay out of Admin UI)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFECFDF5),
                            border = BorderStroke(1.dp, Color(0xFF6EE7B7)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF047857), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Security boundary: Android signing keystores & Firebase Admin service accounts belong exclusively in CI/CD Secrets and are blocked here.",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF065F46)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = viewMode == 0,
                                    onClick = { viewMode = 0 },
                                    label = { Text("Configs (${filteredConfigs.size})", maxLines = 1, softWrap = false, fontSize = 11.sp) },
                                    modifier = Modifier.heightIn(min = 40.dp).testTag("config_tab_list")
                                )
                                FilterChip(
                                    selected = viewMode == 1,
                                    onClick = {
                                        viewMode = 1
                                        scope.launch {
                                            CentralizedConfigRepository.refreshAuditLogs(context, selectedAppId)
                                        }
                                    },
                                    label = { Text("Audit History (${auditLogs.size})", maxLines = 1, softWrap = false, fontSize = 11.sp) },
                                    modifier = Modifier.heightIn(min = 40.dp).testTag("config_tab_audit")
                                )
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        CentralizedConfigRepository.refreshConfigs(context, selectedAppId, selectedCategory, selectedEnvironment, includeInactive)
                                        CentralizedConfigRepository.refreshAuditLogs(context, selectedAppId)
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh vault", tint = Color(0xFF4338CA))
                            }
                        }
                    }
                }
            }

            lastError?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFECEF),
                        border = BorderStroke(1.dp, Color(0xFFFDA4AF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFBE123C), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(err, fontSize = 11.5.sp, color = Color(0xFF881337), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (viewMode == 0) {
                // 2. App, Category, Environment Filters
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF6F9FC),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search provider, app ID, key ID, endpoint...", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search configurations") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("centralized_config_search")
                            )

                            // Apps selector row + Future App option
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedAppId == "ALL",
                                    onClick = { selectedAppId = "ALL" },
                                    label = { Text("All Apps", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                                )
                                SampleData.appsListState.forEach { app ->
                                    FilterChip(
                                        selected = selectedAppId.equals(app.id, ignoreCase = true),
                                        onClick = { selectedAppId = app.id },
                                        label = { Text(app.name, maxLines = 1, softWrap = false, fontSize = 11.sp) }
                                    )
                                }
                                if (customFutureAppId.isNotBlank()) {
                                    FilterChip(
                                        selected = selectedAppId.equals(customFutureAppId, ignoreCase = true),
                                        onClick = { selectedAppId = customFutureAppId },
                                        label = { Text("Future: $customFutureAppId", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                                    )
                                }
                            }

                            // Environment selector
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = selectedEnvironment == null,
                                    onClick = { selectedEnvironment = null },
                                    label = { Text("All Envs", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                                )
                                ConfigEnvironment.entries.forEach { env ->
                                    FilterChip(
                                        selected = selectedEnvironment == env,
                                        onClick = { selectedEnvironment = if (selectedEnvironment == env) null else env },
                                        label = { Text(env.label, maxLines = 1, softWrap = false, fontSize = 11.sp) }
                                    )
                                }
                                FilterChip(
                                    selected = includeInactive,
                                    onClick = { includeInactive = !includeInactive },
                                    label = { Text(if (includeInactive) "Showing Inactive" else "Active Only", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                                )
                            }

                            // Category pills
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedCategory == null,
                                    onClick = { selectedCategory = null },
                                    label = { Text("All Categories", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                                )
                                ServiceConfigCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                        label = { Text(cat.displayName, maxLines = 1, softWrap = false, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (isLoading && filteredConfigs.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (filteredConfigs.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF3F0FF),
                            border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.KeyOff, contentDescription = null, tint = Color(0xFF6D28D9), modifier = Modifier.size(28.dp))
                                Text("No configurations stored for this filter yet", fontWeight = FontWeight.Bold, color = Color(0xFF312E81), fontSize = 13.5.sp)
                                Text("Use 'Add Key' to register API keys, OAuth Client IDs, Firebase, Payment Gateways, Cloudflare/CDN, DB, or future app keys.", fontSize = 11.5.sp, color = Color(0xFF475569))
                            }
                        }
                    }
                } else {
                    if (isWide) {
                        items(filteredConfigs.chunked(2)) { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { cfg ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        CentralizedConfigItemCard(
                                            config = cfg,
                                            onToggleActive = { next ->
                                                scope.launch { CentralizedConfigRepository.setConfigStatus(context, cfg, next) }
                                            },
                                            onValidate = {
                                                scope.launch {
                                                    val res = CentralizedConfigRepository.validateConfig(context, cfg)
                                                    res.onSuccess {
                                                        Toast.makeText(context, "${it.validationStatus}: ${it.validationMessage}", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            onRevealSecret = {
                                                revealReasonInput = ""
                                                revealPromptConfig = cfg
                                            },
                                            onEdit = {
                                                editingConfig = cfg
                                                showEditorDialog = true
                                            },
                                            onDelete = { pendingDeleteConfig = cfg }
                                        )
                                    }
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    } else {
                        items(filteredConfigs, key = { it.configId }) { cfg ->
                            CentralizedConfigItemCard(
                                config = cfg,
                                onToggleActive = { next ->
                                    scope.launch { CentralizedConfigRepository.setConfigStatus(context, cfg, next) }
                                },
                                onValidate = {
                                    scope.launch {
                                        val res = CentralizedConfigRepository.validateConfig(context, cfg)
                                        res.onSuccess {
                                            Toast.makeText(context, "${it.validationStatus}: ${it.validationMessage}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onRevealSecret = {
                                    revealReasonInput = ""
                                    revealPromptConfig = cfg
                                },
                                onEdit = {
                                    editingConfig = cfg
                                    showEditorDialog = true
                                },
                                onDelete = { pendingDeleteConfig = cfg }
                            )
                        }
                    }
                }
            } else {
                // Audit History View
                if (auditLogs.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFF6F9FC),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No audit log entries recorded for this filter yet.",
                                modifier = Modifier.padding(16.dp),
                                color = Color(0xFF475569),
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    items(auditLogs, key = { it.logId }) { log ->
                        AuditLogItemCard(log)
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        CentralizedConfigEditorDialog(
            initial = editingConfig,
            defaultAppId = selectedAppId.takeIf { it != "ALL" } ?: SampleData.currentActiveAppId.value,
            onDismiss = { showEditorDialog = false },
            onSave = { req ->
                scope.launch {
                    val res = CentralizedConfigRepository.upsertConfig(context, req)
                    res.onSuccess { saved ->
                        if (SampleData.appsListState.none { it.id.equals(saved.appId, ignoreCase = true) }) {
                            customFutureAppId = saved.appId
                        }
                        Toast.makeText(context, "Saved '${saved.providerName}' (${saved.validationStatus})", Toast.LENGTH_SHORT).show()
                        showEditorDialog = false
                        CentralizedConfigRepository.refreshAuditLogs(context, selectedAppId)
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Save failed.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    revealPromptConfig?.let { cfg ->
        AlertDialog(
            onDismissRequest = { revealPromptConfig = null },
            containerColor = Color(0xFFFFF3EB),
            title = { Text("Authorized Secret Access", fontWeight = FontWeight.Bold, color = Color(0xFF9A3412)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Decrypting '${cfg.providerName}' (${cfg.environment.label}) records an immutable Super Admin audit event.",
                        fontSize = 12.sp,
                        color = Color(0xFF334155)
                    )
                    OutlinedTextField(
                        value = revealReasonInput,
                        onValueChange = { revealReasonInput = it },
                        label = { Text("Audit Reason (min 4 chars)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("reveal_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = CentralizedConfigRepository.revealSecret(context, cfg, revealReasonInput)
                            res.onSuccess { secret ->
                                revealPromptConfig = null
                                revealedSecretPair = cfg to secret
                                CentralizedConfigRepository.refreshAuditLogs(context, selectedAppId)
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Reveal failed", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = revealReasonInput.trim().length >= 4,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                    modifier = Modifier.testTag("confirm_reveal_secret_btn")
                ) {
                    Text("Decrypt & View", maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { revealPromptConfig = null }) {
                    Text("Cancel", maxLines = 1, softWrap = false)
                }
            }
        )
    }

    revealedSecretPair?.let { (cfg, plainSecret) ->
        AlertDialog(
            onDismissRequest = { revealedSecretPair = null },
            containerColor = Color(0xFFEDE9FE),
            title = { Text("${cfg.providerName} Secret", fontWeight = FontWeight.Bold, color = Color(0xFF312E81)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("App: ${cfg.appId} • Env: ${cfg.environment.label}", fontSize = 11.5.sp, color = Color(0xFF4338CA))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF6F9FC),
                        border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = plainSecret,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color(0xFF0F172A),
                            modifier = Modifier.padding(10.dp).testTag("revealed_secret_value")
                        )
                    }
                    Text("Cleared from memory immediately upon closing.", fontSize = 10.5.sp, color = Color(0xFF475569))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(plainSecret))
                        Toast.makeText(context, "Copied secret to clipboard", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Copy", maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { revealedSecretPair = null }) {
                    Text("Close & Clear", maxLines = 1, softWrap = false)
                }
            }
        )
    }

    pendingDeleteConfig?.let { cfg ->
        AlertDialog(
            onDismissRequest = { pendingDeleteConfig = null },
            containerColor = Color(0xFFFFECEF),
            title = { Text("Delete Configuration?", fontWeight = FontWeight.Bold, color = Color(0xFF9F1239)) },
            text = {
                Text("Permanently remove '${cfg.providerName}' (${cfg.environment.label}) and its encrypted secret for ${cfg.appId}?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            CentralizedConfigRepository.deleteConfig(context, cfg)
                            pendingDeleteConfig = null
                            CentralizedConfigRepository.refreshAuditLogs(context, selectedAppId)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBE123C))
                ) {
                    Text("Delete", maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteConfig = null }) {
                    Text("Cancel", maxLines = 1, softWrap = false)
                }
            }
        )
    }
}

@Composable
private fun CentralizedConfigItemCard(
    config: AppServiceConfigMetadata,
    onToggleActive: (Boolean) -> Unit,
    onValidate: () -> Unit,
    onRevealSecret: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val cardBg = if (config.isActive) Color(0xFFF6F9FC) else Color(0xFFFFF3EB)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        border = BorderStroke(1.dp, if (config.isActive) Color(0xFFCBD5E1) else Color(0xFFFDBA74)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("centralized_config_card_${config.configId}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = config.providerName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${config.appDisplayName.ifBlank { config.appId }} • ${config.serviceCategory.displayName}",
                        fontSize = 11.sp,
                        color = Color(0xFF475569),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = config.isActive,
                    onCheckedChange = onToggleActive,
                    modifier = Modifier.testTag("config_active_switch_${config.configId}")
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFE0F2FE)) {
                    Text(
                        text = config.environment.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0369A1),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                val isValid = config.validationStatus.equals("VALID", ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isValid) Color(0xFFECFDF5) else Color(0xFFFFECEF)
                ) {
                    Text(
                        text = config.validationStatus,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isValid) Color(0xFF047857) else Color(0xFFBE123C),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFF3F0FF)) {
                    Text(
                        text = "Uses: ${config.usageCount}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF6D28D9),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            if (config.keyIdentifier.isNotBlank()) {
                Text(
                    text = "Key / Client ID: ${config.keyIdentifier}",
                    fontSize = 11.5.sp,
                    color = Color(0xFF1E293B),
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (config.endpointUrl.isNotBlank()) {
                Text(
                    text = "Endpoint: ${config.endpointUrl}",
                    fontSize = 11.sp,
                    color = Color(0xFF1D4ED8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (config.hasSecret || config.maskedValue.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFEDE9FE),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Secret: ${config.maskedValue.ifBlank { "••••••••" }}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF312E81),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).testTag("masked_secret_${config.configId}")
                        )
                        TextButton(
                            onClick = onRevealSecret,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 40.dp).testTag("reveal_secret_${config.configId}")
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = "Reveal secret", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reveal", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            if (config.validationMessage.isNotBlank()) {
                Text(
                    text = config.validationMessage,
                    fontSize = 10.5.sp,
                    color = Color(0xFF475569)
                )
            }
            if (config.updatedByEmail.isNotBlank()) {
                Text(
                    text = "Updated by ${config.updatedByEmail} • ${formatEpoch(config.updatedAtMs)}",
                    fontSize = 10.sp,
                    color = Color(0xFF64748B)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onValidate,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Icon(Icons.Default.FactCheck, contentDescription = "Validate config", modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Validate", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit or rotate", modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit / Rotate", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete config", tint = Color(0xFFBE123C), modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", color = Color(0xFFBE123C), fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun AuditLogItemCard(log: ConfigAuditLogEntry) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF6F9FC),
        border = BorderStroke(1.dp, Color(0xFFDCE7F3)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${log.action} • ${log.appId}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF312E81))
                Text(log.environment, fontSize = 10.5.sp, color = Color(0xFF0369A1), fontWeight = FontWeight.SemiBold)
            }
            Text(log.summary, fontSize = 11.5.sp, color = Color(0xFF1E293B))
            Text(
                text = "By ${log.adminEmail.ifBlank { log.adminUid }} • ${log.timestampIso.ifBlank { formatEpoch(log.timestampMs) }}",
                fontSize = 10.sp,
                color = Color(0xFF64748B)
            )
        }
    }
}

@Composable
private fun CentralizedConfigEditorDialog(
    initial: AppServiceConfigMetadata?,
    defaultAppId: String,
    onDismiss: () -> Unit,
    onSave: (UpsertCentralizedConfigRequest) -> Unit
) {
    var appIdInput by remember(initial) { mutableStateOf(initial?.appId ?: defaultAppId) }
    var appDisplayInput by remember(initial) {
        mutableStateOf(
            initial?.appDisplayName
                ?: SampleData.appsListState.find { it.id.equals(defaultAppId, ignoreCase = true) }?.name
                ?: defaultAppId
        )
    }
    var category by remember(initial) { mutableStateOf(initial?.serviceCategory ?: ServiceConfigCategory.API_KEYS) }
    var environment by remember(initial) { mutableStateOf(initial?.environment ?: ConfigEnvironment.PRODUCTION) }
    var providerName by remember(initial) { mutableStateOf(initial?.providerName.orEmpty()) }
    var keyIdentifier by remember(initial) { mutableStateOf(initial?.keyIdentifier.orEmpty()) }
    var endpointUrl by remember(initial) { mutableStateOf(initial?.endpointUrl.orEmpty()) }
    var secretValue by remember(initial) { mutableStateOf("") }
    var showSecretInput by remember { mutableStateOf(false) }
    var isActive by remember(initial) { mutableStateOf(initial?.isActive ?: true) }
    var settingKeyInput by remember { mutableStateOf("") }
    var settingValInput by remember { mutableStateOf("") }
    var customSettings by remember(initial) { mutableStateOf(initial?.configSettings ?: emptyMap()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF3F0FF),
        title = {
            Text(
                text = if (initial == null) "Add Centralized Service Config" else "Update / Rotate Config",
                fontWeight = FontWeight.Bold,
                color = Color(0xFF312E81),
                fontSize = 15.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = appIdInput,
                    onValueChange = { appIdInput = it },
                    label = { Text("App ID (existing or future app)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cfg_editor_app_id")
                )
                OutlinedTextField(
                    value = providerName,
                    onValueChange = { providerName = it },
                    label = { Text("Provider / Service (e.g. Google Play Billing, Google OAuth, R2)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cfg_editor_provider")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ServiceConfigCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.displayName, maxLines = 1, softWrap = false, fontSize = 10.5.sp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ConfigEnvironment.entries.forEach { env ->
                        FilterChip(
                            selected = environment == env,
                            onClick = { environment = env },
                            label = { Text(env.label, maxLines = 1, softWrap = false, fontSize = 10.5.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = keyIdentifier,
                    onValueChange = { keyIdentifier = it },
                    label = { Text("Key ID / Public Client ID / Bucket") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cfg_editor_key_id")
                )
                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("HTTPS Endpoint / CDN / Worker URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cfg_editor_endpoint")
                )
                OutlinedTextField(
                    value = secretValue,
                    onValueChange = { secretValue = it },
                    label = {
                        Text(
                            if (initial?.hasSecret == true) "Rotate Secret (leave blank to keep existing)" else "Secret Key / Token (AES-256-GCM)"
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showSecretInput) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSecretInput = !showSecretInput }) {
                            Icon(
                                if (showSecretInput) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle secret visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("cfg_editor_secret")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = settingKeyInput,
                        onValueChange = { settingKeyInput = it },
                        label = { Text("Setting Key") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = settingValInput,
                        onValueChange = { settingValInput = it },
                        label = { Text("Value") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (settingKeyInput.isNotBlank()) {
                                customSettings = customSettings + (settingKeyInput.trim() to settingValInput.trim())
                                settingKeyInput = ""
                                settingValInput = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.AddCircle, contentDescription = "Add setting")
                    }
                }
                if (customSettings.isNotEmpty()) {
                    Text(
                        text = customSettings.entries.joinToString(" • ") { "${it.key}=${it.value}" },
                        fontSize = 10.5.sp,
                        color = Color(0xFF4338CA)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Configuration Active", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        UpsertCentralizedConfigRequest(
                            configId = initial?.configId,
                            appId = appIdInput.trim(),
                            appDisplayName = appDisplayInput.trim().ifBlank { appIdInput.trim() },
                            serviceCategory = category,
                            environment = environment,
                            providerName = providerName.trim(),
                            keyIdentifier = keyIdentifier.trim(),
                            endpointUrl = endpointUrl.trim(),
                            configSettings = customSettings,
                            secretValue = secretValue.trim(),
                            isActive = isActive
                        )
                    )
                },
                enabled = appIdInput.isNotBlank() && providerName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4338CA)),
                modifier = Modifier.testTag("cfg_editor_save_btn")
            ) {
                Text("Save Securely", maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", maxLines = 1, softWrap = false)
            }
        }
    )
}

private fun formatEpoch(ms: Long): String {
    if (ms <= 0L) return "never"
    return SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date(ms))
}
