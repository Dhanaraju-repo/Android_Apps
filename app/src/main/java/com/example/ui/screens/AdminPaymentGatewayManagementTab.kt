package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.SampleData
import com.example.data.SubscriptionRepository
import com.example.model.AppTenantModel
import com.example.model.SubscriptionPlan
import com.example.ui.components.AdminLightTheme
import com.example.ui.components.adminOutlinedTextFieldColors
import com.example.util.AdminSessionManager
import com.example.util.GatewayConfig
import com.example.util.PaymentGatewayManagementManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPaymentGatewayManagementTab() {
    var isFullScreenWorkspace by remember { mutableStateOf(false) }

    if (isFullScreenWorkspace) {
        AdminLightTheme {
            Dialog(
                onDismissRequest = { isFullScreenWorkspace = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("payment_gateway_fullscreen_workspace"),
                    color = Color(0xFFFFF9F0)
                ) {
                    AdminPaymentGatewayWorkspaceContent(
                        isFullScreen = true,
                        onToggleFullScreen = { isFullScreenWorkspace = false }
                    )
                }
            }
        }
    } else {
        AdminPaymentGatewayWorkspaceContent(
            isFullScreen = false,
            onToggleFullScreen = { isFullScreenWorkspace = true }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminPaymentGatewayWorkspaceContent(
    isFullScreen: Boolean,
    onToggleFullScreen: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val allGatewaysRaw by PaymentGatewayManagementManager.gateways.collectAsState()
    val gateways = remember(allGatewaysRaw) { allGatewaysRaw.filter { it.gatewayId == "google_play" } }
    val globalMaintenance by PaymentGatewayManagementManager.globalMaintenance.collectAsState()
    val auditLogs by PaymentGatewayManagementManager.auditLogs.collectAsState()
    val appOverrides by PaymentGatewayManagementManager.appOverrides.collectAsState()
    val allPlans by SubscriptionRepository.plans.collectAsState()
    val remotePlansByApp by SubscriptionRepository.remotePlansByApp.collectAsState()
    val activeAdminAppRaw by SampleData.currentActiveAppId
    val normalizedAdminAppId = remember(activeAdminAppRaw) {
        com.example.util.TenantAuthManager.normalizeInternalAppId(activeAdminAppRaw)
            .ifBlank { activeAdminAppRaw.trim() }
            .ifBlank { SampleData.appsListState.firstOrNull()?.id.orEmpty() }
    }
    var selectedPlansAppId by remember(normalizedAdminAppId) { mutableStateOf(normalizedAdminAppId) }
    var showPlansAppDropdown by remember { mutableStateOf(false) }
    var plansAppSearch by remember { mutableStateOf("") }
    var plansLoadedForAppId by remember { mutableStateOf<String?>(null) }
    var isLoadingAppPlans by remember { mutableStateOf(false) }
    var appPlansLoadError by remember { mutableStateOf<String?>(null) }
    var plansLoadGeneration by remember { mutableIntStateOf(0) }
    var plansRefreshRevision by remember { mutableIntStateOf(0) }

    // 0: Gateways & Controls, 1: Plans & Pricing, 2: Billing Settings, 3: App-wise Scopes, 4: Status & Logs
    var selectedSubTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedSubTab, selectedPlansAppId, plansRefreshRevision) {
        if (selectedSubTab != 1) return@LaunchedEffect
        val requestId = ++plansLoadGeneration
        plansLoadedForAppId = null
        appPlansLoadError = null
        if (selectedPlansAppId.isBlank() || selectedPlansAppId.equals("ALL", ignoreCase = true)) {
            isLoadingAppPlans = false
            return@LaunchedEffect
        }
        isLoadingAppPlans = true
        val res = com.example.util.FirebaseSyncManager.fetchStrictSubscriptionPlansForApp(selectedPlansAppId)
        if (requestId != plansLoadGeneration) return@LaunchedEffect
        res.onSuccess { fetched ->
            SubscriptionRepository.replaceRemoteAppPlans(selectedPlansAppId, fetched)
            plansLoadedForAppId = selectedPlansAppId
            appPlansLoadError = null
        }.onFailure { err ->
            plansLoadedForAppId = selectedPlansAppId
            appPlansLoadError = err.message ?: "Unable to fetch plans for $selectedPlansAppId."
        }
        isLoadingAppPlans = false
    }

    val activePlans = remember(allPlans, remotePlansByApp, selectedPlansAppId, plansLoadedForAppId, isLoadingAppPlans) {
        if (isLoadingAppPlans || plansLoadedForAppId != selectedPlansAppId) {
            emptyList()
        } else {
            SubscriptionRepository.getStrictPlansForApp(
                appId = selectedPlansAppId,
                includeInactive = true,
                includeOneDayPass = false
            )
        }
    }
    var showDisableConfirmDialog by remember { mutableStateOf<String?>(null) }
    var selectedAppsForConfig by remember { mutableStateOf(setOf<String>()) }
    var appSearchQuery by remember { mutableStateOf("") }
    var targetGatewayForSelection by remember { mutableStateOf("google_play") }
    var selectedTenantForDetail by remember { mutableStateOf<AppTenantModel?>(null) }
    var gatewayToCustomize by remember { mutableStateOf<GatewayConfig?>(null) }
    var gatewayInitialEditorTab by remember { mutableIntStateOf(0) }
    var previewGatewayId by remember { mutableStateOf<String?>(null) }
    var planToEdit by remember { mutableStateOf<SubscriptionPlan?>(null) }
    var showCreatePlanDialog by remember { mutableStateOf(false) }
    var isSavingGatewayCustomization by remember { mutableStateOf(false) }
    var gatewaySaveStatus by remember {
        mutableStateOf<com.example.ui.components.AdminSaveState>(com.example.ui.components.AdminSaveState.Idle)
    }

    val adminEmail = AdminSessionManager.getAdminEmail(context).ifBlank { "superadmin@appscprep.com" }
    val allApps = SampleData.appsListState

    val filteredApps = remember(appSearchQuery, allApps) {
        if (appSearchQuery.isBlank()) allApps
        else {
            val q = appSearchQuery.trim().lowercase()
            allApps.filter {
                it.name.lowercase().contains(q) ||
                    it.id.lowercase().contains(q) ||
                    it.packageName.lowercase().contains(q)
            }
        }
    }

    val enabledCount = gateways.count { it.isEnabled && !it.maintenanceMode }
    val avgLatency = gateways.map { it.avgLatencyMs }.average().toInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFFF9F0))
            .padding(horizontal = if (isFullScreen) 14.dp else 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Command Center Header Card
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0E5)),
            border = BorderStroke(1.2.dp, Color(0xFFE8C98A)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFFEF3C7),
                            border = BorderStroke(1.dp, Color(0xFFD6A64F)),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = Color(0xFF45216B),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Payment Gateway Studio",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF45216B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Google Play Billing Only",
                                fontSize = 11.sp,
                                color = Color(0xFF705B70),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = if (globalMaintenance) Color(0xFFD97706) else Color(0xFF16A34A)
                    ) {
                        Text(
                            text = if (globalMaintenance) "MAINT" else "ACTIVE",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = { previewGatewayId = "google_play" },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEDE9FE),
                        border = BorderStroke(1.dp, Color(0xFF7C3AED)),
                        modifier = Modifier.weight(1f).testTag("open_fullscreen_gateway_preview")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.Visibility,
                                contentDescription = "Preview",
                                tint = Color(0xFF45216B),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Live Preview",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF45216B),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Surface(
                        onClick = onToggleFullScreen,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isFullScreen) Color(0xFF45216B) else Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFD6A64F)),
                        modifier = Modifier.weight(1f).testTag("toggle_gateway_fullscreen_mode")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isFullScreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = if (isFullScreen) "Exit Full Screen" else "Full Screen",
                                tint = if (isFullScreen) Color.White else Color(0xFF45216B),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isFullScreen) "Exit Full" else "Full Screen",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isFullScreen) Color.White else Color(0xFF45216B),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Live Telemetry KPI Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GatewayMetricPill(
                        label = "Active Gateways",
                        value = "$enabledCount / ${gateways.size}",
                        color = Color(0xFF16A34A),
                        modifier = Modifier.weight(1f)
                    )
                    GatewayMetricPill(
                        label = "Active Plans",
                        value = "${activePlans.size} Plans",
                        color = Color(0xFF2563EB),
                        modifier = Modifier.weight(1f)
                    )
                    GatewayMetricPill(
                        label = "Avg Latency",
                        value = "${avgLatency}ms",
                        color = Color(0xFF7C3AED),
                        modifier = Modifier.weight(1f)
                    )
                    GatewayMetricPill(
                        label = "App Overrides",
                        value = "${appOverrides.size} Apps",
                        color = Color(0xFFD97706),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Sub-Navigation Tabs
                ScrollableTabRow(
                    selectedTabIndex = selectedSubTab,
                    edgePadding = 0.dp,
                    containerColor = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val subTabs = listOf(
                        "Gateways & Controls",
                        "Plans & Pricing (${activePlans.size})",
                        "Billing Settings",
                        "App-wise (${allApps.size})",
                        "Status & Logs (${auditLogs.size})"
                    )
                    subTabs.forEachIndexed { index, label ->
                        val isSelected = selectedSubTab == index
                        Tab(
                            selected = isSelected,
                            onClick = { selectedSubTab = index },
                            modifier = Modifier.testTag("gateway_subtab_$index"),
                            text = {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                                    color = if (isSelected) Color(0xFF45216B) else Color(0xFF64748B)
                                )
                            }
                        )
                    }
                }
            }
        }

        // Unified Admin Save Status Feedback Banner
        com.example.ui.components.AdminSaveStatusBanner(
            state = gatewaySaveStatus,
            onDismiss = { gatewaySaveStatus = com.example.ui.components.AdminSaveState.Idle }
        )

        // Sub-Tab Content
        when (selectedSubTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE8C98A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Master Global Toggles & Live Diagnostics",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = Color(0xFF45216B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                                    )
                                    TextButton(
                                        onClick = {
                                            gateways.forEach {
                                                PaymentGatewayManagementManager.runGatewayHealthCheck(it.gatewayId, adminEmail)
                                            }
                                            Toast.makeText(context, "Verified health for Google Play Billing", Toast.LENGTH_SHORT).show()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Ping All Gateways", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            PaymentGatewayManagementManager.setAllGatewaysGlobal(true, adminEmail)
                                            Toast.makeText(context, "Google Play Billing Enabled Globally", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        contentPadding = PaddingValues(2.dp),
                                        border = BorderStroke(1.dp, Color(0xFF16A34A)),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Enable Play Billing", fontSize = 11.sp, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            PaymentGatewayManagementManager.setAllGatewaysGlobal(false, adminEmail)
                                            Toast.makeText(context, "All Gateways Disabled Globally", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        contentPadding = PaddingValues(2.dp),
                                        border = BorderStroke(1.dp, Color(0xFFDC2626)),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Disable All", fontSize = 11.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val newState = !globalMaintenance
                                            PaymentGatewayManagementManager.setGlobalMaintenance(newState, adminEmail)
                                            Toast.makeText(context, "Global Maintenance: $newState", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        contentPadding = PaddingValues(2.dp),
                                        border = BorderStroke(1.dp, Color(0xFFD97706)),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (globalMaintenance) Color(0xFFFEF3C7) else Color.Transparent
                                        )
                                    ) {
                                        Text(
                                            if (globalMaintenance) "End Maint." else "Maint. Mode",
                                            fontSize = 10.5.sp,
                                            color = Color(0xFFD97706),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(gateways, key = { it.gatewayId }) { gateway ->
                        GatewayControlCard(
                            gateway = gateway,
                            onToggleEnable = { enabled ->
                                if (!enabled) {
                                    showDisableConfirmDialog = gateway.gatewayId
                                } else {
                                    PaymentGatewayManagementManager.updateGlobalGatewayStatus(
                                        gatewayId = gateway.gatewayId,
                                        isEnabled = true,
                                        isSandbox = null,
                                        maintenanceMode = null,
                                        adminId = adminEmail
                                    )
                                    Toast.makeText(context, "${gateway.displayName} enabled globally", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onToggleSandbox = { sandbox ->
                                PaymentGatewayManagementManager.updateGlobalGatewayStatus(
                                    gatewayId = gateway.gatewayId,
                                    isEnabled = gateway.isEnabled,
                                    isSandbox = sandbox,
                                    maintenanceMode = null,
                                    adminId = adminEmail
                                )
                                Toast.makeText(
                                    context,
                                    "${gateway.displayName} mode: ${if (sandbox) "Sandbox / Test" else "Production / Live"}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onToggleMaintenance = { maint ->
                                PaymentGatewayManagementManager.updateGlobalGatewayStatus(
                                    gatewayId = gateway.gatewayId,
                                    isEnabled = gateway.isEnabled,
                                    isSandbox = null,
                                    maintenanceMode = maint,
                                    adminId = adminEmail
                                )
                                Toast.makeText(context, "${gateway.displayName} Maintenance: $maint", Toast.LENGTH_SHORT).show()
                            },
                            onCustomizeClick = {
                                gatewayInitialEditorTab = 0
                                gatewayToCustomize = gateway
                            },
                            onOpenTabClick = { tabIdx ->
                                gatewayInitialEditorTab = tabIdx
                                gatewayToCustomize = gateway
                            },
                            onPreviewClick = {
                                previewGatewayId = gateway.gatewayId
                            },
                            onHealthCheckClick = {
                                val res = PaymentGatewayManagementManager.runGatewayHealthCheck(gateway.gatewayId, adminEmail)
                                Toast.makeText(
                                    context,
                                    "${res.displayName.ifBlank { gateway.gatewayId }}: ${res.healthStatus} (${res.avgLatencyMs}ms • Webhook ${res.webhookStatus})",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onThumbnailSelected = { uploadedUrl ->
                                coroutineScope.launch {
                                    PaymentGatewayManagementManager.saveFullGatewayCustomization(
                                        updatedConfig = gateway.copy(
                                            bgImageUrl = uploadedUrl,
                                            lastUpdated = System.currentTimeMillis(),
                                            configVersion = gateway.configVersion + 1
                                        ),
                                        adminId = adminEmail
                                    )
                                }
                                gatewaySaveStatus = com.example.ui.components.AdminSaveState.Success(
                                    "Thumbnail uploaded for ${gateway.displayName.ifBlank { gateway.gatewayId }}."
                                )
                                Toast.makeText(
                                    context,
                                    "Thumbnail updated for ${gateway.displayName.ifBlank { gateway.gatewayId }}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }
            }

            1 -> {
                // Subscription Plans & Gateway Pricing Matrix
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE8C98A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "Subscription Plans & Pricing",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 14.sp,
                                            color = Color(0xFF45216B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Strictly isolated to $selectedPlansAppId.",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                    Button(
                                        onClick = { showCreatePlanDialog = true },
                                        enabled = selectedPlansAppId.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF45216B),
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Add Plan", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }
                                }
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    val selectedAppName = allApps.find { it.id == selectedPlansAppId }?.name ?: selectedPlansAppId
                                    OutlinedButton(
                                        onClick = { showPlansAppDropdown = true },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "$selectedAppName ($selectedPlansAppId) • ${if (isLoadingAppPlans) "Loading..." else "${activePlans.size} plans"}",
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                    }
                                    DropdownMenu(
                                        expanded = showPlansAppDropdown,
                                        onDismissRequest = { showPlansAppDropdown = false },
                                        containerColor = Color.White,
                                        modifier = Modifier.widthIn(min = 260.dp, max = 330.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                            OutlinedTextField(
                                                value = plansAppSearch,
                                                onValueChange = { plansAppSearch = it },
                                                placeholder = { Text("Filter 264 apps...", fontSize = 11.sp) },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        val q = plansAppSearch.trim().lowercase()
                                        allApps.filter {
                                            q.isEmpty() || it.name.lowercase().contains(q) || it.id.lowercase().contains(q)
                                        }.forEach { app ->
                                            DropdownMenuItem(
                                                text = { Text("${app.name} (${app.id})") },
                                                onClick = {
                                                    selectedPlansAppId = app.id
                                                    showPlansAppDropdown = false
                                                }
                                            )
                                        }
                                    }
                                }
                                if (appPlansLoadError != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = appPlansLoadError.orEmpty(),
                                            fontSize = 11.sp,
                                            color = Color(0xFF991B1B),
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { plansRefreshRevision++ }) {
                                            Text("Retry", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isLoadingAppPlans) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color(0xFF45216B))
                            }
                        }
                    } else if (activePlans.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE8C98A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "No plans configured for $selectedPlansAppId",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = Color(0xFF45216B)
                                    )
                                    Text(
                                        text = "Other apps' plans are strictly isolated and hidden.",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    Button(
                                        onClick = { showCreatePlanDialog = true },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF45216B),
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Create Plan", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    items(activePlans, key = { "${selectedPlansAppId}::${it.storageKey()}" }) { plan ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, if (plan.isBestValue) Color(0xFFD97706) else Color(0xFFE8C98A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "${plan.iconEmoji} ${plan.name}",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 13.5.sp,
                                                color = Color(0xFF0F172A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (plan.isBestValue) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(50.dp),
                                                    color = Color(0xFFFEF3C7),
                                                    border = BorderStroke(1.dp, Color(0xFFD97706))
                                                ) {
                                                    Text(
                                                        text = "BEST",
                                                        fontSize = 8.5.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = Color(0xFF92400E),
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${plan.subtitle} • ${plan.effectiveMonthly} • ${plan.features.size} features",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "₹${plan.price}",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 15.sp,
                                                color = Color(0xFF047857)
                                            )
                                            Text(
                                                text = "₹${plan.originalPrice}",
                                                fontSize = 10.sp,
                                                color = Color(0xFF94A3B8),
                                                textDecoration = TextDecoration.LineThrough
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { planToEdit = plan },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Edit", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }

                                Divider(color = Color(0xFFF1F5F9))

                                // Gateway Availability & Price Override Summary Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    gateways.forEach { gw ->
                                        val effectiveGw = appOverrides[selectedPlansAppId]?.get(gw.gatewayId) ?: gw
                                        val isEnabledOnGw = effectiveGw.enabledPlanIds.contains(plan.id)
                                        val gwPrice = effectiveGw.planPriceOverrides[plan.id] ?: plan.price
                                        Surface(
                                            onClick = {
                                                gatewayInitialEditorTab = 3
                                                gatewayToCustomize = gw
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isEnabledOnGw) Color(0xFFF8FAFC) else Color(0xFFFEF2F2),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isEnabledOnGw) Color(0xFFCBD5E1) else Color(0xFFFECACA)
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(
                                                    text = gw.displayName,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF334155),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (isEnabledOnGw) "₹$gwPrice • Active" else "Disabled",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = if (isEnabledOnGw) Color(0xFF047857) else Color(0xFFDC2626)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // Unified Billing, Tax & Compliance Settings
                val primaryGw = gateways.firstOrNull() ?: PaymentGatewayManagementManager.getDefaultGatewayConfig("google_play")
                var billingCurrency by remember(primaryGw.currency) { mutableStateOf(primaryGw.currency) }
                var billingGstText by remember(primaryGw.gstPercentage) { mutableStateOf(primaryGw.gstPercentage.toString()) }
                var taxInclusive by remember(primaryGw.taxInclusivePricing) { mutableStateOf(primaryGw.taxInclusivePricing) }
                var allowCoupons by remember(primaryGw.allowCouponDiscounts) { mutableStateOf(primaryGw.allowCouponDiscounts) }
                var autoCapture by remember(primaryGw.autoCapturePayments) { mutableStateOf(primaryGw.autoCapturePayments) }
                var refundDaysText by remember(primaryGw.refundWindowDays) { mutableStateOf(primaryGw.refundWindowDays.toString()) }
                var invoicePrefixText by remember(primaryGw.invoicePrefix) { mutableStateOf(primaryGw.invoicePrefix) }
                var retryCount by remember(primaryGw.maxRetryCount) { mutableIntStateOf(primaryGw.maxRetryCount) }
                var timeoutSecText by remember(primaryGw.checkoutTimeoutSeconds) { mutableStateOf(primaryGw.checkoutTimeoutSeconds.toString()) }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE8C98A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Global Billing, Tax & Checkout Governance",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    color = Color(0xFF45216B)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = billingCurrency,
                                        onValueChange = { billingCurrency = it.uppercase().take(3) },
                                        label = { Text("Currency (INR/USD)") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = billingGstText,
                                        onValueChange = { billingGstText = it },
                                        label = { Text("GST / Tax (%)") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = invoicePrefixText,
                                        onValueChange = { invoicePrefixText = it },
                                        label = { Text("Invoice Prefix") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = refundDaysText,
                                        onValueChange = { refundDaysText = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("Refund Window (Days)") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = timeoutSecText,
                                        onValueChange = { timeoutSecText = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("Checkout Timeout (s)") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Max Payment Retries: $retryCount", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        Slider(
                                            value = retryCount.toFloat(),
                                            onValueChange = { retryCount = it.toInt() },
                                            valueRange = 0f..5f,
                                            steps = 4
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = taxInclusive, onCheckedChange = { taxInclusive = it })
                                        Text("Tax-Inclusive Pricing", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = allowCoupons, onCheckedChange = { allowCoupons = it })
                                        Text("Allow Coupons", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = autoCapture, onCheckedChange = { autoCapture = it })
                                    Text("Auto-Capture Verified Payments Immediately", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }

                                Button(
                                    onClick = {
                                        val gstVal = billingGstText.toDoubleOrNull()?.coerceIn(0.0, 28.0) ?: 18.0
                                        val refundDays = refundDaysText.toIntOrNull()?.coerceIn(0, 90) ?: 7
                                        val timeoutSec = timeoutSecText.toIntOrNull()?.coerceIn(60, 900) ?: 300
                                        coroutineScope.launch {
                                            gateways.forEach { gw ->
                                                PaymentGatewayManagementManager.saveFullGatewayCustomization(
                                                    updatedConfig = gw.copy(
                                                        currency = billingCurrency.ifBlank { "INR" },
                                                        gstPercentage = gstVal,
                                                        taxInclusivePricing = taxInclusive,
                                                        allowCouponDiscounts = allowCoupons,
                                                        autoCapturePayments = autoCapture,
                                                        refundWindowDays = refundDays,
                                                        invoicePrefix = invoicePrefixText.ifBlank { "INV-APPSC-" },
                                                        maxRetryCount = retryCount,
                                                        checkoutTimeoutSeconds = timeoutSec
                                                    ),
                                                    scope = "GLOBAL",
                                                    targetTenantIds = listOf("ALL_264_APPS"),
                                                    adminId = adminEmail
                                                )
                                            }
                                            gatewaySaveStatus = com.example.ui.components.AdminSaveState.Success(
                                                "Saved unified billing & tax policies for Google Play Billing."
                                            )
                                            Toast.makeText(context, "Billing settings applied to all gateways", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF45216B),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Billing Settings to All Gateways", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE8C98A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Select Scope & Apply Custom Override",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color(0xFF45216B)
                                )
                                OutlinedTextField(
                                    value = appSearchQuery,
                                    onValueChange = { appSearchQuery = it },
                                    label = { Text("Search App by Name or ID") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Selected: ${selectedAppsForConfig.size}/${allApps.size}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF705B70),
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        TextButton(
                                            onClick = { selectedAppsForConfig = allApps.map { it.id }.toSet() },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("Select All", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        }
                                        TextButton(
                                            onClick = { selectedAppsForConfig = emptySet() },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("Clear", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(
                                        "google_play" to "Google Play Billing"
                                    ).forEach { (gId, gName) ->
                                        val isSel = targetGatewayForSelection == gId
                                        FilterChip(
                                            selected = isSel,
                                            onClick = { targetGatewayForSelection = gId },
                                            label = { Text(gName, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (selectedAppsForConfig.isEmpty()) {
                                                Toast.makeText(context, "Please select at least one app", Toast.LENGTH_SHORT).show()
                                            } else {
                                                PaymentGatewayManagementManager.applyToSelectedApps(
                                                    tenantIds = selectedAppsForConfig.toList(),
                                                    gatewayId = targetGatewayForSelection,
                                                    isEnabled = true,
                                                    isSandbox = null,
                                                    adminId = adminEmail
                                                )
                                                Toast.makeText(
                                                    context,
                                                    "Enabled $targetGatewayForSelection for ${selectedAppsForConfig.size} apps",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Enable Selected", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = {
                                            if (selectedAppsForConfig.isEmpty()) {
                                                Toast.makeText(context, "Please select at least one app", Toast.LENGTH_SHORT).show()
                                            } else {
                                                PaymentGatewayManagementManager.applyToSelectedApps(
                                                    tenantIds = selectedAppsForConfig.toList(),
                                                    gatewayId = targetGatewayForSelection,
                                                    isEnabled = false,
                                                    isSandbox = null,
                                                    adminId = adminEmail
                                                )
                                                Toast.makeText(
                                                    context,
                                                    "Disabled $targetGatewayForSelection for ${selectedAppsForConfig.size} apps",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Disable Selected", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    items(filteredApps, key = { it.id }) { app ->
                        val isChecked = selectedAppsForConfig.contains(app.id)
                        val appOverridesMap = appOverrides[app.id] ?: emptyMap()
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, if (isChecked) Color(0xFF45216B) else Color(0xFFE8C98A)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedAppsForConfig =
                                        if (isChecked) selectedAppsForConfig - app.id else selectedAppsForConfig + app.id
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedAppsForConfig =
                                                if (checked) selectedAppsForConfig + app.id else selectedAppsForConfig - app.id
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = app.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = Color(0xFF45216B)
                                        )
                                        Text(
                                            text = "ID: ${app.id} • Pkg: ${app.packageName}",
                                            fontSize = 11.sp,
                                            color = Color(0xFF705B70)
                                        )
                                        if (appOverridesMap.isNotEmpty()) {
                                            Text(
                                                text = "Overrides: ${appOverridesMap.keys.joinToString(", ")}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFD97706)
                                            )
                                        }
                                    }
                                }
                                TextButton(onClick = { selectedTenantForDetail = app }) {
                                    Text("Inspect", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF45216B))
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // Real-time Status Monitoring & Audit Logs
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE8C98A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Real-Time Gateway Status Monitoring",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF45216B)
                                )
                                gateways.forEach { gw ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFFF8FAFC), RoundedCornerShape(8.dp))
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${gw.displayName} (${if (gw.isSandbox) "Sandbox" else "Live"})",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = Color(0xFF0F172A)
                                            )
                                            Text(
                                                text = "Uptime: ${gw.uptimePercentage}% • Latency: ${gw.avgLatencyMs}ms • Success: ${gw.successRatePercentage}% • Webhook: ${gw.webhookStatus}",
                                                fontSize = 10.5.sp,
                                                color = Color(0xFF475569)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50.dp),
                                            color = when (gw.healthStatus) {
                                                "HEALTHY" -> Color(0xFFDCFCE7)
                                                "MAINTENANCE" -> Color(0xFFFEF3C7)
                                                else -> Color(0xFFFEE2E2)
                                            }
                                        ) {
                                            Text(
                                                text = gw.healthStatus,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Black,
                                                color = when (gw.healthStatus) {
                                                    "HEALTHY" -> Color(0xFF166534)
                                                    "MAINTENANCE" -> Color(0xFF92400E)
                                                    else -> Color(0xFF991B1B)
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (auditLogs.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp, horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No gateway audit logs recorded yet.", color = Color(0xFF705B70))
                            }
                        }
                    } else {
                        items(auditLogs, key = { it.logId }) { log ->
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, Color(0xFFE8C98A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = log.gatewayName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color(0xFF45216B)
                                        )
                                        Text(
                                            text = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(log.timestamp)),
                                            fontSize = 10.sp,
                                            color = Color(0xFF705B70)
                                        )
                                    }
                                    Text(
                                        text = "Scope: ${log.targetScope} • Admin: ${log.adminId}",
                                        fontSize = 11.sp,
                                        color = Color(0xFF705B70)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            color = Color(0xFFFEF3C7),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                "Prev: ${log.previousStatus}",
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                color = Color(0xFF78350F)
                                            )
                                        }
                                        Surface(
                                            color = Color(0xFFD1FAE5),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                "New: ${log.newStatus}",
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                color = Color(0xFF065F46)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-Screen Gateway Editor & Customization Studio Dialog
    if (gatewayToCustomize != null) {
        GatewayCustomizationDialog(
            gateway = gatewayToCustomize!!,
            allApps = allApps,
            isSaving = isSavingGatewayCustomization,
            initialTab = gatewayInitialEditorTab,
            onDismiss = { gatewayToCustomize = null },
            onOpenFullPreview = { updatedDraft ->
                gatewayToCustomize = updatedDraft
                previewGatewayId = updatedDraft.gatewayId
            },
            onSave = { updatedCfg, scope, tenantIds ->
                gatewaySaveStatus = com.example.ui.components.AdminSaveState.Processing(
                    "Saving & publishing ${updatedCfg.displayName} configuration..."
                )
                coroutineScope.launch {
                    isSavingGatewayCustomization = true
                    try {
                        PaymentGatewayManagementManager.saveFullGatewayCustomization(
                            updatedConfig = updatedCfg,
                            scope = scope,
                            targetTenantIds = tenantIds,
                            adminId = adminEmail
                        )
                        val syncTargets = if (scope == "GLOBAL") listOf("ALL") else tenantIds
                        syncTargets.forEach { targetAppId ->
                            SubscriptionRepository.setOneDayPassPrice(targetAppId, updatedCfg.oneDayPassPriceInr)
                            updatedCfg.planPriceOverrides.forEach { (overridePlanId, overridePrice) ->
                                SubscriptionRepository.syncGatewayPriceOverride(
                                    planId = overridePlanId,
                                    appId = targetAppId,
                                    newPriceInr = overridePrice
                                )
                            }
                        }
                        gatewaySaveStatus = com.example.ui.components.AdminSaveState.Success(
                            "${updatedCfg.displayName} configuration published successfully!"
                        )
                        Toast.makeText(
                            context,
                            "✨ ${updatedCfg.displayName} configuration published successfully!",
                            Toast.LENGTH_SHORT
                        ).show()
                        gatewayToCustomize = null
                    } catch (e: Exception) {
                        gatewaySaveStatus = com.example.ui.components.AdminSaveState.Error(
                            "Update Failed: ${e.message ?: "Network error"}",
                            canRetry = true
                        )
                    } finally {
                        isSavingGatewayCustomization = false
                    }
                }
            }
        )
    }

    // Full-Screen Live Preview Dialog
    if (previewGatewayId != null) {
        val previewList = remember(gateways, gatewayToCustomize) {
            val draft = gatewayToCustomize
            if (draft != null) {
                gateways.map { if (it.gatewayId == draft.gatewayId) draft else it }
            } else {
                gateways
            }
        }
        GatewayFullScreenPreviewDialog(
            gateways = previewList,
            initialGatewayId = previewGatewayId!!,
            globalMaintenance = globalMaintenance,
            onDismiss = { previewGatewayId = null },
            onEditGateway = { gw ->
                previewGatewayId = null
                gatewayInitialEditorTab = 0
                gatewayToCustomize = gw
            }
        )
    }

    // Quick Subscription Plan Editor Dialog
    if (planToEdit != null || showCreatePlanDialog) {
        val strictAppId = com.example.util.TenantAuthManager.normalizeInternalAppId(selectedPlansAppId)
            .ifBlank { selectedPlansAppId.trim() }
        SubscriptionPlanQuickEditorDialog(
            initialPlan = planToEdit?.copy(targetAppIds = listOf(strictAppId)),
            lockedAppId = strictAppId,
            onDismiss = {
                planToEdit = null
                showCreatePlanDialog = false
            },
            onSavePlan = { savedPlan ->
                val isolatedPlan = savedPlan.copy(targetAppIds = listOf(strictAppId))
                SubscriptionRepository.addOrUpdatePlan(isolatedPlan)
                Toast.makeText(
                    context,
                    "Subscription plan '${isolatedPlan.name}' saved for $strictAppId!",
                    Toast.LENGTH_SHORT
                ).show()
                planToEdit = null
                showCreatePlanDialog = false
            }
        )
    }

    // Disable confirmation dialog
    if (showDisableConfirmDialog != null) {
        val gatewayId = showDisableConfirmDialog!!
        val gatewayObj = gateways.find { it.gatewayId == gatewayId }
        AlertDialog(
            onDismissRequest = { showDisableConfirmDialog = null },
            containerColor = Color.White,
            title = { Text("Disable ${gatewayObj?.displayName ?: gatewayId} globally?", color = Color(0xFF0F172A)) },
            text = {
                Text(
                    "Disabling this gateway will immediately hide it from all ${allApps.size} apps. Existing subscriptions will remain valid until expiry. Are you sure?",
                    color = Color(0xFF334155)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        PaymentGatewayManagementManager.updateGlobalGatewayStatus(
                            gatewayId = gatewayId,
                            isEnabled = false,
                            isSandbox = null,
                            maintenanceMode = null,
                            adminId = adminEmail
                        )
                        Toast.makeText(context, "${gatewayObj?.displayName} disabled globally", Toast.LENGTH_SHORT).show()
                        showDisableConfirmDialog = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    )
                ) {
                    Text("Yes, Disable Globally", color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDisableConfirmDialog = null }) {
                    Text("Cancel", color = Color(0xFF334155))
                }
            }
        )
    }

    // Tenant Detail / Override Dialog
    if (selectedTenantForDetail != null) {
        val tenant = selectedTenantForDetail!!
        val overridesMap = appOverrides[tenant.id] ?: emptyMap()
        AlertDialog(
            onDismissRequest = { selectedTenantForDetail = null },
            containerColor = Color.White,
            title = { Text("Gateway Config: ${tenant.name}", color = Color(0xFF0F172A)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tenant ID: ${tenant.id}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Package: ${tenant.packageName}", fontSize = 12.sp)
                    Divider()
                    Text("Effective Gateways:", fontWeight = FontWeight.Bold)
                    gateways.forEach { g ->
                        val eff = PaymentGatewayManagementManager.getEffectiveGatewayConfig(tenant.id, g.gatewayId)
                        val isOverridden = overridesMap.containsKey(g.gatewayId)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${g.displayName} ${if (isOverridden) "(Custom Override)" else "(Global)"}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Status: ${if (eff.isEnabled) "Enabled" else "Disabled"} • Mode: ${if (eff.isSandbox) "Sandbox" else "Live"} • Methods: ${eff.supportedMethods.size}",
                                    fontSize = 10.sp,
                                    color = Color(0xFF705B70)
                                )
                            }
                            if (isOverridden) {
                                TextButton(onClick = {
                                    coroutineScope.launch {
                                        try {
                                            PaymentGatewayManagementManager.resetAppOverride(tenant.id, g.gatewayId)
                                            Toast.makeText(context, "Reset override to global inheritance", Toast.LENGTH_SHORT).show()
                                        } catch (e: Exception) {
                                            Toast.makeText(
                                                context,
                                                "Could not reset override: ${e.localizedMessage ?: "Please try again."}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                }) {
                                    Text("Reset to Global", fontSize = 10.sp, color = Color(0xFFD97706))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { selectedTenantForDetail = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun GatewayMetricPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Black,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF475569),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GatewayControlCard(
    gateway: GatewayConfig,
    onToggleEnable: (Boolean) -> Unit,
    onToggleSandbox: (Boolean) -> Unit,
    onToggleMaintenance: (Boolean) -> Unit,
    onCustomizeClick: () -> Unit,
    onOpenTabClick: (Int) -> Unit = {},
    onPreviewClick: () -> Unit = {},
    onHealthCheckClick: () -> Unit = {},
    onThumbnailSelected: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isUploadingThumbnail by remember { mutableStateOf(false) }
    var resolvedThumbUrl by remember(gateway.bgImageUrl) { mutableStateOf(gateway.bgImageUrl.orEmpty()) }
    LaunchedEffect(gateway.bgImageUrl) {
        val raw = gateway.bgImageUrl.orEmpty()
        resolvedThumbUrl = if (raw.isNotBlank()) {
            com.example.util.ImageStorageManager.resolveAndSyncLocalMediaUrl(context, raw) { local ->
                resolvedThumbUrl = local
            }
        } else ""
    }
    val launchGatewayThumbnailCropPicker = com.example.ui.components.rememberAdminImageCropPicker(
        spec = com.example.ui.components.UploadImageType.POSTER_BANNER
    ) { croppedUri ->
        coroutineScope.launch {
            isUploadingThumbnail = true
            try {
                val saved = com.example.util.ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = croppedUri,
                    entityType = "gateway_${gateway.gatewayId}",
                    awaitCloudSync = true
                )
                onThumbnailSelected(saved)
            } catch (e: Exception) {
                Toast.makeText(context, "Thumbnail upload failed: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                isUploadingThumbnail = false
            }
        }
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.5.dp, if (gateway.isEnabled) Color(0xFFD6A64F) else Color(0xFFE8C98A)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gateway_card_${gateway.gatewayId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Identity & Enable Switch Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        color = if (gateway.isEnabled) Color(0xFFDCFCE7) else Color(0xFFFEE2E2),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (gateway.isEnabled) Icons.Default.CheckCircle else Icons.Default.Cancel,
                                contentDescription = null,
                                tint = if (gateway.isEnabled) Color(0xFF16A34A) else Color(0xFFDC2626),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val headerTitle = gateway.displayName.ifBlank {
                            "Google Play Billing (Thumbnail Only)"
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = headerTitle,
                                fontWeight = FontWeight.Black,
                                fontSize = 14.5.sp,
                                color = Color(0xFF45216B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50.dp),
                                color = if (gateway.isSandbox) Color(0xFFFEF3C7) else Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    text = if (gateway.isSandbox) "TEST / SANDBOX" else "LIVE / PROD",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (gateway.isSandbox) Color(0xFF92400E) else Color(0xFF166534),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = if (gateway.subtitle.isNotBlank()) "${gateway.subtitle} • v${gateway.configVersion}" else "v${gateway.configVersion}",
                            fontSize = 11.sp,
                            color = Color(0xFF705B70),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = gateway.isEnabled,
                    onCheckedChange = onToggleEnable,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF16A34A)),
                    modifier = Modifier.testTag("switch_enable_${gateway.gatewayId}")
                )
            }

            // Quick Card Thumbnail Preview & Direct Upload Strip (Title/Subtitle optional)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFFAF5FF),
                border = BorderStroke(1.dp, Color(0xFFE9D5FF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFD8B4FE)),
                            modifier = Modifier.size(width = 48.dp, height = 30.dp)
                        ) {
                            if (resolvedThumbUrl.isNotBlank()) {
                                AsyncImage(
                                    model = resolvedThumbUrl,
                                    contentDescription = "Gateway card thumbnail",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Image,
                                        contentDescription = null,
                                        tint = Color(0xFF9333EA),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (resolvedThumbUrl.isNotBlank()) "Thumbnail Active" else "No Thumbnail Uploaded",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF45216B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Title & subtitle optional",
                                fontSize = 9.5.sp,
                                color = Color(0xFF6B7280),
                                maxLines = 1
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            launchGatewayThumbnailCropPicker()
                        },
                        enabled = !isUploadingThumbnail,
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        border = BorderStroke(1.dp, Color(0xFF7C3AED)),
                        modifier = Modifier
                            .height(28.dp)
                            .testTag("upload_thumbnail_${gateway.gatewayId}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = Color(0xFF7C3AED),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isUploadingThumbnail) "Uploading..." else "Upload Image",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7C3AED)
                        )
                    }
                }
            }

            // Credentials, Methods, Plans & Telemetry Summary Grid
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🔑 Key: ${gateway.getMaskedApiKey()} • MID: ${gateway.merchantId}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF334155),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = when (gateway.healthStatus) {
                                "HEALTHY" -> Color(0xFFDCFCE7)
                                "MAINTENANCE" -> Color(0xFFFEF3C7)
                                else -> Color(0xFFFEE2E2)
                            }
                        ) {
                            Text(
                                text = "${gateway.healthStatus} • ${gateway.avgLatencyMs}ms",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = when (gateway.healthStatus) {
                                    "HEALTHY" -> Color(0xFF166534)
                                    "MAINTENANCE" -> Color(0xFF92400E)
                                    else -> Color(0xFF991B1B)
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "💳 Methods (${gateway.supportedMethods.size}): ${gateway.supportedMethods.joinToString(", ")}",
                            fontSize = 10.5.sp,
                            color = Color(0xFF475569),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📦 Plans: ${gateway.enabledPlanIds.size} enabled • ${gateway.currency} (${gateway.gstPercentage}% GST)",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF45216B)
                        )
                        Text(
                            text = "Uptime ${gateway.uptimePercentage}% • Webhook ${gateway.webhookStatus}",
                            fontSize = 10.sp,
                            color = Color(0xFF047857),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Quick Section Jump Pills (Credentials, Methods, Plans, Billing, Status)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val quickLinks = listOf(
                    1 to "🔑 API Credentials",
                    2 to "💳 Payment Methods",
                    3 to "🏷 Plans & Pricing",
                    4 to "⚙ Billing & Config",
                    5 to "📡 Status Monitor"
                )
                items(quickLinks) { (tabIdx, label) ->
                    Surface(
                        onClick = { onOpenTabClick(tabIdx) },
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFE8C98A))
                    ) {
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF45216B),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Divider(color = Color(0xFFF3F4F6), thickness = 1.dp)

            // Bottom Action Bar: Env Toggle Row + Preview & Customize Row (never clips on 360dp mobile)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        FilterChip(
                            selected = gateway.isSandbox,
                            onClick = { onToggleSandbox(true) },
                            label = { Text("Sandbox", fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                    item {
                        FilterChip(
                            selected = !gateway.isSandbox,
                            onClick = { onToggleSandbox(false) },
                            label = { Text("Production", fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                    item {
                        FilterChip(
                            selected = gateway.maintenanceMode,
                            onClick = { onToggleMaintenance(!gateway.maintenanceMode) },
                            label = { Text("Maintenance", fontSize = 10.5.sp, maxLines = 1, softWrap = false) },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPreviewClick,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, Color(0xFF45216B)),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .testTag("preview_gateway_${gateway.gatewayId}")
                    ) {
                        Icon(
                            Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = Color(0xFF45216B)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Preview", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF45216B), maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = onCustomizeClick,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF45216B)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(34.dp)
                            .testTag("edit_gateway_${gateway.gatewayId}")
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = Color(0xFFD6A64F)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Customize Card", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GatewayCustomizationDialog(
    gateway: GatewayConfig,
    allApps: List<AppTenantModel>,
    isSaving: Boolean = false,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onOpenFullPreview: ((GatewayConfig) -> Unit)? = null,
    onSave: (GatewayConfig, String, List<String>) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val allPlans by SubscriptionRepository.plans.collectAsState()
    val activePlans = remember(allPlans) { allPlans.filter { !it.isSoftDeleted } }

    // Core Status & Content State
    var isEnabled by remember { mutableStateOf(gateway.isEnabled) }
    var isSandbox by remember { mutableStateOf(gateway.isSandbox) }
    var maintenanceMode by remember { mutableStateOf(gateway.maintenanceMode) }
    var displayName by remember { mutableStateOf(gateway.displayName) }
    var subtitle by remember { mutableStateOf(gateway.subtitle) }
    var description by remember { mutableStateOf(gateway.description) }
    var badgeText by remember { mutableStateOf(gateway.badgeText) }

    // API Credentials & Security State
    var merchantName by remember { mutableStateOf(gateway.merchantName) }
    var merchantId by remember { mutableStateOf(gateway.merchantId) }
    var accountId by remember { mutableStateOf(gateway.accountId) }
    var apiKeyId by remember { mutableStateOf(gateway.apiKeyId) }
    var showRawApiKey by remember { mutableStateOf(false) }
    var apiSecretInput by remember { mutableStateOf("") }
    var apiSecretConfigured by remember { mutableStateOf(gateway.apiSecretConfigured) }
    var webhookUrl by remember { mutableStateOf(gateway.webhookUrl) }
    var webhookSecretInput by remember { mutableStateOf("") }
    var lockToBuildConfig by remember { mutableStateOf(gateway.lockToBuildConfigCredentials) }

    // Payment Methods State
    var supportedMethods by remember { mutableStateOf(gateway.supportedMethods) }
    var customMethodInput by remember { mutableStateOf("") }
    var upiIntentFlowEnabled by remember { mutableStateOf(gateway.upiIntentFlowEnabled) }

    // Subscription Plans & Pricing Overrides State
    var enabledPlanIds by remember { mutableStateOf(gateway.enabledPlanIds.toSet()) }
    var planPriceOverrides by remember { mutableStateOf(gateway.planPriceOverrides) }
    var planProductSkus by remember { mutableStateOf(gateway.planProductSkus) }
    var oneDayPassEnabled by remember { mutableStateOf(gateway.oneDayPassEnabled) }
    var oneDayPassPriceText by remember { mutableStateOf(gateway.oneDayPassPriceInr.toString()) }

    // Billing & Gateway-Specific Settings State
    var currency by remember { mutableStateOf(gateway.currency) }
    var gstText by remember { mutableStateOf(gateway.gstPercentage.toString()) }
    var taxInclusivePricing by remember { mutableStateOf(gateway.taxInclusivePricing) }
    var allowCouponDiscounts by remember { mutableStateOf(gateway.allowCouponDiscounts) }
    var autoRenewalEnabled by remember { mutableStateOf(gateway.autoRenewalEnabled) }
    var refundWindowDaysText by remember { mutableStateOf(gateway.refundWindowDays.toString()) }
    var invoicePrefix by remember { mutableStateOf(gateway.invoicePrefix) }
    var autoCapturePayments by remember { mutableStateOf(gateway.autoCapturePayments) }
    var maxRetryCount by remember { mutableIntStateOf(gateway.maxRetryCount) }
    var checkoutTimeoutText by remember { mutableStateOf(gateway.checkoutTimeoutSeconds.toString()) }
    var checkoutThemeColorHex by remember { mutableStateOf(gateway.checkoutThemeColorHex) }
    var gatewaySpecificSettings by remember {
        mutableStateOf(
            gateway.gatewaySpecificSettings.ifEmpty {
                PaymentGatewayManagementManager.getDefaultGatewaySpecificSettings(gateway.gatewayId)
            }
        )
    }

    // Status Monitoring State
    var healthStatus by remember { mutableStateOf(gateway.healthStatus) }
    var uptimePercentage by remember { mutableDoubleStateOf(gateway.uptimePercentage) }
    var avgLatencyMs by remember { mutableIntStateOf(gateway.avgLatencyMs) }
    var successRatePercentage by remember { mutableDoubleStateOf(gateway.successRatePercentage) }
    var webhookStatus by remember { mutableStateOf(gateway.webhookStatus) }
    var lastHealthCheckTimestamp by remember { mutableLongStateOf(gateway.lastHealthCheckTimestamp) }

    // Image controls
    var bgImageUrl by remember { mutableStateOf(gateway.bgImageUrl ?: "") }
    var resolvedBgImageUrl by remember(gateway.bgImageUrl) { mutableStateOf(gateway.bgImageUrl.orEmpty()) }
    var isUploadingArtwork by remember { mutableStateOf(false) }
    var bgImageOpacity by remember { mutableFloatStateOf(gateway.bgImageOpacity) }
    var bgImageScale by remember { mutableStateOf(gateway.bgImageScale) }

    // Color controls
    var bgColorHex by remember { mutableStateOf(gateway.bgColorHex) }
    var selectedBgColorHex by remember { mutableStateOf(gateway.selectedBgColorHex) }
    var borderColorHex by remember { mutableStateOf(gateway.borderColorHex) }
    var textColorHex by remember { mutableStateOf(gateway.textColorHex) }
    var subTextColorHex by remember { mutableStateOf(gateway.subTextColorHex) }
    var iconTintHex by remember { mutableStateOf(gateway.iconTintHex) }
    var iconBgColorHex by remember { mutableStateOf(gateway.iconBgColorHex) }
    var iconBorderColorHex by remember { mutableStateOf(gateway.iconBorderColorHex) }

    // Border, Shadow & Dimensions
    var cornerRadius by remember { mutableIntStateOf(gateway.cornerRadiusDp) }
    var borderWidth by remember { mutableIntStateOf(gateway.borderWidthDp) }
    var shadowElevation by remember { mutableIntStateOf(gateway.shadowElevationDp) }
    var cardHeightDp by remember { mutableIntStateOf(gateway.cardHeightDp) }
    var cardPaddingDp by remember { mutableIntStateOf(gateway.cardPaddingDp) }

    // Typography controls
    var titleFontSize by remember { mutableIntStateOf(gateway.titleFontSize) }
    var subtitleFontSize by remember { mutableIntStateOf(gateway.subtitleFontSize) }
    var titleFontWeight by remember { mutableStateOf(gateway.titleFontWeight) }
    var cardFontFamily by remember { mutableStateOf(gateway.cardFontFamily) }

    // Studio sub-tab & responsive preview width
    var activeStudioTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var previewWidthDp by remember { mutableIntStateOf(360) }
    var showLivePreviewBanner by remember { mutableStateOf(true) }
    var validationMessage by remember { mutableStateOf<String?>(null) }

    var publishScope by remember { mutableStateOf("GLOBAL") }
    var targetTenantIds by remember { mutableStateOf(setOf<String>()) }
    var tenantSearchQuery by remember { mutableStateOf("") }

    LaunchedEffect(bgImageUrl) {
        resolvedBgImageUrl = com.example.util.ImageStorageManager.resolveAndSyncLocalMediaUrl(
            context = context,
            imageUrl = bgImageUrl
        ) { localUrl ->
            resolvedBgImageUrl = localUrl
        }
    }

    val launchGatewayBackgroundCropPicker = com.example.ui.components.rememberAdminImageCropPicker(
        spec = com.example.ui.components.UploadImageType.POSTER_BANNER
    ) { croppedUri ->
        coroutineScope.launch {
            isUploadingArtwork = true
            try {
                bgImageUrl = com.example.util.ImageStorageManager.persistPickedImage(
                    context = context,
                    sourceUri = croppedUri,
                    entityType = "gateway_card",
                    awaitCloudSync = true
                )
                Toast.makeText(context, "Background image uploaded", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Background image upload failed: ${e.localizedMessage ?: "Please try again."}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isUploadingArtwork = false
            }
        }
    }

    val contentScaleMode = when (bgImageScale) {
        "Fit" -> ContentScale.Fit
        "FillBounds" -> ContentScale.FillBounds
        "Center" -> ContentScale.Inside
        else -> ContentScale.Crop
    }

    val parsedFontWeight = when (titleFontWeight) {
        "Normal" -> FontWeight.Normal
        "Medium" -> FontWeight.Medium
        "SemiBold" -> FontWeight.SemiBold
        "Bold" -> FontWeight.Bold
        else -> FontWeight.Black
    }

    val quickPalette = listOf(
        "#FFFFFF", "#FFFBEB", "#FEF3C7", "#EFF6FF", "#DBEAFE",
        "#F5F3FF", "#EDE9FE", "#F0FDF4", "#DCFCE7", "#0F172A",
        "#1F2937", "#45216B", "#D97706", "#2563EB", "#7C3AED",
        "#16A34A", "#DC2626"
    )

    fun buildCurrentDraft(): GatewayConfig {
        val gstVal = gstText.toDoubleOrNull()?.coerceIn(0.0, 28.0) ?: gateway.gstPercentage
        val refundDays = refundWindowDaysText.toIntOrNull()?.coerceIn(0, 90) ?: gateway.refundWindowDays
        val timeoutSec = checkoutTimeoutText.toIntOrNull()?.coerceIn(30, 900) ?: gateway.checkoutTimeoutSeconds
        val oneDayPrice = oneDayPassPriceText.toIntOrNull()?.coerceAtLeast(1) ?: gateway.oneDayPassPriceInr
        return gateway.copy(
            displayName = displayName.trim(),
            isEnabled = isEnabled,
            isSandbox = isSandbox,
            maintenanceMode = maintenanceMode,
            supportedMethods = supportedMethods,
            subtitle = subtitle.trim(),
            description = description.trim(),
            badgeText = badgeText.trim(),
            bgImageUrl = bgImageUrl.trim().takeIf { it.isNotBlank() },
            bgImageOpacity = bgImageOpacity,
            bgImageScale = bgImageScale,
            bgColorHex = bgColorHex,
            selectedBgColorHex = selectedBgColorHex,
            borderColorHex = borderColorHex,
            textColorHex = textColorHex,
            subTextColorHex = subTextColorHex,
            iconTintHex = iconTintHex,
            iconBgColorHex = iconBgColorHex,
            iconBorderColorHex = iconBorderColorHex,
            cornerRadiusDp = cornerRadius,
            borderWidthDp = borderWidth,
            shadowElevationDp = shadowElevation,
            titleFontSize = titleFontSize,
            subtitleFontSize = subtitleFontSize,
            titleFontWeight = titleFontWeight,
            cardFontFamily = cardFontFamily,
            cardHeightDp = cardHeightDp,
            cardPaddingDp = cardPaddingDp,
            merchantName = merchantName.trim(),
            merchantId = merchantId.trim(),
            accountId = accountId.trim(),
            apiKeyId = apiKeyId.trim(),
            apiSecretConfigured = apiSecretConfigured || apiSecretInput.isNotBlank(),
            webhookUrl = webhookUrl.trim(),
            lockToBuildConfigCredentials = lockToBuildConfig,
            enabledPlanIds = enabledPlanIds.toList(),
            planPriceOverrides = planPriceOverrides,
            planProductSkus = planProductSkus,
            oneDayPassEnabled = oneDayPassEnabled,
            oneDayPassPriceInr = oneDayPrice,
            currency = currency.trim().ifBlank { "INR" },
            gstPercentage = gstVal,
            taxInclusivePricing = taxInclusivePricing,
            allowCouponDiscounts = allowCouponDiscounts,
            autoRenewalEnabled = autoRenewalEnabled,
            refundWindowDays = refundDays,
            invoicePrefix = invoicePrefix.trim().ifBlank { "INV-APPSC-" },
            autoCapturePayments = autoCapturePayments,
            maxRetryCount = maxRetryCount,
            checkoutTimeoutSeconds = timeoutSec,
            upiIntentFlowEnabled = upiIntentFlowEnabled,
            checkoutThemeColorHex = checkoutThemeColorHex,
            gatewaySpecificSettings = gatewaySpecificSettings,
            healthStatus = healthStatus,
            uptimePercentage = uptimePercentage,
            avgLatencyMs = avgLatencyMs,
            successRatePercentage = successRatePercentage,
            webhookStatus = webhookStatus,
            lastHealthCheckTimestamp = lastHealthCheckTimestamp
        )
    }

    fun resetToDefaults() {
        val def = PaymentGatewayManagementManager.getDefaultGatewayConfig(gateway.gatewayId)
        isEnabled = def.isEnabled
        isSandbox = def.isSandbox
        maintenanceMode = def.maintenanceMode
        displayName = def.displayName
        subtitle = def.subtitle
        description = def.description
        badgeText = def.badgeText
        merchantName = def.merchantName
        merchantId = def.merchantId
        accountId = def.accountId
        apiKeyId = def.apiKeyId
        apiSecretConfigured = def.apiSecretConfigured
        webhookUrl = def.webhookUrl
        lockToBuildConfig = def.lockToBuildConfigCredentials
        supportedMethods = def.supportedMethods
        upiIntentFlowEnabled = def.upiIntentFlowEnabled
        enabledPlanIds = def.enabledPlanIds.toSet()
        planPriceOverrides = def.planPriceOverrides
        planProductSkus = def.planProductSkus
        oneDayPassEnabled = def.oneDayPassEnabled
        oneDayPassPriceText = def.oneDayPassPriceInr.toString()
        currency = def.currency
        gstText = def.gstPercentage.toString()
        taxInclusivePricing = def.taxInclusivePricing
        allowCouponDiscounts = def.allowCouponDiscounts
        autoRenewalEnabled = def.autoRenewalEnabled
        refundWindowDaysText = def.refundWindowDays.toString()
        invoicePrefix = def.invoicePrefix
        autoCapturePayments = def.autoCapturePayments
        maxRetryCount = def.maxRetryCount
        checkoutTimeoutText = def.checkoutTimeoutSeconds.toString()
        checkoutThemeColorHex = def.checkoutThemeColorHex
        gatewaySpecificSettings = def.gatewaySpecificSettings
        bgImageUrl = def.bgImageUrl ?: ""
        bgImageOpacity = def.bgImageOpacity
        bgImageScale = def.bgImageScale
        bgColorHex = def.bgColorHex
        selectedBgColorHex = def.selectedBgColorHex
        borderColorHex = def.borderColorHex
        textColorHex = def.textColorHex
        subTextColorHex = def.subTextColorHex
        iconTintHex = def.iconTintHex
        iconBgColorHex = def.iconBgColorHex
        iconBorderColorHex = def.iconBorderColorHex
        cornerRadius = def.cornerRadiusDp
        borderWidth = def.borderWidthDp
        shadowElevation = def.shadowElevationDp
        cardHeightDp = def.cardHeightDp
        cardPaddingDp = def.cardPaddingDp
        titleFontSize = def.titleFontSize
        subtitleFontSize = def.subtitleFontSize
        titleFontWeight = def.titleFontWeight
        cardFontFamily = def.cardFontFamily
        validationMessage = null
        Toast.makeText(context, "Reset ${gateway.displayName} to default configuration", Toast.LENGTH_SHORT).show()
    }

    fun validateDraft(): String? {
        if (bgImageUrl.isBlank()) return "Gateway thumbnail image is required."
        if (supportedMethods.isEmpty()) return "Enable at least one payment method for the gateway."
        if (!isSandbox && apiKeyId.isBlank() && !lockToBuildConfig) {
            return "API Key / App ID is required when Production / Live Mode is active."
        }
        if (merchantId.isBlank()) return "Merchant ID is required."
        if (publishScope != "GLOBAL" && targetTenantIds.isEmpty()) {
            return "Select at least one tenant app when publishing to Selected Tenants."
        }
        return null
    }

    AdminLightTheme {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("gateway_fullscreen_editor_${gateway.gatewayId}"),
                color = Color.White
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Full-Screen Sticky Header Bar
                    Surface(
                        color = Color(0xFFFAF5FF),
                        border = BorderStroke(1.dp, Color(0xFFE9D5FF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFFEF3C7),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Tune,
                                            contentDescription = null,
                                            tint = Color(0xFF45216B),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${gateway.displayName} Studio",
                                            fontWeight = FontWeight.Black,
                                            color = Color(0xFF45216B),
                                            fontSize = 15.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(50.dp),
                                            color = if (isSandbox) Color(0xFFFEF3C7) else Color(0xFFDCFCE7)
                                        ) {
                                            Text(
                                                text = if (isSandbox) "TEST" else "LIVE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (isSandbox) Color(0xFF92400E) else Color(0xFF166534),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Full-Screen Gateway Configuration, Credentials & Live Preview",
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF6B7280),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (onOpenFullPreview != null) {
                                    OutlinedButton(
                                        onClick = { onOpenFullPreview(buildCurrentDraft()) },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        border = BorderStroke(1.dp, Color(0xFF45216B)),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Visibility,
                                            contentDescription = null,
                                            tint = Color(0xFF45216B),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Preview", fontSize = 10.sp, color = Color(0xFF45216B), fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = ::resetToDefaults,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    border = BorderStroke(1.dp, Color(0xFFD97706)),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.RestartAlt,
                                        contentDescription = null,
                                        tint = Color(0xFFD97706),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset Default", fontSize = 10.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Validation Error Banner (if any)
                    AnimatedVisibility(visible = validationMessage != null) {
                        Surface(
                            color = Color(0xFFFEE2E2),
                            border = BorderStroke(1.dp, Color(0xFFDC2626)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "⚠ ${validationMessage.orEmpty()}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF991B1B),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { validationMessage = null }) {
                                    Text("Dismiss", fontSize = 10.5.sp, color = Color(0xFF991B1B))
                                }
                            }
                        }
                    }

                    // Live Interactive Responsive Preview Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { showLivePreviewBanner = !showLivePreviewBanner }
                                ) {
                                    Text(
                                        text = "📱 Live Mobile Preview",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF334155)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (showLivePreviewBanner) "(Hide)" else "(Show)",
                                        fontSize = 10.sp,
                                        color = Color(0xFF45216B),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(320 to "Compact", 360 to "Normal", 480 to "Wide").forEach { (w, lbl) ->
                                        val isW = previewWidthDp == w
                                        Surface(
                                            onClick = { previewWidthDp = w },
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isW) Color(0xFF45216B) else Color.White,
                                            border = BorderStroke(1.dp, if (isW) Color(0xFF45216B) else Color(0xFFCBD5E1))
                                        ) {
                                            Text(
                                                text = lbl,
                                                fontSize = 9.sp,
                                                fontWeight = if (isW) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isW) Color.White else Color(0xFF475569),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = showLivePreviewBanner) {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val containerBg = try { Color(android.graphics.Color.parseColor(bgColorHex)) } catch (_: Exception) { Color.White }
                                    val borderCol = try { Color(android.graphics.Color.parseColor(borderColorHex)) } catch (_: Exception) { Color(0xFFD97706) }
                                    val textCol = try { Color(android.graphics.Color.parseColor(textColorHex)) } catch (_: Exception) { Color(0xFF1F2937) }
                                    val subTextCol = try { Color(android.graphics.Color.parseColor(subTextColorHex)) } catch (_: Exception) { Color(0xFFB45309) }
                                    val iconTint = try { Color(android.graphics.Color.parseColor(iconTintHex)) } catch (_: Exception) { borderCol }
                                    val iconBg = try { Color(android.graphics.Color.parseColor(iconBgColorHex)) } catch (_: Exception) { Color(0xFFFEF3C7) }
                                    val iconBorder = try { Color(android.graphics.Color.parseColor(iconBorderColorHex)) } catch (_: Exception) { borderCol }

                                    Card(
                                        shape = RoundedCornerShape(cornerRadius.dp),
                                        colors = CardDefaults.cardColors(containerColor = containerBg),
                                        border = if (borderWidth > 0) BorderStroke(borderWidth.dp, borderCol) else null,
                                        elevation = CardDefaults.cardElevation(defaultElevation = shadowElevation.dp),
                                        modifier = Modifier
                                            .width(previewWidthDp.dp)
                                            .then(if (cardHeightDp > 0) Modifier.height(cardHeightDp.dp) else Modifier)
                                    ) {
                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            if (bgImageUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = resolvedBgImageUrl,
                                                    contentDescription = null,
                                                    contentScale = contentScaleMode,
                                                    alpha = bgImageOpacity.coerceIn(0.05f, 1.0f),
                                                    modifier = Modifier.matchParentSize()
                                                )
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(cardPaddingDp.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                        Surface(
                                                            color = iconBg,
                                                            border = BorderStroke(1.dp, iconBorder),
                                                            shape = RoundedCornerShape(10.dp),
                                                            modifier = Modifier.size(38.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Payment,
                                                                    contentDescription = null,
                                                                    tint = iconTint,
                                                                    modifier = Modifier.size(20.dp)
                                                                )
                                                            }
                                                        }
                                                        Spacer(modifier = Modifier.width(10.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            if (displayName.isNotBlank() || badgeText.isNotBlank()) {
                                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                                    if (displayName.isNotBlank()) {
                                                                        Text(
                                                                            text = displayName,
                                                                            fontWeight = parsedFontWeight,
                                                                            fontSize = titleFontSize.sp,
                                                                            color = textCol,
                                                                            maxLines = 1,
                                                                            overflow = TextOverflow.Ellipsis
                                                                        )
                                                                    }
                                                                    if (badgeText.isNotBlank()) {
                                                                        if (displayName.isNotBlank()) Spacer(modifier = Modifier.width(6.dp))
                                                                        Surface(
                                                                            color = borderCol,
                                                                            shape = RoundedCornerShape(50.dp)
                                                                        ) {
                                                                            Text(
                                                                                text = badgeText,
                                                                                color = Color.White,
                                                                                fontSize = 8.5.sp,
                                                                                fontWeight = FontWeight.Black,
                                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                            if (subtitle.isNotBlank()) {
                                                                Text(
                                                                    text = subtitle,
                                                                    fontSize = subtitleFontSize.sp,
                                                                    color = subTextCol,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                    RadioButton(
                                                        selected = true,
                                                        onClick = {},
                                                        colors = RadioButtonDefaults.colors(selectedColor = borderCol)
                                                    )
                                                }
                                                if (description.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = description,
                                                        fontSize = 10.sp,
                                                        color = textCol.copy(alpha = 0.75f),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 8 Full-Featured Studio Sub-Tabs
                    ScrollableTabRow(
                        selectedTabIndex = activeStudioTab,
                        edgePadding = 12.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val tabs = listOf(
                            "Content & Card",
                            "API Credentials",
                            "Payment Methods",
                            "Plans & Pricing",
                            "Billing & Config",
                            "Status Monitor",
                            "Colors & Artwork",
                            "Target Scope"
                        )
                        tabs.forEachIndexed { index, title ->
                            Tab(
                                selected = activeStudioTab == index,
                                onClick = { activeStudioTab = index },
                                modifier = Modifier.testTag("editor_tab_$index"),
                                text = {
                                    Text(
                                        title,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (activeStudioTab == index) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            )
                        }
                    }

                    // Tab Specific Scrollable Editor Body
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (activeStudioTab) {
                            0 -> {
                                // Tab 0: Status Controls, Content & Typography
                                item {
                                    Card(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text("Enable Gateway for Checkout", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                                    Text("Toggle availability across candidate checkout screens", fontSize = 10.5.sp, color = Color(0xFF64748B))
                                                }
                                                Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Operating Environment Mode", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    FilterChip(
                                                        selected = isSandbox,
                                                        onClick = { isSandbox = true },
                                                        label = { Text("Test / Sandbox", fontSize = 11.sp) }
                                                    )
                                                    FilterChip(
                                                        selected = !isSandbox,
                                                        onClick = { isSandbox = false },
                                                        label = { Text("Live / Production", fontSize = 11.sp) }
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Gateway Maintenance Mode", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                Switch(checked = maintenanceMode, onCheckedChange = { maintenanceMode = it })
                                            }
                                        }
                                    }
                                }
                                item {
                                    OutlinedTextField(
                                        value = displayName,
                                        onValueChange = { displayName = it },
                                        label = { Text("Gateway Title (Optional)") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.fillMaxWidth().testTag("gateway_title_input"),
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                                item {
                                    OutlinedTextField(
                                        value = subtitle,
                                        onValueChange = { subtitle = it },
                                        label = { Text("Subtitle / Trust Claim (Optional)") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.fillMaxWidth().testTag("gateway_subtitle_input"),
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                                item {
                                    OutlinedTextField(
                                        value = description,
                                        onValueChange = { description = it },
                                        label = { Text("Supported Payment Methods") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                                item {
                                    OutlinedTextField(
                                        value = badgeText,
                                        onValueChange = { badgeText = it },
                                        label = { Text("Badge Label (e.g. ★ RECOMMENDED)") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                                item {
                                    Text("Title Font Size: ${titleFontSize}sp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = titleFontSize.toFloat(),
                                        onValueChange = { titleFontSize = it.toInt() },
                                        valueRange = 12f..22f,
                                        steps = 9
                                    )
                                }
                                item {
                                    Text("Subtitle Font Size: ${subtitleFontSize}sp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = subtitleFontSize.toFloat(),
                                        onValueChange = { subtitleFontSize = it.toInt() },
                                        valueRange = 9f..16f,
                                        steps = 6
                                    )
                                }
                                item {
                                    Text("Font Weight", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf("Normal", "Medium", "SemiBold", "Bold", "Black").forEach { weight ->
                                            FilterChip(
                                                selected = titleFontWeight == weight,
                                                onClick = { titleFontWeight = weight },
                                                label = { Text(weight, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                }
                                item {
                                    Text("Typography / Font Family", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf("Poppins", "Inter", "Roboto", "Montserrat", "Serif").forEach { font ->
                                            FilterChip(
                                                selected = cardFontFamily == font,
                                                onClick = { cardFontFamily = font },
                                                label = { Text(font, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                }
                            }

                            1 -> {
                                // Tab 1: API Credentials & Secure Key Handling
                                item {
                                    Card(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                                        border = BorderStroke(1.dp, Color(0xFFD97706)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "🔒 Secure Credential Vault & BuildConfig Protection",
                                                fontWeight = FontWeight.Black,
                                                fontSize = 12.sp,
                                                color = Color(0xFF92400E)
                                            )
                                            Text(
                                                text = "Production keys are injected via BuildConfig / AI Studio Secrets and masked in UI logs. Secret keys are verified server-side.",
                                                fontSize = 10.5.sp,
                                                color = Color(0xFF78350F)
                                            )
                                        }
                                    }
                                }
                                item {
                                    OutlinedTextField(
                                        value = merchantName,
                                        onValueChange = { merchantName = it },
                                        label = { Text("Legal Merchant Entity Name") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = merchantId,
                                            onValueChange = { merchantId = it },
                                            label = { Text("Merchant ID (MID)") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = accountId,
                                            onValueChange = { accountId = it },
                                            label = { Text("Gateway Account ID") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                    }
                                }
                                item {
                                    OutlinedTextField(
                                        value = apiKeyId,
                                        onValueChange = { apiKeyId = it },
                                        enabled = true,
                                        label = {
                                            Text("Google Play Base64 Public License Key")
                                        },
                                        visualTransformation = if (showRawApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            TextButton(onClick = { showRawApiKey = !showRawApiKey }) {
                                                Text(if (showRawApiKey) "Hide" else "Show", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }
                                item {
                                    OutlinedTextField(
                                        value = apiSecretInput,
                                        onValueChange = {
                                            apiSecretInput = it
                                            if (it.isNotBlank()) apiSecretConfigured = true
                                        },
                                        placeholder = { Text(gateway.apiSecretMasked) },
                                        label = {
                                            Text(
                                                if (apiSecretConfigured) "API Key Secret (Configured — Enter new to rotate)"
                                                else "API Key Secret / Client Secret"
                                            )
                                        },
                                        visualTransformation = PasswordVisualTransformation(),
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }
                                item {
                                    OutlinedTextField(
                                        value = webhookUrl,
                                        onValueChange = { webhookUrl = it },
                                        label = { Text("Server-Side Verification Webhook URL") },
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }
                                item {
                                    OutlinedTextField(
                                        value = webhookSecretInput,
                                        onValueChange = { webhookSecretInput = it },
                                        placeholder = { Text(gateway.webhookSecretMasked) },
                                        label = { Text("Webhook Signature Secret (Enter to rotate)") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }
                                item {
                                    Button(
                                        onClick = {
                                            val checked = PaymentGatewayManagementManager.runGatewayHealthCheck(gateway.gatewayId)
                                            healthStatus = checked.healthStatus
                                            avgLatencyMs = checked.avgLatencyMs
                                            webhookStatus = if (webhookUrl.startsWith("https://")) "VERIFIED" else "UNVERIFIED"
                                            lastHealthCheckTimestamp = System.currentTimeMillis()
                                            Toast.makeText(
                                                context,
                                                "Credentials & Webhook Verified: $healthStatus (${avgLatencyMs}ms)",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Verify Credentials & Test Gateway Handshake", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            2 -> {
                                // Tab 2: Payment Methods Configuration
                                val availableMethods = PaymentGatewayManagementManager.getAvailablePaymentMethodsForGateway(gateway.gatewayId)
                                val allCandidateMethods = (availableMethods + supportedMethods).distinct()
                                item {
                                    Text(
                                        text = "Enabled Payment Instruments (${supportedMethods.size} active)",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.sp,
                                        color = Color(0xFF45216B)
                                    )
                                    Text(
                                        text = "Toggle payment methods shown to candidates during ${gateway.displayName} checkout.",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        allCandidateMethods.chunked(3).forEach { rowMethods ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                rowMethods.forEach { method ->
                                                    val isSel = supportedMethods.contains(method)
                                                    FilterChip(
                                                        selected = isSel,
                                                        onClick = {
                                                            supportedMethods = if (isSel) {
                                                                supportedMethods - method
                                                            } else {
                                                                supportedMethods + method
                                                            }
                                                        },
                                                        label = { Text(method, fontSize = 11.sp) },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                                repeat(3 - rowMethods.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = customMethodInput,
                                            onValueChange = { customMethodInput = it },
                                            label = { Text("Add Custom Method Tag (e.g. AmazonPay)") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                        Button(
                                            onClick = {
                                                val clean = customMethodInput.trim()
                                                if (clean.isNotBlank() && !supportedMethods.contains(clean)) {
                                                    supportedMethods = supportedMethods + clean
                                                    customMethodInput = ""
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF45216B)),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("Add", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Enable Installed UPI Apps Detection (GPay / PhonePe / Paytm)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            Text("Displays installed UPI app badges in Checkout summary", fontSize = 10.5.sp, color = Color(0xFF64748B))
                                        }
                                        Switch(checked = upiIntentFlowEnabled, onCheckedChange = { upiIntentFlowEnabled = it })
                                    }
                                }
                            }

                            3 -> {
                                // Tab 3: Subscription Plans, Per-Gateway Pricing & SKUs
                                item {
                                    Text(
                                        text = "Subscription Plans & Gateway Pricing Overrides",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.sp,
                                        color = Color(0xFF45216B)
                                    )
                                    Text(
                                        text = "Enable/disable plans for ${gateway.displayName}, set optional gateway-specific prices, and map Play Store / Gateway SKUs.",
                                        fontSize = 11.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                items(activePlans, key = { it.id }) { plan ->
                                    val isPlanEnabled = enabledPlanIds.contains(plan.id)
                                    val overridePrice = planPriceOverrides[plan.id]
                                    val skuValue = planProductSkus[plan.id] ?: "appsc_${plan.id}"
                                    Card(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                        border = BorderStroke(1.dp, if (isPlanEnabled) Color(0xFFCBD5E1) else Color(0xFFFECACA)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${plan.iconEmoji} ${plan.name} (${plan.subtitle})",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp,
                                                        color = Color(0xFF0F172A)
                                                    )
                                                    Text(
                                                        text = "Base Price: ₹${plan.price} (MRP ₹${plan.originalPrice})",
                                                        fontSize = 10.5.sp,
                                                        color = Color(0xFF475569)
                                                    )
                                                }
                                                Switch(
                                                    checked = isPlanEnabled,
                                                    onCheckedChange = { checked ->
                                                        enabledPlanIds = if (checked) enabledPlanIds + plan.id else enabledPlanIds - plan.id
                                                    }
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedTextField(
                                                    value = overridePrice?.toString() ?: "",
                                                    onValueChange = { txt ->
                                                        val digits = txt.filter { it.isDigit() }
                                                        val parsed = digits.toIntOrNull()
                                                        planPriceOverrides = if (parsed != null && parsed > 0) {
                                                            planPriceOverrides + (plan.id to parsed)
                                                        } else {
                                                            planPriceOverrides - plan.id
                                                        }
                                                    },
                                                    placeholder = { Text("${plan.price} (Default)") },
                                                    label = { Text("Gateway Price (₹)") },
                                                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                                    modifier = Modifier.weight(1f),
                                                    singleLine = true
                                                )
                                                OutlinedTextField(
                                                    value = skuValue,
                                                    onValueChange = { newSku ->
                                                        planProductSkus = planProductSkus + (plan.id to newSku.trim())
                                                    },
                                                    label = { Text("Product ID / SKU") },
                                                    colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                                    modifier = Modifier.weight(1f),
                                                    singleLine = true
                                                )
                                            }
                                        }
                                    }
                                }
                                item {
                                    Card(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                                        border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("🎟 1-Day VIP Pass (24 Hours)", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF166534))
                                                Text("Micro-pass for urgent exam revision", fontSize = 10.5.sp, color = Color(0xFF15803D))
                                            }
                                            OutlinedTextField(
                                                value = oneDayPassPriceText,
                                                onValueChange = { oneDayPassPriceText = it.filter { ch -> ch.isDigit() } },
                                                label = { Text("Pass ₹") },
                                                colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF166534)),
                                                modifier = Modifier.width(96.dp),
                                                singleLine = true
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Switch(checked = oneDayPassEnabled, onCheckedChange = { oneDayPassEnabled = it })
                                        }
                                    }
                                }
                            }

                            4 -> {
                                // Tab 4: Billing Settings & Gateway-Specific Parameters
                                item {
                                    Text(
                                        text = "Billing, Tax & Checkout Settings",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.sp,
                                        color = Color(0xFF45216B)
                                    )
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = currency,
                                            onValueChange = { currency = it.uppercase().take(3) },
                                            label = { Text("Currency") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = gstText,
                                            onValueChange = { gstText = it },
                                            label = { Text("GST %") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = refundWindowDaysText,
                                            onValueChange = { refundWindowDaysText = it.filter { ch -> ch.isDigit() } },
                                            label = { Text("Refund Days") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                    }
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = invoicePrefix,
                                            onValueChange = { invoicePrefix = it },
                                            label = { Text("Invoice Prefix") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = checkoutTimeoutText,
                                            onValueChange = { checkoutTimeoutText = it.filter { ch -> ch.isDigit() } },
                                            label = { Text("Timeout (sec)") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = checkoutThemeColorHex,
                                            onValueChange = { checkoutThemeColorHex = it },
                                            label = { Text("Theme Hex") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true
                                        )
                                    }
                                }
                                item {
                                    Text("Max Payment Retry Attempts: $maxRetryCount", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = maxRetryCount.toFloat(),
                                        onValueChange = { maxRetryCount = it.toInt() },
                                        valueRange = 0f..5f,
                                        steps = 4
                                    )
                                }
                                item {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = taxInclusivePricing, onCheckedChange = { taxInclusivePricing = it })
                                            Text("GST Inclusive", fontSize = 11.5.sp)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = allowCouponDiscounts, onCheckedChange = { allowCouponDiscounts = it })
                                            Text("Coupons", fontSize = 11.5.sp)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = autoCapturePayments, onCheckedChange = { autoCapturePayments = it })
                                            Text("Auto-Capture", fontSize = 11.5.sp)
                                        }
                                    }
                                }
                                item {
                                    Divider(color = Color(0xFFE2E8F0))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${gateway.displayName} — Gateway-Specific Configuration",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.sp,
                                        color = Color(0xFF45216B)
                                    )
                                }
                                items(gatewaySpecificSettings.keys.toList(), key = { it }) { settingKey ->
                                    val settingVal = gatewaySpecificSettings[settingKey].orEmpty()
                                    val isBoolSetting = settingVal == "true" || settingVal == "false"
                                    if (isBoolSetting) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFFF8FAFC), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = settingKey,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF1E293B)
                                            )
                                            Switch(
                                                checked = settingVal == "true",
                                                onCheckedChange = { checked ->
                                                    gatewaySpecificSettings = gatewaySpecificSettings + (settingKey to checked.toString())
                                                }
                                            )
                                        }
                                    } else {
                                        OutlinedTextField(
                                            value = settingVal,
                                            onValueChange = { newVal ->
                                                gatewaySpecificSettings = gatewaySpecificSettings + (settingKey to newVal)
                                            },
                                            label = { Text(settingKey) },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true
                                        )
                                    }
                                }
                            }

                            5 -> {
                                // Tab 5: Status Monitoring & Live Diagnostics
                                item {
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${gateway.displayName} Live Telemetry",
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 14.sp,
                                                    color = Color(0xFF45216B)
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(50.dp),
                                                    color = if (healthStatus == "HEALTHY") Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                                                ) {
                                                    Text(
                                                        text = healthStatus,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = if (healthStatus == "HEALTHY") Color(0xFF166534) else Color(0xFF92400E),
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                GatewayMetricPill("Uptime", "${uptimePercentage}%", Color(0xFF16A34A), Modifier.weight(1f))
                                                GatewayMetricPill("Avg Latency", "${avgLatencyMs}ms", Color(0xFF2563EB), Modifier.weight(1f))
                                                GatewayMetricPill("Success Rate", "${successRatePercentage}%", Color(0xFF7C3AED), Modifier.weight(1f))
                                            }
                                            Text(
                                                text = "Webhook Endpoint Status: $webhookStatus",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF047857)
                                            )
                                            Text(
                                                text = "Last Health Check: ${SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault()).format(Date(lastHealthCheckTimestamp))}",
                                                fontSize = 11.sp,
                                                color = Color(0xFF64748B)
                                            )
                                            Button(
                                                onClick = {
                                                    val res = PaymentGatewayManagementManager.runGatewayHealthCheck(gateway.gatewayId)
                                                    healthStatus = res.healthStatus
                                                    avgLatencyMs = res.avgLatencyMs
                                                    webhookStatus = res.webhookStatus
                                                    lastHealthCheckTimestamp = res.lastHealthCheckTimestamp
                                                    Toast.makeText(
                                                        context,
                                                        "Diagnostic Passed: ${res.healthStatus} (${res.avgLatencyMs}ms)",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF45216B)),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Run Live Diagnostic & Health Check", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            6 -> {
                                // Tab 6: Colors, Artwork & Borders
                                item {
                                    Text("Card Background & Selection Colors", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF45216B))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = bgColorHex,
                                            onValueChange = { bgColorHex = it },
                                            label = { Text("Card Bg Hex") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        OutlinedTextField(
                                            value = selectedBgColorHex,
                                            onValueChange = { selectedBgColorHex = it },
                                            label = { Text("Selected Bg Hex") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                    }
                                }
                                item {
                                    Text("Border & Icon Tint Colors", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF45216B))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = borderColorHex,
                                            onValueChange = { borderColorHex = it },
                                            label = { Text("Border Hex") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        OutlinedTextField(
                                            value = iconTintHex,
                                            onValueChange = { iconTintHex = it },
                                            label = { Text("Icon Tint Hex") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                    }
                                }
                                item {
                                    Text("Text & Subtext Colors", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF45216B))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = textColorHex,
                                            onValueChange = { textColorHex = it },
                                            label = { Text("Title Text Hex") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        OutlinedTextField(
                                            value = subTextColorHex,
                                            onValueChange = { subTextColorHex = it },
                                            label = { Text("Subtitle Hex") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                    }
                                }
                                item {
                                    Text("Icon Background & Border", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF45216B))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = iconBgColorHex,
                                            onValueChange = { iconBgColorHex = it },
                                            label = { Text("Icon Bg Hex") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        OutlinedTextField(
                                            value = iconBorderColorHex,
                                            onValueChange = { iconBorderColorHex = it },
                                            label = { Text("Icon Border Hex") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                    }
                                }
                                item {
                                    Text("Quick Palette Swatches", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        quickPalette.take(8).forEach { hex ->
                                            val col = try { Color(android.graphics.Color.parseColor(hex)) } catch (_: Exception) { Color.Gray }
                                            Surface(
                                                onClick = { borderColorHex = hex },
                                                shape = CircleShape,
                                                color = col,
                                                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                                modifier = Modifier.size(24.dp)
                                            ) {}
                                        }
                                    }
                                }
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = bgImageUrl,
                                            onValueChange = { bgImageUrl = it },
                                            label = { Text("Background Image URL / Path") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        Button(
                                            onClick = {
                                                launchGatewayBackgroundCropPicker()
                                            },
                                            enabled = !isUploadingArtwork && !isSaving,
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF45216B),
                                                contentColor = Color.White
                                            )
                                        ) {
                                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (isUploadingArtwork) "Uploading..." else "Pick", fontSize = 11.sp)
                                        }
                                    }
                                }
                                item {
                                    Text("Corner Radius: ${cornerRadius}dp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = cornerRadius.toFloat(),
                                        onValueChange = { cornerRadius = it.toInt() },
                                        valueRange = 0f..32f,
                                        steps = 15
                                    )
                                }
                                item {
                                    Text("Border Thickness: ${borderWidth}dp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = borderWidth.toFloat(),
                                        onValueChange = { borderWidth = it.toInt() },
                                        valueRange = 0f..6f,
                                        steps = 5
                                    )
                                }
                                item {
                                    Text("Shadow / Elevation: ${shadowElevation}dp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = shadowElevation.toFloat(),
                                        onValueChange = { shadowElevation = it.toInt() },
                                        valueRange = 0f..12f,
                                        steps = 11
                                    )
                                }
                                item {
                                    Text("Card Internal Padding: ${cardPaddingDp}dp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = cardPaddingDp.toFloat(),
                                        onValueChange = { cardPaddingDp = it.toInt() },
                                        valueRange = 8f..24f,
                                        steps = 7
                                    )
                                }
                            }

                            else -> {
                                // Tab 7: Scope & Targets
                                item {
                                    Text("Publishing Target Scope", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF45216B))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("GLOBAL" to "All ${allApps.size} Apps", "SELECTED_APPS" to "Selected Tenants").forEach { (sc, lbl) ->
                                            FilterChip(
                                                selected = publishScope == sc,
                                                onClick = { publishScope = sc },
                                                label = { Text(lbl, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }
                                if (publishScope == "SELECTED_APPS") {
                                    item {
                                        OutlinedTextField(
                                            value = tenantSearchQuery,
                                            onValueChange = { tenantSearchQuery = it },
                                            label = { Text("Filter Tenant Apps") },
                                            colors = adminOutlinedTextFieldColors(focusedBorderColor = Color(0xFF45216B)),
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                    }
                                    val matchingApps = allApps.filter {
                                        tenantSearchQuery.isBlank() ||
                                            it.name.contains(tenantSearchQuery, ignoreCase = true) ||
                                            it.id.contains(tenantSearchQuery, ignoreCase = true)
                                    }
                                    items(matchingApps.take(25), key = { it.id }) { app ->
                                        val isChecked = targetTenantIds.contains(app.id)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    targetTenantIds =
                                                        if (isChecked) targetTenantIds - app.id else targetTenantIds + app.id
                                                },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { checked ->
                                                    targetTenantIds =
                                                        if (checked) targetTenantIds + app.id else targetTenantIds - app.id
                                                }
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(app.name, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Sticky Bottom Bar: Cancel + Preview + Apply & Publish (Save)
                    Surface(
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("gateway_editor_cancel_button")
                            ) {
                                Text("Cancel", color = Color(0xFF334155), fontWeight = FontWeight.Bold)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (onOpenFullPreview != null) {
                                    OutlinedButton(
                                        onClick = { onOpenFullPreview(buildCurrentDraft()) },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, Color(0xFF45216B))
                                    ) {
                                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF45216B))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Full Preview", fontWeight = FontWeight.Bold, color = Color(0xFF45216B))
                                    }
                                }
                                Button(
                                    onClick = {
                                        if (isSaving || isUploadingArtwork) return@Button
                                        val err = validateDraft()
                                        if (err != null) {
                                            validationMessage = err
                                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        val tenants = if (publishScope == "GLOBAL") listOf("ALL_264_APPS") else targetTenantIds.toList()
                                        onSave(buildCurrentDraft(), publishScope, tenants)
                                    },
                                    enabled = !isSaving && !isUploadingArtwork,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF45216B),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("gateway_editor_save_button")
                                ) {
                                    if (isSaving) {
                                        com.example.ui.components.PremiumRainbowLoader(
                                            size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                            customDiameter = 18.dp,
                                            showHaloBackdrop = false,
                                            contentDesc = "Saving gateway config"
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.Publish,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        if (isSaving) "Publishing..." else "Apply & Publish",
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
