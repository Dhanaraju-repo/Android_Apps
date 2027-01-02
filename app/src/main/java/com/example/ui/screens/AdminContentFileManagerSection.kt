package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SampleData
import com.example.model.ContentAuditLogEntry
import com.example.model.ContentFileCategoryTab
import com.example.model.ContentFileRecord
import com.example.model.ContentSubscriptionAccess
import com.example.model.ManagedContentAssetType
import com.example.model.SynchronizedDeletionMode
import com.example.model.SynchronizedDeletionPlan
import com.example.util.AdminContentLifecycleService
import com.example.util.AdminSessionManager
import com.example.util.ContentFileRegistryEngine
import com.example.util.ContentStatisticsEngine
import com.example.util.PdfUploadMetricsCalculator
import com.example.util.SharedContentReferenceManager
import com.example.util.UniversalCurrentAffairsManager
import com.example.util.UploadDestinationTarget
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Centralized Content & Translation File Manager with:
 * - Structured folders: Exam App / Subject / Unit / Topic and Current Affairs / Year / Month
 * - Separate categories: All, Original Files, Translated Files, Approved, Rejected, Failed
 * - Deduplicated once-per-file translation statistics
 * - Shared Content Reference reuse across Exam Apps (hash + syllabus/topic match)
 * - Independent app-wise Visibility, Approval, and Subscription Access controls
 * - Reference-safe synchronized deletion & Audit Log inspector
 */
