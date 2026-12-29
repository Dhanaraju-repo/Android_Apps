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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.repository.GooglePlayBillingAdminRepository
import com.example.repository.GooglePlayBillingAppAdminModel
import com.example.repository.GooglePlayBillingAuditSummary
import com.example.util.GooglePlayPlanConfiguration
import kotlinx.coroutines.launch

private val BillingGreen = Color(0xFF047857)
private val BillingAmber = Color(0xFFB45309)
private val BillingRed = Color(0xFFB91C1C)
private val BillingSurface = Color(0xFFFFFBF4)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminGooglePlayBillingTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<GooglePlayBillingAppAdminModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshRevision by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedAppId by remember { mutableStateOf<String?>(null) }
    var editorPlans by remember { mutableStateOf<List<GooglePlayPlanConfiguration>>(emptyList()) }
    var showEditor by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var operationError by remember { mutableStateOf<String?>(null) }
    var operationMessage by remember { mutableStateOf<String?>(null) }
    var confirmPublish by remember { mutableStateOf(false) }
    var confirmUnpublish by remember { mutableStateOf(false) }

    LaunchedEffect(refreshRevision) {
        isLoading = true
        loadError = null
        GooglePlayBillingAdminRepository.loadApps(context)
            .onSuccess { loaded ->
                apps = loaded
                if (selectedAppId != null) {
                    val refreshedApp = loaded.firstOrNull { it.appId == selectedAppId }
                    if (refreshedApp == null) {
                        selectedAppId = null
                    } else if (showEditor) {
                        editorPlans = refreshedApp.plans
                    }
                }
            }
            .onFailure { error ->
                loadError = error.message ?: "Unable to load Google Play billing settings."
            }
        isLoading = false
    }

    val summary = remember(apps) { GooglePlayBillingAdminRepository.summarize(apps) }
    val selectedApp = apps.firstOrNull { it.appId == selectedAppId }
    val filteredApps = remember(apps, searchQuery) {
        val query = searchQuery.trim().lowercase()
        if (query.isBlank()) apps else apps.filter {
            it.appId.lowercase().contains(query) ||
                it.appName.lowercase().contains(query) ||
                it.packageName.lowercase().contains(query)
        }
    }
    val editedApp = selectedApp?.copy(plans = editorPlans)
    val draftErrors = editedApp?.let(GooglePlayBillingAdminRepository::validateDraft).orEmpty()
    val publishErrors = editedApp?.let(GooglePlayBillingAdminRepository::validateForPublish).orEmpty()
    val canExportBuildConfig = editedApp?.let { app ->
        app.isPublished && app.plans.all {
            it.productIdVerified &&
                it.basePlanIdVerified &&
                (it.offerId.isBlank() || it.offerIdVerified)
        }
    } == true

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
                    refreshRevision++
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
                    refreshRevision++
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
                    refreshRevision++
                }
                .onFailure { error ->
                    operationError = error.message ?: "Unable to unpublish this billing configuration."
                }
            isSaving = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Google Play Billing", fontWeight = FontWeight.Bold)
                        Text(
                            "Super Admin • 264 apps × 4 prepaid plans • India Only (INR)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
            )
            if (isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PublishedStatus(selectedApp.isPublished, selectedApp.publishedVersion)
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
                Text(
                    "Enter identifiers exactly as shown in Play Console. Blank Offer ID means the base-plan offer only.",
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
        colors = CardDefaults.cardColors(containerColor = BillingSurface),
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
            containerColor = if (selected) Color(0xFFF0FDF4) else Color.White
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
    onEnabledChange: (Boolean) -> Unit
) {
    val statusColor = when (plan.configurationStatus) {
        "VERIFIED AGAINST PLAY CONSOLE" -> BillingGreen
        "CONFIGURED" -> BillingAmber
        else -> BillingRed
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF9FAFB)),
        border = BorderStroke(1.dp, Color(0xFFE5E7EB))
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
                        "${plan.planId} • ${if (plan.priceInr > 0) "₹${plan.priceInr}" else "Price unset"}",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        listOfNotNull(
                            plan.pricingTier.takeIf { it.isNotBlank() },
                            plan.billingPeriod.takeIf { it.isNotBlank() },
                            "${plan.planType} • No Auto-Renew • ${plan.countryAvailability}/${plan.currency}"
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                androidx.compose.material3.Switch(
                    checked = plan.enabled,
                    onCheckedChange = onEnabledChange
                )
            }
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (plan.productIdReference.isNotBlank() || plan.basePlanIdReference.isNotBlank()) {
                Text(
                    "CSV Ref — Product: ${plan.productIdReference.ifBlank { "—" }} | Base Plan: ${plan.basePlanIdReference.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "Note: Enabling visibility does not bypass Play Console verification.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = plan.productId,
                onValueChange = onProductIdChange,
                modifier = Modifier.fillMaxWidth().testTag("billing_product_${plan.planId}"),
                label = { Text("Google Play Product ID") },
                supportingText = { IdentifierStatus(plan.productId, plan.productIdVerified) },
                singleLine = true
            )
            OutlinedTextField(
                value = plan.basePlanId,
                onValueChange = onBasePlanIdChange,
                modifier = Modifier.fillMaxWidth().testTag("billing_base_plan_${plan.planId}"),
                label = { Text("Base Plan ID") },
                supportingText = { IdentifierStatus(plan.basePlanId, plan.basePlanIdVerified) },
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
                singleLine = true
            )
        }
    }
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
