package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.CurrentAffairsAuditLog
import com.example.model.MonthlyCurrentAffairsModel
import com.example.util.CurrentAffairsDepartmentEngine
import com.example.util.FirebaseSyncManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun AdminCaDashboardSection(
    onSelectDepartmentTab: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeAppId by SampleData.currentActiveAppId

    val editions = SampleData.monthlyCurrentAffairsState.filter {
        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL")
    }
    val articles = SampleData.currentAffairsState.filter {
        it.appId == activeAppId || it.mappedAppIds.contains(activeAppId) || it.mappedAppIds.contains("ALL")
    }

    var remoteAuditLogs by remember(activeAppId) { mutableStateOf<List<CurrentAffairsAuditLog>>(emptyList()) }
    LaunchedEffect(activeAppId) {
        try {
            FirebaseSyncManager.observeCurrentAffairsAuditLogs(activeAppId, limit = 40L).collect { logs ->
                remoteAuditLogs = logs
            }
        } catch (_: Exception) {
        }
    }

    val mergedAuditLogs = remember(remoteAuditLogs, SampleData.currentAffairsAuditLogsState.size) {
        (remoteAuditLogs + SampleData.currentAffairsAuditLogsState.filter { it.appId == activeAppId })
            .distinctBy { it.id }
            .sortedByDescending { it.timestamp }
            .take(25)
    }

    var showCreateEditionDialog by remember { mutableStateOf(false) }
    var newMonth by remember { mutableStateOf("December") }
    var newYear by remember { mutableStateOf("2026") }
    var newTitle by remember { mutableStateOf("") }
    var isSavingEdition by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    var isSeedingSamples by remember { mutableStateOf(false) }
    var lifecycleBusyId by remember { mutableStateOf<String?>(null) }
    var editingEdition by remember { mutableStateOf<MonthlyCurrentAffairsModel?>(null) }
    var editMonth by remember { mutableStateOf("") }
    var editYear by remember { mutableStateOf("") }
    var editTitle by remember { mutableStateOf("") }
    var editOrder by remember { mutableStateOf("0") }
    var pendingDeleteEdition by remember { mutableStateOf<MonthlyCurrentAffairsModel?>(null) }

    val publishedArticles = articles.count { !it.isExternalArticle && !it.isArchived && it.status.equals("PUBLISHED", true) }
    val draftArticles = articles.count { !it.isExternalArticle && !it.isArchived && it.status.equals("DRAFT", true) }
    val scheduledArticles = articles.count { !it.isExternalArticle && !it.isArchived && it.status.equals("SCHEDULED", true) }
    val archivedArticles = articles.count { !it.isExternalArticle && (it.isArchived || it.status.equals("ARCHIVED", true)) }
    val publishedExternalArticles = articles.count { it.isExternalArticle && !it.isArchived && it.status.equals("PUBLISHED", true) }
    val totalExternalArticles = articles.count { it.isExternalArticle }
    val totalPosters = editions.sumOf { it.posters.size }
    val publishedMagazines = editions.count { it.magazine?.hasContent() == true && it.magazine.status.equals("PUBLISHED", true) }
    val publishedPdfs = editions.count { it.pdfUrl.isNotBlank() && it.pdfStatus.equals("PUBLISHED", true) }
    val totalFacts = editions.sumOf { CurrentAffairsDepartmentEngine.resolveFactsForEdition(it, onlyPublishedForUsers = false).size }
    val totalMcqSets = editions.sumOf { it.sets.size }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_ca_dashboard_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Department Summary Banner
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFAF3E6)),
            border = BorderStroke(1.2.dp, Color(0xFFE0D1B8))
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Current Affairs Operations Overview",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "App Tenant: $activeAppId • Cloud-confirmed publishing",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    Button(
                        onClick = {
                            newTitle = "$newMonth $newYear Current Affairs"
                            saveError = null
                            showCreateEditionDialog = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier.testTag("admin_ca_new_edition_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Month", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // KPI Grid (2 rows × 3 cards + External Articles tile)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminCaKpiTile("Published Articles", "$publishedArticles", Icons.Default.Article, Color(0xFF059669), Color(0xFFECFDF5), Modifier.weight(1f)) { onSelectDepartmentTab(2) }
                    AdminCaKpiTile("External Links", "$publishedExternalArticles / $totalExternalArticles", Icons.Default.Public, Color(0xFF3730A3), Color(0xFFEEF2FF), Modifier.weight(1f)) { onSelectDepartmentTab(3) }
                    AdminCaKpiTile("Drafts / Sched", "$draftArticles / $scheduledArticles", Icons.Default.EditNote, Color(0xFFD97706), Color(0xFFFFFBEB), Modifier.weight(1f)) { onSelectDepartmentTab(2) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminCaKpiTile("Posters / Mags", "$totalPosters / $publishedMagazines", Icons.Default.AutoStories, Color(0xFF0284C7), Color(0xFFF0F9FF), Modifier.weight(1f)) { onSelectDepartmentTab(1) }
                    AdminCaKpiTile("Monthly PDFs", "$publishedPdfs", Icons.Default.PictureAsPdf, Color(0xFFBE185D), Color(0xFFFDF2F8), Modifier.weight(1f)) { onSelectDepartmentTab(6) }
                    AdminCaKpiTile("MCQs / Facts", "$totalMcqSets / $totalFacts", Icons.Default.Quiz, Color(0xFF4338CA), Color(0xFFEEF2FF), Modifier.weight(1f)) { onSelectDepartmentTab(5) }
                }

                // Unpublished Sample Content Pack Card (Strictly Draft/Unpublished until Verified by Admin)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF7ED),
                    border = BorderStroke(1.dp, Color(0xFFFDBA74)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Science, contentDescription = null, tint = Color(0xFFC2410C), modifier = Modifier.size(18.dp))
                            Text(
                                text = "APPSC Group-2 Sample Content Pack (Unpublished Drafts)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF9A3412)
                            )
                        }
                        Text(
                            text = "Seeds 2 complete test months (Posters, Magazines, Multi-Category Articles, Facts, 10-Q MCQ Sets with explanations & Monthly PDFs) strictly as UNPUBLISHED DRAFTS. Users cannot see them until you verify and publish.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF7C2D12),
                            lineHeight = 16.sp
                        )
                        OutlinedButton(
                            enabled = !isSeedingSamples,
                            onClick = {
                                isSeedingSamples = true
                                scope.launch {
                                    val res = CurrentAffairsDepartmentEngine.seedUnpublishedSamplePackConfirmed(activeAppId)
                                    isSeedingSamples = false
                                    if (res.isSuccess) {
                                        val (edCount, artCount) = res.getOrThrow()
                                        Toast.makeText(
                                            context,
                                            "Loaded $edCount unpublished sample months & $artCount draft articles. Verify before publishing.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            res.exceptionOrNull()?.message ?: "Failed to load sample pack.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, Color(0xFFEA580C)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_ca_load_sample_pack_button")
                        ) {
                            if (isSeedingSamples) {
                                com.example.ui.components.PremiumRainbowLoader(
                                    size = com.example.ui.components.RainbowLoaderSize.SMALL,
                                    customDiameter = 18.dp,
                                    showHaloBackdrop = false,
                                    contentDesc = "Syncing unpublished samples"
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Syncing Unpublished Samples...", fontSize = 12.sp, color = Color(0xFFC2410C))
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, tint = Color(0xFFC2410C), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Load Unpublished Sample Pack", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC2410C))
                            }
                        }
                    }
                }
            }
        }

        // Monthly Content Status Matrix
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF2EEFC)),
            border = BorderStroke(1.2.dp, Color(0xFFD5C8F2))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text(
                    text = "Monthly Editions (${editions.size} • Newest First)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                if (editions.isEmpty()) {
                    Text(
                        text = "No monthly editions created yet. Tap 'New Month' or load the Unpublished Sample Pack above.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF64748B)
                    )
                } else {
                    CurrentAffairsDepartmentEngine.sortEditionsNewestFirst(editions)
                        .forEach { ed ->
                            val monthArticles = articles.filter {
                                it.month.equals(ed.month, true) && it.year == ed.year
                            }
                            val monthArticlesCount = monthArticles.count { !it.isArchived }
                            val factsCount = CurrentAffairsDepartmentEngine.resolveFactsForEdition(ed, onlyPublishedForUsers = false).size
                            val isBusy = lifecycleBusyId == ed.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (ed.isSampleContent && !ed.isActive) Color(0xFFFFFBEB) else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    1.dp,
                                    if (ed.isSampleContent && !ed.isActive) Color(0xFFFCD34D) else Color(0xFFE2E8F0)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_ca_edition_card_${ed.id}")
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${ed.month} ${ed.year}",
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF0F172A)
                                            )
                                            if (ed.title.isNotBlank()) {
                                                Text(
                                                    text = ed.title,
                                                    fontSize = 11.5.sp,
                                                    color = Color(0xFF64748B),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (ed.isSampleContent) {
                                                AdminCaStatusPill(
                                                    text = if (ed.isActive && !ed.isArchived) "SAMPLE" else "SAMPLE DRAFT",
                                                    color = Color(0xFFC2410C)
                                                )
                                            }
                                            AdminCaStatusPill(
                                                text = if (ed.isArchived) "ARCHIVED" else if (ed.isActive) "LIVE" else "UNPUBLISHED",
                                                color = if (ed.isArchived) Color(0xFF64748B) else if (ed.isActive) Color(0xFF059669) else Color(0xFFD97706)
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AdminCaMiniBadge("Posters: ${ed.posters.size}", ed.posters.isNotEmpty())
                                        AdminCaMiniBadge("Mag: ${if (ed.magazine?.hasContent() == true) "Yes" else "No"}", ed.magazine?.hasContent() == true)
                                        AdminCaMiniBadge("PDF: ${if (ed.pdfUrl.isNotBlank()) "Yes" else "No"}", ed.pdfUrl.isNotBlank())
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AdminCaMiniBadge("Articles: $monthArticlesCount", monthArticlesCount > 0)
                                        AdminCaMiniBadge("Facts: $factsCount", factsCount > 0)
                                        AdminCaMiniBadge("MCQs: ${ed.sets.size} sets", ed.sets.isNotEmpty())
                                    }
                                    // Lifecycle Management Controls: Publish / Unpublish / Edit / Archive / Delete
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!ed.isActive || ed.isArchived) {
                                            Button(
                                                enabled = !isBusy,
                                                onClick = {
                                                    lifecycleBusyId = ed.id
                                                    scope.launch {
                                                        val res = CurrentAffairsDepartmentEngine.updateMonthlyEditionBundleLifecycleConfirmed(
                                                            edition = ed,
                                                            monthArticles = monthArticles,
                                                            publish = true,
                                                            archive = false
                                                        )
                                                        lifecycleBusyId = null
                                                        Toast.makeText(
                                                            context,
                                                            if (res.isSuccess) "${ed.month} ${ed.year} verified & published live." else "Publish failed.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("admin_ca_publish_edition_${ed.id}")
                                            ) {
                                                Text(
                                                    text = if (ed.isSampleContent) "Verify & Publish" else "Publish",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        } else {
                                            OutlinedButton(
                                                enabled = !isBusy,
                                                onClick = {
                                                    lifecycleBusyId = ed.id
                                                    scope.launch {
                                                        val res = CurrentAffairsDepartmentEngine.updateMonthlyEditionBundleLifecycleConfirmed(
                                                            edition = ed,
                                                            monthArticles = monthArticles,
                                                            publish = false,
                                                            archive = false
                                                        )
                                                        lifecycleBusyId = null
                                                        Toast.makeText(
                                                            context,
                                                            if (res.isSuccess) "${ed.month} ${ed.year} unpublished (Draft)." else "Update failed.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text("Unpublish", fontSize = 11.5.sp, color = Color(0xFFD97706))
                                            }
                                        }

                                        TextButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                editingEdition = ed
                                                editMonth = ed.month
                                                editYear = ed.year
                                                editTitle = ed.title
                                                editOrder = ed.displayOrder.toString()
                                            }
                                        ) { Text("Edit", fontSize = 11.5.sp) }

                                        if (!ed.isArchived) {
                                            TextButton(
                                                enabled = !isBusy,
                                                onClick = {
                                                    lifecycleBusyId = ed.id
                                                    scope.launch {
                                                        val res = CurrentAffairsDepartmentEngine.updateMonthlyEditionBundleLifecycleConfirmed(
                                                            edition = ed,
                                                            monthArticles = monthArticles,
                                                            publish = false,
                                                            archive = true
                                                        )
                                                        lifecycleBusyId = null
                                                        Toast.makeText(
                                                            context,
                                                            if (res.isSuccess) "${ed.month} ${ed.year} archived." else "Archive failed.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            ) { Text("Archive", fontSize = 11.5.sp, color = Color(0xFF475569)) }
                                        }

                                        TextButton(
                                            enabled = !isBusy,
                                            onClick = { pendingDeleteEdition = ed }
                                        ) { Text("Delete", fontSize = 11.5.sp, color = Color(0xFFDC2626)) }
                                    }
                                }
                            }
                        }
                }
            }
        }

        // Activity & Audit Log Feed
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(18.dp))
                    Text(
                        text = "Recent Publishing & Audit Activity",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                }
                if (mergedAuditLogs.isEmpty()) {
                    Text(
                        text = "Admin actions (uploads, publishes, edits, restores, deletes) are logged here in real time.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF64748B)
                    )
                } else {
                    val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.US) }
                    mergedAuditLogs.take(12).forEach { log ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF8FAFC))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .padding(top = 6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF059669))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${log.action.replace('_', ' ')} • ${log.targetTitle}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (log.details.isNotBlank()) {
                                    Text(
                                        text = log.details,
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF475569),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${log.actorEmail} • ${if (log.timestamp > 0L) fmt.format(Date(log.timestamp)) else "Just now"}",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateEditionDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSavingEdition) showCreateEditionDialog = false },
            title = { Text("Create Monthly Edition", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newMonth,
                        onValueChange = { newMonth = it },
                        label = { Text("Month (e.g., October)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newYear,
                        onValueChange = { newYear = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Year (e.g., 2026)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Edition Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (saveError != null) {
                        Text(saveError!!, fontSize = 12.sp, color = Color(0xFFDC2626))
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSavingEdition,
                    onClick = {
                        val m = newMonth.trim()
                        val y = newYear.trim()
                        if (m.isBlank() || y.length != 4) {
                            saveError = "Enter a valid month name and 4-digit year."
                            return@Button
                        }
                        val dup = editions.any { it.month.equals(m, true) && it.year == y }
                        if (dup) {
                            saveError = "An edition for $m $y already exists."
                            return@Button
                        }
                        isSavingEdition = true
                        saveError = null
                        val model = MonthlyCurrentAffairsModel(
                            id = "ca-${m.lowercase()}-$y-${UUID.randomUUID().toString().take(6)}",
                            appId = activeAppId,
                            mappedAppIds = listOf(activeAppId),
                            month = m,
                            year = y,
                            title = newTitle.trim().ifBlank { "$m $y Current Affairs" },
                            isActive = true
                        )
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                edition = model,
                                auditAction = "CREATE_EDITION",
                                targetType = "EDITION",
                                details = "Initialized $m $y monthly container"
                            )
                            isSavingEdition = false
                            if (res.isSuccess) {
                                showCreateEditionDialog = false
                                Toast.makeText(context, "$m $y edition saved to cloud.", Toast.LENGTH_SHORT).show()
                            } else {
                                saveError = res.exceptionOrNull()?.message ?: "Cloud save failed. Please retry."
                            }
                        }
                    }
                ) {
                    if (isSavingEdition) {
                        com.example.ui.components.PremiumRainbowLoader(
                            size = com.example.ui.components.RainbowLoaderSize.SMALL,
                            customDiameter = 18.dp,
                            showHaloBackdrop = false,
                            contentDesc = "Creating edition"
                        )
                    } else {
                        Text("Create & Sync")
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !isSavingEdition, onClick = { showCreateEditionDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Edit Monthly Edition Dialog
    if (editingEdition != null) {
        val target = editingEdition!!
        AlertDialog(
            onDismissRequest = { if (!isSavingEdition) editingEdition = null },
            title = { Text("Edit Monthly Edition", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editMonth,
                        onValueChange = { editMonth = it },
                        label = { Text("Month") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editYear,
                        onValueChange = { editYear = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Year") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Edition Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editOrder,
                        onValueChange = { editOrder = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Display Order Tie-Breaker") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSavingEdition,
                    onClick = {
                        val m = editMonth.trim()
                        val y = editYear.trim()
                        if (m.isBlank() || y.length != 4) return@Button
                        isSavingEdition = true
                        val updated = target.copy(
                            month = m,
                            year = y,
                            title = editTitle.trim().ifBlank { "$m $y Current Affairs" },
                            displayOrder = editOrder.toIntOrNull() ?: 0
                        )
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.saveMonthlyEditionConfirmed(
                                edition = updated,
                                auditAction = "EDIT_EDITION",
                                targetType = "EDITION",
                                details = "Updated ${updated.month} ${updated.year}"
                            )
                            isSavingEdition = false
                            if (res.isSuccess) {
                                editingEdition = null
                                Toast.makeText(context, "Edition updated & synced.", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Cloud update failed.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) { Text("Save Changes") }
            },
            dismissButton = {
                TextButton(enabled = !isSavingEdition, onClick = { editingEdition = null }) { Text("Cancel") }
            }
        )
    }

    // Delete Monthly Edition Confirmation Dialog
    if (pendingDeleteEdition != null) {
        val target = pendingDeleteEdition!!
        AlertDialog(
            onDismissRequest = { pendingDeleteEdition = null },
            title = { Text("Delete Monthly Edition", fontWeight = FontWeight.Bold) },
            text = { Text("Permanently remove ${target.month} ${target.year} and its nested posters, magazine, facts, MCQs, and PDF metadata from Firestore?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    onClick = {
                        pendingDeleteEdition = null
                        scope.launch {
                            val res = CurrentAffairsDepartmentEngine.deleteMonthlyEditionConfirmed(target)
                            Toast.makeText(
                                context,
                                if (res.isSuccess) "${target.month} ${target.year} deleted from cloud." else "Delete failed.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEdition = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminCaKpiTile(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A))
            Text(label, fontSize = 10.5.sp, color = Color(0xFF475569), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun AdminCaStatusPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun AdminCaMiniBadge(label: String, ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (ok) Color(0xFFECFDF5) else Color(0xFFF1F5F9)
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (ok) Color(0xFF047857) else Color(0xFF64748B),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}