@Composable
fun AdminContentFileManagerSection(
    selectedAppId: String = "ALL"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        SharedContentReferenceManager.initialize(context)
    }

    var filterAppId by remember(selectedAppId) { mutableStateOf(selectedAppId.ifBlank { "ALL" }) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryTab by remember { mutableStateOf(ContentFileCategoryTab.ALL) }
    var selectedTypeFilter by remember { mutableStateOf<ManagedContentAssetType?>(null) }
    var hierarchyMode by remember { mutableIntStateOf(0) } // 0 = All, 1 = Syllabus, 2 = Current Affairs

    var previewFile by remember { mutableStateOf<ContentFileRecord?>(null) }
    var editingFile by remember { mutableStateOf<ContentFileRecord?>(null) }
    var reopeningUrlTarget by remember { mutableStateOf<UrlReviewTarget?>(null) }
    var reopeningCaMcqEdition by remember { mutableStateOf<com.example.model.MonthlyCurrentAffairsModel?>(null) }
    var reopeningCaExternalArticle by remember { mutableStateOf<com.example.model.CurrentAffair?>(null) }
    var editTitleInput by remember { mutableStateOf("") }
    var editPublishedFlag by remember { mutableStateOf(true) }
    var reuseSourceFile by remember { mutableStateOf<ContentFileRecord?>(null) }
    var showAuditLogDialog by remember { mutableStateOf(false) }
    var pendingDeletePlan by remember { mutableStateOf<SynchronizedDeletionPlan?>(null) }
    var isDeleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var lastSyncMessage by remember { mutableStateOf<String?>(null) }

    val revision = ContentFileRegistryEngine.registryRevision.intValue
    val activeQSig = SampleData.activeQuestionSignature()
    val auditLogs by SharedContentReferenceManager.auditLogsState.collectAsState()
    val sharedAssets by SharedContentReferenceManager.sharedAssetsState.collectAsState()
    val translatedArtifacts by SharedContentReferenceManager.translatedArtifactsState.collectAsState()

    val allRecords = remember(
        filterAppId,
        revision,
        activeQSig,
        SampleData.pdfDocumentsState.size,
        SampleData.webUrlContentsState.size,
        SampleData.currentAffairsState.size,
        UniversalCurrentAffairsManager.currentAffairsWebUrlsState.size,
        sharedAssets.size,
        translatedArtifacts.size
    ) {
        ContentFileRegistryEngine.buildCategoryFileIndex(filterAppId)
    }

    val categoryFilteredRecords = remember(allRecords, selectedCategoryTab) {
        ContentFileRegistryEngine.filterByCategoryTab(allRecords, selectedCategoryTab)
    }

    val filteredRecords = remember(categoryFilteredRecords, searchQuery, selectedTypeFilter, hierarchyMode) {
        val q = searchQuery.trim()
        categoryFilteredRecords.filter { rec ->
            val matchScope = when (hierarchyMode) {
                1 -> !rec.category.isCurrentAffairs
                2 -> rec.category.isCurrentAffairs
                else -> true
            }
            val matchType = selectedTypeFilter == null || rec.assetType == selectedTypeFilter
            val matchQuery = q.isBlank() ||
                rec.title.contains(q, ignoreCase = true) ||
                rec.fileName.contains(q, ignoreCase = true) ||
                rec.fileId.contains(q, ignoreCase = true) ||
                rec.contentHash.contains(q, ignoreCase = true) ||
                rec.sharedContentId.contains(q, ignoreCase = true) ||
                rec.category.folderPath.contains(q, ignoreCase = true) ||
                rec.sourceUrl.contains(q, ignoreCase = true)
            matchScope && matchType && matchQuery
        }
    }

    // Strictly once per source file
    val oncePerFileTotals = remember(filteredRecords) {
        ContentFileRegistryEngine.computeDeduplicatedAggregateStats(filteredRecords)
    }

    val groupedByFolder = remember(filteredRecords, selectedCategoryTab) {
        filteredRecords.groupBy { rec ->
            when (selectedCategoryTab) {
                ContentFileCategoryTab.TRANSLATED_FILES -> {
                    rec.translatedDerivatives.firstOrNull()?.folderPath
                        ?.ifBlank { rec.category.translatedFolderPath(rec.targetSecondaryLanguageCode) }
                        ?: rec.category.translatedFolderPath(rec.targetSecondaryLanguageCode)
                }
                ContentFileCategoryTab.ORIGINAL_FILES -> {
                    rec.originalFolderPath.ifBlank { rec.category.originalFolderPath }
                }
                else -> rec.category.folderPath
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_content_file_manager"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Deduplicated Once-Per-File Translation Stats Summary Banner (Pastel Lavender)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFEDE9FE),
            border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.FolderCopy,
                            contentDescription = "Centralized File Manager",
                            tint = Color(0xFF4338CA),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Centralized Content & Translation Manager",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFF312E81)
                            )
                            Text(
                                text = "${filteredRecords.distinctBy { it.fileId }.size} active files • Permanently deleted items excluded",
                                fontSize = 11.sp,
                                color = Color(0xFF4338CA)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (!isRefreshing) {
                                    isRefreshing = true
                                    scope.launch {
                                        val msg = try {
                                            AdminContentLifecycleService.syncActiveContentAndCleanup(filterAppId)
                                        } catch (error: Exception) {
                                            "Refresh warning: ${error.message ?: "Could not sync active files."}"
                                        }
                                        lastSyncMessage = msg
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        isRefreshing = false
                                    }
                                }
                            },
                            enabled = !isRefreshing,
                            modifier = Modifier.testTag("file_manager_refresh_button")
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Refresh active files",
                                tint = Color(0xFF4338CA),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        TextButton(
                            onClick = { showAuditLogDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("view_audit_logs_button")
                        ) {
                            Icon(Icons.Default.History, contentDescription = "View audit logs", modifier = Modifier.size(16.dp), tint = Color(0xFF4338CA))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Audit (${auditLogs.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4338CA))
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FileStatPill("Translated", oncePerFileTotals.successfullyTranslated, Color(0xFFECFDF5), Color(0xFF047857))
                    FileStatPill("Approved MCQs", oncePerFileTotals.approvedMcqs, Color(0xFFE0F2FE), Color(0xFF0369A1))
                    FileStatPill("Pending", oncePerFileTotals.pending, Color(0xFFFFF3EB), Color(0xFFB45309))
                    FileStatPill("Failed", oncePerFileTotals.failed, Color(0xFFFFECEF), Color(0xFFBE123C))
                    FileStatPill("Rejected", oncePerFileTotals.rejected, Color(0xFFF3F0FF), Color(0xFF6D28D9))
                }
            }
        }

        lastSyncMessage?.let { msg ->
            val isWarningOrError = msg.contains("warning", ignoreCase = true) ||
                msg.contains("error", ignoreCase = true) ||
                msg.contains("failed", ignoreCase = true)
            val bgColor = if (isWarningOrError) Color(0xFFFFF7ED) else Color(0xFFECFDF5)
            val borderColor = if (isWarningOrError) Color(0xFFFDBA74) else Color(0xFF6EE7B7)
            val accentColor = if (isWarningOrError) Color(0xFFC2410C) else Color(0xFF059669)
            val textColor = if (isWarningOrError) Color(0xFF9A3412) else Color(0xFF065F46)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = bgColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (isWarningOrError) Icons.Default.Warning else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(msg, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = textColor, modifier = Modifier.weight(1f))
                }
            }
        }

        // Category Tabs + Search + Filters Card (Pastel Ice Blue)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFF6F9FC),
            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Separate Category Tabs: All, Original Files, Translated Files, Approved, Rejected, Failed
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ContentFileCategoryTab.entries.forEach { tab ->
                        val count = ContentFileRegistryEngine.filterByCategoryTab(allRecords, tab).size
                        FilterChip(
                            selected = selectedCategoryTab == tab,
                            onClick = { selectedCategoryTab = tab },
                            label = {
                                Text(
                                    text = "${tab.label} ($count)",
                                    maxLines = 1,
                                    softWrap = false,
                                    fontSize = 11.sp
                                )
                            },
                            modifier = Modifier.testTag("category_tab_${tab.code}")
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search file ID, hash, URL, Subject / Year / Month...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search files") },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("file_manager_search_input")
                )

                // Exam App Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = filterAppId.equals("ALL", ignoreCase = true),
                        onClick = { filterAppId = "ALL" },
                        label = { Text("All Apps", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                    )
                    SampleData.appsListState.forEach { app ->
                        FilterChip(
                            selected = filterAppId.equals(app.id, ignoreCase = true),
                            onClick = { filterAppId = app.id },
                            label = { Text(app.name, maxLines = 1, softWrap = false, fontSize = 11.sp) }
                        )
                    }
                }

                // Hierarchy + Asset Type Filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to "All Folders", 1 to "Syllabus Hierarchy", 2 to "Current Affairs (Month)").forEach { (mode, label) ->
                        FilterChip(
                            selected = hierarchyMode == mode,
                            onClick = { hierarchyMode = mode },
                            label = { Text(label, maxLines = 1, softWrap = false, fontSize = 11.sp) }
                        )
                    }
                    FilterChip(
                        selected = selectedTypeFilter == null,
                        onClick = { selectedTypeFilter = null },
                        label = { Text("All Types", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                    )
                    ManagedContentAssetType.entries.forEach { assetType ->
                        FilterChip(
                            selected = selectedTypeFilter == assetType,
                            onClick = { selectedTypeFilter = if (selectedTypeFilter == assetType) null else assetType },
                            label = { Text(assetType.label, maxLines = 1, softWrap = false, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        if (groupedByFolder.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF3F0FF),
                border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color(0xFF6D28D9), modifier = Modifier.size(28.dp))
                    Text("No matching files in ${selectedCategoryTab.label}", fontWeight = FontWeight.Bold, color = Color(0xFF312E81), fontSize = 13.sp)
                    Text("Switch category tabs or upload new JSON, PDF, or URL content.", fontSize = 11.5.sp, color = Color(0xFF475569))
                }
            }
        } else {
            groupedByFolder.forEach { (folderPath, files) ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF6F9FC),
                    border = BorderStroke(1.dp, Color(0xFFDCE7F3)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Folder, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = folderPath,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color(0xFF0F172A),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFE0F2FE)) {
                                Text(
                                    text = "${files.size} file(s)",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0369A1),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        files.forEach { record ->
                            ContentFileItemCard(
                                record = record,
                                activeCategoryTab = selectedCategoryTab,
                                onPreview = {
                                    when (record.assetType) {
                                        ManagedContentAssetType.SYLLABUS_URL -> {
                                            val urlId = record.linkedUrlId.ifBlank { record.fileId.removePrefix("file_url_") }
                                            val existingDoc = SampleData.webUrlContentsState.firstOrNull { it.id == urlId }
                                            if (existingDoc != null) {
                                                reopeningUrlTarget = UrlReviewTarget.WebUrl(existingDoc, isUniversalCa = false)
                                            } else {
                                                previewFile = record
                                            }
                                        }
                                        ManagedContentAssetType.CA_EXTERNAL_URL -> {
                                            val urlId = record.linkedUrlId.ifBlank { record.fileId.removePrefix("file_ca_url_") }
                                            val existingDoc = UniversalCurrentAffairsManager.currentAffairsWebUrlsState.firstOrNull { it.id == urlId }
                                            if (existingDoc != null) {
                                                reopeningUrlTarget = UrlReviewTarget.WebUrl(existingDoc, isUniversalCa = true)
                                            } else {
                                                previewFile = record
                                            }
                                        }
                                        ManagedContentAssetType.CA_ARTICLE -> {
                                            val artId = record.linkedArticleId.ifBlank { record.fileId.removePrefix("file_ca_") }
                                            val existingArt = SampleData.currentAffairsState.firstOrNull { it.id == artId }
                                            if (existingArt != null) {
                                                reopeningCaExternalArticle = existingArt
                                            } else {
                                                previewFile = record
                                            }
                                        }
                                        ManagedContentAssetType.CA_MCQ_COMPILATION -> {
                                            val edId = record.fileId.removePrefix("file_ca_mcq_")
                                            val existingEd = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == edId }
                                            if (existingEd != null) {
                                                reopeningCaMcqEdition = existingEd
                                            } else {
                                                previewFile = record
                                            }
                                        }
                                        else -> previewFile = record
                                    }
                                },
                                onEdit = {
                                    when (record.assetType) {
                                        ManagedContentAssetType.SYLLABUS_URL -> {
                                            val urlId = record.linkedUrlId.ifBlank { record.fileId.removePrefix("file_url_") }
                                            val existingDoc = SampleData.webUrlContentsState.firstOrNull { it.id == urlId }
                                            if (existingDoc != null) {
                                                reopeningUrlTarget = UrlReviewTarget.WebUrl(existingDoc, isUniversalCa = false)
                                            } else {
                                                editingFile = record
                                                editTitleInput = record.title
                                                editPublishedFlag = record.publicationStatus.equals("PUBLISHED", ignoreCase = true)
                                            }
                                        }
                                        ManagedContentAssetType.CA_EXTERNAL_URL -> {
                                            val urlId = record.linkedUrlId.ifBlank { record.fileId.removePrefix("file_ca_url_") }
                                            val existingDoc = UniversalCurrentAffairsManager.currentAffairsWebUrlsState.firstOrNull { it.id == urlId }
                                            if (existingDoc != null) {
                                                reopeningUrlTarget = UrlReviewTarget.WebUrl(existingDoc, isUniversalCa = true)
                                            } else {
                                                editingFile = record
                                                editTitleInput = record.title
                                                editPublishedFlag = record.publicationStatus.equals("PUBLISHED", ignoreCase = true)
                                            }
                                        }
                                        ManagedContentAssetType.CA_ARTICLE -> {
                                            val artId = record.linkedArticleId.ifBlank { record.fileId.removePrefix("file_ca_") }
                                            val existingArt = SampleData.currentAffairsState.firstOrNull { it.id == artId }
                                            if (existingArt != null) {
                                                reopeningCaExternalArticle = existingArt
                                            } else {
                                                editingFile = record
                                                editTitleInput = record.title
                                                editPublishedFlag = record.publicationStatus.equals("PUBLISHED", ignoreCase = true)
                                            }
                                        }
                                        ManagedContentAssetType.CA_MCQ_COMPILATION -> {
                                            val edId = record.fileId.removePrefix("file_ca_mcq_")
                                            val existingEd = SampleData.monthlyCurrentAffairsState.firstOrNull { it.id == edId }
                                            if (existingEd != null) {
                                                reopeningCaMcqEdition = existingEd
                                            } else {
                                                editingFile = record
                                                editTitleInput = record.title
                                                editPublishedFlag = record.publicationStatus.equals("PUBLISHED", ignoreCase = true)
                                            }
                                        }
                                        else -> {
                                            editingFile = record
                                            editTitleInput = record.title
                                            editPublishedFlag = record.publicationStatus.equals("PUBLISHED", ignoreCase = true)
                                        }
                                    }
                                },
                                onReuseCrossApp = {
                                    if (AdminSessionManager.checkPermissionOrNotify(context, "Reuse Shared Content")) {
                                        reuseSourceFile = record
                                    }
                                },
                                onToggleVisibility = {
                                    if (AdminSessionManager.checkPermissionOrNotify(context, "Toggle App Visibility")) {
                                        SharedContentReferenceManager.setAppVisibility(
                                            context = context,
                                            record = record,
                                            visible = !record.isVisibleToStudents
                                        )
                                        lastSyncMessage = "Updated visibility for '${record.title}' in ${record.category.appId} (other apps unchanged)."
                                    }
                                },
                                onToggleApproval = {
                                    if (AdminSessionManager.checkPermissionOrNotify(context, "Toggle App Approval")) {
                                        SharedContentReferenceManager.setAppApproval(
                                            context = context,
                                            record = record,
                                            approved = !record.isApprovedForApp
                                        )
                                        lastSyncMessage = "Updated approval for '${record.title}' in ${record.category.appId} (other apps unchanged)."
                                    }
                                },
                                onCycleSubscriptionAccess = {
                                    if (AdminSessionManager.checkPermissionOrNotify(context, "Change Subscription Access")) {
                                        val nextAccess = when (record.subscriptionAccess) {
                                            ContentSubscriptionAccess.INHERIT_SUBJECT -> ContentSubscriptionAccess.FREE
                                            ContentSubscriptionAccess.FREE -> ContentSubscriptionAccess.SUBSCRIPTION_REQUIRED
                                            ContentSubscriptionAccess.SUBSCRIPTION_REQUIRED -> ContentSubscriptionAccess.INHERIT_SUBJECT
                                        }
                                        SharedContentReferenceManager.setAppSubscriptionAccess(
                                            context = context,
                                            record = record,
                                            access = nextAccess
                                        )
                                        lastSyncMessage = "Set ${record.category.appId} access for '${record.title}' to ${nextAccess.label}."
                                    }
                                },
                                onDelete = {
                                    if (AdminSessionManager.checkPermissionOrNotify(context, "Delete Content File")) {
                                        pendingDeletePlan = ContentFileRegistryEngine.buildDeletionPlan(record)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // File Preview Dialog
    previewFile?.let { rec ->
        AlertDialog(
            onDismissRequest = { previewFile = null },
            containerColor = Color(0xFFF6F9FC),
            title = {
                Text(rec.title, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), fontSize = 15.sp)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Unique File ID: ${rec.fileId}", fontSize = 11.sp, color = Color(0xFF334155), fontWeight = FontWeight.SemiBold)
                    Text("Original Folder: ${rec.originalFolderPath.ifBlank { rec.category.originalFolderPath }}", fontSize = 11.sp, color = Color(0xFF475569))
                    if (rec.contentHash.isNotBlank()) {
                        Text("Content Hash (SHA-256): ${rec.contentHash.take(24)}...", fontSize = 10.5.sp, color = Color(0xFF475569))
                    }
                    if (rec.isSharedAcrossApps) {
                        Text(
                            "Shared Reference ID: ${rec.sharedContentId} • Referencing Apps: ${rec.referencedAppIds.joinToString(", ")}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0369A1)
                        )
                    }
                    Text(
                        "App Controls: Visible=${rec.isVisibleToStudents} • Approved=${rec.isApprovedForApp} • Access=${rec.subscriptionAccess.label}",
                        fontSize = 11.sp,
                        color = Color(0xFF334155)
                    )
                    if (rec.sourceUrl.isNotBlank()) {
                        Text("Source URL: ${rec.sourceUrl}", fontSize = 11.sp, color = Color(0xFF1D4ED8))
                    }
                    if (rec.sizeBytes > 0L) {
                        Text("Size: ${PdfUploadMetricsCalculator.formatByteSize(rec.sizeBytes)}", fontSize = 11.sp, color = Color(0xFF475569))
                    }
                    if (rec.translatedDerivatives.isNotEmpty()) {
                        HorizontalDivider(color = Color(0xFFE2E8F0))
                        Text("Stored Translated Files:", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF312E81))
                        rec.translatedDerivatives.forEach { deriv ->
                            Text(
                                text = "• ${deriv.translatedFileId} (${deriv.languageLabel}) -> ${deriv.status} (${deriv.translatedUnits}/${deriv.totalUnits})\n  Folder: ${deriv.folderPath}",
                                fontSize = 10.5.sp,
                                color = Color(0xFF334155)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (rec.sourceUrl.isNotBlank()) {
                    TextButton(onClick = { ContentStatisticsEngine.openExternalUrlSafely(context, rec.sourceUrl) }) {
                        Text("Open URL", maxLines = 1, softWrap = false)
                    }
                }
                TextButton(onClick = { previewFile = null }) {
                    Text("Close", maxLines = 1, softWrap = false)
                }
            }
        )
    }

    // Metadata Edit Dialog
    editingFile?.let { rec ->
        AlertDialog(
            onDismissRequest = { editingFile = null },
            containerColor = Color(0xFFF3F0FF),
            title = { Text("Edit File Metadata", fontWeight = FontWeight.Bold, color = Color(0xFF312E81)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editTitleInput,
                        onValueChange = { editTitleInput = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Published to Students", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0F172A))
                        Switch(checked = editPublishedFlag, onCheckedChange = { editPublishedFlag = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = ContentFileRegistryEngine.updateFileMetadata(
                            context = context,
                            record = rec,
                            updatedTitle = editTitleInput,
                            isPublished = editPublishedFlag
                        )
                        if (updated) {
                            Toast.makeText(context, "File metadata updated", Toast.LENGTH_SHORT).show()
                            editingFile = null
                        } else {
                            Toast.makeText(context, "Metadata edit is supported for URLs, PDFs, and CA Articles.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = editTitleInput.isNotBlank()
                ) {
                    Text("Save", maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingFile = null }) {
                    Text("Cancel", maxLines = 1, softWrap = false)
                }
            }
        )
    }

    // Shared Content Cross-App Reuse Dialog
    reuseSourceFile?.let { src ->
        val eligibleTargets: List<UploadDestinationTarget> = remember(src.fileId, revision) {
            SharedContentReferenceManager.getMatchingEligibleAppsForReuse(src)
        }
        AlertDialog(
            onDismissRequest = { reuseSourceFile = null },
            containerColor = Color(0xFFE0F2FE),
            title = {
                Text("Reuse Shared Content Reference", fontWeight = FontWeight.Bold, color = Color(0xFF0C4A6E), fontSize = 15.sp)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Links '${src.title}' via a shared reference without creating duplicate JSON or translation files. Only Exam Apps with matching Subject, Unit, and Topic are eligible.",
                        fontSize = 11.5.sp,
                        color = Color(0xFF0369A1)
                    )
                    if (eligibleTargets.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFBAE6FD)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No unlinked Exam Apps with a verified matching Subject/Unit/Topic were found for '${src.category.topicName.ifBlank { src.category.subjectName }}'.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF475569),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        eligibleTargets.forEach { target ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reuse_target_${target.appId}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(target.appName, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFF0F172A))
                                        Text(target.breadcrumb(), fontSize = 10.5.sp, color = Color(0xFF475569))
                                    }
                                    Button(
                                        onClick = {
                                            val reuseRes = SharedContentReferenceManager.reuseSharedContentForTargetApp(
                                                context = context,
                                                sourceRecord = src,
                                                target = target
                                            )
                                            if (reuseRes.isSuccess) {
                                                val asset = reuseRes.getOrThrow()
                                                lastSyncMessage = "Linked '${src.title}' to ${target.appName} via shared reference (${asset.appBindings.size} apps sharing 1 canonical file)."
                                                Toast.makeText(context, lastSyncMessage, Toast.LENGTH_SHORT).show()
                                                reuseSourceFile = null
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    reuseRes.exceptionOrNull()?.message ?: "Could not reuse content",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Link", fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reuseSourceFile = null }) {
                    Text("Close", maxLines = 1, softWrap = false)
                }
            }
        )
    }

    // Immutable Audit Log Inspector Dialog
    if (showAuditLogDialog) {
        val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale.US) }
        AlertDialog(
            onDismissRequest = { showAuditLogDialog = false },
            containerColor = Color(0xFFF6F9FC),
            title = {
                Text("Content & Translation Audit Logs (${auditLogs.size})", fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color(0xFF0F172A))
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (auditLogs.isEmpty()) {
                        Text("No audit events recorded yet.", fontSize = 12.sp, color = Color(0xFF64748B))
                    } else {
                        auditLogs.take(50).forEach { entry: ContentAuditLogEntry ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(entry.actionType, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = Color(0xFF3730A3))
                                        Text(dateFmt.format(Date(entry.timestamp)), fontSize = 10.sp, color = Color(0xFF64748B))
                                    }
                                    Text(entry.details, fontSize = 11.sp, color = Color(0xFF1E293B))
                                    if (entry.folderPath.isNotBlank()) {
                                        Text("Folder: ${entry.folderPath} • App: ${entry.appId}", fontSize = 10.sp, color = Color(0xFF64748B))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAuditLogDialog = false }) {
                    Text("Close", maxLines = 1, softWrap = false)
                }
            }
        )
    }

    // Permanent Deletion Dialog (with explicit scope confirmation for files shared across apps)
    pendingDeletePlan?.let { plan ->
        val isShared = plan.deletionMode == SynchronizedDeletionMode.DETACH_SHARED_REFERENCE

        fun executePermanentDelete(deleteSharedEverywhere: Boolean) {
            isDeleting = true
            deleteError = null
            scope.launch {
                try {
                    val (fileType, resourceId) = when (plan.targetFile.assetType) {
                        ManagedContentAssetType.JSON_PACKAGE -> "JSON" to
                            plan.targetFile.importBatchId.ifBlank {
                                throw IllegalStateException(
                                    "Missing importBatchId for '${plan.targetFile.title}'. Refresh active files and retry."
                                )
                            }
                        ManagedContentAssetType.PDF_DOCUMENT -> "PDF" to
                            plan.targetFile.linkedPdfId.ifBlank {
                                plan.targetFile.fileId.removePrefix("file_pdf_")
                            }
                        ManagedContentAssetType.SYLLABUS_URL -> "SYLLABUS_URL" to
                            plan.targetFile.linkedUrlId.ifBlank {
                                plan.targetFile.fileId.removePrefix("file_url_")
                            }
                        ManagedContentAssetType.CA_EXTERNAL_URL -> "CA_EXTERNAL_URL" to
                            plan.targetFile.linkedUrlId.ifBlank {
                                plan.targetFile.fileId.removePrefix("file_ca_url_")
                            }
                        ManagedContentAssetType.CA_ARTICLE -> "CA_ARTICLE" to
                            plan.targetFile.linkedArticleId.ifBlank {
                                plan.targetFile.fileId.removePrefix("file_ca_")
                            }
                        ManagedContentAssetType.CA_PDF_DOCUMENT ->
                            throw IllegalStateException(
                                "Current Affairs PDFs must be deleted through their owning editor."
                            )
                        ManagedContentAssetType.CA_MCQ_COMPILATION ->
                            throw IllegalStateException(
                                "Current Affairs MCQ compilations must be deleted through their owning editor."
                            )
                        ManagedContentAssetType.POSTER -> "POSTER" to
                            plan.targetFile.fileId.removePrefix("file_poster_")
                        ManagedContentAssetType.WALLPAPER -> "WALLPAPER" to
                            plan.targetFile.fileId.removePrefix("file_wallpaper_")
                        ManagedContentAssetType.CARD_IMAGE -> "CARD_IMAGE" to
                            plan.targetFile.fileId.removePrefix("file_card_")
                        ManagedContentAssetType.APP_ICON -> "APP_ICON" to
                            plan.targetFile.fileId.removePrefix("file_icon_")
                        ManagedContentAssetType.MEDIA_ASSET -> "MEDIA_ASSET" to
                            plan.targetFile.fileId.removePrefix("file_media_")
                    }
                    val result = AdminContentLifecycleService.permanentlyDeleteFile(
                        appId = plan.targetFile.category.appId,
                        fileType = fileType,
                        resourceId = resourceId,
                        deleteSharedEverywhere = deleteSharedEverywhere
                    )
                    val msg = if (result.detachedSharedReferenceOnly) {
                        "Detached '${plan.targetFile.title}' from ${plan.targetFile.category.appId}. Other apps preserved."
                    } else {
                        "Permanently deleted '${plan.targetFile.title}' (${result.deletedQuestionCount} linked MCQ(s) removed)."
                    }
                    lastSyncMessage = msg
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    deleteError = null
                    pendingDeletePlan = null
                } catch (error: Exception) {
                    val message = error.message ?: "Permanent deletion failed. Please retry."
                    deleteError = message
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                } finally {
                    isDeleting = false
                }
            }
        }

        AlertDialog(
            onDismissRequest = {
                if (!isDeleting) {
                    deleteError = null
                    pendingDeletePlan = null
                }
            },
            containerColor = if (isShared) Color(0xFFE0F2FE) else Color(0xFFFFECEF),
            title = {
                Text(
                    text = if (isShared) "Delete Shared File — Choose Scope" else "Delete File Permanently?",
                    fontWeight = FontWeight.Bold,
                    color = if (isShared) Color(0xFF0C4A6E) else Color(0xFF9F1239)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(plan.summary, fontSize = 12.sp, color = Color(0xFF1E293B))
                    if (isShared) {
                        Text(
                            "Other referencing apps (${plan.remainingReferencingAppIds.size}): ${plan.remainingReferencingAppIds.joinToString(", ")}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0369A1)
                        )
                    } else if (plan.associatedTranslatedFileIds.isNotEmpty()) {
                        Text(
                            "Associated translations to delete: ${plan.associatedTranslatedFileIds.joinToString(", ")}",
                            fontSize = 11.sp,
                            color = Color(0xFF881337)
                        )
                    }
                    deleteError?.let { errMsg ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEE2E2),
                            border = BorderStroke(1.dp, Color(0xFFEF4444))
                        ) {
                            Text(
                                text = "Error: $errMsg",
                                fontSize = 11.sp,
                                color = Color(0xFF991B1B),
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isShared) {
                        OutlinedButton(
                            onClick = { executePermanentDelete(deleteSharedEverywhere = true) },
                            enabled = !isDeleting,
                            border = BorderStroke(1.dp, Color(0xFFBE123C)),
                            modifier = Modifier.testTag("confirm_delete_everywhere_btn")
                        ) {
                            Text(
                                text = "Delete All",
                                color = Color(0xFFBE123C),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Button(
                        onClick = { executePermanentDelete(deleteSharedEverywhere = false) },
                        enabled = !isDeleting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isShared) Color(0xFF0284C7) else Color(0xFFBE123C)
                        ),
                        modifier = Modifier.testTag("confirm_synchronized_delete_btn")
                    ) {
                        Text(
                            text = when {
                                isDeleting -> "Deleting..."
                                deleteError != null -> "Retry Delete"
                                isShared -> "Detach This App"
                                else -> "Delete Permanently"
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = {
                        deleteError = null
                        pendingDeletePlan = null
                    }
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false)
                }
            }
        )
    }

    reopeningUrlTarget?.let { urlTarget ->
        AdminUrlArticleTranslationDialog(
            initialTarget = urlTarget,
            onDismiss = { reopeningUrlTarget = null },
            onUpdated = {
                ContentFileRegistryEngine.registryRevision.intValue += 1
                lastSyncMessage = "Updated URL article content & publishing metadata in File Manager."
            }
        )
    }

    if (reopeningCaMcqEdition != null || reopeningCaExternalArticle != null) {
        AdminCaMediumTranslationStudioDialog(
            mcqEdition = reopeningCaMcqEdition,
            externalArticle = reopeningCaExternalArticle,
            onDismiss = {
                reopeningCaMcqEdition = null
                reopeningCaExternalArticle = null
                ContentFileRegistryEngine.registryRevision.intValue += 1
            }
        )
    }
}

@Composable
private fun FileStatPill(label: String, count: Int, bgColor: Color, textColor: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.dp, textColor.copy(alpha = 0.25f))
    ) {
        Text(
            text = "$label: $count",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ContentFileItemCard(
    record: ContentFileRecord,
    activeCategoryTab: ContentFileCategoryTab,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onReuseCrossApp: () -> Unit,
    onToggleVisibility: () -> Unit,
    onToggleApproval: () -> Unit,
    onCycleSubscriptionAccess: () -> Unit,
    onDelete: () -> Unit
) {
    val cardBg = when (record.assetType) {
        ManagedContentAssetType.JSON_PACKAGE -> Color(0xFFECFDF5)
        ManagedContentAssetType.PDF_DOCUMENT, ManagedContentAssetType.CA_PDF_DOCUMENT -> Color(0xFFFFF3EB)
        ManagedContentAssetType.SYLLABUS_URL, ManagedContentAssetType.CA_EXTERNAL_URL -> Color(0xFFF3F0FF)
        ManagedContentAssetType.CA_ARTICLE, ManagedContentAssetType.CA_MCQ_COMPILATION -> Color(0xFFE0F2FE)
        ManagedContentAssetType.POSTER, ManagedContentAssetType.CARD_IMAGE -> Color(0xFFFDF2F8)
        ManagedContentAssetType.WALLPAPER, ManagedContentAssetType.APP_ICON, ManagedContentAssetType.MEDIA_ASSET -> Color(0xFFEFF6FF)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = cardBg,
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("file_card_${record.fileId}")
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = record.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (record.isSharedAcrossApps || record.referencedAppIds.size > 1) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFDBEAFE),
                                modifier = Modifier.testTag("shared_badge_${record.fileId}")
                            ) {
                                Text(
                                    text = "Shared (${record.referencedAppIds.size} apps)",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1D4ED8),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    val folderSubtitle = when (activeCategoryTab) {
                        ContentFileCategoryTab.TRANSLATED_FILES -> record.translatedDerivatives.firstOrNull()?.folderPath
                            ?: record.category.translatedFolderPath(record.targetSecondaryLanguageCode)
                        ContentFileCategoryTab.ORIGINAL_FILES -> record.originalFolderPath.ifBlank { record.category.originalFolderPath }
                        else -> record.category.folderPath
                    }
                    Text(
                        text = "${record.assetType.label} • ID: ${record.fileId} • ${if (record.isVisibleToStudents) "Visible" else "Hidden"}",
                        fontSize = 10.5.sp,
                        color = Color(0xFF475569),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(folderSubtitle)
                            if (record.contentHash.isNotBlank()) {
                                append(" • SHA: ${record.contentHash.take(8)}")
                            }
                        },
                        fontSize = 10.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (record.translatedDerivatives.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val deriv = record.translatedDerivatives.first()
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFE0E7FF)) {
                        Text(
                            text = "2nd Lang (${deriv.languageLabel}): ${deriv.status}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF3730A3),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    FileStatPill("Translated", record.stats.successfullyTranslated, Color(0xFFD1FAE5), Color(0xFF065F46))
                    if (record.assetType == ManagedContentAssetType.JSON_PACKAGE) {
                        FileStatPill("Approved MCQs", record.stats.approvedMcqs, Color(0xFFE0F2FE), Color(0xFF0369A1))
                    }
                    FileStatPill("Pending", record.stats.pending, Color(0xFFFEF3C7), Color(0xFF92400E))
                    if (record.stats.failed > 0) {
                        FileStatPill("Failed", record.stats.failed, Color(0xFFFFE4E6), Color(0xFF9F1239))
                    }
                    if (record.stats.rejected > 0) {
                        FileStatPill("Rejected", record.stats.rejected, Color(0xFFF3E8FF), Color(0xFF6B21A8))
                    }
                }
            }

            // Independent App-Wise Visibility, Approval & Subscription Access Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = record.isVisibleToStudents,
                    onClick = onToggleVisibility,
                    label = {
                        Text(
                            if (record.isVisibleToStudents) "Visible" else "Hidden",
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("toggle_visibility_${record.fileId}")
                )
                FilterChip(
                    selected = record.isApprovedForApp,
                    onClick = onToggleApproval,
                    label = {
                        Text(
                            if (record.isApprovedForApp) "Approved" else "Pending",
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("toggle_approval_${record.fileId}")
                )
                AssistChip(
                    onClick = onCycleSubscriptionAccess,
                    label = {
                        Text(
                            "Access: ${record.subscriptionAccess.label}",
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("cycle_subscription_${record.fileId}")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onPreview,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("preview_file_${record.fileId}")
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = "Preview", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                }
                if (record.assetType == ManagedContentAssetType.JSON_PACKAGE) {
                    TextButton(
                        onClick = onReuseCrossApp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("reuse_file_${record.fileId}")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Reuse in matching Exam App", tint = Color(0xFF0369A1), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reuse", color = Color(0xFF0369A1), fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                } else {
                    TextButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("edit_file_${record.fileId}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit metadata", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("delete_file_${record.fileId}")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = "Permanently delete", tint = Color(0xFFBE123C), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (record.isSharedAcrossApps) "Detach" else "Delete",
                        color = Color(0xFFBE123C),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
