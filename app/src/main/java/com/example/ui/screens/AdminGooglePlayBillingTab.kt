package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.Unpublished
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.repository.GooglePlayBillingAdminRepository
import com.example.repository.GooglePlayBillingAppAdminModel
import com.example.repository.GooglePlayBillingAuditSummary
import com.example.util.GooglePlayPlanConfiguration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val BillingGreen = Color(0xFF047857)
private val BillingAmber = Color(0xFFB45309)
private val BillingRed = Color(0xFFB91C1C)
private val BillingSurface = Color(0xFFFFFBF4)
private val BillingMuted = Color(0xFF5F6C80)
@Composable
private fun billingFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color(0xFF263247),
    unfocusedTextColor = Color(0xFF263247),
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedLabelColor = Color(0xFF475569),
    unfocusedLabelColor = Color(0xFF64748B)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminGooglePlayBillingTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var apps by remember { mutableStateOf(GooglePlayBillingAdminRepository.getCachedApps().orEmpty()) }
    var isLoading by remember { mutableStateOf(apps.isEmpty()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loadGeneration by remember { mutableStateOf(0) }
    var refreshRevision by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var selectedAppId by remember { mutableStateOf<String?>(null) }
    var editorPlans by remember { mutableStateOf<List<GooglePlayPlanConfiguration>>(emptyList()) }
    var editorDirty by remember { mutableStateOf(false) }
    var editingPlanId by remember(selectedAppId) { mutableStateOf<String?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var operationError by remember { mutableStateOf<String?>(null) }
    var operationMessage by remember { mutableStateOf<String?>(null) }
    var confirmPublish by remember { mutableStateOf(false) }
    var confirmUnpublish by remember { mutableStateOf(false) }

    LaunchedEffect(refreshRevision) {
        val requestId = ++loadGeneration
        val force = refreshRevision > 0
        if (apps.isEmpty()) {
            isLoading = true
        } else {
            isRefreshing = true
        }
        loadError = null
        GooglePlayBillingAdminRepository.loadApps(context, forceRefresh = force)
            .onSuccess { loaded ->
                if (requestId != loadGeneration) return@onSuccess
                apps = loaded
                val activeId = selectedAppId
                if (activeId != null) {
                    val refreshedApp = loaded.firstOrNull { it.appId == activeId }
                    if (refreshedApp == null) {
                        selectedAppId = null
                        editorPlans = emptyList()
                        editorDirty = false
                        showEditor = false
                    } else if (showEditor && !editorDirty) {
                        editorPlans = refreshedApp.plans
                    }
                }
            }
            .onFailure { error ->
                if (requestId != loadGeneration) return@onFailure
                loadError = error.message ?: "Unable to load Google Play billing settings."
            }
        if (requestId == loadGeneration) {
            isLoading = false
            isRefreshing = false
        }
    }

    suspend fun refreshSelectedAppOnly(targetAppId: String) {
        isRefreshing = true
        GooglePlayBillingAdminRepository.refreshSingleApp(context, targetAppId)
            .onSuccess { updated ->
                apps = apps.map { existing ->
                    if (existing.appId == updated.appId) updated else existing
                }
                if (selectedAppId == updated.appId) {
                    editorPlans = updated.plans
                    editorDirty = false
                }
            }
            .onFailure { error ->
                operationError = error.message ?: "Saved, but failed to refresh '${targetAppId}'."
            }
        isRefreshing = false
    }

    val summary = remember(apps) { GooglePlayBillingAdminRepository.summarize(apps) }
    val selectedApp = remember(apps, selectedAppId) {
        selectedAppId?.let { id -> apps.firstOrNull { it.appId == id } }
    }
    val filteredApps = remember(apps, searchQuery, statusFilter) {
        val query = searchQuery.trim().lowercase()
        apps.filter { app ->
            val matchesQuery = query.isBlank() ||
                app.appId.lowercase().contains(query) ||
                app.appName.lowercase().contains(query) ||
                app.packageName.lowercase().contains(query)
            val matchesStatus = when (statusFilter) {
                "CONFIGURED" -> app.plans.any { it.configurationStatus == "CONFIGURED" || it.configurationStatus == "VERIFIED AGAINST PLAY CONSOLE" }
                "NOT_CONFIGURED" -> app.plans.any { it.configurationStatus == "NOT_CONFIGURED" }
                "PUBLISHED" -> app.isPublished
                "ACTIVE_DRAFT" -> app.plans.any { it.enabled }
                else -> true
            }
            matchesQuery && matchesStatus
        }
    }
    val editedApp = remember(selectedApp, editorPlans) {
        selectedApp?.copy(plans = editorPlans)
    }
    val draftErrors = remember(editedApp) {
        editedApp?.let(GooglePlayBillingAdminRepository::validateDraft).orEmpty()
    }
    val publishErrors = remember(editedApp) {
        editedApp?.let(GooglePlayBillingAdminRepository::validateForPublish).orEmpty()
    }
    val canExportBuildConfig = remember(editedApp) {
        editedApp?.let { app ->
            app.isPublished && app.plans.all {
                it.productIdVerified &&
                    it.basePlanIdVerified &&
                    (it.offerId.isBlank() || it.offerIdVerified)
            }
        } == true
    }

    fun copyBuildConfig() {
        val app = editedApp ?: return
        GooglePlayBillingAdminRepository.exportVerifiedBuildConfig(app)
            .onSuccess { config ->
                clipboard.setText(AnnotatedString(config))
                operationMessage =
                    "Verified app-scoped build config copied. Supply it as GOOGLE_PLAY_BILLING_CONFIG_JSON for this app's build."
                operationError = null
            }
            .onFailure { error ->
                operationError = error.message ?: "Unable to export the verified build configuration."
            }
    }

    fun updatePlan(planId: String, transform: (GooglePlayPlanConfiguration) -> GooglePlayPlanConfiguration) {
        editorDirty = true
        editorPlans = editorPlans.map { plan ->
            if (plan.planId == planId) transform(plan) else plan
        }
    }

    fun saveDraft() {
        val app = editedApp ?: return
        if (draftErrors.isNotEmpty() || isSaving) return
        scope.launch {
            isSaving = true
            operationError = null
            operationMessage = null
            GooglePlayBillingAdminRepository.saveDraft(context, app)
                .onSuccess { hadPublishedConfig ->
                    operationMessage = if (hadPublishedConfig) {
                        "Draft saved. The previously published configuration remains active."
                    } else {
                        "Draft saved. Purchases remain disabled until Play Console verification and publish."
                    }
                    refreshSelectedAppOnly(app.appId)
                }
                .onFailure { error ->
                    operationError = error.message ?: "Unable to save the billing draft."
                }
            isSaving = false
        }
    }

    fun publishConfig() {
        val app = editedApp ?: return
        confirmPublish = false
        if (publishErrors.isNotEmpty() || isSaving) return
        scope.launch {
            isSaving = true
            operationError = null
            operationMessage = null
            GooglePlayBillingAdminRepository.publish(context, app)
                .onSuccess {
                    operationMessage =
                        "Play Console verified all configured Products, Base Plans and Offers. Billing is published for ${app.appName}."
                    refreshSelectedAppOnly(app.appId)
                }
                .onFailure { error ->
                    operationError = error.message
                        ?: "Play Console could not verify the billing configuration. Nothing was published."
                }
            isSaving = false
        }
    }

    fun unpublishConfig() {
        val app = selectedApp ?: return
        confirmUnpublish = false
        if (isSaving) return
        scope.launch {
            isSaving = true
            operationError = null
            operationMessage = null
            GooglePlayBillingAdminRepository.unpublish(context, app)
                .onSuccess {
                    operationMessage =
                        "New Google Play purchases are disabled for ${app.appName}. Existing subscriptions remain managed by Google Play."
                    refreshSelectedAppOnly(app.appId)
                }
                .onFailure { error ->
                    operationError = error.message ?: "Unable to unpublish this billing configuration."
                }
            isSaving = false
        }
    }

    Scaffold(
        containerColor = Color(0xFFFFFCF8),
        contentColor = Color(0xFF263247),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFFFFFCF8),
                    titleContentColor = Color(0xFF263247),
                    navigationIconContentColor = Color(0xFF263247)
                ),
                title = {
                    Column {
                        Text("Google Play Billing", fontWeight = FontWeight.Bold)
                        Text(
                            "Super Admin • 264 apps × 4 prepaid plans • India Only (INR)",
                            style = MaterialTheme.typography.labelSmall,
                            color = BillingMuted
                        )
                    }
                },
                navigationIcon = {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Default.Shop,
                        contentDescription = null,
                        tint = BillingGreen,
                        modifier = Modifier.padding(horizontal = 12.dp).size(24.dp)
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AuditSummaryCard(summary)
            operationMessage?.let { StatusBanner(it, BillingGreen) }
            operationError?.let { StatusBanner(it, BillingRed) }
            loadError?.let { StatusBanner(it, BillingRed) }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("google_play_billing_app_search"),
                label = { Text("Find an app by name, app ID, or package") },
                leadingIcon = {
                    androidx.compose.material3.Icon(Icons.Default.Search, contentDescription = null)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = billingFieldColors()
            )
            val filterChips = remember(apps.size) {
                listOf(
                    "ALL" to "All (${apps.size})",
                    "CONFIGURED" to "Has Configured",
                    "NOT_CONFIGURED" to "Needs Play IDs",
                    "PUBLISHED" to "Published",
                    "ACTIVE_DRAFT" to "Active Draft"
                )
            }
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filterChips, key = { it.first }) { (key, label) ->
                    val active = statusFilter == key
                    Surface(
                        onClick = { statusFilter = key },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) Color(0xFFDBEAFE) else Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, if (active) Color(0xFF3B82F6) else Color(0xFFE2E8F0))
                    ) {
                        Text(
                            text = label,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color(0xFF1E3A8A) else Color(0xFF475569)
                        )
                    }
                }
            }
            if (isRefreshing) {
                androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp)
                )
            }
            if (isLoading && apps.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredApps, key = { it.appId }) { app ->
                        BillingAppAuditRow(
                            app = app,
                            selected = selectedAppId == app.appId,
                            onClick = {
                                selectedAppId = app.appId
                                editorPlans = app.plans
                                editorDirty = false
                                editingPlanId = null
                                operationError = null
                                operationMessage = null
                                showEditor = true
                            }
                        )
                    }
                }
            }
        }
    }

    if (showEditor && selectedApp != null) {
        ModalBottomSheet(
            containerColor = Color(0xFFFFFCF8),
            onDismissRequest = {
                if (!isSaving) showEditor = false
            },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(selectedApp.appName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(selectedApp.appId, style = MaterialTheme.typography.bodySmall)
                Text(
                    selectedApp.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = BillingMuted
                )
                PublishedStatus(selectedApp.isPublished, selectedApp.publishedVersion)
                TextButton(
                    onClick = {
                        showEditor = false
                        editingPlanId = null
                    },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("google_play_billing_back_to_apps")
                ) {
                    Text("Back to all applications")
                }
                operationMessage?.let { StatusBanner(it, BillingGreen) }
                operationError?.let { StatusBanner(it, BillingRed) }
                OutlinedButton(
                    onClick = ::copyBuildConfig,
                    enabled = !isSaving && canExportBuildConfig,
                    modifier = Modifier.fillMaxWidth().testTag("google_play_billing_export_build_config")
                ) {
                    androidx.compose.material3.Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Copy verified build config")
                }
                HorizontalDivider()
                TextButton(
                    onClick = {
                        val nextPlan = editorPlans.firstOrNull { !it.enabled }?.planId
                            ?: editorPlans.firstOrNull {
                                it.productId.isBlank() || it.basePlanId.isBlank()
                            }?.planId
                        if (nextPlan != null) {
                            editingPlanId = nextPlan
                        } else {
                            operationMessage =
                                "All four supported duration plans are already configured for this application."
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("google_play_billing_add_plan")
                ) {
                    Text("Add / configure a supported duration")
                }
                Text(
                    "Catalog prices and plan presentation save to this app's Firestore configuration. " +
                        "Google Play prices must also match Play Console; this panel does not change Console pricing. " +
                        "Blank Offer ID uses the base plan.",
                    style = MaterialTheme.typography.bodySmall
                )
                editorPlans.forEach { plan ->
                    BillingPlanEditor(
                        plan = plan,
                        onProductIdChange = { value ->
                            updatePlan(plan.planId) {
                                it.copy(
                                    productId = value,
                                    productIdVerified = it.productIdVerified && value.trim() == it.productId
                                )
                            }
                        },
                        onBasePlanIdChange = { value ->
                            updatePlan(plan.planId) {
                                it.copy(
                                    basePlanId = value,
                                    basePlanIdVerified = it.basePlanIdVerified && value.trim() == it.basePlanId
                                )
                            }
                        },
                        onOfferIdChange = { value ->
                            updatePlan(plan.planId) {
                                it.copy(
                                    offerId = value,
                                    offerIdVerified = it.offerIdVerified && value.trim() == it.offerId
                                )
                            }
                        },
                        onEnabledChange = { enabled ->
                            updatePlan(plan.planId) {
                                it.copy(enabled = enabled)
                            }
                        },
                        isEditing = editingPlanId == plan.planId,
                        publishedEnabled = plan.publishedEnabled,
                        isSaving = isSaving,
                        onEdit = {
                            editingPlanId = if (editingPlanId == plan.planId) null else plan.planId
                        },
                        onPriceChange = { value ->
                            updatePlan(plan.planId) {
                                it.copy(priceInr = value.toIntOrNull() ?: 0)
                            }
                        },
                        onDescriptionChange = { value ->
                            updatePlan(plan.planId) { it.copy(description = value) }
                        },
                        onPromotionalLabelChange = { value ->
                            updatePlan(plan.planId) { it.copy(promotionalLabel = value) }
                        },
                        onDisplayOrderChange = { value ->
                            updatePlan(plan.planId) {
                                it.copy(displayOrder = value.toIntOrNull() ?: 0)
                            }
                        }
                    )
                }
                if (draftErrors.isNotEmpty()) {
                    ValidationPanel("Draft validation", draftErrors)
                }
                if (publishErrors.isNotEmpty()) {
                    ValidationPanel("Publish requirements", publishErrors)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = ::saveDraft,
                        enabled = !isSaving && draftErrors.isEmpty(),
                        modifier = Modifier.weight(1f).testTag("google_play_billing_save_draft")
                    ) {
                        Text("Save draft")
                    }
                    Button(
                        onClick = { confirmPublish = true },
                        enabled = !isSaving && publishErrors.isEmpty(),
                        modifier = Modifier.weight(1f).testTag("google_play_billing_publish")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Verify & publish")
                    }
                }
                if (selectedApp.isPublished) {
                    OutlinedButton(
                        onClick = { confirmUnpublish = true },
                        enabled = !isSaving,
                        modifier = Modifier.fillMaxWidth().testTag("google_play_billing_unpublish")
                    ) {
                        androidx.compose.material3.Icon(
                            Icons.Default.Unpublished,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Disable new purchases")
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (confirmPublish && selectedApp != null) {
        AlertDialog(
            onDismissRequest = { confirmPublish = false },
            title = { Text("Verify and publish billing?") },
            text = {
                Text(
                    "The server will check every Product ID, Base Plan ID, and configured Offer ID against Google Play Console for ${selectedApp.packageName}. Only a successful verification publishes the config and enables new purchases for this app."
                )
            },
            confirmButton = {
                Button(onClick = ::publishConfig) { Text("Verify & publish") }
            },
            dismissButton = {
                TextButton(onClick = { confirmPublish = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmUnpublish && selectedApp != null) {
        AlertDialog(
            onDismissRequest = { confirmUnpublish = false },
            title = { Text("Disable new purchases?") },
            text = {
                Text(
                    "This disables new checkouts for ${selectedApp.appName}. Existing Google Play subscriptions will continue to synchronize and will not be revoked."
                )
            },
            confirmButton = {
                Button(onClick = ::unpublishConfig) { Text("Disable billing") }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnpublish = false }) { Text("Keep published") }
            }
        )
    }
}

@Composable
private fun AuditSummaryCard(summary: GooglePlayBillingAuditSummary) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = BillingSurface,
            contentColor = Color(0xFF263247)
        ),
        border = BorderStroke(1.dp, Color(0xFFE9DCC8))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(
                    Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = BillingGreen,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${summary.appCount} apps • ${summary.planCount} plans",
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                "Status: ${summary.verifiedStatusCount} Play-verified • " +
                    "${summary.configuredStatusCount} configured • ${summary.notConfiguredStatusCount} not configured",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                "Product IDs: ${summary.verifiedProductCount} Console-verified • " +
                    "${summary.unverifiedProductCount} configured but unverified • ${summary.missingProductCount} missing",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Base Plan IDs: ${summary.verifiedBasePlanCount} Console-verified • " +
                    "${summary.unverifiedBasePlanCount} configured but unverified • ${summary.missingBasePlanCount} missing",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun BillingAppAuditRow(
    app: GooglePlayBillingAppAdminModel,
    selected: Boolean,
    onClick: () -> Unit
) {
    val configuredProducts = app.plans.count { it.productId.isConfiguredIdentifier() }
    val configuredBasePlans = app.plans.count { it.basePlanId.isConfiguredIdentifier() }
    val verifiedProducts = app.plans.count { it.productIdVerified }
    val verifiedBasePlans = app.plans.count { it.basePlanIdVerified }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .testTag("google_play_billing_app_${app.appId}"),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) Color(0xFFF0FDF4) else Color.White,
            contentColor = Color(0xFF263247)
        ),
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) BillingGreen else Color(0xFFE5E7EB)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            androidx.compose.material3.Icon(
                if (app.isPublished) Icons.Default.CheckCircle else Icons.Default.Lock,
                contentDescription = null,
                tint = if (app.isPublished) BillingGreen else BillingAmber
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(app.appName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    app.appId,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Products $verifiedProducts verified / $configuredProducts configured • " +
                        "Base plans $verifiedBasePlans verified / $configuredBasePlans configured",
                    style = MaterialTheme.typography.labelSmall,
                    color = BillingMuted
                )
            }
            Text(
                if (app.isPublished) "Published" else "Not published",
                style = MaterialTheme.typography.labelSmall,
                color = if (app.isPublished) BillingGreen else BillingAmber
            )
        }
    }
}

@Composable
private fun BillingPlanEditor(
    plan: GooglePlayPlanConfiguration,
    onProductIdChange: (String) -> Unit,
    onBasePlanIdChange: (String) -> Unit,
    onOfferIdChange: (String) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    isEditing: Boolean,
    publishedEnabled: Boolean,
    isSaving: Boolean,
    onEdit: () -> Unit,
    onPriceChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onPromotionalLabelChange: (String) -> Unit,
    onDisplayOrderChange: (String) -> Unit
) {
    val statusColor = when (plan.configurationStatus) {
        "VERIFIED AGAINST PLAY CONSOLE" -> BillingGreen
        "CONFIGURED" -> BillingAmber
        else -> BillingRed
    }
    val durationColors = when (plan.planId) {
        "1_month" -> Color(0xFFE0F2FE) to Color(0xFF7DD3FC) // Soft Sky Blue
        "3_months" -> Color(0xFFEDE9FE) to Color(0xFFC4B5FD) // Soft Lavender
        "6_months" -> Color(0xFFD1FAE5) to Color(0xFF6EE7B7) // Soft Mint Green
        else -> Color(0xFFFFEDD5) to Color(0xFFFDBA74) // Soft Peach
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = durationColors.first,
            contentColor = Color(0xFF263247)
        ),
        border = BorderStroke(1.dp, durationColors.second)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${planDurationLabel(plan.planId)} • ${if (plan.priceInr > 0) "₹${plan.priceInr}" else "Price unset"}",
                        fontWeight = FontWeight.Bold
                    )
                    if (plan.promotionalLabel.isNotBlank()) {
                        Text(
                            plan.promotionalLabel,
                            color = BillingGreen,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        listOfNotNull(
                            plan.pricingTier.takeIf { it.isNotBlank() },
                            plan.billingPeriod.takeIf { it.isNotBlank() },
                            "${plan.planType} • No Auto-Renew • ${plan.countryAvailability}/${plan.currency}"
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = BillingMuted
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "Live: ${if (publishedEnabled) "Active" else "Inactive"}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        "Draft: ${if (plan.enabled) "Active" else "Inactive"}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    androidx.compose.material3.Switch(
                        checked = plan.enabled,
                        onCheckedChange = onEnabledChange,
                        enabled = !isSaving
                    )
                }
            }
            Text(
                plan.description.ifBlank { "No plan description" },
                style = MaterialTheme.typography.bodySmall,
                color = BillingMuted
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = statusColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        plan.configurationStatus.replace("_", " "),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        color = statusColor,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (plan.consoleAction.isNotBlank()) {
                    Text(
                        plan.consoleAction,
                        style = MaterialTheme.typography.labelSmall,
                        color = BillingMuted
                    )
                }
            }
            Text(
                "Duration: ${plan.durationDays} days • Display order: ${plan.displayOrder}",
                style = MaterialTheme.typography.labelSmall,
                color = BillingMuted
            )
            Text(
                "Last updated: " + plan.updatedAtMillis.takeIf { it > 0L }?.let {
                    SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(it))
                }.orEmpty().ifBlank { "No saved change recorded" },
                style = MaterialTheme.typography.labelSmall,
                color = BillingMuted
            )
            Text(
                "Product ID: ${plan.productId.ifBlank { "Not configured" }}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Base Plan ID: ${plan.basePlanId.ifBlank { "Not configured" }}",
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(
                onClick = onEdit,
                enabled = !isSaving,
                modifier = Modifier.testTag("billing_edit_${plan.planId}")
            ) {
                Text(if (isEditing) "Done editing" else "Edit plan")
            }
            if (plan.productIdReference.isNotBlank() || plan.basePlanIdReference.isNotBlank()) {
                Text(
                    "CSV Ref — Product: ${plan.productIdReference.ifBlank { "—" }} | Base Plan: ${plan.basePlanIdReference.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = BillingMuted
                )
            }
            if (isEditing) {
                Text(
                    "Edits save only to this application. Enabling visibility does not bypass Play Console verification.",
                    style = MaterialTheme.typography.labelSmall,
                    color = BillingMuted
                )
                OutlinedTextField(
                    value = plan.priceInr.takeIf { it > 0 }?.toString().orEmpty(),
                    onValueChange = onPriceChange,
                    modifier = Modifier.fillMaxWidth().testTag("billing_price_${plan.planId}"),
                    label = { Text("Price (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = billingFieldColors(),
                    enabled = !isSaving,
                    singleLine = true
                )
                OutlinedTextField(
                    value = plan.description,
                    onValueChange = onDescriptionChange,
                    modifier = Modifier.fillMaxWidth().testTag("billing_description_${plan.planId}"),
                    label = { Text("Plan description") },
                    colors = billingFieldColors(),
                    enabled = !isSaving,
                    minLines = 2,
                    maxLines = 4
                )
                OutlinedTextField(
                    value = plan.promotionalLabel,
                    onValueChange = onPromotionalLabelChange,
                    modifier = Modifier.fillMaxWidth().testTag("billing_promo_${plan.planId}"),
                    label = { Text("Promotional label") },
                    colors = billingFieldColors(),
                    enabled = !isSaving,
                    singleLine = true
                )
                OutlinedTextField(
                    value = plan.displayOrder.takeIf { it > 0 }?.toString().orEmpty(),
                    onValueChange = onDisplayOrderChange,
                    modifier = Modifier.fillMaxWidth().testTag("billing_order_${plan.planId}"),
                    label = { Text("Display order") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = billingFieldColors(),
                    enabled = !isSaving,
                    singleLine = true
                )
                OutlinedTextField(
                    value = plan.productId,
                    onValueChange = onProductIdChange,
                    modifier = Modifier.fillMaxWidth().testTag("billing_product_${plan.planId}"),
                    label = { Text("Google Play Product ID") },
                    supportingText = { IdentifierStatus(plan.productId, plan.productIdVerified) },
                    colors = billingFieldColors(),
                    enabled = !isSaving,
                    singleLine = true
                )
                OutlinedTextField(
                    value = plan.basePlanId,
                    onValueChange = onBasePlanIdChange,
                    modifier = Modifier.fillMaxWidth().testTag("billing_base_plan_${plan.planId}"),
                    label = { Text("Base Plan ID") },
                    supportingText = { IdentifierStatus(plan.basePlanId, plan.basePlanIdVerified) },
                    colors = billingFieldColors(),
                    enabled = !isSaving,
                    singleLine = true
                )
                OutlinedTextField(
                    value = plan.offerId,
                    onValueChange = onOfferIdChange,
                    modifier = Modifier.fillMaxWidth().testTag("billing_offer_${plan.planId}"),
                    label = { Text("Offer ID (optional)") },
                    supportingText = {
                        if (plan.offerId.isBlank()) {
                            Text("No specific offer selected; checkout will use the base plan.")
                        } else {
                            IdentifierStatus(plan.offerId, plan.offerIdVerified)
                        }
                    },
                    colors = billingFieldColors(),
                    enabled = !isSaving,
                    singleLine = true
                )
            }
        }
    }
}

private fun planDurationLabel(planId: String): String = when (planId) {
    "1_month" -> "1 Month"
    "3_months" -> "3 Months"
    "6_months" -> "6 Months"
    "12_months" -> "12 Months"
    else -> planId
}

@Composable
private fun IdentifierStatus(value: String, verified: Boolean) {
    val configured = value.isConfiguredIdentifier()
    val label = when {
        verified -> "Verified against Google Play Console"
        configured -> "Configured, not yet Console-verified"
        else -> "Missing"
    }
    val color = when {
        verified -> BillingGreen
        configured -> BillingAmber
        else -> BillingRed
    }
    Text(label, color = color)
}

@Composable
private fun ValidationPanel(title: String, errors: List<String>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF1F2)),
        border = BorderStroke(1.dp, Color(0xFFFECACA))
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Text(title, color = BillingRed, fontWeight = FontWeight.Bold)
            errors.take(8).forEach { error ->
                Text("• $error", color = BillingRed, style = MaterialTheme.typography.bodySmall)
            }
            if (errors.size > 8) Text("+ ${errors.size - 8} more", color = BillingRed)
        }
    }
}

@Composable
private fun StatusBanner(message: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(message, modifier = Modifier.padding(10.dp), color = color, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PublishedStatus(isPublished: Boolean, version: Int) {
    Surface(
        color = if (isPublished) Color(0xFFECFDF5) else Color(0xFFFFFBEB),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isPublished) Color(0xFF86EFAC) else Color(0xFFFCD34D))
    ) {
        Text(
            if (isPublished) "Published and server-verified • version $version" else "Unpublished • new purchases are blocked",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            color = if (isPublished) BillingGreen else BillingAmber,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun String.isConfiguredIdentifier(): Boolean =
    isNotBlank() && !(startsWith("<") && endsWith(">"))
